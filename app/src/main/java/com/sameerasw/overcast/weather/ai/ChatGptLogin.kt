package com.sameerasw.overcast.weather.ai

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.MainThread
import com.sameerasw.overcast.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.IOException
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

/**
 * One browser authorization at a time. It lives outside the activity, which the launcher icon (MainActivity is
 * singleTask) or a configuration change can destroy while the browser is still open.
 */
internal object ChatGptLogin {
    enum class State { IDLE, RUNNING, SUCCEEDED, FAILED }

    private const val TIMEOUT_MS = 180_000L
    private const val REQUEST_TIMEOUT_MS = 3_000
    private const val MAX_REQUEST_LINE = 8192
    private const val CALLBACK_PATH = "/auth/callback"
    private const val ISSUER = "https://auth.openai.com"
    private const val NEW_CLIENT = "dynamic_agent_client"

    private class Attempt {
        @Volatile var job: Job? = null
        @Volatile var listener: ServerSocket? = null
        @Volatile var connection: Socket? = null

        fun close() {
            runCatching { listener?.close() }
            runCatching { connection?.close() }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var current: Attempt? = null
    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile var browserReturnPending = false
        private set

    @MainThread
    fun start(context: Context, client: String?) {
        cancel()
        val app = context.applicationContext as Application
        val attempt = Attempt()
        val foreground = Foreground(app)
        current = attempt
        _state.value = State.RUNNING
        val job = scope.launch {
            val result = try {
                authorize(app, client, attempt, foreground)
                State.SUCCEEDED
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                State.FAILED
            }
            withContext(Dispatchers.Main) { finish(app, attempt, result) }
        }
        attempt.job = job
        job.invokeOnCompletion {
            attempt.close()
            foreground.stop()
        }
    }

    @MainThread
    fun cancel() {
        current?.let {
            it.job?.cancel()
            it.close()
        }
        current = null
        browserReturnPending = false
        _state.value = State.IDLE
    }

    private fun finish(context: Context, attempt: Attempt, result: State) {
        if (current !== attempt) return
        current = null
        browserReturnPending = false
        _state.value = result
        if (result == State.FAILED) Toast.makeText(context, R.string.ai_chatgpt_sign_in_failed, Toast.LENGTH_LONG).show()
    }

    private suspend fun authorize(context: Context, requestedClient: String?, attempt: Attempt, foreground: Foreground) {
        val previous = requestedClient?.let { id -> ChatGptSession.active(context)?.takeIf { it.optString("client_id") == id } }
        val state = random()
        val nonce = random()
        val verifier = random()
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        attempt.listener = server
        val redirect = "http://127.0.0.1:${server.localPort}$CALLBACK_PATH"
        val params = linkedMapOf(
            "client_id" to (previous?.getString("client_id") ?: NEW_CLIENT),
            "ext_agent_host_id" to ChatGptSession.host(context),
            "response_type" to "code",
            "redirect_uri" to redirect,
            "scope" to "openid profile email offline_access resource.invoke ${ChatGptSession.SCOPE}",
            "resource" to ChatGptSession.RESOURCE,
            "state" to state,
            "nonce" to nonce,
            "code_challenge_method" to "S256",
            "code_challenge" to encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())),
        )
        if (previous == null) {
            params["agent_name_hint"] = "Overcast"
        } else if (previous.optString("id_token").isNotBlank()) {
            params["id_token_hint"] = previous.getString("id_token")
        }
        withContext(Dispatchers.Main) {
            val uri = Uri.parse("$ISSUER/api/accounts/authorize?${ChatGptSession.form(params)}")
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        val callback = server.use { awaitCallback(context, it, attempt, state) }
        check(callback.getQueryParameter("error") == null)
        check(callback.getQueryParameters("code").size == 1 && callback.getQueryParameters("client_id").size <= 1)
        val client = callback.getQueryParameter("client_id") ?: previous?.getString("client_id")
        check(!client.isNullOrBlank() && client != NEW_CLIENT)
        if (previous != null) check(client == previous.getString("client_id"))

        // Network access can be restricted while the browser covers the app.
        checkNotNull(withTimeoutOrNull(TIMEOUT_MS) { foreground.visible.first { it } })
        val tokens = ChatGptSession.token(
            mapOf(
                "grant_type" to "authorization_code",
                "client_id" to client,
                "code" to checkNotNull(callback.getQueryParameter("code")),
                "code_verifier" to verifier,
                "redirect_uri" to redirect,
                "resource" to ChatGptSession.RESOURCE,
            ),
        )
        check(ChatGptSession.SCOPE in tokens.getString("scope").split(' '))
        val identity = validate(tokens.getString("id_token"), client, nonce)
        if (previous != null) check(identity.getString("sub") == previous.getString("subject"))
        check(tokens.getString("access_token").isNotBlank() && tokens.getString("refresh_token").isNotBlank())
        currentCoroutineContext().ensureActive()
        ChatGptSession.save(
            context,
            tokens.put("client_id", client)
                .put("subject", identity.getString("sub"))
                .put("email", identity.optString("email"))
                .put("expires_at", System.currentTimeMillis() + tokens.getLong("expires_in") * 1000),
        )
    }

