package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.transformed
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.features.weather.Guidance
import com.sameerasw.overcast.ui.features.weather.aqiColor
import com.sameerasw.overcast.ui.features.weather.guidance
import com.sameerasw.overcast.ui.features.weather.innerPolygon
import com.sameerasw.overcast.ui.features.weather.numberAndUnit
import com.sameerasw.overcast.ui.features.weather.skyState
import com.sameerasw.overcast.ui.features.weather.snapshotDetails
import com.sameerasw.overcast.ui.features.weather.tileDetails
import com.sameerasw.overcast.ui.theme.SystemFontState
import com.sameerasw.overcast.weather.MoonPhase
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.moonPhaseAt
import com.sameerasw.overcast.weather.sky.SkyEvents
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val EVENT_BADGE = 0xFFC9D4FF.toInt()
private const val UV_SCALE_MAX = 11f
private const val PRESSURE_MIN_HPA = 960.0
private const val PRESSURE_SPAN_HPA = 80.0
private const val MAX_TILE_ROWS = 5
private const val TILES_EDGE = 0.65f
private const val MAX_TILE_COLUMNS = 8
private const val MIN_TILES = 3
private val TILE_COMFORT = 88.dp
private val TILE_MIN = 64.dp
private val TILE_GAP = 8.dp
private val ACTIVITY_ROW = 42.dp
private val ACTIVITY_COLUMN = 170.dp
private val SKY_ROW = 74.dp
private val EVENT_ROW = 38.dp
private val SUN_ARC_MIN = 40.dp

@Composable
internal fun PageText(
    text: String,
    sizeSp: Float,
    maxWidth: Dp,
    mode: WidgetBackground,
    muted: Boolean = false,
    shadow: Boolean = mode == WidgetBackground.NONE,
) {
    val context = LocalContext.current
    val density = pageDensity()
    val sizePx = sizeSp * density * context.widgetFontScale
    val widthPx = (maxWidth.value * density).toInt().coerceAtLeast(1)
    val bitmap = remember(text, sizePx, widthPx, muted, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.renderText(
            context, text, sizePx, widthPx, ColorUtils.setAlphaComponent(WIDGET_TEXT_ARGB, if (muted) WIDGET_MUTED_ALPHA else 255), shadow = shadow,
        )
    }
    BitmapImage(bitmap, text, if (muted) mutedTint(mode) else widgetTextTint(mode), density)
}

internal class TileGrid(val columns: Int, val rows: Int, val size: Dp) {
    val width: Float get() = (size * columns + TILE_GAP * (columns - 1)).value
    val height: Float get() = (size * rows + TILE_GAP * (rows - 1)).value
}

// Picks the full rows that cover the most of the page, and the biggest tiles when that's a tie.
internal fun tileGrid(width: Dp, height: Dp, count: Int): TileGrid {
    val grids = (1..MAX_TILE_COLUMNS).flatMap { columns ->
        (1..MAX_TILE_ROWS).map { rows ->
            TileGrid(columns, rows, minOf((width - TILE_GAP * (columns - 1)) / columns, (height - TILE_GAP * (rows - 1)) / rows))
        }
    }.filter { it.columns * it.rows <= count && (it.columns == 1 || (width + TILE_GAP) / it.columns >= TILE_MIN + TILE_GAP) && it.size > 0.dp }
    val roomy = grids.filter { it.size >= TILE_COMFORT }
    return roomy.filter { it.columns * it.rows >= minOf(MIN_TILES, count) }.ifEmpty { roomy }.ifEmpty { grids }
        .maxWithOrNull(compareBy<TileGrid>({ it.width * it.height }, { it.size })) ?: TileGrid(1, 1, minOf(width, height))
}

