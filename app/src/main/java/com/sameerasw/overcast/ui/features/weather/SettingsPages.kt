/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: SettingsPages.kt
 * Description: The settings categories and the screen that shows one of them.
 */

package com.sameerasw.overcast.ui.features.weather

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.SettingsScaffold
import com.sameerasw.overcast.ui.core.cards.FeatureCard
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer

enum class SettingsPage(@StringRes val titleRes: Int, @DrawableRes val iconRes: Int) {
    LOCATION(R.string.settings_page_location, R.drawable.rounded_location_on_24),
    UNITS(R.string.weather_section_units, R.drawable.rounded_straighten_24),
    DISPLAY(R.string.settings_page_display, R.drawable.rounded_tune_24),
    SECTIONS(R.string.what_to_show_title, R.drawable.rounded_visibility_24),
    NOTIFICATIONS(R.string.settings_page_notifications, R.drawable.rounded_notifications_24),
    WALLPAPER(R.string.wallpaper_set, R.drawable.rounded_landscape_24),
    SCREENSAVER(R.string.weather_section_screensaver, R.drawable.rounded_tv_24),
    AI(R.string.settings_page_ai, R.drawable.rounded_auto_awesome_24),
    DEVELOPER(R.string.developer_options_title, R.drawable.rounded_code_24),
}

// Spreads the pages over the pastel palette so neighbours never look alike.
private const val COLOR_STEP = 7

@Composable
fun SettingsPageList(developerMode: Boolean, onOpenPage: (SettingsPage) -> Unit, modifier: Modifier = Modifier) {
    RoundedCardContainer(modifier = modifier) {
        SettingsPage.entries.filter { it != SettingsPage.DEVELOPER || developerMode }.forEach { page ->
            FeatureCard(
                title = stringResource(page.titleRes),
                iconRes = page.iconRes,
                onClick = { onOpenPage(page) },
                colorKey = page.ordinal * COLOR_STEP,
            )
        }
    }
}

@Composable
fun SettingsPageScreen(page: SettingsPage, onBack: () -> Unit) {
    val scrollState = rememberScrollState()
    SettingsScaffold(title = page.titleRes, onBack = onBack, scrollState = scrollState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (page) {
                SettingsPage.LOCATION -> LocationSettingsUI()
                SettingsPage.UNITS -> UnitSettingsUI()
                SettingsPage.DISPLAY -> DisplaySettingsUI()
                SettingsPage.SECTIONS -> SectionSettingsUI()
                SettingsPage.NOTIFICATIONS -> NotificationSettingsUI()
                SettingsPage.WALLPAPER -> WallpaperSettingsUI()
                SettingsPage.SCREENSAVER -> ScreensaverSettingsUI()
                SettingsPage.AI -> AiSettingsUI()
                SettingsPage.DEVELOPER -> WeatherExperimentsUI()
            }
        }
    }
}
