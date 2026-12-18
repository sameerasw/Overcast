package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.sheets.LocalSheetAnimatedVisibilityScope
import com.sameerasw.overcast.ui.core.sheets.sheetSharedBounds
import com.sameerasw.overcast.ui.core.sheets.sheetSharedContainer
import com.sameerasw.overcast.ui.core.sheets.sheetSharedText
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.ForecastChange
import com.sameerasw.overcast.weather.ForecastChangeTracker
import com.sameerasw.overcast.weather.Nowcast
import com.sameerasw.overcast.weather.Nowcast.RAIN_THRESHOLD_MM
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherIconStyle
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.MinutelyPrecipitation
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherError
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt


enum class StormRisk { LOW, MODERATE, HIGH, VERY_HIGH }

// CAPE bands are the usual convective thresholds; any lightning potential bumps the risk to at least moderate.
internal fun stormRisk(cape: Double?, lightning: Double?): StormRisk? {
    if (cape == null && lightning == null) return null
    val fromCape = when {
        cape == null || cape < 300 -> StormRisk.LOW
        cape < 1000 -> StormRisk.MODERATE
        cape < 2500 -> StormRisk.HIGH
        else -> StormRisk.VERY_HIGH
    }
    return if ((lightning ?: 0.0) > 0.0 && fromCape == StormRisk.LOW) StormRisk.MODERATE else fromCape
}

internal fun stormRiskLabel(risk: StormRisk): Int = when (risk) {
    StormRisk.LOW -> R.string.pollen_level_low
    StormRisk.MODERATE -> R.string.aqi_moderate
    StormRisk.HIGH -> R.string.pollen_level_high
    StormRisk.VERY_HIGH -> R.string.pollen_level_very_high
}

