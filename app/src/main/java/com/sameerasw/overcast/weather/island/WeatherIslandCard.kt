package com.sameerasw.overcast.weather.island

import com.sameerasw.overcast.weather.localizedConditionText
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sameerasw.island.sdk.HostInfo
import com.sameerasw.island.sdk.compose.islandSnapshot
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.ui.theme.AppFontFamily
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.localized

private val large get() = TextStyle(color = Color.White, fontWeight = FontWeight.SemiBold, fontFamily = AppFontFamily)
private val small get() = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, fontFamily = AppFontFamily)

@Composable
fun WeatherIslandCard(host: HostInfo?, square: Boolean, onSnapshot: (Bitmap) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val weather by WeatherIslandState.weather.collectAsState()
    val current = weather ?: return
    val snapshot = current.snapshot ?: return
    val accent = Color(host?.accent ?: 0xFFFFFFFF.toInt())
    val temperature = WeatherFormat.temperature(snapshot.tempC, current.units.temperature)
    val condition = WeatherIslandPayload.severeAlert(snapshot)?.event ?: localizedConditionText(context, snapshot)
    val rain = snapshot.chanceOfRain

    val icon: @Composable (Modifier) -> Unit = { modifier ->
        WeatherIcon(snapshot.condition, snapshot.isDay, accent, modifier, current.style)
    }
    val rainChance: @Composable () -> Unit = {
        if (rain != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.rounded_rainy_24), null, Modifier.size(16.dp), tint = accent)
                Spacer(Modifier.width(4.dp))
                Text("$rain%".localized(), style = small)
            }
        }
    }

    if (square) {
        Box(Modifier.fillMaxSize().islandSnapshot(onSnapshot = onSnapshot).padding(12.dp)) {
            icon(Modifier.align(Alignment.TopEnd).fillMaxHeight(0.66f).aspectRatio(1f))
            Column(Modifier.align(Alignment.BottomStart).padding(end = if (rain != null) 52.dp else 0.dp)) {
                Text(temperature, style = large.copy(fontSize = 40.sp), maxLines = 1)
                Text(condition, style = small.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.align(Alignment.BottomEnd)) { rainChance() }
        }
    } else {
        Row(
            Modifier.fillMaxSize().islandSnapshot(onSnapshot = onSnapshot).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon(Modifier.size(36.dp))
            Spacer(Modifier.width(12.dp))
            Text(temperature, style = large.copy(fontSize = 28.sp), maxLines = 1)
            Spacer(Modifier.width(12.dp))
            Text(condition, style = small.copy(color = Color.White, fontSize = 14.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            rainChance()
        }
    }
}
