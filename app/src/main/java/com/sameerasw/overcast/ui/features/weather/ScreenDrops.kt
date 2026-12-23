package com.sameerasw.overcast.ui.features.weather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.weather.sky.SkyWeather
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val MAX_DROPS = 90
private const val MAX_BEADS = 700
private const val LANDINGS_PER_SECOND = 3.2f
private const val LANDING_AREA = 400f * 850f
private const val SMALLEST = 2.6f
private const val LARGEST = 14f
private const val GRIP = 24f
private const val ROLLING_GRIP = 8f
private const val RUN_SPEED = 19f
private const val RESPONSE = 5f
private const val DRYING = 0.12f
private const val DRYING_OUT = 0.6f
private const val DRYING_SHELTERED = 14f
private const val MAX_FLAKES = 36
private const val MAX_STONES = 16
private const val FLAKES_PER_SECOND = 3f
private const val STONES_PER_SECOND = 5f
private const val MIST_PER_SECOND = 1.6f
private const val SLIP_SPEED = 45f
private const val STONE_HIT_S = 0.09f
private const val STONE_LIFE_S = 0.55f
private const val FLUNG_S = 0.6f
private const val FLUNG_SHRINK = 9f
private const val FLING_SPEED = 1100f
private const val EXIT_MARGIN = 24f
private const val SPRITE_SIZE = 48
private const val SPRITE_LEVELS = 12

/** The radius, in dp, that a drop map's blue channel reaches at full strength. */
internal const val DROP_MAP_RADIUS = 16f

// Water collected on the screen, in dp. Drops cling until they are heavy enough for the tilt, then run and leave a trail that breaks into beads.
internal class ScreenDrops {
    private val random = Random(73)
    private var width = 0f
    private var height = 0f
    private var landing = 0f
    private var time = 0f

    private var drops = 0
    private val x = FloatArray(MAX_DROPS)
    private val y = FloatArray(MAX_DROPS)
    private val radius = FloatArray(MAX_DROPS)
    private val speedX = FloatArray(MAX_DROPS)
    private val speedY = FloatArray(MAX_DROPS)
    private val travelled = FloatArray(MAX_DROPS)
    private val age = FloatArray(MAX_DROPS)
    private val seed = FloatArray(MAX_DROPS)

    private var flakes = 0
    private val flakeX = FloatArray(MAX_FLAKES)
    private val flakeY = FloatArray(MAX_FLAKES)
    private val flakeRadius = FloatArray(MAX_FLAKES)
    private val flakeTurn = FloatArray(MAX_FLAKES)
    private val flakeLife = FloatArray(MAX_FLAKES)
    private val flakeAge = FloatArray(MAX_FLAKES)

    private var stones = 0
    private val stoneX = FloatArray(MAX_STONES)
    private val stoneY = FloatArray(MAX_STONES)
    private val stoneRadius = FloatArray(MAX_STONES)
    private val stoneSpeedX = FloatArray(MAX_STONES)
    private val stoneSpeedY = FloatArray(MAX_STONES)
    private val stoneAge = FloatArray(MAX_STONES)

    private var snowLanding = 0f
    private var hailLanding = 0f
    private var mistLanding = 0f
    private var flungFor = 0f
    private var holdsWater = true

    private var beads = 0
    private val beadX = FloatArray(MAX_BEADS)
    private val beadY = FloatArray(MAX_BEADS)
    private val beadRadius = FloatArray(MAX_BEADS)
    private val beadDrying = FloatArray(MAX_BEADS)

    // Two maps take turns so one is never redrawn while the last frame may still be reading it.
    private var maps = emptyArray<Bitmap>()
    private var front = 0
    private val canvas = Canvas()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bounds = RectF()
    private val sprites by lazy { Array(SPRITE_LEVELS) { sprite((it + 1f) / SPRITE_LEVELS) } }

    val wet: Boolean get() = drops > 0 || beads > 0
    val active: Boolean get() = wet || flakes > 0 || stones > 0

