package com.sameerasw.overcast.ui.features.weather

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.sameerasw.overcast.data.repository.SettingsRepository

@Composable
internal fun rememberHiddenAlertIds(): Set<String> {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var hidden by remember { mutableStateOf(settings.hiddenAlertIds()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            hidden = settings.hiddenAlertIds()
        }
        settings.registerChangeListener(listener)
        hidden = settings.hiddenAlertIds()
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return hidden
}
