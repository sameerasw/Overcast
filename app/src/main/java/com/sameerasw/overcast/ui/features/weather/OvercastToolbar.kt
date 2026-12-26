package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.activities.SettingsActivity
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.abs
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherIconStyle
import com.sameerasw.overcast.weather.model.WeatherCondition
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

enum class WeatherTab(val titleRes: Int) {
    HOME(R.string.tab_weather),
    CONDITIONS(R.string.section_details),
    ACTIVITIES(R.string.activity_title),
    SKY(R.string.tab_sky),
}

private val TOOLBAR_HEIGHT = 64.dp
private val ITEM_SIZE = 56.dp
private val ICON_SIZE = 26.dp
private val ITEM_GAP = 2.dp
private const val HOLD_MS = 500L

private enum class IconEffect(val durationMs: Int) { POP(450), REVEAL(600), SHAKE(500), SPIN(650) }

private fun pillCoverage(bounds: Pair<Float, Float>?, pillLeft: Float, pillRight: Float): Float {
    if (bounds == null) return 0f
    val width = bounds.second - bounds.first
    if (width <= 0f) return 0f
    val overlap = (minOf(bounds.second, pillRight) - maxOf(bounds.first, pillLeft)).coerceAtLeast(0f)
    return (overlap / width).coerceIn(0f, 1f)
}

