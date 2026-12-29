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
import com.sameerasw.overcast.weather.effects.hash
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FADE_S = 0.6f
private const val MAX_STEP_S = 0.12f
private const val FIRST_SPREAD_MS = 4_000L
private const val JUMP_SPREAD_MS = 1_500L
private const val MINUTE_SPREAD_MS = 55_000L
private const val JUMP_HOURS = 0.1f
private const val DARKNESS_STEPS = 20
private const val HAZE_STEPS = 12
private const val LIGHTS_WIDTH = 900
private const val WATER_WIDTH = 600
private const val WATER_GAP_MS = 250L
private const val SOFT_SCALE = 4
private const val BLUR_PASSES = 3
private const val GLOW_ALPHA = 215
private const val HAZE_GLOW_ALPHA = 40
private const val RIPPLE_ROWS = 56
private const val REFLECTED_HEIGHT = 60f
private const val SHARP_SQUEEZE = 0.5f
private const val GLINT_AREA = 260f
private const val STILL_BEACON = 0.8f
private const val SHIMMER_STEP = 2.2f
private const val SHORE_GAP = 2.5f
private const val OPEN_WATER_FADE = 129f
private const val LAKE_FADE = 126f

// Where the silhouettes start to fade out in a scene with water, as a share of its height.
internal const val WATER_FADE_START = 0.82f

private const val LAMP = 0xFFFFBF5C.toInt()
private const val BEACON = 0xFFFF5A4F.toInt()
private const val COOL_WINDOW = 0xFFDFEAFF.toInt()
private const val WARM_WINDOW = 0xFFFFD48A.toInt()
private const val AMBER_WINDOW = 0xFFFFC271.toInt()
private const val NIGHT_GLINT = 0xFFC8D8FF.toInt()
private const val HALF_BLACK = 0x80000000.toInt()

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

private class Beacon(val x: Float, val y: Float, val radius: Float, val phase: Float) {
    var isHidden = false
}

private class LightLayer(val shape: Path?, val lights: List<SceneLight>)

// The lights of one plane with their glow, and a small copy for shallow reflections.
private class LightImage(width: Int, height: Int) {
    val lit: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val soft: Bitmap = Bitmap.createBitmap(ceil(width / SOFT_SCALE.toFloat()).toInt(), ceil(height / SOFT_SCALE.toFloat()).toInt(), Bitmap.Config.ARGB_8888)
}

private class Glint(val x: Float, val y: Float, val length: Float, val speed: Float, val phase: Float, val drift: Float)

private class LightPlane(val layers: List<LightLayer>, val beacons: List<Beacon>, val water: List<RectF>) {
    val lights = layers.flatMap { it.lights }
    val hasLamps = lights.any { it.isLamp }
    @Volatile var shown: LightImage? = null
    var spare: LightImage? = null
}

// Something bright in the sky that shimmers on the water below it. The x is in the canvas' own pixels.
internal class WaterFlare(val x: Float, val color: Int, val strength: Float)

internal class SceneLights private constructor(private val planes: List<LightPlane>, private val hasWater: Boolean, private val imageWidth: Int) {
    private val shores = planes.flatMap { it.water }.let { all -> all.associateWith { shoreOf(it, all) } }
    private val waterPlane = planes.indexOfLast { it.water.isNotEmpty() }
    private val waterTop = shores.keys.minOfOrNull { it.top } ?: 0f
    private val waterEnd = shores.keys.maxOfOrNull { endOf(it) } ?: 0f

    @Volatile private var darkness = 0f
    @Volatile private var water: Bitmap? = null
    @Volatile private var glints: List<Glint> = emptyList()
    private var spareWater: Bitmap? = null

    @Volatile var revision = 0
        private set

    val isDark: Boolean get() = darkness > 0f
    val hasBeacons: Boolean = planes.any { it.beacons.isNotEmpty() }
    val moves: Boolean = hasWater || hasBeacons

