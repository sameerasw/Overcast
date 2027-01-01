package com.sameerasw.overcast.data.repository

import com.sameerasw.overcast.utils.SearchEngine
import android.content.Context
import android.content.SharedPreferences
import com.sameerasw.overcast.ui.features.weather.MainSection
import com.sameerasw.overcast.utils.CompatibilityFeature
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.DeviceUtils
import com.sameerasw.overcast.weather.WeatherIconStyle
import com.sameerasw.overcast.weather.ai.AiProviders
import com.sameerasw.overcast.weather.alerts.ConditionKind
import com.sameerasw.overcast.weather.aqi.AqiProviders
import com.sameerasw.overcast.weather.radar.RadarProviders
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import com.sameerasw.overcast.weather.effects.WeatherSimulationPreset
import com.sameerasw.overcast.weather.UnitPreferences

class SettingsRepository(
    context: Context,
) : UnitPreferences {
    internal val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyPrefs: SharedPreferences =
        context.getSharedPreferences(API_KEYS_PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        const val PREFS_NAME = "overcast_prefs"

        // Left out of Android backups by name in backup_rules.xml and data_extraction_rules.xml.
        const val API_KEYS_PREFS_NAME = "overcast_api_keys"

        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_DEFAULTS_VERSION = "defaults_version"
        private const val DEFAULTS_VERSION = 2
        const val KEY_DEVELOPER_MODE_ENABLED = "developer_mode_enabled"

        const val KEY_WEATHER_PROVIDER = "weather_provider"
        const val KEY_WEATHER_FILL_GAPS = "weather_fill_gaps"
        const val KEY_EARTHQUAKE_ALERTS = "earthquake_alerts_enabled"
        const val KEY_WEATHER_API_KEY = "weather_api_key"
        const val KEY_WEATHER_OPENMETEO_MODEL = "weather_openmeteo_model"
        const val KEY_SEARCH_ENGINE = "search_engine"
        const val KEY_WEATHER_LOCATION_MODE = "weather_location_mode"
        const val KEY_WEATHER_MANUAL_LOCATION = "weather_manual_location"
        const val KEY_WEATHER_SAVED_PLACES = "weather_saved_places"
        const val KEY_WEATHER_RECENT_PLACES = "weather_recent_places"
        const val KEY_WEATHER_UNITS = "weather_units"
        const val KEY_WEATHER_WIND_UNIT = "weather_wind_unit"
        const val KEY_WEATHER_PRESSURE_UNIT = "weather_pressure_unit"
        const val KEY_WEATHER_DISTANCE_UNIT = "weather_distance_unit"
        const val KEY_WEATHER_PRECIPITATION_UNIT = "weather_precipitation_unit"
        const val KEY_WEATHER_ICON_STYLE = "weather_icon_style"
        const val KEY_WEATHER_SHARE_TARGETS = "weather_share_targets"
        const val KEY_COMPATIBILITY_MODE = "compatibility_mode"
        const val KEY_AMBIENT_FORECAST = "ambient_show_forecast"
        const val KEY_AMBIENT_TIMELINE = "ambient_timeline_mode"
        const val KEY_ISLAND_SHOW_ICON = "island_show_icon"
        const val KEY_ISLAND_SHOW_TEMP = "island_show_temp"
        const val KEY_ISLAND_SHOW_FEELS_LIKE = "island_show_feels_like"
        const val KEY_ISLAND_SHOW_RAIN = "island_show_rain"
        const val KEY_ISLAND_DYNAMIC = "island_dynamic_info"
        const val KEY_SCREENSAVER_AUTO_ANIMATE = "screensaver_auto_animate"
        const val KEY_WEATHER_REFRESH_MINUTES = "weather_refresh_minutes"
        const val KEY_WEATHER_EFFECTS = "weather_effects"
        const val KEY_WATCH_GLOW = "watch_glow"
        const val KEY_WATCH_ANIMATIONS = "watch_animations"
        const val KEY_WEATHER_HAPTICS = "weather_haptics"
        const val KEY_LOCATION_SCENE = "location_scene"
        const val KEY_SHAPED_DETAILS = "shaped_details"
        const val KEY_DETAIL_ORDER = "detail_order"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_TAB_ORDER = "tab_order"
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val KEY_FULL_LIGHT_MODE = "full_light_mode"
        const val KEY_USE_SYSTEM_FONT = "use_system_font"
        const val KEY_IMMERSIVE_MODE = "immersive_mode"
        const val KEY_DRAWER_HINT = "drawer_swipe_hint"
        const val KEY_HIDDEN_ALERTS = "hidden_alerts"
        const val KEY_LOCATION_AT_TOP = "location_at_top"
        const val KEY_LOCATIONS_EXPANDED = "locations_expanded"
        const val KEY_AI_PROVIDER = "ai_provider"
        const val KEY_AI_API_KEY = "ai_api_key"
        const val KEY_AI_MODEL = "ai_model"
        const val KEY_AI_BASE_URL = "ai_base_url"
        const val KEY_AQI_PROVIDER = "aqi_provider"
        const val KEY_RADAR_PROVIDER = "radar_provider"
        const val KEY_MORNING_SUMMARY = "morning_summary"
        const val KEY_MORNING_SUMMARY_HOUR = "morning_summary_hour"
        const val KEY_EVENING_SUMMARY = "evening_summary"
        const val KEY_EVENING_SUMMARY_HOUR = "evening_summary_hour"
        const val KEY_RAIN_ALERT = "rain_alert"
        const val KEY_SKY_ALERT = "sky_alert"
        const val KEY_SEVERE_ALERT = "severe_alert"
        const val KEY_OTHER_ALERT = "other_alert"
        const val KEY_EARTHQUAKE_NOTIFICATION = "earthquake_notification"
        const val KEY_ALERT_HAPTICS = "alert_haptics"
        const val KEY_WALLPAPER_THEME = "wallpaper_theme"
        const val KEY_WALLPAPER_SMOOTH = "wallpaper_smooth"
        const val KEY_WALLPAPER_EFFECTS = "wallpaper_effects"
        const val KEY_WALLPAPER_CLOCK = "wallpaper_clock"
        const val KEY_WALLPAPER_CLOCK_24H = "wallpaper_clock_24h"
        const val KEY_WALLPAPER_CLOCK_BEHIND_SCENE = "wallpaper_clock_behind_scene"
        const val KEY_LAST_RAIN_ALERT = "last_rain_alert"
        const val KEY_DEBUG_SIMULATED_WEATHER = "debug_simulated_weather"
        const val KEY_DEBUG_SIMULATED_ALERT = "debug_simulated_alert"
        const val KEY_DEBUG_SIMULATED_TIME = "debug_simulated_time"
        const val KEY_DEBUG_SIMULATED_SCENE = "debug_simulated_scene"
        const val KEY_DEBUG_SIMULATED_TEMP = "debug_simulated_temp"
        const val KEY_DEBUG_SIMULATED_RAIN = "debug_simulated_rain"
        const val KEY_DEBUG_SIMULATED_FIREWORKS = "debug_simulated_fireworks"
        const val KEY_DEBUG_SIMULATED_SKY_TRAFFIC = "debug_simulated_sky_traffic"
        const val KEY_DEBUG_FREEZE_API = "debug_freeze_api"
        const val KEY_DEBUG_DEMO_MODE = "debug_demo_mode"

        const val WEATHER_UNITS_SYSTEM = "system"
        const val WEATHER_UNITS_CELSIUS = "celsius"
        const val WEATHER_UNITS_FAHRENHEIT = "fahrenheit"

        private fun weatherEmailName(providerId: String) = "weather_login_email_$providerId"
        private fun weatherPasswordName(providerId: String) = "weather_login_password_$providerId"
        fun weatherApiKeyName(providerId: String) = "${KEY_WEATHER_API_KEY}_$providerId"

        // Some defaults changed in 4.0. Installs and backups from before then keep the old ones for anything never set.
        // Must run before anything else saves a setting, since that's how a new install is told apart.
        fun keepOldDefaults(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.contains(KEY_DEFAULTS_VERSION)) return
            val editor = prefs.edit().putInt(KEY_DEFAULTS_VERSION, DEFAULTS_VERSION)
            if (prefs.all.isNotEmpty()) {
                mapOf(
                    KEY_FULL_LIGHT_MODE to false,
                    KEY_LOCATION_SCENE to false,
                    KEY_LOCATION_AT_TOP to false,
                    KEY_MORNING_SUMMARY to false,
                    KEY_SEVERE_ALERT to false,
                    MainSection.RIVER.key to true,
                ).forEach { (key, value) -> if (!prefs.contains(key)) editor.putBoolean(key, value) }
                if (!prefs.contains(KEY_WEATHER_ICON_STYLE)) editor.putString(KEY_WEATHER_ICON_STYLE, WeatherIconStyle.ROUNDED.id)
            }
            editor.apply()
        }

        // Keys used to live with the other settings. An older cloud backup can bring them back, so this runs on every start.
        fun moveApiKeys(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val old = prefs.all.filterKeys { it.startsWith(KEY_WEATHER_API_KEY) || it.startsWith(KEY_AI_API_KEY) }
            if (old.isEmpty()) return
            val keyPrefs = context.getSharedPreferences(API_KEYS_PREFS_NAME, Context.MODE_PRIVATE)
            val editor = keyPrefs.edit()
            old.forEach { (name, value) -> if (value is String && !keyPrefs.contains(name)) editor.putString(name, value) }
            if (!editor.commit()) return
            prefs.edit().apply { old.keys.forEach { remove(it) } }.apply()
        }
    }

    fun getBoolean(key: String, default: Boolean = false): Boolean = prefs.getBoolean(key, default)

    fun getString(key: String, default: String? = null): String? = prefs.getString(key, default)

    fun getInt(key: String, default: Int = 0): Int = prefs.getInt(key, default)

    fun getFloat(key: String, default: Float): Float = prefs.getFloat(key, default)

    fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        refreshWidgetsIfSimulation(key)
    }

    fun putString(key: String, value: String?) {
        prefs.edit().putString(key, value).apply()
        refreshWidgetsIfSimulation(key)
    }

    private fun refreshWidgetsIfSimulation(key: String) {
        if (key.startsWith("debug_") || key == KEY_DEVELOPER_MODE_ENABLED) WeatherWidgetUpdater.updateAll(appContext)
    }

    fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()

    fun putFloat(key: String, value: Float) = prefs.edit().putFloat(key, value).apply()

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(completed: Boolean) = putBoolean(KEY_ONBOARDING_COMPLETED, completed)

    fun isDeveloperModeEnabled(): Boolean = getBoolean(KEY_DEVELOPER_MODE_ENABLED, false)
    fun setDeveloperModeEnabled(enabled: Boolean) = putBoolean(KEY_DEVELOPER_MODE_ENABLED, enabled)



    // Entries are "expiry|id", so a hidden alert is forgotten once it would have gone anyway.
    fun hiddenAlertIds(now: Long = System.currentTimeMillis()): Set<String> =
        hiddenAlertEntries(now).map { it.substringAfter('|') }.toSet()

    fun hideAlert(id: String, until: Long) =
        prefs.edit().putStringSet(KEY_HIDDEN_ALERTS, hiddenAlertEntries(System.currentTimeMillis()) + "$until|$id").apply()

    fun unhideAlerts() = prefs.edit().remove(KEY_HIDDEN_ALERTS).apply()

    private fun hiddenAlertEntries(now: Long): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_ALERTS, null).orEmpty().filter { (it.substringBefore('|').toLongOrNull() ?: 0L) > now }.toSet()

    fun registerChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregisterChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    fun registerApiKeyListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        keyPrefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregisterApiKeyListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        keyPrefs.unregisterOnSharedPreferenceChangeListener(listener)

    fun isWeatherEffectsEnabled(): Boolean = getBoolean(KEY_WEATHER_EFFECTS, true)
    fun setWeatherEffectsEnabled(enabled: Boolean) = putBoolean(KEY_WEATHER_EFFECTS, enabled)
    fun isWatchGlowEnabled(): Boolean = getBoolean(KEY_WATCH_GLOW, true)
    fun setWatchGlowEnabled(enabled: Boolean) = putBoolean(KEY_WATCH_GLOW, enabled)
    fun isWatchAnimationsEnabled(): Boolean = getBoolean(KEY_WATCH_ANIMATIONS, false)
    fun setWatchAnimationsEnabled(enabled: Boolean) = putBoolean(KEY_WATCH_ANIMATIONS, enabled)

    fun isLocationAtTopEnabled(): Boolean = getBoolean(KEY_LOCATION_AT_TOP, true)
    fun setLocationAtTopEnabled(enabled: Boolean) = putBoolean(KEY_LOCATION_AT_TOP, enabled)
    fun isLocationsExpandedByDefault(): Boolean = getBoolean(KEY_LOCATIONS_EXPANDED, false)
    fun setLocationsExpandedByDefault(enabled: Boolean) = putBoolean(KEY_LOCATIONS_EXPANDED, enabled)
    fun getTabOrder(): List<String> = getString(KEY_TAB_ORDER)?.split(",").orEmpty()
    fun setTabOrder(order: List<String>) = putString(KEY_TAB_ORDER, order.joinToString(","))
    fun getThemeMode(): String = getString(KEY_THEME_MODE, THEME_SYSTEM) ?: THEME_SYSTEM
    fun setThemeMode(mode: String) {
        putString(KEY_THEME_MODE, mode)
        WeatherWidgetUpdater.updateAll(appContext)
    }
    fun isFullLightModeEnabled(): Boolean = getBoolean(KEY_FULL_LIGHT_MODE, true)
    fun setFullLightModeEnabled(enabled: Boolean) {
        putBoolean(KEY_FULL_LIGHT_MODE, enabled)
        WeatherWidgetUpdater.updateAll(appContext)
    }
    fun isSystemFontEnabled(): Boolean = getBoolean(KEY_USE_SYSTEM_FONT, false)
    fun setSystemFontEnabled(enabled: Boolean) {
        putBoolean(KEY_USE_SYSTEM_FONT, enabled)
        WeatherWidgetUpdater.updateAll(appContext)
        WeatherWidgetUpdater.refreshPreview(appContext)
    }
    fun isImmersiveModeEnabled(): Boolean = getBoolean(KEY_IMMERSIVE_MODE, false)
    fun setImmersiveModeEnabled(enabled: Boolean) {
        putBoolean(KEY_IMMERSIVE_MODE, enabled)
        setDrawerHintPending(enabled)
    }
    fun isDrawerHintPending(): Boolean = getBoolean(KEY_DRAWER_HINT, false)
    fun setDrawerHintPending(pending: Boolean) = putBoolean(KEY_DRAWER_HINT, pending)
    fun isShapedDetailsEnabled(): Boolean = getBoolean(KEY_SHAPED_DETAILS, true)
    fun setShapedDetailsEnabled(enabled: Boolean) = putBoolean(KEY_SHAPED_DETAILS, enabled)
    fun getDetailOrder(): List<String> = getString(KEY_DETAIL_ORDER)?.split(",").orEmpty()
    fun setDetailOrder(order: List<String>) = putString(KEY_DETAIL_ORDER, order.joinToString(","))
    fun isLocationSceneEnabled(): Boolean = getBoolean(KEY_LOCATION_SCENE, true)
    fun setLocationSceneEnabled(enabled: Boolean) {
        putBoolean(KEY_LOCATION_SCENE, enabled)
        WeatherWidgetUpdater.updateAll(appContext)
    }

    fun isWeatherHapticsEnabled(): Boolean = getBoolean(KEY_WEATHER_HAPTICS, true)
    fun setWeatherHapticsEnabled(enabled: Boolean) = putBoolean(KEY_WEATHER_HAPTICS, enabled)

    fun getWeatherProvider(): String? = getString(KEY_WEATHER_PROVIDER, null)
    fun setWeatherProvider(id: String) = putString(KEY_WEATHER_PROVIDER, id)

    fun isFillGapsEnabled(): Boolean = getBoolean(KEY_WEATHER_FILL_GAPS, true)
    fun setFillGapsEnabled(enabled: Boolean) = putBoolean(KEY_WEATHER_FILL_GAPS, enabled)
    fun isEarthquakeAlertsEnabled(): Boolean = getBoolean(KEY_EARTHQUAKE_ALERTS, true)
    fun setEarthquakeAlertsEnabled(enabled: Boolean) = putBoolean(KEY_EARTHQUAKE_ALERTS, enabled)

    fun isWeatherExperimentalEnabled(): Boolean = isDeveloperModeEnabled()

    fun getSimulatedWeather(): WeatherSimulationPreset? =
        if (isWeatherExperimentalEnabled()) {
            WeatherSimulation.find(getString(KEY_DEBUG_SIMULATED_WEATHER, WeatherSimulation.OFF))
        } else {
            null
        }

    fun isDemoModeEnabled(): Boolean = isWeatherExperimentalEnabled() && getBoolean(KEY_DEBUG_DEMO_MODE, false)

    fun isApiFrozen(): Boolean = isWeatherExperimentalEnabled() && getBoolean(KEY_DEBUG_FREEZE_API, false)

    fun getSimulatedAlertId(): String? =
        if (isWeatherExperimentalEnabled()) getString(KEY_DEBUG_SIMULATED_ALERT, WeatherSimulation.OFF)?.takeIf { it != WeatherSimulation.OFF } else null

    fun getSimulatedTimeOfDay(): String? =
        if (isWeatherExperimentalEnabled()) getString(KEY_DEBUG_SIMULATED_TIME, "auto")?.takeIf { it != "auto" } else null

    fun getSimulatedScene(): String? =
        if (isWeatherExperimentalEnabled()) getString(KEY_DEBUG_SIMULATED_SCENE, "auto")?.takeIf { it != "auto" } else null

    fun getSimulatedRainId(): String? =
        if (isWeatherExperimentalEnabled()) getString(KEY_DEBUG_SIMULATED_RAIN, WeatherSimulation.OFF)?.takeIf { it != WeatherSimulation.OFF } else null

    fun isFireworksSimulated(): Boolean = isWeatherExperimentalEnabled() && getBoolean(KEY_DEBUG_SIMULATED_FIREWORKS, false)

    fun isSkyTrafficSimulated(): Boolean = isWeatherExperimentalEnabled() && getBoolean(KEY_DEBUG_SIMULATED_SKY_TRAFFIC, false)

    fun getSimulatedTempC(): Double? =
        if (isWeatherExperimentalEnabled()) getString(KEY_DEBUG_SIMULATED_TEMP, "auto")?.toDoubleOrNull() else null

    fun getWeatherOpenMeteoModel(): String? = getString(KEY_WEATHER_OPENMETEO_MODEL, null)?.takeIf { it.isNotBlank() }
    fun setWeatherOpenMeteoModel(model: String?) = putString(KEY_WEATHER_OPENMETEO_MODEL, model.orEmpty())

    fun getSearchEngine(): SearchEngine = SearchEngine.fromId(getString(KEY_SEARCH_ENGINE, null))
    fun setSearchEngine(engine: SearchEngine) = putString(KEY_SEARCH_ENGINE, engine.id)

    fun getWeatherApiKey(providerId: String): String? =
        keyPrefs.getString(weatherApiKeyName(providerId), null)?.takeIf { it.isNotBlank() }

    fun setWeatherApiKey(providerId: String, key: String?) =
        keyPrefs.edit().putString(weatherApiKeyName(providerId), key?.trim().orEmpty()).apply()

    fun getWeatherLogin(providerId: String): Pair<String, String>? {
        val email = keyPrefs.getString(weatherEmailName(providerId), null).orEmpty()
        val password = keyPrefs.getString(weatherPasswordName(providerId), null).orEmpty()
        return if (email.isBlank() || password.isEmpty()) null else email to password
    }

    fun setWeatherLogin(providerId: String, email: String, password: String) =
        keyPrefs.edit()
            .putString(weatherEmailName(providerId), email.trim())
            .putString(weatherPasswordName(providerId), password)
            .apply()

    fun getWeatherLocationMode(): String = getString(KEY_WEATHER_LOCATION_MODE, "device") ?: "device"
    fun setWeatherLocationMode(mode: String) = putString(KEY_WEATHER_LOCATION_MODE, mode)

    // Stored as "lat|lon|name".
    fun getWeatherManualLocation(): Triple<Double, Double, String>? {
        val parts = getString(KEY_WEATHER_MANUAL_LOCATION, null)?.split("|", limit = 3) ?: return null
        if (parts.size != 3) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lon = parts[1].toDoubleOrNull() ?: return null
        return Triple(lat, lon, parts[2])
    }

    fun setWeatherManualLocation(latitude: Double, longitude: Double, name: String) =
        putString(KEY_WEATHER_MANUAL_LOCATION, "$latitude|$longitude|${name.replace("|", " ")}")

    override fun getWeatherUnits(): String = getString(KEY_WEATHER_UNITS, WEATHER_UNITS_SYSTEM) ?: WEATHER_UNITS_SYSTEM
    fun setWeatherUnits(units: String) {
        putString(KEY_WEATHER_UNITS, units)
        WeatherWidgetUpdater.updateAll(appContext)
    }

    override fun getWindUnit(): String = getString(KEY_WEATHER_WIND_UNIT, WEATHER_UNITS_SYSTEM) ?: WEATHER_UNITS_SYSTEM
    fun setWindUnit(unit: String) = putString(KEY_WEATHER_WIND_UNIT, unit)

    override fun getPressureUnit(): String = getString(KEY_WEATHER_PRESSURE_UNIT, WEATHER_UNITS_SYSTEM) ?: WEATHER_UNITS_SYSTEM
    fun setPressureUnit(unit: String) = putString(KEY_WEATHER_PRESSURE_UNIT, unit)

    override fun getDistanceUnit(): String = getString(KEY_WEATHER_DISTANCE_UNIT, WEATHER_UNITS_SYSTEM) ?: WEATHER_UNITS_SYSTEM
    fun setDistanceUnit(unit: String) = putString(KEY_WEATHER_DISTANCE_UNIT, unit)

    override fun getPrecipitationUnit(): String = getString(KEY_WEATHER_PRECIPITATION_UNIT, WEATHER_UNITS_SYSTEM) ?: WEATHER_UNITS_SYSTEM
    fun setPrecipitationUnit(unit: String) = putString(KEY_WEATHER_PRECIPITATION_UNIT, unit)

    fun getWeatherIconStyle(): String = getString(KEY_WEATHER_ICON_STYLE, null) ?: WeatherIconStyle.Default.id
    fun setWeatherIconStyle(id: String) {
        putString(KEY_WEATHER_ICON_STYLE, id)
        WeatherWidgetUpdater.updateAll(appContext)
        WeatherWidgetUpdater.refreshPreview(appContext)
    }

    fun getWeatherShareTargets(): Set<String> = prefs.getStringSet(KEY_WEATHER_SHARE_TARGETS, null)?.toSet().orEmpty()
    fun setWeatherShareTarget(packageName: String, enabled: Boolean) {
        val targets = getWeatherShareTargets()
        prefs.edit().putStringSet(KEY_WEATHER_SHARE_TARGETS, if (enabled) targets + packageName else targets - packageName).apply()
    }

    fun isIslandDynamicInfo(): Boolean = getBoolean(KEY_ISLAND_DYNAMIC, false)
    fun setIslandDynamicInfo(enabled: Boolean) = putBoolean(KEY_ISLAND_DYNAMIC, enabled)

    fun isIslandShowIcon(): Boolean = getBoolean(KEY_ISLAND_SHOW_ICON, true)
    fun setIslandShowIcon(enabled: Boolean) = putBoolean(KEY_ISLAND_SHOW_ICON, enabled)

    fun isIslandShowTemp(): Boolean = getBoolean(KEY_ISLAND_SHOW_TEMP, true)
    fun setIslandShowTemp(enabled: Boolean) = putBoolean(KEY_ISLAND_SHOW_TEMP, enabled)

    fun isIslandShowFeelsLike(): Boolean = getBoolean(KEY_ISLAND_SHOW_FEELS_LIKE, false)
    fun setIslandShowFeelsLike(enabled: Boolean) = putBoolean(KEY_ISLAND_SHOW_FEELS_LIKE, enabled)

    fun isIslandShowRain(): Boolean = getBoolean(KEY_ISLAND_SHOW_RAIN, false)
    fun setIslandShowRain(enabled: Boolean) = putBoolean(KEY_ISLAND_SHOW_RAIN, enabled)

    fun isAmbientForecastEnabled(): Boolean = getBoolean(KEY_AMBIENT_FORECAST, true)

    fun isAmbientTimelineEnabled(): Boolean = getBoolean(KEY_AMBIENT_TIMELINE, false)

    fun setAmbientTimelineEnabled(enabled: Boolean) = putBoolean(KEY_AMBIENT_TIMELINE, enabled)

    fun isScreensaverAutoAnimateEnabled(): Boolean = getBoolean(KEY_SCREENSAVER_AUTO_ANIMATE, false)

    fun setScreensaverAutoAnimateEnabled(enabled: Boolean) = putBoolean(KEY_SCREENSAVER_AUTO_ANIMATE, enabled)

    fun setAmbientForecastEnabled(enabled: Boolean) = putBoolean(KEY_AMBIENT_FORECAST, enabled)

    // The low-end check runs once; its result is stored so later launches keep whatever the user ends up with.
    fun isCompatibilityMode(): Boolean {
        if (prefs.contains(KEY_COMPATIBILITY_MODE)) return getBoolean(KEY_COMPATIBILITY_MODE, false)
        val lowEnd = DeviceUtils.isLowEndDevice(appContext)
        prefs.edit().putBoolean(KEY_COMPATIBILITY_MODE, lowEnd).apply()
        return lowEnd
    }

    fun isCompatibilityFeatureEnabled(feature: CompatibilityFeature): Boolean = getBoolean(feature.key, true)

    fun setCompatibilityFeatureEnabled(feature: CompatibilityFeature, enabled: Boolean) {
        putBoolean(feature.key, enabled)
        CompatibilityMode.setFeature(feature, enabled)
    }

    fun setCompatibilityMode(enabled: Boolean) {
        putBoolean(KEY_COMPATIBILITY_MODE, enabled)
        CompatibilityMode.enabled.value = enabled
    }

    fun getWeatherRefreshMinutes(): Int = getInt(KEY_WEATHER_REFRESH_MINUTES, 60)
    fun setWeatherRefreshMinutes(minutes: Int) = putInt(KEY_WEATHER_REFRESH_MINUTES, minutes)

    fun aiApiKeyName(providerId: String) = "${KEY_AI_API_KEY}_$providerId"

    fun getAiProvider(): String = getString(KEY_AI_PROVIDER, AiProviders.OFF_ID) ?: AiProviders.OFF_ID
    fun setAiProvider(id: String) = putString(KEY_AI_PROVIDER, id)


    fun isAiAdviceAvailable(): Boolean {
        val provider = AiProviders.byId(getAiProvider())
        if (provider.isChatGpt) return com.sameerasw.overcast.weather.ai.ChatGptSession.ready(appContext)
        return !provider.isOff && (!provider.requiresApiKey || getAiApiKey(provider.id) != null)
    }

    fun getAiApiKey(providerId: String): String? =
        keyPrefs.getString(aiApiKeyName(providerId), null)?.takeIf { it.isNotBlank() }

    fun setAiApiKey(providerId: String, key: String?) =
        keyPrefs.edit().putString(aiApiKeyName(providerId), key?.trim().orEmpty()).apply()

    private fun aiModelKey(providerId: String): String =
        if (providerId == AiProviders.CHATGPT_ID) "${KEY_AI_MODEL}_${providerId}_${com.sameerasw.overcast.weather.ai.ChatGptSession.activeId(appContext).orEmpty()}"
        else "${KEY_AI_MODEL}_$providerId"

    fun getAiModel(providerId: String): String? =
        (if (providerId == AiProviders.CHATGPT_ID) keyPrefs.getString(aiModelKey(providerId), null) else getString(aiModelKey(providerId), null))?.takeIf { it.isNotBlank() }

    fun setAiModel(providerId: String, model: String?) {
        if (providerId == AiProviders.CHATGPT_ID) keyPrefs.edit().putString(aiModelKey(providerId), model?.trim().orEmpty()).apply()
        else putString(aiModelKey(providerId), model?.trim().orEmpty())
    }

    fun getAiBaseUrl(providerId: String): String? =
        getString("${KEY_AI_BASE_URL}_$providerId", null)?.takeIf { it.isNotBlank() }

    fun setAiBaseUrl(providerId: String, url: String?) = putString("${KEY_AI_BASE_URL}_$providerId", url?.trim().orEmpty())

    fun getAqiProvider(): String = getString(KEY_AQI_PROVIDER, AqiProviders.OPEN_METEO_ID) ?: AqiProviders.OPEN_METEO_ID
    fun setAqiProvider(id: String) = putString(KEY_AQI_PROVIDER, id)

    fun isMainSectionVisible(section: MainSection): Boolean = getBoolean(section.key, section.shownByDefault)
    fun setMainSectionVisible(section: MainSection, visible: Boolean) = putBoolean(section.key, visible)

    fun isMorningSummaryEnabled(): Boolean = getBoolean(KEY_MORNING_SUMMARY, true)
    fun setMorningSummaryEnabled(enabled: Boolean) = putBoolean(KEY_MORNING_SUMMARY, enabled)
    fun getMorningSummaryHour(): Int = getInt(KEY_MORNING_SUMMARY_HOUR, 7)
    fun setMorningSummaryHour(hour: Int) = putInt(KEY_MORNING_SUMMARY_HOUR, hour)
    fun isEveningSummaryEnabled(): Boolean = getBoolean(KEY_EVENING_SUMMARY, false)
    fun setEveningSummaryEnabled(enabled: Boolean) = putBoolean(KEY_EVENING_SUMMARY, enabled)
    fun getEveningSummaryHour(): Int = getInt(KEY_EVENING_SUMMARY_HOUR, 20)
    fun setEveningSummaryHour(hour: Int) = putInt(KEY_EVENING_SUMMARY_HOUR, hour)
    fun isRainAlertEnabled(): Boolean = getBoolean(KEY_RAIN_ALERT, false)
    fun setRainAlertEnabled(enabled: Boolean) = putBoolean(KEY_RAIN_ALERT, enabled)
    fun getWallpaperTheme(): String = getString(KEY_WALLPAPER_THEME, THEME_DARK) ?: THEME_DARK
    fun setWallpaperTheme(mode: String) = putString(KEY_WALLPAPER_THEME, mode)

    fun isWallpaperEffectsEnabled(): Boolean = getBoolean(KEY_WALLPAPER_EFFECTS, true)
    fun setWallpaperEffectsEnabled(enabled: Boolean) = putBoolean(KEY_WALLPAPER_EFFECTS, enabled)

    fun isWallpaperSmoothEnabled(): Boolean = getBoolean(KEY_WALLPAPER_SMOOTH, false)
    fun setWallpaperSmoothEnabled(enabled: Boolean) = putBoolean(KEY_WALLPAPER_SMOOTH, enabled)

    fun isWallpaperClockEnabled(): Boolean = getBoolean(KEY_WALLPAPER_CLOCK, false)
    fun setWallpaperClockEnabled(enabled: Boolean) = putBoolean(KEY_WALLPAPER_CLOCK, enabled)

    fun isWallpaperClockBehindScene(): Boolean = getBoolean(KEY_WALLPAPER_CLOCK_BEHIND_SCENE, false)
    fun setWallpaperClockBehindScene(enabled: Boolean) = putBoolean(KEY_WALLPAPER_CLOCK_BEHIND_SCENE, enabled)

    fun isSkyAlertEnabled(): Boolean = getBoolean(KEY_SKY_ALERT, false)
    fun setSkyAlertEnabled(enabled: Boolean) = putBoolean(KEY_SKY_ALERT, enabled)

    fun isSevereAlertEnabled(): Boolean = getBoolean(KEY_SEVERE_ALERT, true)
    fun setSevereAlertEnabled(enabled: Boolean) = putBoolean(KEY_SEVERE_ALERT, enabled)

    fun isEarthquakeNotificationEnabled(): Boolean = getBoolean(KEY_EARTHQUAKE_NOTIFICATION, isSevereAlertEnabled())
    fun setEarthquakeNotificationEnabled(enabled: Boolean) = putBoolean(KEY_EARTHQUAKE_NOTIFICATION, enabled)

    fun isOtherAlertEnabled(): Boolean = getBoolean(KEY_OTHER_ALERT, isSevereAlertEnabled())
    fun setOtherAlertEnabled(enabled: Boolean) = putBoolean(KEY_OTHER_ALERT, enabled)

    fun isAlertHapticsEnabled(): Boolean = getBoolean(KEY_ALERT_HAPTICS, false)
    fun setAlertHapticsEnabled(enabled: Boolean) = putBoolean(KEY_ALERT_HAPTICS, enabled)

    fun getConditionLevel(kind: ConditionKind): Int? =
        if (prefs.contains(kind.key)) getInt(kind.key).takeIf { it in kind.levels } else null

    fun setConditionLevel(kind: ConditionKind, level: Int?) {
        if (level == null) prefs.edit().remove(kind.key).apply() else putInt(kind.key, level)
    }

    fun getLastRainAlertMillis(): Long = prefs.getLong(KEY_LAST_RAIN_ALERT, 0L)
    fun setLastRainAlertMillis(millis: Long) = prefs.edit().putLong(KEY_LAST_RAIN_ALERT, millis).apply()

    fun getRadarProvider(): String = getString(KEY_RADAR_PROVIDER, RadarProviders.OFF_ID) ?: RadarProviders.OFF_ID
    fun setRadarProvider(id: String) = putString(KEY_RADAR_PROVIDER, id)
}
