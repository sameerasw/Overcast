package com.sameerasw.overcast.ui.features.globe

import android.content.Context
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.ReusableTopAppBar
import com.sameerasw.overcast.ui.features.weather.openUrl
import com.sameerasw.overcast.ui.features.weather.WIDE_OVERLAY_PX
import com.sameerasw.overcast.ui.features.weather.rememberSceneOverlay
import com.sameerasw.overcast.ui.features.weather.rememberScenePainter
import com.sameerasw.overcast.ui.features.weather.sceneOverlay
import com.sameerasw.overcast.ui.theme.OvercastTheme
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.model.CityResult
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.scene.SceneContribution
import com.sameerasw.overcast.weather.sky.StarCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
fun SceneGlobeScreen(onBack: () -> Unit) {
    OvercastTheme {
        val context = LocalContext.current
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        val state = remember { GlobeState() }
        val scenes by SceneCatalog.scenes.collectAsState()
        val markers = remember(scenes) { scenes.map(::GlobeMarker) }
        var selectedId by remember { mutableStateOf<String?>(null) }
        var focusJob by remember { mutableStateOf<Job?>(null) }
        var contributing by remember { mutableStateOf(false) }
        var contribution by remember { mutableStateOf<CityResult?>(null) }
        val selected = markers.firstOrNull { it.scene.id == selectedId }

        LaunchedEffect(Unit) {
            SceneCatalog.load(context)
            SceneCatalog.refreshIfDue(context)
            WeatherRepository.ensureLoaded(context)
            WeatherRepository.lastFetchLocation()?.takeIf { !state.touched }?.let {
                state.latitude = it.latitude.toFloat().coerceIn(-50f, 50f)
                state.longitude = it.longitude.toFloat()
            }
        }

        fun select(marker: GlobeMarker?) {
            if (marker == null && selectedId == null) return
            HapticUtil.performVirtualKeyHaptic(view)
            selectedId = marker?.scene?.id
            focusJob?.cancel()
            if (marker != null) focusJob = scope.launch { state.focus(marker.scene) }
        }

        BackHandler(enabled = selected != null) { select(null) }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
            Globe(
                state = state,
                markers = markers,
                selected = selected,
                onGrab = { focusJob?.cancel() },
                onSelect = ::select,
                modifier = Modifier.fillMaxSize(),
            )
            ReusableTopAppBar(
                title = R.string.scene_globe_title,
                onBackClick = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            openUrl(context, SCENE_GLOBE_URL)
                        },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                    ) {
                        Icon(painterResource(R.drawable.rounded_web_24), contentDescription = stringResource(R.string.action_website))
                    }
                },
            )
            SelectedScene(
                scene = selected?.scene,
                onClose = { select(null) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            AnimatedVisibility(
                visible = selected == null,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                ExtendedFloatingActionButton(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        contributing = true
                    },
                    icon = { Icon(painterResource(R.drawable.rounded_photo_camera_24), contentDescription = null) },
                    text = { Text(stringResource(R.string.scene_contribute)) },
                    modifier = Modifier.navigationBarsPadding().padding(16.dp),
                )
            }
        }

        if (contributing) {
            ContributeSceneSheet(
                scenes = scenes,
                onDismiss = { contributing = false },
                onContribute = { contribution = it },
                onShowExisting = { scene -> select(markers.firstOrNull { it.scene.id == scene.id }) },
            )
        }
        contribution?.let { place ->
            ContributeSceneDialog(
                place = place,
                onConfirm = { openUrl(context, SceneContribution.issueUrl(place)) },
                onDismiss = { contribution = null },
            )
        }
    }
}

private suspend fun GlobeState.focus(scene: PlaceScene) {
    stop()
    val fromLatitude = latitude
    val fromLongitude = longitude
    val fromZoom = zoom
    val turn = wrapDegrees(scene.longitude.toFloat() - fromLongitude)
    val toZoom = max(fromZoom, GlobeState.FOCUS_ZOOM)
    Animatable(0f).animateTo(1f, tween(if (CompatibilityMode.reducedMotion) 0 else 900, easing = FastOutSlowInEasing)) {
        latitude = lerp(fromLatitude, scene.latitude.toFloat(), value)
        longitude = wrapDegrees(fromLongitude + turn * value)
        zoom = lerp(fromZoom, toZoom, value)
    }
}

