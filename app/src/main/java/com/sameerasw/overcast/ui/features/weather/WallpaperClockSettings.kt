package com.sameerasw.overcast.ui.features.weather

import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.scene.SceneRepository
import com.sameerasw.overcast.weather.wallpaper.WallpaperClock
import com.sameerasw.overcast.weather.wallpaper.WallpaperClockControl
import com.sameerasw.overcast.weather.wallpaper.WallpaperClockStyle
import com.sameerasw.overcast.weather.wallpaper.WallpaperStill
import com.sameerasw.overcast.weather.widget.usesLightSky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val PREVIEW_MAX_HEIGHT = 280.dp
private const val PREVIEW_WINDOW_SHARE = 0.36f
private const val SLIDER_TICKS = 40
private const val MINUTE_MS = 60_000L
private const val DIGIT_CHANGE_MS = 1_000L

@Composable
internal fun WallpaperPreview(style: WallpaperClockStyle?, theme: String) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val settings = remember { SettingsRepository(context) }
    val window = LocalWindowInfo.current.containerSize
    if (window.width <= 0 || window.height <= 0) return
    val aspect = window.width.toFloat() / window.height
    var filled by rememberSaveable { mutableStateOf(false) }
    var fillWidthPx by remember { mutableIntStateOf(0) }
    val smallHeight = with(density) { minOf(PREVIEW_MAX_HEIGHT, (window.height * PREVIEW_WINDOW_SHARE).toDp()) }
    val fillHeight = with(density) { (fillWidthPx / aspect).toDp() }
    val height by animateDpAsState(if (filled && fillWidthPx > 0) fillHeight else smallHeight, label = "wallpaperPreviewHeight")
    // Rendered once at the filled size, so zooming only scales it.
    val widthPx = fillWidthPx
    val heightPx = (fillWidthPx / aspect).roundToInt()
    val scale = density.density * widthPx / window.width

    val state by WeatherRepository.state.collectAsState()
    val real = state.snapshot
    val light = usesLightSky(fullLight = true, themeMode = theme, systemDark = isSystemInDarkTheme())
    val still by produceState<WallpaperStill?>(null, real, widthPx, heightPx, light) {
        if (widthPx <= 0 || heightPx <= 0) return@produceState
        value = withContext(Dispatchers.Default) {
            val timeOverride = settings.getSimulatedTimeOfDay()
            val time = WeatherSimulation.timeFor(real, timeOverride, System.currentTimeMillis())
            val scene = real?.let { runCatching { SceneRepository.current(context, it.locationName) }.getOrNull() }
            WallpaperStill.render(context, real?.atSkyTime(time), time, timeOverride, scene, widthPx, heightPx, scale, light)
        }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            val into = now % MINUTE_MS
            if (into < DIGIT_CHANGE_MS) withFrameNanos { } else delay(MINUTE_MS - into)
        }
    }
    val clock = remember { WallpaperClock(context) }
    val imagePaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val maskPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) } }
    val view = LocalView.current
    Box(Modifier.fillMaxWidth().onSizeChanged { fillWidthPx = it.width }, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(height * aspect, height)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceBright)
                .clickable {
                    HapticUtil.performUIHaptic(view)
                    filled = !filled
                },
        ) {
            val shown = still ?: return@Canvas
            val area = RectF(0f, 0f, size.width, size.height)
            val drawnScale = density.density * size.width / window.width
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawBitmap(shown.image, null, area, imagePaint)
                if (style != null) {
                    val mask = shown.mask.takeIf { style.behindScene }
                    clock.draw(canvas.nativeCanvas, style, size.width, size.height, drawnScale, now, ink = shown.ink, hide = mask?.let { { layer: NativeCanvas -> layer.drawBitmap(it, null, area, maskPaint) } })
                }
            }
        }
    }
}

@Composable
internal fun WallpaperClockControls(style: WallpaperClockStyle, settings: SettingsRepository, onChange: (WallpaperClockStyle) -> Unit) {
    val view = LocalView.current
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        val formats = listOf(false to stringResource(R.string.wallpaper_clock_12h), true to stringResource(R.string.wallpaper_clock_24h))
        SegmentedPicker(
            items = formats,
            selectedItem = formats.first { it.first == style.is24h },
            onItemSelected = { (is24h, _) ->
                onChange(style.copy(is24h = is24h))
                settings.putBoolean(SettingsRepository.KEY_WALLPAPER_CLOCK_24H, is24h)
            },
            labelProvider = { it.second },
            modifier = Modifier.fillMaxWidth(),
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_location_city_24,
            title = stringResource(R.string.wallpaper_clock_behind_scene),
            isChecked = style.behindScene,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                onChange(style.copy(behindScene = it))
                settings.setWallpaperClockBehindScene(it)
            },
        )
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceBright).padding(horizontal = 16.dp, vertical = 8.dp)) {
            WallpaperClockControl.entries.forEach { control ->
                ClockSlider(
                    control = control,
                    value = style[control],
                    onChange = { onChange(style.with(control, it)) },
                    onSave = { settings.putFloat(control.key, it) },
                )
            }
        }
    }
}

// Holding the name puts it back to its default.
@Composable
private fun ClockSlider(control: WallpaperClockControl, value: Float, onChange: (Float) -> Unit, onSave: (Float) -> Unit) {
    val view = LocalView.current
    val change by rememberUpdatedState(onChange)
    val save by rememberUpdatedState(onSave)
    val current by rememberUpdatedState(value)
    val span = control.range.endInclusive - control.range.start
    fun tick(at: Float) = ((at - control.range.start) / span * SLIDER_TICKS).roundToInt()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(control.titleRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            modifier = Modifier
                .width(112.dp)
                .pointerInput(control) {
                    detectTapGestures(
                        onLongPress = {
                            HapticUtil.performHeavyHaptic(view)
                            change(control.default)
                            save(control.default)
                        },
                    )
                },
        )
        Slider(
            value = value,
            onValueChange = {
                if (tick(it) != tick(current)) HapticUtil.performSliderHaptic(view)
                change(it)
            },
            onValueChangeFinished = { save(current) },
            valueRange = control.range,
            modifier = Modifier.weight(1f),
        )
    }
}
