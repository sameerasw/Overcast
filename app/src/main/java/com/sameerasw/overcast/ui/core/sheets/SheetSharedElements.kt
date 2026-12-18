package com.sameerasw.overcast.ui.core.sheets

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale

// Provided around WeatherScreen and in-window sheets so cards, rows and sheet details can share elements.
val LocalSheetSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalSheetAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private val SheetBoundsTransform =
    BoundsTransform { _: Rect, _: Rect ->
        spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
    }

private val ContainerBoundsTransform =
    BoundsTransform { _: Rect, _: Rect ->
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    }

@Composable
fun Modifier.sheetSharedBounds(key: String): Modifier {
    val shared = LocalSheetSharedTransitionScope.current ?: return this
    val animated = LocalSheetAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@sheetSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = animated,
            boundsTransform = SheetBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

@Composable
fun Modifier.sheetSharedContainer(
    key: String,
    shape: Shape,
): Modifier {
    val shared = LocalSheetSharedTransitionScope.current ?: return this
    val animated = LocalSheetAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@sheetSharedContainer.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = animated,
            boundsTransform = ContainerBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

@Composable
fun Modifier.sheetSharedText(key: String): Modifier {
    val shared = LocalSheetSharedTransitionScope.current ?: return this
    val animated = LocalSheetAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@sheetSharedText.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = animated,
            boundsTransform = SheetBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit),
        )
    }
}

@Composable
fun Modifier.sheetSharedElement(key: String): Modifier {
    val shared = LocalSheetSharedTransitionScope.current ?: return this
    val animated = LocalSheetAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@sheetSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = animated,
            boundsTransform = SheetBoundsTransform,
        )
    }
}
