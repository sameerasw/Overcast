package com.sameerasw.overcast.ui.features.weather

import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.sameerasw.overcast.weather.isRtlLocale
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.rtlSign
import kotlinx.coroutines.delay
import com.sameerasw.overcast.ui.modifiers.containHorizontalScroll
import com.sameerasw.overcast.weather.WeatherTime
import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import com.sameerasw.overcast.ui.core.sheets.LocalSheetAnimatedVisibilityScope
import com.sameerasw.overcast.ui.core.sheets.sheetSharedBounds
import com.sameerasw.overcast.ui.core.sheets.sheetSharedContainer
import com.sameerasw.overcast.ui.core.sheets.sheetSharedElement
import com.sameerasw.overcast.ui.core.sheets.sheetSharedText
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.DeviceUtils
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.effects.EffectQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.roundToInt
import com.sameerasw.overcast.weather.extra.HistoryDay
import com.sameerasw.overcast.weather.TemperatureUnit
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.ZoneId
import java.util.Calendar
import java.util.Date

private const val TREND_HOURS = 24

@Composable
internal fun WeatherCard(
    surfaceKey: String,
    iconRes: Int,
    title: String,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    header: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        color = palette.card,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.rainSurface(surfaceKey).fillMaxWidth(),
    ) {
        Column {
            if (header != null) {
                Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) { header() }
                }
            }
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = if (header != null) 14.dp else 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (header == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(iconRes), contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
                        Text(title, color = palette.onBase, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                        trailing?.let { Text(it, color = palette.onBaseMuted, style = MaterialTheme.typography.labelLarge) }
                    }
                }
                content()
            }
        }
    }
}

@Composable
fun TrendSection(snapshot: WeatherSnapshot, units: WeatherUnits, palette: WeatherPalette, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val hours = remember(snapshot, now) { snapshot.upcomingHours(now).take(TREND_HOURS) }
    if (hours.size < 4) return
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = palette.onBaseMuted)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = palette.onBase)
    val minTemp = hours.minOf { it.tempC }
    val maxTemp = hours.maxOf { it.tempC }
    WeatherCard("trend", R.drawable.rounded_show_chart_24, stringResource(R.string.trend_title), palette, modifier) {
        Canvas(Modifier.fillMaxWidth().height(150.dp).spoken(Spoken.trend(context, hours, units.temperature))) {
            val labelBand = 18.dp.toPx()
            val valueBand = 16.dp.toPx()
            val rainBand = 36.dp.toPx()
            val chartTop = valueBand
            val chartBottom = size.height - labelBand - rainBand - 8.dp.toPx()
            val step = size.width / (hours.size - 1)
            val span = (maxTemp - minTemp).coerceAtLeast(1.0)
            fun yFor(temp: Double) = (chartBottom - (temp - minTemp) / span * (chartBottom - chartTop)).toFloat()
            fun mx(x: Float) = if (layoutDirection == LayoutDirection.Rtl) size.width - x else x

            val barWidth = (step * 0.55f).coerceAtMost(10.dp.toPx())
            val rainBottom = size.height - labelBand
            hours.forEachIndexed { index, hour ->
                if (hour.chanceOfRain <= 0) return@forEachIndexed
                val barHeight = rainBand * hour.chanceOfRain / 100f
                drawRoundRect(
                    color = palette.accent.copy(alpha = 0.25f + 0.55f * hour.chanceOfRain / 100f),
                    topLeft = Offset(mx(index * step) - barWidth / 2, rainBottom - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2, barWidth / 2),
                )
            }

            val path = Path()
            hours.forEachIndexed { index, hour ->
                val x = index * step
                val y = yFor(hour.tempC)
                if (index == 0) {
                    path.moveTo(mx(x), y)
                } else {
                    val px = (index - 1) * step
                    val py = yFor(hours[index - 1].tempC)
                    path.cubicTo(mx(px + step / 2), py, mx(x - step / 2), y, mx(x), y)
                }
            }
            drawPath(path, palette.accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))

            val extremes = listOf(hours.indexOfFirst { it.tempC == maxTemp }, hours.indexOfFirst { it.tempC == minTemp }).distinct()
            extremes.forEach { index ->
                val x = mx(index * step)
                val y = yFor(hours[index].tempC)
                drawCircle(palette.onBase, radius = 4.dp.toPx(), center = Offset(x, y))
                val layout = measurer.measure(WeatherFormat.temperature(hours[index].tempC, units.temperature), valueStyle)
                val above = hours[index].tempC == maxTemp
                drawText(
                    layout,
                    topLeft = Offset(
                        (x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width),
                        if (above) y - layout.size.height - 4.dp.toPx() else y + 6.dp.toPx(),
                    ),
                )
            }

            hours.forEachIndexed { index, hour ->
                if (index % 6 != 0) return@forEachIndexed
                val layout = measurer.measure(formatHour(context, hour.timeMillis), labelStyle)
                drawText(
                    layout,
                    topLeft = Offset((mx(index * step) - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width), size.height - layout.size.height),
                )
            }
        }
    }
}

