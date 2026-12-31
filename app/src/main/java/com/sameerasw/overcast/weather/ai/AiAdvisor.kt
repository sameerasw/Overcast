package com.sameerasw.overcast.weather.ai

import android.content.Context
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import java.util.Locale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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

    private val _generating = MutableStateFlow(false)
    val generating: StateFlow<Boolean> = _generating.asStateFlow()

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
        if (AiProviders.byId(settings.getAiProvider()).isChatGpt && !settings.isAiAdviceAvailable()) return null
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
        if (!settings.isAiAdviceAvailable()) throw AiException(AiException.Reason.NOT_CONFIGURED)
        val blockedKey = blockedKey(settings, provider)
        if (!force && System.currentTimeMillis() < cachePrefs(context).getLong(blockedKey, 0L)) {
            throw AiException(AiException.Reason.RATE_LIMITED)
        }
        val prompt = buildPrompt(snapshot, units)
        val signature = signature(settings, snapshot, units)
        _generating.value = true
        val text = try {
            AiClient.complete(settings, SYSTEM_PROMPT.takeIf { provider.id != AiProviders.gemini.id }, listOf(AiTurn(prompt, fromUser = true)))
        } catch (e: AiException) {
            if (e.reason == AiException.Reason.RATE_LIMITED) {
                cachePrefs(context).edit().putLong(blockedKey, System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS).apply()
            }
            _lastError.value = e
            throw e
        } finally {
            _generating.value = false
        }
        _lastError.value = null
        signature?.let { store(context, it, text) }
        _version.update { it + 1 }
        WeatherWidgetUpdater.updateAll(context)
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

    // Usage limits belong to one ChatGPT account, not to the provider.
    private fun blockedKey(settings: SettingsRepository, provider: AiProvider): String {
        val account = if (provider.isChatGpt) ":" + ChatGptSession.activeId(settings.appContext).orEmpty() else ""
        return KEY_BLOCKED + provider.id + account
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
        ).let { if (provider.isChatGpt) it + ChatGptSession.activeId(settings.appContext).orEmpty() else it }.joinToString("|")
    }

    private fun cachePrefs(context: Context) =
        context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
}
