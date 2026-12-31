package com.sameerasw.overcast.weather.effects

import android.content.Context
import com.sameerasw.overcast.R

import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.MinutelyPrecipitation
import com.sameerasw.overcast.weather.Nowcast
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.Clouds
import com.sameerasw.overcast.weather.model.AlertKind
import com.sameerasw.overcast.weather.model.AlertSeverity
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.Fog
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.Hail
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.Lightning
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.Rain
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.Snow
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.Stars
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer.SunGlow

class WeatherSimulationPreset(val id: String, val label: String, val spec: WeatherEffectSpec)

class RainSimulationPreset(val id: String, val label: String, val mm: List<Double>)

class AlertSimulationPreset(val id: String, val label: String, val severities: List<AlertSeverity>)

val AlertKind.label: String get() = name.lowercase().replaceFirstChar(Char::uppercase)

fun AlertKind.label(context: Context): String = context.getString(
    when (this) {
        AlertKind.EARTHQUAKE -> R.string.alert_kind_earthquake
        AlertKind.TORNADO -> R.string.alert_kind_tornado
        AlertKind.COASTAL -> R.string.alert_kind_coastal
        AlertKind.HURRICANE -> R.string.alert_kind_hurricane
        AlertKind.AVALANCHE -> R.string.alert_kind_avalanche
        AlertKind.FIRE -> R.string.alert_kind_fire
        AlertKind.WINTER -> R.string.alert_kind_winter
        AlertKind.THUNDERSTORM -> R.string.alert_kind_thunderstorm
        AlertKind.FLOOD -> R.string.alert_kind_flood
        AlertKind.DUST -> R.string.alert_kind_dust
        AlertKind.FOG -> R.string.alert_kind_fog
        AlertKind.RAIN -> R.string.alert_kind_rain
        AlertKind.HEAT -> R.string.alert_kind_heat
        AlertKind.COLD -> R.string.alert_kind_cold
        AlertKind.WIND -> R.string.alert_kind_wind
        AlertKind.OTHER -> R.string.alert_kind_other
    },
)

object WeatherSimulation {
    const val OFF = "off"
    private const val EVENING_MS = 150 * 60_000L

    val alertPresets = listOf(
        AlertSimulationPreset(OFF, "Off", emptyList()),
        AlertSimulationPreset("minor", "Minor", listOf(AlertSeverity.MINOR)),
        AlertSimulationPreset("moderate", "Moderate", listOf(AlertSeverity.MODERATE)),
        AlertSimulationPreset("severe", "Severe", listOf(AlertSeverity.SEVERE)),
        AlertSimulationPreset("extreme", "Extreme", listOf(AlertSeverity.EXTREME)),
        AlertSimulationPreset("unknown", "Unknown", listOf(AlertSeverity.UNKNOWN)),
        AlertSimulationPreset(
            "all",
            "All severities",
            listOf(AlertSeverity.EXTREME, AlertSeverity.SEVERE, AlertSeverity.MODERATE, AlertSeverity.MINOR),
        ),
    )

    fun alertsFor(id: String?, now: Long, context: Context? = null): List<WeatherAlert>? {
        val preset = alertPresets.firstOrNull { it.id == id && it.id != OFF } ?: return null
        return preset.severities.map { severity ->
            val name = severity.name.lowercase().replaceFirstChar { it.uppercase() }
            WeatherAlert(
                id = "sim_${severity.name}",
                event = context?.getString(R.string.simulation_alert_event, severityLabel(context, severity)) ?: "$name weather alert",
                headline = context?.getString(R.string.simulation_alert_headline, severityLabel(context, severity)) ?: "$name weather alert in effect for your area",
                severity = severity,
                description = context?.getString(R.string.simulation_alert_description, severityLabel(context, severity)) ?: "Simulated ${severity.name.lowercase()} alert for testing how alerts are shown.",
                effectiveMillis = now,
                expiresMillis = now + 6 * 60 * 60_000L,
            )
        }
    }

    fun alertOf(kind: AlertKind, now: Long, context: Context? = null): WeatherAlert = WeatherAlert(
        id = "sim_${kind.name}",
        event = context?.getString(R.string.simulation_kind_event, kind.label(context)) ?: "${kind.label} warning",
        headline = context?.getString(R.string.simulation_kind_headline, kind.label(context)) ?: "${kind.label} warning in effect for your area",
        severity = if (kind == AlertKind.TORNADO || kind == AlertKind.HURRICANE) AlertSeverity.EXTREME else AlertSeverity.SEVERE,
        description = context?.getString(R.string.simulation_kind_description, kind.label(context)) ?: "Simulated ${kind.label.lowercase()} alert for testing how alerts are shown.",
        effectiveMillis = now,
        expiresMillis = now + 60 * 60_000L,
        knownKind = kind,
    )

