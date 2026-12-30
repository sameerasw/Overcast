package com.sameerasw.overcast.weather.widget

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.theme.SystemFontState
import kotlin.math.sqrt

internal const val TREND_HOURS = 24
internal const val TREND_MIN_HOURS = 4
private const val MAX_DAY_ROWS = 10
private const val BITMAP_BYTES_PER_PIXEL = 6f
private const val ORIENTATIONS = 2
private const val BITMAP_BUDGET_SHARE = 0.8f
private const val MIN_PAGE_SCALE = 0.4f
private const val SNAP_BITMAP_BUDGET = 12f * 1024 * 1024
private const val CLOCK_BITMAP_BYTES = 3f * 1024 * 1024
private val DAILY_LIST_MIN_HEIGHT = 150.dp
private val DAILY_LIST_MIN_WIDTH = 170.dp
private val DAY_ROW_HEIGHT = 32.dp
private val HEADER_HEIGHT = 20.dp
private val HEADER_GAP = 8.dp
private val HEADED_MIN_HEIGHT = 100.dp

// Launchers limit the bitmap memory of a plain list, so its pages are drawn smaller when there are many or they are large.
internal val LocalPageScale = staticCompositionLocalOf { 1f }

internal fun pageBitmapScale(screenPixels: Float, pagePixels: Float, pages: Int): Float =
    bitmapScale(screenPixels * BITMAP_BYTES_PER_PIXEL / ORIENTATIONS * BITMAP_BUDGET_SHARE, pagePixels, pages)

// The rest of the system's 20 MB goes to the background, the clock and the smaller pictures.
internal fun snapBitmapScale(pagePixels: Float, pages: Int, hasClock: Boolean = false): Float =
    bitmapScale(SNAP_BITMAP_BUDGET - if (hasClock) CLOCK_BITMAP_BYTES else 0f, pagePixels, pages)

// How many pictures as large as the widget each page adds up to.
internal fun fullPictures(pages: List<StackPage>, height: Dp): Int = pages.sumOf { page ->
    when (page) {
        StackPage.TILES -> 2
        StackPage.TREND, StackPage.RADAR, StackPage.BRIEF, StackPage.RAIN -> 1
        StackPage.DAILY -> if (height >= DAILY_LIST_MIN_HEIGHT) 1 else 0
        else -> 0
    }
}

private fun bitmapScale(budget: Float, pagePixels: Float, pages: Int): Float =
    sqrt(budget / (pagePixels * 4f * pages).coerceAtLeast(1f)).coerceIn(MIN_PAGE_SCALE, 1f)

@Composable
internal fun pageDensity(): Float = LocalContext.current.resources.displayMetrics.density * LocalPageScale.current

internal class PageArea(size: DpSize, spacing: Dp) {
    val padding = size.fitSpacing(spacing)
    val side = sidePadding(padding)
    val width = (size.width - side * 2).coerceAtLeast(1.dp)
    val height = (size.height - padding * 2).coerceAtLeast(1.dp)
}

internal fun dailyRows(width: Dp, height: Dp, days: Int): Int? {
    if (width < DAILY_LIST_MIN_WIDTH || height < DAILY_LIST_MIN_HEIGHT) return null
    return (height / DAY_ROW_HEIGHT).toInt().coerceAtMost(minOf(MAX_DAY_ROWS, days)).takeIf { it >= 3 }
}

private fun dayRanges(context: Context, weather: WidgetWeather): List<Pair<DayRange, ForecastItem>> {
    val days = weather.snapshot?.upcomingDays(weather.now).orEmpty()
    return days.zip(dailyItems(context, weather)) { day, item ->
        DayRange(item.label, day.lowC, day.highC, item.secondary.orEmpty(), item.primary) to item
    }
}