    fun resize(widthDp: Float, heightDp: Float) {
        if (widthDp == width && heightDp == height) return
        width = widthDp
        height = heightDp
        drops = 0
        beads = 0
        flakes = 0
        stones = 0
        maps = Array(2) { Bitmap.createBitmap(widthDp.roundToInt().coerceAtLeast(1), heightDp.roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888) }
    }

    /**
     * Exposure is how directly the sky falls on the screen, and a sheltered screen dries at once.
     * Pull is gravity along the screen, right and down, from 0 lying flat to 1 upright.
     */
    fun step(dt: Float, weather: SkyWeather, exposure: Float, sheltered: Boolean, holdsWater: Boolean, pullX: Float, pullY: Float) {
        if (width == 0f) return
        time += dt
        this.holdsWater = holdsWater
        flungFor = (flungFor - dt).coerceAtLeast(0f)
        val open = if (sheltered || flungFor > 0f) 0f else 1f
        val rain = weather.rain * exposure * open
        val area = width * height / LANDING_AREA * dt
        snowLanding += weather.snow * exposure * open * FLAKES_PER_SECOND * area
        while (snowLanding >= 1f) {
            snowLanding -= 1f
            landFlake()
        }
        hailLanding += weather.hail * exposure * open * STONES_PER_SECOND * area
        while (hailLanding >= 1f) {
            hailLanding -= 1f
            landStone()
        }
        // Fog settles on glass whichever way it faces.
        mistLanding += weather.fog * open * MIST_PER_SECOND * area
        while (mistLanding >= 1f) {
            mistLanding -= 1f
            land(random.nextFloat() * width, random.nextFloat() * height, SMALLEST * (0.7f + 0.5f * random.nextFloat()))
        }
        stepFlakes(dt, sheltered, pullX, pullY)
        stepStones(dt)
        landing += rain * LANDINGS_PER_SECOND * area
        while (landing >= 1f) {
            landing -= 1f
            val roll = random.nextFloat()
            land(random.nextFloat() * width, random.nextFloat() * height, SMALLEST + 7.5f * roll * roll * roll + 1.2f * random.nextFloat())
        }
        val drying = when {
            sheltered -> DRYING_SHELTERED
            rain > 0f || weather.fog * open > 0f || flakes > 0 -> DRYING
            else -> DRYING_OUT
        }
        for (i in drops - 1 downTo 0) {
            age[i] += dt
            move(i, dt, pullX, pullY)
            radius[i] -= drying * dt
            val gone = x[i] < -EXIT_MARGIN || y[i] < -EXIT_MARGIN || x[i] > width + EXIT_MARGIN || y[i] > height + EXIT_MARGIN
            if (gone || radius[i] < SMALLEST * 0.5f) removeDrop(i)
        }
        merge()
        for (i in beads - 1 downTo 0) {
            beadRadius[i] -= (beadDrying[i] + if (sheltered || flungFor > 0f) DRYING_SHELTERED else 0f) * dt
            if (beadRadius[i] < 0.5f) removeBead(i)
        }
    }

    /** Throws everything off the screen. */
    fun fling() {
        flungFor = FLUNG_S
        for (i in 0 until drops) {
            val (outX, outY) = outward(x[i], y[i])
            speedX[i] = outX
            speedY[i] = outY
        }
        for (i in 0 until flakes) flakeLife[i] = minOf(flakeLife[i], flakeAge[i] + 0.2f)
    }

    private fun outward(atX: Float, atY: Float): Pair<Float, Float> {
        val angle = atan2(atY - height / 2f, atX - width / 2f) + (random.nextFloat() - 0.5f) * 0.9f
        val speed = FLING_SPEED * (0.7f + 0.6f * random.nextFloat())
        return cos(angle) * speed to sin(angle) * speed
    }

    private fun land(atX: Float, atY: Float, size: Float) {
        if (drops == MAX_DROPS || !holdsWater) return
        val i = drops++
        x[i] = atX
        y[i] = atY
        radius[i] = size
        speedX[i] = 0f
        speedY[i] = 0f
        travelled[i] = 0f
        age[i] = 0f
        seed[i] = random.nextFloat() * 100f
    }

