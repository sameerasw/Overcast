package com.sameerasw.overcast.weather.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Keeps placed widgets on the current hour between refreshes, using the saved forecast. Fetching weather
// stays with WeatherRefreshWorker, which follows the interval the user picked.
internal object WidgetRedraw {
    private const val ACTION_REDRAW = "com.sameerasw.overcast.action.REDRAW_WIDGETS"
    private const val INTERVAL_MS = 30 * 60_000L
    private const val WINDOW_MS = 10 * 60_000L
    private const val UNLOCK_GAP_MS = 5 * 60_000L
    private const val TIMEOUT_MS = 8_000L
    const val ACTION_REFRESH = "com.sameerasw.overcast.action.REFRESH_WIDGET"

    fun refreshIntent(context: Context, appWidgetId: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        appWidgetId,
        Intent(context, WidgetRedrawReceiver::class.java)
            .setAction(ACTION_REFRESH)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    @Volatile private var drawnAt: Long? = null
    @Volatile private var nightMode: Int? = null
    @Volatile private var receiverRegistered = false

    fun start(context: Context) {
        nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (!receiverRegistered) {
            receiverRegistered = true
            ContextCompat.registerReceiver(context.applicationContext, WidgetRedrawReceiver(), IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        schedule(context)
    }

    fun onConfigurationChanged(context: Context, config: Configuration) {
        val mode = config.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (mode == nightMode) return
        nightMode = mode
        WeatherWidgetUpdater.updateAll(context)
    }

    // RTC rather than RTC_WAKEUP: nobody sees a widget while the phone sleeps, so a due alarm can wait for it to wake.
    fun schedule(context: Context) {
        if (!WeatherWidgetUpdater.hasWidgets(context)) return
        context.getSystemService(AlarmManager::class.java)
            ?.setWindow(AlarmManager.RTC, nextRedrawAt(System.currentTimeMillis()), WINDOW_MS, pendingIntent(context))
    }

    fun cancelIfUnused(context: Context) {
        if (WeatherWidgetUpdater.hasWidgets(context)) return
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
    }

    suspend fun redraw(context: Context) {
        drawnAt = SystemClock.elapsedRealtime()
        withTimeoutOrNull(TIMEOUT_MS) { WeatherWidgetUpdater.redrawAll(context) }
    }

    suspend fun onBroadcast(context: Context, action: String?) {
        when (action) {
            ACTION_REDRAW -> {
                schedule(context)
                redraw(context)
            }
            Intent.ACTION_USER_PRESENT -> if (dueOnUnlock(drawnAt, SystemClock.elapsedRealtime())) redraw(context)
        }
    }

    // On the hour and half hour, so a new hour shows up soon after it starts.
    internal fun nextRedrawAt(now: Long): Long = (now / INTERVAL_MS + 1) * INTERVAL_MS

    internal fun dueOnUnlock(drawnAt: Long?, now: Long): Boolean = drawnAt == null || now - drawnAt >= UNLOCK_GAP_MS

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, WidgetRedrawReceiver::class.java).setAction(ACTION_REDRAW),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class WidgetRedrawReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        val result = goAsync()
        scope.launch {
            try {
                if (intent?.action == WidgetRedraw.ACTION_REFRESH) {
                    val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                    if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        refreshWidgetWeather(app, WidgetConfigStore(app).location(id))
                    }
                } else if (WeatherWidgetUpdater.hasWidgets(app)) {
                    WidgetRedraw.onBroadcast(app, intent?.action)
                }
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
