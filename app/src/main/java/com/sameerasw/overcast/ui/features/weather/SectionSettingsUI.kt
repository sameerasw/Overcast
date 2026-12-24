/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: SectionSettingsUI.kt
 * Description: Settings page for what the main screen shows.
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
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.utils.HapticUtil

@Composable
internal fun SectionSettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        MainSection.entries.forEach { section ->
            var visible by remember { mutableStateOf(settings.isMainSectionVisible(section)) }
            IconToggleItem(
                iconRes = section.iconRes,
                title = stringResource(section.titleRes),
                isChecked = visible,
                onCheckedChange = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    visible = it
                    settings.setMainSectionVisible(section, it)
                },
            )
        }
    }
}