private const val HISTORY_ATTEMPTS = 4
private const val HISTORY_RETRY_MS = 5_000L

@Composable
internal fun DayTrendSection(snapshot: WeatherSnapshot, units: WeatherUnits, palette: WeatherPalette, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val state = LocalMapFullscreenHost.current?.dayTrend ?: remember { DayTrendState() }
    LaunchedEffect(state, snapshot.locationName, snapshot.updatedAt) {
        for (attempt in 1..HISTORY_ATTEMPTS) {
            if (state.load(context, snapshot.locationName)) break
            delay(HISTORY_RETRY_MS * attempt)
        }
    }
    val data = state.data ?: return
    val selectedView = state.view.takeIf { it in data.views } ?: data.views.first()
    val transition = state.transition
    val dayCount = data.count(selectedView)
    val daysLabel = pluralStringResource(R.plurals.day_trend_days, dayCount, dayCount).localized()
    val anomalyLabel = data.averageAnomalyC(selectedView)?.let { anomalyText(it, units) }
    val cardShape = RoundedCornerShape(28.dp)
    val isInFullscreen = transition?.let { it.currentState || it.targetState } ?: false

    @Composable
    fun CardContent(cardModifier: Modifier) {
        WeatherCard(
            surfaceKey = "day_trend",
            iconRes = selectedView.iconRes,
            title = stringResource(selectedView.labelRes),
            palette = palette,
            modifier = cardModifier.then(
                if (transition != null) {
                    Modifier.clickable(onClickLabel = stringResource(R.string.day_dial_fullscreen)) {
                        HapticUtil.performVirtualKeyHaptic(view)
                        state.fullscreen = true
                    }
                } else {
                    Modifier
                },
            ),
            header = if (data.views.size > 1) {
                {
                    SegmentedPicker(
                        items = data.views,
                        selectedItem = selectedView,
                        onItemSelected = { state.view = it },
                        labelProvider = { context.getString(it.labelRes) },
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = Color.Transparent,
                        contentPadding = PaddingValues(0.dp),
                    )
                }
            } else {
                null
            },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(daysLabel, color = palette.onBase, style = MaterialTheme.typography.titleMedium)
                anomalyLabel?.let { Text(it, color = palette.onBaseMuted, style = MaterialTheme.typography.labelLarge) }
            }
            DayTrendCardGraph(
                data,
                selectedView,
                palette,
                Modifier
                    .spoken(Spoken.dayRange(context, data.shown(selectedView), units.temperature))
                    .fillMaxWidth()
                    .height(120.dp)
                    .sheetSharedElement(DAY_TREND_GRAPH_KEY),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetSharedBounds(DAY_TREND_LEGEND_KEY),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Legend(palette.accent, stringResource(R.string.history_actual), palette)
                    Legend(palette.onBaseMuted, stringResource(R.string.history_usual), palette)
                }
                if (transition != null) {
                    Icon(
                        painterResource(R.drawable.rounded_fullscreen_24),
                        contentDescription = null,
                        tint = palette.onBaseMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (transition == null) {
        CardContent(modifier)
    } else {
        Box(modifier) {
            if (isInFullscreen) {
                CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides null) {
                    CardContent(Modifier.alpha(0f))
                }
            }
            transition.AnimatedVisibility(
                visible = { !it },
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
                    CardContent(Modifier.sheetSharedContainer(DAY_TREND_CARD_KEY, cardShape))
                }
            }
        }
    }
}

private fun anomalyText(anomalyC: Double, units: WeatherUnits): String =
    "%+.1f°".format(if (units.temperature == TemperatureUnit.FAHRENHEIT) anomalyC * 9 / 5 else anomalyC).localized()

// A window onto one side of the timeline; switching views slides it across today.
@Composable
private fun DayTrendCardGraph(data: DayTrendData, selectedView: DayTrendView, palette: WeatherPalette, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = palette.onBaseMuted)
    val todayLabel = stringResource(R.string.weather_detail_today)
    val pan by animateFloatAsState(
        targetValue = if (selectedView == DayTrendView.UPCOMING) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "dayTrendPan",
    )
    val days = data.days
    val today = data.todayIndex
    val temps = remember(data) { days.map { it.highC } + days.mapNotNull { it.normalHighC } }
    val low = remember(temps) { temps.min() }
    val span = remember(temps) { (temps.max() - low).coerceAtLeast(1.0) }
    val firstLabel = remember(data) { WeatherTime.dateFormatter("dMMM").format(Date(days.first().dayMillis)) }
    val lastLabel = remember(data) { WeatherTime.dateFormatter("dMMM").format(Date(days.last().dayMillis)) }

    Canvas(modifier) {
        val top = 6.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        val bleed = 4.dp.toPx()
        val step = lerp(
            size.width / today.coerceAtLeast(1),
            size.width / (days.lastIndex - today).coerceAtLeast(1),
            pan,
        )
        fun x(index: Int): Float {
            val x = (index - today * pan) * step
            return if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
        }
        fun y(temp: Double) = (bottom - (temp - low) / span * (bottom - top)).toFloat()
        fun line(selector: (HistoryDay) -> Double?): Path {
            val path = Path()
            var started = false
            days.forEachIndexed { index, day ->
                val value = selector(day) ?: return@forEachIndexed
                if (!started) path.moveTo(x(index), y(value)) else path.lineTo(x(index), y(value))
                started = true
            }
            return path
        }
        clipRect(left = -bleed, right = size.width + bleed) {
            drawPath(
                line { it.normalHighC },
                palette.onBaseMuted.copy(alpha = 0.6f),
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
            )
            drawPath(line { it.highC }, palette.accent, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(palette.accent, radius = 4.dp.toPx(), center = Offset(x(today), y(days[today].highC)))
        }
        fun label(text: String, index: Int, alpha: Float) {
            if (alpha <= 0f) return
            val layout = measurer.measure(text, labelStyle)
            val left = (x(index) - layout.size.width / 2f).coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f))
            drawText(layout, topLeft = Offset(left, size.height - layout.size.height), alpha = alpha)
        }
        label(todayLabel, today, 1f)
        if (today > 0) label(firstLabel, 0, (1f - pan * 2f).coerceIn(0f, 1f))
        if (today < days.lastIndex) label(lastLabel, days.lastIndex, (pan * 2f - 1f).coerceIn(0f, 1f))
    }
}

