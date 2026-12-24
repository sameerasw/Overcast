/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Weather Sharing
 * File: WeatherContentProvider.kt
 * Description: Lets other apps read the weather and icons once the user allows it. Documented in docs/WEATHER_API.md.
 */

package com.sameerasw.overcast.weather.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.graphics.drawable.toBitmap
import com.sameerasw.overcast.BuildConfig
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.provider.WeatherProviders
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.runBlocking

// Reading is guarded by the READ_WEATHER permission in the manifest, which Android asks the user about for each app.
class WeatherContentProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val app = requireNotNull(context).applicationContext
        val match = MATCHER.match(uri)
        require(match in CURRENT..ALERTS) { "Unknown uri $uri" }
        runBlocking { WeatherRepository.ensureLoaded(app) }
        val table = table(app, match)
        val columns = projection?.toList() ?: table.columns
        val indices = columns.map { name -> table.columns.indexOf(name).also { require(it >= 0) { "Unknown column $name" } } }
        return MatrixCursor(columns.toTypedArray(), table.rows.size).apply {
            table.rows.forEach { row -> addRow(indices.map { row[it] }) }
            setNotificationUri(app.contentResolver, URI)
        }
    }

    private fun table(app: Context, match: Int): SharedTable {
        val now = System.currentTimeMillis()
        val settings = SettingsRepository(app)
        val snapshot = WeatherRepository.state.value.snapshot
        val icons = iconSet(app, settings)
        val shared = SharedWeather(
            now = now,
            zone = WeatherTime.zoneOf(snapshot),
            label = { WeatherFormat.conditionLabel(app, it) },
            iconUri = { condition, isDay -> iconUri(condition, isDay, icons.id) },
            iconTintable = { condition, isDay -> icons.art(condition, isDay).tintable },
        )
        return when (match) {
            CURRENT -> shared.current(
                snapshot?.atTime(now) { WeatherFormat.conditionLabel(app, it) },
                location = DemoMode.name(snapshot?.locationName.orEmpty()),
                source = snapshot?.let { WeatherProviders.byId(it.providerId).displayName }.orEmpty(),
                units = WeatherUnits.from(settings),
            )
            HOURLY -> shared.hourly(snapshot)
            DAILY -> shared.daily(snapshot)
            else -> shared.alerts(snapshot)
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val app = requireNotNull(context).applicationContext
        if (MATCHER.match(uri) != ICON || mode != "r") throw FileNotFoundException("Can't open $uri")
        val (_, name, time) = uri.pathSegments
        val condition = WeatherCondition.entries.firstOrNull { it.key == name } ?: throw FileNotFoundException("Unknown condition $name")
        val art = iconSet(app, SettingsRepository(app)).art(condition, isDay = time != NIGHT)
        val drawable = WeatherIconPacks.drawable(app, art) ?: throw FileNotFoundException("No icon for $name")
        if (art.tintable) drawable.setTint(Color.WHITE)
        val icon = drawable.toBitmap(ICON_PX, ICON_PX)
        return openPipeHelper(uri, ICON_TYPE, null, icon) { output, _, _, _, bitmap ->
            // The reader may close its end early.
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(output).use { bitmap?.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (_: IOException) {
            }
        }
    }

    override fun getType(uri: Uri): String? = when (MATCHER.match(uri)) {
        CURRENT -> "vnd.android.cursor.item/vnd.$AUTHORITY.current"
        HOURLY -> "vnd.android.cursor.dir/vnd.$AUTHORITY.hourly"
        DAILY -> "vnd.android.cursor.dir/vnd.$AUTHORITY.daily"
        ALERTS -> "vnd.android.cursor.dir/vnd.$AUTHORITY.alerts"
        ICON -> ICON_TYPE
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()

    private fun iconSet(app: Context, settings: SettingsRepository): WeatherIconSet = WeatherIconPacks.resolve(app, settings.getWeatherIconStyle())

    // The style is part of the address so apps that cache images load the new one after it changes.
    private fun iconUri(condition: WeatherCondition, isDay: Boolean, style: String): String =
        URI.buildUpon().appendPath("icon").appendPath(condition.key).appendPath(if (isDay) DAY else NIGHT).appendQueryParameter("style", style).build().toString()

    companion object {
        const val AUTHORITY = "${BuildConfig.APPLICATION_ID}.weather"
        const val PERMISSION = "${BuildConfig.APPLICATION_ID}.permission.READ_WEATHER"
        const val ACTION_UPDATED = "${BuildConfig.APPLICATION_ID}.action.WEATHER_UPDATED"
        val URI: Uri = Uri.parse("content://$AUTHORITY")

        private const val CURRENT = 1
        private const val HOURLY = 2
        private const val DAILY = 3
        private const val ALERTS = 4
        private const val ICON = 5
        private const val DAY = "day"
        private const val NIGHT = "night"
        private const val ICON_PX = 256
        private const val ICON_TYPE = "image/png"

        private val MATCHER = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "current", CURRENT)
            addURI(AUTHORITY, "hourly", HOURLY)
            addURI(AUTHORITY, "daily", DAILY)
            addURI(AUTHORITY, "alerts", ALERTS)
            addURI(AUTHORITY, "icon/*/*", ICON)
        }
    }
}
