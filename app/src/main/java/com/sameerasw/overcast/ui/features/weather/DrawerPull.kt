package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.sameerasw.overcast.utils.HapticUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val ELASTICITY = 1.5f
internal val DRAWER_BREAK_DISTANCE = 104.dp * ELASTICITY
internal val DRAWER_RUMBLE_DEAD_ZONE = 3.dp

private const val FRICTION = 0.4f / ELASTICITY
private const val REATTACH = 0.8f
private const val FLING_VELOCITY = 2500f
private const val RUMBLE_UPDATE_MS = 40L
private const val RUMBLE_IDLE_MS = 110L
private const val RUMBLE_PULSE_MS = 160L

private enum class PullPhase { IDLE, PULLING, RELEASING, COMMITTING }

// Same physics as the notification swipe in Essentials' island shade
internal class DrawerPull(
    private val context: Context,
    private val scope: CoroutineScope,
    private val drawer: Animatable<Float, AnimationVector1D>,
) {
    var thresholdPx = 1f
    var deadZonePx = 0f
    var slidePx = 1f
    var reducedMotion = false

    private var phase = PullPhase.IDLE
    private val follow = Animatable(0f)
    private var followJob: Job? = null
    private var settleJob: Job? = null
    private var idle: Job? = null
    private var raw = 0f
    private var felt = 0f
    private var lastRumble = 0L
    private var detached = false

    val busy get() = phase != PullPhase.IDLE
    val pulling get() = phase == PullPhase.PULLING
    val grabbable get() = phase == PullPhase.PULLING || phase == PullPhase.RELEASING

    fun drag(delta: Float): Float {
        if (phase != PullPhase.PULLING) start()
        if (raw + delta <= 0f) {
            val consumed = -raw
            cancel()
            scope.launch(start = CoroutineStart.UNDISPATCHED) { drawer.snapTo(0f) }
            return consumed
        }
        raw = (raw + delta).coerceAtMost(slidePx)
        val distance = abs(raw)
        if (!detached && distance >= thresholdPx) {
            detached = true
            stopRumble()
            HapticUtil.performDetachHaptic(context)
            followTo(1f, spec(0.6f, 700f))
            moveDrawer()
            return delta
        }
        if (detached && distance < thresholdPx * REATTACH) {
            detached = false
            HapticUtil.performCustomHaptic(context, 0.3f)
            followTo(0f, spec(0.7f, 700f))
        }
        moveDrawer()
        if (!detached && abs(raw - felt) >= deadZonePx) {
            felt = raw
            rumble((distance / thresholdPx).coerceIn(0f, 1f))
        }
        return delta
    }

    fun end(velocity: Float) {
        if (phase != PullPhase.PULLING) return
        if (!detached) stopRumble()
        val flung = abs(velocity) > FLING_VELOCITY && velocity * raw > 0f
        if (detached || flung) {
            if (!detached) HapticUtil.performDetachHaptic(context)
            commit()
        } else {
            release()
        }
    }

    fun cancel() {
        if (phase == PullPhase.IDLE) return
        stopRumble()
        followJob?.cancel()
        settleJob?.cancel()
        detached = false
        raw = 0f
        phase = PullPhase.IDLE
    }

    private fun start() {
        if (phase == PullPhase.RELEASING) {
            settleJob?.cancel()
        } else {
            raw = 0f
            followJob?.cancel()
            scope.launch(start = CoroutineStart.UNDISPATCHED) { follow.snapTo(0f) }
        }
        phase = PullPhase.PULLING
        detached = false
        felt = raw
        lastRumble = 0L
    }

    private fun commit() {
        followJob?.cancel()
        detached = false
        phase = PullPhase.COMMITTING
        settleJob = scope.launch {
            drawer.animateTo(1f, spec(Spring.DampingRatioNoBouncy, 700f))
            phase = PullPhase.IDLE
        }
    }

    private fun release() {
        detached = false
        phase = PullPhase.RELEASING
        settleJob = scope.launch {
            Animatable(raw).animateTo(0f, spec(0.62f, 450f)) {
                raw = value
                moveDrawer()
            }
            follow.snapTo(0f)
            drawer.snapTo(0f)
            phase = PullPhase.IDLE
        }
    }

    private fun followTo(target: Float, animation: AnimationSpec<Float>) {
        followJob?.cancel()
        followJob = scope.launch { follow.animateTo(target, animation) { moveDrawer() } }
    }

    private fun moveDrawer() {
        val offset = lerp(raw * FRICTION, raw, follow.value)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { drawer.snapTo((offset / slidePx).coerceIn(0f, 1f)) }
    }

    private fun rumble(pressure: Float) {
        val now = SystemClock.uptimeMillis()
        if (now - lastRumble >= RUMBLE_UPDATE_MS) {
            lastRumble = now
            HapticUtil.performRumblePulse(context, 0.04f + 0.4f * pressure * pressure, RUMBLE_PULSE_MS)
        }
        idle?.cancel()
        idle = scope.launch {
            delay(RUMBLE_IDLE_MS)
            stopRumble()
        }
    }

    private fun stopRumble() {
        idle?.cancel()
        lastRumble = 0L
        HapticUtil.stopHoldHaptic(context)
    }

    private fun spec(dampingRatio: Float, stiffness: Float): AnimationSpec<Float> =
        if (reducedMotion) snap() else spring(dampingRatio, stiffness)
}
