package com.sameerasw.overcast

import com.sameerasw.overcast.weather.notify.QuietTime
import com.sameerasw.overcast.weather.notify.WeatherNotifications
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.supporter.Supporter
import com.sameerasw.overcast.ui.theme.SystemFontState
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.share.WeatherSharing
import com.sameerasw.overcast.weather.watch.WatchSync
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import com.sameerasw.overcast.weather.widget.WidgetRedraw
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

    // Other apps can reach the content provider before onCreate runs.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        context = this
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        WidgetRedraw.onConfigurationChanged(this, newConfig)
    }

    override fun onCreate() {
        super.onCreate()
        SettingsRepository.keepOldDefaults(this)
        SettingsRepository.moveApiKeys(this)
        HapticUtil.initialize(this)
        CompatibilityMode.initialize(this)
        SystemFontState.initialize(this)
        Supporter.initialize(this)
        // Warm the cached snapshot and set up background work off the main thread so the first frames aren't competing with it.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            WeatherRepository.ensureLoaded(applicationContext)
            WeatherWidgetUpdater.refreshPreview(applicationContext)
            WeatherScheduler.schedule(applicationContext, WeatherRepository.config(applicationContext).refreshIntervalMinutes)
            WeatherNotifications.scheduleSummaries(applicationContext)
            WidgetRedraw.start(applicationContext)
            QuietTime.watch(applicationContext)
            launch { WatchSync.watch(applicationContext) }
            WeatherSharing.watch(applicationContext)
        }
    }
}
