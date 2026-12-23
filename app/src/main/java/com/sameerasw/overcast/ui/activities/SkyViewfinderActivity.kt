package com.sameerasw.overcast.ui.activities

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.features.weather.SkyPick
import com.sameerasw.overcast.ui.features.weather.SkyViewScreen
import com.sameerasw.overcast.ui.features.weather.key
import com.sameerasw.overcast.ui.theme.OvercastTheme
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.sky.skyWeather

// Its own activity so it can turn with the phone without being rebuilt.
class SkyViewfinderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        val settings = SettingsRepository(this)
        val initialKey = intent.getStringExtra(EXTRA_PICK) ?: SkyPick.All.key

        setContent {
            OvercastTheme(darkTheme = true) {
                val state by WeatherRepository.state.collectAsState()
                val snapshot = state.snapshot
                val location = remember(snapshot?.updatedAt) { WeatherRepository.lastFetchLocation() }
                if (snapshot != null && location != null) {
                    val simulatedWeather = remember(snapshot) { settings.getSimulatedWeather()?.skyWeather(snapshot) }
                    val timeOffset = remember(snapshot) {
                        val clock = System.currentTimeMillis()
                        WeatherSimulation.timeFor(snapshot, settings.getSimulatedTimeOfDay(), clock) - clock
                    }
                    SkyViewScreen(
                        initialKey = initialKey,
                        location = location,
                        snapshot = snapshot,
                        simulatedWeather = simulatedWeather,
                        timeOffset = timeOffset,
                        onDismiss = { close() },
                    )
                }
                LaunchedEffect(Unit) {
                    WeatherRepository.ensureLoaded(this@SkyViewfinderActivity)
                    if (WeatherRepository.state.value.snapshot == null || WeatherRepository.lastFetchLocation() == null) close()
                }
            }
        }
    }

    private fun close() {
        finish()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) overridePendingTransition(0, 0)
    }

    companion object {
        private const val EXTRA_PICK = "pick"

        internal fun open(context: Context, pick: SkyPick) {
            context.startActivity(
                Intent(context, SkyViewfinderActivity::class.java).putExtra(EXTRA_PICK, pick.key),
                ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle(),
            )
        }
    }
}
