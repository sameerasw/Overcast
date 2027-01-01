/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: DisplaySettingsUI.kt
 * Description: Settings page for theme, weather icons and app behavior.
 */

package com.sameerasw.overcast.ui.features.weather

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenuItem
import com.sameerasw.overcast.ui.core.cards.ConfigPickerItem
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import com.sameerasw.overcast.ui.theme.SystemFontState
import com.sameerasw.overcast.utils.CompatibilityFeature
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.utils.SearchEngine
import com.sameerasw.overcast.weather.icons.WeatherIconPacks

private val COMPATIBILITY_OPTIONS = listOf(
    Triple(CompatibilityFeature.STILL_EFFECTS, R.drawable.rounded_rainy_24, R.string.compat_still_effects),
    Triple(CompatibilityFeature.NO_BLUR, R.drawable.rounded_blur_on_24, R.string.compat_no_blur),
    Triple(CompatibilityFeature.NO_GLASS, R.drawable.rounded_water_drop_24, R.string.compat_no_glass),
    Triple(CompatibilityFeature.NO_HEAT_HAZE, R.drawable.rounded_thermostat_24, R.string.compat_no_heat_haze),
    Triple(CompatibilityFeature.REDUCED_MOTION, R.drawable.rounded_animation_24, R.string.compat_reduced_motion),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DisplaySettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var compatibility by remember { mutableStateOf(settings.isCompatibilityMode()) }
    var showCompatibilityInfo by remember { mutableStateOf(false) }
    var showTabOrder by remember { mutableStateOf(false) }
    val tabOrder = rememberTabOrder()
    var effects by remember { mutableStateOf(settings.isWeatherEffectsEnabled()) }
    var themeMode by remember { mutableStateOf(settings.getThemeMode()) }
    var fullLight by remember { mutableStateOf(settings.isFullLightModeEnabled()) }
    var immersiveMode by remember { mutableStateOf(settings.isImmersiveModeEnabled()) }
    var searchEngine by remember { mutableStateOf(settings.getSearchEngine()) }
    var locationScene by remember { mutableStateOf(settings.isLocationSceneEnabled()) }
    var shapedDetails by remember { mutableStateOf(settings.isShapedDetailsEnabled()) }
    var locationAtTop by remember { mutableStateOf(settings.isLocationAtTopEnabled()) }
    var locationsExpanded by remember { mutableStateOf(settings.isLocationsExpandedByDefault()) }
    var weatherHaptics by remember { mutableStateOf(settings.isWeatherHapticsEnabled()) }
    var watchGlow by remember { mutableStateOf(settings.isWatchGlowEnabled()) }
    var watchAnimations by remember { mutableStateOf(settings.isWatchAnimationsEnabled()) }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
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
                    selectedItem = themeMode,
                    onItemSelected = {
                        themeMode = it
                        settings.setThemeMode(it)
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
        AnimatedVisibility(visible = themeMode != SettingsRepository.THEME_DARK) {
            IconToggleItem(
                iconRes = R.drawable.rounded_wb_sunny_24,
                title = stringResource(R.string.full_light_title),
                isChecked = fullLight,
                onCheckedChange = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    fullLight = it
                    settings.setFullLightModeEnabled(it)
                },
            )
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_format_size_24,
            title = stringResource(R.string.system_font_title),
            isChecked = SystemFontState.enabled,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                settings.setSystemFontEnabled(it)
            },
        )
    }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        var iconStyle by remember { mutableStateOf(WeatherIconPacks.resolve(context, settings.getWeatherIconStyle())) }
        Surface(color = MaterialTheme.colorScheme.surfaceBright, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
            WeatherIconStyleCarousel(
                selected = iconStyle,
                onSelected = {
                    iconStyle = it
                    settings.setWeatherIconStyle(it.id)
                },
            )
        }
    }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_rainy_24,
            title = stringResource(R.string.weather_effects_title),
            isChecked = effects,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                effects = it
                settings.setWeatherEffectsEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_vibration_24,
            title = stringResource(R.string.weather_haptics_title),
            isChecked = weatherHaptics,
            enabled = effects,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                weatherHaptics = it
                settings.setWeatherHapticsEnabled(it)
            },
        )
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

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_fullscreen_24,
            title = stringResource(R.string.immersive_mode_title),
            isChecked = immersiveMode,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                immersiveMode = it
                settings.setImmersiveModeEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_drag_handle_24,
            title = stringResource(R.string.reorder_tabs_title),
            showToggle = false,
            onClick = { showTabOrder = true },
        )
        ConfigPickerItem(
            title = stringResource(R.string.search_engine_title),
            selectedValue = searchEngine.label,
            iconRes = R.drawable.rounded_search_24,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SearchEngine.entries.forEach { option ->
                SegmentedDropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        searchEngine = option
                        settings.setSearchEngine(option)
                    },
                )
            }
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_speed_24,
            title = stringResource(R.string.compatibility_mode_title),
            onInfoClick = { showCompatibilityInfo = true },
            isChecked = compatibility,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                compatibility = it
                settings.setCompatibilityMode(it)
            },
        )
        AnimatedVisibility(visible = compatibility) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                COMPATIBILITY_OPTIONS.forEach { (feature, iconRes, titleRes) ->
                    var checked by remember { mutableStateOf(settings.isCompatibilityFeatureEnabled(feature)) }
                    IconToggleItem(
                        iconRes = iconRes,
                        title = stringResource(titleRes),
                        isChecked = checked,
                        onCheckedChange = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            checked = it
                            settings.setCompatibilityFeatureEnabled(feature, it)
                        },
                    )
                }
            }
        }
    }

    SectionTitle(R.string.settings_section_watch)
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_wb_sunny_24,
            title = stringResource(R.string.watch_glow_title),
            isChecked = watchGlow,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                watchGlow = it
                settings.setWatchGlowEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_rainy_24,
            title = stringResource(R.string.watch_animations_title),
            isChecked = watchAnimations,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                watchAnimations = it
                settings.setWatchAnimationsEnabled(it)
            },
        )
    }

    if (showCompatibilityInfo) {
        InfoSheet(R.string.compatibility_mode_title, R.string.compatibility_info, onDismiss = { showCompatibilityInfo = false })
    }
    if (showTabOrder) {
        val available = listOf(WeatherTab.HOME) + tabOrder.filter {
            when (it) {
                WeatherTab.HOME -> false
                WeatherTab.CONDITIONS -> shapedDetails && settings.isMainSectionVisible(MainSection.DETAILS)
                WeatherTab.ACTIVITIES -> settings.isMainSectionVisible(MainSection.ACTIVITIES)
                WeatherTab.SKY -> settings.isMainSectionVisible(MainSection.SUN) || settings.isMainSectionVisible(MainSection.SKY_EVENTS)
            }
        }
        TabOrderSheet(available, onDismissRequest = { showTabOrder = false })
    }
}
