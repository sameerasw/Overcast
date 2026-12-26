package com.sameerasw.overcast.ui.navigation

import android.os.Build
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import com.sameerasw.overcast.weather.rtlSign
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class PaneLayout(
    val leftWidth: Dp,
    val gap: Dp,
    val rightWidth: Dp,
)

private val MIN_TWO_PANE_WIDTH = 600.dp
private val MIN_LIST_WIDTH = 360.dp
private val MIN_DETAIL_WIDTH = 280.dp

@Composable
fun rememberPaneLayout(): PaneLayout? {
    val configuration = LocalConfiguration.current
    val windowWidth = configuration.screenWidthDp.dp
    val hinges = currentWindowAdaptiveInfoV2().windowPosture.hingeList
    val density = LocalDensity.current
    return remember<PaneLayout?>(windowWidth, hinges, density) {
        if (windowWidth < MIN_TWO_PANE_WIDTH) return@remember null
        val hinge = hinges.firstOrNull { it.isVertical }
        if (hinge != null) {
            val left = with(density) { hinge.bounds.left.toDp() }
            val gap = with(density) { hinge.bounds.width.toDp() }
            val right = windowWidth - left - gap
            if (left >= MIN_DETAIL_WIDTH && right >= MIN_DETAIL_WIDTH) {
                return@remember PaneLayout(left, gap, right)
            }
        }
        val left = (windowWidth * 0.5f).coerceAtLeast(MIN_LIST_WIDTH).coerceAtMost(windowWidth - MIN_DETAIL_WIDTH)
        PaneLayout(left, 0.dp, windowWidth - left)
    }
}

const val ROUTE_METADATA_KEY = "overcast_route"

val NavEntry<OvercastRoute>.route: OvercastRoute?
    get() = metadata[ROUTE_METADATA_KEY] as? OvercastRoute

data class TwoPaneScene(
    override val key: Any,
    val listEntry: NavEntry<OvercastRoute>,
    val detailEntry: NavEntry<OvercastRoute>?,
    val parentDetailEntry: NavEntry<OvercastRoute>?,
    val layout: PaneLayout,
    override val previousEntries: List<NavEntry<OvercastRoute>>,
) : Scene<OvercastRoute> {
    override val entries: List<NavEntry<OvercastRoute>> = listOfNotNull(listEntry, parentDetailEntry, detailEntry)

    override val content: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            val fullWidth = layout.leftWidth + layout.gap + layout.rightWidth
            val listWidth by animateDpAsState(
                targetValue = if (detailEntry != null) layout.leftWidth else fullWidth,
                animationSpec = spring(dampingRatio = 0.95f, stiffness = 380f),
                label = "list_pane_width",
            )
            Box(
                modifier = Modifier
                    .width(listWidth)
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                CompositionLocalProvider(LocalListPaneWidth provides if (detailEntry != null) layout.leftWidth else null) {
                    listEntry.Content()
                }
            }
            if (detailEntry != null) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset((listWidth + layout.gap).roundToPx(), 0) }
                        .width(layout.rightWidth)
                        .fillMaxHeight(),
                ) {
                    key(detailEntry.contentKey) {
                        DetailPane(detailEntry, parentDetailEntry)
                    }
                }
            }
        }
    }
}

class TwoPaneSceneStrategy(
    private val layout: PaneLayout?,
) : SceneStrategy<OvercastRoute> {
    override fun SceneStrategyScope<OvercastRoute>.calculateScene(entries: List<NavEntry<OvercastRoute>>): Scene<OvercastRoute>? {
        val paneLayout = layout ?: return null
        val last = entries.lastOrNull() ?: return null
        val lastRoute = last.route ?: return null
        val list = entries.first()
        if (list.route !is OvercastRoute.Weather) return null
        return TwoPaneScene(
            key = list.contentKey,
            listEntry = list,
            detailEntry = if (lastRoute is OvercastRoute.Weather) null else last,
            parentDetailEntry = if (lastRoute is OvercastRoute.Weather) null else entries.getOrNull(entries.lastIndex - 1)?.takeIf { it.route !is OvercastRoute.Weather },
            layout = paneLayout,
            previousEntries = entries.dropLast(1),
        )
    }
}

val LocalListPaneWidth = compositionLocalOf<Dp?> { null }

class PaneNavigation(
    val pop: () -> Unit,
    val lastNavWasPop: () -> Boolean,
)

val LocalPaneNavigation = staticCompositionLocalOf<PaneNavigation?> { null }

@Composable
private fun DetailPane(
    entry: NavEntry<OvercastRoute>,
    parent: NavEntry<OvercastRoute>?,
) {
    val paneNavigation = LocalPaneNavigation.current
    val gesture = remember { Animatable(0f) }
    val commit = remember { Animatable(0f) }
    val vertical = remember { Animatable(0f) }
    val windowHeight = LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(1f)
    val visibleState = remember {
        MutableTransitionState(paneNavigation?.lastNavWasPop?.invoke() == true).apply { targetState = true }
    }

    PredictiveBackHandler(enabled = paneNavigation != null) { events ->
        try {
            var startY = Float.NaN
            events.collect { event ->
                if (startY.isNaN()) startY = event.touchY
                vertical.snapTo(AppNavTransitions.verticalElastic((event.touchY - startY) / windowHeight))
                gesture.snapTo(event.progress)
            }
            commit.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
            paneNavigation?.pop?.invoke()
        } catch (e: CancellationException) {
            coroutineScope {
                launch { vertical.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 500f)) }
                gesture.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 500f))
            }
        }
    }

    val gestureT = gesture.value * AppNavTransitions.GESTURE_PHASE
    val c = commit.value
    val active = gesture.value > 0f || c > 0f
    val offset = AppNavTransitions.elasticSlide.transform(gestureT).let { it + (1f - it) * c }
    val scale = 1f - 0.18f * AppNavTransitions.gestureScale.transform(gestureT)
    val corner = 32f * cornerEasing.transform(gestureT).coerceAtLeast(c)
    val underlay = (1f - gestureBlurEasing.transform(gestureT)) * (1f - c)

    Box(modifier = Modifier.fillMaxSize()) {
        if (active && parent != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val zoom = 1f - (1f - AppNavTransitions.UNDERLAY_SCALE) * underlay
                        scaleX = zoom
                        scaleY = zoom
                        translationX = -rtlSign * AppNavTransitions.UNDERLAY_SHIFT * underlay * size.width
                        translationY = vertical.value * AppNavTransitions.VERTICAL_MAX * AppNavTransitions.UNDERLAY_VERTICAL_RATIO * (1f - c) * size.height
                        if (underlay > 0f) {
                            shape = RoundedCornerShape((AppNavTransitions.UNDERLAY_CORNER * underlay).dp)
                            clip = true
                        }
                        val radius = (12f * underlay).dp.toPx()
                        renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.5f) {
                            BlurEffect(radius, radius, TileMode.Decal)
                        } else {
                            null
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(Color.Black.copy(alpha = 0.25f * underlay))
                    },
            ) {
                parent.Content()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = rtlSign * offset * size.width
                    translationY = vertical.value * AppNavTransitions.VERTICAL_MAX * size.height
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - AppNavTransitions.commitFade(c)
                    if (active) {
                        shape = RoundedCornerShape(corner.dp)
                        clip = true
                    }
                },
        ) {
            AnimatedVisibility(
                visibleState = visibleState,
                enter = fadeIn(tween(220)) +
                    slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 500f)) { rtlSign.toInt() * it / 6 },
            ) {
                entry.Content()
            }
        }
    }
}
