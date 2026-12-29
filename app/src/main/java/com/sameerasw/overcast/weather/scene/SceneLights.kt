package com.sameerasw.overcast.weather.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath
import com.sameerasw.overcast.weather.effects.hash
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FADE_S = 0.7f
private const val MAX_STEP_S = 0.1f
private const val FIRST_SPREAD_MS = 4_000L
private const val JUMP_SPREAD_MS = 1_500L
private const val MINUTE_SPREAD_MS = 55_000L
private const val JUMP_HOURS = 0.1f
private const val DARKNESS_STEPS = 20
private const val MAX_LIGHT_WIDTH = 1400
private const val SOFT_SCALE = 4
private const val BLUR_PASSES = 3
private const val GLOW_ALPHA = 215
private const val RIPPLE_STEP = 0.7f
private const val REFLECTED_HEIGHT = 48f
private const val SHORE_GAP = 2.5f

private const val LAMP = 0xFFFFBF5C.toInt()
private const val BEACON = 0xFFFF5A4F.toInt()
private const val COOL_WINDOW = 0xFFDFEAFF.toInt()
private const val WARM_WINDOW = 0xFFFFD48A.toInt()
private const val AMBER_WINDOW = 0xFFFFC271.toInt()

private class SceneLight(val path: Path, val seed: Int, val isLamp: Boolean) {
    val color = when {
        isLamp -> LAMP
        hash(seed + 11) < 0.1f -> COOL_WINDOW
        hash(seed + 11) < 0.5f -> WARM_WINDOW
        else -> AMBER_WINDOW
    }
    val strength = if (isLamp) 1f else 0.7f + 0.3f * hash(seed + 12)
    var target = false
    var level = 0f
    var startAt = 0L
}

private class Beacon(val x: Float, val y: Float, val radius: Float, val phase: Float)

private class LightLayer(val shape: Path, val lights: List<SceneLight>)

private class LightImage(width: Int, height: Int) {
    val sharp: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val soft: Bitmap = Bitmap.createBitmap(ceil(width / SOFT_SCALE.toFloat()).toInt(), ceil(height / SOFT_SCALE.toFloat()).toInt(), Bitmap.Config.ARGB_8888)
    val glow: Bitmap = Bitmap.createBitmap(soft.width, soft.height, Bitmap.Config.ARGB_8888)
}

private class LightPlane(val layers: List<LightLayer>, val beacons: List<Beacon>, val water: List<RectF>) {
    val lights = layers.flatMap { it.lights }
    @Volatile var shown: LightImage? = null
    var spare: LightImage? = null
}

internal class SceneLights private constructor(private val planes: List<LightPlane>) {
    private val shores = planes.flatMap { it.water }.let { all -> all.associateWith { shoreOf(it, all) } }

    @Volatile private var width = 0
    @Volatile private var height = 0
    @Volatile private var darkness = 0f

    @Volatile var revision = 0
        private set

    val isDark: Boolean get() = darkness > 0f
    val moves: Boolean = planes.any { it.beacons.isNotEmpty() || it.water.isNotEmpty() }

    private var drawnWidth = 0
    private var drawnHeight = 0
    private var moment: NightMoment? = null
    private var started = false
    private var lastStep = 0L

    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var half: Bitmap? = null

    private val coverPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val beaconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val target = RectF()

