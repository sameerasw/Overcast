package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.drawscope.DrawScope
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.modifiers.containHorizontalScroll
import com.sameerasw.overcast.ui.modifiers.scrollEdges
import com.sameerasw.overcast.weather.Nowcast
import com.sameerasw.overcast.weather.RainIntensity
import com.sameerasw.overcast.weather.RainSpell
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.model.MinutelyPrecipitation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.util.Date

private val CHIP_AREA = 36.dp
private val PLOT_HEIGHT = 96.dp
private val AXIS_HEIGHT = 28.dp
private val SLOT_WIDTH = 22.dp
private val BAR_WIDTH = 18.dp
private val DRY_BAR = 12.dp
private val CHART_END_PADDING = 40.dp
private const val STOPPING_SOON_MS = 60 * 60_000L

@Composable
fun NowcastBanner(snapshot: WeatherSnapshot, palette: WeatherPalette, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val slots = snapshot.extras?.minutely.orEmpty().filter { it.timeMillis + Nowcast.SLOT_MS > now }
    val spell = Nowcast.spell(slots) ?: return
    Surface(
        color = palette.card,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.rainSurface("nowcast").fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.rounded_rainy_24), contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
                Text(stringResource(title(spell, slots, now)), color = palette.onBase, style = MaterialTheme.typography.titleMedium)
            }
            Text(
                description(context, spell, slots),
                color = palette.onBase,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            RainChart(slots, spell, palette, Modifier.padding(top = 8.dp))
        }
    }
}

private fun title(spell: RainSpell, slots: List<MinutelyPrecipitation>, now: Long): Int = when {
    spell.start > 0 -> R.string.nowcast_title_starting
    spell.end != null && slots[spell.end].timeMillis - now <= STOPPING_SOON_MS -> R.string.nowcast_title_stopping
    else -> R.string.nowcast_title_raining
}

private fun description(context: Context, spell: RainSpell, slots: List<MinutelyPrecipitation>): String {
    fun label(intensity: RainIntensity) = context.getString(
        when (intensity) {
            RainIntensity.LIGHT -> R.string.nowcast_light
            RainIntensity.MODERATE -> R.string.nowcast_moderate
            RainIntensity.HEAVY -> R.string.nowcast_heavy
        },
    )
    val amount = if (spell.lightest == spell.heaviest) {
        label(spell.heaviest)
    } else {
        context.getString(R.string.nowcast_intensity_range, label(spell.lightest), label(spell.heaviest).lowercase())
    }
    val from = formatTime(context, slots[spell.start].timeMillis)
    val end = spell.end?.let { formatTime(context, slots[it].timeMillis) }
    val past = formatTime(context, slots.last().timeMillis + Nowcast.SLOT_MS)
    return when {
        spell.start > 0 && end != null -> context.getString(R.string.nowcast_from_until, amount, from, end)
        spell.start > 0 -> context.getString(R.string.nowcast_from_past, amount, from, past)
        end != null -> context.getString(R.string.nowcast_until, amount, end)
        else -> context.getString(R.string.nowcast_past, amount, past)
    }
}

