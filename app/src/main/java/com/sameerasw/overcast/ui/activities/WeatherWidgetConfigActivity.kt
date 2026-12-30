package com.sameerasw.overcast.ui.activities

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.SettingsScaffold
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenuItem
import com.sameerasw.overcast.ui.core.cards.ConfigPickerItem
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import com.sameerasw.overcast.ui.features.weather.LocationsBottomSheet
import com.sameerasw.overcast.ui.features.weather.StackPagesSheet
import com.sameerasw.overcast.ui.features.weather.WidgetPlacesSheet
import com.sameerasw.overcast.ui.features.weather.rememberLocationPermissionRequest
import com.sameerasw.overcast.ui.features.weather.widgetLocationName
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.location.DeviceLocationSource
import com.sameerasw.overcast.weather.widget.AnimatedWeatherWidget
import com.sameerasw.overcast.weather.widget.ClockFont
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import com.sameerasw.overcast.weather.widget.defaultWidgetBackground
import com.sameerasw.overcast.weather.widget.defaultWidgetSpacing
import com.sameerasw.overcast.weather.widget.WIDGET_SPACING_MAX
import com.sameerasw.overcast.weather.widget.WidgetBackground
import com.sameerasw.overcast.weather.widget.WidgetConfigStore
import com.sameerasw.overcast.weather.widget.WidgetForecast
import com.sameerasw.overcast.weather.widget.WidgetLocation
import com.sameerasw.overcast.weather.widget.WidgetTheme
import com.sameerasw.overcast.weather.widget.PillWidgetReceiver
import com.sameerasw.overcast.weather.widget.StackPage
import com.sameerasw.overcast.weather.widget.StackWidgetReceiver
import com.sameerasw.overcast.weather.widget.WeatherWidgetReceiver
import com.sameerasw.overcast.weather.widget.withPlaces
import kotlin.math.roundToInt

class WeatherWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Backing out must cancel, otherwise the launcher would keep a half-configured widget.
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // The hourly widget is already a forecast, so only the temperature widget gets the forecast row.
        val providerClass = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className
        val supportsForecast = providerClass == WeatherWidgetReceiver::class.java.name
        val isPill = providerClass == PillWidgetReceiver::class.java.name
        val supportsAnimation = AnimatedWeatherWidget.isSupported && AnimatedWeatherWidget.supports(providerClass)
        val isStack = providerClass == StackWidgetReceiver::class.java.name
        val defaultBackground = defaultWidgetBackground(providerClass)
        setContent {
            val context = LocalContext.current
            val view = LocalView.current
            val store = remember { WidgetConfigStore(context) }
            var selected by remember { mutableStateOf(store.background(appWidgetId, defaultBackground)) }
            var theme by remember { mutableStateOf(store.theme(appWidgetId)) }
            var forecast by remember { mutableStateOf(store.forecast(appWidgetId)) }
            var spacing by remember { mutableStateOf(store.spacing(appWidgetId)) }
            var location by remember { mutableStateOf(store.location(appWidgetId)) }
            var places by remember { mutableStateOf(store.places(appWidgetId)) }
            var showsSeveral by remember { mutableStateOf(places.isNotEmpty()) }
            var editingPlaces by remember { mutableStateOf(false) }
            var animate by remember { mutableStateOf(store.animate(appWidgetId)) }
            var showsScene by remember(selected) { mutableStateOf(store.showsScene(appWidgetId, selected)) }
            var pages by remember { mutableStateOf(store.pages(appWidgetId)) }
            var showsClock by remember { mutableStateOf(store.showsClock(appWidgetId)) }
            var clockFont by remember { mutableStateOf(store.clockFont(appWidgetId)) }
            var editingPages by remember { mutableStateOf(false) }
            var pickingPlace by remember { mutableStateOf(false) }
            val requestLocation = rememberLocationPermissionRequest()
            SettingsScaffold(
                title = R.string.widget_config_title,
                onBack = { finish() },
                actions = {
                    IconButton(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            if (isPill) store.setTheme(appWidgetId, theme) else store.setBackground(appWidgetId, selected)
                            if (supportsForecast) store.setForecast(appWidgetId, forecast)
                            spacing?.let { store.setSpacing(appWidgetId, it) }
                            store.setLocation(appWidgetId, if (showsSeveral) places.first() else location)
                            store.setPlaces(appWidgetId, if (showsSeveral) places else emptyList())
                            if (supportsAnimation) store.setAnimate(appWidgetId, animate)
                            if (isStack) {
                                store.setPages(appWidgetId, pages)
                                store.setShowsClock(appWidgetId, showsClock)
                                store.setClockFont(appWidgetId, clockFont)
                            }
                            if (showsScene != store.showsScene(appWidgetId, selected)) store.setShowsScene(appWidgetId, selected, showsScene)
                            WeatherWidgetUpdater.applyConfiguration(context, appWidgetId)
                            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                            finish()
                        },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_check_24),
                            contentDescription = stringResource(R.string.action_save),
                        )
                    }
                },
            ) {
                if (editingPlaces) {
                    WidgetPlacesSheet(
                        places = places,
                        onChange = { places = it },
                        onAdd = { pickingPlace = true },
                        onDismissRequest = { editingPlaces = false },
                    )
                }
                if (pickingPlace) {
                    fun choose(chosen: WidgetLocation) {
                        if (showsSeveral) places = places.withPlaces(listOf(chosen)) else location = chosen
                    }
                    LocationsBottomSheet(
                        onDismissRequest = { pickingPlace = false },
                        onSelectCurrent = {
                            choose(WidgetLocation.Device)
                            if (!DeviceLocationSource.hasPermission(context)) requestLocation()
                        },
                        onSelectPlace = { choose(WidgetLocation.Place(it)) },
                        isSelected = { place ->
                            val key = place?.id ?: WidgetLocation.Device.key
                            if (showsSeveral) places.any { it.key == key } else location.key == key
                        },
                    )
                }
                if (editingPages) StackPagesSheet(pages, onChange = { pages = it }, onDismissRequest = { editingPages = false })
                Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                        if (showsSeveral) {
                            IconToggleItem(
                                iconRes = R.drawable.rounded_location_on_24,
                                title = stringResource(R.string.widget_config_places),
                                showToggle = false,
                                onClick = { editingPlaces = true },
                            )
                        } else ConfigPickerItem(
                            title = stringResource(R.string.widget_config_location),
                            iconRes = R.drawable.rounded_location_on_24,
                            selectedValue = widgetLocationName(location),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SegmentedDropdownMenuItem(
                                text = { Text(stringResource(R.string.widget_location_app)) },
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    location = WidgetLocation.App
                                },
                            )
                            SegmentedDropdownMenuItem(
                                text = { Text(stringResource(R.string.weather_choose_location)) },
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    pickingPlace = true
                                },
                            )
                        }
                        if (isStack) {
                            IconToggleItem(
                                iconRes = R.drawable.rounded_dashboard_24,
                                title = stringResource(R.string.widget_config_pages),
                                showToggle = false,
                                onClick = { editingPages = true },
                            )
                        } else {
                            IconToggleItem(
                                iconRes = R.drawable.rounded_location_city_24,
                                title = stringResource(R.string.widget_config_several_places),
                                isChecked = showsSeveral,
                                onCheckedChange = {
                                    if (it && places.isEmpty()) places = listOf(location)
                                    showsSeveral = it
                                    if (it) editingPlaces = true
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (isStack && StackPage.SIMPLE in pages.visible) {
                        SectionTitle(R.string.widget_config_section_clock)
                        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                            IconToggleItem(
                                iconRes = R.drawable.rounded_schedule_24,
                                title = stringResource(R.string.widget_config_clock),
                                isChecked = showsClock,
                                onCheckedChange = { showsClock = it },
                            )
                            if (showsClock) {
                                SegmentedPicker(
                                    items = ClockFont.entries.toList(),
                                    selectedItem = clockFont,
                                    onItemSelected = { clockFont = it },
                                    labelProvider = { context.getString(it.labelRes) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    if (isPill) {
                        SectionTitle(R.string.widget_config_section_theme)
                        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                            SegmentedPicker(
                                items = WidgetTheme.entries.toList(),
                                selectedItem = theme,
                                onItemSelected = { theme = it },
                                labelProvider = { context.getString(it.labelRes) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (supportsAnimation && !showsSeveral) AnimateToggle(animate) { animate = it }
                    } else {
                        SectionTitle(R.string.widget_config_section_background)
                        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                            SegmentedPicker(
                                items = WidgetBackground.available,
                                selectedItem = selected,
                                onItemSelected = { selected = it },
                                labelProvider = { context.getString(it.labelRes) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (selected.canShowScene) {
                                IconToggleItem(
                                    iconRes = R.drawable.rounded_landscape_24,
                                    title = stringResource(R.string.widget_config_scene),
                                    isChecked = showsScene,
                                    onCheckedChange = { showsScene = it },
                                )
                            }
                        }
                        if (supportsForecast) {
                            Spacer(Modifier.height(16.dp))
                            SectionTitle(R.string.widget_config_section_forecast)
                            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                                SegmentedPicker(
                                    items = WidgetForecast.entries.toList(),
                                    selectedItem = forecast,
                                    onItemSelected = { forecast = it },
                                    labelProvider = { context.getString(it.labelRes) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (supportsAnimation && !showsSeveral && selected != WidgetBackground.BLUR) AnimateToggle(animate) { animate = it }
                        Spacer(Modifier.height(16.dp))
                        SectionTitle(R.string.widget_config_section_spacing)
                        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                            Slider(
                                value = spacing ?: defaultWidgetSpacing(selected),
                                onValueChange = {
                                    val stepped = it.roundToInt().toFloat()
                                    if (stepped != (spacing ?: defaultWidgetSpacing(selected))) HapticUtil.performSliderHaptic(view)
                                    spacing = stepped
                                },
                                onValueChangeFinished = { HapticUtil.performLightHaptic(view) },
                                valueRange = 0f..WIDGET_SPACING_MAX,
                                steps = WIDGET_SPACING_MAX.toInt() - 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceBright)
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimateToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Spacer(Modifier.height(16.dp))
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_animation_24,
            title = stringResource(R.string.widget_config_animate),
            isChecked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SectionTitle(res: Int) {
    Text(
        text = stringResource(res),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
    )
}