    // Slow, so it belongs on a background thread. Returns whether lights are fading right now.
    @Synchronized
    fun step(next: NightMoment?, now: Long, animate: Boolean): Boolean {
        val w = width
        val h = height
        if (w == 0 || h == 0) return true
        val dark = ((next?.darkness ?: 0f) * DARKNESS_STEPS).roundToInt() / DARKNESS_STEPS.toFloat()
        if (next != moment || !started) aim(next, now, animate)
        val dt = ((now - lastStep) / 1000f).coerceIn(0f, MAX_STEP_S)
        lastStep = now
        val resized = w != drawnWidth || h != drawnHeight
        val dimmed = dark != darkness
        var fading = false
        var changed = false
        planes.forEach { plane ->
            if (plane.lights.isEmpty()) return@forEach
            var dirty = resized || plane.shown == null || (dimmed && plane.lights.any { it.isLamp })
            plane.lights.forEach { light ->
                val goal = if (light.target) 1f else 0f
                if (light.level != goal && now >= light.startAt) {
                    val step = if (animate) dt / FADE_S else 1f
                    light.level = if (goal > light.level) minOf(goal, light.level + step) else maxOf(goal, light.level - step)
                    dirty = true
                    if (light.level != goal) fading = true
                }
            }
            if (dirty) {
                render(plane, w, h, dark)
                changed = true
            } else if (!fading) {
                plane.spare = null
            }
        }
        darkness = dark
        drawnWidth = w
        drawnHeight = h
        if (changed || dimmed) revision++
        return fading
    }

    private fun aim(next: NightMoment?, now: Long, animate: Boolean) {
        val previous = moment
        val spread = when {
            !animate -> 0L
            !started -> FIRST_SPREAD_MS
            previous == null || next == null || next.night != previous.night || abs(next.hour - previous.hour) > JUMP_HOURS -> JUMP_SPREAD_MS
            else -> MINUTE_SPREAD_MS
        }
        moment = next
        started = true
        planes.forEach { plane ->
            plane.lights.forEach { light ->
                val lit = next != null && (light.isLamp && next.darkness > 0f || !light.isLamp && next.isLit(light.seed))
                val startAt = now + (hash(light.seed + 13) * spread).toLong()
                if (lit != light.target) {
                    light.target = lit
                    light.startAt = startAt
                } else if (light.startAt > startAt) {
                    light.startAt = startAt
                }
            }
        }
    }

    private fun render(plane: LightPlane, w: Int, h: Int, dark: Float) {
        val scale = minOf(1f, MAX_LIGHT_WIDTH / w.toFloat())
        val imageWidth = (w * scale).roundToInt().coerceAtLeast(SOFT_SCALE)
        val imageHeight = (h * scale).roundToInt().coerceAtLeast(SOFT_SCALE)
        val image = plane.spare?.takeIf { it.sharp.width == imageWidth && it.sharp.height == imageHeight } ?: LightImage(imageWidth, imageHeight)
        image.sharp.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(image.sharp)
        canvas.scale(imageWidth / PlaceScene.SCENE_WIDTH, imageHeight / PlaceScene.SCENE_HEIGHT)
        var drawn = false
        plane.layers.forEach { layer ->
            if (drawn) canvas.drawPath(layer.shape, clearPaint)
            layer.lights.forEach { light ->
                val alpha = light.level * light.strength * if (light.isLamp) dark else 1f
                if (alpha > 0f) {
                    lightPaint.color = light.color
                    lightPaint.alpha = (alpha * 255).toInt()
                    canvas.drawPath(light.path, lightPaint)
                    drawn = true
                }
            }
        }
        soften(image)
        plane.spare = plane.shown
        plane.shown = image
    }

    // Halved twice, since shrinking by four in one go would skip the small windows.
    private fun soften(image: LightImage) {
        val halfWidth = image.soft.width * 2
        val halfHeight = image.soft.height * 2
        val middle = half?.takeIf { it.width == halfWidth && it.height == halfHeight }
            ?: Bitmap.createBitmap(halfWidth, halfHeight, Bitmap.Config.ARGB_8888).also { half = it }
        middle.eraseColor(Color.TRANSPARENT)
        Canvas(middle).drawBitmap(image.sharp, null, RectF(0f, 0f, halfWidth.toFloat(), halfHeight.toFloat()), scalePaint)
        image.soft.eraseColor(Color.TRANSPARENT)
        Canvas(image.soft).drawBitmap(middle, null, RectF(0f, 0f, image.soft.width.toFloat(), image.soft.height.toFloat()), scalePaint)
        blur(image.soft, image.glow)
    }