@Composable
internal fun FullscreenDayTrendOverlay(
    host: DayTrendState,
    units: WeatherUnits,
    palette: WeatherPalette,
) {
    val transition = host.transition ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backProgress = remember { Animatable(0f) }
    var backFromLeftEdge by remember { mutableStateOf(true) }

    LaunchedEffect(transition.currentState, transition.targetState) {
        if (!transition.currentState && !transition.targetState) {
            backProgress.snapTo(0f)
        }
    }

    LaunchedEffect(host.fullscreen) {
        if (host.fullscreen && host.data == null) host.load(context, host.place)
    }

    PredictiveBackHandler(enabled = host.fullscreen) { events ->
        try {
            events.collect { event ->
                backFromLeftEdge = event.swipeEdge == BackEventCompat.EDGE_LEFT
                backProgress.snapTo(event.progress)
            }
            host.fullscreen = false
        } catch (e: CancellationException) {
            scope.launch { backProgress.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
            throw e
        }
    }

    if (!transition.currentState && !transition.targetState) return
    val data = host.data ?: return
    FullscreenHistory(
        data = data,
        selectedView = host.view.takeIf { it in data.views } ?: data.views.first(),
        transition = transition,
        backProgress = { backProgress.value },
        backFromLeftEdge = { backFromLeftEdge },
        units = units,
        palette = palette,
        onExit = { host.fullscreen = false },
    )
}

private const val DAY_TREND_CARD_KEY = "day_trend_card"
private const val DAY_TREND_GRAPH_KEY = "day_trend_graph"
private const val DAY_TREND_LEGEND_KEY = "day_trend_legend"
private const val HISTORY_BACK_WIDTH_DROP = 0.08f
private val HISTORY_BACK_LEAN = 16.dp
private val EXPANDED_DAY_WIDTH = 44.dp
private val EXPANDED_LEFT_INSET = 48.dp
private const val DAY_TICK_GAP_MS = 35L

@Composable
private fun FullscreenHistory(
    data: DayTrendData,
    selectedView: DayTrendView,
    transition: androidx.compose.animation.core.Transition<Boolean>,
    backProgress: () -> Float,
    backFromLeftEdge: () -> Boolean,
    units: WeatherUnits,
    palette: WeatherPalette,
    onExit: () -> Unit,
) {
    val view = LocalView.current
    val history = data.days
    var selectedMillis by rememberSaveable { mutableLongStateOf(history[data.todayIndex].dayMillis) }
    val selectedIndex = history.indexOfFirst { it.dayMillis == selectedMillis }.takeIf { it >= 0 } ?: data.todayIndex
    val selectedDay = history[selectedIndex]
    val warmest = remember(history) { history.maxByOrNull { it.highC } }
    val coolest = remember(history) { history.minByOrNull { it.lowC ?: it.highC } }
    val totalRainMm = remember(history) { history.mapNotNull { it.precipitationMm }.sum() }
    val fullShape = RoundedCornerShape(0.dp)
    val config = LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp

    transition.AnimatedVisibility(
        visible = { it },
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize(),
    ) {
        CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
            Surface(
                color = palette.card.compositeOver(palette.base),
                shape = fullShape,
                modifier = Modifier
                    .fillMaxSize()
                    .layout { measurable, constraints ->
                        val progress = backProgress().coerceIn(0f, 1f)
                        val narrowPx = (constraints.maxWidth * HISTORY_BACK_WIDTH_DROP * progress).roundToInt()
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = (constraints.minWidth - narrowPx).coerceAtLeast(0),
                                maxWidth = constraints.maxWidth - narrowPx,
                            ),
                        )
                        val leanPx = (if (backFromLeftEdge()) 1f else -1f) * HISTORY_BACK_LEAN.toPx() * progress
                        layout(placeable.width + narrowPx, placeable.height) {
                            placeable.place(x = narrowPx / 2 + leanPx.roundToInt(), y = 0)
                        }
                    }
                    .sheetSharedContainer(DAY_TREND_CARD_KEY, fullShape),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(if (data.views.size > 1) R.string.day_trend_title else selectedView.labelRes),
                                color = palette.onBase,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            val daysLabel = pluralStringResource(R.plurals.day_trend_days, data.totalCount, data.totalCount).localized()
                            val anomalyLabel = data.averageAnomalyC()?.let { "${stringResource(R.string.history_avg_anomaly)}: ${anomalyText(it, units)}" }
                            Text(
                                listOfNotNull(daysLabel, anomalyLabel).joinToString(" · "),
                                color = palette.accent,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Surface(
                            onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                onExit()
                            },
                            color = palette.onBase.copy(alpha = 0.1f),
                            contentColor = palette.onBase,
                            shape = CircleShape,
                        ) {
                            Icon(
                                painterResource(R.drawable.rounded_fullscreen_exit_24),
                                contentDescription = stringResource(R.string.day_dial_exit_fullscreen),
                                modifier = Modifier.padding(10.dp).size(24.dp),
                            )
                        }
                    }

                    if (landscape) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1.35f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HistoryScrollableChart(
                                    data = data,
                                    selectedView = selectedView,
                                    transition = transition,
                                    selectedIndex = selectedIndex,
                                    units = units,
                                    palette = palette,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .sheetSharedElement(DAY_TREND_GRAPH_KEY),
                                    onSelect = { index ->
                                        if (index != selectedIndex) {
                                            HapticUtil.performVirtualKeyHaptic(view)
                                            selectedMillis = history[index].dayMillis
                                        }
                                    },
                                )
                                HistoryLegendRow(palette, Modifier.sheetSharedBounds(DAY_TREND_LEGEND_KEY))
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                HistorySelectedDayCard(selectedDay, units, palette.raised())
                                HistorySummaryCard(warmest, coolest, totalRainMm, units, palette.raised())
                            }
                        }
                    } else {
                        HistoryScrollableChart(
                            data = data,
                            selectedView = selectedView,
                            transition = transition,
                            selectedIndex = selectedIndex,
                            units = units,
                            palette = palette,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .sheetSharedElement(DAY_TREND_GRAPH_KEY),
                            onSelect = { index ->
                                if (index != selectedIndex) {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    selectedMillis = history[index].dayMillis
                                }
                            },
                        )
                        HistoryLegendRow(palette, Modifier.sheetSharedBounds(DAY_TREND_LEGEND_KEY))
                        HistorySelectedDayCard(selectedDay, units, palette.raised())
                        HistorySummaryCard(warmest, coolest, totalRainMm, units, palette.raised())
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryLegendRow(palette: WeatherPalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Legend(palette.accent, stringResource(R.string.history_actual), palette)
        Legend(palette.onBaseMuted.copy(alpha = 0.7f), stringResource(R.string.history_low), palette)
        Legend(palette.onBaseMuted, stringResource(R.string.history_usual), palette)
    }
}