    private var moment: NightMoment? = null
    private var started = false
    private var placed = false
    private var lastStep = 0L
    private var hazeStep = 0
    private var waterInk: Int? = null
    private var waterDirty = true
    private var waterAt = 0L

    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val mirrorPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private var sharp: Bitmap? = null
    private var glow: Bitmap? = null
    private var half: Bitmap? = null

    private val coverPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val beaconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val waterPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val target = RectF()
    private val ripples = FloatArray((RIPPLE_ROWS + 1) * 4)

    // Slow, so it belongs on a background thread. The ink colours the buildings in the water, or leaves them out when null.
    // Returns whether it should run again soon.
    @Synchronized
    fun step(scene: ScenePlanes, next: NightMoment?, now: Long, animate: Boolean, ink: Int?, haze: Float): Boolean {
        if (!scene.isReady) return true
        if (!placed) {
            placed = true
            planes.forEachIndexed { index, plane -> plane.beacons.forEach { it.isHidden = scene.covers(index, it.x, it.y) } }
            glints = if (ink == null) emptyList() else scatterGlints(scene)
        }
        val dark = ((next?.darkness ?: 0f) * DARKNESS_STEPS).roundToInt() / DARKNESS_STEPS.toFloat()
        if (next != moment || !started) aim(next, now, animate)
        val dt = ((now - lastStep) / 1000f).coerceIn(0f, MAX_STEP_S)
        lastStep = now
        val dimmed = dark != darkness
        val nextHaze = (haze * HAZE_STEPS).roundToInt()
        val hazed = nextHaze != hazeStep
        hazeStep = nextHaze
        var fading = false
        var changed = false
        planes.forEach { plane ->
            if (plane.lights.isEmpty()) return@forEach
            var dirty = (hazed && dark > 0f) || (dimmed && plane.hasLamps)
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
                render(plane, dark)
                changed = true
            } else if (!fading) {
                plane.spare = null
            }
        }
        darkness = dark
        if (changed || dimmed || hazed || ink != waterInk) waterDirty = true
        if (hasWater && waterDirty && (!fading || now - waterAt >= WATER_GAP_MS)) {
            waterInk = ink
            waterAt = now
            waterDirty = false
            renderWater(scene, ink, haze)
            changed = true
        }
        if (changed || dimmed) revision++
        return fading || (hasWater && waterDirty)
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

    private fun render(plane: LightPlane, dark: Float) {
        if (plane.lights.none { it.level > 0f }) {
            plane.spare = null
            plane.shown = null
            return
        }
        val width = imageWidth
        val height = (imageWidth * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH).roundToInt()
        val sharp = this.sharp ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { this.sharp = it }
        sharp.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(sharp)
        canvas.scale(width / PlaceScene.SCENE_WIDTH, height / PlaceScene.SCENE_HEIGHT)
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
        val image = plane.spare ?: LightImage(width, height)
        soften(sharp, image)
        plane.spare = plane.shown
        plane.shown = image
    }

    // Halved twice, since shrinking by four in one go would skip the small windows.
    private fun soften(sharp: Bitmap, image: LightImage) {
        val halfWidth = image.soft.width * 2
        val halfHeight = image.soft.height * 2
        val middle = half ?: Bitmap.createBitmap(halfWidth, halfHeight, Bitmap.Config.ARGB_8888).also { half = it }
        val glow = this.glow ?: Bitmap.createBitmap(image.soft.width, image.soft.height, Bitmap.Config.ARGB_8888).also { this.glow = it }
        middle.eraseColor(Color.TRANSPARENT)
        Canvas(middle).drawBitmap(sharp, null, RectF(0f, 0f, halfWidth.toFloat(), halfHeight.toFloat()), scalePaint)
        image.soft.eraseColor(Color.TRANSPARENT)
        Canvas(image.soft).drawBitmap(middle, null, RectF(0f, 0f, image.soft.width.toFloat(), image.soft.height.toFloat()), scalePaint)
        blur(image.soft, glow)
        image.lit.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(image.lit)
        scalePaint.alpha = GLOW_ALPHA + HAZE_GLOW_ALPHA * hazeStep / HAZE_STEPS
        canvas.drawBitmap(glow, null, RectF(0f, 0f, sharp.width.toFloat(), sharp.height.toFloat()), scalePaint)
        scalePaint.alpha = 255
        canvas.drawBitmap(sharp, 0f, 0f, null)
    }

