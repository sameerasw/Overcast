package com.sameerasw.overcast.ui.components

import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.WeatherIconStyle
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import com.sameerasw.overcast.weather.model.WeatherCondition

private const val DARK_TINT = 0.3f

val LocalWeatherIconStyle = staticCompositionLocalOf<WeatherIconSet> { WeatherIconStyle.Default }

@Composable
fun WeatherIcon(
    condition: WeatherCondition,
    isDay: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    style: WeatherIconSet = LocalWeatherIconStyle.current,
    contentDescription: String? = null,
) = WeatherArt(style.art(WeatherIconSlot.of(condition, isDay)), tint, modifier, contentDescription)

@Composable
fun WeatherIcon(
    slot: WeatherIconSlot,
    tint: Color,
    modifier: Modifier = Modifier,
    style: WeatherIconSet = LocalWeatherIconStyle.current,
) = WeatherArt(style.art(slot), tint, modifier)

@Composable
fun WeatherDetailIcon(
    slot: WeatherDetailSlot,
    tint: Color,
    modifier: Modifier = Modifier,
    style: WeatherIconSet = LocalWeatherIconStyle.current,
) = WeatherArt(style.art(slot), tint, modifier, readsOnLight = true)

@Composable
private fun WeatherArt(art: WeatherIconArt, tint: Color, modifier: Modifier, contentDescription: String? = null, readsOnLight: Boolean = false) {
    val painter = artPainter(art)
    if (art.tintable) {
        Icon(painter, contentDescription, tint = tint, modifier = modifier)
    } else {
        val context = LocalContext.current
        // The tint is only ever this dark on a light background.
        val onLight = readsOnLight && tint.luminance() < DARK_TINT
        val filter = remember(art, onLight) { if (onLight) lightTileFilter(context, art) else null }
        Image(painter, contentDescription, modifier = modifier, colorFilter = filter)
    }
}

@Composable
private fun artPainter(art: WeatherIconArt): Painter = when (art) {
    is WeatherIconArt.Resource -> painterResource(art.res)
    is WeatherIconArt.Picture ->
        remember(art) { WeatherIconPacks.bitmap(art)?.let { BitmapPainter(it.asImageBitmap(), filterQuality = FilterQuality.High) } }
            ?: painterResource(R.drawable.rounded_cloud_24)
}
