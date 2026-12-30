package com.sameerasw.overcast.weather.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import com.sameerasw.overcast.weather.model.WeatherLocation
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

object DeviceLocationSource {
    private const val MINUTE_MS = 60_000L
    private const val TIMEOUT_MS = 10_000L
    private const val PICKED_TIMEOUT_MS = 15_000L
    private const val ROUGH_TIMEOUT_MS = 5_000L
    private const val MAX_AGE_MS = MINUTE_MS
    private const val PICKED_MAX_AGE_MS = 10_000L
    private const val MAX_LAST_KNOWN_AGE_MS = 60 * MINUTE_MS
    private const val PICKED_MAX_LAST_KNOWN_AGE_MS = 5 * MINUTE_MS

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            hasPrecisePermission(context)

    fun hasPrecisePermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // One-shot fix, precise only when the user has granted it. Falls back to the last known location, which is what background refreshes usually get.
    // When the user has just picked their current location, it waits longer and doesn't accept an old one.
    suspend fun current(context: Context, picked: Boolean = false): WeatherLocation? {
        if (!hasPermission(context)) return null
        val location = fused(context, picked) ?: platform(context)
        return location?.let { WeatherLocation(it.latitude, it.longitude) }
    }

    private suspend fun fused(context: Context, picked: Boolean): Location? {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val maxAge = if (picked) PICKED_MAX_AGE_MS else MAX_AGE_MS
        val timeout = if (picked) PICKED_TIMEOUT_MS else TIMEOUT_MS
        val precise = if (hasPrecisePermission(context)) client.fix(Priority.PRIORITY_HIGH_ACCURACY, maxAge, timeout) else null
        // Satellites often can't be reached indoors, where Wi-Fi and cell towers still give a good idea.
        return precise ?: client.fix(Priority.PRIORITY_BALANCED_POWER_ACCURACY, maxAge, if (hasPrecisePermission(context)) ROUGH_TIMEOUT_MS else timeout)
            ?: client.lastKnown(if (picked) PICKED_MAX_LAST_KNOWN_AGE_MS else MAX_LAST_KNOWN_AGE_MS)
    }

    @SuppressLint("MissingPermission")
    private suspend fun FusedLocationProviderClient.fix(priority: Int, maxAgeMs: Long, timeoutMs: Long): Location? {
        val tokenSource = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder().setPriority(priority).setMaxUpdateAgeMillis(maxAgeMs).setDurationMillis(timeoutMs).build()
        return try {
            withTimeoutOrNull(timeoutMs) { getCurrentLocation(request, tokenSource.token).awaitOrNull() }
        } catch (_: SecurityException) {
            null
        } finally {
            tokenSource.cancel()
        }
    }

    // An old last-known fix is likely wherever we were hours ago (often home), so it isn't trusted.
    @SuppressLint("MissingPermission")
    private suspend fun FusedLocationProviderClient.lastKnown(maxAgeMs: Long): Location? = try {
        withTimeoutOrNull(ROUGH_TIMEOUT_MS) { lastLocation.awaitOrNull() }?.takeIf { System.currentTimeMillis() - it.time <= maxAgeMs }
    } catch (_: SecurityException) {
        null
    }

    // For phones without Google Play services, or where they aren't allowed to know the location.
    private suspend fun platform(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (hasPrecisePermission(context)) add(LocationManager.GPS_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            channelFlow { providers.forEach { provider -> launch { manager.fix(context, provider)?.let { send(it) } } } }.firstOrNull()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun LocationManager.fix(context: Context, provider: String): Location? = suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        try {
            LocationManagerCompat.getCurrentLocation(this, provider, signal, ContextCompat.getMainExecutor(context)) { if (cont.isActive) cont.resume(it) }
        } catch (_: SecurityException) {
            if (cont.isActive) cont.resume(null)
        } catch (_: IllegalArgumentException) {
            if (cont.isActive) cont.resume(null)
        }
    }

    private suspend fun Task<Location>.awaitOrNull(): Location? = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { if (cont.isActive) cont.resume(it) }
        addOnFailureListener { if (cont.isActive) cont.resume(null) }
        addOnCanceledListener { if (cont.isActive) cont.resume(null) }
    }
}