    // The scene flipped at each shore, drawn once. Drawing it bent row by row is then all it takes to make it ripple.
    private fun renderWater(scene: ScenePlanes, ink: Int?, haze: Float) {
        val scale = WATER_WIDTH / PlaceScene.SCENE_WIDTH
        val height = ceil((waterEnd - waterTop) * scale).toInt().coerceAtLeast(1)
        val image = spareWater ?: Bitmap.createBitmap(WATER_WIDTH, height, Bitmap.Config.ARGB_8888)
        image.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(image)
        canvas.scale(scale, scale)
        canvas.translate(0f, -waterTop)
        var drawn = false
        planes.forEachIndexed { index, plane ->
            if (drawn) hideBehind(canvas, scene, index)
            plane.water.forEach { area ->
                reflect(canvas, scene, index, area, ink, haze)
                drawn = true
            }
        }
        if (ink != null) {
            val from = if (waterEnd > PlaceScene.SCENE_HEIGHT) OPEN_WATER_FADE else LAKE_FADE
            fade(canvas, from, maxOf(waterEnd, PlaceScene.SCENE_HEIGHT), Color.TRANSPARENT)
        }
        spareWater = water
        water = image
    }

    // The ground in front fades out towards the bottom, so it only hides as much water as there is of it.
    private fun hideBehind(canvas: Canvas, scene: ScenePlanes, index: Int) {
        val mask = canvas.saveLayer(WHOLE_SCENE, clearPaint)
        scene.paint(canvas, index, scalePaint, solid = true)
        fade(canvas, PlaceScene.SCENE_HEIGHT * WATER_FADE_START, PlaceScene.SCENE_HEIGHT, Color.TRANSPARENT)
        canvas.restoreToCount(mask)
    }

    private fun reflect(canvas: Canvas, scene: ScenePlanes, plane: Int, area: RectF, ink: Int?, haze: Float) {
        val end = endOf(area)
        val shore = shores.getValue(area)
        val depth = maxOf(end - shore, 1f)
        val squeeze = minOf(1f, depth / REFLECTED_HEIGHT)
        canvas.save()
        canvas.clipRect(area.left, area.top, area.right, end)
        val layer = canvas.saveLayer(area.left, area.top, area.right, end, null)
        canvas.save()
        canvas.scale(1f, -squeeze, 0f, shore)
        if (ink != null) {
            mirrorPaint.color = ink
            for (index in 0..plane) {
                mirrorPaint.alpha = ((0.9f - 0.35f * darkness) * scene.clarityOf(index, haze) * 255).toInt()
                scene.paint(canvas, index, mirrorPaint, solid = false)
            }
        }
        if (darkness > 0f) {
            planes.forEach { source ->
                source.shown?.let { canvas.drawBitmap(if (squeeze > SHARP_SQUEEZE) it.lit else it.soft, null, WHOLE_SCENE, scalePaint) }
            }
        }
        canvas.restore()
        fade(canvas, shore, end, HALF_BLACK)
        canvas.restoreToCount(layer)
        canvas.restore()
    }

    private fun fade(canvas: Canvas, from: Float, to: Float, last: Int) {
        fadePaint.shader = LinearGradient(0f, from, 0f, to, Color.BLACK, last, Shader.TileMode.CLAMP)
        canvas.drawPaint(fadePaint)
    }

