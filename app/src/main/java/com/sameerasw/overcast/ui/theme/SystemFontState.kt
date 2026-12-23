package com.sameerasw.overcast.ui.theme

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import com.sameerasw.overcast.data.repository.SettingsRepository

object SystemFontState {
    var enabled by mutableStateOf(false)
        private set

    // Preferences only keep a weak reference to their listeners.
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun initialize(context: Context) {
        if (listener != null) return
        val settings = SettingsRepository(context)
        enabled = settings.isSystemFontEnabled()
        listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> enabled = settings.isSystemFontEnabled() }
            .also(settings::registerChangeListener)
    }
}

val AppFontFamily: FontFamily
    get() = if (SystemFontState.enabled) FontFamily.Default else GoogleSansFlexRounded

internal fun systemTypeface(weight: Int): Typeface = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> Typeface.create(Typeface.DEFAULT, weight.coerceIn(1, 1000), false)
    weight < 300 -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
    weight < 400 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
    weight < 600 -> Typeface.DEFAULT
    else -> Typeface.DEFAULT_BOLD
}
