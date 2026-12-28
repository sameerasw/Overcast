package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.ui.theme.SystemFontState
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.ColorFilter
import androidx.glance.layout.ContentScale
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.Nowcast
import com.sameerasw.overcast.weather.aqi.AqiCategory
import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.aqi.AqiRepository
import kotlinx.coroutines.CancellationException

private fun widgetModeAndSpacing(context: Context, glanceId: GlanceId): Pair<WidgetBackground, Dp> {
    val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
    val mode = WidgetConfigStore(context).background(id)
    return mode to resolveSpacing(context, id, mode)
}

internal fun rainBars(slots: List<Double>, widthPx: Int, heightPx: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    if (slots.isEmpty()) return bitmap
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val gap = widthPx * 0.03f
    val barWidth = (widthPx - gap * (slots.size - 1)) / slots.size
    val peak = slots.max().coerceAtLeast(Nowcast.SCALE_FLOOR_MM)
    slots.forEachIndexed { index, mm ->
        val wet = mm >= Nowcast.RAIN_THRESHOLD_MM
        val barHeight = (heightPx * (mm / peak)).toFloat().coerceAtLeast(heightPx * 0.08f)
        paint.color = Color.argb(if (wet) 255 else 70, 255, 255, 255)
        val left = index * (barWidth + gap)
        canvas.drawRoundRect(RectF(left, heightPx - barHeight, left + barWidth, heightPx.toFloat()), barWidth / 2, barWidth / 2, paint)
    }
    return bitmap
}

class NowcastWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = widePreview

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, NowcastWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context, id)
        if (AnimatedWeatherWidget.publish(context, id)) return
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                NowcastRoot()
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.RAIN, hour = 7.2f, windKph = 18.0)
        provideContent {
            GlanceTheme {
                NowcastContent(
                    slots = listOf(0.0, 0.0, 0.3, 0.8, 1.6, 2.4, 1.8, 1.0, 0.5, 0.2, 0.0, 0.0),
                    message = context.getString(R.string.nowcast_rain_starting, 15).localized(),
                    mode = WidgetBackground.AMBIENT,
                    weather = sample.weather,
                    spacing = widgetPadding(WidgetBackground.AMBIENT),
                )
            }
        }
    }
}

class NowcastWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = NowcastWidget()
}

@Composable
private fun NowcastRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather = rememberWidgetWeather()
    val revision by WidgetHub.revision.collectAsState()
    val (mode, spacing) = remember(revision) { widgetModeAndSpacing(context, glanceId) }
    val current = weather ?: return
    val data = nowcastData(context, current)
    NowcastContent(data.slots, data.message, mode, current, spacing)
}

internal class NowcastData(val slots: List<Double>, val message: String)

internal fun nowcastData(context: Context, weather: WidgetWeather): NowcastData {
    val slots = weather.snapshot?.extras?.minutely.orEmpty().filter { it.timeMillis + Nowcast.SLOT_MS > weather.now }.take(Nowcast.SHORT_RANGE_SLOTS)
    val message = Nowcast.message(context, slots, weather.now) ?: context.getString(R.string.nowcast_none)
    return NowcastData(slots.map { it.mm }, message)
}

@Composable
private fun NowcastContent(
    slots: List<Double>,
    message: String,
    mode: WidgetBackground,
    weather: WidgetWeather?,
    spacing: Dp,
) {
    WidgetSurface(mode, weather) { NowcastBody(slots, message, mode, spacing) }
}

@Composable
internal fun NowcastBody(slots: List<Double>, message: String, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val shadow = mode == WidgetBackground.NONE
    val padding = size.fitSpacing(spacing)
    val side = sidePadding(padding)
    val widthPx = ((size.width - side * 2).value * density).toInt()
    val textSize = 15f * size.textScale(DpSize(300.dp, 150.dp)) * context.widgetFontScale
    val textBitmap = remember(message, textSize, widthPx, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.renderText(context, message, textSize * density, widthPx, WIDGET_TEXT_ARGB, shadow = shadow)
    }
    val barsHeightPx = (((size.height - padding * 2).value * 0.5f) * density).toInt()
    val bars = remember(slots, widthPx, barsHeightPx) { rainBars(slots, widthPx, barsHeightPx) }
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = side, vertical = padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.Start,
    ) {
        Image(ImageProvider(textBitmap), contentDescription = message, colorFilter = widgetTextTint(mode))
        if (slots.isNotEmpty()) {
            Spacer(GlanceModifier.height(10.dp))
            Image(
                ImageProvider(bars),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                colorFilter = if (mode.plated) ColorFilter.tint(GlanceTheme.colors.primary) else null,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            )
        }
    }
}

class AqiWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = squarePreview

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, AqiWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context, id)
        if (AnimatedWeatherWidget.publish(context, id)) return
        val location = widgetLocation(context, id)
        val aqi = loadAqi(context, location)
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                AqiRoot(location, aqi)
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.CLEAR, hour = 19.6f)
        provideContent {
            GlanceTheme {
                AqiContent(
                    number = "42",
                    label = context.getString(aqiLabelRes(AqiCategory.GOOD)),
                    category = AqiCategory.GOOD,
                    mode = WidgetBackground.AMBIENT,
                    weather = sample.weather,
                    spacing = widgetPadding(WidgetBackground.AMBIENT),
                )
            }
        }
    }
}

class AqiWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = AqiWidget()
}

internal fun aqiArgb(category: AqiCategory): Int = when (category) {
    AqiCategory.GOOD -> 0xFF7ED491
    AqiCategory.MODERATE -> 0xFFFFD166
    AqiCategory.SENSITIVE -> 0xFFFF9E5E
    AqiCategory.UNHEALTHY -> 0xFFFF6B6B
    AqiCategory.VERY_UNHEALTHY -> 0xFFC77DFF
    AqiCategory.HAZARDOUS -> 0xFFD9466A
    AqiCategory.UNKNOWN -> 0xFFFFFFFF
}.toInt()

internal fun aqiLabelRes(category: AqiCategory): Int = when (category) {
    AqiCategory.GOOD -> R.string.aqi_good
    AqiCategory.MODERATE -> R.string.aqi_category_moderate
    AqiCategory.SENSITIVE -> R.string.aqi_sensitive
    AqiCategory.UNHEALTHY -> R.string.aqi_unhealthy
    AqiCategory.VERY_UNHEALTHY -> R.string.aqi_very_unhealthy
    AqiCategory.HAZARDOUS -> R.string.aqi_hazardous
    AqiCategory.UNKNOWN -> R.string.condition_unknown
}

internal suspend fun loadAqi(context: Context, location: WidgetLocation): AqiData? {
    val shared = WidgetPlaces.followsApp(context, location)
    return try {
        if (shared) AqiRepository.current(context) else WidgetPlaces.spot(context, location)?.let { AqiRepository.at(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        if (shared) AqiRepository.cached() else null
    }
}

@Composable
private fun AqiRoot(loadedFor: WidgetLocation, loaded: AqiData?) {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather = rememberWidgetWeather()
    val revision by WidgetHub.revision.collectAsState()
    val (mode, spacing) = remember(revision) { widgetModeAndSpacing(context, glanceId) }
    val location = remember(revision) { widgetLocation(context, glanceId) }
    val aqi by produceState(loaded, location, weather?.snapshot?.updatedAt) {
        value = if (location == loadedFor && loaded != null) loaded else loadAqi(context, location)
    }
    val category = aqi?.category ?: AqiCategory.UNKNOWN
    val number = aqi?.aqi?.toString() ?: "—"
    val label = context.getString(if (aqi == null) R.string.aqi_error else aqiLabelRes(category))
    AqiContent(number, label, category, mode, weather, spacing)
}

@Composable
private fun AqiContent(
    number: String,
    label: String,
    category: AqiCategory,
    mode: WidgetBackground,
    weather: WidgetWeather?,
    spacing: Dp,
) {
    WidgetSurface(mode, weather, liftsContent = true) { AqiBody(number, label, category, mode, spacing) }
}

@Composable
internal fun AqiBody(number: String, label: String, category: AqiCategory, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val shadow = mode == WidgetBackground.NONE
    val padding = size.fitSpacing(spacing)
    val widthPx = ((size.width - padding * 2).value * density).toInt()
    val heightPx = ((size.height - padding * 2).value * density).toInt()
    val numberBitmap = remember(number, widthPx, heightPx, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.render(context, number, widthPx, (heightPx * 0.6f).toInt(), aqiArgb(category), shadow = shadow)
    }
    val labelSize = 13f * size.textScale(DpSize(170.dp, 170.dp)) * context.widgetFontScale
    val labelBitmap = remember(label, labelSize, widthPx, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.renderText(context, label, labelSize * density, widthPx, WIDGET_TEXT_ARGB, shadow = shadow)
    }
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            ImageProvider(numberBitmap),
            contentDescription = number,
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(horizontal = (size.width - padding * 2) * 0.08f),
        )
        Spacer(GlanceModifier.height(6.dp))
        Image(ImageProvider(labelBitmap), contentDescription = label, colorFilter = widgetTextTint(mode))
    }
}
