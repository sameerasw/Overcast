package com.sameerasw.overcast.weather.widget

import android.graphics.Bitmap
import android.text.format.DateFormat
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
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

// A text view needs this much height to fit digits of a given height, with the space above and below them.
private const val TEXT_BOX = 1.75f
private val MIN_TEXT_WIDTH = 56.dp
private val STACKED_MIN_HEIGHT = 80.dp

@Composable
internal fun ClockWeatherPage(
    data: CardData,
    weather: WidgetWeather?,
    font: ClockFont,
    mode: WidgetBackground,
    spacing: Dp,
    stillTime: String? = null,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val area = PageArea(size, spacing)
    val ratio = remember(font, SystemFontState.enabled) { clockRatio(context, font) }
    val ambient = LocalAmbient.current
    // Only a painted sky can put the clock behind the scene.
    val hasScene = ambient != null && weather.hasScene(mode)
    val layout = clockLayout(size, area.padding, area.side, ratio, hasScene)
    val foreground = remember(ambient, weather?.scene, hasScene) {
        if (hasScene && ambient != null) weather?.scene?.solid(context)?.let { WidgetAmbientRenderer.sceneInFront(ambient, it) } else null
    }
    if (layout == null) {
        val digits = minOf(size.height * 0.42f, area.width * 0.5f / ratio)
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = area.side, vertical = area.padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Clock(font, digits, digits * ratio, mode, stillTime)
            Spacer(GlanceModifier.defaultWeight())
            Conditions(data, minOf(area.height, area.width * 0.18f, 34.dp), mode)
            Spacer(GlanceModifier.width(6.dp))
            PageText(data.temperature, 20f, area.width * 0.24f, mode)
        }
        return
    }
    Box(modifier = GlanceModifier.fillMaxSize()) {
        if (ambient != null && foreground != null) Backdrop(ambient)
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Spacer(GlanceModifier.height((layout.top - clockOverhang(layout.digits, stillTime)).coerceAtLeast(0.dp)))
            Clock(font, layout.digits, size.width, mode, stillTime)
        }
        if (foreground != null) Backdrop(foreground)
        if (layout.content >= STACKED_MIN_HEIGHT) StackedWeather(data, area, layout.content, mode) else InlineWeather(data, area, layout, mode)
        if (layout.showsPlace && data.location.isNotEmpty()) {
            val start = maxOf(area.side, 16.dp)
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(start = start, end = area.side, bottom = placeInset(area.padding)),
                verticalAlignment = Alignment.Bottom,
            ) {
                PageText(data.location, 13f, area.width, mode, shadow = (hasScene && !LocalLightSky.current) || mode == WidgetBackground.NONE)
            }
        }
    }
}

@Composable
private fun Backdrop(bitmap: Bitmap) {
    Image(ImageProvider(bitmap), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = GlanceModifier.fillMaxSize())
}

@Composable
private fun clockOverhang(digits: Dp, stillTime: String?): Dp =
    if (stillTime == null && !LocalSnapScroll.current) digits * ((TEXT_BOX - 1) / 2) else 0.dp

@Composable
private fun rememberTemperature(text: String, maxWidth: Dp, height: Dp, mode: WidgetBackground): Bitmap {
    val context = LocalContext.current
    val density = pageDensity()
    val shadow = mode == WidgetBackground.NONE
    return remember(text, maxWidth, height, density, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.render(
            context, text, (maxWidth.value * density).toInt(), (height.value * density).toInt(), WIDGET_TEXT_ARGB,
            widthAxis = 100, weightAxis = 400, shadow = shadow, balanceDegree = false,
        )
    }
}

@Composable
private fun StackedWeather(data: CardData, area: PageArea, height: Dp, mode: WidgetBackground) {
    val temperature = rememberTemperature(data.temperature, area.width * 0.5f, minOf(height * 0.5f, 56.dp), mode)
    val textWidth = area.width * 0.45f
    val fitsText = textWidth >= MIN_TEXT_WIDTH
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(start = area.side, end = area.side, top = area.padding),
        verticalAlignment = Alignment.Top,
    ) {
        Column {
            BitmapImage(temperature, data.temperature, widgetTextTint(mode), pageDensity())
            Spacer(GlanceModifier.height(4.dp))
            if (fitsText && data.highLow.isNotEmpty()) PageText(data.highLow, 14f, textWidth, mode, muted = true)
        }
        Spacer(GlanceModifier.defaultWeight())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Conditions(data, minOf(height * 0.5f, area.width * 0.35f, 56.dp), mode)
            Spacer(GlanceModifier.height(4.dp))
            if (fitsText && data.condition.isNotEmpty()) PageText(data.condition, 14f, textWidth, mode, muted = true)
        }
    }
}

@Composable
private fun InlineWeather(data: CardData, area: PageArea, layout: ClockLayout, mode: WidgetBackground) {
    val density = pageDensity()
    val rowHeight = minOf(layout.content, 64.dp)
    val temperature = rememberTemperature(data.temperature, area.width * 0.36f, minOf(rowHeight * 0.62f, 40.dp), mode)
    val art = minOf(rowHeight * 0.8f, area.width * 0.35f, 44.dp)
    val textWidth = area.width - (temperature.width / density).dp - art - 18.dp
    val textSp = (rowHeight.value * 0.28f).coerceIn(11f, 15f)
    val title = if (layout.showsPlace) data.condition else data.location
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(rowHeight + area.padding).padding(start = area.side, end = area.side, top = area.padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BitmapImage(temperature, data.temperature, widgetTextTint(mode), density)
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            if (textWidth >= MIN_TEXT_WIDTH) {
                if (title.isNotEmpty()) PageText(title, textSp, textWidth, mode)
                if (data.highLow.isNotEmpty()) PageText(data.highLow, textSp * 0.92f, textWidth, mode, muted = true)
            }
        }
        Conditions(data, art, mode)
    }
}

@Composable
private fun Conditions(data: CardData, size: Dp, mode: WidgetBackground) {
    Image(
        provider = data.icon.imageProvider(size),
        contentDescription = data.condition,
        colorFilter = if (data.icon.tintable) ColorFilter.tint(widgetTextColor(mode)) else null,
        modifier = GlanceModifier.size(size),
    )
}

@Composable
private fun Clock(font: ClockFont, digits: Dp, width: Dp, mode: WidgetBackground, stillTime: String?) {
    val context = LocalContext.current
    val snaps = LocalSnapScroll.current
    val shadow = mode == WidgetBackground.NONE
    val color = widgetTextColor(mode).getColor(context).toArgb()
    if (stillTime == null && !snaps) {
        val clock = RemoteViews(context.packageName, if (font == ClockFont.WIDE) R.layout.widget_clock_wide else R.layout.widget_clock)
        clock.setTextColor(R.id.widget_clock, color)
        AndroidRemoteViews(remoteViews = clock, modifier = GlanceModifier.size(width, digits * TEXT_BOX))
        return
    }
    val density = context.resources.displayMetrics.density
    val face = remember(font, digits, density, color, shadow, SystemFontState.enabled) {
        clockFace(context, font, digits.value * density, color, shadow)
    }
    val widthPx = width.value * density
    val is24Hour = DateFormat.is24HourFormat(context)
    val image = remember(face, widthPx, is24Hour, stillTime) {
        if (stillTime != null) face.still(stillTime, widthPx.toInt()) else LiveClock.placeholder(ClockSpec(face, is24Hour, widthPx))
    }
    Image(
        provider = ImageProvider(image),
        contentDescription = stillTime,
        contentScale = ContentScale.FillBounds,
        modifier = GlanceModifier.size(width, (face.row / density).dp),
    )
}