// Widgets can't follow the compass, so north is up.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun downwindArrow(directionDeg: Float): RoundedPolygon =
    MaterialShapes.Arrow.transformed(Matrix().apply { setRotate(directionDeg + 180f, 0.5f, 0.5f) })

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun stackTiles(context: Context, weather: WidgetWeather): List<StackTile> {
    val snapshot = weather.snapshot ?: return emptyList()
    val details = snapshotDetails(context, snapshot, weather.units, insight = null, now = weather.now, zone = WeatherTime.zoneOf(snapshot))
    return tileDetails(context, details).map { detail ->
        val (number, unit) = detail.numberAndUnit()
        val uv = snapshot.upcomingHours(weather.now).firstOrNull()?.uvIndex ?: snapshot.extras?.uvIndex
        StackTile(
            icon = weather.style.art(detail.slot),
            label = context.getString(detail.label),
            number = number,
            unit = unit,
            outline = if (detail.label == R.string.weather_detail_uv) MaterialShapes.Cookie9Sided else null,
            isSquare = detail.label == R.string.weather_detail_humidity || detail.label == R.string.weather_detail_precipitation,
            inner = if (detail.label == R.string.weather_detail_wind) {
                snapshot.extras?.windDirectionDeg?.let { downwindArrow(it.toFloat()) }
            } else {
                innerPolygon(detail.label)
            },
            gauge = when (detail.label) {
                R.string.weather_detail_rain_chance -> (snapshot.chanceOfRain ?: 0) / 100f
                R.string.weather_detail_pressure -> snapshot.extras?.pressureHpa?.let { ((it - PRESSURE_MIN_HPA) / PRESSURE_SPAN_HPA).toFloat() }
                R.string.weather_detail_uv -> uv?.let { it.toFloat() / UV_SCALE_MAX }
                else -> null
            },
            water = snapshot.humidity?.takeIf { detail.label == R.string.weather_detail_humidity }?.let { it / 100f },
        )
    }
}

@Composable
internal fun TilesPage(weather: WidgetWeather, spacing: Dp) {
    val context = LocalContext.current
    val tiles = remember(weather, SystemFontState.enabled) { stackTiles(context, weather) }
    if (tiles.isEmpty()) return
    val size = LocalSize.current
    val edge = size.fitSpacing(spacing) * TILES_EDGE
    val grid = tileGrid(size.width - edge * 2, size.height - edge * 2, tiles.size)
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(grid.rows) { row ->
            if (row > 0) Spacer(GlanceModifier.height(TILE_GAP))
            Row {
                repeat(grid.columns) { column ->
                    val index = row * grid.columns + column
                    Box(modifier = GlanceModifier.padding(start = if (column > 0) TILE_GAP else 0.dp)) { Tile(tiles[index], index, grid.size) }
                }
            }
        }
    }
}

@Composable
private fun Tile(tile: StackTile, index: Int, size: Dp) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val (container, content) = when (index % 3) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    val px = (size.value * pageDensity()).toInt()
    val labelled = size >= TILE_MIN
    val plate = remember(tile, px) { tilePlate(tile, px) }
    val face = remember(tile, px, labelled, SystemFontState.enabled) { tileFace(context, tile, px, labelled) }
    val iconSize = size * if (labelled) 0.18f else 0.26f
    Box(modifier = GlanceModifier.size(size), contentAlignment = Alignment.TopCenter) {
        Image(ImageProvider(plate), contentDescription = null, colorFilter = ColorFilter.tint(container), modifier = GlanceModifier.size(size))
        Image(
            ImageProvider(face),
            contentDescription = "${tile.label}, ${tile.number} ${tile.unit}".trim(),
            colorFilter = ColorFilter.tint(content),
            modifier = GlanceModifier.size(size),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(GlanceModifier.height(size * 0.18f))
            Image(
                provider = tile.icon.imageProvider(iconSize),
                contentDescription = null,
                colorFilter = if (tile.icon.tintable) ColorFilter.tint(content) else null,
                modifier = GlanceModifier.size(iconSize),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AirQualityPage(aqi: AqiData, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val density = pageDensity()
    val area = PageArea(LocalSize.current, spacing)
    val value = aqi.aqi?.toString()?.localized() ?: "—"
    val category = context.getString(aqiLabelRes(aqi.category))
    val beside = area.width >= 190.dp
    val badgeSize = if (beside) minOf(area.height, 140.dp, area.width * 0.42f) else minOf(area.width, (area.height - 28.dp).coerceAtLeast(24.dp), 160.dp)
    val badge: Bitmap = remember(value, aqi.category, badgeSize, density, SystemFontState.enabled) {
        aqiBadge(context, MaterialShapes.Cookie9Sided, value, aqiColor(aqi.category, light = false).toArgb(), (badgeSize.value * density).toInt())
    }
    val modifier = GlanceModifier.fillMaxSize().padding(horizontal = area.side, vertical = area.padding)
    if (!beside) {
        Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = contentAlignment()) {
            Image(ImageProvider(badge), contentDescription = value, modifier = GlanceModifier.size(badgeSize))
            Spacer(GlanceModifier.height(6.dp))
            PageText(category, 13f, area.width, mode)
        }
        return
    }
    val pollutants = listOfNotNull(
        aqi.pm25?.let { "PM2.5" to it },
        aqi.pm10?.let { "PM10" to it },
        aqi.ozone?.let { "O₃" to it },
        aqi.no2?.let { "NO₂" to it },
    ).map { (name, amount) -> "$name ${amount.roundToInt().toString().localized()}" }
    val textWidth = area.width - badgeSize - 16.dp
    Column(modifier = modifier, verticalAlignment = contentAlignment()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(badge), contentDescription = value, modifier = GlanceModifier.size(badgeSize))
            Spacer(GlanceModifier.width(16.dp))
            Column(modifier = GlanceModifier.width(textWidth), verticalAlignment = Alignment.CenterVertically) {
                if (area.height >= 60.dp) PageText(context.getString(R.string.aqi_title), 12f, textWidth, mode, muted = true)
                PageText(category, 18f, textWidth, mode)
                if (pollutants.isNotEmpty() && area.height >= 90.dp) {
                    Spacer(GlanceModifier.height(6.dp))
                    pollutants.chunked(2).forEach { PageText(it.joinToString("  ·  "), 12f, textWidth, mode, muted = true) }
                }
            }
        }
    }
}

