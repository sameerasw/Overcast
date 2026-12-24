package com.sameerasw.overcast.ui.features.weather

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.utils.CompatibilityMode

private const val CENTER_RADIUS = 0.15f
private const val WORD_FADE = 4f
private val WORD = Regex("\\S+")

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val PETALS = listOf(MaterialShapes.Flower, MaterialShapes.Clover8Leaf, MaterialShapes.Clover4Leaf)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ThinkingIndicator(modifier: Modifier = Modifier) {
    LoadingIndicator(
        modifier = modifier
            .size(56.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawCircle(Color.Black, radius = size.minDimension * CENTER_RADIUS, blendMode = BlendMode.Clear)
            },
        polygons = PETALS,
    )
}

// Every word is laid out from the start and only fades in, so the bubble doesn't grow while it's being read.
@Composable
internal fun RevealingText(lines: List<AnnotatedString>, animate: Boolean, onRevealed: () -> Unit) {
    val words = remember(lines) { lines.map { line -> WORD.findAll(line).map { it.range }.toList() } }
    val total = words.sumOf { it.size } + WORD_FADE
    val shown = remember(lines) { Animatable(if (animate && !CompatibilityMode.reducedMotion) 0f else total) }
    LaunchedEffect(lines) {
        shown.animateTo(total, tween((total * 45).toInt().coerceAtMost(2200), easing = LinearEasing))
        onRevealed()
    }
    val color = LocalContentColor.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var index = 0
        lines.forEachIndexed { row, line ->
            val first = index
            index += words[row].size
            val text = if (shown.value >= total) {
                line
            } else {
                AnnotatedString.Builder(line).apply {
                    words[row].forEachIndexed { i, range ->
                        val alpha = ((shown.value - first - i) / WORD_FADE).coerceIn(0f, 1f)
                        addStyle(SpanStyle(color = color.copy(alpha = color.alpha * alpha)), range.first, range.last + 1)
                    }
                }.toAnnotatedString()
            }
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