@Composable
internal fun DailyPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val area = PageArea(LocalSize.current, spacing)
    val days = remember(weather) { dayRanges(context, weather) }
    val rows = dailyRows(area.width, area.height, days.size)
    if (rows == null) {
        ForecastBody(days.map { it.second }, context.getString(R.string.widget_weather_empty), mode, spacing)
        return
    }
    val density = pageDensity()
    val shown = days.take(rows)
    val rowHeight = (area.height / rows).coerceAtMost(DAY_ROW_HEIGHT * 1.5f)
    val iconSize = (rowHeight * 0.7f).coerceIn(18.dp, 28.dp)
    val textPx = (rowHeight.value * 0.42f).coerceIn(12f, 16f) * density * context.widgetFontScale
    val shadow = mode == WidgetBackground.NONE
    val list = remember(weather, rows, area.width, rowHeight, textPx, shadow, SystemFontState.enabled) {
        dailyRanges(
            context, shown.map { it.first }, (area.width.value * density).toInt(), rowHeight.value * density,
            iconSize.value * density, textPx, density, shadow,
        )
    }
    Box(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = area.side, vertical = area.padding),
        contentAlignment = Alignment.CenterStart,
    ) {
        BitmapImage(list.bitmap, shown.joinToString { (day, _) -> "${day.label} ${day.highText} ${day.lowText}" }, widgetTextTint(mode), density)
        Column(modifier = GlanceModifier.padding(start = (list.iconStartPx / density).dp)) {
            shown.forEach { (_, item) ->
                Box(modifier = GlanceModifier.size(iconSize, rowHeight), contentAlignment = Alignment.Center) {
                    Image(
                        provider = item.icon.imageProvider(iconSize),
                        contentDescription = null,
                        colorFilter = if (item.icon.tintable) ColorFilter.tint(widgetTextColor(mode)) else null,
                        modifier = GlanceModifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@Composable
internal fun TrendPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val density = pageDensity()
    val shadow = mode == WidgetBackground.NONE
    val textPx = 13f * LocalSize.current.textScale(DpSize(300.dp, 150.dp)) * density * context.widgetFontScale
    val title = context.getString(R.string.trend_title)
    HeadedPage(R.drawable.rounded_show_chart_24, title, mode, spacing) { width, height ->
        val chart = remember(weather, width, height, textPx, shadow, SystemFontState.enabled) {
            val format = hourFormat(context, weather)
            trendChart(
                context, weather.snapshot?.upcomingHours(weather.now).orEmpty().take(TREND_HOURS), weather.units, format,
                (width.value * density).toInt(), (height.value * density).toInt(), textPx, density, shadow,
            )
        }
        BitmapImage(chart, title, widgetTextTint(mode), density)
    }
}

@Composable
internal fun BriefPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val density = pageDensity()
    val fontScale = context.widgetFontScale
    val shadow = mode == WidgetBackground.NONE
    val brief = weather.brief.orEmpty()
    HeadedPage(R.drawable.rounded_auto_awesome_24, context.getString(R.string.ai_brief_title), mode, spacing) { width, height ->
        val text = remember(brief, width, height, density, shadow, SystemFontState.enabled) {
            WidgetTemperatureRenderer.renderParagraph(
                context, brief, (width.value * density).toInt(), (height.value * density).toInt(),
                minSizePx = 11f * density * fontScale, maxSizePx = 22f * density * fontScale, color = WIDGET_TEXT_ARGB, shadow = shadow,
            )
        }
        BitmapImage(text, brief, widgetTextTint(mode), density)
    }
}

@Composable
private fun HeadedPage(
    @DrawableRes icon: Int,
    title: String,
    mode: WidgetBackground,
    spacing: Dp,
    content: @Composable (width: Dp, height: Dp) -> Unit,
) {
    val context = LocalContext.current
    val density = pageDensity()
    val shadow = mode == WidgetBackground.NONE
    val area = PageArea(LocalSize.current, spacing)
    val headed = area.height >= HEADED_MIN_HEIGHT
    val bodyHeight = if (headed) area.height - HEADER_HEIGHT - HEADER_GAP else area.height
    Column(modifier = GlanceModifier.fillMaxSize().padding(horizontal = area.side, vertical = area.padding)) {
        if (headed) {
            val titleWidth = area.width - HEADER_HEIGHT
            val label = remember(title, titleWidth, density, shadow, SystemFontState.enabled) {
                WidgetTemperatureRenderer.renderText(
                    context, title, 13f * density * context.widgetFontScale, (titleWidth.value * density).toInt(),
                    ColorUtils.setAlphaComponent(WIDGET_TEXT_ARGB, WIDGET_MUTED_ALPHA), shadow = shadow,
                )
            }
            Row(modifier = GlanceModifier.fillMaxWidth().height(HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    provider = ImageProvider(icon),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(widgetTextColor(mode)),
                    modifier = GlanceModifier.size(16.dp),
                )
                Spacer(GlanceModifier.width(6.dp))
                BitmapImage(label, title, mutedTint(mode), density)
            }
            Spacer(GlanceModifier.height(HEADER_GAP))
        }
        Box(modifier = GlanceModifier.fillMaxWidth().height(bodyHeight), contentAlignment = Alignment(Alignment.Start, contentAlignment())) {
            content(area.width, bodyHeight)
        }
    }
}
