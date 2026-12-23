package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlin.math.sqrt

private const val SHAKE_MPS2 = 13f
private const val SHAKES_NEEDED = 3
private const val SHAKE_GAP_NS = 90_000_000L
private const val SHAKE_WINDOW_NS = 900_000_000L

/** Calls back after a few quick jolts in a row. */
@Composable
internal fun ShakeEffect(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val currentOnShake by rememberUpdatedState(onShake)
    DisposableEffect(enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val listener = object : SensorEventListener {
            private var jolts = 0
            private var first = 0L
            private var last = 0L

            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                if (sqrt(x * x + y * y + z * z) < SHAKE_MPS2 || event.timestamp - last < SHAKE_GAP_NS) return
                if (event.timestamp - first > SHAKE_WINDOW_NS) {
                    first = event.timestamp
                    jolts = 0
                }
                last = event.timestamp
                if (++jolts >= SHAKES_NEEDED) {
                    jolts = 0
                    first = 0L
                    currentOnShake()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (enabled && sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
}