@Composable
internal fun ActivitiesPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val snapshot = weather.snapshot ?: return
    val area = PageArea(LocalSize.current, spacing)
    val items = remember(weather) { guidance(context, snapshot, weather.units, weather.now, WeatherTime.zoneOf(snapshot)) }
    if (items.isEmpty()) return
    val columns = (area.width / ACTIVITY_COLUMN).toInt().coerceIn(1, 2)
    val rows = (area.height / ACTIVITY_ROW).toInt().coerceIn(1, (items.size + columns - 1) / columns)
    val gap = 12.dp
    val cellWidth = (area.width - gap * (columns - 1)) / columns
    val rowHeight = (area.height / rows).coerceAtMost(ACTIVITY_ROW * 1.5f)
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = area.side, vertical = area.padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.take(rows * columns).chunked(columns).forEach { line ->
            Row(modifier = GlanceModifier.fillMaxWidth().height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                line.forEachIndexed { index, item ->
                    if (index > 0) Spacer(GlanceModifier.width(gap))
                    ActivityRow(item, cellWidth, rowHeight, mode)
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(item: Guidance, width: Dp, height: Dp, mode: WidgetBackground) {
    val context = LocalContext.current
    val density = pageDensity()
    val badgeSize = (height * 0.76f).coerceIn(20.dp, 36.dp)
    IconLines(
        badge = remember(item.iconRes, item.rating, badgeSize, density) {
            iconBadge(context, item.iconRes, item.rating.color.toArgb(), (badgeSize.value * density).toInt())
        },
        badgeSize = badgeSize,
        title = context.getString(item.questionRes),
        detail = item.answer,
        width = width,
        showsTitle = height >= 34.dp,
        mode = mode,
    )
}

@Composable
private fun IconLines(badge: Bitmap, badgeSize: Dp, title: String, detail: String, width: Dp, showsTitle: Boolean, mode: WidgetBackground) {
    val textWidth = width - badgeSize - 10.dp
    Row(modifier = GlanceModifier.width(width), verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(badge), contentDescription = if (showsTitle) null else title, modifier = GlanceModifier.size(badgeSize))
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.width(textWidth), verticalAlignment = Alignment.CenterVertically) {
            if (showsTitle) PageText(title, 11f, textWidth, mode, muted = true)
            PageText(detail, 14f, textWidth, mode)
        }
    }
}

private class SkyCell(@param:DrawableRes val icon: Int?, val value: String, val label: String)

internal fun clockTime(context: Context, millis: Long, weather: WidgetWeather): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return WeatherTime.formatter(pattern, WeatherTime.zoneOf(weather.snapshot)).format(Date(millis))
}