    private fun move(i: Int, dt: Float, pullX: Float, pullY: Float) {
        if (flungFor > 0f) {
            x[i] += speedX[i] * dt
            y[i] += speedY[i] * dt
            radius[i] -= FLUNG_SHRINK * dt
            return
        }
        val pull = hypot(pullX, pullY)
        val speed = hypot(speedX[i], speedY[i])
        val weight = pull * radius[i] * radius[i]
        var targetX = 0f
        var targetY = 0f
        if (weight > if (speed > 4f) ROLLING_GRIP else GRIP) {
            // Uneven glass: drops hesitate, hurry and wander a little sideways.
            val hurry = 0.62f + 0.38f * sin(time * 1.7f + seed[i]) * sin(time * 0.6f + seed[i] * 1.9f)
            val wander = 0.22f * sin((x[i] + y[i]) * 0.045f + seed[i]) + 0.12f * sin((x[i] + y[i]) * 0.11f + seed[i] * 2.3f)
            targetX = (pullX - pullY * wander) * radius[i] * RUN_SPEED * hurry
            targetY = (pullY + pullX * wander) * radius[i] * RUN_SPEED * hurry
        }
        val ease = (RESPONSE * dt).coerceAtMost(1f)
        speedX[i] += (targetX - speedX[i]) * ease
        speedY[i] += (targetY - speedY[i]) * ease
        val stepX = speedX[i] * dt
        val stepY = speedY[i] * dt
        val distance = hypot(stepX, stepY)
        if (distance < 0.01f) return
        val spacing = radius[i] * 0.45f
        var along = spacing - travelled[i]
        while (along <= distance) {
            leaveBead(i, x[i] + stepX * along / distance, y[i] + stepY * along / distance)
            along += spacing
        }
        travelled[i] = distance - (along - spacing)
        x[i] += stepX
        y[i] += stepY
    }

    private fun landFlake() {
        if (flakes == MAX_FLAKES) return
        val i = flakes++
        flakeX[i] = random.nextFloat() * width
        flakeY[i] = random.nextFloat() * height
        flakeRadius[i] = 6f + 9f * random.nextFloat()
        flakeTurn[i] = random.nextFloat() * 60f
        flakeLife[i] = 4f + 4f * random.nextFloat()
        flakeAge[i] = 0f
    }

    private fun stepFlakes(dt: Float, sheltered: Boolean, pullX: Float, pullY: Float) {
        for (i in flakes - 1 downTo 0) {
            flakeAge[i] += if (sheltered) dt * 12f else dt
            // Flakes loosen and slip as they melt.
            val slip = SLIP_SPEED * (flakeAge[i] / flakeLife[i]) * dt
            flakeX[i] += pullX * slip
            flakeY[i] += pullY * slip
            if (flakeAge[i] < flakeLife[i]) continue
            if (!sheltered && flungFor == 0f) land(flakeX[i], flakeY[i], flakeRadius[i] * 0.42f)
            val last = --flakes
            flakeX[i] = flakeX[last]
            flakeY[i] = flakeY[last]
            flakeRadius[i] = flakeRadius[last]
            flakeTurn[i] = flakeTurn[last]
            flakeLife[i] = flakeLife[last]
            flakeAge[i] = flakeAge[last]
        }
    }

    private fun landStone() {
        if (stones == MAX_STONES) return
        val i = stones++
        stoneX[i] = random.nextFloat() * width
        stoneY[i] = random.nextFloat() * height
        stoneRadius[i] = 5f + 6f * random.nextFloat()
        val angle = random.nextFloat() * 6.283f
        val speed = 90f + 160f * random.nextFloat()
        stoneSpeedX[i] = cos(angle) * speed
        stoneSpeedY[i] = sin(angle) * speed
        stoneAge[i] = 0f
    }

