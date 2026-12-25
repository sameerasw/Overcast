/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Module
 * File: ProgressiveBlurModifier.kt
 * Description: UI layout element for ProgressiveBlurModifier.kt.
 */

package com.sameerasw.overcast.ui.modifiers

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.DeviceUtils
import com.sameerasw.overcast.weather.effects.EffectQuality

enum class BlurDirection {
    TOP,
    BOTTOM,
}

/**
 * Applies native progressive blur to the specified edge of the element.
 */
fun Modifier.progressiveBlur(
    blurRadius: Float,
    height: Float,
    direction: BlurDirection = BlurDirection.TOP,
    showGradientOverlay: Boolean = true,
    edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Rectangle,
): Modifier =
    composed {
        val overlayColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f)
        val context = LocalContext.current
        val density = LocalDensity.current
        val isPowerSave = remember(context) { DeviceUtils.isPowerSaveMode(context) }

        val blurRadiusDp = with(density) { blurRadius.toDp() }

        val blurModifier =
            if (blurRadius > 0f && !isPowerSave && !CompatibilityMode.noBlur && EffectQuality.blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur {
                    this.edgeTreatment = edgeTreatment
                    val sizeHeightPx = size.height.toPx()
                    if (sizeHeightPx > 0f && height > 0f) {
                        val fraction = (height / sizeHeightPx).coerceIn(0f, 1f)
                        radius =
                            when (direction) {
                                BlurDirection.TOP ->
                                    BlurRadiusSpec.verticalGradient(
                                        listOf(
                                            BlurStop(0.0f, blurRadiusDp),
                                            BlurStop(fraction, 0.dp),
                                            BlurStop(1.0f, 0.dp),
                                        ),
                                    )
                                BlurDirection.BOTTOM ->
                                    BlurRadiusSpec.verticalGradient(
                                        listOf(
                                            BlurStop(0.0f, 0.dp),
                                            BlurStop(1.0f - fraction, 0.dp),
                                            BlurStop(1.0f, blurRadiusDp),
                                        ),
                                    )
                            }
                    } else {
                        radius =
                            when (direction) {
                                BlurDirection.TOP ->
                                    BlurRadiusSpec.verticalGradient(
                                        startRadius = blurRadiusDp,
                                        endRadius = 0.dp,
                                    )
                                BlurDirection.BOTTOM ->
                                    BlurRadiusSpec.verticalGradient(
                                        startRadius = 0.dp,
                                        endRadius = blurRadiusDp,
                                    )
                            }
                    }
                }
            } else {
                Modifier
            }

        val gradientModifier =
            if (showGradientOverlay) {
                Modifier.drawWithContent {
                    drawContent()
                    val brush =
                        when (direction) {
                            BlurDirection.TOP -> {
                                Brush.verticalGradient(
                                    colors = listOf(overlayColor, Color.Transparent),
                                    endY = height,
                                )
                            }
                            BlurDirection.BOTTOM -> {
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, overlayColor),
                                    startY = size.height - height,
                                )
                            }
                        }
                    drawRect(brush = brush)
                }
            } else {
                Modifier
            }

        this
            .then(blurModifier)
            .then(gradientModifier)
    }

fun Modifier.progressiveBlur(
    maxRadius: Dp = 24.dp,
    direction: BlurDirection = BlurDirection.TOP,
    showGradientOverlay: Boolean = false,
    edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Rectangle,
): Modifier =
    composed {
        val overlayColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f)
        val context = LocalContext.current
        val isPowerSave = remember(context) { DeviceUtils.isPowerSaveMode(context) }

        val blurModifier =
            if (maxRadius > 0.dp && !isPowerSave && !CompatibilityMode.noBlur && EffectQuality.blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur {
                    this.edgeTreatment = edgeTreatment
                    radius =
                        when (direction) {
                            BlurDirection.TOP ->
                                BlurRadiusSpec.verticalGradient(
                                    startRadius = maxRadius,
                                    endRadius = 0.dp,
                                )
                            BlurDirection.BOTTOM ->
                                BlurRadiusSpec.verticalGradient(
                                    startRadius = 0.dp,
                                    endRadius = maxRadius,
                                )
                        }
                }
            } else {
                Modifier
            }

        val gradientModifier =
            if (showGradientOverlay) {
                Modifier.drawWithContent {
                    drawContent()
                    val brush =
                        when (direction) {
                            BlurDirection.TOP ->
                                Brush.verticalGradient(
                                    colors = listOf(overlayColor, Color.Transparent),
                                )
                            BlurDirection.BOTTOM ->
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, overlayColor),
                                )
                        }
                    drawRect(brush = brush)
                }
            } else {
                Modifier
            }

        this
            .then(blurModifier)
            .then(gradientModifier)
    }

/**
 * Applies native progressive blur to both top and bottom edges in a single pass,
 * reading [topHeight] and [bottomHeight] lazily during the graphics-layer pass.
 */
