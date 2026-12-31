package com.sameerasw.overcast.ui.features.weather

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.BuildConfig
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.supporter.Supporter
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenuItem
import com.sameerasw.overcast.ui.core.cards.ConfigPickerItem
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.alerts.ConditionKind
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.effects.label
import com.sameerasw.overcast.weather.model.AlertKind
import com.sameerasw.overcast.weather.notify.WeatherNotifications
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.scene.SceneType
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import kotlinx.coroutines.launch

private fun SceneType.label(context: android.content.Context): String = context.getString(
    when (this) {
        SceneType.CITY -> R.string.simulation_scene_city
        SceneType.COASTAL_CITY -> R.string.simulation_scene_coastal_city
        SceneType.COAST -> R.string.simulation_scene_coast
        SceneType.MOUNTAINS -> R.string.simulation_scene_mountains
        SceneType.SNOWY_MOUNTAINS -> R.string.simulation_scene_snowy_mountains
        SceneType.HILLS -> R.string.simulation_scene_hills
        SceneType.FOREST -> R.string.simulation_scene_forest
        SceneType.FIELDS -> R.string.simulation_scene_fields
        SceneType.DESERT -> R.string.simulation_scene_desert
    },
)

private class TestAlert(val label: String, val iconRes: Int, val send: () -> Boolean)

