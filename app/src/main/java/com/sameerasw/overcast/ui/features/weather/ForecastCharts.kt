package com.sameerasw.overcast.ui.features.weather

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.sameerasw.overcast.weather.extra.HistoryDay
import com.sameerasw.overcast.weather.extra.ExtraRepository
import com.sameerasw.overcast.weather.TemperatureUnit
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.util.Calendar

private const val TREND_HOURS = 24

@Composable
internal fun WeatherCard(
    surfaceKey: String,
    iconRes: Int,
    title: String,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        color = palette.card,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.rainSurface(surfaceKey).fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(iconRes), contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
                Text(title, color = palette.onBase, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                trailing?.let { Text(it, color = palette.onBaseMuted, style = MaterialTheme.typography.labelLarge) }
            }
            content()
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
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val labelBand = 18.dp.toPx()
            val valueBand = 16.dp.toPx()
            val rainBand = 36.dp.toPx()
            val chartTop = valueBand
            val chartBottom = size.height - labelBand - rainBand - 8.dp.toPx()
            val step = size.width / (hours.size - 1)
            val span = (maxTemp - minTemp).coerceAtLeast(1.0)
            fun yFor(temp: Double) = (chartBottom - (temp - minTemp) / span * (chartBottom - chartTop)).toFloat()

            val barWidth = (step * 0.55f).coerceAtMost(10.dp.toPx())
            val rainBottom = size.height - labelBand
            hours.forEachIndexed { index, hour ->
                if (hour.chanceOfRain <= 0) return@forEachIndexed
                val barHeight = rainBand * hour.chanceOfRain / 100f
                drawRoundRect(
                    color = palette.accent.copy(alpha = 0.25f + 0.55f * hour.chanceOfRain / 100f),
                    topLeft = Offset(index * step - barWidth / 2, rainBottom - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2, barWidth / 2),
                )
            }

            val path = Path()
            hours.forEachIndexed { index, hour ->
                val x = index * step
                val y = yFor(hour.tempC)
                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    val px = (index - 1) * step
                    val py = yFor(hours[index - 1].tempC)
                    path.cubicTo(px + step / 2, py, x - step / 2, y, x, y)
                }
            }
            drawPath(path, palette.accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))

            val extremes = listOf(hours.indexOfFirst { it.tempC == maxTemp }, hours.indexOfFirst { it.tempC == minTemp }).distinct()
            extremes.forEach { index ->
                val x = index * step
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
                    topLeft = Offset((index * step - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width), size.height - layout.size.height),
                )
            }
        }
    }
}

private const val HISTORY_ATTEMPTS = 4
private const val HISTORY_RETRY_MS = 5_000L