    private fun scatterGlints(scene: ScenePlanes): List<Glint> = planes.flatMapIndexed { plane, source ->
        source.water.flatMap { area ->
            val depth = endOf(area) - area.top - 1f
            List(if (depth > 0f) (area.width() * depth / GLINT_AREA).roundToInt() + 4 else 0) { index ->
                fun roll(n: Int) = hash(index * 31 + n * 977 + (area.left * 7).roundToInt())
                val near = roll(1)
                Glint(
                    x = area.left + area.width() * roll(3),
                    y = area.top + 1f + depth * near,
                    length = (3f + 9f * roll(2)) * (0.5f + near),
                    speed = 0.5f + 0.6f * roll(5),
                    phase = roll(6) * 6.28f,
                    drift = roll(4) * 6f,
                )
            }.filterNot { scene.covers(plane, it.x, it.y) }
        }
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

    // The lights themselves. They only change now and then, so this belongs in a layer of its own: nearer planes cut into whatever it holds.
    fun draw(canvas: Canvas, scene: ScenePlanes, place: ScenePlace) {
        if (darkness <= 0f) return
        var drawn = false
        planes.forEachIndexed { index, plane ->
            if (drawn) scene.drawSolid(canvas, index, place, coverPaint, spinning = false)
            plane.shown?.let { image ->
                val x = place.left + scene.shiftOf(index, place.shift)
                val y = place.top + scene.sinkOf(index, place.sink)
                target.set(x, y, x + place.width, y + place.height)
                imagePaint.alpha = (255 * scene.clarityOf(index)).toInt()
                canvas.drawBitmap(image.lit, null, target, imagePaint)
                drawn = true
            }
        }
    }

    // Everything that moves all the time: water, glints and beacons. Cheap enough for every frame, and needs no layer. Without a time it holds still.
    fun drawMoving(canvas: Canvas, scene: ScenePlanes, place: ScenePlace, time: Float?, flares: List<WaterFlare> = emptyList()) {
        if (hasWater) drawWater(canvas, scene, place, time, flares)
        if (darkness <= 0f) return
        planes.forEachIndexed { index, plane ->
            plane.beacons.forEach { if (!it.isHidden) drawBeacon(canvas, it, scene, place, index, time) }
        }
    }

    // One moment of the night without motion. The buildings aren't mirrored, since a picture has no room below the shore.
    fun drawStill(canvas: Canvas, scene: ScenePlanes, place: ScenePlace, moment: NightMoment) {
        step(scene, moment, now = 0L, animate = false, ink = null, haze = 0f)
        if (darkness <= 0f) return
        val layer = canvas.saveLayer(place.left, place.top, place.left + place.width, place.top + place.height, null)
        draw(canvas, scene, place)
        canvas.restoreToCount(layer)
        drawMoving(canvas, scene, place, time = null)
    }

    private fun drawBeacon(canvas: Canvas, beacon: Beacon, scene: ScenePlanes, place: ScenePlace, plane: Int, time: Float?) {
        val pulse = time?.let { maxOf(0f, sin(it / 0.7f + beacon.phase)) } ?: STILL_BEACON
        val level = darkness * (0.25f + 0.75f * pulse * pulse)
        val x = place.left + scene.shiftOf(plane, place.shift) + beacon.x * place.scaleX
        val y = place.top + scene.sinkOf(plane, place.sink) + beacon.y * place.scaleY
        val radius = beacon.radius * place.scaleX
        beaconPaint.color = BEACON
        beaconPaint.alpha = (level * 0.22f * 255).toInt()
        canvas.drawCircle(x, y, radius * 2.6f, beaconPaint)
        beaconPaint.alpha = (level * 255).toInt()
        canvas.drawCircle(x, y, radius, beaconPaint)
    }

    private fun drawWater(canvas: Canvas, scene: ScenePlanes, place: ScenePlace, time: Float?, flares: List<WaterFlare>) {
        val image = water ?: return
        val x = place.left + scene.shiftOf(waterPlane, place.shift)
        val y = place.top + scene.sinkOf(waterPlane, place.sink)
        val moment = time ?: 0f
        for (row in 0..RIPPLE_ROWS) {
            val at = waterTop + (waterEnd - waterTop) * row / RIPPLE_ROWS
            val drift = sin(moment / 0.55f + at * 1.7f) * (0.2f + (at - waterTop) * 0.05f).coerceAtMost(2.6f) * place.scaleX
            ripples[row * 4] = x + drift
            ripples[row * 4 + 1] = y + at * place.scaleY
            ripples[row * 4 + 2] = x + place.width + drift
            ripples[row * 4 + 3] = y + at * place.scaleY
        }
        canvas.drawBitmapMesh(image, 1, RIPPLE_ROWS, ripples, 0, null, 0, waterPaint)
        if (time == null) return
        streakPaint.strokeWidth = 0.45f * place.scaleY
        streakPaint.color = if (darkness > 0.5f) NIGHT_GLINT else Color.WHITE
        glints.forEach { glint ->
            val pulse = maxOf(0f, sin(time * glint.speed + glint.phase))
            val alpha = (pulse * pulse * (0.6f - 0.3f * darkness) * 255).toInt()
            if (alpha < 6) return@forEach
            streakPaint.alpha = alpha
            val centre = x + (glint.x + sin(time * 0.25f + glint.drift) * 3f) * place.scaleX
            val half = glint.length / 2f * place.scaleX
            val at = y + glint.y * place.scaleY
            canvas.drawLine(centre - half, at, centre + half, at, streakPaint)
        }
        if (flares.isNotEmpty()) drawFlares(canvas, scene, place, x, y, time, flares)
    }

    // Broken columns of light that widen towards the viewer.
    private fun drawFlares(canvas: Canvas, scene: ScenePlanes, place: ScenePlace, x: Float, y: Float, time: Float, flares: List<WaterFlare>) {
        streakPaint.strokeWidth = SHIMMER_STEP * 0.55f * place.scaleY
        planes.forEachIndexed { plane, source ->
            source.water.forEach { area ->
                val end = endOf(area)
                val shore = shores.getValue(area)
                val depth = maxOf(end - shore, 1f)
                flares.forEach { flare ->
                    val column = (flare.x - x) / place.scaleX
                    if (flare.strength < 0.02f || column < area.left || column > area.right) return@forEach
                    streakPaint.color = flare.color
                    var at = area.top + SHIMMER_STEP / 2f
                    while (at < end) {
                        val near = (at - shore) / depth
                        if (!scene.covers(plane, column, at)) {
                            val centre = flare.x + sin(time / 0.4f + at * 1.9f) * (0.6f + 3f * near) * place.scaleX
                            val half = (7f + 15f * near) * (0.65f + 0.35f * sin(at * 3.1f + time * 3f)) * place.scaleX
                            streakPaint.alpha = (flare.strength * 0.55f * (1f - 0.75f * near) * 255).toInt().coerceIn(0, 255)
                            canvas.drawLine(centre - half, y + at * place.scaleY, centre + half, y + at * place.scaleY, streakPaint)
                        }
                        at += SHIMMER_STEP
                    }
                }
            }
        }
    }

    companion object {
        // Null for a scene without lights. Reads many small paths, so it belongs on a background thread too.
        fun of(place: PlaceScene, width: Int = LIGHTS_WIDTH): SceneLights? {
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
                imageWidth = width,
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

        private fun endOf(area: RectF) = if (area.bottom >= PlaceScene.OPEN_WATER) PlaceScene.SCENE_HEIGHT + PlaceScene.WATER_BELOW else area.bottom

        // Areas drawn one below the other share the shore of the top one.
        private fun shoreOf(area: RectF, all: List<RectF>): Float {
            var shore = area.top
            while (true) {
                shore = all.firstOrNull { it.top < shore && it.bottom >= shore - SHORE_GAP && it.left < area.right && it.right > area.left }?.top ?: return shore
            }
        }
    }
}
