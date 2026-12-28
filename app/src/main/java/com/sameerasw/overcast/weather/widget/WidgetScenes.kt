package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.features.weather.drawableRes
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.scene.SceneDrawable
import com.sameerasw.overcast.weather.scene.SceneRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val SCENE_MIN_TOP = 0.12f

internal object WidgetScenes {
    private const val RETRY_MS = 60 * 60_000L

    private val tried = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Returns what the device already knows. A place without a scene yet is looked up once, then the widgets redraw.
    suspend fun scene(context: Context, location: WidgetLocation): LocationScene? {
        val app = context.applicationContext
        val settings = SettingsRepository(app)
        if (!settings.isLocationSceneEnabled() || DemoMode.enabled) return null
        settings.getSimulatedScene()?.let { id -> LocationScene.simulated(id, SceneCatalog.load(app))?.let { return it } }
        val spot = (if (WidgetPlaces.followsApp(app, location)) WeatherRepository.lastKnownLocation(app) else WidgetPlaces.spot(app, location)) ?: return null
        SceneRepository.knownScene(app, spot.latitude, spot.longitude)?.let { return it }
        WidgetHub.weather.value[location.key]?.snapshot?.let { lookUp(app, spot, it.locationName) }
        return null
    }

    private fun lookUp(app: Context, spot: WeatherLocation, placeName: String) {
        val now = SystemClock.elapsedRealtime()
        if (tried[spot.query]?.let { now - it < RETRY_MS } == true) return
        tried[spot.query] = now
        scope.launch {
            val found = runCatching { SceneRepository.sceneFor(app, spot.latitude, spot.longitude, placeName) }.getOrNull()
            if (found != null) WeatherWidgetUpdater.updateAll(app)
        }
    }
}

internal fun LocationScene.drawable(context: Context): Drawable? = when (this) {
    is LocationScene.Generic -> ContextCompat.getDrawable(context, type.drawableRes)?.mutate()
    is LocationScene.Place -> SceneDrawable(place.scene)
}

// Fills the width and stands on the bottom edge. A widget shorter than that keeps the skyline and loses the ground instead.
internal fun sceneTop(width: Float, height: Float): Float =
    maxOf(height - width * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH, height * SCENE_MIN_TOP)
