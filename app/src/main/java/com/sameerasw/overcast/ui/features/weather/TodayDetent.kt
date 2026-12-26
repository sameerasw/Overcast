package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.rtlSign
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val BREAK_DP = 72f
private const val BREAK_FLING_DP = 1400f
private const val DEAD_ZONE_DP = 1.5f
private const val AT_TODAY_PX = 2f
private const val HOLD_FRICTION = 0.4f / 1.5f
private const val REATTACH_FRACTION = 0.8f
private const val RELEASE_DISTANCE = 3f

// The day dial's hold on the present, for a scrolling timeline. The scroll itself always follows the finger;
// the resistance is only drawn, by shifting the content back by [lag].
internal class TodayDetent(
    private val context: Context,
    private val scope: CoroutineScope,
    private val scroll: ScrollState,
    private val density: Float,
    // Scroll position with today centred, or null while there is nothing to hold on to.
    private val centre: () -> Float?,
) : NestedScrollConnection {
    private val rumble = PullRumble(context, scope)
    private val follow = Animatable(0f)
    private val rebound = Animatable(0f)
    private var followJob: Job? = null
    private var pull by mutableFloatStateOf(0f)
    private var engaged by mutableStateOf(false)
    private var detached by mutableStateOf(false)
    private var felt = 0f
    private var caught = false

    val holding get() = engaged && !detached
    val lag get() = pull * (1f - HOLD_FRICTION) * (1f - follow.value) + rebound.value

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val today = centre() ?: return Offset.Zero
        if (source == NestedScrollSource.UserInput) {
            caught = false
            return Offset.Zero
        }
        if (caught) return Offset(available.x, 0f)
        if (holding) return Offset.Zero
        val from = scroll.value - today
        val to = from - available.x * rtlSign
        if (abs(from) < AT_TODAY_PX || from * to > 0f) return Offset.Zero
        // A fling comes to rest on today rather than sailing past it.
        caught = true
        letGo()
        HapticUtil.performDetachHaptic(context, 0.7f)
        scope.launch {
            scroll.scrollTo(today.roundToInt())
            caught = false
        }
        return Offset(available.x - from * rtlSign, 0f)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val today = centre() ?: return Offset.Zero
        if (consumed.x == 0f) return Offset.Zero
        val now = scroll.value - today
        if (source == NestedScrollSource.UserInput) {
            drag(from = now + consumed.x * rtlSign, now = now)
        } else if (engaged) {
            pull = now
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        rumble.stop()
        val today = centre()
        if (today == null || !holding) return Velocity.Zero
        val velocity = -available.x * rtlSign
        if (abs(velocity) >= BREAK_FLING_DP * density && velocity * pull > 0f) {
            detached = true
            HapticUtil.performDetachHaptic(context)
            followTo(1f, spring(0.6f, 700f))
            return Velocity.Zero
        }
        val shown = pull * HOLD_FRICTION
        scope.launch {
            scroll.scrollTo(today.roundToInt())
            letGo()
            rebound.snapTo(-shown)
            rebound.animateTo(0f, spring(0.62f, 450f))
        }
        return Velocity(available.x, 0f)
    }

    private fun drag(from: Float, now: Float) {
        if (!engaged) {
            val resting = abs(from) < AT_TODAY_PX
            if (!resting && from * now > 0f) return
            followJob?.cancel()
            scope.launch(start = CoroutineStart.UNDISPATCHED) { follow.snapTo(0f) }
            engaged = true
            detached = false
            felt = 0f
            if (!resting) HapticUtil.performCustomHaptic(context, 0.3f)
        }
        pull = now
        val distance = abs(now)
        val threshold = BREAK_DP * density
        if (!detached && distance >= threshold) {
            detached = true
            rumble.stop()
            HapticUtil.performDetachHaptic(context, 1f)
            followTo(1f, spring(0.6f, 700f))
        } else if (detached && distance < threshold * REATTACH_FRACTION) {
            detached = false
            felt = now
            HapticUtil.performCustomHaptic(context, 0.3f)
            followTo(0f, spring(0.7f, 700f))
        } else if (detached) {
            if (distance > threshold * RELEASE_DISTANCE && !follow.isRunning) letGo()
        } else if (abs(now - felt) >= DEAD_ZONE_DP * density) {
            felt = now
            rumble.press((distance / threshold).coerceIn(0f, 1f))
        }
    }

    private fun letGo() {
        followJob?.cancel()
        engaged = false
        detached = false
        pull = 0f
    }

    private fun followTo(target: Float, animation: AnimationSpec<Float>) {
        followJob?.cancel()
        followJob = scope.launch { follow.animateTo(target, animation) }
    }
}
