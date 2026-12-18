package com.sameerasw.overcast.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.sameerasw.overcast.data.repository.SettingsRepository

@Composable
fun isAppInDarkTheme(): Boolean {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var mode by remember { mutableStateOf(settings.getThemeMode()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> mode = settings.getThemeMode() }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return when (mode) {
        SettingsRepository.THEME_LIGHT -> false
        SettingsRepository.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
}

@Composable
fun isFullLightMode(): Boolean {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var enabled by remember { mutableStateOf(settings.isFullLightModeEnabled()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> enabled = settings.isFullLightModeEnabled() }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return enabled
}

@Composable
fun SystemBarsAppearance(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = view.context.activity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
