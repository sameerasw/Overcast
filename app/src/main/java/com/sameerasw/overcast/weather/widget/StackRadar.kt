package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Size
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.features.weather.BASE_MAP_MATRIX
import com.sameerasw.overcast.ui.features.weather.MAP_BACKGROUND
import com.sameerasw.overcast.ui.features.weather.RADAR_TILES_ACROSS
import com.sameerasw.overcast.ui.features.weather.RAIN_SATURATION
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.provider.ProviderHttp
import com.sameerasw.overcast.weather.radar.MapTile
import com.sameerasw.overcast.weather.radar.RadarProviders
import com.sameerasw.overcast.weather.radar.RadarRepository
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class RadarPicture(val map: Bitmap, val timeMillis: Long?, val credit: String)

internal object StackRadar {
    private const val FRESH_MS = 10 * 60_000L
    private const val KEEP_MS = 60 * 60_000L
    private const val TIMEOUT_MS = 30_000L
    private const val SIDE_PX = 614

    private class Entry(val triedAt: Long, val loadedAt: Long, val picture: RadarPicture?)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Returns what is already loaded and redraws the widgets once a newer map arrives.
    suspend fun picture(context: Context, location: WidgetLocation): RadarPicture? {
        val app = context.applicationContext
        val provider = RadarProviders.resolve(SettingsRepository(app).getRadarProvider())
        if (provider == RadarProviders.OFF_ID) return null
        val spot = (if (WidgetPlaces.followsApp(app, location)) WeatherRepository.lastKnownLocation(app) else WidgetPlaces.spot(app, location)) ?: return null
        val key = "$provider/${spot.query}"
        val now = SystemClock.elapsedRealtime()
        val entry = entries[key]
        if (entry == null || now - entry.triedAt >= FRESH_MS) refresh(app, key, spot, provider)
        return entry?.takeIf { now - it.loadedAt < KEEP_MS }?.picture
    }

    private fun refresh(app: Context, key: String, spot: WeatherLocation, provider: String) {
        if (!loading.add(key)) return
        scope.launch {
            try {
                val picture = try {
                    withTimeoutOrNull(TIMEOUT_MS) { load(app, spot, provider) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val now = SystemClock.elapsedRealtime()
                val known = entries[key]
                entries.values.removeIf { now - it.triedAt >= KEEP_MS }
                entries[key] = Entry(now, if (picture != null) now else known?.loadedAt ?: 0L, picture ?: known?.picture)
                if (picture != null) WeatherWidgetUpdater.updateAll(app)
            } finally {
                loading.remove(key)
            }
        }
    }

    private suspend fun load(app: Context, spot: WeatherLocation, provider: String): RadarPicture? {
        val radar = RadarRepository.around(app, spot)
        val frame = radar.frames.lastOrNull() ?: return null
        val unit = SIDE_PX / RADAR_TILES_ACROSS
        fun place(tile: MapTile): Rect {
            fun edge(centre: Float, at: Float) = (SIDE_PX / 2f + (at - centre) * unit).roundToInt()
            return Rect(
                edge(radar.centerX, tile.x), edge(radar.centerY, tile.y),
                edge(radar.centerX, tile.x + tile.size) + 1, edge(radar.centerY, tile.y + tile.size) + 1,
            )
        }

        val bounds = Rect(0, 0, SIDE_PX, SIDE_PX)
        suspend fun images(tiles: List<MapTile>): List<Pair<Rect, Bitmap?>> = coroutineScope {
            tiles.map { it to place(it) }.filter { (_, area) -> Rect.intersects(area, bounds) }
                .map { (tile, area) -> async { area to image(app, tile.url) } }
                .awaitAll()
        }

        val rain = images(frame.tiles)
        // A missing piece of radar would look like dry weather.
        if (rain.isEmpty() || rain.any { it.second == null }) return null
        val base = images(radar.baseTiles)
        val bitmap = createBitmap(SIDE_PX, SIDE_PX)
        val canvas = Canvas(bitmap)
        canvas.drawColor(MAP_BACKGROUND.toArgb())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(BASE_MAP_MATRIX)
        base.forEach { (area, image) -> if (image != null) canvas.drawBitmap(image, null, area, paint) }
        paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(RAIN_SATURATION) })
        rain.forEach { (area, image) -> if (image != null) canvas.drawBitmap(image, null, area, paint) }
        val source = RadarProviders.all.firstOrNull { it.first == provider }?.second
        return RadarPicture(bitmap, frame.timeMillis, listOfNotNull("© OpenStreetMap", source).joinToString(" · "))
    }

    private suspend fun image(app: Context, url: String): Bitmap? {
        val request = ImageRequest.Builder(app)
            .data(url)
            .addHeader("User-Agent", ProviderHttp.USER_AGENT)
            .size(Size.ORIGINAL)
            .allowHardware(false)
            .build()
        return app.imageLoader.execute(request).drawable?.toBitmap()
    }
}

// The part of the square map that fits the widget's shape, at the map's own resolution.
internal fun radarView(map: Bitmap, widthPx: Float, heightPx: Float, cornerPx: Float, markerPx: Float): Bitmap {
    val shrink = (map.width / maxOf(widthPx, heightPx, 1f)).coerceAtMost(1f)
    val bitmap = createBitmap((widthPx * shrink).roundToInt().coerceAtLeast(1), (heightPx * shrink).roundToInt().coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val area = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
    canvas.clipPath(Path().apply { addRoundRect(area, cornerPx * shrink, cornerPx * shrink, Path.Direction.CW) })
    val share = map.width / maxOf(bitmap.width, bitmap.height).toFloat()
    val halfWidth = bitmap.width * share / 2
    val halfHeight = bitmap.height * share / 2
    val centre = map.width / 2f
    val source = Rect(
        (centre - halfWidth).roundToInt(), (centre - halfHeight).roundToInt(),
        (centre + halfWidth).roundToInt(), (centre + halfHeight).roundToInt(),
    )
    canvas.drawBitmap(map, source, area, Paint(Paint.FILTER_BITMAP_FLAG))
    val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    canvas.drawCircle(area.centerX(), area.centerY(), markerPx * shrink, marker)
    marker.color = 0xFF4C8DF6.toInt()
    canvas.drawCircle(area.centerX(), area.centerY(), markerPx * shrink * 0.66f, marker)
    return bitmap
}

internal fun mapPill(context: Context, text: String, textPx: Float, maxWidthPx: Float): Bitmap {
    val paint = textPaint(context, textPx, 255, shadow = false)
    val padding = textPx * 0.8f
    paint.textSize *= ((maxWidthPx - padding * 2) / paint.measureText(text).coerceAtLeast(1f)).coerceIn(0.1f, 1f)
    val bitmap = createBitmap((paint.measureText(text) + padding * 2).roundToInt().coerceAtLeast(1), (textPx * 1.9f).roundToInt().coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val height = bitmap.height.toFloat()
    canvas.drawRoundRect(
        RectF(0f, 0f, bitmap.width.toFloat(), height), height / 2, height / 2,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 0, 0, 0) },
    )
    canvas.drawText(text, padding, paint.baseline(height / 2), paint)
    return bitmap
}
