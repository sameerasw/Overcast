/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: NotificationSettingsUI.kt
 * Description: Settings page for summaries and weather alerts.
 */

package com.sameerasw.overcast.ui.features.weather

import android.Manifest
import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.sameerasw.overcast.ui.core.cards.TogglePickerItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.alerts.ConditionKind
import com.sameerasw.overcast.weather.alerts.ConditionText
import com.sameerasw.overcast.weather.aqi.AqiProviders
import com.sameerasw.overcast.weather.aqi.AqiRepository
import com.sameerasw.overcast.weather.notify.AlertHaptic
import com.sameerasw.overcast.weather.notify.WeatherNotifications
import java.util.Calendar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NotificationSettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        var summary by remember { mutableStateOf(settings.isMorningSummaryEnabled() && WeatherNotifications.canPost(context)) }
        var summaryHour by remember { mutableIntStateOf(settings.getMorningSummaryHour()) }
        var evening by remember { mutableStateOf(settings.isEveningSummaryEnabled() && WeatherNotifications.canPost(context)) }
        var eveningHour by remember { mutableIntStateOf(settings.getEveningSummaryHour()) }
        var severeAlerts by remember { mutableStateOf(settings.isSevereAlertEnabled() && WeatherNotifications.canPost(context)) }
        var otherAlerts by remember { mutableStateOf(settings.isOtherAlertEnabled() && WeatherNotifications.canPost(context)) }
        var earthquakeAlerts by remember { mutableStateOf(settings.isEarthquakeNotificationEnabled() && WeatherNotifications.canPost(context)) }
        var alertHaptics by remember { mutableStateOf(settings.isAlertHapticsEnabled()) }
        var rainAlerts by remember { mutableStateOf(settings.isRainAlertEnabled() && WeatherNotifications.canPost(context)) }
        var skyAlerts by remember { mutableStateOf(settings.isSkyAlertEnabled() && WeatherNotifications.canPost(context)) }
        var pendingToggle by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
        val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                summary = settings.isMorningSummaryEnabled()
                evening = settings.isEveningSummaryEnabled()
                severeAlerts = settings.isSevereAlertEnabled()
                otherAlerts = settings.isOtherAlertEnabled()
                earthquakeAlerts = settings.isEarthquakeNotificationEnabled()
                rainAlerts = settings.isRainAlertEnabled()
                skyAlerts = settings.isSkyAlertEnabled()
            }
            pendingToggle?.invoke(granted)
            pendingToggle = null
        }
        fun withPermission(apply: (Boolean) -> Unit) {
            if (WeatherNotifications.canPost(context) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                apply(true)
            } else {
                pendingToggle = apply
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        TogglePickerItem(
            title = stringResource(R.string.notify_morning_summary),
            iconRes = R.drawable.rounded_notifications_24,
            isChecked = summary,
            onCheckedChange = { checked ->
                val apply: (Boolean) -> Unit = { allowed ->
                    summary = checked && allowed
                    settings.setMorningSummaryEnabled(summary)
                    WeatherNotifications.scheduleSummaries(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
            pickerTitle = stringResource(R.string.notify_summary_time),
            selectedValue = hourLabel(context, summaryHour),
        ) {
            (5..11).forEach { hour ->
                SegmentedDropdownMenuItem(
                    text = { Text(hourLabel(context, hour)) },
                    onClick = {
                        summaryHour = hour
                        settings.setMorningSummaryHour(hour)
                        WeatherNotifications.scheduleSummaries(context)
                    },
                )
            }
        }
        TogglePickerItem(
            title = stringResource(R.string.notify_evening_summary),
            iconRes = R.drawable.rounded_bedtime_24,
            isChecked = evening,
            onCheckedChange = { checked ->
                val apply: (Boolean) -> Unit = { allowed ->
                    evening = checked && allowed
                    settings.setEveningSummaryEnabled(evening)
                    WeatherNotifications.scheduleSummaries(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
            pickerTitle = stringResource(R.string.notify_summary_time),
            selectedValue = hourLabel(context, eveningHour),
        ) {
            (17..22).forEach { hour ->
                SegmentedDropdownMenuItem(
                    text = { Text(hourLabel(context, hour)) },
                    onClick = {
                        eveningHour = hour
                        settings.setEveningSummaryHour(hour)
                        WeatherNotifications.scheduleSummaries(context)
                    },
                )
            }
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_warning_24,
            title = stringResource(R.string.notify_severe_alert),
            isChecked = severeAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    severeAlerts = checked && allowed
                    settings.setSevereAlertEnabled(severeAlerts)
                    otherAlerts = settings.isOtherAlertEnabled() && allowed
                    earthquakeAlerts = settings.isEarthquakeNotificationEnabled() && allowed
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        if (severeAlerts) {
            IconToggleItem(
                iconRes = R.drawable.rounded_vibration_24,
                title = stringResource(R.string.notify_alert_haptics),
                isChecked = alertHaptics,
                onCheckedChange = { checked ->
                    alertHaptics = checked
                    settings.setAlertHapticsEnabled(checked)
                    if (checked) HapticUtil.vibrate(context, AlertHaptic.SEVERE.effect()) else HapticUtil.performVirtualKeyHaptic(view)
                },
            )
        }
        if (settings.isEarthquakeAlertsEnabled()) {
            IconToggleItem(
                iconRes = R.drawable.rounded_radar_24,
                title = stringResource(R.string.earthquake_alerts_title),
                isChecked = earthquakeAlerts,
                onCheckedChange = { checked ->
                    HapticUtil.performVirtualKeyHaptic(view)
                    val apply: (Boolean) -> Unit = { allowed ->
                        earthquakeAlerts = checked && allowed
                        settings.setEarthquakeNotificationEnabled(earthquakeAlerts)
                        WeatherNotifications.enqueueAlertCheck(context)
                    }
                    if (checked) withPermission(apply) else apply(true)
                },
            )
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_info_24,
            title = stringResource(R.string.notify_other_alert),
            isChecked = otherAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    otherAlerts = checked && allowed
                    settings.setOtherAlertEnabled(otherAlerts)
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_rainy_24,
            title = stringResource(R.string.notify_rain_alert),
            isChecked = rainAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    rainAlerts = checked && allowed
                    settings.setRainAlertEnabled(rainAlerts)
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_auto_awesome_24,
            title = stringResource(R.string.notify_sky_alert),
            isChecked = skyAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    skyAlerts = checked && allowed
                    settings.setSkyAlertEnabled(skyAlerts)
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        val conditionLevels = remember {
            mutableStateMapOf<ConditionKind, Int>().apply {
                if (WeatherNotifications.canPost(context)) ConditionKind.entries.forEach { kind -> settings.getConditionLevel(kind)?.let { put(kind, it) } }
            }
        }
        val alertUnits = WeatherUnits.from(settings)
        val shownKinds = ConditionKind.entries.filter { kind ->
            when (kind) {
                ConditionKind.AIR -> settings.getAqiProvider() != AqiProviders.OFF_ID
                // Pollen is only forecast in Europe.
                ConditionKind.POLLEN -> settings.getAqiProvider() != AqiProviders.OFF_ID &&
                    (kind in conditionLevels || AqiRepository.cached()?.pollen?.isEmpty() != true)
                else -> true
            }
        }
        shownKinds.forEach { kind ->
            ConfigPickerItem(
                title = stringResource(kind.titleRes),
                iconRes = kind.iconRes,
                selectedValue = conditionLevels[kind]?.let { ConditionText.level(context, kind, it, alertUnits) } ?: stringResource(R.string.widget_forecast_off),
                modifier = Modifier.fillMaxWidth(),
            ) {
                (listOf<Int?>(null) + kind.levels).forEach { level ->
                    SegmentedDropdownMenuItem(
                        text = { Text(level?.let { ConditionText.level(context, kind, it, alertUnits) } ?: stringResource(R.string.widget_forecast_off)) },
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            val apply: (Boolean) -> Unit = { allowed ->
                                val chosen = level.takeIf { allowed }
                                if (chosen == null) conditionLevels.remove(kind) else conditionLevels[kind] = chosen
                                settings.setConditionLevel(kind, chosen)
                                WeatherNotifications.enqueueAlertCheck(context)
                            }
                            if (level != null) withPermission(apply) else apply(true)
                        },
                    )
                }
            }
        }
    }
}

private fun hourLabel(context: Context, hour: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
    }
    return DateFormat.getTimeFormat(context).format(time.time)
}
