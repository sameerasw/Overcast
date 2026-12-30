package com.sameerasw.overcast.weather.effects

import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal const val FPS_MAX = Int.MAX_VALUE
internal const val FPS_SMOOTH = 60
internal const val FPS_CALM = 30
internal const val FPS_SKY = 20

private const val VSYNC_SLACK_MS = 5L

internal suspend fun ambientTicks(
    fps: () -> Int,
    from: Float,
    visible: () -> Boolean = { true },
    onTick: (time: Float, dt: Float, frameNanos: Long) -> Unit,
) {
    var time = from
    var last = withFrameNanos { it }
    while (true) {
        if (!visible()) {
            snapshotFlow(visible).first { it }
            last = withFrameNanos { it }
        }
        val wait = 1000L / fps() - VSYNC_SLACK_MS
        if (wait > 0) withContext(Dispatchers.Main) { delay(wait) }
        val frame = withFrameNanos { it }
        val dt = ((frame - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
        last = frame
        time += dt
        onTick(time, dt, frame)
    }
}
