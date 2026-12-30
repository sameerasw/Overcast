package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.components.WeatherDetailIcon
import com.sameerasw.overcast.ui.core.sheets.sheetSharedBounds
import com.sameerasw.overcast.ui.core.sheets.sheetSharedText
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val INNER_ALPHA = 0.2f
private const val PRESSURE_MIN_HPA = 960.0
private const val PRESSURE_SPAN_HPA = 80.0
private const val GAUGE_START = 135f
private const val GAUGE_SWEEP = 270f
private val UV_COLORS = listOf(Color(0xFF6DD58C), Color(0xFFF2C94C), Color(0xFFF2994A), Color(0xFFEB5757), Color(0xFFBB6BD9))
private val TILE_CORNER = 40.dp
private val TILE_GAP = 12.dp
private val ROUND_CORNER = 500.dp
private const val RISE_MILLIS = 1100
private const val HIGHEST_TOWN_M = 5000.0
private const val SUMMIT_ROUNDING = 0.25f
private const val ARROW_EASING = 0.12f

// Across the tile, and up from its bottom edge as a share of the tallest summit.
private val FAR_RIDGE = listOf(-0.1f to 0.45f, 0.1f to 0.7f, 0.24f to 0.5f, 0.44f to 1f, 0.62f to 0.6f, 0.8f to 0.85f, 1.1f to 0.4f)
private val NEAR_RIDGE = listOf(-0.1f to 0.3f, 0.22f to 0.6f, 0.42f to 0.3f, 0.68f to 0.65f, 0.86f to 0.35f, 1.1f to 0.5f)
private const val STACKED_TITLE_SHARE = 0.85f

// A fixed line height doesn't shrink with the text, so two lines would never fit the space they get.
private fun TextStyle.wrapped() = copy(lineHeight = 1.15.em, hyphens = Hyphens.Auto)

