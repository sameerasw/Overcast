package com.sameerasw.overcast.weather.island

import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherTime
import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateFormat
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.alerts.AlertTiming
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.island.sdk.BriefCardPayload
import com.sameerasw.island.sdk.IslandAction
import com.sameerasw.island.sdk.IslandActionType
import com.sameerasw.island.sdk.IslandCellPayload
import com.sameerasw.island.sdk.IslandExpandedPayload
import com.sameerasw.island.sdk.IslandInteractionsPayload
import com.sameerasw.island.sdk.IslandItemPayload
import com.sameerasw.island.sdk.IslandLinePayload
import com.sameerasw.island.sdk.IslandOptionPayload
import com.sameerasw.island.sdk.IslandPayload
import com.sameerasw.island.sdk.IslandPlacement
import com.sameerasw.island.sdk.IslandTone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WeatherIslandContent(val payload: IslandPayload, val assets: Map<String, Bitmap>)

object WeatherIslandPayload {
    const val ITEM_KEY = "weather"
    const val BRIEF_TARGET = "brief"

    private const val PRIORITY = 58
    private const val PRIORITY_ALERT = 48
    private const val HEIGHT_DP = 304
    private const val HEIGHT_ALERT_DP = 378

    fun severeAlert(snapshot: WeatherSnapshot): WeatherAlert? =
        snapshot.activeAlerts().filter { it.isUrgent }.maxByOrNull { it.level }

    fun build(context: Context, settings: SettingsRepository, snapshot: WeatherSnapshot?, latitude: Double? = null): WeatherIslandContent {
        if (snapshot == null) return WeatherIslandContent(IslandPayload(options = options(context, settings)), emptyMap())
        val unit = WeatherUnits.from(settings).temperature
        val style = WeatherIconPacks.resolve(context, settings.getWeatherIconStyle())
        val alert = severeAlert(snapshot)
        val temperature = WeatherFormat.temperature(snapshot.tempC, unit)

        val insight = if (snapshot != null && settings.isIslandDynamicInfo()) {
            WeatherIslandInsights.pick(context, style, snapshot, WeatherUnits.from(settings), latitude, System.currentTimeMillis())
        } else {
            null
        }

        val assets = HashMap<String, Bitmap>()
        val conditionArt = style.art(snapshot.condition, snapshot.isDay)
        val rainArt = style.art(WeatherDetailSlot.RAIN_CHANCE)
        fun toneOf(art: WeatherIconArt) = if (art.tintable) IslandTone.ACCENT else IslandTone.NONE
        val insightIconId = insight?.let { picked ->
            "insight.${picked.icon.key}".also { id -> WeatherIslandIcons.bitmap(context, picked.icon)?.let { assets[id] = it } }
        }
        val iconId = if (alert != null) {
            WeatherIslandIcons.bitmap(context, WeatherIconArt.Resource(R.drawable.rounded_warning_24, tintable = true))?.also { assets[ICON_ALERT] = it }
            ICON_ALERT
        } else {
            val id = "condition.${WeatherIconSlot.of(snapshot.condition, snapshot.isDay).name}"
            WeatherIslandIcons.bitmap(context, conditionArt)?.also { assets[id] = it }
            id
        }
        val tone = if (alert != null) IslandTone.ALERT else toneOf(insight?.icon ?: conditionArt)

        val lineEnd = if (alert != null) {
            AlertTiming.label(context, alert) ?: temperature
        } else {
            listOf(temperature, localizedConditionText(context, snapshot)).filter { it.isNotBlank() }.joinToString(" · ")
        }

        val item = IslandItemPayload(
            key = ITEM_KEY,
            priority = PRIORITY,
            priorityOverride = PRIORITY_ALERT.takeIf { alert != null },
            placement = IslandPlacement.DYNAMIC,
            compact = if (insight != null && insightIconId != null) {
                insightCells(insight, insightIconId, tone)
            } else {
                compactCells(context, settings, snapshot, iconId, tone, temperature, unit)
            },
            line = IslandLinePayload(
                start = insight?.title ?: alert?.event ?: DemoMode.name(snapshot.locationName),
                end = insight?.detail ?: lineEnd,
                iconId = insightIconId ?: iconId,
                tone = tone,
            ),
            expanded = IslandExpandedPayload(heightDp = if (alert != null) HEIGHT_ALERT_DP else HEIGHT_DP),
            interactions = IslandInteractionsPayload(
                onTap = IslandAction(IslandActionType.EXPAND_ITEM, BRIEF_TARGET),
                onLongPress = IslandAction(IslandActionType.OPEN_APP),
                onExpandedTap = IslandAction(IslandActionType.OPEN_APP),
            ),
        )
        val trailingId = if (alert != null) ICON_ALERT else RAIN_ICON.takeIf { snapshot.chanceOfRain != null }
        if (alert == null && trailingId != null) {
            WeatherIslandIcons.bitmap(context, rainArt)?.also { assets[RAIN_ICON] = it }
        }
        val card = BriefCardPayload(
            key = ITEM_KEY,
            title = temperature,
            subtitle = insight?.title ?: alert?.event ?: localizedConditionText(context, snapshot),
            iconId = iconId,
            tone = toneOf(conditionArt),
            trailingIconId = insightIconId ?: trailingId,
            trailingText = insight?.short ?: snapshot.chanceOfRain?.let { "$it%".localized() }.takeIf { alert == null && trailingId != null },
            trailingTone = if (alert != null) IslandTone.ALERT else toneOf(insight?.icon ?: rainArt),
            pageHeightDp = if (alert != null) HEIGHT_ALERT_DP else HEIGHT_DP,
            drawsContent = true,
        )
        return WeatherIslandContent(IslandPayload(items = listOf(item), briefCards = listOf(card), options = options(context, settings)), assets)
    }

