package com.sameerasw.overcast.ui.features.weather

import com.sameerasw.overcast.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.sameerasw.overcast.utils.HapticUtil
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

private const val LIFTED_SCALE = 1.06f
private const val RESTING_SCALE = 0.95f
private const val MAX_FRAME_SECONDS = 0.05f
private val SCROLL_EDGE = 140.dp
private val SCROLL_SPEED = 900.dp

internal class TileSlot(val position: Offset, val size: Int) {
    val end: Offset get() = position + Offset(size.toFloat(), size.toFloat())

    operator fun contains(point: Offset) = point.x >= position.x && point.x < end.x && point.y >= position.y && point.y < end.y
}

private class TileReorderState(private val scope: CoroutineScope, private val onSwap: () -> Unit) {
    var order by mutableStateOf(emptyList<String>())
    var dragging by mutableStateOf<String?>(null)
        private set
    var raised by mutableStateOf<String?>(null)
        private set
    var slots: List<TileSlot> = emptyList()
    var coordinates: LayoutCoordinates? = null

    private var dragPosition by mutableStateOf(Offset.Zero)
    private var finger = Offset.Zero
    private val moving = mutableStateMapOf<String, Animatable<Offset, AnimationVector2D>>()
    private val glides = HashMap<String, Job>()

    fun position(key: String, slot: TileSlot): Offset = if (key == dragging) dragPosition else moving[key]?.value ?: slot.position

    fun start(at: Offset): Boolean {
        val key = order.getOrNull(slots.indexOfFirst { at in it }) ?: return false
        order.zip(slots).forEach { (other, slot) ->
            if (other !in moving) moving[other] = Animatable(slot.position, Offset.VectorConverter)
        }
        glides.remove(key)?.cancel()
        dragPosition = moving.getValue(key).value
        finger = at
        dragging = key
        raised = key
        return true
    }

    fun drag(delta: Offset) {
        val key = dragging ?: return
        finger += delta
        dragPosition += delta
        val from = order.indexOf(key)
        val size = slots.getOrNull(from)?.size ?: return
        val centre = dragPosition + Offset(size / 2f, size / 2f)
        val to = slots.indexOfFirst { centre in it }
        if (to !in order.indices || to == from) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        order.zip(slots).forEach { (other, slot) -> if (other != key) glide(other, slot.position) }
        onSwap()
    }

    fun drop() {
        val key = dragging ?: return
        moving[key] = Animatable(dragPosition, Offset.VectorConverter)
        dragging = null
        slots.getOrNull(order.indexOf(key))?.let { glide(key, it.position) }
        scope.launch {
            glides.values.toList().joinAll()
            if (dragging == null && glides.values.none { it.isActive }) {
                glides.clear()
                moving.clear()
                raised = null
            }
        }
    }

    // How fast to scroll, from -1 to 1, when the finger nears the top or bottom of the screen.
    fun edgePull(edgePx: Float): Float {
        val here = coordinates?.takeIf { it.isAttached } ?: return 0f
        val y = here.localToRoot(finger).y
        val height = here.findRootCoordinates().size.height
        return when {
            y < edgePx -> -((edgePx - y) / edgePx).coerceAtMost(1f)
            y > height - edgePx -> ((y - height + edgePx) / edgePx).coerceAtMost(1f)
            else -> 0f
        }
    }

    private fun glide(key: String, target: Offset) {
        val tile = moving.getOrPut(key) { Animatable(target, Offset.VectorConverter) }
        if (tile.targetValue == target) return
        glides[key]?.cancel()
        glides[key] = scope.launch {
            tile.animateTo(target, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
        }
    }
}

// Square tiles that can be picked up with a long press and dragged into a new order.
@Composable
internal fun ReorderableTiles(
    keys: List<String>,
    slots: Density.(width: Int, count: Int) -> List<TileSlot>,
    onReorder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState? = null,
    tile: @Composable (key: String, lift: () -> Float) -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val state = remember(scope, view) { TileReorderState(scope) { HapticUtil.performMediumHaptic(view) } }
    val currentOnReorder by rememberUpdatedState(onReorder)
    val dragging = state.dragging
    val order = if (dragging == null) keys else state.order.filter { it in keys }.let { it + (keys - it.toSet()) }
    if (state.order != order) state.order = order

    if (scrollState != null && dragging != null) {
        LaunchedEffect(state, scrollState, density) {
            val edge = with(density) { SCROLL_EDGE.toPx() }
            val speed = with(density) { SCROLL_SPEED.toPx() }
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val seconds = ((now - last) / 1_000_000_000f).coerceAtMost(MAX_FRAME_SECONDS)
                last = now
                val pull = state.edgePull(edge)
                if (pull == 0f) continue
                val scrolled = scrollState.dispatchRawDelta(pull * speed * seconds)
                if (scrolled != 0f) state.drag(Offset(0f, scrolled))
            }
        }
    }

    // Composed in a fixed order so a swap only moves tiles and never restarts their animations.
    val composed = keys.sorted()
    val earlier = stringResource(R.string.spoken_move_earlier)
    val later = stringResource(R.string.spoken_move_later)
    Layout(
        modifier = modifier
            .onGloballyPositioned { state.coordinates = it }
            .pointerInput(state) {
                fun finish() {
                    if (state.dragging == null) return
                    HapticUtil.performConfirmHaptic(view)
                    currentOnReorder(state.order)
                    state.drop()
                }
                detectDragGesturesAfterLongPress(
                    onDragStart = { if (state.start(it)) HapticUtil.performHeavyHaptic(view) },
                    onDrag = { change, amount ->
                        change.consume()
                        state.drag(amount)
                    },
                    onDragEnd = ::finish,
                    onDragCancel = ::finish,
                )
            },
        content = {
            composed.forEach { name ->
                key(name) {
                    val lift by animateFloatAsState(
                        targetValue = if (dragging == name) 1f else 0f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                        label = "tileLift",
                    )
                    val recede by animateFloatAsState(
                        targetValue = if (dragging != null && dragging != name) 1f else 0f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        label = "tileRecede",
                    )
                    fun move(label: String, by: Int): CustomAccessibilityAction? {
                        val target = keys.indexOf(name) + by
                        if (target !in keys.indices) return null
                        return CustomAccessibilityAction(label) {
                            currentOnReorder(keys.toMutableList().apply { add(target, removeAt(indexOf(name))) })
                            true
                        }
                    }
                    Box(
                        Modifier.semantics(mergeDescendants = true) {
                            customActions = listOfNotNull(move(earlier, -1), move(later, 1))
                        }.graphicsLayer {
                            val scale = lerp(1f, LIFTED_SCALE, lift) * lerp(1f, RESTING_SCALE, recede)
                            scaleX = scale
                            scaleY = scale
                        },
                        propagateMinConstraints = true,
                    ) {
                        tile(name) { lift.coerceIn(0f, 1f) }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val placed = slots(width, composed.size)
        state.slots = placed
        val places = composed.map { placed[state.order.indexOf(it)] }
        val placeables = measurables.mapIndexed { index, measurable ->
            measurable.measure(Constraints.fixed(places[index].size, places[index].size))
        }
        layout(width, placed.maxOfOrNull { it.end.y.roundToInt() } ?: 0) {
            placeables.forEachIndexed { index, placeable ->
                val key = composed[index]
                val position = state.position(key, places[index])
                placeable.place(position.x.roundToInt(), position.y.roundToInt(), zIndex = if (key == state.raised) 1f else 0f)
            }
        }
    }
}
