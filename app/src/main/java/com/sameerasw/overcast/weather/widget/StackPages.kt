package com.sameerasw.overcast.weather.widget

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.aqi.AqiData

// Saved by name, so renaming one loses its place.
internal enum class StackPage(
    @param:StringRes val titleRes: Int,
    @param:DrawableRes val iconRes: Int,
    val shownByDefault: Boolean = true,
) {
    SUMMARY(R.string.widget_page_summary, R.drawable.rounded_info_24),
    HOURLY(R.string.widget_forecast_hourly, R.drawable.rounded_schedule_24),
    DAILY(R.string.widget_forecast_daily, R.drawable.rounded_calendar_today_24),
    BRIEF(R.string.ai_brief_title, R.drawable.rounded_auto_awesome_24),
    TREND(R.string.trend_title, R.drawable.rounded_show_chart_24),
    TILES(R.string.section_details, R.drawable.rounded_dashboard_24),
    AIR_QUALITY(R.string.aqi_title, R.drawable.rounded_air_24, shownByDefault = false),
    ACTIVITIES(R.string.activity_title, R.drawable.rounded_directions_run_24, shownByDefault = false),
    ASTRO(R.string.section_sun, R.drawable.rounded_wb_sunny_24, shownByDefault = false),
    RADAR(R.string.section_radar, R.drawable.rounded_radar_24, shownByDefault = false),
    SIMPLE(R.string.widget_page_simple, R.drawable.rounded_partly_cloudy_day_24, shownByDefault = false),
    TEMPERATURE(R.string.weather_units_temperature, R.drawable.rounded_thermostat_24, shownByDefault = false),
    NOW(R.string.guidance_now_good, R.drawable.rounded_format_size_24, shownByDefault = false),
    RAIN(R.string.widget_nowcast_description, R.drawable.rounded_rainy_24, shownByDefault = false),
    SUN(R.string.share_include_sun, R.drawable.rounded_sunset_24, shownByDefault = false),
}

internal data class StackPages(val visible: List<StackPage>, val hidden: List<StackPage>) {
    // A null marks where the hidden pages start.
    val entries: List<StackPage?> get() = visible + null + hidden

    fun toggle(page: StackPage): StackPages = when {
        page in hidden -> StackPages(visible + page, hidden - page)
        visible.size > 1 -> StackPages(visible - page, listOf(page) + hidden)
        else -> this
    }

    fun encode(): String = listOf(visible, hidden).joinToString(SECTION_SEPARATOR) { pages -> pages.joinToString(",") { it.name } }

    companion object {
        private const val SECTION_SEPARATOR = "|"

        val DEFAULT = StackPage.entries.partition { it.shownByDefault }.let { (visible, hidden) -> StackPages(visible, hidden) }

        fun from(entries: List<StackPage?>): StackPages {
            val visible = entries.takeWhile { it != null }.filterNotNull()
            val hidden = entries.drop(visible.size).filterNotNull()
            return if (visible.isEmpty()) StackPages(hidden.take(1), hidden.drop(1)) else StackPages(visible, hidden)
        }

        fun decode(value: String?): StackPages {
            if (value == null) return DEFAULT
            val sections = value.split(SECTION_SEPARATOR).map(::pagesIn)
            val hidden = sections.getOrNull(1).orEmpty()
            val visible = sections.first() - hidden.toSet()
            val (added, addedHidden) = (StackPage.entries - visible.toSet() - hidden.toSet()).partition { it.shownByDefault }
            return if ((visible + added).isEmpty()) DEFAULT else StackPages(visible + added, hidden + addedHidden)
        }

        private fun pagesIn(section: String): List<StackPage> =
            section.split(',').mapNotNull { name -> StackPage.entries.firstOrNull { it.name == name } }.distinct()
    }
}

internal fun stackPages(
    weather: WidgetWeather,
    chosen: List<StackPage>,
    aqi: AqiData?,
    radar: RadarPicture?,
): List<StackPage> = chosen.filter { page ->
    when (page) {
        StackPage.SUMMARY, StackPage.SIMPLE, StackPage.TEMPERATURE -> true
        StackPage.HOURLY -> weather.snapshot?.upcomingHours(weather.now).orEmpty().isNotEmpty()
        StackPage.DAILY -> weather.snapshot?.upcomingDays(weather.now).orEmpty().isNotEmpty()
        StackPage.BRIEF -> !weather.brief.isNullOrBlank()
        StackPage.TREND -> weather.snapshot?.upcomingHours(weather.now).orEmpty().size >= TREND_MIN_HOURS
        StackPage.TILES, StackPage.ASTRO, StackPage.NOW -> weather.snapshot != null
        StackPage.RAIN -> weather.snapshot?.extras?.minutely.orEmpty().any { it.timeMillis > weather.now }
        StackPage.SUN -> weather.snapshot?.let { nextSunEvents(it, weather.now) }.orEmpty().isNotEmpty()
        StackPage.AIR_QUALITY -> aqi?.aqi != null
        StackPage.RADAR -> radar != null
        StackPage.ACTIVITIES -> weather.snapshot?.upcomingHours(weather.now).orEmpty().isNotEmpty()
    }
}.ifEmpty { listOf(StackPage.SUMMARY) }
