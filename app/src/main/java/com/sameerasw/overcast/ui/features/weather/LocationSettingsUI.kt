/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: LocationSettingsUI.kt
 * Description: Settings page for the location, the weather, air quality and radar sources.
 */

package com.sameerasw.overcast.ui.features.weather

import android.Manifest
import android.content.Context
import android.view.ViewTreeObserver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenuItem
import com.sameerasw.overcast.ui.core.cards.ConfigPickerItem
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.aqi.AqiProviders
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.localizedWeatherErrorDetail
import com.sameerasw.overcast.weather.location.DeviceLocationSource
import com.sameerasw.overcast.weather.model.WeatherError
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.provider.OpenMeteoModels
import com.sameerasw.overcast.weather.provider.WeatherProviders
import com.sameerasw.overcast.weather.radar.RadarException
import com.sameerasw.overcast.weather.radar.RadarProviders
import com.sameerasw.overcast.weather.radar.RadarRepository
import com.sameerasw.overcast.weather.radar.RadarStatus
import com.sameerasw.overcast.weather.share.WeatherSharing
import com.sameerasw.overcast.weather.work.WeatherScheduler
import kotlinx.coroutines.launch

private val REFRESH_OPTIONS = listOf(30, 60, 120, 180, 360)
private val EMPTY_LOGIN = "" to ""

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LocationSettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings = remember { SettingsRepository(context) }
    var providerId by remember { mutableStateOf(WeatherProviders.resolve(settings.getWeatherProvider(), settings.getWeatherApiKey("weatherapi")).id) }
    val provider = WeatherProviders.byId(providerId)
    val weatherState by WeatherRepository.state.collectAsState()
    var showLocations by remember { mutableStateOf(false) }
    var showPreciseInfo by remember { mutableStateOf(false) }
    var refreshMinutes by remember { mutableIntStateOf(settings.getWeatherRefreshMinutes()) }
    var savedKey by remember { mutableStateOf(settings.getWeatherApiKey(providerId).orEmpty()) }
    var keyInput by remember { mutableStateOf(savedKey) }
    var keyVisible by remember { mutableStateOf(false) }
    var savedLogin by remember { mutableStateOf(settings.getWeatherLogin(providerId) ?: EMPTY_LOGIN) }
    var emailInput by remember { mutableStateOf(savedLogin.first) }
    var passwordInput by remember { mutableStateOf(savedLogin.second) }

    fun refreshNow() {
        scope.launch { WeatherRepository.refresh(context, force = true) }
    }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        var locationTick by remember { mutableIntStateOf(0) }
        val locationLabel = remember(locationTick) {
            settings.getWeatherManualLocation()?.third?.takeIf { settings.getWeatherLocationMode() == "manual" }?.let { DemoMode.name(it) }
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_location_on_24,
            title = stringResource(R.string.weather_choose_location),
            showToggle = false,
            onClick = { showLocations = true },
            trailingContent = {
                Text(
                    text = locationLabel ?: stringResource(R.string.weather_location_device),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
        )
        var precise by remember { mutableStateOf(DeviceLocationSource.hasPrecisePermission(context)) }
        var askedPrecise by remember { mutableStateOf(false) }
        DisposableEffect(view) {
            val listener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                if (focused) precise = DeviceLocationSource.hasPrecisePermission(context)
            }
            view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
            onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
        }
        val preciseLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
            precise = granted
            if (granted) refreshNow()
            if (!granted && askedPrecise) openAppSettings(context)
            askedPrecise = true
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_my_location_24,
            title = stringResource(R.string.precise_location_title),
            showToggle = false,
            onInfoClick = { showPreciseInfo = true },
            onClick = {
                HapticUtil.performVirtualKeyHaptic(view)
                if (precise) {
                    openAppSettings(context)
                } else {
                    preciseLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            },
            trailingContent = {
                Text(
                    text = stringResource(if (precise) R.string.precise_location_on else R.string.precise_location_off),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
        )
        if (showLocations) {
            LocationPickerSheet(
                scope = scope,
                onDismissRequest = {
                    showLocations = false
                    locationTick++
                },
            )
        }
    }

    SectionTitle(R.string.weather_section_source)
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        var pickerLocation by remember { mutableStateOf<WeatherLocation?>(null) }
        ProviderPickerItem(
            title = stringResource(R.string.weather_provider_title),
            iconRes = R.drawable.rounded_cloud_24,
            options = WeatherProviders.all.map { option ->
                ProviderOption(
                    id = option.id,
                    name = option.displayName,
                    description = stringResource(option.descriptionRes),
                    facts = listOfNotNull(
                        apiKeyFact(option.requiresApiKey),
                        ProviderFact(
                            if (option.coverageRes == R.string.provider_worldwide) R.drawable.rounded_globe_24 else R.drawable.rounded_location_on_24,
                            stringResource(option.coverageRes),
                        ),
                        if (option.hasDailyForecast) {
                            ProviderFact(R.drawable.rounded_partly_cloudy_day_24, stringResource(R.string.provider_daily_forecast))
                        } else {
                            ProviderFact(R.drawable.rounded_schedule_24, stringResource(R.string.provider_hours_only))
                        },
                        if (option.hasAlerts) ProviderFact(R.drawable.rounded_notifications_24, stringResource(R.string.provider_alerts)) else null,
                    ),
                    available = pickerLocation?.let { option.covers(it) } ?: true,
                )
            },
            selectedId = providerId,
            onOpen = {
                scope.launch {
                    pickerLocation = if (settings.getWeatherLocationMode() == "manual") {
                        settings.getWeatherManualLocation()?.let { (latitude, longitude, name) -> WeatherLocation(latitude, longitude, name) }
                    } else {
                        DeviceLocationSource.current(context)
                    }
                }
            },
            onSelected = { id ->
                settings.setWeatherProvider(id)
                WeatherScheduler.schedule(context, settings.getWeatherRefreshMinutes())
                providerId = id
                savedKey = settings.getWeatherApiKey(id).orEmpty()
                keyInput = savedKey
                savedLogin = settings.getWeatherLogin(id) ?: EMPTY_LOGIN
                emailInput = savedLogin.first
                passwordInput = savedLogin.second
                scope.launch {
                    WeatherRepository.clear(context)
                    WeatherRepository.refresh(context, force = true)
                }
            },
        )
        if (provider.id == "openmeteo") {
            var modelId by remember { mutableStateOf(settings.getWeatherOpenMeteoModel()) }
            ConfigPickerItem(
                title = stringResource(R.string.weather_model_title),
                selectedValue = if (modelId == null) context.getString(R.string.weather_model_auto) else OpenMeteoModels.label(modelId),
                iconRes = R.drawable.rounded_model_training_24,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OpenMeteoModels.all.forEach { option ->
                    SegmentedDropdownMenuItem(
                        text = { Text(if (option.id == null) context.getString(R.string.weather_model_auto) else option.label) },
                        onClick = {
                            if (option.id != modelId) {
                                settings.setWeatherOpenMeteoModel(option.id)
                                modelId = option.id
                                scope.launch {
                                    WeatherRepository.clear(context)
                                    WeatherRepository.refresh(context, force = true)
                                }
                            }
                        },
                    )
                }
            }
        }
        if (provider.requiresApiKey) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceBright,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (provider.requiresLogin) {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it.trim() },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.weather_login_email)) },
                            leadingIcon = { Icon(painterResource(R.drawable.rounded_mail_24), contentDescription = null) },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Next,
                            ),
                            shape = RoundedCornerShape(16.dp),
                        )
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.weather_login_password)) },
                            leadingIcon = { Icon(painterResource(R.drawable.rounded_key_24), contentDescription = null) },
                            visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Next,
                            ),
                            shape = RoundedCornerShape(16.dp),
                        )
                    }
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it.trim() },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.weather_api_key_title)) },
                        leadingIcon = { Icon(painterResource(R.drawable.rounded_key_24), contentDescription = null) },
                        trailingIcon = {
                            Row {
                                IconButton(onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    clipboardText(context)?.let { keyInput = it.trim() }
                                }) {
                                    Icon(painterResource(R.drawable.rounded_content_paste_24), contentDescription = stringResource(R.string.shorten_paste_button))
                                }
                                IconButton(onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    keyVisible = !keyVisible
                                }) {
                                    Icon(
                                        painterResource(if (keyVisible) R.drawable.rounded_visibility_off_24 else R.drawable.rounded_visibility_24),
                                        contentDescription = null,
                                    )
                                }
                            }
                        },
                        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        provider.signupUrl?.let { url ->
                            TextButton(onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                openUrl(context, url)
                            }) {
                                Text(stringResource(R.string.weather_get_api_key))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                if (provider.requiresLogin) {
                                    settings.setWeatherLogin(providerId, emailInput, passwordInput)
                                    savedLogin = emailInput to passwordInput
                                }
                                settings.setWeatherApiKey(providerId, keyInput)
                                savedKey = keyInput
                                refreshNow()
                            },
                            enabled = if (provider.requiresLogin) {
                                val fields = listOf(emailInput, passwordInput, keyInput)
                                fields != listOf(savedLogin.first, savedLogin.second, savedKey) && fields.map { it.isEmpty() }.distinct().size == 1
                            } else {
                                keyInput != savedKey
                            },
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                }
            }
        }
        var fillGaps by remember { mutableStateOf(settings.isFillGapsEnabled()) }
        IconToggleItem(
            iconRes = R.drawable.rounded_task_alt_24,
            title = stringResource(R.string.weather_fill_gaps_title),
            isChecked = fillGaps,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                fillGaps = checked
                settings.setFillGapsEnabled(checked)
                scope.launch {
                    WeatherRepository.clear(context)
                    WeatherRepository.refresh(context, force = true)
                }
            },
        )
        var earthquakeAlerts by remember { mutableStateOf(settings.isEarthquakeAlertsEnabled()) }
        IconToggleItem(
            iconRes = R.drawable.rounded_radar_24,
            title = stringResource(R.string.earthquake_alerts_title),
            isChecked = earthquakeAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                earthquakeAlerts = checked
                settings.setEarthquakeAlertsEnabled(checked)
                scope.launch { WeatherRepository.refreshEarthquakes(context.applicationContext) }
            },
        )
        var aqiProviderId by remember { mutableStateOf(AqiProviders.resolve(settings.getAqiProvider())) }
        val offLabel = stringResource(R.string.widget_forecast_off)
        ProviderPickerItem(
            title = stringResource(R.string.aqi_provider_title),
            iconRes = R.drawable.rounded_air_24,
            options = AqiProviders.all.map { (id, name) ->
                if (id == AqiProviders.OFF_ID) {
                    ProviderOption(id, offLabel)
                } else {
                    ProviderOption(
                        id = id,
                        name = name.orEmpty(),
                        description = stringResource(R.string.aqi_about_openmeteo),
                        facts = listOf(apiKeyFact(false), ProviderFact(R.drawable.rounded_globe_24, stringResource(R.string.provider_worldwide))),
                    )
                }
            },
            selectedId = aqiProviderId,
            onSelected = { id ->
                aqiProviderId = id
                settings.setAqiProvider(id)
            },
        )
        var radarProviderId by remember { mutableStateOf(RadarProviders.resolve(settings.getRadarProvider())) }
        ProviderPickerItem(
            title = stringResource(R.string.radar_provider_title),
            iconRes = R.drawable.rounded_radar_24,
            options = RadarProviders.all.map { (id, name) ->
                when (id) {
                    RadarProviders.RAINVIEWER_ID -> ProviderOption(
                        id = id,
                        name = name.orEmpty(),
                        description = stringResource(R.string.radar_about_rainviewer),
                        facts = listOf(apiKeyFact(false)),
                    )
                    RadarProviders.OPENWEATHERMAP_ID -> ProviderOption(
                        id = id,
                        name = name.orEmpty(),
                        description = stringResource(R.string.radar_about_openweathermap),
                        facts = listOf(apiKeyFact(true), ProviderFact(R.drawable.rounded_globe_24, stringResource(R.string.provider_worldwide))),
                    )
                    else -> ProviderOption(id, name ?: offLabel)
                }
            },
            selectedId = radarProviderId,
            onSelected = { id ->
                radarProviderId = id
                settings.setRadarProvider(id)
                RadarRepository.clearStatus()
                if (id != RadarProviders.OFF_ID) {
                    scope.launch {
                        try {
                            RadarRepository.current(context)
                        } catch (_: RadarException) {
                        }
                    }
                }
            },
        )
        val radarStatus by RadarRepository.status.collectAsState()
        LaunchedEffect(Unit) {
            if (radarProviderId != RadarProviders.OFF_ID && radarStatus == null) {
                try {
                    RadarRepository.current(context)
                } catch (_: RadarException) {
                }
            }
        }
        AnimatedVisibility(visible = radarProviderId != RadarProviders.OFF_ID && radarStatus is RadarStatus.Failed) {
            val shownStatus = remember { mutableStateOf(radarStatus) }
            if (radarStatus is RadarStatus.Failed) shownStatus.value = radarStatus
            val failed = shownStatus.value as? RadarStatus.Failed
            val container = if (failed != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
            val content = if (failed != null) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
            Surface(color = container, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painterResource(if (failed != null) R.drawable.rounded_warning_24 else R.drawable.rounded_check_24),
                        contentDescription = null,
                        tint = content,
                    )
                    Text(
                        text = failed?.let { radarErrorText(context, it.error) }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = content,
                    )
                }
            }
        }
        ConfigPickerItem(
            title = stringResource(R.string.weather_refresh_interval_title),
            selectedValue = intervalLabel(context, refreshMinutes),
            iconRes = R.drawable.rounded_schedule_24,
            modifier = Modifier.fillMaxWidth(),
        ) {
            REFRESH_OPTIONS.forEach { minutes ->
                SegmentedDropdownMenuItem(
                    text = { Text(intervalLabel(context, minutes)) },
                    onClick = {
                        refreshMinutes = minutes
                        settings.setWeatherRefreshMinutes(minutes)
                        WeatherScheduler.schedule(context, minutes)
                    },
                )
            }
        }
        val sourceError = weatherState.error?.takeIf { it !is WeatherError.LocationPermission && it !is WeatherError.NoLocation }
        AnimatedVisibility(visible = sourceError != null) {
            val shownError = remember { mutableStateOf(sourceError) }
            if (sourceError != null) shownError.value = sourceError
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_warning_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = shownError.value?.let { errorText(context, it) }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }

    val shareTargets = remember { WeatherSharing.targets(context) }
    if (shareTargets.isNotEmpty()) {
        SectionTitle(R.string.weather_section_share)
        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
            shareTargets.forEach { target ->
                var shared by remember { mutableStateOf(target.packageName in settings.getWeatherShareTargets()) }
                IconToggleItem(
                    iconRes = R.drawable.rounded_share_24,
                    title = target.label,
                    isChecked = shared,
                    onCheckedChange = {
                        shared = it
                        settings.setWeatherShareTarget(target.packageName, it)
                        if (it) WeatherSharing.send(context, target.packageName)
                    },
                )
            }
        }
    }

    if (showPreciseInfo) {
        InfoSheet(R.string.precise_location_title, R.string.precise_location_info, onDismiss = { showPreciseInfo = false })
    }
}