@Composable
internal fun AstroPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val density = pageDensity()
    val snapshot = weather.snapshot ?: return
    val area = PageArea(LocalSize.current, spacing)
    val phase = remember(weather) { snapshot.moonPhaseAt(weather.now) }
    val today = snapshot.upcomingDays(weather.now).firstOrNull()
    val cells = remember(weather) {
        listOfNotNull(
            (today?.sunriseMillis ?: snapshot.extras?.sunriseMillis)?.let {
                SkyCell(R.drawable.rounded_sunrise_24, clockTime(context, it, weather), context.getString(R.string.weather_detail_sunrise))
            },
            (today?.sunsetMillis ?: snapshot.extras?.sunsetMillis)?.let {
                SkyCell(R.drawable.rounded_sunset_24, clockTime(context, it, weather), context.getString(R.string.weather_detail_sunset))
            },
            SkyCell(null, "${MoonPhase.illuminationPercent(phase)}%".localized(), context.getString(MoonPhase.nameRes(phase))),
        )
    }
    val event = remember(weather) {
        SkyEvents.upcoming(context, snapshot, weather.latitude, emptyList(), weather.now, tracksSnow = false).firstOrNull { it.timeMillis > weather.now }
    }
    val showsEvent = event != null && area.height >= SKY_ROW + EVENT_ROW
    val left = area.height - SKY_ROW - if (showsEvent) EVENT_ROW else 0.dp
    val arcHeight = if (left >= SUN_ARC_MIN && cells.size > 1) minOf(left, 90.dp) else 0.dp
    val cellHeight = minOf(area.height, SKY_ROW)
    val cellWidth = area.width / cells.size
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = area.side, vertical = area.padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (arcHeight > 0.dp) {
            val arcWidth = minOf(area.width, arcHeight * 3f)
            val sun = skyState(snapshot, weather.now)
            val arc = remember(sun, arcWidth, arcHeight, density) {
                sunArc(sun?.takeIf { it.second }?.first, (arcWidth.value * density).toInt(), (arcHeight.value * density).toInt(), density)
            }
            BitmapImage(arc, null, widgetTextTint(mode), density)
        }
        Row(modifier = GlanceModifier.fillMaxWidth().height(cellHeight), verticalAlignment = Alignment.CenterVertically) {
            cells.forEach { cell -> SkyCellView(cell, phase, cellWidth, cellHeight, mode) }
        }
        if (event != null && showsEvent) {
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")
            val date = WeatherTime.formatter(pattern, WeatherTime.zoneOf(snapshot)).format(Date(event.timeMillis))
            val title = event.name?.let { context.getString(event.titleRes, it) } ?: context.getString(event.titleRes)
            val badgeSize = 28.dp
            Box(modifier = GlanceModifier.fillMaxWidth().height(EVENT_ROW), contentAlignment = Alignment.CenterStart) {
                IconLines(
                    badge = remember(event.kind, density) { iconBadge(context, event.kind.iconRes, EVENT_BADGE, (badgeSize.value * density).toInt()) },
                    badgeSize = badgeSize,
                    title = date,
                    detail = title,
                    width = area.width,
                    showsTitle = true,
                    mode = mode,
                )
            }
        }
    }
}

@Composable
private fun SkyCellView(cell: SkyCell, phase: Double, width: Dp, height: Dp, mode: WidgetBackground) {
    val density = pageDensity()
    val iconSize = (height * 0.36f).coerceIn(16.dp, 26.dp)
    val textWidth = width - 6.dp
    Column(
        modifier = GlanceModifier.width(width).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cell.icon != null) {
            Image(ImageProvider(cell.icon), contentDescription = null, colorFilter = ColorFilter.tint(widgetTextColor(mode)), modifier = GlanceModifier.size(iconSize))
        } else {
            val moon = remember(phase, iconSize, density) { moonDisc(phase, (iconSize.value * density).toInt()) }
            Image(ImageProvider(moon), contentDescription = null, modifier = GlanceModifier.size(iconSize))
        }
        PageText(cell.value, 14f, textWidth, mode)
        if (height >= 60.dp) PageText(cell.label, 11f, textWidth, mode, muted = true)
    }
}

@Composable
internal fun RadarPage(radar: RadarPicture, weather: WidgetWeather, spacing: Dp) {
    val context = LocalContext.current
    val density = pageDensity()
    val size = LocalSize.current
    val area = PageArea(size, spacing)
    val title = context.getString(R.string.section_radar)
    val time = remember(radar, weather) { radar.timeMillis?.let { clockTime(context, it, weather) } }
    val map = remember(radar, size, density) {
        radarView(radar.map, size.width.value * density, size.height.value * density, WIDGET_CORNER.value * density, 7f * density)
    }
    Box(modifier = GlanceModifier.fillMaxSize()) {
        Image(ImageProvider(map), contentDescription = title, contentScale = ContentScale.FillBounds, modifier = GlanceModifier.fillMaxSize())
        MapLabel(listOfNotNull(title, time).joinToString(" · "), 12f, area, Alignment.TopStart)
        MapLabel(radar.credit, 8f, area, Alignment.BottomEnd)
    }
}

@Composable
private fun MapLabel(text: String, sizeSp: Float, area: PageArea, alignment: Alignment) {
    val context = LocalContext.current
    val density = pageDensity()
    val textPx = sizeSp * density * context.widgetFontScale
    val pill = remember(text, textPx, area.width, SystemFontState.enabled) { mapPill(context, text, textPx, area.width.value * density) }
    Box(modifier = GlanceModifier.fillMaxSize().padding(12.dp), contentAlignment = alignment) {
        BitmapImage(pill, text, null, density)
    }
}
