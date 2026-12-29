package com.sameerasw.overcast.weather.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath
import com.sameerasw.overcast.weather.effects.EffectQuality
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
private const val HAZE_GLOW_ALPHA = 170
private const val RIPPLE_STEP = 1.2f
private const val COARSE_RIPPLE_STEP = 2.2f
private const val REFLECTED_HEIGHT = 60f
private const val SHARP_SQUEEZE = 0.5f
private const val GLINT_AREA = 200f
private const val STILL_BEACON = 0.8f
private const val SHIMMER_STEP = 1.5f
private const val SHORE_GAP = 2.5f

// Where the silhouettes start to fade out in a scene with water, as a share of its height.
internal const val WATER_FADE_START = 0.82f

private const val LAMP = 0xFFFFBF5C.toInt()
private const val BEACON = 0xFFFF5A4F.toInt()
private const val COOL_WINDOW = 0xFFDFEAFF.toInt()
private const val WARM_WINDOW = 0xFFFFD48A.toInt()
private const val AMBER_WINDOW = 0xFFFFC271.toInt()
private const val NIGHT_GLINT = 0xFFC8D8FF.toInt()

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

private class LightLayer(val shape: Path?, val lights: List<SceneLight>)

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

// Something bright in the sky that shimmers on the water below it. The x is in the canvas' own pixels.
internal class WaterFlare(val x: Float, val color: Int, val strength: Float)

internal class SceneLights private constructor(private val planes: List<LightPlane>, private val hasWater: Boolean) {
    private val shores = planes.flatMap { it.water }.let { all -> all.associateWith { shoreOf(it, all) } }

    @Volatile private var width = 0
    @Volatile private var height = 0
    @Volatile private var darkness = 0f

    @Volatile var revision = 0
        private set

    val isDark: Boolean get() = darkness > 0f
    val moves: Boolean = hasWater || planes.any { it.beacons.isNotEmpty() }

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
    private val mirrorPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val maskLayerPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val maskFadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private var maskTop = Float.NaN
    private var maskHeight = Float.NaN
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
            if (drawn && layer.shape != null) canvas.drawPath(layer.shape, clearPaint)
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

    fun draw(canvas: Canvas, scene: ScenePlanes, left: Float, top: Float, width: Float, height: Float, shift: Float, sink: Float, time: Float, ink: Int, flares: List<WaterFlare> = emptyList()) {
        this.width = ceil(width).toInt()
        this.height = ceil(height).toInt()
        val place = Place(scene, left, top, width, height, shift, sink)
        if (darkness > 0f) drawLights(canvas, scene, place, time)
        if (hasWater) drawWater(canvas, place, time, ink, flares)
    }

    // One moment of the night without motion. The buildings aren't mirrored, since a picture has no room below the shore.
    fun drawStill(canvas: Canvas, scene: ScenePlanes, width: Int, height: Int, moment: NightMoment) {
        this.width = width
        this.height = height
        step(moment, now = 0L, animate = false)
        if (darkness <= 0f) return
        val place = Place(scene, 0f, 0f, width.toFloat(), height.toFloat(), shift = 0f, sink = 0f)
        drawLights(canvas, scene, place, time = null)
        if (hasWater) drawWater(canvas, place, time = 0f, ink = null)
    }

    private fun drawLights(canvas: Canvas, scene: ScenePlanes, place: Place, time: Float?) = with(place) {
        val layer = canvas.saveLayer(left, top, left + width, top + height, null)
        var drawn = false
        planes.forEachIndexed { index, plane ->
            if (drawn) scene.drawSolid(canvas, index, left, top, width, height, coverPaint, shift, sink)
            plane.shown?.let { image ->
                place.move(target, index)
                val clarity = scene.clarityOf(index)
                imagePaint.alpha = (GLOW_ALPHA * clarity).toInt()
                canvas.drawBitmap(image.glow, null, target, imagePaint)
                if (scene.haze > 0f) {
                    imagePaint.alpha = (HAZE_GLOW_ALPHA * scene.haze).toInt()
                    canvas.drawBitmap(image.glow, null, target, imagePaint)
                }
                imagePaint.alpha = (255 * clarity).toInt()
                canvas.drawBitmap(image.sharp, null, target, imagePaint)
                drawn = true
            }
            plane.beacons.forEach {
                drawBeacon(canvas, it, place, index, time)
                drawn = true
            }
        }
        canvas.restoreToCount(layer)
    }

