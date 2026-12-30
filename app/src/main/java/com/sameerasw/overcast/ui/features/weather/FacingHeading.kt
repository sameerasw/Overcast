package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import com.sameerasw.overcast.weather.WeatherRepository
import kotlin.math.atan2
import kotlin.math.hypot

private const val MIN_FACING = 0.1f

// Degrees from true north of what is ahead of the person holding the phone. Zero without a compass.
@Composable
internal fun rememberFacingHeading(active: Boolean): State<Float> {
    val view = LocalView.current
    val heading = remember { mutableFloatStateOf(0f) }
    DisposableEffect(view, active) {
        val manager = view.context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = if (active) manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) else null
        val declination = WeatherRepository.lastFetchLocation()?.let {
            GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        } ?: 0f
        val matrix = FloatArray(9)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                facingHeading(matrix, view.display?.rotation ?: Surface.ROTATION_0)?.let { heading.floatValue = it + declination }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }
    return heading
}

// Lying flat, the top of the screen points ahead. Held upright, the back of the phone does.
// Each fades out as the other takes over, so adding them works at any tilt in between.
internal fun facingHeading(matrix: FloatArray, displayRotation: Int): Float? {
    val (axis, sign) = when (displayRotation) {
        Surface.ROTATION_90 -> 0 to 1f
        Surface.ROTATION_180 -> 1 to -1f
        Surface.ROTATION_270 -> 0 to -1f
        else -> 1 to 1f
    }
    val east = sign * matrix[axis] - matrix[2]
    val north = sign * matrix[axis + 3] - matrix[5]
    if (hypot(east, north) < MIN_FACING) return null
    return Math.toDegrees(atan2(east, north).toDouble()).toFloat()
}