@Composable
private fun HistorySelectedDayCard(selectedDay: HistoryDay, units: WeatherUnits, palette: WeatherPalette) {
    val context = LocalContext.current
    val dateLabel = remember(selectedDay.dayMillis) { WeatherTime.dateFormatter("EEEEdMMM").format(Date(selectedDay.dayMillis)) }
    val dayAnomaly = selectedDay.normalHighC?.let { selectedDay.highC - it }
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(dateLabel, color = palette.onBase, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HistoryStatCell(
                        stringResource(R.string.history_actual),
                        WeatherFormat.temperature(selectedDay.highC, units.temperature),
                        palette,
                        Modifier.weight(1f),
                        valueColor = palette.accent,
                    )
                    HistoryStatCell(
                        stringResource(R.string.history_low),
                        selectedDay.lowC?.let { WeatherFormat.temperature(it, units.temperature) } ?: "—",
                        palette,
                        Modifier.weight(1f),
                    )
                    HistoryStatCell(
                        stringResource(R.string.history_usual),
                        selectedDay.normalHighC?.let { WeatherFormat.temperature(it, units.temperature) } ?: "—",
                        palette,
                        Modifier.weight(1f),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val anomalyText = dayAnomaly?.let {
                        val delta = if (units.temperature == TemperatureUnit.FAHRENHEIT) it * 9 / 5 else it
                        "%+.1f°".format(delta).localized()
                    } ?: "—"
                    HistoryStatCell(stringResource(R.string.history_anomaly), anomalyText, palette, Modifier.weight(1f))
                    HistoryStatCell(
                        stringResource(R.string.weather_detail_precipitation),
                        selectedDay.precipitationMm?.let { WeatherFormat.precipitation(it, units.precipitation, context) } ?: "—",
                        palette,
                        Modifier.weight(1f),
                    )
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HistorySummaryCard(
    warmest: HistoryDay?,
    coolest: HistoryDay?,
    totalRainMm: Double,
    units: WeatherUnits,
    palette: WeatherPalette,
) {
    val context = LocalContext.current
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.weight(1f)) {
                Column(Modifier.spokenTogether().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.history_warmest), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
                    Text(
                        warmest?.let { WeatherFormat.temperature(it.highC, units.temperature) } ?: "—",
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    warmest?.let {
                        Text(WeatherTime.dateFormatter("dMMM").format(Date(it.dayMillis)), color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.weight(1f)) {
                Column(Modifier.spokenTogether().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.history_coolest), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
                    Text(
                        coolest?.let { WeatherFormat.temperature(it.lowC ?: it.highC, units.temperature) } ?: "—",
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    coolest?.let {
                        Text(WeatherTime.dateFormatter("dMMM").format(Date(it.dayMillis)), color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.spokenTogether().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.history_total_rain), color = palette.onBaseMuted, style = MaterialTheme.typography.labelLarge)
                Text(WeatherFormat.precipitation(totalRainMm, units.precipitation, context), color = palette.onBase, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun HistoryStatCell(
    label: String,
    value: String,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
    valueColor: Color = palette.onBase,
) {
    Column(modifier.spokenTogether(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall)
        Text(value, color = valueColor, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun HistoryScrollableChart(
    data: DayTrendData,
    selectedView: DayTrendView,
    transition: androidx.compose.animation.core.Transition<Boolean>,
    selectedIndex: Int,
    units: WeatherUnits,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = palette.onBaseMuted)
    val selectedStyle = MaterialTheme.typography.labelSmall.copy(color = palette.accent)
    val expandProgress by transition.animateFloat(
        transitionSpec = { spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow) },
        label = "historyGraphStretch",
    ) { if (it) 1f else 0f }
    val detailAlpha = ((expandProgress - 0.2f) / 0.8f).coerceIn(0f, 1f)
    val hScroll = rememberScrollState()
    val history = data.days
    val todayIndex = data.todayIndex
    val todayLabel = stringResource(R.string.weather_detail_today)

    val allTemps = remember(history) {
        buildList {
            history.forEach {
                add(it.highC)
                it.lowC?.let(::add)
                it.normalHighC?.let(::add)
            }
        }
    }
    val minTemp = remember(allTemps) { allTemps.min() }
    val maxTemp = remember(allTemps) { allTemps.max() }
    val span = (maxTemp - minTemp).coerceAtLeast(1.0)
    val maxRain = remember(history) { (history.maxOfOrNull { it.precipitationMm ?: 0.0 } ?: 0.0).coerceAtLeast(1.0) }

    val context = LocalContext.current
    val isPowerSave = remember(context) { DeviceUtils.isPowerSaveMode(context) }
    val useEdgeBlur = !isPowerSave && !CompatibilityMode.noBlur && EffectQuality.blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val rightPadDp = 24.dp
    val leftEdgeBlurModifier = if (useEdgeBlur && detailAlpha > 0f) {
        Modifier.blur {
            edgeTreatment = BlurredEdgeTreatment.Rectangle
            val w = size.width.toPx()
            val fadeF = if (w > 0f) (56.dp.toPx() / w).coerceIn(0.05f, 0.45f) else 0.16f
            val strong = 18.dp * detailAlpha
            val endF = if (w > 0f) (rightPadDp.toPx() / w).coerceIn(0.02f, 0.45f) else 0.08f
            val soft = 12.dp * detailAlpha
            radius = BlurRadiusSpec.horizontalGradient(
                if (isRtlLocale()) {
                    listOf(BlurStop(0.0f, soft), BlurStop(endF, 0.dp), BlurStop(1.0f - fadeF, 0.dp), BlurStop(1.0f, strong))
                } else {
                    listOf(BlurStop(0.0f, strong), BlurStop(fadeF, 0.dp), BlurStop(1.0f - endF, 0.dp), BlurStop(1.0f, soft))
                },
            )
        }
    } else {
        Modifier
    }

    Surface(
        color = palette.card,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = 14.dp)) {
            val viewDays = if (selectedView == DayTrendView.UPCOMING) history.size - todayIndex else todayIndex + 1
            val compressedStep = ((maxWidth - 16.dp) / viewDays).coerceAtLeast(8.dp)
            val stepDp = lerp(compressedStep, EXPANDED_DAY_WIDTH, expandProgress)
            val leftInsetDp = lerp(8.dp, EXPANDED_LEFT_INSET, expandProgress)
            val totalWidth = leftInsetDp + stepDp * history.size.coerceAtLeast(1) + rightPadDp

            // Opens on the half the card was showing, then drifts today to the centre as the days spread out on both sides.
            val density = LocalDensity.current
            val viewport = maxWidth
            fun centredScroll(step: Dp, inset: Dp): Dp = inset + step * (todayIndex + 0.5f) - viewport / 2
            fun scrollLimit(step: Dp, inset: Dp): Dp = (inset + step * history.size + rightPadDp - viewport).coerceAtLeast(0.dp)
            val cardScroll = if (selectedView == DayTrendView.UPCOMING) {
                leftInsetDp + stepDp * todayIndex - 8.dp
            } else {
                leftInsetDp + stepDp * (todayIndex + 1) + 8.dp - viewport
            }
            val restingScrollPx = with(density) {
                centredScroll(EXPANDED_DAY_WIDTH, EXPANDED_LEFT_INSET).coerceIn(0.dp, scrollLimit(EXPANDED_DAY_WIDTH, EXPANDED_LEFT_INSET)).toPx()
            }
            var settled by remember { mutableStateOf(false) }
            var closingOffsetPx by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(transition.currentState, transition.targetState, todayIndex, history.size) {
                if (transition.currentState && transition.targetState) {
                    hScroll.scrollTo((restingScrollPx + closingOffsetPx).roundToInt())
                    closingOffsetPx = 0f
                    settled = true
                } else if (!transition.targetState && settled) {
                    closingOffsetPx = hScroll.value - restingScrollPx
                    settled = false
                }
            }
            val animatedScrollPx = with(density) {
                val target = lerp(cardScroll, centredScroll(stepDp, leftInsetDp), expandProgress).toPx() + closingOffsetPx * expandProgress
                target.coerceIn(0f, scrollLimit(stepDp, leftInsetDp).toPx())
            }

            val view = LocalView.current
            val scope = rememberCoroutineScope()
            val todayCentre by rememberUpdatedState(restingScrollPx.takeIf { data.views.size > 1 })
            val detent = remember(hScroll, density) {
                TodayDetent(context, scope, hScroll, density.density) { todayCentre.takeIf { settled } }
            }
            LaunchedEffect(detent, history.size, density, viewport) {
                val stepPx = with(density) { EXPANDED_DAY_WIDTH.toPx() }
                val originPx = with(density) { (viewport / 2 - EXPANDED_LEFT_INSET).toPx() }
                snapshotFlow { floor((hScroll.value - detent.lag + originPx) / stepPx).toInt() }.drop(1).collect {
                    if (settled && hScroll.isScrollInProgress && !detent.holding) HapticUtil.performSliderHaptic(view)
                    delay(DAY_TICK_GAP_MS)
                }
            }

            // Horizontally scrollable multi-layer chart with immersive left-edge progressive blur & fade
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (detailAlpha > 0f) {
                            val rtl = layoutDirection == LayoutDirection.Rtl
                            val leftFadePx = (if (rtl) 14.dp else 56.dp).toPx() * detailAlpha
                            val rightFadePx = (if (rtl) 56.dp else 14.dp).toPx() * detailAlpha
                            if (leftFadePx > 0.5f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black),
                                        startX = 0f,
                                        endX = leftFadePx,
                                    ),
                                    size = Size(leftFadePx, size.height),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                            if (rightFadePx > 0.5f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Black, Color.Transparent),
                                        startX = size.width - rightFadePx,
                                        endX = size.width,
                                    ),
                                    topLeft = Offset(size.width - rightFadePx, 0f),
                                    size = Size(rightFadePx, size.height),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        }
                    }
                    .then(leftEdgeBlurModifier)
                    .containHorizontalScroll()
                    .nestedScroll(detent)
                    .horizontalScroll(hScroll),
            ) {
                val title = stringResource(R.string.day_trend_title)
                Canvas(
                    Modifier
                        .semantics {
                            contentDescription = title
                            stateDescription = Spoken.historyDay(context, history[selectedIndex], units)
                            progressBarRangeInfo = ProgressBarRangeInfo(selectedIndex.toFloat(), 0f..history.lastIndex.toFloat(), (history.size - 2).coerceAtLeast(0))
                            setProgress { target ->
                                onSelect(target.roundToInt().coerceIn(0, history.lastIndex))
                                true
                            }
                        }
                        .width(totalWidth)
                        .fillMaxHeight()
                        .graphicsLayer { translationX = rtlSign * if (settled) detent.lag else hScroll.value - animatedScrollPx }
                        .pointerInput(history, stepDp, leftInsetDp) {
                            detectTapGestures { offset ->
                                val stepPx = stepDp.toPx()
                                val leftInsetPx = leftInsetDp.toPx()
                                val fromStart = if (isRtlLocale()) size.width - offset.x else offset.x
                                val idx = ((fromStart - leftInsetPx - stepPx / 2f) / stepPx).roundToInt().coerceIn(0, history.lastIndex)
                                onSelect(idx)
                            }
                        },
                ) {
                val topPad = 14.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val plotBottom = size.height - bottomPad
                val stepPx = stepDp.toPx()
                val leftInsetPx = leftInsetDp.toPx()
                fun x(i: Int): Float {
                    val x = leftInsetPx + stepPx / 2f + i * stepPx
                    return if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
                }
                fun y(temp: Double) = (plotBottom - (temp - minTemp) / span * (plotBottom - topPad)).toFloat()

                // Horizontal grid lines
                val ticks = 5
                for (t in 0..ticks) {
                    val frac = t / ticks.toFloat()
                    val py = plotBottom - frac * (plotBottom - topPad)
                    drawLine(palette.onBaseMuted.copy(alpha = 0.12f * detailAlpha), Offset(0f, py), Offset(size.width, py), strokeWidth = 1.dp.toPx())
                }

                val todayX = x(todayIndex)
                drawLine(
                    palette.onBaseMuted.copy(alpha = 0.5f * detailAlpha),
                    Offset(todayX, topPad),
                    Offset(todayX, plotBottom),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )

                // Selected day vertical highlight
                val selX = x(selectedIndex)
                drawLine(palette.accent.copy(alpha = 0.35f * detailAlpha), Offset(selX, topPad), Offset(selX, plotBottom), strokeWidth = 1.5.dp.toPx())

                // Precipitation bars along bottom
                val maxBarH = (plotBottom - topPad) * 0.28f
                if (detailAlpha > 0f) {
                    history.forEachIndexed { i, day ->
                        val rain = day.precipitationMm ?: 0.0
                        if (rain > 0.0) {
                            val barH = ((rain / maxRain) * maxBarH).toFloat().coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                color = palette.accent.copy(alpha = 0.28f * detailAlpha),
                                topLeft = Offset(x(i) - 5.dp.toPx(), plotBottom - barH),
                                size = Size(10.dp.toPx(), barH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            )
                        }
                    }
                }

                // High-low range band
                val hasLows = history.all { it.lowC != null }
                if (hasLows && history.size > 1 && detailAlpha > 0f) {
                    val band = Path().apply {
                        history.forEachIndexed { i, d ->
                            val py = y(d.highC)
                            if (i == 0) moveTo(x(i), py) else lineTo(x(i), py)
                        }
                        for (i in history.lastIndex downTo 0) {
                            lineTo(x(i), y(history[i].lowC!!))
                        }
                        close()
                    }
                    drawPath(band, palette.accent.copy(alpha = 0.14f * detailAlpha))
                }

                fun linePath(selector: (HistoryDay) -> Double?): Path {
                    val path = Path()
                    var started = false
                    history.forEachIndexed { i, d ->
                        val v = selector(d) ?: return@forEachIndexed
                        if (!started) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v))
                        started = true
                    }
                    return path
                }

                // Normal high dashed
                drawPath(
                    linePath { it.normalHighC },
                    palette.onBaseMuted.copy(alpha = 0.6f),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )

                // Low temp line
                if (detailAlpha > 0f && history.any { it.lowC != null }) {
                    drawPath(
                        linePath { it.lowC },
                        palette.onBaseMuted.copy(alpha = 0.7f * detailAlpha),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // Actual high line + dots
                val dayFormat = WeatherTime.formatter("d")
                drawPath(linePath { it.highC }, palette.accent, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                if (detailAlpha > 0f) {
                    history.forEachIndexed { i, day ->
                        val cx = x(i)
                        val cy = y(day.highC)
                        if (i == selectedIndex) {
                            drawCircle(palette.accent.copy(alpha = 0.25f * detailAlpha), radius = 9.dp.toPx(), center = Offset(cx, cy))
                            drawCircle(palette.accent.copy(alpha = detailAlpha), radius = 4.5.dp.toPx(), center = Offset(cx, cy))
                        } else {
                            drawCircle(palette.accent.copy(alpha = detailAlpha), radius = 2.5.dp.toPx(), center = Offset(cx, cy))
                        }
                        val dateText = if (i == todayIndex) todayLabel else dayFormat.format(Date(day.dayMillis))
                        val layout = measurer.measure(dateText, if (i == selectedIndex) selectedStyle else labelStyle)
                        drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, size.height - layout.size.height), alpha = detailAlpha)
                    }
                }
            }
            }

            // Pinned Y-axis temperature ticks floating over the blurred left edge
            if (detailAlpha > 0f) {
                Canvas(Modifier.align(Alignment.CenterStart).width(44.dp).fillMaxHeight().graphicsLayer { alpha = detailAlpha }) {
                    val topPad = 14.dp.toPx()
                    val bottomPad = 24.dp.toPx()
                    val plotBottom = size.height - bottomPad
                    val ticks = 5
                    for (t in 0..ticks) {
                        val frac = t / ticks.toFloat()
                        val temp = minTemp + span * frac
                        val py = plotBottom - frac * (plotBottom - topPad)
                        val text = WeatherFormat.temperature(temp, units.temperature)
                        val layout = measurer.measure(text, labelStyle)
                        val labelLeft = if (layoutDirection == LayoutDirection.Rtl) 4.dp.toPx() else (size.width - layout.size.width - 4.dp.toPx()).coerceAtLeast(0f)
                        drawText(layout, topLeft = Offset(labelLeft, py - layout.size.height / 2f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, palette: WeatherPalette) {
    Row(Modifier.unspoken(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(width = 14.dp, height = 3.dp)) { drawRect(color) }
        Text(label, color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
    }
}

// Hours today where UV reaches 3 or more, which is where sunscreen guidance starts.
internal fun uvProtectionWindow(snapshot: WeatherSnapshot, now: Long, zone: ZoneId = WeatherTime.zone): Pair<Long, Long>? {
    val today = WeatherTime.calendar(now, zone).get(Calendar.DAY_OF_YEAR)
    val cal = WeatherTime.calendar(now, zone)
    val strong = snapshot.hourly.filter {
        cal.timeInMillis = it.timeMillis
        cal.get(Calendar.DAY_OF_YEAR) == today && (it.uvIndex ?: 0.0) >= 3.0
    }
    if (strong.isEmpty()) return null
    return strong.first().timeMillis to strong.last().timeMillis + 60 * 60_000L
}