    private fun awaitCallback(context: Context, server: ServerSocket, attempt: Attempt, state: String): Uri {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (true) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            check(remaining > 0)
            server.soTimeout = remaining.toInt()
            val socket = server.accept()
            attempt.connection = socket
            var callback: Uri? = null
            try {
                socket.soTimeout = REQUEST_TIMEOUT_MS
                val target = requestLine(socket)
                    .takeIf { it.startsWith("GET ") }
                    ?.split(' ')?.getOrNull(1)
                    ?.takeIf { it.startsWith("/") }
                    ?.let { Uri.parse("http://127.0.0.1$it") }
                if (target?.path == CALLBACK_PATH && target.getQueryParameters("state") == listOf(state)) {
                    callback = target
                    // The return link only brings the login back; it never carries the code, state or a credential.
                    browserReturnPending = true
                    reply(socket, ChatGptReturnPage.html(context.packageName))
                }
            } catch (_: IOException) {
            } finally {
                runCatching { socket.close() }
                attempt.connection = null
            }
            callback?.let { return it }
        }
    }

    private fun requestLine(socket: Socket): String {
        val input = socket.getInputStream()
        return buildString {
            while (length < MAX_REQUEST_LINE) {
                val byte = input.read()
                if (byte < 0 || byte == '\n'.code) break
                append(byte.toChar())
            }
        }
    }

    private fun reply(socket: Socket, html: String) {
        val body = html.toByteArray(Charsets.UTF_8)
        val headers = listOf(
            "HTTP/1.1 200 OK",
            "Content-Type: text/html; charset=utf-8",
            "Content-Length: ${body.size}",
            "Cache-Control: no-store",
            "Referrer-Policy: no-referrer",
            "Connection: close",
        ).joinToString("\r\n", postfix = "\r\n\r\n")
        socket.getOutputStream().use {
            it.write(headers.toByteArray())
            it.write(body)
        }
    }

    private fun validate(token: String, client: String, nonce: String): JSONObject {
        val parts = token.split('.')
        check(parts.size == 3)
        val header = JSONObject(String(decode(parts[0]), Charsets.UTF_8))
        check(header.getString("alg") == "RS256")
        val discovery = ChatGptSession.getJson(ChatGptSession.DISCOVERY)
        val url = discovery.getString("jwks_uri")
        check(url.startsWith("$ISSUER/"))
        val keys = ChatGptSession.getJson(url).getJSONArray("keys")
        val selected = (0 until keys.length()).map { keys.getJSONObject(it) }.first {
            it.optString("kid") == header.getString("kid") && it.optString("kty") == "RSA"
        }
        val key = KeyFactory.getInstance("RSA").generatePublic(
            RSAPublicKeySpec(BigInteger(1, decode(selected.getString("n"))), BigInteger(1, decode(selected.getString("e")))),
        )
        val verified = Signature.getInstance("SHA256withRSA").run {
            initVerify(key)
            update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII))
            verify(decode(parts[2]))
        }
        check(verified)
        val claims = JSONObject(String(decode(parts[1]), Charsets.UTF_8))
        check(claims.getString("iss") == ISSUER && discovery.getString("issuer") == ISSUER)
        val audience = claims.optJSONArray("aud")?.let { array -> (0 until array.length()).map { array.getString(it) } }
            ?: listOf(claims.getString("aud"))
        check(client in audience && (audience.size == 1 || claims.optString("azp") == client))
        check(claims.getLong("exp") > System.currentTimeMillis() / 1000)
        check(claims.getString("nonce") == nonce && claims.getString("sub").isNotBlank())
        return claims
    }

    private fun random(): String = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun encode(value: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(value)
    private fun decode(value: String): ByteArray = Base64.getUrlDecoder().decode(value)

    // Any resumed Overcast screen counts, not just the login activity.
    private class Foreground(private val app: Application) : Application.ActivityLifecycleCallbacks {
        private val resumed = mutableSetOf<Activity>()
        val visible = MutableStateFlow(false)

        init {
            app.registerActivityLifecycleCallbacks(this)
        }

        fun stop() = app.unregisterActivityLifecycleCallbacks(this)

        override fun onActivityResumed(activity: Activity) {
            resumed += activity
            visible.value = true
        }

        override fun onActivityPaused(activity: Activity) {
            resumed -= activity
            visible.value = resumed.isNotEmpty()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