    private fun blur(from: Bitmap, to: Bitmap) {
        val w = from.width
        val h = from.height
        val pixels = ByteArray(from.byteCount)
        val other = ByteArray(pixels.size)
        from.copyPixelsToBuffer(ByteBuffer.wrap(pixels))
        repeat(BLUR_PASSES) {
            average(pixels, other, w, h, 4, from.rowBytes, horizontal = true)
            average(other, pixels, w, h, 4, from.rowBytes, horizontal = false)
        }
        to.copyPixelsFromBuffer(ByteBuffer.wrap(pixels))
    }

    private fun average(from: ByteArray, to: ByteArray, w: Int, h: Int, pixel: Int, row: Int, horizontal: Boolean) {
        val stride = if (horizontal) pixel else row
        for (y in 0 until h) {
            for (x in 0 until w) {
                val at = y * row + x * pixel
                val first = if (horizontal) x == 0 else y == 0
                val last = if (horizontal) x == w - 1 else y == h - 1
                for (c in at until at + pixel) {
                    val before = if (first) 0 else from[c - stride].toInt() and 0xFF
                    val after = if (last) 0 else from[c + stride].toInt() and 0xFF
                    to[c] = ((before + (from[c].toInt() and 0xFF) + after) / 3).toByte()
                }
            }
        }
    }

    fun draw(canvas: Canvas, scene: ScenePlanes, left: Float, top: Float, width: Float, height: Float, shift: Float, sink: Float, time: Float) {
        this.width = ceil(width).toInt()
        this.height = ceil(height).toInt()
        if (darkness <= 0f) return
        val place = Place(scene, left, top, width, height, shift, sink)
        val layer = canvas.saveLayer(left, top, left + width, top + height, null)
        var drawn = false
        planes.forEachIndexed { index, plane ->
            if (drawn) scene.drawSolid(canvas, index, left, top, width, height, coverPaint, shift, sink)
            plane.shown?.let { image ->
                place.move(target, index)
                imagePaint.alpha = GLOW_ALPHA
                canvas.drawBitmap(image.glow, null, target, imagePaint)
                imagePaint.alpha = 255
                canvas.drawBitmap(image.sharp, null, target, imagePaint)
                drawn = true
            }
            plane.beacons.forEach {
                drawBeacon(canvas, it, place, index, time)
                drawn = true
            }
        }
        canvas.restoreToCount(layer)
        if (planes.any { it.water.isNotEmpty() }) drawWater(canvas, place, time)
    }

    private class Place(val scene: ScenePlanes, val left: Float, val top: Float, val width: Float, val height: Float, val shift: Float, val sink: Float) {
        val scaleX = width / PlaceScene.SCENE_WIDTH
        val scaleY = height / PlaceScene.SCENE_HEIGHT

        fun x(plane: Int) = left + scene.shiftOf(plane, shift)

        fun y(plane: Int) = top + scene.sinkOf(plane, sink)

        fun move(rect: RectF, plane: Int) = rect.set(x(plane), y(plane), x(plane) + width, y(plane) + height)
    }

    private fun drawBeacon(canvas: Canvas, beacon: Beacon, place: Place, plane: Int, time: Float) {
        val pulse = maxOf(0f, sin(time / 0.7f + beacon.phase))
        val level = darkness * (0.25f + 0.75f * pulse * pulse)
        val x = place.x(plane) + beacon.x * place.scaleX
        val y = place.y(plane) + beacon.y * place.scaleY
        val radius = beacon.radius * place.scaleX
        beaconPaint.color = BEACON
        for ((size, alpha) in BEACON_RINGS) {
            beaconPaint.alpha = (level * alpha * 255).toInt()
            canvas.drawCircle(x, y, radius * size, beaconPaint)
        }
    }

