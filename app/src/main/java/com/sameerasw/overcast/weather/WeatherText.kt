package com.sameerasw.overcast.weather

import android.content.Context
import androidx.annotation.StringRes
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.AemetProvider
import com.sameerasw.overcast.weather.provider.ImdData
import com.sameerasw.overcast.weather.provider.ImdProvider

@StringRes
internal fun conditionLabelRes(condition: WeatherCondition): Int = when (condition) {
    WeatherCondition.CLEAR -> R.string.condition_clear
    WeatherCondition.PARTLY_CLOUDY -> R.string.condition_partly_cloudy
    WeatherCondition.CLOUDY -> R.string.condition_cloudy
    WeatherCondition.FOG -> R.string.condition_fog
    WeatherCondition.DRIZZLE -> R.string.condition_drizzle
    WeatherCondition.RAIN -> R.string.condition_rain
    WeatherCondition.HEAVY_RAIN -> R.string.condition_heavy_rain
    WeatherCondition.SLEET -> R.string.condition_sleet
    WeatherCondition.SNOW -> R.string.condition_snow
    WeatherCondition.HAIL -> R.string.condition_hail
    WeatherCondition.THUNDERSTORM -> R.string.condition_thunderstorm
    WeatherCondition.UNKNOWN -> R.string.condition_unknown
}

internal fun conditionLabel(context: Context, condition: WeatherCondition): String = context.getString(conditionLabelRes(condition))

// Keep the provider wording for languages without localized condition resources.
internal fun localizedConditionText(context: Context, snapshot: WeatherSnapshot): String =
    localizedConditionText(context, snapshot.condition, snapshot.conditionText, snapshot.conditionTextLanguage ?: "und")

internal fun localizedConditionText(context: Context, condition: WeatherCondition, text: String, sourceLanguage: String? = null): String {
    val language = context.resources.configuration.locales[0].language
    // Known snow descriptions retain their intensity even when read from an older cache.
    if (language in setOf("ru", "uk") && text.trim().lowercase(java.util.Locale.ROOT) in
        setOf("light snow", "небольшой снег", "невеликий сніг")
    ) return context.getString(R.string.condition_light_snow)
    if (language != "ru" && language != "uk") {
        return if (sourceLanguage != null && sourceLanguage != language) conditionLabel(context, condition) else text
    }
    if (text.contains("overcast", ignoreCase = true)) return context.getString(R.string.condition_overcast)
    val description = when (text.trim().lowercase(java.util.Locale.ROOT)) {
        "clear sky" -> R.string.condition_clear_sky
        "mainly clear" -> R.string.condition_mainly_clear
        "mostly clear" -> R.string.condition_mostly_clear
        "mostly cloudy" -> R.string.condition_mostly_cloudy
        "light fog" -> R.string.condition_light_fog
        "light rain" -> R.string.condition_light_rain
        "light snow" -> R.string.condition_light_snow
        "heavy snow" -> R.string.condition_heavy_snow
        "snow grains" -> R.string.condition_snow_grains
        "rain showers" -> R.string.condition_rain_showers
        "violent rain showers" -> R.string.condition_violent_rain_showers
        "snow showers" -> R.string.condition_snow_showers
        "thunderstorm with hail" -> R.string.condition_thunderstorm_hail
        "freezing drizzle" -> R.string.condition_freezing_drizzle
        "freezing rain" -> R.string.condition_freezing_rain
        "ice pellets" -> R.string.condition_ice_pellets
        "flurries" -> R.string.condition_flurries
        "unknown" -> R.string.condition_unknown
        else -> null
    }
    if (description != null) return context.getString(description)
    if (sourceLanguage != null && sourceLanguage != language) return conditionLabel(context, condition)
    // Keep detailed descriptions supplied in the current language.
    if (text.any { it in '\u0400'..'\u04ff' }) return text
    if (condition == WeatherCondition.UNKNOWN && text.matches(Regex("Weather -?[0-9]+", RegexOption.IGNORE_CASE))) {
        return context.getString(R.string.condition_unknown)
    }
    return if (condition == WeatherCondition.UNKNOWN && text.isNotBlank()) text else conditionLabel(context, condition)
}

internal fun localizedWeatherErrorDetail(context: Context, detail: String): String =
    when (detail) {
        "NWS only covers the United States" -> context.getString(R.string.weather_error_nws_region)
        AemetProvider.OUTSIDE_SPAIN -> context.getString(R.string.weather_error_aemet_region)
        AemetProvider.NO_MUNICIPALITY -> context.getString(R.string.weather_error_aemet_no_municipality)
        AemetProvider.OUTDATED_FORECAST -> context.getString(R.string.weather_error_outdated_forecast)
        ImdProvider.OUTSIDE_INDIA -> context.getString(R.string.weather_error_imd_region)
        ImdProvider.NO_FORECAST -> context.getString(R.string.weather_error_imd_no_forecast)
        ImdData.INVALID_RESPONSE -> context.getString(R.string.weather_error_invalid_response)
        else -> detail
    }
