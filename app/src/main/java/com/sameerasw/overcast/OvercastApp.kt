package com.sameerasw.overcast

import com.sameerasw.overcast.weather.notify.WeatherNotifications
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import com.sameerasw.overcast.weather.widget.WidgetAlarmScheduler
import com.sameerasw.overcast.weather.widget.WidgetUpdateReceiver
import com.sameerasw.overcast.weather.widget.hasActiveWidgets
import com.sameerasw.overcast.weather.work.WeatherScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OvercastApp : Application() {
    companion object {
        lateinit var context: Context
            private set
    }

    override fun onCreate() {
        super.onCreate()
        context = applicationContext
        HapticUtil.initialize(this)
        CompatibilityMode.initialize(this)
        ContextCompat.registerReceiver(
            this,
            WidgetUpdateReceiver(),
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // Warm the cached snapshot and set up background work off the main thread so the first frames aren't competing with it.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            WeatherRepository.ensureLoaded(applicationContext)
            WeatherWidgetUpdater.refreshPreview(applicationContext)
            WeatherScheduler.schedule(applicationContext, WeatherRepository.config(applicationContext).refreshIntervalMinutes)
            WeatherNotifications.scheduleSummary(applicationContext)
            if (hasActiveWidgets(applicationContext)) {
                WidgetAlarmScheduler.scheduleNext(applicationContext)
            }
        }
    }
}