    private fun drawWater(canvas: Canvas, place: Place, time: Float) {
        val layer = canvas.saveLayer(place.left, place.top, place.left + place.width, place.top + place.height, null)
        var drawn = false
        planes.forEachIndexed { index, plane ->
            if (drawn) place.scene.drawSolid(canvas, index, place.left, place.top, place.width, place.height, coverPaint, place.shift, place.sink)
            plane.water.forEach { area ->
                reflect(canvas, place, index, area, time)
                drawn = true
            }
        }
        canvas.restoreToCount(layer)
    }

    // The lights are flipped at the shore and squeezed, then cut into strips that drift sideways.
    private fun reflect(canvas: Canvas, place: Place, plane: Int, area: RectF, time: Float) {
        val shore = shores.getValue(area)
        val depth = maxOf(PlaceScene.SCENE_HEIGHT - shore, 1f)
        val squeeze = minOf(1f, depth / REFLECTED_HEIGHT)
        val x = place.x(plane)
        val y = place.y(plane)
        val line = y + shore * place.scaleY
        var from = area.top
        while (from < area.bottom) {
            val to = minOf(from + RIPPLE_STEP, area.bottom)
            val below = from - shore
            val drift = sin(time / 0.55f + from * 2.3f) * (0.2f + below * 0.06f) * place.scaleX
            canvas.save()
            canvas.clipRect(x + area.left * place.scaleX, y + from * place.scaleY, x + area.right * place.scaleX, y + to * place.scaleY)
            canvas.translate(drift, 0f)
            canvas.scale(1f, -squeeze, 0f, line)
            imagePaint.alpha = (0.75f * (1f - below / depth * 0.6f) * 255).toInt().coerceIn(0, 255)
            planes.forEachIndexed { index, source ->
                source.shown?.let { image ->
                    place.move(target, index)
                    canvas.drawBitmap(image.soft, null, target, imagePaint)
                }
            }
            canvas.restore()
            from = to
        }
    }

    companion object {
        private val BEACON_RINGS = listOf(3.2f to 0.12f, 2f to 0.22f, 1f to 1f)
        private val SUBPATH = Regex("(?=M)")

        // Null for a scene without lights. Reads many small paths, so it belongs on a background thread too.
        fun of(place: PlaceScene): SceneLights? {
            if (place.scene.none { it.hasMarks }) return null
            val sizes = place.planes ?: planeSizes(place.scene.map { it.alpha })
            var from = 0
            return SceneLights(
                sizes.map { size ->
                    val layers = place.scene.subList(from, from + size)
                    from += size
                    LightPlane(
                        layers = layers.map { layer ->
                            LightLayer(layer.path(), lights(layer.lights, isLamp = false) + lights(layer.lamps, isLamp = true))
                        },
                        beacons = layers.flatMap { layer -> subpaths(layer.beacons).map { (data, path) -> beacon(data, path) } },
                        water = layers.flatMap { layer -> subpaths(layer.water).map { (_, path) -> bounds(path) } },
                    )
                },
            )
        }

        private fun SceneLayer.path(): Path = nodes.toPath().asAndroidPath().also {
            it.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        }

        private fun subpaths(data: String?): List<Pair<String, Path>> =
            data?.split(SUBPATH)?.map { it.trim() }?.filter { it.isNotEmpty() }?.map { it to addPathNodes(it).toPath().asAndroidPath() }.orEmpty()

        private fun lights(data: String?, isLamp: Boolean) = subpaths(data).map { (key, path) -> SceneLight(path, key.hashCode(), isLamp) }

        private fun bounds(path: Path) = RectF().also { path.computeBounds(it, true) }

        private fun beacon(data: String, path: Path): Beacon {
            val area = bounds(path)
            return Beacon(area.centerX(), area.centerY(), area.width() / 2f, hash(data.hashCode()) * 6f)
        }

        // Areas drawn one below the other share the shore of the top one.
        private fun shoreOf(area: RectF, all: List<RectF>): Float {
            var shore = area.top
            while (true) {
                shore = all.firstOrNull { it.top < shore && it.bottom >= shore - SHORE_GAP && it.left < area.right && it.right > area.left }?.top ?: return shore
            }
        }
    }
}