    const val OPTION_DYNAMIC = "compact.dynamic"
    const val OPTION_ICON = "compact.icon"
    const val OPTION_TEMP = "compact.temp"
    const val OPTION_FEELS = "compact.feels"
    const val OPTION_RAIN = "compact.rain"

    private fun options(context: Context, settings: SettingsRepository) = listOf(
        IslandOptionPayload(OPTION_DYNAMIC, context.getString(R.string.island_dynamic_info), settings.isIslandDynamicInfo()),
        IslandOptionPayload(OPTION_ICON, context.getString(R.string.island_show_icon), settings.isIslandShowIcon()),
        IslandOptionPayload(OPTION_TEMP, context.getString(R.string.island_show_temperature), settings.isIslandShowTemp()),
        IslandOptionPayload(OPTION_FEELS, context.getString(R.string.island_show_feels_like), settings.isIslandShowFeelsLike()),
        IslandOptionPayload(OPTION_RAIN, context.getString(R.string.island_show_rain), settings.isIslandShowRain()),
    )

    private fun insightCells(insight: IslandInsight, iconId: String, tone: String): List<IslandCellPayload> = listOf(
        IslandCellPayload(key = "weather.icon", iconId = iconId, tone = tone),
        IslandCellPayload(key = "weather.insight", text = insight.short, tone = IslandTone.NONE),
    )

    private fun compactCells(
        context: Context,
        settings: SettingsRepository,
        snapshot: WeatherSnapshot,
        iconId: String,
        tone: String,
        temperature: String,
        unit: TemperatureUnit,
    ): List<IslandCellPayload> {
        val cells = ArrayList<IslandCellPayload>()
        val showTemp = settings.isIslandShowTemp()
        val showFeels = settings.isIslandShowFeelsLike()
        val showRain = settings.isIslandShowRain() && snapshot.chanceOfRain != null
        if (settings.isIslandShowIcon() || !(showTemp || showFeels || showRain)) {
            cells += IslandCellPayload(key = "weather.icon", iconId = iconId, tone = tone)
        }
        if (showTemp) {
            cells += IslandCellPayload(key = "weather.temp", text = temperature, tone = IslandTone.NONE)
        }
        if (showFeels) {
            val feels = context.getString(R.string.island_feels_like_short, WeatherFormat.temperature(snapshot.feelsLikeC, unit))
            cells += IslandCellPayload(key = "weather.feels", text = feels, tone = IslandTone.NONE)
        }
        if (showRain) {
            cells += IslandCellPayload(key = "weather.rain", text = "${snapshot.chanceOfRain}%".localized(), tone = IslandTone.ACCENT)
        }
        return cells
    }

    private const val ICON_ALERT = "alert"
    private const val RAIN_ICON = "rain"

    fun formatTime(context: Context, millis: Long): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        return WeatherTime.formatter(pattern).format(Date(millis))
    }
}