    val rainPresets = listOf(
        RainSimulationPreset(OFF, "Off", emptyList()),
        RainSimulationPreset("starting", "Starting soon", List(5) { 0.0 } + List(4) { 0.3 } + List(8) { 1.0 } + List(7) { 0.5 }),
        RainSimulationPreset("raining", "Raining now", List(6) { 1.2 } + List(10) { 0.4 } + List(8) { 0.0 }),
        RainSimulationPreset("stopping", "Stopping soon", listOf(0.9, 0.4, 0.2) + List(21) { 0.0 }),
        RainSimulationPreset("heavy", "Heavy later", List(8) { 0.0 } + listOf(0.3, 0.8, 1.6, 2.4, 3.2, 4.0, 4.0, 3.0, 2.2, 1.4) + List(6) { 0.4 }),
    )

    fun rainFor(snapshot: WeatherSnapshot, id: String?, now: Long): WeatherSnapshot {
        val preset = rainPresets.firstOrNull { it.id == id && it.id != OFF } ?: return snapshot
        val first = now - now % Nowcast.SLOT_MS
        val minutely = preset.mm.mapIndexed { index, mm -> MinutelyPrecipitation(first + index * Nowcast.SLOT_MS, mm) }
        return snapshot.copy(extras = (snapshot.extras ?: WeatherExtras()).copy(minutely = minutely))
    }

    val presets = listOf(
        WeatherSimulationPreset(OFF, "Off", WeatherEffectSpec.None),
        preset("sunny", "Sunny", SunGlow(1f)),
        preset("clear_night", "Clear night", Stars(1f)),
        preset("partly_cloudy", "Partly cloudy", SunGlow(0.5f), Clouds(0.4f)),
        preset("partly_cloudy_night", "Partly cloudy night", Stars(0.4f), Clouds(0.4f)),
        preset("cloudy", "Cloudy", Clouds(0.85f)),
        preset("overcast", "Overcast", Clouds(1f)),
        preset("light_fog", "Light fog", Fog(0.5f)),
        preset("fog", "Dense fog", Fog(1f)),
        preset("drizzle", "Drizzle", Clouds(0.5f), Rain(0.3f, 0f)),
        preset("rain", "Rain", Clouds(0.6f), Rain(0.6f, 0.1f)),
        preset("heavy_rain", "Heavy rain", Clouds(0.8f), Rain(1f, 0.2f)),
        preset("windy_rain", "Windy rain", Clouds(0.7f), Rain(0.8f, 0.6f)),
        preset("sleet", "Sleet", Rain(0.45f, 0.1f), Snow(0.4f)),
        preset("light_snow", "Light snow", Clouds(0.4f), Snow(0.35f)),
        preset("snow", "Snow", Clouds(0.4f), Snow(0.75f)),
        preset("blizzard", "Blizzard", Clouds(0.9f), Snow(1f), Fog(0.5f)),
        preset("hail", "Hail", Clouds(0.6f), Hail(0.8f)),
        preset("thunderstorm", "Thunderstorm", Clouds(0.9f), Rain(0.8f, 0.2f), Lightning(1f)),
        preset("dry_lightning", "Dry lightning", Clouds(0.7f), Lightning(1f)),
        preset("everything", "Everything", Clouds(1f), Rain(1f, 0.4f), Snow(1f), Hail(1f), Lightning(1f)),
    )

    fun apply(snapshot: WeatherSnapshot, preset: WeatherSimulationPreset, context: Context? = null): WeatherSnapshot =
        snapshot.copy(
            condition = conditionOf(preset.spec),
            conditionText = context?.let { label(it, preset) } ?: preset.label,
            conditionTextLanguage = context?.resources?.configuration?.locales?.get(0)?.language ?: "en",
            isDay = preset.spec.layers.none { it is Stars },
        )

    fun withTimeOfDay(snapshot: WeatherSnapshot, override: String?): WeatherSnapshot =
        if (override == null) snapshot else snapshot.copy(isDay = override != "night" && override != "evening")

