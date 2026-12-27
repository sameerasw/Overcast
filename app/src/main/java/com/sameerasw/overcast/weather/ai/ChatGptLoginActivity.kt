package com.sameerasw.overcast.weather.ai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.security.MessageDigest
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.math.BigInteger

/** One browser authorization attempt. Never accepts an externally exported intent. */
class ChatGptLoginActivity : ComponentActivity() {
    companion object {
        const val EXTRA_CLIENT = "account_client"
        @Volatile internal var browserReturnPending = false
            private set
    }
    private var job: Job? = null
    @Volatile private var listener: ServerSocket? = null
    @Volatile private var connection: Socket? = null
    private fun encode(value: ByteArray) = Base64.encodeToString(value,Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun decode(value: String) = Base64.decode(value,Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun random() = ByteArray(32).also { SecureRandom().nextBytes(it) }.let(::encode)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // An explicit Cancel remains available when the user returns without completing consent.
        setContentView(android.widget.LinearLayout(this).apply {
            orientation=android.widget.LinearLayout.VERTICAL
            gravity=android.view.Gravity.CENTER
            setPadding(32,32,32,32)
            addView(android.widget.TextView(context).apply { setText(com.sameerasw.overcast.R.string.ai_chatgpt_browser_wait) })
            addView(android.widget.Button(context).apply {
                setText(android.R.string.cancel)
                setOnClickListener { job?.cancel(); close(); finish() }
            })
        })
        val previousId = intent.getStringExtra(EXTRA_CLIENT)
        val previous = ChatGptSession.active(this)?.takeIf { it.optString("client_id")==previousId }
        if (previousId != null && previous==null) { finish(); return }
        job = lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { authorize(previous) }
                setResult(RESULT_OK)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                Toast.makeText(this@ChatGptLoginActivity,com.sameerasw.overcast.R.string.ai_chatgpt_sign_in_failed,Toast.LENGTH_LONG).show()
                setResult(RESULT_CANCELED)
            } finally { browserReturnPending = false; close(); finish() }
        }
    }
    override fun onDestroy() { browserReturnPending = false; job?.cancel(); close(); super.onDestroy() }
    private fun close() { runCatching { listener?.close() }; runCatching { connection?.close() } }
    private suspend fun authorize(previous: JSONObject?) {
        val state=random(); val nonce=random(); val verifier=random()
        val server=ServerSocket(0,4,InetAddress.getByName("127.0.0.1"))
        listener=server
        val redirect="http://127.0.0.1:${server.localPort}/auth/callback"
        val params=linkedMapOf("client_id" to (previous?.getString("client_id") ?: "dynamic_agent_client"),
            "ext_agent_host_id" to ChatGptSession.host(this),"response_type" to "code","redirect_uri" to redirect,
            "scope" to "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct",
            "resource" to ChatGptSession.RESOURCE,"state" to state,"nonce" to nonce,
            "code_challenge_method" to "S256","code_challenge" to encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())))
        if(previous==null) params["agent_name_hint"]="Overcast"
        else if(previous.optString("id_token").isNotBlank()) params["id_token_hint"]=previous.getString("id_token")
        withContext(Dispatchers.Main) {
            startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://auth.openai.com/api/accounts/authorize?${ChatGptSession.form(params)}")))
        }
        val deadline=android.os.SystemClock.elapsedRealtime()+180_000L
        var callback: Uri? = null
        server.use {
            while(callback==null) {
                val remaining=deadline-android.os.SystemClock.elapsedRealtime()
                check(remaining>0)
                server.soTimeout=remaining.toInt()
                val socket=server.accept(); connection=socket
                try {
                    socket.soTimeout=3000
                    val line=StringBuilder()
                    val input=socket.getInputStream()
                    while(line.length<8192) {
                        val b=input.read(); if(b<0 || b==10) break
                        line.append(b.toChar())
                    }
                    val target=line.toString().split(' ').getOrNull(1).orEmpty()
                    val uri=Uri.parse("http://127.0.0.1"+target)
                    if(line.startsWith("GET ") && target.startsWith("/") && uri.path=="/auth/callback" &&
                        uri.getQueryParameters("state")==listOf(state)) {
                        callback=uri
                        // Only a validated loopback state may request foregrounding this login.
                        // The intent never contains the authorization code, state or any credential.
                        browserReturnPending = true
                        val bytes = ChatGptReturnPage.html(packageName).toByteArray(Charsets.UTF_8)
                        socket.getOutputStream().use { out ->
                            out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray())
                            out.write(bytes)
                        }
                    }
                } catch (_: java.io.IOException) { }
                finally { runCatching { socket.close() }; connection=null }
            }
        }
        val uri=checkNotNull(callback)
        check(uri.getQueryParameter("error")==null)
        check(uri.getQueryParameters("code").size==1 && uri.getQueryParameters("client_id").size<=1)
        val client=uri.getQueryParameter("client_id") ?: previous?.getString("client_id")
        check(!client.isNullOrBlank() && client!="dynamic_agent_client")
        if(previous!=null) check(client==previous.getString("client_id"))
        // Wait until returning to Overcast before doing network I/O, which can be restricted in the background.
        withTimeout(180_000) { withContext(Dispatchers.Main) { lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) } } }
        val tokens=ChatGptSession.token(mapOf("grant_type" to "authorization_code","client_id" to client,
            "code" to checkNotNull(uri.getQueryParameter("code")),"code_verifier" to verifier,"redirect_uri" to redirect,"resource" to ChatGptSession.RESOURCE))
        check(ChatGptSession.SCOPE in tokens.getString("scope").split(' '))
        val identity=validate(tokens.getString("id_token"),client,nonce)
        if(previous!=null) check(identity.getString("sub")==previous.getString("subject"))
        check(tokens.getString("access_token").isNotBlank() && tokens.getString("refresh_token").isNotBlank())
        currentCoroutineContext().ensureActive()
        ChatGptSession.save(this,tokens.put("client_id",client).put("subject",identity.getString("sub"))
            .put("email",identity.optString("email")).put("expires_at",System.currentTimeMillis()+tokens.getLong("expires_in")*1000))
    }
    private fun validate(token: String, client: String, nonce: String): JSONObject {
        val parts=token.split('.'); check(parts.size==3)
        val header=JSONObject(String(decode(parts[0]),Charsets.UTF_8))
        check(header.getString("alg")=="RS256")
        val discovery=ChatGptSession.getJson(ChatGptSession.DISCOVERY)
        val url=discovery.getString("jwks_uri")
        check(url.startsWith("https://auth.openai.com/"))
        val keys=ChatGptSession.getJson(url).getJSONArray("keys")
        val selected=(0 until keys.length()).map { keys.getJSONObject(it) }.first {
            it.optString("kid")==header.getString("kid") && it.optString("kty")=="RSA"
        }
        val key=KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(1,decode(selected.getString("n"))),BigInteger(1,decode(selected.getString("e")))))
        check(Signature.getInstance("SHA256withRSA").run {
            initVerify(key); update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII)); verify(decode(parts[2]))
        })
        val claims=JSONObject(String(decode(parts[1]),Charsets.UTF_8))
        check(claims.getString("iss")=="https://auth.openai.com" && discovery.getString("issuer")==claims.getString("iss"))
        val aud=claims.optJSONArray("aud")?.let { array -> (0 until array.length()).map { array.getString(it) } } ?: listOf(claims.getString("aud"))
        check(client in aud && (aud.size==1 || claims.optString("azp")==client))
        check(claims.getLong("exp")>System.currentTimeMillis()/1000 && claims.getString("nonce")==nonce && claims.getString("sub").isNotBlank())
        return claims
    }
}
