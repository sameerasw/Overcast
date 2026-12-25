package com.sameerasw.overcast.ui.features.globe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.IntSize
import com.sameerasw.overcast.weather.scene.PlaceScene
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

internal class GlobeMarker(val scene: PlaceScene) {
    val point = UnitPoint.of(scene.latitude, scene.longitude)
    val layers: List<Pair<Path, Float>> = scene.landmark.map { layer ->
        val path = layer.nodes.toPath()
        path.fillType = if (layer.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero
        path to layer.alpha
    }
    var x = 0f
    var y = 0f
    var depth = -1f
    var targetTilt = 0f
    var tilt = 0f
    var shown = false
    var pop = 0f
    var popVelocity = 0f
}

internal class GlobeState {
    var latitude by mutableFloatStateOf(15f)
    var longitude by mutableFloatStateOf(60f)
    var zoom by mutableFloatStateOf(1f)
    var size by mutableStateOf(IntSize.Zero)
    var frame by mutableLongStateOf(0L)
        private set
    var touched = false
        private set

    private var held = false
    private var latitudeVelocity = 0f
    private var longitudeVelocity = 0f
    private var idleSeconds = 0f
    private var centerFraction = CENTER

    val radius: Float get() = min(size.width, size.height) * BASE_RADIUS * zoom
    val center: Offset get() = Offset(size.width / 2f, size.height * centerFraction)

    fun hold() {
        held = true
        touched = true
        stop()
    }

    fun release() {
        held = false
        idleSeconds = 0f
    }

    fun stop() {
        latitudeVelocity = 0f
        longitudeVelocity = 0f
        idleSeconds = 0f
    }

    fun pan(delta: Offset) {
        longitude = wrapDegrees(longitude - degrees(delta.x) / longitudeShrink())
        latitude = (latitude + degrees(delta.y)).coerceIn(-MAX_LATITUDE, MAX_LATITUDE)
    }

    fun zoomBy(factor: Float) {
        zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    fun fling(x: Float, y: Float) {
        longitudeVelocity = (-degrees(x) / longitudeShrink()).coerceIn(-MAX_FLING, MAX_FLING)
        latitudeVelocity = degrees(y).coerceIn(-MAX_FLING, MAX_FLING)
    }

    fun advance(nanos: Long, dt: Float, markers: List<GlobeMarker>, selected: GlobeMarker?, density: Float, reducedMotion: Boolean) {
        if (!held) {
            idleSeconds += dt
            longitude = wrapDegrees(longitude + longitudeVelocity * dt)
            latitude = (latitude + latitudeVelocity * dt).coerceIn(-MAX_LATITUDE, MAX_LATITUDE)
            val friction = exp(-FRICTION * dt)
            longitudeVelocity *= friction
            latitudeVelocity *= friction
            if (!reducedMotion && selected == null && zoom <= SPIN_MAX_ZOOM) {
                val ease = ((idleSeconds - IDLE_DELAY) / IDLE_EASE).coerceIn(0f, 1f)
                longitude = wrapDegrees(longitude + IDLE_SPIN * ease * dt / zoom)
            }
        }
        val targetCenter = if (selected != null) CENTER_SELECTED else CENTER
        centerFraction += (targetCenter - centerFraction) * (1f - exp(-7f * dt))
        place(markers, selected, density)
        markers.forEach { it.animate(dt, reducedMotion) }
        frame = nanos
    }

    // Landmarks already standing keep their spot, so crowded ones don't trade places while the globe turns.
    private fun place(markers: List<GlobeMarker>, selected: GlobeMarker?, density: Float) {
        val projection = GlobeProjection(latitude, longitude)
        val origin = center
        val scale = radius
        markers.forEach {
            val x = projection.x(it.point.x, it.point.y)
            val y = projection.y(it.point.x, it.point.y, it.point.z)
            it.x = origin.x + x * scale
            it.y = origin.y - y * scale
            it.targetTilt = outwardAngle(x, y)
            it.depth = projection.depth(it.point.x, it.point.y, it.point.z)
        }
        val standing = ArrayList<GlobeMarker>()
        markers.sortedByDescending { if (it === selected) 2 else if (it.shown) 1 else 0 }.forEach { marker ->
            val wasShown = marker.shown
            val space = MARKER_SPACE * density * if (wasShown) 0.85f else 1f
            marker.shown = marker.depth > (if (wasShown) 0.08f else 0.16f) &&
                standing.none { hypot(it.x - marker.x, it.y - marker.y) < space }
            if (marker.shown) standing += marker
        }
    }

    private fun GlobeMarker.animate(dt: Float, reducedMotion: Boolean) {
        val target = if (shown) 1f else 0f
        val turn = wrapRadians(targetTilt - tilt)
        tilt = wrapRadians(tilt + if (reducedMotion || pop < 0.01f) turn else turn * (1f - exp(-TILT_SPEED * dt)))
        if (reducedMotion) {
            pop = target
            popVelocity = 0f
            return
        }
        popVelocity += (POP_STIFFNESS * (target - pop) - POP_DAMPING * popVelocity) * dt
        pop = (pop + popVelocity * dt).coerceAtLeast(0f)
        if (abs(target - pop) < 0.001f && abs(popVelocity) < 0.01f) {
            pop = target
            popVelocity = 0f
        }
    }

    fun markerAt(position: Offset, markers: List<GlobeMarker>, density: Float): GlobeMarker? {
        val half = MARKER_SIZE * density / 2f
        val dot = DOT_REACH * density
        return markers
            .filter {
                val dx = position.x - it.x
                val dy = position.y - it.y
                val along = dx * sin(it.tilt) - dy * cos(it.tilt)
                val across = dx * cos(it.tilt) + dy * sin(it.tilt)
                it.shown && abs(across) < half && along in (-dot / 2f)..(half * 2f)
            }
            .maxByOrNull { it.depth }
            ?: markers
                .filter { it.depth > 0f }
                .map { it to hypot(position.x - it.x, position.y - it.y) }
                .filter { it.second < dot }
                .minByOrNull { it.second }
                ?.first
    }

    private fun degrees(pixels: Float): Float = Math.toDegrees((pixels / radius.coerceAtLeast(1f)).toDouble()).toFloat()

    private fun longitudeShrink(): Float = cos(Math.toRadians(latitude.toDouble())).toFloat().coerceAtLeast(0.35f)

    companion object {
        const val MARKER_SIZE = 60f
        const val FOCUS_ZOOM = 2.4f
        private const val MARKER_SPACE = 46f
        private const val DOT_REACH = 24f
        private const val BASE_RADIUS = 0.42f
        private const val CENTER = 0.52f
        private const val CENTER_SELECTED = 0.4f
        private const val MIN_ZOOM = 0.8f
        private const val MAX_ZOOM = 64f
        private const val MAX_LATITUDE = 85f
        private const val MAX_FLING = 540f
        private const val FRICTION = 2.4f
        private const val IDLE_DELAY = 2.5f
        private const val IDLE_EASE = 2f
        private const val IDLE_SPIN = 5f
        private const val SPIN_MAX_ZOOM = 3f
        private const val TILT_SPEED = 8f
        private const val POP_STIFFNESS = 210f
        private const val POP_DAMPING = 15f
    }
}
