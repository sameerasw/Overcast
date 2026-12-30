/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: WallpaperSettingsUI.kt
 * Description: Settings page for the live wallpaper.
 */

package com.sameerasw.overcast.ui.features.weather

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.wallpaper.OvercastWallpaperService
import com.sameerasw.overcast.weather.wallpaper.WallpaperClockStyle

@Composable
internal fun WallpaperSettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var clockOn by remember { mutableStateOf(settings.isWallpaperClockEnabled()) }
    var clockStyle by remember { mutableStateOf(WallpaperClockStyle.load(context, settings)) }
    var theme by remember { mutableStateOf(settings.getWallpaperTheme()) }
    WallpaperPreview(clockStyle.takeIf { clockOn }, theme)
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_landscape_24,
            title = stringResource(R.string.wallpaper_apply),
            showToggle = false,
            onClick = {
                HapticUtil.performVirtualKeyHaptic(view)
                val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, OvercastWallpaperService::class.java))
                runCatching { context.startActivity(preview) }
                    .onFailure { runCatching { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } }
            },
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceBright,
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Text(
                    stringResource(R.string.theme_title),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
                SegmentedPicker(
                    items = listOf(SettingsRepository.THEME_SYSTEM, SettingsRepository.THEME_LIGHT, SettingsRepository.THEME_DARK),
                    selectedItem = theme,
                    onItemSelected = {
                        theme = it
                        settings.setWallpaperTheme(it)
                    },
                    labelProvider = {
                        context.getString(
                            when (it) {
                                SettingsRepository.THEME_LIGHT -> R.string.theme_light
                                SettingsRepository.THEME_DARK -> R.string.theme_dark
                                else -> R.string.theme_system
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        var wallpaperEffects by remember { mutableStateOf(settings.isWallpaperEffectsEnabled()) }
        IconToggleItem(
            iconRes = R.drawable.rounded_rainy_24,
            title = stringResource(R.string.wallpaper_effects),
            isChecked = wallpaperEffects,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                wallpaperEffects = it
                settings.setWallpaperEffectsEnabled(it)
            },
        )
        var wallpaperSmooth by remember { mutableStateOf(settings.isWallpaperSmoothEnabled()) }
        IconToggleItem(
            iconRes = R.drawable.rounded_speed_24,
            title = stringResource(R.string.wallpaper_smooth),
            isChecked = wallpaperSmooth,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                wallpaperSmooth = it
                settings.setWallpaperSmoothEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_schedule_24,
            title = stringResource(R.string.widget_config_section_clock),
            isChecked = clockOn,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                clockOn = it
                settings.setWallpaperClockEnabled(it)
            },
        )
    }
    if (clockOn) WallpaperClockControls(clockStyle, settings) { clockStyle = it }
}