fun Modifier.progressiveEdgeBlur(
    blurRadius: Float,
    topHeight: () -> Float,
    bottomHeight: () -> Float,
    edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Rectangle,
    bottomStrength: () -> Float = { 1f },
): Modifier =
    composed {
        val context = LocalContext.current
        val density = LocalDensity.current
        val isPowerSave = remember(context) { DeviceUtils.isPowerSaveMode(context) }
        val blurRadiusDp = remember(density, blurRadius) { with(density) { blurRadius.toDp() } }

        if (blurRadius > 0f && !isPowerSave && !CompatibilityMode.noBlur && EffectQuality.blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur {
                this.edgeTreatment = edgeTreatment
                val sizeHeightPx = size.height.toPx()
                if (sizeHeightPx > 0f) {
                    val topF = (topHeight() / sizeHeightPx).coerceIn(0f, 0.5f)
                    val bottomF = (bottomHeight() / sizeHeightPx).coerceIn(0f, 0.5f)
                    val bottomStart = (1f - bottomF).coerceAtLeast(topF)
                    val stops = buildList {
                        if (topF > 0f) {
                            add(BlurStop(0.0f, blurRadiusDp))
                            add(BlurStop(topF, 0.dp))
                        } else {
                            add(BlurStop(0.0f, 0.dp))
                        }
                        if (bottomF > 0f) {
                            if (bottomStart > topF) add(BlurStop(bottomStart, 0.dp))
                            add(BlurStop(1.0f, blurRadiusDp * bottomStrength().coerceIn(0f, 1f)))
                        } else {
                            add(BlurStop(1.0f, 0.dp))
                        }
                    }
                    radius = BlurRadiusSpec.verticalGradient(stops)
                }
            }
        } else {
            Modifier
        }
    }

// Blurs more towards [end], measured from the top, and stays at [maxRadius] below it.
fun Modifier.progressiveBlurDownTo(end: Dp, maxRadius: Dp): Modifier =
    composed {
        val context = LocalContext.current
        val isPowerSave = remember(context) { DeviceUtils.isPowerSaveMode(context) }
        if (maxRadius > 0.dp && !isPowerSave && !CompatibilityMode.noBlur && EffectQuality.blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blur {
                edgeTreatment = BlurredEdgeTreatment.Rectangle
                val heightPx = size.height.toPx()
                val fraction = if (heightPx > 0f) (end.toPx() / heightPx).coerceIn(0f, 1f) else 1f
                radius = BlurRadiusSpec.verticalGradient(listOf(BlurStop(0f, 0.dp), BlurStop(fraction, maxRadius), BlurStop(1f, maxRadius)))
            }
        } else {
            this
        }
    }

// Blurs both the left and right ends of the element. It covers a small area, so it ignores the effect quality
// downgrade, which never recovers once a few slow frames have triggered it.
fun Modifier.progressiveSideBlur(maxRadius: Dp, fraction: Float): Modifier =
    composed {
        val context = LocalContext.current
        val isPowerSave = remember(context) { DeviceUtils.isPowerSaveMode(context) }
        if (maxRadius > 0.dp && !isPowerSave && !CompatibilityMode.noBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blur {
                edgeTreatment = BlurredEdgeTreatment.Rectangle
                radius = BlurRadiusSpec.horizontalGradient(
                    listOf(
                        BlurStop(0f, maxRadius),
                        BlurStop(fraction, 0.dp),
                        BlurStop(1f - fraction, 0.dp),
                        BlurStop(1f, maxRadius),
                    ),
                )
            }
        } else {
            this
        }
    }

// Lets a scrolling row reach past its parent's side padding.
fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

// Blurs, and optionally fades, the two ends of a horizontally scrolling row.
fun Modifier.scrollEdges(start: Dp, end: Dp = start, maxRadius: Dp = 12.dp, fade: Boolean = true): Modifier =
    composed {
        val context = LocalContext.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val left = if (rtl) end else start
        val right = if (rtl) start else end
        val isPowerSave = remember(context) { DeviceUtils.isPowerSaveMode(context) }
        val faded = if (fade) {
            graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val leftPx = left.toPx()
                    val rightPx = right.toPx()
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = leftPx),
                        size = Size(leftPx, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - rightPx, endX = size.width),
                        topLeft = Offset(size.width - rightPx, 0f),
                        size = Size(rightPx, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
        } else {
            this
        }
        if (!isPowerSave && !CompatibilityMode.noBlur && EffectQuality.blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            faded.blur {
                edgeTreatment = BlurredEdgeTreatment.Rectangle
                val width = size.width.toPx()
                if (width > 0f) {
                    radius = BlurRadiusSpec.horizontalGradient(
                        listOf(
                            BlurStop(0f, maxRadius),
                            BlurStop((left.toPx() / width).coerceIn(0f, 0.45f), 0.dp),
                            BlurStop(1f - (right.toPx() / width).coerceIn(0f, 0.45f), 0.dp),
                            BlurStop(1f, maxRadius),
                        ),
                    )
                }
            }
        } else {
            faded
        }
    }