    fun timeFor(snapshot: WeatherSnapshot?, override: String?, clock: Long): Long {
        val rise = snapshot?.extras?.sunriseMillis
        val set = snapshot?.extras?.sunsetMillis
        if (override == null || rise == null || set == null) return clock
        val day = 24 * 60 * 60_000L
        val shift = Math.floorDiv(clock - rise, day) * day
        val r = rise + shift
        val s = set + shift
        return when (override) {
            "dawn" -> r
            "day" -> (r + s) / 2
            "dusk" -> s
            "evening" -> s + EVENING_MS
            else -> (s + r + day) / 2
        }
    }

    private fun conditionOf(spec: WeatherEffectSpec): WeatherCondition {
        val layers = spec.layers
        val rain = layers.filterIsInstance<Rain>().firstOrNull()
        return when {
            layers.any { it is Lightning } -> WeatherCondition.THUNDERSTORM
            layers.any { it is Hail } -> WeatherCondition.HAIL
            layers.any { it is Snow } && rain != null -> WeatherCondition.SLEET
            layers.any { it is Snow } -> WeatherCondition.SNOW
            rain != null -> if (rain.intensity >= 0.9f) WeatherCondition.HEAVY_RAIN else if (rain.intensity > 0.4f) WeatherCondition.RAIN else WeatherCondition.DRIZZLE
            layers.any { it is Fog } -> WeatherCondition.FOG
            layers.any { it is Clouds && it.intensity > 0.7f } -> WeatherCondition.CLOUDY
            layers.any { it is Clouds } -> WeatherCondition.PARTLY_CLOUDY
            else -> WeatherCondition.CLEAR
        }
    }

    fun find(id: String?): WeatherSimulationPreset? = presets.firstOrNull { it.id == id && it.id != OFF }

    private fun preset(id: String, label: String, vararg layers: WeatherEffectLayer) =
        WeatherSimulationPreset(id, label, WeatherEffectSpec(layers.toList()))

    fun label(context: Context, preset: WeatherSimulationPreset): String = context.getString(
        when (preset.id) {
            "off" -> R.string.simulation_weather_off
            "sunny" -> R.string.simulation_weather_sunny
            "clear_night" -> R.string.simulation_weather_clear_night
            "partly_cloudy" -> R.string.simulation_weather_partly_cloudy
            "partly_cloudy_night" -> R.string.simulation_weather_partly_cloudy_night
            "cloudy" -> R.string.simulation_weather_cloudy
            "overcast" -> R.string.simulation_weather_overcast
            "light_fog" -> R.string.simulation_weather_light_fog
            "fog" -> R.string.simulation_weather_fog
            "drizzle" -> R.string.simulation_weather_drizzle
            "rain" -> R.string.simulation_weather_rain
            "heavy_rain" -> R.string.simulation_weather_heavy_rain
            "windy_rain" -> R.string.simulation_weather_windy_rain
            "sleet" -> R.string.simulation_weather_sleet
            "light_snow" -> R.string.simulation_weather_light_snow
            "snow" -> R.string.simulation_weather_snow
            "blizzard" -> R.string.simulation_weather_blizzard
            "hail" -> R.string.simulation_weather_hail
            "thunderstorm" -> R.string.simulation_weather_thunderstorm
            "dry_lightning" -> R.string.simulation_weather_dry_lightning
            "everything" -> R.string.simulation_weather_everything
            else -> return preset.label
        },
    )

    fun severityLabel(context: Context, severity: AlertSeverity): String = context.getString(
        when (severity) {
            AlertSeverity.MINOR -> R.string.simulation_alert_minor
            AlertSeverity.MODERATE -> R.string.simulation_alert_moderate
            AlertSeverity.SEVERE -> R.string.simulation_alert_severe
            AlertSeverity.EXTREME -> R.string.simulation_alert_extreme
            AlertSeverity.UNKNOWN -> R.string.simulation_alert_unknown
        },
    )

    fun label(context: Context, preset: RainSimulationPreset): String = context.getString(
        when (preset.id) {
            OFF -> R.string.simulation_weather_off
            "starting" -> R.string.nowcast_title_starting
            "raining" -> R.string.nowcast_title_raining
            "stopping" -> R.string.nowcast_title_stopping
            "heavy" -> R.string.simulation_rain_heavy_later
            else -> return preset.label
        },
    )

    fun label(context: Context, preset: AlertSimulationPreset): String = when (preset.id) {
        OFF -> context.getString(R.string.simulation_weather_off)
        "all" -> context.getString(R.string.simulation_alert_all)
        else -> preset.severities.firstOrNull()?.let { severityLabel(context, it) } ?: preset.label
    }
}
