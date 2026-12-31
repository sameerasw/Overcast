package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.notify.WeatherNotifications
import com.sameerasw.overcast.ui.core.sheets.sheetSharedBounds
import com.sameerasw.overcast.ui.core.sheets.sheetSharedText
import com.sameerasw.overcast.ui.features.globe.QuakeGlobe
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.alerts.AlertText
import com.sameerasw.overcast.weather.alerts.AlertTiming
import com.sameerasw.overcast.weather.model.TsunamiBulletin
import com.sameerasw.overcast.weather.model.WeatherAlert

private const val BULLET = "•"
private val BULLET_START = Regex("\\s*$BULLET\\s*")
private val CHIP_CORNER = 22.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlertsSection(alerts: List<WeatherAlert>, palette: WeatherPalette, modifier: Modifier = Modifier) {
    if (alerts.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        alerts.sortedByDescending { it.level }.forEach { alert ->
            key(alert.id) { AlertChip(alert, palette) }
        }
    }
}

@Composable
private fun AlertChip(alert: WeatherAlert, palette: WeatherPalette) {
    val context = LocalContext.current
    val view = LocalView.current
    val host = LocalForecastSheetHost.current ?: return
    val target = ForecastSheetTarget.Alert(alert)
    Box(Modifier.rainSurface("alert:${alert.id}", corner = CHIP_CORNER)) {
        MorphSource(host, target.key, target.shape, { it?.key == target.key }) { morph ->
            Surface(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    host.open(target)
                },
                color = Color(alert.level.color).copy(alpha = 0.24f).compositeOver(palette.card),
                shape = target.shape,
                modifier = morph,
            ) {
                Row(
                    Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AlertBadge(alert, 28.dp)
                    Text(
                        alert.event,
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .sheetSharedText("alert_title_${alert.id}"),
                    )
                    AlertTiming.label(context, alert)?.let {
                        Text(
                            it,
                            color = palette.onBaseMuted,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.sheetSharedText("alert_time_${alert.id}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertBadge(alert: WeatherAlert, size: Dp) {
    Box(
        Modifier
            .size(size)
            .sheetSharedBounds("alert_icon_${alert.id}")
            .background(Color(alert.level.color), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(alert.kind.iconRes),
            contentDescription = null,
            tint = Color(alert.level.onColor),
            modifier = Modifier.fillMaxSize(0.64f),
        )
    }
}

@Composable
internal fun AlertSheetContent(alert: WeatherAlert, palette: WeatherPalette) {
    val points = alert.quake
    if (points == null) {
        AlertDetails(alert, palette)
        return
    }
    val configuration = LocalConfiguration.current
    val color = Color(alert.level.color)
    if (configuration.screenWidthDp > configuration.screenHeightDp) {
        val height = minOf(configuration.screenHeightDp.dp * 0.65f, 320.dp)
        Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuakeGlobe(points, color, Modifier.weight(1f).height(height))
            Box(Modifier.weight(1f)) { AlertDetails(alert, palette) }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuakeGlobe(points, color, Modifier.fillMaxWidth().height(240.dp))
            AlertDetails(alert, palette)
        }
    }
}

@Composable
private fun AlertDetails(alert: WeatherAlert, palette: WeatherPalette) {
    val context = LocalContext.current
    val details = remember(alert.description) {
        alert.description.replace(BULLET_START, "\n$BULLET ").lines().map { it.trim() }.filter { it.isNotEmpty() }
    }
    Column(
        Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AlertBadge(alert, 44.dp)
            Text(
                alert.event,
                color = palette.onBase,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .weight(1f)
                    .sheetSharedText("alert_title_${alert.id}"),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AlertText.severity(alert.severity)?.let { severity ->
                Surface(color = Color(alert.level.color), contentColor = Color(alert.level.onColor), shape = CircleShape) {
                    Text(
                        stringResource(severity),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            AlertTiming.label(context, alert)?.let {
                Text(
                    it,
                    color = palette.onBase,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.sheetSharedText("alert_time_${alert.id}"),
                )
            }
        }
        alert.tsunami?.let { TsunamiBulletinCard(it, palette) }
        if (alert.quake != null) TsunamiNotice(palette)
        if (alert.headline != alert.event) {
            Text(alert.headline, color = palette.onBase, style = MaterialTheme.typography.titleMedium)
        }
        if (details.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                details.forEach { line ->
                    val style = MaterialTheme.typography.bodyMedium
                    Text(
                        line,
                        color = palette.onBaseMuted,
                        style = if (line.startsWith(BULLET)) style.copy(textIndent = TextIndent(restLine = 10.sp)) else style,
                    )
                }
            }
        }
        alert.source?.let {
            Text(it, color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
        }
        alert.linked?.forEach { LinkedAlert(it, palette) }
        if (alert.occurredMillis != null) DismissButton(alert, palette)
    }
}

@Composable
private fun LinkedAlert(alert: WeatherAlert, palette: WeatherPalette) {
    val context = LocalContext.current
    Surface(color = palette.onBase.copy(alpha = 0.08f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(alert.event, color = palette.onBase, style = MaterialTheme.typography.titleSmall)
            AlertTiming.label(context, alert)?.let { Text(it, color = palette.onBase, style = MaterialTheme.typography.labelMedium) }
            if (alert.headline != alert.event) Text(alert.headline, color = palette.onBase, style = MaterialTheme.typography.bodyMedium)
            if (alert.description.isNotBlank()) Text(alert.description, color = palette.onBaseMuted, style = MaterialTheme.typography.bodyMedium)
            alert.source?.let { Text(it, color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
private fun DismissButton(alert: WeatherAlert, palette: WeatherPalette) {
    val context = LocalContext.current
    val view = LocalView.current
    val host = LocalForecastSheetHost.current
    OutlinedButton(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            SettingsRepository(context).hideAlert(alert.id, alert.expiresMillis ?: Long.MAX_VALUE)
            WeatherNotifications.cancelEarthquake(context, alert.id)
            host?.close()
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.alert_dismiss), color = palette.onBase)
    }
}

@Composable
private fun TsunamiNotice(palette: WeatherPalette) {
    Surface(color = palette.onBase.copy(alpha = 0.08f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(painterResource(R.drawable.rounded_warning_24), contentDescription = null, tint = palette.onBase)
            Text(stringResource(R.string.earthquake_tsunami_notice), color = palette.onBase, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun TsunamiBulletinCard(bulletin: TsunamiBulletin, palette: WeatherPalette) {
    Surface(color = palette.onBase.copy(alpha = 0.08f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.earthquake_tsunami_bulletin), color = palette.onBase, style = MaterialTheme.typography.titleSmall)
            Text(bulletin.evaluation, color = palette.onBase, style = MaterialTheme.typography.bodyMedium)
            Text(bulletin.issued, color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
        }
    }
}
