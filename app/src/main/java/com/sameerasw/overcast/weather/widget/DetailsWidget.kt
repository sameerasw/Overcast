package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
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
import androidx.glance.layout.size
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.theme.SystemFontState
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.WeatherCondition
import kotlin.math.roundToInt

internal const val DETAIL_COLUMNS = 2
private const val MAX_METRICS = 4
private const val PLATE_ALPHA = 26
private const val DIVIDER_ALPHA = 36
private val SIDE_BY_SIDE_MIN_WIDTH = 230.dp
private val STACKED_MIN_HEIGHT = 200.dp

class DetailsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = widePreview

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, DetailsWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context, id)
        if (AnimatedWeatherWidget.publish(context, id)) return
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                DetailsRoot()
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.PARTLY_CLOUDY, hour = 18.15f, tempC = 26.0)
        val units = sample.weather.units
        provideContent {
            GlanceTheme {
                DetailsContent(
                    data = CardData(
                        location = context.getString(R.string.widget_preview_city),
                        temperature = sample.temperature,
                        highLow = context.getString(R.string.weather_high_low, sample.temperature(28.0), sample.temperature(19.0)),
                        condition = context.getString(R.string.condition_partly_cloudy),
                        icon = sample.icon,
                        hours = sample.hours(
                            26.0 to WeatherCondition.PARTLY_CLOUDY,
                            25.0 to WeatherCondition.CLEAR,
                            23.0 to WeatherCondition.CLEAR,
                        ),
                    ),
                    metrics = listOf(
                        DetailMetric(sample.style.art(WeatherDetailSlot.WIND), WeatherFormat.wind(14.0, units.wind, context), context.getString(R.string.weather_detail_wind)),
                        DetailMetric(sample.style.art(WeatherDetailSlot.RAIN_CHANCE), "10%".localized(), context.getString(R.string.share_rain)),
                        DetailMetric(sample.style.art(WeatherDetailSlot.UV), "2".localized(), context.getString(R.string.weather_detail_uv)),
                        DetailMetric(sample.style.art(WeatherDetailSlot.VISIBILITY), WeatherFormat.distance(10.0, units.distance, context), context.getString(R.string.weather_detail_visibility)),
                    ),
                    mode = WidgetBackground.AMBIENT,
                    weather = sample.weather,
                    spacing = widgetPadding(WidgetBackground.AMBIENT),
                )
            }
        }
    }
}

class DetailsWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = DetailsWidget()
}

internal class DetailMetric(val icon: WeatherIconArt, val value: String, val label: String)

// Not every provider reports UV or visibility, so the later metrics fill in for whichever is missing.
internal fun detailMetrics(context: Context, weather: WidgetWeather): List<DetailMetric> {
    val snapshot = weather.snapshot ?: return emptyList()
    val units = weather.units
    val extras = snapshot.extras
    fun metric(slot: WeatherDetailSlot, label: Int, value: String) = DetailMetric(weather.style.art(slot), value, context.getString(label))
    return buildList {
        add(metric(WeatherDetailSlot.WIND, R.string.weather_detail_wind, WeatherFormat.wind(snapshot.windKph, units.wind, context)))
        snapshot.chanceOfRain?.let { add(metric(WeatherDetailSlot.RAIN_CHANCE, R.string.share_rain, "$it%".localized())) }
        (snapshot.upcomingHours(weather.now).firstOrNull()?.uvIndex ?: extras?.uvIndex)?.takeIf { it.isFinite() }?.let {
            add(metric(WeatherDetailSlot.UV, R.string.weather_detail_uv, it.roundToInt().toString().localized()))
        }
        extras?.visibilityKm?.takeIf { it.isFinite() }?.let {
            add(metric(WeatherDetailSlot.VISIBILITY, R.string.weather_detail_visibility, WeatherFormat.distance(it, units.distance, context)))
        }
        snapshot.humidity?.let { add(metric(WeatherDetailSlot.HUMIDITY, R.string.weather_detail_humidity, "$it%".localized())) }
        extras?.pressureHpa?.takeIf { it.isFinite() }?.let {
            add(metric(WeatherDetailSlot.PRESSURE, R.string.weather_detail_pressure, WeatherFormat.pressure(it, units.pressure, context)))
        }
    }.take(MAX_METRICS)
}

