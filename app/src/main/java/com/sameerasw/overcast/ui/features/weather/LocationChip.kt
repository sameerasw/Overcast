package com.sameerasw.overcast.ui.features.weather

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlin.math.roundToInt

private val CHIP_BLUR = 24.dp
private const val CHIP_TINT_ALPHA = 0.14f

@Composable
internal fun rememberLocationAtTop(): Boolean {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var enabled by remember { mutableStateOf(settings.isLocationAtTopEnabled()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> enabled = settings.isLocationAtTopEnabled() }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return enabled
}

@Composable
internal fun placeName(snapshot: WeatherSnapshot): String =
    listOf(DemoMode.name(snapshot.locationName), DemoMode.region(snapshot.region)).filter { it.isNotBlank() }.joinToString(", ")
        .ifBlank { stringResource(R.string.weather_choose_location) }

@Composable
internal fun LocationChip(
    snapshot: WeatherSnapshot,
    palette: WeatherPalette,
    backdrop: GraphicsLayer,
    origin: () -> Offset,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    val blurred = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !CompatibilityMode.noBlur
    Row(
        modifier
            .onGloballyPositioned { position = it.positionInRoot() }
            .clip(CircleShape)
            .drawBehind {
                if (canBlur) {
                    val radius = CHIP_BLUR.toPx()
                    val offset = position - origin()
                    blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                    blurred.record(size = IntSize(size.width.roundToInt(), size.height.roundToInt())) {
                        translate(-offset.x, -offset.y) { drawLayer(backdrop) }
                    }
                    drawLayer(blurred)
                }
                drawRect(Color.White.copy(alpha = if (palette.isLight) 0.55f else CHIP_TINT_ALPHA))
            }
            .clickable {
                HapticUtil.performVirtualKeyHaptic(view)
                onClick()
            }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(R.drawable.rounded_location_on_24), null, tint = palette.accent, modifier = Modifier.size(22.dp))
        Text(placeName(snapshot), color = palette.onBase, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
    }
}
