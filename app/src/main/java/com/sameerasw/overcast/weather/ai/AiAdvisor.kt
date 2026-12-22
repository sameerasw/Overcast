package com.sameerasw.overcast.weather.ai

import android.content.Context
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.ProviderHttp
import com.sameerasw.overcast.weather.provider.WeatherProviderException
import java.util.Locale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class AiException(val reason: Reason, message: String? = null) : Exception(message) {
    enum class Reason { NOT_CONFIGURED, UNSUPPORTED, DOWNLOAD_FAILED, INVALID_KEY, MODEL_NOT_FOUND, RATE_LIMITED, UNAVAILABLE, NETWORK, BAD_RESPONSE }
}

object AiAdvisor {
    private const val CACHE_PREFS = "ai_advice_cache"
    private const val KEY_TEXT = "text:"
    private const val KEY_TIME = "time:"
    private const val KEY_BLOCKED = "blocked:"
    private const val MAX_AGE_MS = 60 * 60_000L
    private const val RATE_LIMIT_COOLDOWN_MS = 15 * 60_000L

    private val mutex = Mutex()
    private const val SYSTEM_PROMPT = "You are a concise weather assistant."
    private const val BRIEF_HOURS = 12

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private val _lastError = MutableStateFlow<AiException?>(null)
    val lastError: StateFlow<AiException?> = _lastError.asStateFlow()

    fun buildPrompt(snapshot: WeatherSnapshot, units: WeatherUnits, locale: Locale = Locale.getDefault()): String {
        val lang = locale.getDisplayLanguage(Locale.ENGLISH).ifBlank { "English" }
        val alerts = snapshot.activeAlerts().take(3).joinToString("; ") { it.headline }
        fun temp(celsius: Double) = WeatherFormat.temperature(celsius, units.temperature) + units.temperature.symbol.removePrefix("°")
        return buildString {
            append("Current weather: ")
            append("${temp(snapshot.tempC)}, feels like ${temp(snapshot.feelsLikeC)}, ")
            append("${snapshot.conditionText}, humidity ${snapshot.humidity ?: "?"}%, ")
            append("wind ${WeatherFormat.wind(snapshot.windKph, units.wind)}, ")
            append("rain chance ${snapshot.chanceOfRain ?: 0}%, ")
            append("today high ${temp(snapshot.todayHighC())} low ${temp(snapshot.todayLowC())}. ")
            if (alerts.isNotBlank()) append("Alerts: $alerts. ")
            val ahead = snapshot.upcomingHours().take(BRIEF_HOURS).filterIndexed { index, _ -> index % 3 == 0 }
            append("Next hours: ${ahead.joinToString(", ") { "${it.condition.name.lowercase(Locale.ENGLISH)} ${temp(it.tempC)} rain ${it.chanceOfRain}%" }}. ")
            append("Reply in $lang with one short sentence, max 18 words, summing up the weather now and in the coming hours. ")
            append("Do not mention any place name. Plain text only, no emoji, no markdown.")
        }
    }

    fun cached(context: Context, snapshot: WeatherSnapshot, units: WeatherUnits): String? {
        val prefs = cachePrefs(context)
        val settings = SettingsRepository(context)
        val signature = signature(settings, snapshot, units) ?: return null
        if (!settings.isApiFrozen() && System.currentTimeMillis() - prefs.getLong(KEY_TIME + signature, 0L) >= MAX_AGE_MS) return null
        return prefs.getString(KEY_TEXT + signature, null)
    }

    suspend fun advise(context: Context, snapshot: WeatherSnapshot, units: WeatherUnits, force: Boolean = false): String = mutex.withLock {
        request(context, snapshot, units, force)
    }

    private suspend fun request(context: Context, snapshot: WeatherSnapshot, units: WeatherUnits, force: Boolean): String {
        if (!force) cached(context, snapshot, units)?.let { return it }
        val settings = SettingsRepository(context)
        val provider = AiProviders.byId(settings.getAiProvider())
        val apiKey = settings.getAiApiKey(provider.id)
        if (provider.isOff || (provider.requiresApiKey && apiKey == null)) throw AiException(AiException.Reason.NOT_CONFIGURED)
        val model = settings.getAiModel(provider.id) ?: provider.defaultModel
        if (!force && System.currentTimeMillis() < cachePrefs(context).getLong(KEY_BLOCKED + provider.id, 0L)) {
            throw AiException(AiException.Reason.RATE_LIMITED)
        }
        val prompt = buildPrompt(snapshot, units)
        val signature = signature(settings, snapshot, units)
        val text = try {
            when {
                provider.isOnDevice -> OnDeviceAi.generate("$SYSTEM_PROMPT\n\n$prompt")
                provider.id == AiProviders.gemini.id -> adviseGemini(apiKey.orEmpty(), model, prompt)
                else -> adviseOpenAiCompatible(settings.getAiBaseUrl(provider.id) ?: provider.defaultBaseUrl.orEmpty(), apiKey.orEmpty(), model, prompt)
            }
        } catch (e: AiException) {
            if (e.reason == AiException.Reason.RATE_LIMITED) {
                cachePrefs(context).edit().putLong(KEY_BLOCKED + provider.id, System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS).apply()
            }
            _lastError.value = e
            throw e
        }
        _lastError.value = null
        signature?.let { store(context, it, text) }
        _version.update { it + 1 }
        return text
    }

    private fun store(context: Context, signature: String, text: String) {
        val prefs = cachePrefs(context)
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
        val frozen = SettingsRepository(context).isApiFrozen()
        prefs.all.forEach { (key, value) ->
            if (!frozen && key.startsWith(KEY_TIME) && now - (value as Long) >= MAX_AGE_MS) {
                editor.remove(key).remove(KEY_TEXT + key.removePrefix(KEY_TIME))
            }
        }
        editor.putString(KEY_TEXT + signature, text).putLong(KEY_TIME + signature, now).apply()
    }

    private fun signature(settings: SettingsRepository, snapshot: WeatherSnapshot, units: WeatherUnits): String? {
        val provider = AiProviders.byId(settings.getAiProvider()).takeIf { !it.isOff } ?: return null
        val model = settings.getAiModel(provider.id) ?: provider.defaultModel
        return listOf(
            "brief-no-place",
            provider.id,
            model,
            snapshot.condition.name,
            snapshot.locationName,
            Locale.getDefault().toLanguageTag(),
            units.temperature.id,
            units.wind.id,
        ).joinToString("|")
    }

    private fun cachePrefs(context: Context) =
        context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)

    private suspend fun adviseGemini(apiKey: String, model: String, prompt: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${ProviderHttp.encode(model)}:generateContent"
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .toString()
        val json = parse(post(url, body, mapOf("x-goog-api-key" to apiKey)))
        return json.optJSONArray("candidates")
            ?.optJSONObject(0)?.optJSONObject("content")
            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")?.trim()
            ?.takeIf { it.isNotBlank() } ?: throw AiException(AiException.Reason.BAD_RESPONSE)
    }

    private suspend fun adviseOpenAiCompatible(baseUrl: String, apiKey: String, model: String, prompt: String): String {
        val url = baseUrl.trimEnd('/') + "/chat/completions"
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 300)
            .put("temperature", 0.6)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                .put(JSONObject().put("role", "user").put("content", prompt)))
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