private fun radarErrorText(context: Context, error: RadarException): String = context.getString(
    when (error.reason) {
        RadarException.Reason.NO_LOCATION -> R.string.radar_error_no_location
        RadarException.Reason.MISSING_KEY -> R.string.radar_error_missing_key
        RadarException.Reason.INVALID_KEY -> R.string.radar_error_invalid_key
        RadarException.Reason.RATE_LIMITED -> R.string.radar_error_rate_limited
        RadarException.Reason.NETWORK -> R.string.radar_error_network
        RadarException.Reason.BAD_RESPONSE -> R.string.radar_error_unknown
    },
)

private fun intervalLabel(context: Context, minutes: Int): String =
    if (minutes < 60) {
        context.getString(R.string.weather_interval_minutes, minutes).localized()
    } else {
        context.getString(R.string.weather_interval_hours, minutes / 60).localized()
    }

private fun errorText(context: Context, error: WeatherError): String {
    val base = context.getString(
        when (error) {
            WeatherError.MissingApiKey -> R.string.weather_error_missing_key
            WeatherError.InvalidApiKey -> R.string.weather_error_invalid_key
            WeatherError.LocationPermission -> R.string.weather_error_location_permission
            WeatherError.NoLocation -> R.string.weather_error_no_location
            WeatherError.Network -> R.string.weather_error_network
            WeatherError.RateLimited -> R.string.weather_error_rate_limited
            is WeatherError.Unknown -> R.string.weather_error_unknown
        },
    )
    val detail = (error as? WeatherError.Unknown)?.message?.takeIf { it.isNotBlank() }
    return if (detail != null) "$base: ${localizedWeatherErrorDetail(context, detail)}" else base
}
