/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Core UI Components
 * File: SettingsScaffold.kt
 * Description: Scrolling settings screen with a collapsing title and blurred edges.
 */

package com.sameerasw.overcast.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.ui.core.cards.LocalPastelIcons
import com.sameerasw.overcast.ui.modifiers.BlurDirection
import com.sameerasw.overcast.ui.modifiers.progressiveBlur
import com.sameerasw.overcast.ui.theme.OvercastTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScaffold(
    @StringRes title: Int,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    OvercastTheme {
        val density = LocalDensity.current
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val topBarHeight = rememberSaveable { mutableFloatStateOf(0f) }
        val topFadePx = topBarHeight.floatValue + with(density) { 24.dp.toPx() }
        val bottomFadePx = WindowInsets.navigationBars.getBottom(density) + with(density) { 32.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (topFadePx > 0f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black),
                                    startY = 0f,
                                    endY = topFadePx,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startY = size.height - bottomFadePx,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, size.height - bottomFadePx),
                            size = Size(size.width, bottomFadePx),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .progressiveBlur(blurRadius = 40f, height = topFadePx, direction = BlurDirection.TOP, showGradientOverlay = false)
                    .progressiveBlur(blurRadius = 14f, height = bottomFadePx, direction = BlurDirection.BOTTOM, showGradientOverlay = false),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(scrollState)
                        .padding(top = with(density) { topBarHeight.floatValue.toDp() }),
                ) {
                    CompositionLocalProvider(LocalPastelIcons provides true) { content() }
                    Spacer(Modifier.height(with(density) { bottomFadePx.toDp() } + 16.dp))
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { topBarHeight.floatValue = it.height.toFloat() },
            ) {
                ReusableTopAppBar(
                    title = title,
                    onBackClick = onBack,
                    scrollBehavior = scrollBehavior,
                    actions = actions,
                )
            }
        }
    }
}