    private class Place(val scene: ScenePlanes, val left: Float, val top: Float, val width: Float, val height: Float, val shift: Float, val sink: Float) {
        val scaleX = width / PlaceScene.SCENE_WIDTH
        val scaleY = height / PlaceScene.SCENE_HEIGHT

        fun x(plane: Int) = left + scene.shiftOf(plane, shift)

        fun y(plane: Int) = top + scene.sinkOf(plane, sink)

        fun move(rect: RectF, plane: Int) = rect.set(x(plane), y(plane), x(plane) + width, y(plane) + height)
    }

    private fun drawBeacon(canvas: Canvas, beacon: Beacon, place: Place, plane: Int, time: Float?) {
        val pulse = time?.let { maxOf(0f, sin(it / 0.7f + beacon.phase)) } ?: STILL_BEACON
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

    private fun drawWater(canvas: Canvas, place: Place, time: Float, ink: Int?, flares: List<WaterFlare> = emptyList()) = with(place) {
        val below = PlaceScene.WATER_BELOW * scaleY
        val layer = canvas.saveLayer(left, top, left + width, top + height + below, null)
        var drawn = false
        if (ink != null) mirrorPaint.color = ink
        planes.forEachIndexed { index, plane ->
            if (drawn) hideBehind(canvas, place, index)
            plane.water.forEach { area ->
                val end = if (area.bottom >= PlaceScene.OPEN_WATER) PlaceScene.SCENE_HEIGHT + PlaceScene.WATER_BELOW else area.bottom
                reflect(canvas, place, index, area, end, time, buildings = ink != null)
                if (ink != null) glint(canvas, place, index, area, end, time)
                flares.forEach { shimmer(canvas, place, index, area, end, time, it) }
                drawn = true
            }
        }
        canvas.restoreToCount(layer)
    }

    // The ground in front fades out towards the bottom, so it only hides as much water as there is of it.
    private fun hideBehind(canvas: Canvas, place: Place, index: Int) = with(place) {
        if (top != maskTop || height != maskHeight) {
            maskFadePaint.shader = LinearGradient(0f, top + height * WATER_FADE_START, 0f, top + height, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            maskTop = top
            maskHeight = height
        }
        val mask = canvas.saveLayer(left, top, left + width, top + height, maskLayerPaint)
        scene.drawSolid(canvas, index, left, top, width, height, maskPaint, shift, sink)
        canvas.drawRect(left, top, left + width, top + height, maskFadePaint)
        canvas.restoreToCount(mask)
    }

    // The scene is flipped at the shore, then cut into strips that drift sideways.
    private fun reflect(canvas: Canvas, place: Place, plane: Int, area: RectF, end: Float, time: Float, buildings: Boolean) = with(place) {
        val shore = shores.getValue(area)
        val depth = maxOf(end - shore, 1f)
        val squeeze = minOf(1f, depth / REFLECTED_HEIGHT)
        val step = if (EffectQuality.level > 1) RIPPLE_STEP else COARSE_RIPPLE_STEP
        val x = x(plane)
        val y = y(plane)
        val line = y + shore * scaleY
        val buildingStrength = 0.9f - 0.35f * darkness
        var from = area.top
        while (from < end) {
            val to = minOf(from + step, end)
            val below = from - shore
            val strength = 1f - below / depth * 0.5f
            canvas.save()
            canvas.clipRect(x + area.left * scaleX, y + from * scaleY, x + area.right * scaleX, y + to * scaleY)
            canvas.translate(sin(time / 0.55f + from * 1.7f) * (0.2f + below * 0.05f) * scaleX, 0f)
            canvas.scale(1f, -squeeze, 0f, line)
            mirrorPaint.alpha = (buildingStrength * strength * 255).toInt().coerceIn(0, 255)
            if (buildings) for (index in 0..plane) scene.drawPlane(canvas, index, left, top, width, height, mirrorPaint, shift, sink)
            if (darkness > 0f) {
                planes.forEachIndexed { index, source ->
                    source.shown?.let { image ->
                        move(target, index)
                        imagePaint.alpha = (strength * 255).toInt().coerceIn(0, 255)
                        canvas.drawBitmap(image.glow, null, target, imagePaint)
                        imagePaint.alpha = (strength * 217).toInt().coerceIn(0, 255)
                        canvas.drawBitmap(if (squeeze > SHARP_SQUEEZE) image.sharp else image.soft, null, target, imagePaint)
                    }
                }
            }
            canvas.restore()
            from = to
        }
    }

    // A broken column of light that widens towards the viewer.
    private fun shimmer(canvas: Canvas, place: Place, plane: Int, area: RectF, end: Float, time: Float, flare: WaterFlare) = with(place) {
        if (flare.strength < 0.01f) return@with
        val shore = shores.getValue(area)
        val depth = maxOf(end - shore, 1f)
        val x = x(plane)
        val y = y(plane)
        glintPaint.color = flare.color
        canvas.save()
        canvas.clipRect(x + area.left * scaleX, y + area.top * scaleY, x + area.right * scaleX, y + end * scaleY)
        var from = area.top
        while (from < end) {
            val near = (from - shore) / depth
            val centre = flare.x + sin(time / 0.4f + from * 1.9f) * (0.6f + 3f * near) * scaleX
            val half = (5f + 13f * near) * (0.65f + 0.35f * sin(from * 3.1f + time * 3f)) * scaleX
            val top = y + from * scaleY
            for ((reach, alpha) in SHIMMER_RINGS) {
                glintPaint.alpha = (flare.strength * alpha * (1f - 0.75f * near) * 255).toInt().coerceIn(0, 255)
                val thickness = SHIMMER_STEP * 0.6f * scaleY
                canvas.drawRoundRect(centre - half * reach, top, centre + half * reach, top + thickness, thickness / 2f, thickness / 2f, glintPaint)
            }
            from += SHIMMER_STEP
        }
        canvas.restore()
    }

    private fun glint(canvas: Canvas, place: Place, plane: Int, area: RectF, end: Float, time: Float) = with(place) {
        val spread = area.width()
        val depth = end - area.top - 1f
        if (depth <= 0f) return@with
        val x = x(plane)
        val y = y(plane)
        glintPaint.color = if (darkness > 0.5f) NIGHT_GLINT else Color.WHITE
        canvas.save()
        canvas.clipRect(x + area.left * scaleX, y + area.top * scaleY, x + area.right * scaleX, y + end * scaleY)
        repeat((spread * depth / GLINT_AREA).roundToInt() + 4) { index ->
            fun roll(n: Int) = hash(index * 31 + n * 977 + (area.left * 7).roundToInt())
            val near = roll(1)
            val pulse = maxOf(0f, sin(time * (0.5f + 0.6f * roll(5)) + roll(6) * 6.28f))
            val length = (3f + 9f * roll(2)) * (0.5f + near) * scaleX
            val centre = x + (area.left + spread * roll(3) + sin(time * 0.25f + roll(4) * 6f) * 3f) * scaleX
            val height = y + (area.top + 1f + depth * near) * scaleY
            val thickness = 0.45f * scaleY
            glintPaint.alpha = (pulse * pulse * (0.6f - 0.3f * darkness) * 255).toInt()
            canvas.drawRoundRect(centre - length / 2f, height, centre + length / 2f, height + thickness, thickness / 2f, thickness / 2f, glintPaint)
        }
        canvas.restore()
    }

    companion object {
        private val SHIMMER_RINGS = listOf(2.4f to 0.18f, 1f to 0.6f)
        private val BEACON_RINGS = listOf(3.2f to 0.12f, 2f to 0.22f, 1f to 1f)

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
                            LightLayer(layer.path().takeIf { layer.spin == null }, lights(layer.lights, isLamp = false) + lights(layer.lamps, isLamp = true))
                        },
                        beacons = layers.flatMap { layer -> subpaths(layer.beacons).map { (data, path) -> beacon(data, path) } },
                        water = layers.flatMap { layer -> subpaths(layer.water).map { (_, path) -> bounds(path) } },
                    )
                },
                hasWater = place.hasWater,
            )
        }

        private fun SceneLayer.path(): Path = nodes.toPath().asAndroidPath().also {
            it.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        }

        private fun subpaths(data: String?): List<Pair<String, Path>> =
            data?.let(::splitPath)?.map { it to addPathNodes(it).toPath().asAndroidPath() }.orEmpty()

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