@Composable
internal fun rememberShapedDetails(): Boolean {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var enabled by remember { mutableStateOf(settings.isShapedDetailsEnabled()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> enabled = settings.isShapedDetailsEnabled() }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return enabled
}

// Saved by name, since resource ids change from build to build. Listed in the default order.
private val DETAIL_KEYS = linkedMapOf(
    R.string.weather_detail_humidity to "humidity",
    R.string.insight_vs_usual to "vs_usual",
    R.string.weather_detail_rain_chance to "rain_chance",
    R.string.weather_detail_uv to "uv",
    R.string.weather_detail_wind to "wind",
    R.string.weather_detail_precipitation to "precipitation",
    R.string.weather_detail_pressure to "pressure",
    R.string.weather_detail_visibility to "visibility",
    R.string.weather_detail_dew_point to "dew_point",
    R.string.weather_detail_cloud_cover to "cloud_cover",
    R.string.weather_detail_sunshine to "sunshine",
    R.string.weather_detail_daylight to "daylight",
    R.string.uv_protection to "uv_protection",
    R.string.weather_detail_altitude to "altitude",
    R.string.weather_detail_snow_depth to "snow_depth",
    R.string.weather_detail_freezing_level to "freezing_level",
    R.string.weather_detail_storm_risk to "storm_risk",
)

private fun SettingsRepository.detailOrder(): List<String> {
    val saved = getDetailOrder().filter { it in DETAIL_KEYS.values }.distinct()
    return saved + (DETAIL_KEYS.values - saved.toSet())
}

// Unit separators may be ordinary, nonbreaking or narrow nonbreaking spaces.
// A translated comparison is a complete sentence, so keep its word order intact.
internal fun Detail.numberAndUnit(): Pair<String, String> {
    val split = label == R.string.weather_detail_precipitation || label == R.string.weather_detail_pressure ||
        label == R.string.weather_detail_visibility || label == R.string.weather_detail_uv || label == R.string.weather_detail_altitude ||
        label == R.string.weather_detail_wind
    if (!split) return value to ""
    val parts = value.replace("·", "").split(Regex("[\\s\u00a0\u202f]+")).filter { it.isNotBlank() }
    return parts.first() to parts.drop(1).joinToString(" ")
}

// Humidity already includes the dew point, so it only gets its own tile without it.
internal fun tileDetails(context: Context, details: List<Detail>): List<Detail> {
    val order = SettingsRepository(context).detailOrder()
    val hasHumidity = details.any { it.label == R.string.weather_detail_humidity }
    return details.filterNot { hasHumidity && it.label == R.string.weather_detail_dew_point }
        .sortedBy { detail -> order.indexOf(DETAIL_KEYS[detail.label]).takeIf { it >= 0 } ?: order.size }
}

@Composable
internal fun ShapedDetails(
    details: List<Detail>,
    snapshot: WeatherSnapshot,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    hasFold: Boolean = false,
    leftFraction: Float = 0.5f,
    hingeFraction: Float = 0f,
    scrollState: ScrollState? = null,
) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var order by remember { mutableStateOf(settings.detailOrder()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> order = settings.detailOrder() }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    val dewPoint = details.firstOrNull { it.label == R.string.weather_detail_dew_point }
    val hasHumidity = details.any { it.label == R.string.weather_detail_humidity }
    val tiles = details.filterNot { hasHumidity && it === dewPoint }.associateBy { DETAIL_KEYS[it.label] ?: it.label.toString() }
    val keys = tiles.keys.sortedBy { key -> order.indexOf(key).takeIf { it >= 0 } ?: order.size }
    val folded = wide && hasFold

    ReorderableTiles(
        keys = keys,
        slots = { width, count ->
            if (folded) foldedSlots(width, count, leftFraction, hingeFraction) else gridSlots(width, count, if (wide) 4 else 2)
        },
        onReorder = { visible ->
            // Tiles hidden by today's weather keep their place among the ones that moved.
            val moved = visible.filter { it in order }.iterator()
            order = order.map { if (it in tiles) moved.next() else it }
            settings.setDetailOrder(order)
        },
        modifier = if (folded) Modifier.fillMaxWidth() else modifier.fillMaxWidth(),
        scrollState = scrollState,
    ) { key, lift ->
        tiles[key]?.let { detail ->
            MetricSource(detail, tileShape(detail.label)) { shared ->
                ShapedTile(detail, dewPoint, snapshot, palette, lift, shared)
            }
        }
    }
}

private fun Density.gridSlots(width: Int, count: Int, columns: Int): List<TileSlot> {
    val gap = TILE_GAP.toPx()
    val size = (width - gap * (columns - 1)) / columns
    return List(count) { index ->
        TileSlot(Offset(index % columns * (size + gap), index / columns * (size + gap)), size.roundToInt())
    }
}

// Two tiles either side of the fold, sized to the panel they are on.
private fun Density.foldedSlots(width: Int, count: Int, leftFraction: Float, hingeFraction: Float): List<TileSlot> {
    val rightFraction = (1f - leftFraction - hingeFraction).coerceAtLeast(0.05f)
    val unit = width / (leftFraction + hingeFraction + rightFraction)
    val gap = TILE_GAP.toPx()
    val side = SIDE_PADDING.toPx()
    val inner = (if (hingeFraction > 0f) 10.dp else 6.dp).toPx()
    val left = ((unit * leftFraction - side - inner - gap) / 2f).coerceAtLeast(0f)
    val right = ((unit * rightFraction - side - inner - gap) / 2f).coerceAtLeast(0f)
    val rightStart = unit * (leftFraction + hingeFraction) + inner
    return List(count) { index ->
        val column = index % 4
        val y = index / 4 * (maxOf(left, right) + gap)
        if (column < 2) {
            TileSlot(Offset(side + column * (left + gap), y), left.roundToInt())
        } else {
            TileSlot(Offset(rightStart + (column - 2) * (right + gap), y), right.roundToInt())
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun tileShape(label: Int): Shape = when (label) {
    R.string.weather_detail_uv -> MaterialShapes.Cookie9Sided.toShape()
    R.string.weather_detail_humidity, R.string.weather_detail_precipitation -> RoundedCornerShape(TILE_CORNER)
    else -> CircleShape
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun innerPolygon(label: Int): RoundedPolygon? = when (label) {
    R.string.weather_detail_visibility -> MaterialShapes.Cookie12Sided
    R.string.weather_detail_wind -> MaterialShapes.Arrow
    R.string.weather_detail_cloud_cover -> MaterialShapes.Clover4Leaf
    R.string.weather_detail_sunshine, R.string.weather_detail_daylight -> MaterialShapes.Sunny
    R.string.uv_protection -> MaterialShapes.VerySunny
    R.string.insight_vs_usual -> MaterialShapes.SoftBurst
    R.string.weather_detail_storm_risk -> MaterialShapes.Triangle
    R.string.weather_detail_snow_depth, R.string.weather_detail_freezing_level -> MaterialShapes.Pentagon
    R.string.weather_detail_dew_point -> MaterialShapes.Cookie4Sided
    else -> null
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShapedTile(detail: Detail, dewPoint: Detail?, snapshot: WeatherSnapshot, palette: WeatherPalette, lift: () -> Float, modifier: Modifier) {
    val label = detail.label
    val square = RoundedCornerShape(TILE_CORNER)
    val uv = if (label == R.string.weather_detail_uv) snapshot.upcomingHours().firstOrNull()?.uvIndex ?: snapshot.extras?.uvIndex else null
    val shape = tileShape(label)
    val inner = innerPolygon(label)?.toShape()
    val round = shape != square

    Box(
        modifier
            .fillMaxSize()
            .rainSurface("detail_$label", corner = if (round) ROUND_CORNER else TILE_CORNER)
            .clip(shape)
            .drawBehind { drawRect(lerp(palette.card, palette.card.compositeOver(palette.base), lift())) },
        contentAlignment = Alignment.Center,
    ) {
        val fill = palette.accent.copy(alpha = INNER_ALPHA)
        val entrance = popIn()
        val windDirection = snapshot.extras?.windDirectionDeg?.toFloat()
        if (inner != null && (windDirection != null || label != R.string.weather_detail_wind)) InnerShape(label, inner, fill, windDirection ?: 0f, entrance)
        when (label) {
            R.string.weather_detail_humidity -> WaveFill((snapshot.humidity ?: 0) / 100f, fill)
            R.string.weather_detail_precipitation -> RainStreaks(fill)
            R.string.weather_detail_pressure -> snapshot.extras?.pressureHpa?.let {
                Gauge(((it - PRESSURE_MIN_HPA) / PRESSURE_SPAN_HPA).toFloat(), palette.accent, fill)
            }
            R.string.weather_detail_altitude -> Mountains(snapshot.extras?.elevationM ?: 0.0, fill)
            R.string.weather_detail_rain_chance -> Gauge((snapshot.chanceOfRain ?: 0) / 100f, palette.accent, fill)
        }
        if (uv != null) Box(Modifier.fillMaxSize().graphicsLayer { entrance() }) { UvDots(uv) }

        val comparison = label == R.string.insight_vs_usual
        val (number, rest) = detail.numberAndUnit()
        val inline = label == R.string.weather_detail_precipitation || label == R.string.weather_detail_visibility ||
            label == R.string.weather_detail_altitude

        Column(
            Modifier.graphicsLayer { entrance() }.fillMaxWidth().padding(horizontal = if (round) 26.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (label == R.string.weather_detail_rain_chance) StackedTitle(detail, palette) else InlineTitle(detail, palette)
            Row(
                Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    number,
                    color = palette.onBase,
                    style = MaterialTheme.typography.headlineLarge,
                    autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = if (comparison) 28.sp else 40.sp),
                    textAlign = TextAlign.Center,
                    maxLines = if (comparison) 2 else 1,
                    modifier = Modifier.weight(1f, fill = false).then(if (comparison) Modifier else Modifier.alignByBaseline()),
                )
                if (inline && rest.isNotEmpty()) {
                    Text(rest, color = palette.onBase, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.alignByBaseline())
                }
            }
            // Reserve the same footer space even when this tile has no secondary text.
            // A two-line title must not move the primary reading relative to its neighbours.
            Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) {
                if (!inline && rest.isNotEmpty()) {
                    Text(rest, color = palette.onBaseMuted, style = MaterialTheme.typography.titleSmall.wrapped(), textAlign = TextAlign.Center,
                        maxLines = 2, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp))
                }
                if (label == R.string.weather_detail_humidity && dewPoint != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(palette.accent), contentAlignment = Alignment.Center) {
                        Text(dewPoint.value, color = palette.base, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    Text(stringResource(dewPoint.label), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium.wrapped(), maxLines = 2,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 12.sp), modifier = Modifier.weight(1f, fill = false))
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineTitle(detail: Detail, palette: WeatherPalette) {
    Row(
        Modifier.fillMaxWidth().height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        WeatherDetailIcon(detail.slot, palette.onBase, Modifier.size(18.dp).sheetSharedBounds("metric_icon_${detail.label}"))
        Text(
            stringResource(detail.label),
            color = palette.onBase,
            style = MaterialTheme.typography.titleSmall.wrapped(),
            maxLines = 2,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp),
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).sheetSharedText("metric_title_${detail.label}"),
        )
    }
}

// The gauge narrows towards the top, so a longer title only fits inside it with the icon above.
@Composable
private fun StackedTitle(detail: Detail, palette: WeatherPalette) {
    Column(
        Modifier.fillMaxWidth(STACKED_TITLE_SHARE).height(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
        WeatherDetailIcon(detail.slot, palette.onBase, Modifier.size(16.dp).sheetSharedBounds("metric_icon_${detail.label}"))
        Text(
            stringResource(detail.label),
            color = palette.onBase,
            style = MaterialTheme.typography.titleSmall.wrapped(),
            textAlign = TextAlign.Center,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp),
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).sheetSharedText("metric_title_${detail.label}"),
        )
    }
}

@Composable
private fun loop(durationMillis: Int, reverse: Boolean = false): State<Float> {
    if (CompatibilityMode.reducedMotion) return remember { mutableFloatStateOf(if (reverse) 0.5f else 0f) }
    return rememberInfiniteTransition(label = "shapedDetail").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = if (reverse) EaseInOutSine else LinearEasing),
            repeatMode = if (reverse) RepeatMode.Reverse else RepeatMode.Restart,
        ),
        label = "shapedDetailPhase",
    )
}

@Composable
private fun rise(target: Float): State<Float> {
    val reduced = CompatibilityMode.reducedMotion
    val value = remember { Animatable(if (reduced) target else 0f) }
    LaunchedEffect(target, reduced) {
        if (reduced) value.snapTo(target) else value.animateTo(target, tween(RISE_MILLIS, easing = FastOutSlowInEasing))
    }
    return value.asState()
}

@Composable
private fun InnerShape(label: Int, shape: Shape, color: Color, windDirection: Float, entrance: GraphicsLayerScope.() -> Unit) {
    val motion = when (label) {
        R.string.insight_vs_usual -> spin(24_000)
        R.string.weather_detail_visibility -> spin(40_000)
        R.string.weather_detail_wind -> pointDownwind(windDirection)
        R.string.weather_detail_sunshine, R.string.weather_detail_daylight -> spin(30_000)
        R.string.uv_protection -> spin(36_000, clockwise = false)
        R.string.weather_detail_cloud_cover -> sway(8f, 5_000)
        R.string.weather_detail_snow_depth, R.string.weather_detail_freezing_level -> sway(10f, 4_000)
        R.string.weather_detail_storm_risk -> popIn()
        else -> breathe(0.93f, 1.04f, 3_500)
    }
    Box(Modifier.fillMaxSize().graphicsLayer { entrance() }.padding(if (label == R.string.weather_detail_wind) 28.dp else 14.dp).graphicsLayer { motion() }.clip(shape).background(color))
}

@Composable
private fun spin(durationMillis: Int, clockwise: Boolean = true): GraphicsLayerScope.() -> Unit {
    val phase = loop(durationMillis)
    return { rotationZ = phase.value * if (clockwise) 360f else -360f }
}

// Wind directions name where it comes from, so the arrow turns half way round to point where it's going.
@Composable
private fun pointDownwind(directionDeg: Float): GraphicsLayerScope.() -> Unit {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val heading = rememberFacingHeading(lifecycle.isAtLeast(Lifecycle.State.RESUMED))
    val rotation = remember { mutableFloatStateOf(directionDeg + 180f) }
    LaunchedEffect(heading, directionDeg) {
        while (true) withFrameNanos {
            // The short way round, so passing north doesn't spin the arrow a full turn.
            val delta = (directionDeg - heading.value - rotation.floatValue).mod(360f) - 180f
            rotation.floatValue += delta * ARROW_EASING
        }
    }
    return { rotationZ = rotation.floatValue }
}

@Composable
private fun sway(degrees: Float, durationMillis: Int): GraphicsLayerScope.() -> Unit {
    val phase = loop(durationMillis, reverse = true)
    return { rotationZ = lerp(-degrees, degrees, phase.value) }
}

@Composable
private fun breathe(from: Float, to: Float, durationMillis: Int): GraphicsLayerScope.() -> Unit {
    val phase = loop(durationMillis, reverse = true)
    return {
        val scale = lerp(from, to, phase.value)
        scaleX = scale
        scaleY = scale
    }
}

@Composable
private fun popIn(): GraphicsLayerScope.() -> Unit {
    val shown = rise(1f)
    return {
        val scale = lerp(0.6f, 1f, shown.value)
        scaleX = scale
        scaleY = scale
    }
}

@Composable
private fun WaveFill(fraction: Float, color: Color) {
    val level = rise(fraction.coerceIn(0f, 1f))
    val drift = loop(3_200)
    val swell = loop(2_600, reverse = true)
    Canvas(Modifier.fillMaxSize()) {
        val amplitude = lerp(3.5f, 6f, swell.value).dp.toPx()
        val wave = size.width / 3f
        val top = (size.height * (1f - level.value)).coerceAtLeast(12.dp.toPx())
        val path = Path().apply {
            var x = -wave * (1f - drift.value)
            moveTo(x, top)
            while (x < size.width) {
                quadraticTo(x + wave / 4f, top - amplitude, x + wave / 2f, top)
                quadraticTo(x + wave * 3f / 4f, top + amplitude, x + wave, top)
                x += wave
            }
            lineTo(x, size.height)
            lineTo(-wave, size.height)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
private fun Mountains(elevationM: Double, color: Color) {
    val height = rise(0.25f + 0.4f * sqrt((elevationM / HIGHEST_TOWN_M).coerceIn(0.0, 1.0)).toFloat())
    val drift = loop(7_000, reverse = true)
    Canvas(Modifier.fillMaxSize()) {
        val shift = lerp(-0.04f, 0.04f, drift.value) * size.width
        drawPath(ridge(FAR_RIDGE, height.value, shift), color)
        drawPath(ridge(NEAR_RIDGE, height.value, -shift), color)
    }
}

private fun DrawScope.ridge(points: List<Pair<Float, Float>>, height: Float, shift: Float): Path {
    val peaks = points.map { (x, y) -> Offset(x * size.width + shift, size.height * (1f - y * height)) }
    return Path().apply {
        moveTo(peaks.first().x, size.height)
        lineTo(peaks.first().x, peaks.first().y)
        // Stops short of each point on both sides, which rounds the summits and valleys.
        peaks.windowed(3).forEach { (before, peak, next) ->
            val from = lerp(peak, before, SUMMIT_ROUNDING)
            val to = lerp(peak, next, SUMMIT_ROUNDING)
            lineTo(from.x, from.y)
            quadraticTo(peak.x, peak.y, to.x, to.y)
        }
        lineTo(peaks.last().x, peaks.last().y)
        lineTo(peaks.last().x, size.height)
        close()
    }
}

@Composable
private fun RainStreaks(color: Color) {
    val fall = loop(1_800)
    Canvas(Modifier.fillMaxSize()) {
        val length = 18.dp.toPx()
        val stroke = 4.dp.toPx()
        repeat(12) { index ->
            val progress = (fall.value + index * 0.61f) % 1f
            val x = size.width * ((index * 0.37f + 0.08f) % 1f) - length * 0.35f * progress
            val y = size.height * (0.6f + 0.38f * progress)
            drawLine(
                color.copy(alpha = color.alpha * sin(progress * PI).toFloat()),
                Offset(x, y),
                Offset(x - length * 0.35f, y + length),
                stroke,
                StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun Gauge(fraction: Float, color: Color, track: Color) {
    val sweep = rise(fraction.coerceIn(0f, 1f))
    Canvas(Modifier.fillMaxSize().padding(12.dp)) {
        val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
        val inset = stroke.width / 2f
        val arc = Size(size.width - stroke.width, size.height - stroke.width)
        drawArc(track, GAUGE_START, GAUGE_SWEEP, false, Offset(inset, inset), arc, style = stroke)
        drawArc(color, GAUGE_START, GAUGE_SWEEP * sweep.value, false, Offset(inset, inset), arc, style = stroke)
    }
}

@Composable
private fun UvDots(uv: Double) {
    val level = when {
        uv.roundToInt() < 3 -> 0
        uv < 6 -> 1
        uv < 8 -> 2
        uv < 11 -> 3
        else -> 4
    }
    val pulse = loop(1_800, reverse = true)
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension * 0.38f
        UV_COLORS.forEachIndexed { index, color ->
            val angle = (150.0 - index * 30.0) * PI / 180.0
            val position = Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
            if (index == level) {
                drawCircle(color.copy(alpha = lerp(0.35f, 0.08f, pulse.value)), radius = lerp(8f, 13f, pulse.value).dp.toPx(), center = position)
            }
            drawCircle(
                color.copy(alpha = if (index == level) 1f else 0.25f),
                radius = (if (index == level) 7.dp else 5.dp).toPx(),
                center = position,
            )
        }
    }
}
