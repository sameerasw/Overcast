package com.sameerasw.overcast.weather.ai

import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.provider.ProviderHttp
import com.sameerasw.overcast.weather.provider.WeatherProviderException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URL
import java.util.Locale

class AiException(val reason: Reason, message: String? = null) : Exception(message) {
    enum class Reason { NOT_CONFIGURED, AUTHENTICATION, UNSUPPORTED, DOWNLOAD_FAILED, INVALID_KEY, MODEL_NOT_FOUND, RATE_LIMITED, UNAVAILABLE, NETWORK, BAD_RESPONSE }
}

data class AiTurn(val text: String, val fromUser: Boolean)

// Talks to whichever provider is set up in settings.
internal object AiClient {
    private const val DEFAULT_TEMPERATURE = 0.6

    suspend fun complete(settings: SettingsRepository, system: String?, turns: List<AiTurn>, temperature: Double = DEFAULT_TEMPERATURE): String {
        if (!settings.isAiAdviceAvailable()) throw AiException(AiException.Reason.NOT_CONFIGURED)
        val provider = AiProviders.byId(settings.getAiProvider())
        val apiKey = settings.getAiApiKey(provider.id).orEmpty()
        val model = settings.getAiModel(provider.id) ?: provider.defaultModel
        return when {
            provider.isChatGpt -> ChatGptSession.complete(settings.appContext, model, system, turns)
            provider.isOnDevice -> OnDeviceAi.generate(singlePrompt(system, turns), temperature.toFloat())
            provider.id == AiProviders.gemini.id -> gemini(apiKey, model, system, turns, temperature)
            else -> openAiCompatible(settings.getAiBaseUrl(provider.id) ?: provider.defaultBaseUrl.orEmpty(), apiKey, model, system, turns, temperature)
        }
    }

    internal fun singlePrompt(system: String?, turns: List<AiTurn>): String {
        val conversation = turns.singleOrNull()?.text
            ?: (turns.joinToString("\n") { (if (it.fromUser) "User: " else "Assistant: ") + it.text } + "\nAssistant:")
        return listOfNotNull(system, conversation).joinToString("\n\n")
    }

    private fun content(text: String) = JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))

    private suspend fun gemini(apiKey: String, model: String, system: String?, turns: List<AiTurn>, temperature: Double): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${ProviderHttp.encode(model)}:generateContent"
        val body = JSONObject()
            .put("contents", JSONArray().apply { turns.forEach { put(content(it.text).put("role", if (it.fromUser) "user" else "model")) } })
            .apply { if (system != null) put("systemInstruction", content(system)).put("generationConfig", JSONObject().put("temperature", temperature)) }
            .toString()
        val json = parse(post(url, body, mapOf("x-goog-api-key" to apiKey)))
        return json.optJSONArray("candidates")
            ?.optJSONObject(0)?.optJSONObject("content")
            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")?.trim()
            ?.takeIf { it.isNotBlank() } ?: throw AiException(AiException.Reason.BAD_RESPONSE)
    }

    internal fun isSafeBaseUrl(rawUrl: String): Boolean {
        val parsed = runCatching { URL(rawUrl.trim()) }.getOrNull() ?: return false
        val host = parsed.host.lowercase(Locale.ROOT).trim('[', ']')
        if (host.isBlank()) return false
        return when (parsed.protocol.lowercase(Locale.ROOT)) {
            "https" -> true
            "http" -> host == "localhost" || host == "127.0.0.1" || host == "::1"
            else -> false
        }
    }

    private suspend fun openAiCompatible(baseUrl: String, apiKey: String, model: String, system: String?, turns: List<AiTurn>, temperature: Double): String {
        if (!isSafeBaseUrl(baseUrl)) throw AiException(AiException.Reason.BAD_RESPONSE, "Custom AI base URL must use HTTPS")
        val url = baseUrl.trim().trimEnd('/') + "/chat/completions"
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 300)
            .put("temperature", temperature)
            .put(
                "messages",
                JSONArray().apply {
                    system?.let { put(JSONObject().put("role", "system").put("content", it)) }
                    turns.forEach { put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text)) }
                },
            )
            .toString()
        val json = parse(post(url, body, mapOf("Authorization" to "Bearer $apiKey")))
        return json.optJSONArray("choices")
            ?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim()
            ?.takeIf { it.isNotBlank() } ?: throw AiException(AiException.Reason.BAD_RESPONSE)
    }

    private fun parse(raw: String): JSONObject = try {
        JSONObject(raw)
    } catch (e: JSONException) {
        throw AiException(AiException.Reason.BAD_RESPONSE, e.message)
    }

    private suspend fun post(url: String, body: String, headers: Map<String, String>): String {
        val response = try {
            ProviderHttp.postForResponse(url, body, headers)
        } catch (e: WeatherProviderException) {
            throw AiException(AiException.Reason.NETWORK, e.message)
        } catch (e: ClassCastException) {
            throw AiException(AiException.Reason.BAD_RESPONSE, e.message)
        }
        if (response.code in 200..299) return response.body
        val error = runCatching { JSONObject(response.body).optJSONObject("error") }.getOrNull()
        val message = error?.optString("message")?.ifBlank { null } ?: "HTTP ${response.code}"
        val keyRejected = response.body.contains("API_KEY_INVALID") || response.body.contains("invalid_api_key")
        val reason = when {
            response.code == 401 || response.code == 403 || keyRejected -> AiException.Reason.INVALID_KEY
            response.code == 404 -> AiException.Reason.MODEL_NOT_FOUND
            response.code == 429 -> AiException.Reason.RATE_LIMITED
            response.code >= 500 -> AiException.Reason.UNAVAILABLE
            else -> AiException.Reason.BAD_RESPONSE
        }
        throw AiException(reason, message)
    }
}
