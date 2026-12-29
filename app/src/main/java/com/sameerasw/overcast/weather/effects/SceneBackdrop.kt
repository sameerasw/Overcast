package com.sameerasw.overcast.weather.effects

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp

private val STORM_LIGHT = Color(0xFFD5E2FF)
private val STORM_SHADOW = Color(0xFF0A1120)

// Lights up the sky right behind the scene, which stormShade turns into a dark silhouette.
internal fun DrawScope.drawStormLight(flash: Float) {
    if (flash <= 0f) return
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, STORM_LIGHT.copy(alpha = 0.75f * flash.coerceAtMost(1f)))))
}

internal fun stormShade(tint: Color, flash: Float): Color = if (flash <= 0f) tint else lerp(tint, STORM_SHADOW, 0.85f * flash.coerceAtMost(1f))