@Composable
private fun Globe(
    state: GlobeState,
    markers: List<GlobeMarker>,
    selected: GlobeMarker?,
    onGrab: () -> Unit,
    onSelect: (GlobeMarker?) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.scene_globe_title)
    val currentMarkers by rememberUpdatedState(markers)
    val currentSelected by rememberUpdatedState(selected)
    val grab by rememberUpdatedState(onGrab)
    val select by rememberUpdatedState(onSelect)
    val land by produceState(emptyList<LandRing>()) { value = loadLand(context) }
    val stars by produceState<StarCatalog?>(null) { value = StarCatalog.load(context) }
    val outline = remember { GlobeOutline() }
    val starField = remember { StarField() }
    val showStars = colors.surfaceContainer.luminance() < 0.3f

    LaunchedEffect(state, density) {
        var last = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (last == 0L) 0f else ((nanos - last) / 1_000_000_000f).coerceIn(0f, 0.032f)
                last = nanos
                state.advance(nanos, dt, currentMarkers, currentSelected, density, CompatibilityMode.reducedMotion)
            }
        }
    }

    Box(modifier) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { state.size = it }
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        grab()
                        state.hold()
                        try {
                            val tracker = VelocityTracker()
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var travelled = Offset.Zero
                            var dragging = false
                            var pinched = false
                            do {
                                val event = awaitPointerEvent()
                                val pan = event.calculatePan()
                                if (event.changes.count { it.pressed } > 1) pinched = true
                                travelled += pan
                                if (pinched || travelled.getDistance() > viewConfiguration.touchSlop) dragging = true
                                if (dragging) {
                                    state.zoomBy(event.calculateZoom())
                                    state.pan(pan)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                                event.changes.firstOrNull { it.id == down.id }?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                            } while (event.changes.any { it.pressed })
                            if (!dragging) {
                                select(state.markerAt(down.position, currentMarkers, density))
                            } else if (!pinched) {
                                val velocity = tracker.calculateVelocity()
                                state.fling(velocity.x, velocity.y)
                            }
                        } finally {
                            state.release()
                        }
                    }
                },
        ) {
            if (state.frame == 0L) return@Canvas
            val projection = GlobeProjection(state.latitude, state.longitude)
            val center = state.center
            val radius = state.radius
            if (showStars) stars?.let { starField.draw(this, it, projection, center, colors.onSurface) }

            drawCircle(
                Brush.radialGradient(
                    0.84f to colors.primary.copy(alpha = 0.38f),
                    0.92f to colors.primary.copy(alpha = 0.12f),
                    1f to Color.Transparent,
                    center = center,
                    radius = radius * 1.18f,
                ),
                radius * 1.18f,
                center,
            )
            drawCircle(colors.surfaceContainerLowest, radius, center)
            drawCircle(
                Brush.radialGradient(
                    0f to colors.primaryContainer.copy(alpha = 0.75f),
                    1f to colors.primaryContainer.copy(alpha = 0.25f),
                    center = center + Offset(-0.35f, -0.45f) * radius,
                    radius = radius * 1.7f,
                ),
                radius,
                center,
            )
            drawPath(outline.trace(land, projection, state.latitude, state.longitude, center, radius), colors.secondary.copy(alpha = 0.55f))
            drawCircle(
                Brush.radialGradient(
                    0.72f to Color.Transparent,
                    1f to colors.surfaceContainerLowest.copy(alpha = 0.55f),
                    center = center,
                    radius = radius,
                ),
                radius,
                center,
            )
            markers.sortedBy { it.depth }.forEach { drawMarker(it, it === selected, colors.primary, colors.surfaceContainerLowest) }
        }
        SceneActions(markers, title, { select(it) }, Modifier.matchParentSize())
    }
}

// Compose crashes when one element has 32 or more actions, so the scenes are shared out between strips of the globe.
@Composable
private fun SceneActions(markers: List<GlobeMarker>, title: String, onSelect: (GlobeMarker) -> Unit, modifier: Modifier) {
    val groups = remember(markers) { markers.sortedBy { it.scene.name }.chunked(MAX_ACTIONS) }
    Column(modifier) {
        groups.forEach { group ->
            Box(
                Modifier.weight(1f).fillMaxWidth().semantics {
                    contentDescription = "$title, ${group.first().scene.name} – ${group.last().scene.name}"
                    customActions = group.map { marker ->
                        CustomAccessibilityAction(marker.scene.name) {
                            onSelect(marker)
                            true
                        }
                    }
                },
            )
        }
    }
}

private fun DrawScope.drawMarker(marker: GlobeMarker, selected: Boolean, color: Color, shade: Color) {
    if (marker.depth <= 0f) return
    val base = Offset(marker.x, marker.y)
    val fade = (marker.depth / 0.2f).coerceIn(0f, 1f)
    val dot = (1f - marker.pop).coerceIn(0f, 1f)
    if (dot > 0f) {
        drawCircle(shade, 5.dp.toPx() * dot, base, alpha = fade)
        drawCircle(color, 3.5.dp.toPx() * dot, base, alpha = fade)
    }
    if (marker.pop <= 0f) return
    val scale = marker.pop * (0.75f + 0.25f * marker.depth) * (if (selected) 1.25f else 1f) * GlobeState.MARKER_SIZE.dp.toPx() / PlaceScene.LANDMARK_SIZE
    val shadow = Size(38f * scale, 10f * scale)
    val tilt = Math.toDegrees(marker.tilt.toDouble()).toFloat()
    withTransform({ rotate(tilt, base) }) {
        drawOval(shade, base - Offset(shadow.width / 2f, shadow.height / 2f), shadow, alpha = 0.45f * fade)
    }
    withTransform({
        translate(base.x, base.y)
        rotate(tilt, Offset.Zero)
        scale(scale, scale, Offset.Zero)
        translate(-PlaceScene.LANDMARK_SIZE / 2f, -LANDMARK_BASE)
    }) {
        marker.layers.forEach { (path, alpha) -> drawPath(path, color, alpha = alpha * fade) }
    }
}

