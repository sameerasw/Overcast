/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Watch Sync
 * File: WatchSync.kt
 * Description: Sends the weather to the Wear OS app when it or the way it's shown changes.
 */

package com.sameerasw.overcast.weather.watch

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.aqi.AqiProviders
import com.sameerasw.overcast.weather.aqi.AqiRepository
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.icons.ImportedIconSet
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.WeatherProviders
import com.sameerasw.overcast.weather.sync.EffectLayer
import com.sameerasw.overcast.weather.sync.WatchContract
import com.sameerasw.overcast.weather.sync.WatchPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

object WatchSync {
    private const val TAG = "WatchSync"

    // Warnings arrive just after the forecast, so both go out together.
    private const val SETTLE_MS = 1_500L
    private const val TIMEOUT_SECONDS = 10L

    private val mutex = Mutex()

    // SharedPreferences only keeps a weak reference to its listeners.
    private var settingsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    // Call once the saved weather is loaded.
    suspend fun watch(context: Context) {
        val app = context.applicationContext
        val scope = CoroutineScope(Dispatchers.IO)
        settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key in SENT_SETTINGS) scope.launch { send(app) }
        }.also { SettingsRepository(app).registerChangeListener(it) }
        WeatherRepository.state.map { it.snapshot }.distinctUntilChanged().collectLatest {
            delay(SETTLE_MS)
            send(app)
        }
    }

    suspend fun send(context: Context): Unit = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        mutex.withLock {
            try {
                if (!hasWatch(app)) return@withLock
                val payload = payload(app) ?: return@withLock
                // Ahead of the weather, so the watch has the pictures by the time the style changes.
                sendIcons(app, payload.iconStyle)
                val request = PutDataMapRequest.create(WatchContract.PATH_WEATHER)
                request.dataMap.putAsset(WatchContract.KEY_PAYLOAD, Asset.createFromBytes(payload.encode()))
                val client = Wearable.getDataClient(app)
                Tasks.await(client.putDataItem(request.asPutDataRequest().setUrgent()), TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Phones without Google Play services end up here too.
                Log.d(TAG, "Couldn't send to the watch", e)
            }
        }
    }

    // The Data Layer drops a repeat of the same item, so a pack only travels when it changes.
    private fun sendIcons(app: Context, styleId: String) {
        val style = WeatherIconPacks.resolve(app, styleId) as? ImportedIconSet ?: return
        val icons = WeatherIconSlot.entries.map { WatchContract.WEATHER_PREFIX + it.name to style.art(it) } +
            WeatherDetailSlot.entries.map { WatchContract.DETAIL_PREFIX + it.name to style.art(it) }
        val request = PutDataMapRequest.create(WatchContract.PATH_ICONS)
        var stamp = style.id.hashCode()
        icons.forEach { (name, art) ->
            // Slots the pack doesn't cover fall back to built-in icons, which the watch already has.
            if (art !is WeatherIconArt.Picture) return@forEach
            val bitmap = WeatherIconPacks.bitmap(art, WatchContract.ICON_PX) ?: return@forEach
            val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            stamp = 31 * (31 * stamp + name.hashCode()) + png.contentHashCode()
            request.dataMap.putAsset(name, Asset.createFromBytes(png))
        }
        request.dataMap.putString(WatchContract.KEY_STYLE, style.id)
        request.dataMap.putString(WatchContract.KEY_STAMP, stamp.toString())
        request.dataMap.putBoolean(WatchContract.KEY_TINTABLE, style.tintable)
        Tasks.await(Wearable.getDataClient(app).putDataItem(request.asPutDataRequest().setUrgent()), TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    // Includes watches that are out of reach, which get the data when they reconnect.
    private fun hasWatch(app: Context): Boolean {
        val client = Wearable.getCapabilityClient(app)
        val capability = client.getCapability(WatchContract.CAPABILITY_WATCH, CapabilityClient.FILTER_ALL)
        return Tasks.await(capability, TIMEOUT_SECONDS, TimeUnit.SECONDS).nodes.isNotEmpty()
    }

    private suspend fun payload(app: Context): WatchPayload? {
        WeatherRepository.ensureLoaded(app)
        val snapshot = WeatherRepository.state.value.snapshot ?: return null
        val settings = SettingsRepository(app)
        val simulated = simulate(app, settings, snapshot)
        val current = simulated ?: snapshot
        val shown = current.copy(
            locationName = DemoMode.name(current.locationName),
            region = DemoMode.region(current.region),
            conditionText = localizedConditionText(app, current),
        )
        return WatchPayload.of(
            snapshot = shown,
            sourceName = WeatherProviders.byId(snapshot.providerId).displayName,
            units = WeatherUnits.from(settings),
            iconStyle = settings.getWeatherIconStyle(),
            aqi = aqi(app, settings),
            hiddenAlertIds = settings.hiddenAlertIds(),
            now = System.currentTimeMillis(),
            simulated = simulated != null,
            timeOfDay = settings.getSimulatedTimeOfDay(),
            glow = settings.isWatchGlowEnabled(),
            animations = settings.isWatchAnimationsEnabled(),
            layers = settings.getSimulatedWeather()?.spec?.layers?.map(EffectLayer::of),
        )
    }

    // The developer options as the widgets apply them, or null when none are on.
    private fun simulate(app: Context, settings: SettingsRepository, snapshot: WeatherSnapshot): WeatherSnapshot? {
        val weather = settings.getSimulatedWeather()
        val timeOfDay = settings.getSimulatedTimeOfDay()
        val tempC = settings.getSimulatedTempC()
        val alertId = settings.getSimulatedAlertId()
        val rainId = settings.getSimulatedRainId()
        if (listOf(weather, timeOfDay, tempC, alertId, rainId).all { it == null }) return null
        val clock = System.currentTimeMillis()
        val now = WeatherSimulation.timeFor(snapshot, timeOfDay, clock)
        var result = if (weather == null) {
            snapshot.atTime(now) { WeatherFormat.conditionLabel(app, it) }
        } else {
            WeatherSimulation.apply(snapshot, weather, app)
        }
        result = WeatherSimulation.withTimeOfDay(result, timeOfDay)
        tempC?.let { result = result.copy(tempC = it) }
        WeatherSimulation.alertsFor(alertId, clock, app)?.let { result = result.copy(alerts = it) }
        return WeatherSimulation.rainFor(result, rainId, clock)
    }

    private suspend fun aqi(app: Context, settings: SettingsRepository): AqiData? {
        if (AqiProviders.resolve(settings.getAqiProvider()) == AqiProviders.OFF_ID) return null
        return try {
            AqiRepository.current(app)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private val SENT_SETTINGS = setOf(
        SettingsRepository.KEY_WEATHER_ICON_STYLE,
        SettingsRepository.KEY_WEATHER_UNITS,
        SettingsRepository.KEY_WEATHER_WIND_UNIT,
        SettingsRepository.KEY_WEATHER_PRESSURE_UNIT,
        SettingsRepository.KEY_WEATHER_DISTANCE_UNIT,
        SettingsRepository.KEY_WEATHER_PRECIPITATION_UNIT,
        SettingsRepository.KEY_HIDDEN_ALERTS,
        SettingsRepository.KEY_AQI_PROVIDER,
        SettingsRepository.KEY_DEBUG_DEMO_MODE,
        SettingsRepository.KEY_WATCH_GLOW,
        SettingsRepository.KEY_WATCH_ANIMATIONS,
        SettingsRepository.KEY_DEVELOPER_MODE_ENABLED,
        SettingsRepository.KEY_DEBUG_SIMULATED_WEATHER,
        SettingsRepository.KEY_DEBUG_SIMULATED_TIME,
        SettingsRepository.KEY_DEBUG_SIMULATED_TEMP,
        SettingsRepository.KEY_DEBUG_SIMULATED_ALERT,
        SettingsRepository.KEY_DEBUG_SIMULATED_RAIN,
    )
}