@Composable
internal fun BoxScope.ImmersivePageIndicator(
    visible: Boolean,
    pageCount: Int,
    currentPage: Int,
    pageOffsetFraction: Float,
    palette: WeatherPalette,
    leftPaneFraction: Float? = null,
) {
    if (pageCount <= 1) return
    val pagePos = (currentPage + pageOffsetFraction).coerceIn(0f, (pageCount - 1).toFloat())
    Box(
        modifier = if (leftPaneFraction != null) {
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(leftPaneFraction)
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.88f),
            exit = fadeOut(tween(280)) + scaleOut(tween(280), targetScale = 0.88f),
        ) {
            Row(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pageCount) { index ->
                    val active = 1f - abs(index - pagePos).coerceIn(0f, 1f)
                    val dotWidth = lerp(6.dp, 18.dp, active)
                    val dotColor = lerp(palette.onBase.copy(alpha = 0.35f), palette.onBase, active)
                    Box(
                        modifier = Modifier
                            .width(dotWidth)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BoxScope.OvercastToolbar(
    visible: Boolean,
    tabs: List<WeatherTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onReorder: () -> Unit,
    condition: WeatherCondition,
    isDay: Boolean,
    palette: WeatherPalette,
    host: ForecastSheetHost,
    onOpenMenu: () -> Unit,
    leftPaneFraction: Float? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Box(
        modifier = modifier.then(if (leftPaneFraction != null) {
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(leftPaneFraction)
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        }),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(450)) + slideInVertically(tween(500)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 2 },
        ) {
            Row(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    modifier = Modifier.height(TOOLBAR_HEIGHT),
                    contentPadding = PaddingValues(4.dp),
                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                        toolbarContentColor = palette.base,
                        toolbarContainerColor = palette.accent,
                    ),
                ) {
                    ToolbarTabs(tabs, selectedIndex, onSelect, onReorder, condition, isDay, palette)
                }
                MorphSource(host, SHEET_MENU_SURFACE_KEY, MaterialTheme.shapes.large, { it is ForecastSheetTarget.Menu }) { morph ->
                    Surface(
                        modifier = morph.size(TOOLBAR_HEIGHT),
                        shape = MaterialTheme.shapes.large,
                        color = lerp(palette.base, palette.accent, 0.35f),
                        contentColor = palette.onBase,
                    ) {
                        Box(
                            modifier = Modifier.combinedClickable(
                                role = Role.Button,
                                onClick = {
                                    HapticUtil.performUIHaptic(view)
                                    onOpenMenu()
                                },
                                onLongClick = {
                                    HapticUtil.performUIHaptic(view)
                                    if (SettingsRepository(view.context).isDeveloperModeEnabled()) {
                                        view.context.startActivity(SettingsActivity.developerOptionsIntent(view.context))
                                    } else {
                                        onOpenMenu()
                                    }
                                },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.rounded_menu_24), stringResource(R.string.action_menu), Modifier.size(ICON_SIZE))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarTabs(
    tabs: List<WeatherTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onReorder: () -> Unit,
    condition: WeatherCondition,
    isDay: Boolean,
    palette: WeatherPalette,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val itemBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val pillLeft = remember { Animatable(0f) }
    val pillRight = remember { Animatable(0f) }
    var pillPlaced by remember { mutableStateOf(false) }
    val targetLeft = itemBounds[selectedIndex]?.first
    val targetRight = itemBounds[selectedIndex]?.second

    LaunchedEffect(targetLeft, targetRight) {
        if (targetLeft == null || targetRight == null) return@LaunchedEffect
        if (!pillPlaced) {
            pillLeft.snapTo(targetLeft)
            pillRight.snapTo(targetRight)
            pillPlaced = true
            return@LaunchedEffect
        }
        val movingRight = targetLeft > pillLeft.value
        val lead = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        val trail = spring<Float>(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)
        launch { pillLeft.animateTo(targetLeft, if (movingRight) trail else lead) }
        launch { pillRight.animateTo(targetRight, if (movingRight) lead else trail) }
    }

    val pillColor = palette.base
    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    var pillPosition by remember { mutableStateOf(Offset.Zero) }
    val currentReorder by rememberUpdatedState(onReorder)
    val reorderLabel = stringResource(R.string.reorder_tabs_title)
    Box(
        contentAlignment = AbsoluteAlignment.CenterLeft,
        modifier = Modifier
            .onSizeChanged { rowSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val released = withTimeoutOrNull(HOLD_MS) {
                        waitForUpOrCancellation(PointerEventPass.Initial)
                        true
                    }
                    if (released != null) return@awaitEachGesture
                    HapticUtil.performHeavyHaptic(view)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    currentReorder()
                }
            },
    ) {
        if (pillPlaced) {
            Box(
                Modifier
                    .absoluteOffset { IntOffset(pillLeft.value.roundToInt(), 0) }
                    .width(with(density) { (pillRight.value - pillLeft.value).coerceAtLeast(0f).toDp() })
                    .height(ITEM_SIZE)
                    .onPlaced { pillPosition = it.positionInParent() }
                    .drawBehind {
                        val pill = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(size.height / 2f))) }
                        val rowRect = Rect(-pillPosition.x, -pillPosition.y, rowSize.width - pillPosition.x, rowSize.height - pillPosition.y)
                        val row = Path().apply { addRoundRect(RoundRect(rowRect, CornerRadius(rowRect.height / 2f))) }
                        drawPath(Path.combine(PathOperation.Intersect, pill, row), pillColor)
                    },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = selectedIndex == index
                Box(
                    Modifier.onPlaced { coords ->
                        val x = coords.positionInParent().x
                        itemBounds[index] = x to x + coords.size.width
                    },
                ) {
                    IconButton(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            onSelect(index)
                        },
                        modifier = Modifier.size(ITEM_SIZE).semantics {
                            selected = isSelected
                            role = Role.Tab
                            customActions = listOf(CustomAccessibilityAction(reorderLabel) { currentReorder(); true })
                        },
                        colors = IconButtonDefaults.iconButtonColors(contentColor = palette.base, containerColor = Color.Transparent),
                    ) {
                        val tint = lerp(
                            palette.base,
                            palette.accent,
                            if (pillPlaced) pillCoverage(itemBounds[index], pillLeft.value, pillRight.value) else if (isSelected) 1f else 0f,
                        )
                        TabIcon(tab, isSelected, tint, condition, isDay)
                    }
                }
                if (index < tabs.size - 1) Spacer(Modifier.width(ITEM_GAP))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TabIcon(tab: WeatherTab, selected: Boolean, tint: Color, condition: WeatherCondition, isDay: Boolean) {
    val effect = when (tab) {
        WeatherTab.HOME -> IconEffect.POP
        WeatherTab.CONDITIONS -> IconEffect.SPIN
        WeatherTab.ACTIVITIES -> IconEffect.SHAKE
        WeatherTab.SKY -> IconEffect.REVEAL
    }
    val progress = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (selected) {
            progress.snapTo(0f)
            val easing = if (effect == IconEffect.REVEAL || effect == IconEffect.SPIN) FastOutSlowInEasing else LinearEasing
            progress.animateTo(1f, tween(effect.durationMs, easing = easing))
        } else if (progress.value < 1f) {
            progress.animateTo(1f, tween(((1f - progress.value) * effect.durationMs).toInt(), easing = LinearEasing))
        }
    }
    val p = progress.value
    val bell = sin(PI * p).toFloat()
    val effectModifier = when (effect) {
        IconEffect.POP -> Modifier.graphicsLayer {
            val scale = 1f + 0.22f * bell
            scaleX = scale
            scaleY = scale
        }
        IconEffect.SPIN -> Modifier.graphicsLayer {
            rotationZ = 180f * p
            val scale = 1f + 0.1f * bell
            scaleX = scale
            scaleY = scale
        }
        IconEffect.SHAKE -> Modifier.graphicsLayer {
            val wave = sin(p * PI * 6).toFloat() * (1f - p)
            translationX = wave * 2.dp.toPx()
            rotationZ = wave * 8f
        }
        IconEffect.REVEAL -> Modifier
            .graphicsLayer {
                rotationZ = -60f * (1f - p)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                if (p >= 1f) {
                    drawContent()
                } else {
                    val radius = size.maxDimension * 0.75f * p
                    val circle = Path().apply { addOval(Rect(center, radius)) }
                    clipPath(circle) { this@drawWithContent.drawContent() }
                }
            }
    }
    val icon = Modifier.size(ICON_SIZE).then(effectModifier)
    val label = stringResource(tab.titleRes)
    when (tab) {
        WeatherTab.HOME -> WeatherIcon(condition, isDay, tint, icon, style = WeatherIconStyle.FILLED, contentDescription = label)
        WeatherTab.CONDITIONS -> Box(icon.padding(1.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(tint).semantics { contentDescription = label })
        WeatherTab.ACTIVITIES -> Icon(painterResource(R.drawable.rounded_directions_run_24), label, icon, tint)
        WeatherTab.SKY -> Icon(painterResource(R.drawable.rounded_auto_awesome_24), label, icon, tint)
    }
}
