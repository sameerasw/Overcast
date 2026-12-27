package com.sameerasw.overcast.weather.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import com.sameerasw.overcast.data.repository.SettingsRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Local-only credentials, encrypted by Android Keystore, never exported or backed up. */
internal object ChatGptSession {
    const val RESOURCE = "https://api.openai.com/v1"
    const val SCOPE = "chatgpt.tokens.use.direct"
    const val TOKEN = "https://auth.openai.com/api/accounts/oauth/token"
    const val DISCOVERY = "https://auth.openai.com/.well-known/openid-configuration"
    const val DEFAULT_MODEL = "gpt-6-luna"
    private const val ALIAS = "overcast.chatgpt.credentials.v1"
    private val lock = Mutex()
    private fun prefs(context: Context) = context.getSharedPreferences("overcast_api_keys", Context.MODE_PRIVATE)
    @Synchronized fun host(context: Context): String =
        prefs(context).getString("chatgpt_host", null) ?: "urn:uuid:${java.util.UUID.randomUUID()}".also {
            check(prefs(context).edit().putString("chatgpt_host", it).commit())
        }

    private fun key(create: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) throw UnrecoverableKeyException()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    private fun file(context: Context) = AtomicFile(java.io.File(context.noBackupFilesDir, "chatgpt.enc"))
    @Synchronized private fun records(context: Context): JSONArray {
        val f = file(context)
        if (!f.baseFile.exists()) return JSONArray()
        val bytes = f.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes.copyOfRange(0,12)))
        return JSONArray(String(cipher.doFinal(bytes.copyOfRange(12,bytes.size)), Charsets.UTF_8))
    }
    @Synchronized private fun write(context: Context, values: JSONArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        check(cipher.iv.size == 12)
        val bytes = cipher.iv + cipher.doFinal(values.toString().toByteArray())
        val f = file(context); val out = f.startWrite()
        try { out.write(bytes); f.finishWrite(out) } catch (e: Exception) { f.failWrite(out); throw e }
    }
    private fun reset(context: Context) {
        file(context).delete()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)
    }
    private fun unreadable(error: Exception) =
        error is AEADBadTagException || error is UnrecoverableKeyException || error is KeyPermanentlyInvalidatedException ||
            error is JSONException || error is IndexOutOfBoundsException || error is IllegalArgumentException
    private fun list(context: Context) = records(context).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    data class Profile(val client: String, val email: String, val connected: Boolean)
    fun profiles(context: Context): List<Profile> = runCatching { list(context).map {
        Profile(it.getString("client_id"), it.optString("email"), hasGrant(it))
    } }.getOrDefault(emptyList())
    fun activeId(context: Context) = prefs(context).getString("ai_chatgpt_account", null)
    fun active(context: Context): JSONObject? = runCatching { list(context).find { it.optString("client_id") == activeId(context) } }.getOrNull()
    fun ready(context: Context) = hasGrant(active(context))
    private fun hasGrant(value: JSONObject?) = value != null &&
        SCOPE in value.optString("scope").split(' ') && value.optString("refresh_token").isNotBlank()
    fun select(context: Context, client: String) {
        check(profiles(context).any { it.client == client })
        check(prefs(context).edit().putString("ai_chatgpt_account",client).putLong("ai_chatgpt_revision",System.nanoTime()).commit())
    }
    private fun changed(context: Context) = prefs(context).edit().putLong("ai_chatgpt_revision",System.nanoTime()).apply()
    /** Stores a new sign-in. Accounts that can no longer be decrypted are dropped, or they would block every later sign-in. */
    @Synchronized fun save(context: Context, value: JSONObject) {
        val id = value.getString("client_id")
        val previous = try { list(context) } catch (e: Exception) {
            if (!unreadable(e)) throw e
            reset(context)
            emptyList()
        }
        previous.find { it.optString("client_id") == id }?.let { check(it.getString("subject") == value.getString("subject")) }
        write(context, JSONArray(previous.filterNot { it.optString("client_id") == id }.plus(value)))
        select(context,id)
    }
    /** Replaces the record [used] came from, whichever account is active now, unless a newer sign-in already did. */
    @Synchronized private fun update(context: Context, used: JSONObject, value: JSONObject) {
        val current = list(context)
        val index = current.indexOfFirst {
            it.optString("client_id") == used.optString("client_id") && it.optString("refresh_token") == used.optString("refresh_token")
        }
        if (index >= 0) write(context, JSONArray(current.toMutableList().apply { set(index, value) }))
    }
    suspend fun signOut(context: Context): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            val old = active(context) ?: return@withContext true
            val refresh = old.optString("refresh_token")
            val clean = JSONObject(old.toString()).apply {
                remove("refresh_token"); remove("access_token"); remove("id_token"); remove("scope"); remove("expires_at")
            }
            update(context,old,clean)
            changed(context)
            if (refresh.isBlank()) return@withContext true
            runCatching {
                val endpoint = getJson(DISCOVERY).getString("revocation_endpoint")
                check(endpoint.startsWith("https://auth.openai.com/"))
                request(endpoint, form(mapOf("token" to refresh,"token_type_hint" to "refresh_token","client_id" to old.getString("client_id"))), "application/x-www-form-urlencoded").first in 200..299
            }.getOrDefault(false)
        }
    }
    fun form(params: Map<String,String>) = params.entries.joinToString("&") { URLEncoder.encode(it.key,"UTF-8") + "=" + URLEncoder.encode(it.value,"UTF-8") }
    private fun request(url: String, body: String? = null, contentType: String = "application/json", bearer: String? = null): Pair<Int,String> {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000; connection.readTimeout = 75_000
            connection.setRequestProperty("User-Agent","Overcast")
            bearer?.let { connection.setRequestProperty("Authorization","Bearer $it") }
            if (body != null) {
                connection.requestMethod = "POST"; connection.doOutput = true
                connection.setRequestProperty("Content-Type",contentType)
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            return code to stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally { connection.disconnect() }
    }
    private fun success(response: Pair<Int,String>, reason: (Int,String) -> AiException.Reason = ChatGptErrors::api): String {
        if (response.first in 200..299) return response.second
        throw AiException(reason(response.first,response.second))
    }
    fun getJson(url: String) = JSONObject(success(request(url)))
    fun token(params: Map<String,String>) = JSONObject(success(request(TOKEN,form(params),"application/x-www-form-urlencoded"),ChatGptErrors::token))
    private suspend fun bearer(context: Context, rejected: String? = null): Pair<String,String> = lock.withLock {
        withContext(Dispatchers.IO) {
            val record = active(context)?.takeIf(::hasGrant) ?: throw AiException(AiException.Reason.AUTHENTICATION)
            val client = record.getString("client_id")
            val old = record.optString("access_token")
            if (old.isNotBlank() && old != rejected && record.optLong("expires_at") > System.currentTimeMillis()+60_000)
                return@withContext client to old
            val refreshed = try {
                token(mapOf("grant_type" to "refresh_token","client_id" to client,"refresh_token" to record.getString("refresh_token"),"resource" to RESOURCE))
            } catch (e: AiException) {
                if (e.reason==AiException.Reason.AUTHENTICATION) {
                    // Retain the issued registration and identity for an explicit reauthorization.
                    update(context,record,JSONObject(record.toString()).apply {
                        remove("refresh_token"); remove("access_token"); remove("scope"); remove("expires_at")
                    })
                    changed(context)
                }
                throw e
            }
            val updated = JSONObject(record.toString())
            for (name in listOf("access_token","refresh_token","scope")) if (refreshed.has(name)) updated.put(name,refreshed.getString(name))
            updated.put("expires_at",System.currentTimeMillis()+refreshed.getLong("expires_in")*1000)
            // Refresh tokens rotate, so keep the new one even if another account was selected meanwhile.
            update(context,record,updated)
            if (!hasGrant(updated)) throw AiException(AiException.Reason.AUTHENTICATION)
            client to updated.getString("access_token")
        }
    }
    suspend fun models(context: Context): List<Pair<String,String>> = withContext(Dispatchers.IO) {
        val (id,access) = bearer(context)
        val root = JSONObject(success(request("$RESOURCE/models",bearer=access)))
        check(activeId(context)==id)
        val items = root.optJSONArray("models") ?: root.getJSONArray("data")
        (0 until items.length()).map { items.getJSONObject(it) }.filter {
            !it.has("visibility") || it.optString("visibility")=="list"
        }.map { it.optString("slug").ifBlank { it.getString("id") } to it.optString("display_name").ifBlank { it.optString("id") } }
    }
    internal fun parseStream(raw: String): String {
        val out = StringBuilder(); var completed = false
        for (event in raw.replace("\r\n","\n").split("\n\n")) {
            val data = event.lineSequence().filter { it.startsWith("data:") }.joinToString("\n") { it.removePrefix("data:").trim() }
            if (data.isBlank() || data == "[DONE]") continue
            val json = JSONObject(data)
            when (json.optString("type")) {
                "response.output_text.delta" -> out.append(json.optString("delta"))
                "response.completed" -> completed=true
                "response.failed","response.incomplete","error" -> {
                    val code = json.optJSONObject("response")?.optJSONObject("error")?.optString("code") ?: json.optString("code")
                    throw AiException(if (code.contains("usage_limit")) AiException.Reason.RATE_LIMITED else AiException.Reason.BAD_RESPONSE)
                }
            }
        }
        if (!completed || out.isBlank()) throw AiException(AiException.Reason.BAD_RESPONSE)
        return out.toString().trim()
    }
    suspend fun complete(context: Context, model: String, system: String?, turns: List<AiTurn>): String = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("model",model).put("store",false).put("stream",true)
                .put("input",JSONArray().apply { turns.forEach { put(JSONObject().put("role",if(it.fromUser) "user" else "assistant").put("content",it.text)) } })
            system?.let { body.put("instructions",it) }
            if (model.startsWith("gpt-6") || model.startsWith("gpt-5")) body.put("reasoning",JSONObject().put("effort","low"))
            val (id,access)=bearer(context)
            fun ensureCurrent() {
                if (activeId(context)!=id || SettingsRepository(context).getAiProvider()!=AiProviders.CHATGPT_ID)
                    throw AiException(AiException.Reason.AUTHENTICATION)
            }
            ensureCurrent()
            var response=request("$RESOURCE/responses",body.toString(),bearer=access)
            if (response.first==401 && activeId(context)==id) {
                val (newId,newAccess)=bearer(context,access)
                check(newId==id)
                ensureCurrent()
                response=request("$RESOURCE/responses",body.toString(),bearer=newAccess)
            }
            ensureCurrent()
            parseStream(success(response))
        } catch (e: java.io.IOException) { throw AiException(AiException.Reason.NETWORK) }
        catch (e: org.json.JSONException) { throw AiException(AiException.Reason.BAD_RESPONSE) }
    }
}
