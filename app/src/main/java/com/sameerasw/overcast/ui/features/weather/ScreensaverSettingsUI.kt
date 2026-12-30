/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: ScreensaverSettingsUI.kt
 * Description: Settings page for the screensaver.
 */

package com.sameerasw.overcast.ui.features.weather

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

@Composable
internal fun ScreensaverSettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var ambientForecast by remember { mutableStateOf(settings.isAmbientForecastEnabled()) }
    var ambientTimeline by remember { mutableStateOf(settings.isAmbientTimelineEnabled()) }
    var screensaverAutoAnimate by remember { mutableStateOf(settings.isScreensaverAutoAnimateEnabled()) }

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
