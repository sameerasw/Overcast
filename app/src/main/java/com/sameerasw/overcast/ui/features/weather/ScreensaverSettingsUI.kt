/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: ScreensaverSettingsUI.kt
 * Description: Settings page for the live wallpaper and the screensaver.
 */

package com.sameerasw.overcast.ui.features.weather

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.wallpaper.OvercastWallpaperService
import com.sameerasw.overcast.weather.wallpaper.WallpaperClockStyle

@Composable
internal fun ScreensaverSettingsUI(scrollState: ScrollState) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var ambientForecast by remember { mutableStateOf(settings.isAmbientForecastEnabled()) }
    var ambientTimeline by remember { mutableStateOf(settings.isAmbientTimelineEnabled()) }
    var screensaverAutoAnimate by remember { mutableStateOf(settings.isScreensaverAutoAnimateEnabled()) }

    var clockOn by remember { mutableStateOf(settings.isWallpaperClockEnabled()) }
    var clockStyle by remember { mutableStateOf(WallpaperClockStyle.load(context, settings)) }
    WallpaperSection(scrollState, preview = { WallpaperPreview(clockStyle.takeIf { clockOn }) }) {
        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
            IconToggleItem(
                iconRes = R.drawable.rounded_landscape_24,
                title = stringResource(R.string.wallpaper_set),
                showToggle = false,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, OvercastWallpaperService::class.java))
                    runCatching { context.startActivity(preview) }
                        .onFailure { runCatching { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } }
                },
            )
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

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_dashboard_24,
            title = stringResource(R.string.screensaver_show_forecast),
            isChecked = ambientForecast,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                ambientForecast = it
                settings.setAmbientForecastEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_schedule_24,
            title = stringResource(R.string.timeline_mode),
            isChecked = ambientTimeline,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                ambientTimeline = it
                settings.setAmbientTimelineEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_schedule_24,
            title = stringResource(R.string.screensaver_auto_animate),
            isChecked = screensaverAutoAnimate,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                screensaverAutoAnimate = it
                settings.setScreensaverAutoAnimateEnabled(it)
            },
        )
    }
}