@Composable
private fun RainChart(slots: List<MinutelyPrecipitation>, spell: RainSpell, palette: WeatherPalette, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    val nowLabel = stringResource(R.string.nowcast_now)
    val icon = painterResource(R.drawable.rounded_rainy_24)
    val marked = if (spell.start > 0) spell.start else spell.end
    val markedLabel = marked?.let { formatTime(context, slots[it].timeMillis) }
    val hourLabels = remember(slots) {
        val minutes = WeatherTime.formatter("mm")
        slots.map { slot -> if (minutes.format(Date(slot.timeMillis)) == "00") formatTime(context, slot.timeMillis) else null }
    }
    var labelsWidth by remember { mutableIntStateOf(0) }
    Box(modifier.fillMaxWidth().unspoken()) {
        val lead = with(LocalDensity.current) { labelsWidth.toDp() } + 32.dp
        Row(
            Modifier
                .fillMaxWidth()
                .scrollEdges(start = lead, end = 20.dp)
                .containHorizontalScroll()
                .horizontalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.width(lead))
            Canvas(Modifier.width(SLOT_WIDTH * slots.size + CHART_END_PADDING).height(CHIP_AREA + PLOT_HEIGHT + AXIS_HEIGHT)) {
                val slotPx = SLOT_WIDTH.toPx()
                val barPx = BAR_WIDTH.toPx()
                val dryPx = DRY_BAR.toPx()
                val bottom = (CHIP_AREA + PLOT_HEIGHT).toPx()
                val plot = PLOT_HEIGHT.toPx()
                val radius = CornerRadius(barPx / 2f, barPx / 2f)
                val rtl = layoutDirection == LayoutDirection.Rtl
                fun left(x: Float, width: Float) = if (rtl) size.width - x - width else x
                slots.forEachIndexed { index, slot ->
                    val level = Nowcast.level(slot.mm)
                    val height = if (level <= 0f) dryPx else maxOf(level * plot, barPx)
                    drawRoundRect(
                        color = palette.accent.copy(alpha = if (level <= 0f) 0.3f else 1f),
                        topLeft = Offset(left(index * slotPx, barPx), bottom - height),
                        size = Size(barPx, height),
                        cornerRadius = radius,
                    )
                }
                val tickTop = bottom + 4.dp.toPx()
                val textTop = tickTop + 8.dp.toPx()
                var free = 0f
                fun axisLabel(index: Int, text: String) {
                    val x = index * slotPx
                    if (x < free) return
                    val measured = measurer.measure(text, style)
                    val tick = left(x + 2.dp.toPx(), 0f)
                    drawLine(palette.onBaseMuted, Offset(tick, tickTop), Offset(tick, tickTop + 6.dp.toPx()), strokeWidth = 2.dp.toPx())
                    drawText(measured, palette.onBaseMuted, Offset(left(x, measured.size.width.toFloat()), textTop))
                    free = x + measured.size.width + 8.dp.toPx()
                }
                axisLabel(0, nowLabel)
                hourLabels.forEachIndexed { index, text -> if (index > 0 && text != null) axisLabel(index, text) }
                if (marked != null && markedLabel != null) {
                    val level = Nowcast.level(slots[marked].mm)
                    val barTop = bottom - if (level <= 0f) dryPx else maxOf(level * plot, barPx)
                    drawMarker(measurer, markedLabel, style, left(marked * slotPx + barPx / 2f, 0f), barTop, palette, icon)
                }
            }
        }
        Box(Modifier.padding(start = 20.dp).height(CHIP_AREA + PLOT_HEIGHT).onSizeChanged { labelsWidth = it.width }) {
            listOf(R.string.nowcast_heavy to 1f, R.string.nowcast_moderate to 2f / 3f, R.string.nowcast_light to 1f / 3f).forEach { (label, level) ->
                Text(
                    stringResource(label),
                    color = palette.onBaseMuted,
                    style = style,
                    modifier = Modifier.padding(top = CHIP_AREA + PLOT_HEIGHT * (1f - level) - lineHeight / 2),
                )
            }
        }
    }
}

private fun DrawScope.drawMarker(
    measurer: TextMeasurer,
    label: String,
    style: TextStyle,
    x: Float,
    barTop: Float,
    palette: WeatherPalette,
    icon: Painter,
) {
    val text = measurer.measure(label, style)
    val iconPx = 16.dp.toPx()
    val gap = 6.dp.toPx()
    val pad = 10.dp.toPx()
    val height = 28.dp.toPx()
    val width = pad * 2 + iconPx + gap + text.size.width
    val left = (x - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
    drawLine(palette.onBaseMuted, Offset(x, height), Offset(x, barTop - 4.dp.toPx()), strokeWidth = 1.5.dp.toPx())
    drawRoundRect(palette.accent, Offset(left, 0f), Size(width, height), CornerRadius(height / 2f, height / 2f))
    val rtl = layoutDirection == LayoutDirection.Rtl
    translate(if (rtl) left + width - pad - iconPx else left + pad, (height - iconPx) / 2f) {
        with(icon) { draw(Size(iconPx, iconPx), colorFilter = ColorFilter.tint(palette.base)) }
    }
    drawText(text, palette.base, Offset(if (rtl) left + pad else left + pad + iconPx + gap, (height - text.size.height) / 2f))
}
