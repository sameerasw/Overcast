package com.sameerasw.overcast.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.scene.SceneRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val SCENE_MIN_TOP = 0.42f
private const val SHORT_MIN_TOP = 0.1f
private const val SHORT_FIT = 0.55f
private const val ROOMY_FIT = 0.9f
private const val MAX_LIFT = 0.3f
private val LIFT_MIN_HEIGHT = 120.dp

internal object WidgetScenes {
    private const val RETRY_MS = 60 * 60_000L

    private val tried = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Returns what the device already knows. A place without a scene yet is looked up once, then the widgets redraw.
    suspend fun scene(context: Context, location: WidgetLocation, placeName: String?): LocationScene? {
        val app = context.applicationContext
        if (DemoMode.enabled) return null
        SettingsRepository(app).getSimulatedScene()?.let { id -> LocationScene.simulated(id, SceneCatalog.load(app))?.let { return it } }
        val spot = (if (WidgetPlaces.followsApp(app, location)) WeatherRepository.lastKnownLocation(app) else WidgetPlaces.spot(app, location)) ?: return null
        SceneRepository.knownScene(app, spot.latitude, spot.longitude)?.let { return it }
        if (placeName != null) lookUp(app, spot, placeName)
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

// Stays in the lower part of the widget. Where it doesn't fit, the ground is cut off rather than the skyline.
// Short widgets start it higher up, or only the tips of the buildings would show.
internal fun sceneTop(width: Float, height: Float): Float {
    val scene = width * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH
    val room = ((height / scene - SHORT_FIT) / (ROOMY_FIT - SHORT_FIT)).coerceIn(0f, 1f)
    return maxOf(height - scene, height * (SHORT_MIN_TOP + (SCENE_MIN_TOP - SHORT_MIN_TOP) * room))
}

// The height left for content, so taller widgets keep it clear of the scene.
internal fun liftedHeight(height: Dp): Dp = height - ((height - LIFT_MIN_HEIGHT) * 0.5f).coerceIn(0.dp, height * MAX_LIFT)

internal fun WidgetWeather?.hasScene(mode: WidgetBackground): Boolean = mode.canShowScene && this?.scene != null

internal fun showsScene(context: Context, appWidgetId: Int): Boolean {
    val receiver = AppWidgetManager.getInstance(context)?.getAppWidgetInfo(appWidgetId)?.provider?.className ?: return false
    val store = WidgetConfigStore(context)
    return store.showsScene(appWidgetId, store.background(appWidgetId, defaultWidgetBackground(receiver)))
}