internal fun formatDuration(context: Context, seconds: Double): String {
    val minutes = (seconds / 60).roundToInt()
    return context.getString(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
}


@Composable
fun NowcastBanner(snapshot: WeatherSnapshot, palette: WeatherPalette, units: WeatherUnits, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val slots = snapshot.extras?.minutely.orEmpty().filter { it.timeMillis + 15 * 60_000L > now }
    val message = remember(slots, now) { Nowcast.message(context, slots, now) } ?: return
    Surface(
        color = palette.card,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.rainSurface("nowcast").fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.rounded_rainy_24), contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
                Text(message, color = palette.onBase, style = MaterialTheme.typography.titleMedium)
            }
            val peak = slots.maxOfOrNull { it.mm } ?: 0.0
            val axisMax = max(peak, Nowcast.SCALE_FLOOR_MM)
            Text(
                stringResource(R.string.nowcast_peak, WeatherFormat.precipitation(peak, units.precipitation)),
                color = palette.onBaseMuted,
                style = MaterialTheme.typography.labelMedium,
            )
            Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                val stroke = 3.dp.toPx()
                val top = stroke
                val bottom = size.height - stroke / 2
                fun level(mm: Double) = if (mm < RAIN_THRESHOLD_MM) 0f else (mm / axisMax).toFloat().coerceIn(0f, 1f).coerceAtLeast(0.04f)
                val points = slots.mapIndexed { index, slot ->
                    Offset(
                        if (slots.size == 1) 0f else size.width * index / (slots.size - 1),
                        bottom - (bottom - top) * level(slot.mm),
                    )
                }
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (index in 1 until points.size) {
                        val previous = points[index - 1]
                        val point = points[index]
                        val midX = (previous.x + point.x) / 2
                        cubicTo(midX, previous.y, midX, point.y, point.x, point.y)
                    }
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(points.last().x, size.height)
                    lineTo(points.first().x, size.height)
                    close()
                }
                drawLine(palette.onBaseMuted.copy(alpha = 0.25f), Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
                drawPath(area, Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.45f), palette.accent.copy(alpha = 0f))))
                drawPath(line, palette.accent, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(palette.accent, radius = 4.5.dp.toPx(), center = points.first())
            }
            Row(Modifier.fillMaxWidth()) {
                listOf(R.string.nowcast_now, R.string.nowcast_hour, R.string.nowcast_two_hours).forEachIndexed { index, label ->
                    Text(
                        stringResource(label),
                        color = palette.onBaseMuted,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = when (index) {
                            0 -> TextAlign.Start
                            1 -> TextAlign.Center
                            else -> TextAlign.End
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun ChangesBanner(units: WeatherUnits, palette: WeatherPalette, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val latest by ForecastChangeTracker.latest.collectAsState()
    val now by rememberMinuteClock()
    val changes = latest?.takeIf { now - it.detectedAt < ForecastChangeTracker.SHOW_FOR_MS } ?: return
    fun time(millis: Long?) = millis?.let { formatHour(context, it) }
    val lines = changes.changes.map { change ->
        when (change) {
            is ForecastChange.RainTiming -> when {
                change.currentMillis == null -> context.getString(R.string.change_rain_cleared)
                change.previousMillis == null -> context.getString(R.string.change_rain_new, time(change.currentMillis))
                else -> context.getString(R.string.change_rain_moved, time(change.currentMillis), time(change.previousMillis))
            }
            is ForecastChange.TodayHigh -> context.getString(
                R.string.change_high,
                WeatherFormat.temperature(change.currentC, units.temperature),
                WeatherFormat.temperature(change.previousC, units.temperature),
            )
        }
    }
    Surface(
        color = palette.card,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.rainSurface("changes").fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 20.dp, top = 16.dp, bottom = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.rounded_history_24), contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.change_title), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
                lines.forEach { Text(it, color = palette.onBase, style = MaterialTheme.typography.bodyMedium) }
            }
            IconButton(onClick = {
                HapticUtil.performVirtualKeyHaptic(view)
                ForecastChangeTracker.dismiss()
            }) {
                Icon(painterResource(R.drawable.rounded_close_24), contentDescription = null, tint = palette.onBaseMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

internal fun uvText(context: Context, uv: Double): String {
    val level = when {
        uv < 3 -> R.string.uv_level_low
        uv < 6 -> R.string.uv_level_moderate
        uv < 8 -> R.string.uv_level_high
        uv < 11 -> R.string.uv_level_very_high
        else -> R.string.uv_level_extreme
    }
    return "${uv.roundToInt()} · ${context.getString(level)}"
}

internal fun hourDetails(context: Context, hour: HourlyForecast, units: WeatherUnits): List<Detail> = buildList {
    hour.feelsLikeC?.let { add(Detail(WeatherDetailSlot.TEMPERATURE, R.string.weather_detail_feels_like, WeatherFormat.temperature(it, units.temperature))) }
    add(Detail(WeatherDetailSlot.RAIN_CHANCE, R.string.weather_detail_rain_chance, "${hour.chanceOfRain}%"))
    hour.precipitationMm?.let { add(Detail(WeatherDetailSlot.PRECIPITATION, R.string.weather_detail_precipitation, WeatherFormat.precipitation(it, units.precipitation))) }
    hour.snowfallCm?.takeIf { it > 0 }?.let { add(Detail(WeatherDetailSlot.PRECIPITATION, R.string.weather_detail_snowfall, "%.1f cm".format(it))) }
    hour.humidity?.let { add(Detail(WeatherDetailSlot.HUMIDITY, R.string.weather_detail_humidity, "$it%")) }
    hour.windKph?.let {
        add(Detail(WeatherDetailSlot.WIND, R.string.weather_detail_wind, WeatherFormat.wind(it, units.wind) + (hour.windDirectionDeg?.let { d -> " ${compass(d)}" } ?: "")))
    }
    hour.windGustKph?.let { add(Detail(WeatherDetailSlot.GUSTS, R.string.weather_detail_gusts, WeatherFormat.wind(it, units.wind))) }
    hour.uvIndex?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_uv, uvText(context, it))) }
    hour.cloudCover?.let { add(Detail(WeatherDetailSlot.CLOUD_COVER, R.string.weather_detail_cloud_cover, "$it%")) }
    stormRisk(hour.cape, hour.lightningPotential)?.let { add(Detail(WeatherDetailSlot.RAIN_CHANCE, R.string.weather_detail_storm_risk, context.getString(stormRiskLabel(it)))) }
}

internal fun dayDetails(context: Context, day: DailyForecast, units: WeatherUnits): List<Detail> = buildList {
    add(Detail(WeatherDetailSlot.RAIN_CHANCE, R.string.weather_detail_rain_chance, "${day.chanceOfRain}%"))
    day.precipitationMm?.let { add(Detail(WeatherDetailSlot.PRECIPITATION, R.string.weather_detail_precipitation, WeatherFormat.precipitation(it, units.precipitation))) }
    day.precipitationHours?.takeIf { it > 0 }?.let { add(Detail(WeatherDetailSlot.PRECIPITATION, R.string.weather_detail_rain_hours, "${it.roundToInt()} h")) }
    day.snowfallCm?.takeIf { it > 0 }?.let { add(Detail(WeatherDetailSlot.PRECIPITATION, R.string.weather_detail_snowfall, "%.1f cm".format(it))) }
    day.sunshineSeconds?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_sunshine, formatDuration(context, it))) }
    day.daylightSeconds?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_daylight, formatDuration(context, it))) }
    day.windMaxKph?.let {
        add(Detail(WeatherDetailSlot.WIND, R.string.weather_detail_wind, WeatherFormat.wind(it, units.wind) + (day.windDirectionDeg?.let { d -> " ${compass(d)}" } ?: "")))
    }
    day.windGustMaxKph?.let { add(Detail(WeatherDetailSlot.GUSTS, R.string.weather_detail_gusts, WeatherFormat.wind(it, units.wind))) }
    day.uvIndex?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_uv, uvText(context, it))) }
    day.sunriseMillis?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_sunrise, formatHour(context, it))) }
    day.sunsetMillis?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_sunset, formatHour(context, it))) }
}