    private fun stepStones(dt: Float) {
        for (i in stones - 1 downTo 0) {
            val before = stoneAge[i]
            stoneAge[i] += dt
            if (before < STONE_HIT_S && stoneAge[i] >= STONE_HIT_S) land(stoneX[i], stoneY[i], stoneRadius[i] * 0.45f)
            if (stoneAge[i] > STONE_HIT_S) {
                stoneX[i] += stoneSpeedX[i] * dt
                stoneY[i] += stoneSpeedY[i] * dt
            }
            if (stoneAge[i] < STONE_LIFE_S) continue
            val last = --stones
            stoneX[i] = stoneX[last]
            stoneY[i] = stoneY[last]
            stoneRadius[i] = stoneRadius[last]
            stoneSpeedX[i] = stoneSpeedX[last]
            stoneSpeedY[i] = stoneSpeedY[last]
            stoneAge[i] = stoneAge[last]
        }
    }

    /** Snow resting on the screen and hail bouncing off it. */
    fun drawSolids(scope: DrawScope, color: ComposeColor) = with(scope) {
        for (i in 0 until flakes) {
            val left = 1f - flakeAge[i] / flakeLife[i]
            val fade = smoothStep(0f, 0.15f, flakeAge[i]) * smoothStep(0f, 0.45f, left)
            val centre = Offset(flakeX[i].dp.toPx(), flakeY[i].dp.toPx())
            val size = flakeRadius[i].dp.toPx() * (0.65f + 0.35f * left)
            drawCircle(color, size * 0.95f, centre, alpha = 0.12f * fade)
            drawCircle(color, size * 0.3f, centre, alpha = 0.35f * fade)
            val stroke = (flakeRadius[i] * 0.13f).dp.toPx()
            for (arm in 0 until 6) {
                val angle = Math.toRadians((flakeTurn[i] + arm * 60f).toDouble()).toFloat()
                val tip = Offset(cos(angle), sin(angle)) * size
                drawLine(color, centre, centre + tip, stroke, StrokeCap.Round, alpha = 0.8f * fade)
                for (side in -1..1 step 2) {
                    val twig = Offset(cos(angle + side * 0.95f), sin(angle + side * 0.95f)) * (size * 0.32f)
                    drawLine(color, centre + tip * 0.55f, centre + tip * 0.55f + twig, stroke * 0.8f, StrokeCap.Round, alpha = 0.7f * fade)
                }
            }
        }
        for (i in 0 until stones) {
            // Seen from below: it grows until it hits, then bounces away and shrinks.
            val falling = stoneAge[i] / STONE_HIT_S
            val rising = ((stoneAge[i] - STONE_HIT_S) / (STONE_LIFE_S - STONE_HIT_S)).coerceIn(0f, 1f)
            val zoom = if (falling < 1f) 0.25f + 0.75f * falling * falling else 1f - 0.7f * rising
            val fade = if (falling < 1f) falling else 1f - rising * rising
            val size = stoneRadius[i].dp.toPx() * zoom
            val centre = Offset(stoneX[i].dp.toPx(), stoneY[i].dp.toPx())
            drawCircle(color, size, centre, alpha = 0.55f * fade)
            drawCircle(color, size * 0.7f, centre, alpha = 0.4f * fade)
            drawCircle(ComposeColor.White, size * 0.25f, centre - Offset(size, size) * 0.35f, alpha = 0.9f * fade)
        }
    }

    private fun leaveBead(i: Int, atX: Float, atY: Float) {
        if (beads == MAX_BEADS) return
        val b = beads++
        val lasting = random.nextFloat() < 0.14f
        val size = radius[i] * if (lasting) 0.36f + 0.12f * random.nextFloat() else 0.4f
        beadX[b] = atX + (random.nextFloat() - 0.5f) * radius[i] * 0.16f
        beadY[b] = atY + (random.nextFloat() - 0.5f) * radius[i] * 0.16f
        beadRadius[b] = size
        beadDrying[b] = if (lasting) 0.22f else size / (0.9f + 0.9f * random.nextFloat())
        radius[i] = cbrt(radius[i] * radius[i] * radius[i] - size * size * size * 0.22f)
    }