internal class GlobeOutline : OutlineSink {
    private val path = Path()
    private var center = Offset.Zero
    private var radius = 0f

    fun trace(land: List<LandRing>, projection: GlobeProjection, latitude: Float, longitude: Float, center: Offset, radius: Float): Path {
        this.center = center
        this.radius = radius
        path.rewind()
        path.fillType = PathFillType.EvenOdd
        land.forEach { traceRing(it, projection, latitude, longitude, this) }
        return path
    }

    override fun moveTo(x: Float, y: Float) = path.moveTo(center.x + x * radius, center.y - y * radius)

    override fun lineTo(x: Float, y: Float) = path.lineTo(center.x + x * radius, center.y - y * radius)

    override fun close() = path.close()

    override fun disc() = path.addOval(Rect(center, radius))
}

private class StarField {
    private val bright = FloatArray(BRIGHT_STARS * 2)
    private val faint = FloatArray((STARS - BRIGHT_STARS) * 2)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    fun draw(scope: DrawScope, stars: StarCatalog, projection: GlobeProjection, center: Offset, color: Color) = with(scope) {
        val reach = max(size.width, size.height) * 0.7f
        var brightCount = 0
        var faintCount = 0
        for (i in 0 until minOf(STARS, stars.size)) {
            val depth = projection.depth(stars.x[i], stars.y[i], stars.z[i])
            if (depth > -0.3f) continue
            val x = center.x - projection.x(stars.x[i], stars.y[i]) / depth * reach
            val y = center.y + projection.y(stars.x[i], stars.y[i], stars.z[i]) / depth * reach
            if (x < 0f || y < 0f || x > size.width || y > size.height) continue
            if (i < BRIGHT_STARS) {
                bright[brightCount++] = x
                bright[brightCount++] = y
            } else {
                faint[faintCount++] = x
                faint[faintCount++] = y
            }
        }
        val canvas = drawContext.canvas.nativeCanvas
        paint.color = color.copy(alpha = 0.7f).toArgb()
        paint.strokeWidth = 2.dp.toPx()
        canvas.drawPoints(bright, 0, brightCount, paint)
        paint.color = color.copy(alpha = 0.35f).toArgb()
        paint.strokeWidth = 1.2.dp.toPx()
        canvas.drawPoints(faint, 0, faintCount, paint)
    }
}

@Composable
private fun SelectedScene(scene: PlaceScene?, onClose: () -> Unit, modifier: Modifier) {
    var last by remember { mutableStateOf<PlaceScene?>(null) }
    LaunchedEffect(scene) { if (scene != null) last = scene }
    AnimatedVisibility(
        visible = scene != null,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
        modifier = modifier,
    ) {
        (scene ?: last)?.let { SceneCard(it, onClose) }
    }
}

@Composable
private fun SceneCard(scene: PlaceScene, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val place = remember(scene) { LocationScene.Place(scene) }
    val moment = remember(scene) { NightMoment.at(scene.latitude, scene.longitude, System.currentTimeMillis()) }
    val overlay = rememberSceneOverlay(place, moment, snow = 0f, snowColor = 0, width = WIDE_OVERLAY_PX)
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        modifier = Modifier
            .navigationBarsPadding()
            .padding(16.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surfaceContainerHigh))),
            ) {
                Image(
                    painter = rememberScenePainter(place),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    colorFilter = ColorFilter.tint(colors.primary),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(Brush.verticalGradient(0.6f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                        }
                        .sceneOverlay(overlay),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 20.dp, end = 12.dp, bottom = 12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(scene.name, style = MaterialTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val credit = if (scene.credit.isBlank()) null else stringResource(R.string.scene_credit, scene.credit)
                    Text(
                        listOfNotNull(scene.country, credit).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onClose,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceBright),
                ) {
                    Icon(painterResource(R.drawable.rounded_close_24), contentDescription = stringResource(R.string.sky_view_close))
                }
            }
        }
    }
}

internal suspend fun loadLand(context: Context): List<LandRing> = withContext(Dispatchers.IO) {
    context.assets.open("land.csv").bufferedReader().useLines { lines -> lines.mapNotNull(LandRing::parse).toList() }
}

private const val SCENE_GLOBE_URL = "https://sameerasw.com/overcast/globe"
private const val MAX_ACTIONS = 31
private const val STARS = 700
private const val BRIGHT_STARS = 90
private const val LANDMARK_BASE = 62f
