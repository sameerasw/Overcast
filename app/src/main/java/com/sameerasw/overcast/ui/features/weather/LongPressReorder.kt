package com.sameerasw.overcast.ui.features.weather

import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalView
import com.sameerasw.overcast.utils.HapticUtil
import kotlin.math.abs
import kotlin.math.roundToInt

internal class ReorderState {
    var from by mutableIntStateOf(NONE)
        private set
    private var offset by mutableFloatStateOf(0f)
    private var count = 0
    var stride = 0f

    val active: Boolean get() = from != NONE

    val target: Int
        get() = if (!active || stride <= 0f) from else (from + (offset / stride).roundToInt()).coerceIn(0, count - 1)

    fun translation(index: Int): Float {
        if (!active) return 0f
        val to = target
        return when {
            index == from -> offset.coerceIn(-from * stride, (count - 1 - from) * stride)
            index in (from + 1)..to -> -stride
            index in to until from -> stride
            else -> 0f
        }
    }

    fun start(index: Int, size: Int) {
        offset = 0f
        count = size
        from = index
    }

    fun drag(delta: Float) {
        offset += delta
    }

    fun reset() {
        from = NONE
        offset = 0f
    }

    companion object {
        const val NONE = -1
    }
}

// Read in the initial pass, so once an item is held the list under it can't scroll or click.
@Composable
internal fun Modifier.longPressReorder(
    state: ReorderState,
    count: Int,
    indexAt: (Offset) -> Int,
    onMove: (from: Int, to: Int) -> Unit,
): Modifier {
    val view = LocalView.current
    val size by rememberUpdatedState(count)
    val find by rememberUpdatedState(indexAt)
    val move by rememberUpdatedState(onMove)
    val haptics = remember(view) { { HapticUtil.performSliderHaptic(view) } }
    return pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val index = find(down.position)
            if (index !in 0 until size) return@awaitEachGesture
            val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                    // The item under the finger consumes the press itself, which isn't a reason to give up.
                    if (change.changedToDownIgnoreConsumed()) continue
                    val moved = (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    if (!change.pressed || change.isConsumed || moved) break
                }
            }
            if (released != null) return@awaitEachGesture

            state.start(index, size)
            HapticUtil.performVirtualKeyHaptic(view)
            var travelled = 0f
            var finished = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val delta = change.positionChange().y
                    event.changes.forEach { it.consume() }
                    if (!change.pressed) {
                        finished = true
                        break
                    }
                    val before = state.target
                    travelled += abs(delta)
                    state.drag(delta)
                    if (state.target != before) haptics()
                }
                if (finished) {
                    if (travelled > viewConfiguration.touchSlop && state.target != index) move(index, state.target)
                }
            } finally {
                state.reset()
            }
        }
    }
}
