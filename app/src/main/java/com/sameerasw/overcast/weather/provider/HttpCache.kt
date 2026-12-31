package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.OvercastApp
import com.sameerasw.overcast.data.repository.SettingsRepository
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object HttpCache {
    private const val DIRECTORY = "http_responses"
    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 60 * MINUTE_MS
    private const val DAY_MS = 24 * HOUR_MS
    private const val RATE_LIMIT_COOLDOWN_MS = 2 * MINUTE_MS

    private val locks = ConcurrentHashMap<String, Mutex>()
    private val blockedHosts = ConcurrentHashMap<String, Long>()
    @Volatile private var lastPrunedAt = 0L

    // On disk so that restarts and reinstalls don't spend the providers' quotas again.
    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), fresh: Boolean = false, load: suspend () -> String): String {
        val headerKey = headers.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}=${it.value}" }
        val key = hash("$url\n$headerKey")
        return locks.getOrPut(key) { Mutex() }.withLock {
            val file = withContext(Dispatchers.IO) { File(directory(), key) }
            val frozen = SettingsRepository(OvercastApp.context).isApiFrozen()
            if (frozen || !fresh) read(file, if (frozen) Long.MAX_VALUE else maxAge(url))?.let { return@withLock it }
            val host = URL(url).host
            if (System.currentTimeMillis() < (blockedHosts[host] ?: 0L)) {
                throw WeatherProviderException(WeatherProviderException.Reason.RATE_LIMITED)
            }
            try {
                load().also { write(file, it) }
            } catch (e: WeatherProviderException) {
                if (e.reason == WeatherProviderException.Reason.RATE_LIMITED) {
                    blockedHosts[host] = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                }
                throw e
            }
        }
    }

    private fun maxAge(url: String): Long = when {
        "archive-api." in url || "geocod" in url || "/geo/1.0/" in url || "/cities/" in url || "/v1/elevation" in url ||
            "nominatim." in url || url.endsWith("/api/data/meteo") || url.endsWith("/${ImdProvider.STATION_LIST}") -> DAY_MS
        "ensemble-api." in url || "seasonal-api." in url || "flood-api." in url || "swpc.noaa.gov" in url -> 3 * HOUR_MS
        "past_days=" in url -> 6 * HOUR_MS
        "marine-api." in url -> HOUR_MS
        "air-quality-api." in url || "cloud_cover,precipitation&forecast_hours" in url ||
            "alerts.kde.org/alert/" in url && "/area?" !in url -> 30 * MINUTE_MS
        else -> 5 * MINUTE_MS
    }

    private fun directory() = File(OvercastApp.context.cacheDir, DIRECTORY).apply { mkdirs() }

    private suspend fun read(file: File, maxAge: Long): String? = withContext(Dispatchers.IO) {
        runCatching { file.takeIf { System.currentTimeMillis() - it.lastModified() < maxAge }?.readText() }.getOrNull()
    }

    private suspend fun write(file: File, body: String) = withContext(Dispatchers.IO) {
        runCatching {
            prune(file.parentFile)
            val temp = File(file.path + ".tmp")
            temp.writeText(body)
            temp.renameTo(file)
        }
        Unit
    }

    private fun prune(directory: File?) {
        val now = System.currentTimeMillis()
        if (now - lastPrunedAt < HOUR_MS || SettingsRepository(OvercastApp.context).isApiFrozen()) return
        lastPrunedAt = now
        val cutoff = now - DAY_MS
        directory?.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    private fun hash(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
