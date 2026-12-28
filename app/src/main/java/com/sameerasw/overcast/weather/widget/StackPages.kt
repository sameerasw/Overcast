package com.sameerasw.overcast.weather.widget

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.sameerasw.overcast.R

// Saved by name, so renaming one loses its place.
internal enum class StackPage(@param:StringRes val titleRes: Int, @param:DrawableRes val iconRes: Int) {
    SUMMARY(R.string.widget_page_summary, R.drawable.rounded_thermostat_24),
    HOURLY(R.string.widget_forecast_hourly, R.drawable.rounded_schedule_24),
    DAILY(R.string.widget_forecast_daily, R.drawable.rounded_calendar_today_24),
    BRIEF(R.string.ai_brief_title, R.drawable.rounded_auto_awesome_24),
    TREND(R.string.trend_title, R.drawable.rounded_show_chart_24),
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

        val DEFAULT = StackPages(StackPage.entries, emptyList())

        fun from(entries: List<StackPage?>): StackPages {
            val visible = entries.takeWhile { it != null }.filterNotNull()
            val hidden = entries.drop(visible.size).filterNotNull()
            return if (visible.isEmpty()) StackPages(hidden.take(1), hidden.drop(1)) else StackPages(visible, hidden)
        }

        fun decode(value: String?): StackPages {
            if (value == null) return DEFAULT
            val sections = value.split(SECTION_SEPARATOR).map(::pagesIn)
            val hidden = sections.getOrNull(1).orEmpty()
            val saved = sections.first() - hidden.toSet()
            val visible = saved + (StackPage.entries - saved.toSet() - hidden.toSet())
            return if (visible.isEmpty()) DEFAULT else StackPages(visible, hidden)
        }

        private fun pagesIn(section: String): List<StackPage> =
            section.split(',').mapNotNull { name -> StackPage.entries.firstOrNull { it.name == name } }.distinct()
    }
}

internal fun stackPages(weather: WidgetWeather, chosen: List<StackPage>): List<StackPage> = chosen.filter { page ->
    when (page) {
        StackPage.SUMMARY -> true
        StackPage.HOURLY -> weather.snapshot?.upcomingHours(weather.now).orEmpty().isNotEmpty()
        StackPage.DAILY -> weather.snapshot?.upcomingDays(weather.now).orEmpty().isNotEmpty()
        StackPage.BRIEF -> !weather.brief.isNullOrBlank()
        StackPage.TREND -> weather.snapshot?.upcomingHours(weather.now).orEmpty().size >= TREND_MIN_HOURS
    }
}.ifEmpty { listOf(StackPage.SUMMARY) }