internal const val SHEET_MENU_SURFACE_KEY = "surface_menu"
internal const val SHEET_AI_SURFACE_KEY = "surface_ai"
private val FLOATING_BUTTONS_HEIGHT = 64.dp
private val FLOATING_BUTTON_WIDTH = 88.dp
private val FLOATING_BUTTONS_BOTTOM_MARGIN = 24.dp
private const val BACK_WIDTH_DROP = 0.1f
private val BACK_LEAN = 16.dp

internal sealed interface ForecastSheetTarget {
    val key: String
    val shape: Shape
    val details: List<Detail>

    data class Hour(
        val hour: HourlyForecast,
        val hourLabel: String,
        val tempLabel: String,
        override val details: List<Detail>,
        override val key: String,
        override val shape: Shape,
        val anchorRect: Rect? = null,
    ) : ForecastSheetTarget

    data class Day(
        val day: DailyForecast,
        val dayLabel: String,
        val lowLabel: String,
        val highLabel: String,
        override val details: List<Detail>,
        override val key: String,
        override val shape: Shape,
    ) : ForecastSheetTarget

    data object Menu : ForecastSheetTarget {
        override val key: String = SHEET_MENU_SURFACE_KEY
        override val shape: Shape = RoundedCornerShape(28.dp)
        override val details: List<Detail> = emptyList()
    }