internal class DetailsLayout(
    val column: DpSize,
    val panel: DpSize?,
    val side: Dp,
    val inset: Dp,
    val stacked: Boolean,
) {
    val corner: Dp get() = (WIDGET_CORNER - inset).coerceAtLeast(12.dp)

    // Three hours beside the panel, and more once the column is wide enough to space them like the card does.
    val hourCount: Int
        get() {
            val width = (column.width - side * 2).value
            return if (width >= 224f) (width / 56f).toInt() else (width / 25f).toInt().coerceIn(1, 3)
        }
}

internal fun detailsLayout(size: DpSize, padding: Dp, hasMetrics: Boolean): DetailsLayout {
    val inset = padding * 0.6f
    val sideBySide = hasMetrics && size.width >= SIDE_BY_SIDE_MIN_WIDTH
    val stacked = hasMetrics && !sideBySide && size.height >= STACKED_MIN_HEIGHT
    val panel = when {
        sideBySide -> {
            val height = size.height - inset * 2
            DpSize(height.coerceIn(size.width * 0.42f, size.width * 0.52f), height)
        }
        stacked -> DpSize(size.width - inset * 2, size.height * 0.5f - inset)
        else -> null
    }
    val column = when {
        panel == null -> size
        stacked -> DpSize(size.width, size.height * 0.5f)
        else -> DpSize(size.width - panel.width - inset, size.height)
    }
    return DetailsLayout(column, panel, minOf(sidePadding(padding), column.width * 0.15f), inset, stacked)
}

internal class DetailsCell(val icon: Dp, val valueSp: Float, val labelSp: Float, val textWidth: Dp, val showLabel: Boolean)

internal fun detailsCell(panel: DpSize, rows: Int): DetailsCell {
    val height = panel.height / rows
    return DetailsCell(
        icon = (height * 0.3f).coerceIn(14.dp, 34.dp),
        valueSp = (height.value * 0.22f).coerceIn(11f, 20f),
        labelSp = (height.value * 0.15f).coerceIn(9f, 13f),
        textWidth = panel.width / DETAIL_COLUMNS * 0.84f,
        showLabel = height >= 54.dp,
    )
}

// White with the transparency baked in, so it can be tinted like the text and still let the background through.
internal fun detailsPlate(widthPx: Int, heightPx: Int, cornerPx: Float, count: Int, density: Float): Bitmap {
    val bitmap = createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val width = bitmap.width.toFloat()
    val height = bitmap.height.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(PLATE_ALPHA, 255, 255, 255) }
    canvas.drawRoundRect(RectF(0f, 0f, width, height), cornerPx, cornerPx, paint)
    paint.color = Color.argb(DIVIDER_ALPHA, 255, 255, 255)
    paint.strokeWidth = density
    val rows = (count + DETAIL_COLUMNS - 1) / DETAIL_COLUMNS
    val rowHeight = height / rows
    val margin = 12f * density
    repeat(rows) { row ->
        val top = rowHeight * row
        if (row > 0) canvas.drawLine(margin, top, width - margin, top, paint)
        if (count >= (row + 1) * DETAIL_COLUMNS) canvas.drawLine(width / 2, top + margin, width / 2, top + rowHeight - margin, paint)
    }
    return bitmap
}

@Composable
private fun DetailsRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather = rememberWidgetWeather()
    val revision by WidgetHub.revision.collectAsState()
    val appWidgetId = remember(glanceId) { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }
    val mode = remember(revision) { WidgetConfigStore(context).background(appWidgetId, CARD_DEFAULT_BACKGROUND) }
    val spacing = remember(revision, mode) { resolveSpacing(context, appWidgetId, mode) }
    val current = weather ?: return
    val demo = DemoMode.enabled
    val data = remember(current, demo) { cardData(context, current) }
    val metrics = remember(current) { detailMetrics(context, current) }
    DetailsContent(data, metrics, mode, current, spacing)
}

