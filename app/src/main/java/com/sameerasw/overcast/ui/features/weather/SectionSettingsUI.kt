/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: SectionSettingsUI.kt
 * Description: Settings page for what the main screen shows.
 */

package com.sameerasw.overcast.ui.features.weather

import androidx.compose.animation.AnimatedVisibility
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
internal fun SectionSettingsUI(onOpenSceneGlobe: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var locationScene by remember { mutableStateOf(settings.isLocationSceneEnabled()) }
    var shapedDetails by remember { mutableStateOf(settings.isShapedDetailsEnabled()) }
    var locationAtTop by remember { mutableStateOf(settings.isLocationAtTopEnabled()) }
    var locationsExpanded by remember { mutableStateOf(settings.isLocationsExpandedByDefault()) }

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

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_landscape_24,
            title = stringResource(R.string.location_visualization_title),
            isChecked = locationScene,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                locationScene = it
                settings.setLocationSceneEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_globe_24,
            title = stringResource(R.string.scene_globe_title),
            showToggle = false,
            onClick = onOpenSceneGlobe,
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_location_on_24,
            title = stringResource(R.string.location_at_top_title),
            isChecked = locationAtTop,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                locationAtTop = it
                settings.setLocationAtTopEnabled(it)
            },
        )
        AnimatedVisibility(visible = !locationAtTop) {
            IconToggleItem(
                iconRes = R.drawable.rounded_location_city_24,
                title = stringResource(R.string.locations_expanded_title),
                isChecked = locationsExpanded,
                onCheckedChange = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    locationsExpanded = it
                    settings.setLocationsExpandedByDefault(it)
                },
            )
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_tune_24,
            title = stringResource(R.string.shaped_details_title),
            isChecked = shapedDetails,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                shapedDetails = it
                settings.setShapedDetailsEnabled(it)
            },
        )
    }
}