    data class Ai(val advice: String) : ForecastSheetTarget {
        override val key: String = SHEET_AI_SURFACE_KEY
        override val shape: Shape = RoundedCornerShape(28.dp)
        override val details: List<Detail> = emptyList()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BoxScope.WeatherFloatingButtons(
    visible: Boolean,
    compact: Boolean,
    condition: WeatherCondition,
    isDay: Boolean,
    advice: String?,
    palette: WeatherPalette,
    host: ForecastSheetHost,
    onOpenMenu: () -> Unit,
    onOpenAi: (String) -> Unit,
) {
    val view = LocalView.current
    val buttonColors = ButtonDefaults.buttonColors(
        containerColor = palette.accent,
        contentColor = Color.Black,
    )
    val compactProgress by animateFloatAsState(
        targetValue = if (compact) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "floatingCompact",
    )
    val aiPresence by animateFloatAsState(
        targetValue = if (advice == null) 0f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "floatingAi",
    )
    val aiProgress = if (advice == null) 0f else aiPresence * (1f - compactProgress * 1.6f).coerceIn(0f, 1f)
    val buttonHeight = lerp(FLOATING_BUTTONS_HEIGHT, 48.dp, compactProgress)
    val menuWidth = lerp(FLOATING_BUTTON_WIDTH, 48.dp, compactProgress)
    val iconSize = lerp(28.dp, 22.dp, compactProgress)
    val endCorner = lerp(6.dp, buttonHeight / 2, if (advice == null) 1f else maxOf(compactProgress, 1f - aiPresence))
    val splitGap = lerp(0.dp, SplitButtonDefaults.Spacing, aiProgress)
    val aiWidth = lerp(0.dp, FLOATING_BUTTON_WIDTH, aiProgress)
    val menuShape = RoundedCornerShape(
        topStart = buttonHeight / 2,
        bottomStart = buttonHeight / 2,
        topEnd = endCorner,
        bottomEnd = endCorner,
    )

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = FLOATING_BUTTONS_BOTTOM_MARGIN),
        enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 2 } + scaleIn(tween(200), initialScale = 0.85f),
        exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 2 } + scaleOut(tween(160), targetScale = 0.85f),
    ) {
        Row(
            modifier = Modifier.height(FLOATING_BUTTONS_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        MorphSource(
            host = host,
            sharedKey = SHEET_MENU_SURFACE_KEY,
            shape = menuShape,
            isOpen = { it is ForecastSheetTarget.Menu },
        ) { morphModifier ->
            Button(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onOpenMenu()
                },
                shape = menuShape,
                colors = buttonColors,
                contentPadding = PaddingValues(0.dp),
                modifier = morphModifier.size(width = menuWidth, height = buttonHeight),
            ) {
                WeatherIcon(
                    condition = condition,
                    isDay = isDay,
                    tint = Color.Black,
                    modifier = Modifier.size(iconSize),
                    style = WeatherIconStyle.FILLED,
                )
            }
        }
        if (aiProgress > 0f && advice != null) {
            Spacer(Modifier.width(splitGap))
            val trailingShape = SplitButtonDefaults.trailingButtonShapesFor(FLOATING_BUTTONS_HEIGHT).shape
            Box(
                modifier = Modifier
                    .width(aiWidth)
                    .height(FLOATING_BUTTONS_HEIGHT)
                    .graphicsLayer {
                        alpha = aiProgress
                        val scale = 0.75f + 0.25f * aiProgress
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                MorphSource(
                    host = host,
                    sharedKey = SHEET_AI_SURFACE_KEY,
                    shape = trailingShape,
                    isOpen = { it is ForecastSheetTarget.Ai },
                ) { morphModifier ->
                    SplitButtonDefaults.TrailingButton(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            onOpenAi(advice)
                        },
                        shapes = SplitButtonDefaults.trailingButtonShapesFor(FLOATING_BUTTONS_HEIGHT),
                        colors = buttonColors,
                        modifier = morphModifier.size(width = FLOATING_BUTTON_WIDTH, height = FLOATING_BUTTONS_HEIGHT),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.filled_auto_awesome_24),
                            contentDescription = stringResource(R.string.ai_section_title),
                            modifier = Modifier.size(SplitButtonDefaults.leadingButtonIconSizeFor(FLOATING_BUTTONS_HEIGHT)),
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun MorphSource(
    host: ForecastSheetHost,
    sharedKey: String,
    shape: Shape,
    isOpen: (ForecastSheetTarget?) -> Boolean,
    content: @Composable (Modifier) -> Unit,
) {
    val transition = host.transition
    val active = host.pendingAnchor != null || transition.currentState != null || transition.targetState != null
    Box {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            if (!active) {
                content(Modifier)
            } else {
                if (isOpen(transition.currentState) || isOpen(transition.targetState)) {
                    CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides null) {
                        content(Modifier.alpha(0f))
                    }
                }
                transition.AnimatedVisibility(visible = { !isOpen(it) }, enter = fadeIn(), exit = fadeOut()) {
                    CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
                        content(Modifier.sheetSharedContainer(sharedKey, shape))
                    }
                }
            }
        }
    }
}

internal class ForecastSheetHost(
    val transition: Transition<ForecastSheetTarget?>,
    val pendingAnchor: ForecastSheetTarget?,
    val open: (ForecastSheetTarget) -> Unit,
    val close: () -> Unit,
)

internal val LocalForecastSheetHost = compositionLocalOf<ForecastSheetHost?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoxScope.ForecastDetailSheetOverlay(
    host: ForecastSheetHost,
    palette: WeatherPalette,
    overlayOrigin: Offset,
    snapshot: WeatherSnapshot?,
    error: WeatherError?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val transition = host.transition
    val isOpen = transition.targetState != null || transition.currentState != null || host.pendingAnchor != null
    if (!isOpen) return

    val backProgress = remember { Animatable(0f) }
    var backFromLeftEdge by remember { mutableStateOf(true) }
    val backScope = rememberCoroutineScope()
    val isFullyClosed = transition.currentState == null && transition.targetState == null
    LaunchedEffect(isFullyClosed) {
        if (isFullyClosed) backProgress.snapTo(0f)
    }
    PredictiveBackHandler(enabled = transition.targetState != null) { events ->
        try {
            events.collect { event ->
                backFromLeftEdge = event.swipeEdge == BackEventCompat.EDGE_LEFT
                backProgress.snapTo(event.progress)
            }
            host.close()
        } catch (e: CancellationException) {
            backScope.launch { backProgress.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
            throw e
        }
    }

    transition.AnimatedVisibility(
        visible = { it != null },
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BottomSheetDefaults.ScrimColor)
                .clickable(interactionSource = null, indication = null, onClick = host.close),
        )
    }

    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.82f).dp
    val sheetShape = RoundedCornerShape(28.dp)
    val shown = transition.targetState ?: transition.currentState ?: host.pendingAnchor
    val density = LocalDensity.current

    if (shown is ForecastSheetTarget.Hour && shown.anchorRect != null) {
        val rect = shown.anchorRect
        val localX = (rect.left - overlayOrigin.x).roundToInt()
        val localY = (rect.top - overlayOrigin.y).roundToInt()
        val widthDp = with(density) { rect.width.toDp() }
        val heightDp = with(density) { rect.height.toDp() }
        transition.AnimatedVisibility(
            visible = { it == null },
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .offset { IntOffset(localX, localY) }
                .size(widthDp, heightDp),
        ) {
            CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .sheetSharedContainer(shown.key, shown.shape)
                        .clip(shown.shape)
                        .background(palette.card)
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        shown.hourLabel,
                        color = palette.onBaseMuted,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.sheetSharedText("hour_title_${shown.hour.timeMillis}"),
                    )
                    WeatherIcon(
                        shown.hour.condition,
                        shown.hour.isDay,
                        palette.accent,
                        Modifier
                            .size(32.dp)
                            .sheetSharedBounds("hour_icon_${shown.hour.timeMillis}"),
                    )
                    Text(
                        shown.tempLabel,
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.sheetSharedText("hour_temp_${shown.hour.timeMillis}"),
                    )
                    Text(
                        if (shown.hour.chanceOfRain > 0) "${shown.hour.chanceOfRain}%" else " ",
                        color = palette.accent,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    transition.AnimatedVisibility(
        visible = { it != null },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        val currentShown = transition.targetState ?: transition.currentState ?: return@AnimatedVisibility
        val isMorphing = transition.currentState != transition.targetState
        val scope = rememberCoroutineScope()
        val dismissDistancePx = with(density) { 120.dp.toPx() }
        var dragOffset by remember(currentShown.key) { mutableFloatStateOf(0f) }
        val scrollState = rememberScrollState()

        fun settle(velocity: Float) {
            if (dragOffset > dismissDistancePx || velocity > 1800f) {
                host.close()
            } else if (dragOffset > 0f) {
                scope.launch {
                    val anim = Animatable(dragOffset)
                    anim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) {
                        dragOffset = value
                    }
                }
            }
        }

        val nestedScroll = remember(isMorphing) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (isMorphing || available.y >= 0f || dragOffset <= 0f) return Offset.Zero
                    val next = (dragOffset + available.y).coerceAtLeast(0f)
                    val consumed = next - dragOffset
                    dragOffset = next
                    return Offset(0f, consumed)
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (isMorphing || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                    if (scrollState.value == 0) {
                        dragOffset = (dragOffset + available.y).coerceAtLeast(0f)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragOffset > 0f) {
                        settle(available.y)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
            Surface(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val progress = backProgress.value
                        val narrowPx = (constraints.maxWidth * BACK_WIDTH_DROP * progress).roundToInt()
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = (constraints.minWidth - narrowPx).coerceAtLeast(0),
                                maxWidth = constraints.maxWidth - narrowPx,
                            ),
                        )
                        val leanPx = (if (backFromLeftEdge) 1f else -1f) * BACK_LEAN.toPx() * progress
                        layout(placeable.width + narrowPx, placeable.height) {
                            placeable.place(x = narrowPx / 2 + leanPx.roundToInt(), y = 0)
                        }
                    }
                    .fillMaxWidth()
                    .offset { IntOffset(0, dragOffset.roundToInt()) }
                    .sheetSharedContainer(currentShown.key, sheetShape)
                    .heightIn(max = maxHeight),
                shape = sheetShape,
                color = palette.card.compositeOver(palette.base),
            ) {
                Column(
                    modifier = Modifier
                        .nestedScroll(nestedScroll)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .draggable(
                                enabled = !isMorphing,
                                state = rememberDraggableState { delta -> dragOffset = (dragOffset + delta).coerceAtLeast(0f) },
                                orientation = Orientation.Vertical,
                                onDragStopped = { velocity -> settle(velocity) },
                            )
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 32.dp, height = 4.dp)
                                .background(palette.onBaseMuted.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
                        )
                    }

                    transition.AnimatedContent(
                        transitionSpec = {
                            (fadeIn(tween(durationMillis = 220, delayMillis = 90)) togetherWith fadeOut(tween(durationMillis = 90)))
                                .using(
                                    SizeTransform(clip = false) { _, _ ->
                                        spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                            visibilityThreshold = IntSize.VisibilityThreshold,
                                        )
                                    },
                                )
                        },
                        contentKey = { it?.key },
                    ) { state ->
                        if (state == null) return@AnimatedContent
                        CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
                            when (state) {
                                is ForecastSheetTarget.Menu -> {
                                    if (snapshot != null) {
                                        MenuSheetContent(
                                            snapshot = snapshot,
                                            error = error,
                                            palette = palette,
                                            refreshing = refreshing,
                                            onRefresh = onRefresh,
                                            onShare = {
                                                host.close()
                                                onShare()
                                            },
                                            onOpenSettings = {
                                                host.close()
                                                onOpenSettings()
                                            },
                                        )
                                    }
                                }
                                is ForecastSheetTarget.Ai -> {
                                    AiSheetContent(advice = state.advice, palette = palette)
                                }
                                is ForecastSheetTarget.Hour,
                                is ForecastSheetTarget.Day,
                                -> {
                                    Column {
                                        ForecastSheetHeader(state, palette)
                                        Spacer(Modifier.height(8.dp))
                                        state.details.chunked(2).forEach { row ->
                                            Row(Modifier.fillMaxWidth()) {
                                                row.forEach { DetailTile(it, palette, Modifier.weight(1f)) }
                                                if (row.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                        Spacer(Modifier.height(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuSheetContent(
    snapshot: WeatherSnapshot,
    error: WeatherError?,
    palette: WeatherPalette,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(snapshot.updatedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000L)
        }
    }
    val age = DateUtils.getRelativeTimeSpanString(
        snapshot.updatedAt,
        maxOf(now, snapshot.updatedAt),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()

    Column(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoundedCardContainer(cornerRadius = 24.dp, spacing = 2.dp) {
            ListItem(
                headlineContent = {
                    Text(
                        text = error?.let { errorLabel(context, it) } ?: providerLabel(snapshot.providerId),
                        color = palette.accent,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = {
                    Text(
                        text = stringResource(R.string.weather_updated_at, age),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onBaseMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingContent = { RefreshIcon(refreshing, palette.accent) },
                colors = ListItemDefaults.colors(containerColor = palette.card),
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onRefresh()
                    },
            )
        }

        RoundedCardContainer(cornerRadius = 24.dp, spacing = 2.dp) {
            MenuRow(
                iconRes = R.drawable.rounded_share_24,
                title = stringResource(R.string.share_action),
                palette = palette,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onShare()
                },
            )
            MenuRow(
                iconRes = R.drawable.rounded_settings_24,
                title = stringResource(R.string.weather_open_settings),
                palette = palette,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onOpenSettings()
                },
            )
        }
    }
}

@Composable
private fun MenuRow(
    iconRes: Int,
    title: String,
    palette: WeatherPalette,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
            )
        },
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.onBase,
            )
        },
        colors = ListItemDefaults.colors(containerColor = palette.card),
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .clickable(onClick = onClick),
    )
}

@Composable
private fun AiSheetContent(advice: String, palette: WeatherPalette) {
    val contentWidth = LocalConfiguration.current.screenWidthDp.dp - 56.dp
    Column(
        modifier = Modifier
            .wrapContentWidth(align = Alignment.Start, unbounded = true)
            .width(contentWidth)
            .padding(horizontal = 8.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_auto_awesome_24),
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = stringResource(R.string.ai_section_title),
                color = palette.onBase,
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        adviceLines(advice).forEach { line ->
            Text(line, color = palette.onBase, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ForecastSheetHeader(target: ForecastSheetTarget, palette: WeatherPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (target) {
            is ForecastSheetTarget.Hour -> {
                WeatherIcon(
                    target.hour.condition,
                    target.hour.isDay,
                    palette.accent,
                    Modifier
                        .size(34.dp)
                        .sheetSharedBounds("hour_icon_${target.hour.timeMillis}"),
                )
                Text(
                    target.hourLabel,
                    color = palette.onBase,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .weight(1f)
                        .sheetSharedText("hour_title_${target.hour.timeMillis}"),
                )
                Text(
                    target.tempLabel,
                    color = palette.onBase,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.sheetSharedText("hour_temp_${target.hour.timeMillis}"),
                )
            }
            is ForecastSheetTarget.Day -> {
                WeatherIcon(
                    target.day.condition,
                    true,
                    palette.accent,
                    Modifier
                        .size(32.dp)
                        .sheetSharedBounds("day_icon_${target.day.dayMillis}"),
                )
                Text(
                    target.dayLabel,
                    color = palette.onBase,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .weight(1f)
                        .sheetSharedText("day_title_${target.day.dayMillis}"),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        target.lowLabel,
                        color = palette.onBaseMuted,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.sheetSharedText("day_low_${target.day.dayMillis}"),
                    )
                    Text(
                        target.highLabel,
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.sheetSharedText("day_high_${target.day.dayMillis}"),
                    )
                }
            }
            ForecastSheetTarget.Menu,
            is ForecastSheetTarget.Ai,
            -> Unit
        }
    }
}
