package com.sameerasw.overcast.ui.features.weather

import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import kotlinx.coroutines.delay

private const val NUDGE_DELAY_MS = 700L
private const val NUDGE_PAUSE_MS = 2500L
private const val NUDGE_HOPS = 2

@Composable
internal fun rememberDrawerHintPending(): Boolean {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var pending by remember { mutableStateOf(settings.isDrawerHintPending()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            pending = settings.isDrawerHintPending()
        }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return pending
}

@Composable
internal fun rememberDrawerNudge(active: Boolean, distancePx: Float): Animatable<Float, *> {
    val nudge = remember { Animatable(0f) }
    LaunchedEffect(active, distancePx) {
        if (!active) {
            nudge.animateTo(0f)
            return@LaunchedEffect
        }
        delay(NUDGE_DELAY_MS)
        while (true) {
            repeat(NUDGE_HOPS) {
                nudge.animateTo(distancePx, tween(220, easing = FastOutSlowInEasing))
                nudge.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            }
            delay(NUDGE_PAUSE_MS)
        }
    }
    return nudge
}

@Composable
internal fun DrawerHintPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.drawer_swipe_hint), style = MaterialTheme.typography.labelLarge)
            Icon(painterResource(R.drawable.rounded_arrow_forward_24), contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}