@Composable
private fun DetailsContent(
    data: CardData,
    metrics: List<DetailMetric>,
    mode: WidgetBackground,
    weather: WidgetWeather?,
    spacing: Dp,
) {
    WidgetSurface(mode, weather) { DetailsBody(data, metrics, mode, spacing) }
}

@Composable
internal fun DetailsBody(
    data: CardData,
    metrics: List<DetailMetric>,
    mode: WidgetBackground,
    spacing: Dp,
    showCondition: Boolean = false,
    artMinWidth: Dp = SIDE_ART_MIN_WIDTH,
) {
    val size = LocalSize.current
    val padding = size.fitSpacing(spacing)
    val layout = detailsLayout(size, padding, metrics.isNotEmpty())
    val content: @Composable () -> Unit = {
        CardColumn(
            data = data,
            mode = mode,
            area = layout.column,
            padding = padding,
            side = layout.side,
            textScale = size.textScale(CARD_REFERENCE_SIZE),
            modifier = GlanceModifier.size(layout.column.width, layout.column.height),
            showCondition = showCondition,
            hourCount = layout.hourCount,
            showRefresh = false,
            artMinWidth = artMinWidth,
        )
        if (layout.panel != null) DetailsPanel(metrics, mode, layout.panel, layout.corner)
    }
    if (layout.stacked) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.Top,
        ) { content() }
    } else {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

@Composable
private fun DetailsPanel(metrics: List<DetailMetric>, mode: WidgetBackground, panel: DpSize, corner: Dp) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val fontScale = context.widgetFontScale
    val shadow = mode == WidgetBackground.NONE
    val textTint = widgetTextTint(mode)
    val textColor = widgetTextColor(mode)
    val muted = mutedTint(mode)
    val mutedArgb = ColorUtils.setAlphaComponent(WIDGET_TEXT_ARGB, WIDGET_MUTED_ALPHA)
    val rows = metrics.chunked(DETAIL_COLUMNS)
    val cell = detailsCell(panel, rows.size)
    val textWidthPx = (cell.textWidth.value * density).toInt()
    val plate = remember(panel, corner, metrics.size) {
        detailsPlate((panel.width.value * density).toInt(), (panel.height.value * density).toInt(), corner.value * density, metrics.size, density)
    }
    Box(modifier = GlanceModifier.size(panel.width, panel.height)) {
        Image(
            provider = ImageProvider(plate),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            colorFilter = textTint,
            modifier = GlanceModifier.fillMaxSize(),
        )
        Column(modifier = GlanceModifier.fillMaxSize()) {
            rows.forEach { items ->
                Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    items.forEach { metric ->
                        val value = remember(metric.value, cell.valueSp, textWidthPx, shadow, SystemFontState.enabled) {
                            WidgetTemperatureRenderer.renderText(context, metric.value, cell.valueSp * density * fontScale, textWidthPx, WIDGET_TEXT_ARGB, shadow = shadow)
                        }
                        Column(
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                provider = metric.icon.imageProvider(cell.icon),
                                contentDescription = if (cell.showLabel) null else metric.label,
                                colorFilter = if (metric.icon.tintable) ColorFilter.tint(textColor) else null,
                                modifier = GlanceModifier.size(cell.icon),
                            )
                            Spacer(GlanceModifier.height(1.dp))
                            BitmapImage(value, metric.value, textTint, density)
                            if (cell.showLabel) {
                                val label = remember(metric.label, cell.labelSp, textWidthPx, shadow, SystemFontState.enabled) {
                                    WidgetTemperatureRenderer.renderText(context, metric.label, cell.labelSp * density * fontScale, textWidthPx, mutedArgb, shadow = shadow)
                                }
                                BitmapImage(label, metric.label, muted, density)
                            }
                        }
                    }
                }
            }
        }
    }
}