    private fun merge() {
        for (i in drops - 1 downTo 0) {
            for (j in 0 until i) {
                val reach = (radius[i] + radius[j]) * 0.78f
                val dx = x[i] - x[j]
                val dy = y[i] - y[j]
                if (dx * dx + dy * dy > reach * reach) continue
                val a = radius[i] * radius[i] * radius[i]
                val b = radius[j] * radius[j] * radius[j]
                val share = a / (a + b)
                x[j] += dx * share
                y[j] += dy * share
                speedX[j] += (speedX[i] - speedX[j]) * share
                speedY[j] += (speedY[i] - speedY[j]) * share
                radius[j] = cbrt(a + b).coerceAtMost(LARGEST)
                removeDrop(i)
                break
            }
        }
        for (i in 0 until drops) {
            val speed = hypot(speedX[i], speedY[i])
            if (speed < 4f) continue
            for (b in beads - 1 downTo 0) {
                val dx = beadX[b] - x[i]
                val dy = beadY[b] - y[i]
                // Only what lies ahead is swept up, or a drop would drink its own trail.
                if (dx * speedX[i] + dy * speedY[i] <= 0f || dx * dx + dy * dy > radius[i] * radius[i]) continue
                radius[i] = cbrt(radius[i] * radius[i] * radius[i] + beadRadius[b] * beadRadius[b] * beadRadius[b]).coerceAtMost(LARGEST)
                removeBead(b)
            }
        }
    }

    private fun removeDrop(i: Int) {
        val last = --drops
        x[i] = x[last]
        y[i] = y[last]
        radius[i] = radius[last]
        speedX[i] = speedX[last]
        speedY[i] = speedY[last]
        travelled[i] = travelled[last]
        age[i] = age[last]
        seed[i] = seed[last]
    }

    private fun removeBead(i: Int) {
        val last = --beads
        beadX[i] = beadX[last]
        beadY[i] = beadY[last]
        beadRadius[i] = beadRadius[last]
        beadDrying[i] = beadDrying[last]
    }

    /** One pixel per dp: red and green hold the surface's lean, blue the radius and alpha the thickness. */
    fun map(): Bitmap? {
        if (maps.isEmpty()) return null
        front = 1 - front
        val map = maps[front]
        map.eraseColor(Color.TRANSPARENT)
        canvas.setBitmap(map)
        for (b in 0 until beads) stamp(beadX[b], beadY[b], beadRadius[b], 1f, 1f)
        for (i in 0 until drops) {
            val grown = smoothStep(0f, 0.12f, age[i])
            val size = radius[i] * grown
            val speed = hypot(speedX[i], speedY[i])
            if (speed > 4f) {
                val stretch = size * 0.7f * (speed / 120f).coerceAtMost(1f) / speed
                stamp(x[i] - speedX[i] * stretch, y[i] - speedY[i] * stretch, size * 0.76f, 1f, 1f)
            }
            val squash = 0.09f * sin(seed[i] * 7f)
            stamp(x[i], y[i], size, 1f + squash, 1f - squash)
        }
        return map
    }

    private fun stamp(atX: Float, atY: Float, size: Float, scaleX: Float, scaleY: Float) {
        // The visible edge sits at 0.8 of the sprite.
        val half = size * 1.25f
        bounds.set(atX - half * scaleX, atY - half * scaleY, atX + half * scaleX, atY + half * scaleY)
        val level = (size / DROP_MAP_RADIUS * SPRITE_LEVELS).roundToInt().coerceIn(1, SPRITE_LEVELS) - 1
        canvas.drawBitmap(sprites[level], null, bounds, paint)
    }

    private fun sprite(blue: Float): Bitmap {
        val pixels = IntArray(SPRITE_SIZE * SPRITE_SIZE) {
            val dx = ((it % SPRITE_SIZE) + 0.5f) / SPRITE_SIZE * 2f - 1f
            val dy = ((it / SPRITE_SIZE) + 0.5f) / SPRITE_SIZE * 2f - 1f
            val length = sqrt(dx * dx + dy * dy)
            val thickness = (1f - length * length).coerceAtLeast(0f)
            Color.argb((thickness * 255).roundToInt(), ((dx * 0.5f + 0.5f) * 255).roundToInt(), ((dy * 0.5f + 0.5f) * 255).roundToInt(), (blue * 255).roundToInt())
        }
        return Bitmap.createBitmap(pixels, SPRITE_SIZE, SPRITE_SIZE, Bitmap.Config.ARGB_8888)
    }
}
