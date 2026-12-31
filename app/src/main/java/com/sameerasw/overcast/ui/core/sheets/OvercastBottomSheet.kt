/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Core Components
 * File: OvercastBottomSheet.kt
 * Description: Reusable core UI component for OvercastBottomSheet.kt.
 */

package com.sameerasw.overcast.ui.core.sheets

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.ui.core.cards.LocalPastelIcons
import com.sameerasw.overcast.ui.modifiers.BlurDirection
import com.sameerasw.overcast.ui.modifiers.progressiveBlur

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OvercastBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    scrollState: ScrollState? = null,
    contentModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = containerColor,
        scrimColor = scrimColor,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = modifier.statusBarsPadding(),
    ) {
        val density = LocalDensity.current
        val fadePx = with(density) { SHEET_TOP_FADE.toPx() }
        val blurHeightPx = with(density) { SHEET_TOP_BLUR_HEIGHT.toPx() }
        val blurRadiusPx = with(density) { SHEET_TOP_BLUR.toPx() }
        Box(modifier = contentModifier.fillMaxWidth()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (dragHandle != null) {
                                Modifier
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = fadePx),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }.progressiveBlur(
                                        blurRadius = blurRadiusPx,
                                        height = blurHeightPx,
                                        direction = BlurDirection.TOP,
                                        showGradientOverlay = false,
                                    )
                            } else {
                                Modifier
                            },
                        ).then(if (scrollState != null) Modifier.verticalScroll(scrollState) else Modifier)
                        .imePadding(),
            ) {
                if (dragHandle != null) Spacer(modifier = Modifier.height(SHEET_TOP_INSET))
                CompositionLocalProvider(LocalPastelIcons provides false) { content() }
                Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
            if (dragHandle != null) {
                Box(modifier = Modifier.align(Alignment.TopCenter)) { dragHandle() }
            }
        }
    }
}

private val SHEET_TOP_INSET = 48.dp
private val SHEET_TOP_FADE = 12.dp
private val SHEET_TOP_BLUR_HEIGHT = 28.dp
private val SHEET_TOP_BLUR = 12.dp
