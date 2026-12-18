package com.sameerasw.overcast.weather.effects

import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

val LocalMotionActive = staticCompositionLocalOf<() -> Boolean> { { true } }

internal const val FPS_PRECIPITATION = 60
internal const val FPS_CALM = 30
const val MOTION_IDLE_MS = 30_000L

private const val VSYNC_SLACK_MS = 5L
private const val MOTION_EASE_S = 1.5f

// Sleeps between frames so the display is only woken at the requested rate, and not at all once motion has eased out.
internal suspend fun ambientTicks(
    fps: () -> Int,
    active: () -> Boolean,
    from: Float,
    onTick: (time: Float, dt: Float, frameNanos: Long) -> Unit,
) {
    var time = from
    var speed = if (active()) 1f else 0f
    var last = withFrameNanos { it }
    while (true) {
        if (speed <= 0f && !active()) {
            snapshotFlow(active).first { it }
            last = withFrameNanos { it }
        }
        delay(1000L / fps() - VSYNC_SLACK_MS)
        val frame = withFrameNanos { it }
        val elapsed = ((frame - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
        last = frame
        val step = elapsed / MOTION_EASE_S
        speed = if (active()) minOf(speed + step, 1f) else maxOf(speed - step, 0f)
        val dt = elapsed * speed
        time += dt
        onTick(time, dt, frame)
    }
}
