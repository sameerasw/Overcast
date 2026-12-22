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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.ReusableTopAppBar
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import com.sameerasw.overcast.ui.theme.OvercastTheme
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import com.sameerasw.overcast.weather.widget.defaultWidgetSpacing
import com.sameerasw.overcast.weather.widget.WIDGET_SPACING_MAX
import com.sameerasw.overcast.weather.widget.WidgetBackground
import com.sameerasw.overcast.weather.widget.WidgetConfigStore
import com.sameerasw.overcast.weather.widget.WidgetForecast
import com.sameerasw.overcast.weather.widget.WidgetTheme
import com.sameerasw.overcast.weather.widget.CARD_DEFAULT_BACKGROUND
import com.sameerasw.overcast.weather.widget.CardWidgetReceiver
import com.sameerasw.overcast.weather.widget.PillWidgetReceiver
import com.sameerasw.overcast.weather.widget.WeatherWidgetReceiver
import kotlin.math.roundToInt

class WeatherWidgetConfigActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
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
        val defaultBackground = if (providerClass == CardWidgetReceiver::class.java.name) CARD_DEFAULT_BACKGROUND else WidgetBackground.NONE
        setContent {
            OvercastTheme {
                val context = LocalContext.current
                val view = LocalView.current
                val store = remember { WidgetConfigStore(context) }
                var selected by remember { mutableStateOf(store.background(appWidgetId, defaultBackground)) }
                var theme by remember { mutableStateOf(store.theme(appWidgetId)) }
                var forecast by remember { mutableStateOf(store.forecast(appWidgetId)) }
                
                var spacing by remember { mutableStateOf(store.spacing(appWidgetId)) }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    topBar = {
                        ReusableTopAppBar(
                            title = R.string.widget_config_title,
                            onBackClick = { finish() },
                            scrollBehavior = scrollBehavior,
                            actions = {
                                IconButton(
                                    onClick = {
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        if (isPill) store.setTheme(appWidgetId, theme) else store.setBackground(appWidgetId, selected)
                                        if (supportsForecast) store.setForecast(appWidgetId, forecast)
                                        spacing?.let { store.setSpacing(appWidgetId, it) }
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
                        )
                    },
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(padding)
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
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
