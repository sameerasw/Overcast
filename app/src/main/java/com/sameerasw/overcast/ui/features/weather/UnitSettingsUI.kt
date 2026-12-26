/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: UnitSettingsUI.kt
 * Description: Settings page for measurement units.
 */

package com.sameerasw.overcast.ui.features.weather

import com.sameerasw.overcast.weather.WeatherFormat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenuItem
import com.sameerasw.overcast.ui.core.cards.ConfigPickerItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.weather.DistanceUnit
import com.sameerasw.overcast.weather.PrecipitationUnit
import com.sameerasw.overcast.weather.PressureUnit
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.WindSpeedUnit

@Composable
internal fun UnitSettingsUI() {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        UnitPickerItem(
            title = R.string.weather_units_temperature,
            options = TemperatureUnit.entries,
            iconRes = R.drawable.rounded_thermostat_24,
            id = { it.id },
            symbol = { WeatherFormat.unit(context, it.symbol) },
            system = WeatherUnits.systemTemperature(),
            stored = settings.getWeatherUnits(),
            onSelected = settings::setWeatherUnits,
        )
        UnitPickerItem(
            title = R.string.weather_units_wind,
            options = WindSpeedUnit.entries,
            iconRes = R.drawable.rounded_air_24,
            id = { it.id },
            symbol = { WeatherFormat.unit(context, it.symbol) },
            system = WeatherUnits.systemWind(),
            stored = settings.getWindUnit(),
            onSelected = settings::setWindUnit,
        )
        UnitPickerItem(
            title = R.string.weather_units_pressure,
            options = PressureUnit.entries,
            iconRes = R.drawable.rounded_compress_24,
            id = { it.id },
            symbol = { WeatherFormat.unit(context, it.symbol) },
            system = WeatherUnits.systemPressure(),
            stored = settings.getPressureUnit(),
            onSelected = settings::setPressureUnit,
        )
        UnitPickerItem(
            title = R.string.weather_units_distance,
            options = DistanceUnit.entries,
            iconRes = R.drawable.rounded_visibility_24,
            id = { it.id },
            symbol = { WeatherFormat.unit(context, it.symbol) },
            system = WeatherUnits.systemDistance(),
            stored = settings.getDistanceUnit(),
            onSelected = settings::setDistanceUnit,
        )
        UnitPickerItem(
            title = R.string.weather_units_precipitation,
            options = PrecipitationUnit.entries,
            iconRes = R.drawable.rounded_water_drop_24,
            id = { it.id },
            symbol = { WeatherFormat.unit(context, it.symbol) },
            system = WeatherUnits.systemPrecipitation(),
            stored = settings.getPrecipitationUnit(),
            onSelected = settings::setPrecipitationUnit,
        )
    }
}

@Composable
private fun <T> UnitPickerItem(
    title: Int,
    options: List<T>,
    iconRes: Int,
    id: (T) -> String,
    symbol: (T) -> String,
    system: T,
    stored: String,
    onSelected: (String) -> Unit,
) {
    var selected by remember { mutableStateOf(stored) }
    val systemLabel = stringResource(R.string.weather_units_system)
    val current = options.firstOrNull { id(it) == selected }
    ConfigPickerItem(
        title = stringResource(title),
        selectedValue = current?.let(symbol) ?: "$systemLabel (${symbol(system)})",
        iconRes = iconRes,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SegmentedDropdownMenuItem(
            text = { Text("$systemLabel (${symbol(system)})") },
            onClick = {
                selected = SettingsRepository.WEATHER_UNITS_SYSTEM
                onSelected(SettingsRepository.WEATHER_UNITS_SYSTEM)
            },
        )
        options.forEach { option ->
            SegmentedDropdownMenuItem(
                text = { Text(symbol(option)) },
                onClick = {
                    selected = id(option)
                    onSelected(id(option))
                },
            )
        }
    }
}
