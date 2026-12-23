package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.ui.util.lerp
import com.sameerasw.overcast.utils.HapticUtil
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TODAY_BREAK = 14f
private const val DAY_SWITCH_BREAK = TODAY_BREAK * 2
private const val TODAY_FLING = 260f
private const val DAY_SWITCH_FLING = TODAY_FLING * 2
private const val FRICTION = 0.4f / 1.5f
private const val REATTACH = 0.8f
private const val DEAD_ZONE = 0.6f
private const val RUMBLE_UPDATE_MS = 40L
private const val RUMBLE_IDLE_MS = 110L
private const val RUMBLE_PULSE_MS = 160L

private const val TODAY = 1f

// The drawer's pull physics, applied around the present moment on the dial. Turning past it towards later today
// gives way easily; going the other way wraps into the next day and takes twice the pull.
internal class DialDetent(
    private val context: Context,
    private val scope: CoroutineScope,
    private val turn: Animatable<Float, AnimationVector1D>,
) {
    private val follow = Animatable(0f)
    private var followJob: Job? = null
    private val rumble = PullRumble(context, scope)
    private var anchor: Float? = null
    private var home = TODAY
    private var raw = 0f
    private var pull = 0f
    private var felt = 0f
    private var detached = false

    val holding get() = anchor != null && !detached

    fun start() {
        rumble.stop()
        followJob?.cancel()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { turn.stop() }
        raw = turn.value
        detached = false
        val nearest = (raw / 360f).roundToInt() * 360f
        anchor = nearest.takeIf { abs(raw - it) < 0.5f }
        home = TODAY
        pull = 0f
        felt = 0f
    }

    fun drag(delta: Float) {
        val held = anchor
        if (held == null) {
            val next = raw + delta
            val crossed = anchorBetween(raw, next)
            raw = next
            if (crossed == null) {
                snap(next)
                return
            }
            anchor = crossed
            home = if (delta > 0f) -TODAY else TODAY
            pull = next - crossed
            felt = 0f
            detached = false
            scope.launch(start = CoroutineStart.UNDISPATCHED) { follow.snapTo(0f) }
            HapticUtil.performCustomHaptic(context, 0.3f)
        } else {
            pull += delta
            raw = held + pull
        }

        val distance = abs(pull)
        val threshold = threshold()
        if (!detached && distance >= threshold) {
            detached = true
            rumble.stop()
            HapticUtil.performDetachHaptic(context, if (pull.sign == home) 0.7f else 1f)
            followTo(1f, spring(0.6f, 700f))
        } else if (detached && distance < threshold * REATTACH) {
            detached = false
            home = pull.sign
            felt = pull
            HapticUtil.performCustomHaptic(context, 0.3f)
            followTo(0f, spring(0.7f, 700f))
        }
        move()
        if (detached) {
            if (distance > 180f) anchor = null
        } else if (abs(pull - felt) >= DEAD_ZONE) {
            felt = pull
            rumble.press((distance / threshold()).coerceIn(0f, 1f))
        }
    }

    fun end(velocity: Float) {
        rumble.stop()
        followJob?.cancel()
        val held = anchor
        if (held != null && !detached) {
            val needed = if (pull.sign == home) TODAY_FLING else DAY_SWITCH_FLING
            if (abs(velocity) < needed || velocity * pull <= 0f) {
                anchor = null
                followJob = scope.launch { turn.animateTo(held, spring(0.62f, 450f)) }
                return
            }
            HapticUtil.performDetachHaptic(context)
        }
        anchor = null
        scope.launch {
            if (held != null) turn.snapTo(held + pull)
            var previous = turn.value
            turn.animateDecay(velocity, exponentialDecay(frictionMultiplier = 1.5f)) {
                // A fling comes to rest on the present rather than sailing past it.
                val crossed = anchorBetween(previous, value)
                previous = value
                if (crossed != null) {
                    HapticUtil.performDetachHaptic(context, 0.7f)
                    scope.launch { turn.snapTo(crossed) }
                }
            }
        }
    }

    private fun threshold() = if (pull.sign == home) TODAY_BREAK else DAY_SWITCH_BREAK

    private fun anchorBetween(from: Float, to: Float): Float? = when {
        to > from -> ((floor(from / 360f) + 1f) * 360f).takeIf { it <= to }
        to < from -> ((ceil(from / 360f) - 1f) * 360f).takeIf { it >= to }
        else -> null
    }

    private fun move() {
        val held = anchor ?: return
        snap(held + lerp(pull * FRICTION, pull, follow.value))
    }

    private fun snap(value: Float) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { turn.snapTo(value) }
    }

    private fun followTo(target: Float, animation: AnimationSpec<Float>) {
        followJob?.cancel()
        followJob = scope.launch { follow.animateTo(target, animation) { move() } }
    }
}

// A buzz that builds with how hard something is being pulled, and dies away once the finger holds still.
internal class PullRumble(private val context: Context, private val scope: CoroutineScope) {
    private var idle: Job? = null
    private var lastPulse = 0L

    fun press(pressure: Float) {
        val now = SystemClock.uptimeMillis()
        if (now - lastPulse >= RUMBLE_UPDATE_MS) {
            lastPulse = now
            HapticUtil.performRumblePulse(context, 0.04f + 0.4f * pressure * pressure, RUMBLE_PULSE_MS)
        }
        idle?.cancel()
        idle = scope.launch {
            delay(RUMBLE_IDLE_MS)
            stop()
        }
    }

    fun stop() {
        idle?.cancel()
        lastPulse = 0L
        HapticUtil.stopHoldHaptic(context)
    }
}
