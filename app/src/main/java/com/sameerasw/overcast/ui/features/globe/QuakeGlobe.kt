package com.sameerasw.overcast.ui.features.globe

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.weather.model.QuakePoints
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val RIPPLES = 3
private const val RIPPLE_MS = 2400
private const val GLOBE_FILL = 0.46f
private const val MAX_GLOBE_FILL = 10f

@Composable
internal fun QuakeGlobe(points: QuakePoints, quakeColor: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val land by produceState(emptyList<LandRing>()) { value = loadLand(context) }
    val ripple = rememberInfiniteTransition(label = "quake").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(RIPPLE_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "ripple",
    )

    Box(modifier.clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainer)) {
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val quake = UnitPoint.of(points.latitude, points.longitude)
                val here = UnitPoint.of(points.fromLatitude, points.fromLongitude)
                val x = quake.x + here.x
                val y = quake.y + here.y
                val z = quake.z + here.z
                val length = hypot(hypot(x, y), z).coerceAtLeast(0.001f)
                val latitude = Math.toDegrees(asin((z / length).toDouble())).toFloat()
                val longitude = Math.toDegrees(atan2(y, x).toDouble()).toFloat()
                val projection = GlobeProjection(latitude, longitude)

                val margin = 36.dp.toPx()
                val spreadX = max(abs(projection.x(quake.x, quake.y)), abs(projection.x(here.x, here.y))).coerceAtLeast(0.001f)
                val spreadY = max(
                    abs(projection.y(quake.x, quake.y, quake.z)),
                    abs(projection.y(here.x, here.y, here.z)),
                ).coerceAtLeast(0.001f)
                val side = min(size.width, size.height)
                val fit = min((size.width / 2f - margin) / spreadX, (size.height / 2f - margin) / spreadY)
                val radius = fit.coerceIn(side * GLOBE_FILL, max(side * GLOBE_FILL, side * MAX_GLOBE_FILL))
                val center = Offset(size.width / 2f, size.height / 2f)

                fun place(point: UnitPoint) = Offset(
                    center.x + projection.x(point.x, point.y) * radius,
                    center.y - projection.y(point.x, point.y, point.z) * radius,
                )

                val quakeAt = place(quake)
                val hereAt = place(here)
                val outline = GlobeOutline().trace(land, projection, latitude, longitude, center, radius)
                val ocean = Brush.radialGradient(
                    0f to colors.primaryContainer.copy(alpha = 0.75f),
                    1f to colors.primaryContainer.copy(alpha = 0.25f),
                    center = center + Offset(-0.35f, -0.45f) * radius,
                    radius = radius * 1.7f,
                )

                onDrawBehind {
                    drawCircle(colors.surfaceContainerLowest, radius, center)
                    drawCircle(ocean, radius, center)
                    drawPath(outline, colors.secondary.copy(alpha = 0.55f))

                    val phase = if (CompatibilityMode.reducedMotion) 0.5f else ripple.value
                    repeat(RIPPLES) {
                        val progress = (phase + it.toFloat() / RIPPLES) % 1f
                        drawCircle(
                            quakeColor,
                            radius = 6.dp.toPx() + 28.dp.toPx() * progress,
                            center = quakeAt,
                            alpha = 1f - progress,
                            style = Stroke(2.dp.toPx()),
                        )
                    }
                    drawCircle(colors.surfaceContainerLowest, 7.dp.toPx(), quakeAt)
                    drawCircle(quakeColor, 5.dp.toPx(), quakeAt)
                    drawCircle(colors.surfaceContainerLowest, 8.dp.toPx(), hereAt)
                    drawCircle(colors.primary, 6.dp.toPx(), hereAt)
                    drawCircle(colors.surfaceContainerLowest, 2.dp.toPx(), hereAt)
                }
            },
        )
    }
}