@Composable
fun WeatherExperimentsUI(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var simulatedWeather by remember { mutableStateOf(settings.getString(SettingsRepository.KEY_DEBUG_SIMULATED_WEATHER, WeatherSimulation.OFF) ?: WeatherSimulation.OFF) }
    var simulatedAlert by remember { mutableStateOf(settings.getString(SettingsRepository.KEY_DEBUG_SIMULATED_ALERT, WeatherSimulation.OFF) ?: WeatherSimulation.OFF) }
    var simulatedTime by remember { mutableStateOf(settings.getString(SettingsRepository.KEY_DEBUG_SIMULATED_TIME, "auto") ?: "auto") }
    var simulatedScene by remember { mutableStateOf(settings.getString(SettingsRepository.KEY_DEBUG_SIMULATED_SCENE, "auto") ?: "auto") }
    val scope = rememberCoroutineScope()
    var fetchingScenes by remember { mutableStateOf(false) }
    val placeScenes by SceneCatalog.scenes.collectAsState()
    LaunchedEffect(Unit) { SceneCatalog.load(context) }
    val sceneOptions = remember(placeScenes, context.resources.configuration) { SceneType.entries.map { it.name to it.label(context) } + placeScenes.map { LocationScene.simulationId(it) to it.name } }
    var simulatedTemp by remember { mutableStateOf(settings.getString(SettingsRepository.KEY_DEBUG_SIMULATED_TEMP, "auto") ?: "auto") }

    var simulatedRain by remember { mutableStateOf(settings.getString(SettingsRepository.KEY_DEBUG_SIMULATED_RAIN, WeatherSimulation.OFF) ?: WeatherSimulation.OFF) }

    var apiFrozen by remember { mutableStateOf(settings.getBoolean(SettingsRepository.KEY_DEBUG_FREEZE_API, false)) }

    var fireworks by remember { mutableStateOf(settings.getBoolean(SettingsRepository.KEY_DEBUG_SIMULATED_FIREWORKS, false)) }

    var skyTraffic by remember { mutableStateOf(settings.getBoolean(SettingsRepository.KEY_DEBUG_SIMULATED_SKY_TRAFFIC, false)) }

    var demoMode by remember { mutableStateOf(settings.getBoolean(SettingsRepository.KEY_DEBUG_DEMO_MODE, false)) }

    val currentAlerts = TestAlert(stringResource(R.string.dev_test_alert_current), R.drawable.rounded_warning_24) {
        val posted = WeatherNotifications.postCurrentAlerts(context)
        if (posted == 0) Toast.makeText(context, R.string.dev_no_current_alerts, Toast.LENGTH_SHORT).show()
        posted != null
    }
    val testAlerts = listOf(currentAlerts) + AlertKind.entries.map { kind -> TestAlert(kind.label(context), kind.iconRes) { WeatherNotifications.postTestAlert(context, kind) } } +
        ConditionKind.entries.map { kind -> TestAlert(stringResource(kind.titleRes), kind.iconRes) { WeatherNotifications.postTestCondition(context, kind) } } +
        TestAlert(stringResource(R.string.notify_evening_summary), R.drawable.rounded_bedtime_24) {
            WeatherRepository.state.value.snapshot?.let { WeatherNotifications.postEveningSummary(context, it) } == true
        }
    var testAlert by remember { mutableStateOf<TestAlert?>(null) }
    val sendTestAlert = {
        testAlert?.let { alert ->
            if (!alert.send()) {
                Toast.makeText(context, R.string.dev_notification_blocked, Toast.LENGTH_SHORT).show()
            }
        }
        Unit
    }
    val alertPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sendTestAlert() }

    RoundedCardContainer(modifier = modifier, spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_location_on_24,
            title = stringResource(R.string.dev_demo_mode_title),
            isChecked = demoMode,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                demoMode = it
                settings.putBoolean(SettingsRepository.KEY_DEBUG_DEMO_MODE, it)
                DemoMode.changed()
                WeatherWidgetUpdater.updateAll(context)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_pause_24,
            title = stringResource(R.string.dev_freeze_api_title),
            isChecked = apiFrozen,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                apiFrozen = it
                settings.putBoolean(SettingsRepository.KEY_DEBUG_FREEZE_API, it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_auto_awesome_24,
            title = stringResource(R.string.dev_simulate_fireworks_title),
            isChecked = fireworks,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                fireworks = it
                settings.putBoolean(SettingsRepository.KEY_DEBUG_SIMULATED_FIREWORKS, it)
                if (it) FireworksTrigger.arm()
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_air_24,
            title = stringResource(R.string.dev_simulate_sky_traffic_title),
            isChecked = skyTraffic,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                skyTraffic = it
                settings.putBoolean(SettingsRepository.KEY_DEBUG_SIMULATED_SKY_TRAFFIC, it)
            },
        )
        ConfigPickerItem(
            title = stringResource(R.string.dev_simulate_weather_title),
            iconRes = R.drawable.rounded_partly_cloudy_day_24,
            selectedValue = WeatherSimulation.presets.firstOrNull { it.id == simulatedWeather }?.let { WeatherSimulation.label(context, it) }.orEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            WeatherSimulation.presets.forEach { preset ->
                SegmentedDropdownMenuItem(
                    text = { Text(WeatherSimulation.label(context, preset)) },
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        simulatedWeather = preset.id
                        settings.putString(SettingsRepository.KEY_DEBUG_SIMULATED_WEATHER, preset.id)
                    },
                )
            }
        }
        ConfigPickerItem(
            title = stringResource(R.string.dev_simulate_rain_title),
            iconRes = R.drawable.rounded_rainy_24,
            selectedValue = WeatherSimulation.rainPresets.firstOrNull { it.id == simulatedRain }?.label.orEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            WeatherSimulation.rainPresets.forEach { preset ->
                SegmentedDropdownMenuItem(
                    text = { Text(WeatherSimulation.label(context, preset)) },
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        simulatedRain = preset.id
                        settings.putString(SettingsRepository.KEY_DEBUG_SIMULATED_RAIN, preset.id)
                    },
                )
            }
        }
        ConfigPickerItem(
            title = stringResource(R.string.dev_simulate_alerts_title),
            iconRes = R.drawable.rounded_warning_24,
            selectedValue = WeatherSimulation.alertPresets.firstOrNull { it.id == simulatedAlert }?.let { WeatherSimulation.label(context, it) }.orEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            WeatherSimulation.alertPresets.forEach { preset ->
                SegmentedDropdownMenuItem(
                    text = { Text(WeatherSimulation.label(context, preset)) },
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        simulatedAlert = preset.id
                        settings.putString(SettingsRepository.KEY_DEBUG_SIMULATED_ALERT, preset.id)
                    },
                )
            }
        }
        ConfigPickerItem(
            title = stringResource(R.string.dev_send_alert_title),
            iconRes = R.drawable.rounded_notifications_24,
            selectedValue = testAlert?.label ?: stringResource(R.string.ask_send),
            modifier = Modifier.fillMaxWidth(),
        ) {
            testAlerts.forEach { alert ->
                SegmentedDropdownMenuItem(
                    text = { Text(alert.label) },
                    leadingIcon = { Icon(painterResource(alert.iconRes), contentDescription = null, modifier = Modifier.size(24.dp)) },
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        testAlert = alert
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !WeatherNotifications.canPost(context)) {
                            alertPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            sendTestAlert()
                        }
                    },
                )
            }
        }
        SegmentedPicker(
            items = listOf("auto", "dawn", "day", "dusk", "evening", "night"),
            selectedItem = simulatedTime,
            onItemSelected = {
                simulatedTime = it
                settings.putString(SettingsRepository.KEY_DEBUG_SIMULATED_TIME, it)
            },
            labelProvider = {
                context.getString(
                    when (it) {
                        "dawn" -> R.string.weather_sim_time_dawn
                        "day" -> R.string.weather_sim_time_day
                        "dusk" -> R.string.weather_sim_time_dusk
                        "evening" -> R.string.weather_sim_time_evening
                        "night" -> R.string.weather_sim_time_night
                        else -> R.string.weather_sim_time_auto
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        ConfigPickerItem(
            title = stringResource(R.string.dev_simulate_location_title),
            iconRes = R.drawable.rounded_landscape_24,
            selectedValue = sceneOptions.firstOrNull { it.first == simulatedScene }?.second ?: stringResource(R.string.weather_sim_time_auto),
            modifier = Modifier.fillMaxWidth(),
        ) {
            (listOf("auto" to stringResource(R.string.weather_sim_time_auto)) + sceneOptions).forEach { (id, label) ->
                SegmentedDropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        simulatedScene = id
                        settings.putString(SettingsRepository.KEY_DEBUG_SIMULATED_SCENE, id)
                    },
                )
            }
        }
        SegmentedPicker(
            items = listOf("auto", "-15", "5", "22", "38", "50"),
            selectedItem = simulatedTemp,
            onItemSelected = {
                simulatedTemp = it
                settings.putString(SettingsRepository.KEY_DEBUG_SIMULATED_TEMP, it)
            },
            labelProvider = { if (it == "auto") context.getString(R.string.weather_sim_time_auto) else "$it°" },
            modifier = Modifier.fillMaxWidth(),
        )
        val sendSummary = {
            val snapshot = WeatherRepository.state.value.snapshot
            val message = when {
                snapshot == null -> R.string.dev_notification_no_weather
                WeatherNotifications.postSummary(context, snapshot) -> R.string.dev_notification_sent
                else -> R.string.dev_notification_blocked
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sendSummary() }
        IconToggleItem(
            iconRes = R.drawable.rounded_notifications_24,
            title = stringResource(R.string.dev_send_notification),
            showToggle = false,
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !WeatherNotifications.canPost(context)) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    sendSummary()
                }
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_download_24,
            title = stringResource(R.string.dev_fetch_scenes_title),
            showToggle = false,
            onClick = {
                if (!fetchingScenes) {
                    fetchingScenes = true
                    scope.launch {
                        val revision = SceneCatalog.forceRefresh(context)
                        fetchingScenes = false
                        val message = if (revision == null) {
                            context.getString(R.string.dev_fetch_scenes_failed)
                        } else {
                            context.getString(R.string.dev_fetch_scenes_done, SceneCatalog.scenes.value.size, revision)
                        }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
        BackupSettingsItems()
        IconToggleItem(
            iconRes = R.drawable.rounded_history_24,
            title = stringResource(R.string.dev_reset_welcome_title),
            showToggle = false,
            onClick = {
                settings.setOnboardingCompleted(false)
                Toast.makeText(context, R.string.dev_reset_welcome_done, Toast.LENGTH_SHORT).show()
            },
        )
        if (BuildConfig.PLAY_BUILD) {
            IconToggleItem(
                iconRes = R.drawable.rounded_heart_smile_24,
                title = stringResource(R.string.dev_clear_supporter_title),
                showToggle = false,
                onClick = {
                    Supporter.clear()
                    Toast.makeText(context, R.string.dev_clear_supporter_done, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}
