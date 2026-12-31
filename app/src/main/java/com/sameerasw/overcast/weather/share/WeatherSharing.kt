/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Weather Sharing
 * File: WeatherSharing.kt
 * Description: Tells other apps when the weather changes and sends it to the Gadgetbridge style ones the user picked.
 */

package com.sameerasw.overcast.weather.share

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

object WeatherSharing {
    // Warnings arrive just after the forecast, so both go out together.
    private const val SETTLE_MS = 1_500L

    class Target(val packageName: String, val label: String)

    // SharedPreferences only keeps a weak reference to its listeners.
    private var settingsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    // Call once the saved weather is loaded, which isn't news to anyone.
    suspend fun watch(context: Context) {
        val app = context.applicationContext
        settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key in SHARED_SETTINGS) announce(app)
        }.also { SettingsRepository(app).registerChangeListener(it) }
        WeatherRepository.state.map { it.snapshot }.distinctUntilChanged().drop(1).collectLatest {
            delay(SETTLE_MS)
            announce(app)
            SettingsRepository(app).getWeatherShareTargets().forEach { target -> send(app, target) }
        }
    }

    // Apps on the phone that understand Gadgetbridge's weather broadcast.
    fun targets(context: Context): List<Target> {
        val packages = context.packageManager
        return packages.receiversOf(GadgetbridgeWeather.ACTION)
            .map { name -> Target(name, runCatching { packages.getApplicationLabel(packages.getApplicationInfo(name, 0)).toString() }.getOrDefault(name)) }
            .sortedBy { it.label.lowercase() }
    }

    fun send(context: Context, packageName: String) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val snapshot = WeatherRepository.state.value.snapshot?.atTime(now) { WeatherFormat.conditionLabel(app, it) } ?: return
        val place = GadgetbridgeWeather.place(
            snapshot,
            location = DemoMode.name(snapshot.locationName),
            isCurrentLocation = SettingsRepository(app).getWeatherLocationMode() != "manual",
            now = now,
            zone = WeatherTime.zoneOf(snapshot),
        )
        val intent = Intent(GadgetbridgeWeather.ACTION)
            .setPackage(packageName)
            .putExtra(GadgetbridgeWeather.EXTRA_GZ, GadgetbridgeWeather.payload(place))
            .putExtra(GadgetbridgeWeather.EXTRA_JSON, place.toString())
        app.sendBroadcast(intent)
    }

    private fun announce(app: Context) {
        app.contentResolver.notifyChange(WeatherContentProvider.URI, null)
        app.packageManager.receiversOf(WeatherContentProvider.ACTION_UPDATED).forEach { name ->
            app.sendBroadcast(Intent(WeatherContentProvider.ACTION_UPDATED).setPackage(name), WeatherContentProvider.PERMISSION)
        }
    }

    private fun PackageManager.receiversOf(action: String): List<String> =
        queryBroadcastReceivers(Intent(action), 0).mapNotNull { it.activityInfo?.packageName }.distinct()

    private val SHARED_SETTINGS = setOf(
        SettingsRepository.KEY_WEATHER_ICON_STYLE,
        SettingsRepository.KEY_WEATHER_UNITS,
        SettingsRepository.KEY_WEATHER_WIND_UNIT,
        SettingsRepository.KEY_WEATHER_PRESSURE_UNIT,
        SettingsRepository.KEY_WEATHER_DISTANCE_UNIT,
        SettingsRepository.KEY_WEATHER_PRECIPITATION_UNIT,
    )
}