@Composable
fun HistorySection(snapshot: WeatherSnapshot, units: WeatherUnits, palette: WeatherPalette, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val host = LocalMapFullscreenHost.current
    val scope = rememberCoroutineScope()
    var days by remember { mutableStateOf<List<HistoryDay>?>(null) }
    LaunchedEffect(snapshot.locationName, snapshot.updatedAt / (6 * 60 * 60_000L)) {
        for (attempt in 1..HISTORY_ATTEMPTS) {
            val loaded = try {
                ExtraRepository.recentVsNormal(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (loaded != null) {
                days = loaded
                break
            }
            delay(HISTORY_RETRY_MS * attempt)
        }
    }
    val history = days ?: return
    val anomalies = history.mapNotNull { day -> day.normalHighC?.let { day.highC - it } }
    val average = anomalies.takeIf { it.isNotEmpty() }?.average()
    val trailing = average?.let {
        val delta = if (units.temperature == TemperatureUnit.FAHRENHEIT) it * 9 / 5 else it
        "%+.1f°".format(delta)
    }
    LaunchedEffect(host, history, average) {
        if (host != null) host.historyData = history to average
    }
    val historyTransition = host?.historyTransition

    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = palette.onBaseMuted)
    val cardShape = RoundedCornerShape(28.dp)
    val isInFullscreen = historyTransition?.let { it.currentState || it.targetState } ?: false

    @Composable
    fun HistoryCardContent(cardModifier: Modifier) {
        WeatherCard(
            "history",
            R.drawable.rounded_history_24,
            stringResource(R.string.history_title),
            palette,
            cardModifier.then(
                if (host != null) {
                    Modifier.clickable {
                        HapticUtil.performVirtualKeyHaptic(view)
                        host.historyData = history to average
                        host.historyFullscreen = true
                    }
                } else {
                    Modifier
                },
            ),
            trailing,
        ) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .sheetSharedElement(HISTORY_GRAPH_KEY),
            ) {
                val labelBand = 18.dp.toPx()
                val top = 6.dp.toPx()
                val bottom = size.height - labelBand
                val values = history.map { it.highC } + history.mapNotNull { it.normalHighC }
                val low = values.min()
                val span = (values.max() - low).coerceAtLeast(1.0)
                val step = size.width / (history.size - 1).coerceAtLeast(1)
                fun y(temp: Double) = (bottom - (temp - low) / span * (bottom - top)).toFloat()
                fun line(selector: (HistoryDay) -> Double?): Path {
                    val path = Path()
                    var started = false
                    history.forEachIndexed { index, day ->
                        val value = selector(day) ?: return@forEachIndexed
                        if (!started) path.moveTo(index * step, y(value)) else path.lineTo(index * step, y(value))
                        started = true
                    }
                    return path
                }
                drawPath(
                    line { it.normalHighC },
                    palette.onBaseMuted.copy(alpha = 0.6f),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
                drawPath(line { it.highC }, palette.accent, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                listOf(0, history.lastIndex).forEach { index ->
                    val layout = measurer.measure(dayName(history[index].dayMillis), labelStyle)
                    drawText(layout, topLeft = Offset((index * step - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width), size.height - layout.size.height))
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetSharedBounds(HISTORY_LEGEND_KEY),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Legend(palette.accent, stringResource(R.string.history_actual), palette)
                    Legend(palette.onBaseMuted, stringResource(R.string.history_usual), palette)
                }
                if (host != null) {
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

    if (host == null || historyTransition == null) {
        HistoryCardContent(modifier)
    } else {
        Box(modifier) {
            if (isInFullscreen) {
                CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides null) {
                    HistoryCardContent(Modifier.alpha(0f))
                }
            }
            historyTransition.AnimatedVisibility(
                visible = { !it },
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
                    HistoryCardContent(Modifier.sheetSharedContainer(HISTORY_CARD_KEY, cardShape))
                }
            }
        }
    }
}

@Composable
internal fun FullscreenHistoryOverlay(
    host: MapFullscreenHost,
    units: WeatherUnits,
    palette: WeatherPalette,
) {
    val transition = host.historyTransition ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backProgress = remember { Animatable(0f) }
    var backFromLeftEdge by remember { mutableStateOf(true) }

    LaunchedEffect(transition.currentState, transition.targetState) {
        if (!transition.currentState && !transition.targetState) {
            backProgress.snapTo(0f)
        }
    }

    LaunchedEffect(host.historyFullscreen) {
        if (host.historyFullscreen && host.historyData == null) {
            val loaded = runCatching { ExtraRepository.recentVsNormal(context) }.getOrNull()
            if (loaded != null) {
                val avg = loaded.mapNotNull { day -> day.normalHighC?.let { day.highC - it } }
                    .takeIf { it.isNotEmpty() }
                    ?.average()
                host.historyData = loaded to avg
            }
        }
    }

    PredictiveBackHandler(enabled = host.historyFullscreen) { events ->
        try {
            events.collect { event ->
                backFromLeftEdge = event.swipeEdge == BackEventCompat.EDGE_LEFT
                backProgress.snapTo(event.progress)
            }
            host.historyFullscreen = false
        } catch (e: CancellationException) {
            scope.launch { backProgress.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
            throw e
        }
    }

    if (!transition.currentState && !transition.targetState) return
    val (history, averageAnomalyC) = host.historyData ?: return
    FullscreenHistory(
        transition = transition,
        backProgress = { backProgress.value },
        backFromLeftEdge = { backFromLeftEdge },
        history = history,
        averageAnomalyC = averageAnomalyC,
        units = units,
        palette = palette,
        onExit = { host.historyFullscreen = false },
    )
}

private const val HISTORY_CARD_KEY = "history_card"
private const val HISTORY_GRAPH_KEY = "history_graph"
private const val HISTORY_LEGEND_KEY = "history_legend"
private const val HISTORY_BACK_WIDTH_DROP = 0.08f
private val HISTORY_BACK_LEAN = 16.dp

@Composable
private fun FullscreenHistory(
    transition: androidx.compose.animation.core.Transition<Boolean>,
    backProgress: () -> Float,
    backFromLeftEdge: () -> Boolean,
    history: List<HistoryDay>,
    averageAnomalyC: Double?,
    units: WeatherUnits,
    palette: WeatherPalette,
    onExit: () -> Unit,
) {
    val view = LocalView.current
    var selectedIndex by rememberSaveable(history.size) { mutableIntStateOf(history.lastIndex.coerceAtLeast(0)) }
    val selectedDay = history.getOrNull(selectedIndex) ?: history.last()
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
                    .sheetSharedContainer(HISTORY_CARD_KEY, fullShape),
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
                                stringResource(R.string.history_title),
                                color = palette.onBase,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            averageAnomalyC?.let { avg ->
                                val delta = if (units.temperature == TemperatureUnit.FAHRENHEIT) avg * 9 / 5 else avg
                                Text(
                                    "${stringResource(R.string.history_avg_anomaly)}: %+.1f°".format(delta),
                                    color = palette.accent,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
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
                                contentDescription = null,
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
                                    transition = transition,
                                    history = history,
                                    selectedIndex = selectedIndex,
                                    units = units,
                                    palette = palette,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .sheetSharedElement(HISTORY_GRAPH_KEY),
                                    onSelect = { index ->
                                        if (index != selectedIndex) {
                                            HapticUtil.performVirtualKeyHaptic(view)
                                            selectedIndex = index
                                        }
                                    },
                                )
                                HistoryLegendRow(palette, Modifier.sheetSharedBounds(HISTORY_LEGEND_KEY))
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
                            transition = transition,
                            history = history,
                            selectedIndex = selectedIndex,
                            units = units,
                            palette = palette,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .sheetSharedElement(HISTORY_GRAPH_KEY),
                            onSelect = { index ->
                                if (index != selectedIndex) {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    selectedIndex = index
                                }
                            },
                        )
                        HistoryLegendRow(palette, Modifier.sheetSharedBounds(HISTORY_LEGEND_KEY))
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
    val dateLabel = remember(selectedDay.dayMillis) { WeatherTime.formatter("EEEE, d MMM").format(java.util.Date(selectedDay.dayMillis)) }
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
                        "%+.1f°".format(delta)
                    } ?: "—"
                    HistoryStatCell(stringResource(R.string.history_anomaly), anomalyText, palette, Modifier.weight(1f))
                    HistoryStatCell(
                        stringResource(R.string.weather_detail_precipitation),
                        selectedDay.precipitationMm?.let { WeatherFormat.precipitation(it, units.precipitation) } ?: "—",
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
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.history_warmest), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
                    Text(
                        warmest?.let { WeatherFormat.temperature(it.highC, units.temperature) } ?: "—",
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    warmest?.let {
                        Text(WeatherTime.formatter("d MMM").format(java.util.Date(it.dayMillis)), color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.history_coolest), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
                    Text(
                        coolest?.let { WeatherFormat.temperature(it.lowC ?: it.highC, units.temperature) } ?: "—",
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    coolest?.let {
                        Text(WeatherTime.formatter("d MMM").format(java.util.Date(it.dayMillis)), color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.history_total_rain), color = palette.onBaseMuted, style = MaterialTheme.typography.labelLarge)
                Text(WeatherFormat.precipitation(totalRainMm, units.precipitation), color = palette.onBase, style = MaterialTheme.typography.titleMedium)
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall)
        Text(value, color = valueColor, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun HistoryScrollableChart(
    transition: androidx.compose.animation.core.Transition<Boolean>,
    history: List<HistoryDay>,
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
    val hScroll = rememberScrollState(Int.MAX_VALUE)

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
            radius = BlurRadiusSpec.horizontalGradient(
                listOf(
                    BlurStop(0.0f, 18.dp * detailAlpha),
                    BlurStop(fadeF, 0.dp),
                    BlurStop(1.0f, 0.dp),
                ),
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
            val compressedStep = ((maxWidth - 16.dp) / history.size.coerceAtLeast(1)).coerceAtLeast(8.dp)
            val stepDp = lerp(compressedStep, 44.dp, expandProgress)
            val leftInsetDp = lerp(8.dp, 48.dp, expandProgress)
            val totalWidth = leftInsetDp + stepDp * history.size.coerceAtLeast(1) + rightPadDp

            // Keep today anchored on the right until the opening stretch transition settles.
            var settled by remember { mutableStateOf(false) }
            LaunchedEffect(transition.currentState, transition.targetState) {
                if (transition.currentState && transition.targetState) settled = true
                if (!transition.targetState) settled = false
            }
            LaunchedEffect(hScroll.maxValue) {
                if (!settled) hScroll.scrollTo(hScroll.maxValue)
            }

            // Horizontally scrollable multi-layer chart with immersive left-edge progressive blur & fade
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (detailAlpha > 0f) {
                            val leftFadePx = 56.dp.toPx() * detailAlpha
                            val rightFadePx = 14.dp.toPx() * detailAlpha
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
                    .horizontalScroll(hScroll),
            ) {
                Canvas(
                    Modifier
                        .width(totalWidth)
                        .fillMaxHeight()
                        .pointerInput(history, stepDp, leftInsetDp) {
                            detectTapGestures { offset ->
                                val stepPx = stepDp.toPx()
                                val leftInsetPx = leftInsetDp.toPx()
                                val idx = ((offset.x - leftInsetPx - stepPx / 2f) / stepPx).roundToInt().coerceIn(0, history.lastIndex)
                                onSelect(idx)
                            }
                        },
                ) {
                val topPad = 14.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val plotBottom = size.height - bottomPad
                val stepPx = stepDp.toPx()
                val leftInsetPx = leftInsetDp.toPx()
                fun x(i: Int) = leftInsetPx + stepPx / 2f + i * stepPx
                fun y(temp: Double) = (plotBottom - (temp - minTemp) / span * (plotBottom - topPad)).toFloat()

                // Horizontal grid lines
                val ticks = 5
                for (t in 0..ticks) {
                    val frac = t / ticks.toFloat()
                    val py = plotBottom - frac * (plotBottom - topPad)
                    drawLine(palette.onBaseMuted.copy(alpha = 0.12f * detailAlpha), Offset(0f, py), Offset(size.width, py), strokeWidth = 1.dp.toPx())
                }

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
                        val dateText = WeatherTime.formatter("d").format(java.util.Date(day.dayMillis))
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
                        drawText(layout, topLeft = Offset((size.width - layout.size.width - 4.dp.toPx()).coerceAtLeast(0f), py - layout.size.height / 2f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, palette: WeatherPalette) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(width = 14.dp, height = 3.dp)) { drawRect(color) }
        Text(label, color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
    }
}

// Hours today where UV reaches 3 or more, which is where sunscreen guidance starts.
internal fun uvProtectionWindow(snapshot: WeatherSnapshot, now: Long): Pair<Long, Long>? {
    val today = WeatherTime.calendar(now).get(Calendar.DAY_OF_YEAR)
    val cal = WeatherTime.calendar()
    val strong = snapshot.hourly.filter {
        cal.timeInMillis = it.timeMillis
        cal.get(Calendar.DAY_OF_YEAR) == today && (it.uvIndex ?: 0.0) >= 3.0
    }
    if (strong.isEmpty()) return null
    return strong.first().timeMillis to strong.last().timeMillis + 60 * 60_000L
}
