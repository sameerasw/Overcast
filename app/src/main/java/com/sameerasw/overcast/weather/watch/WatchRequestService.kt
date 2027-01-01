/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Watch Sync
 * File: WatchRequestService.kt
 * Description: Answers the Wear OS app when it asks for newer weather.
 */

package com.sameerasw.overcast.weather.watch

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.sync.WatchContract
import kotlinx.coroutines.runBlocking

class WatchRequestService : WearableListenerService() {
    // Called on a background thread, and the service stays up until it returns.
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WatchContract.PATH_REFRESH) return
        runBlocking {
            WeatherRepository.ensureLoaded(applicationContext)
            if (WeatherRepository.isStale(applicationContext)) WeatherRepository.refresh(applicationContext)
            WatchSync.send(applicationContext)
        }
    }
}
