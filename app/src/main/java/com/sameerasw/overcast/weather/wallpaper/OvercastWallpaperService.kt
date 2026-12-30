package com.sameerasw.overcast.weather.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import androidx.core.content.ContextCompat
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.features.weather.LIGHTS_FADING_MS
import com.sameerasw.overcast.ui.features.weather.LIGHTS_IDLE_MS
import com.sameerasw.overcast.ui.features.weather.SCENE_ASPECT
import com.sameerasw.overcast.ui.features.weather.SCENE_FADE_START
import com.sameerasw.overcast.ui.features.weather.SNOW_BUILD_S
import com.sameerasw.overcast.ui.features.weather.SNOW_HEAD_START
import com.sameerasw.overcast.ui.features.weather.SceneMotion
import com.sameerasw.overcast.ui.features.weather.TRAFFIC_SESSIONS
import com.sameerasw.overcast.ui.features.weather.WeatherPalette
import com.sameerasw.overcast.ui.features.weather.atSkyTime
import com.sameerasw.overcast.ui.features.weather.drawSkyBody
import com.sameerasw.overcast.ui.features.weather.lightsFadeStart
import com.sameerasw.overcast.ui.features.weather.sceneTint
import com.sameerasw.overcast.ui.features.weather.skySunAnchor
import com.sameerasw.overcast.ui.features.weather.snowTint
import com.sameerasw.overcast.utils.DeviceUtils
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.effects.FIREWORK_VOLLEYS
import com.sameerasw.overcast.weather.effects.FIREWORK_VOLLEY_S
import com.sameerasw.overcast.weather.effects.LIGHT_EFFECT_INK
import com.sameerasw.overcast.weather.effects.SkyTraffic
import com.sameerasw.overcast.weather.effects.SunAnchor
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.WeatherEffectsRenderer
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.effects.drawFireworkGlow
import com.sameerasw.overcast.weather.effects.drawFireworks
import com.sameerasw.overcast.weather.effects.drawSkyTraffic
import com.sameerasw.overcast.weather.effects.drawStormLight
import com.sameerasw.overcast.weather.effects.fireworkFlares
import com.sameerasw.overcast.weather.effects.isBusy
import com.sameerasw.overcast.weather.effects.isNewYearsDay
import com.sameerasw.overcast.weather.effects.lightningGlow
import com.sameerasw.overcast.weather.effects.stormShade
import com.sameerasw.overcast.weather.effects.withoutStars
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.scene.SceneLights
import com.sameerasw.overcast.weather.scene.ScenePlace
import com.sameerasw.overcast.weather.scene.ScenePlanes
import com.sameerasw.overcast.weather.scene.ScenePlanesStore
import com.sameerasw.overcast.weather.scene.SceneRepository
import com.sameerasw.overcast.weather.scene.SceneWeather
import com.sameerasw.overcast.weather.scene.WATER_FADE_START
import com.sameerasw.overcast.weather.scene.planes
import com.sameerasw.overcast.weather.widget.isSystemDark
import com.sameerasw.overcast.weather.widget.usesLightSky
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

class OvercastWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = WeatherEngine()

    private inner class WeatherEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private val handler = Handler(Looper.getMainLooper())
        private val settings = SettingsRepository(applicationContext)
        private val renderer = WeatherEffectsRenderer()
        private val drawScope = CanvasDrawScope()
        private val density = Density(resources.displayMetrics.density)
        private val skyPaint = Paint()
        private val scenePaint = Paint()
        private val fadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        private var realSnapshot: WeatherSnapshot? = null
        private var shown: Presentation? = null
        private val planePaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val snowPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var sceneWeather: SceneWeather? = null
        private var haze = 0f
        private var lyingSnow = 0f
        private var scenePlanes: ScenePlanes? = null
        private var sceneLights: SceneLights? = null
        private var loadedScene: LocationScene? = null
        private var place: PlaceScene? = null
        private var lightsJob: Job? = null
        private val sceneLayer = CachedLayer("scene")
        private val lightsLayer = CachedLayer("lights")
        private var planesVersion = 0
        private var surfaceWidth = 0
        private val clock by lazy { WallpaperClock(applicationContext) }
        private var clockStyle = loadClockStyle()
        private var clockReveal = 0f
        private val lightsFadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        private var sceneJob: Job? = null
        private var visible = false
        private var offsetX = 0.5f
        private val start = System.nanoTime()
        private var lastFrame = 0L
        private var fireworksStart = 0L
        private var fireworksArmed = true
        private var fireworksVolley = 0
        private var traffic = SkyTraffic.None
        private var trafficTime = 0f
        private val trafficSession = Random.nextInt(TRAFFIC_SESSIONS)
        private val motion = SceneMotion()
        private var zoom = 1f
        private var zoomVelocity = 0f
        private var systemZoom = 0f

        private val keyguard = getSystemService(KeyguardManager::class.java)
        private var locked = false
        private val power = getSystemService(PowerManager::class.java)
        private var lockCheckedAt = 0L
        private var theme = settings.getWallpaperTheme()
        private var smooth = settings.isWallpaperSmoothEnabled()
        private var skyKey: List<Any>? = null
        private var reportedColors: ReportedColors? = null
        private var fadeTop = Float.NaN
        private var fadeBottom = Float.NaN

        private val frame = object : Runnable {
            override fun run() {
                drawFrame()
                scheduleNext()
            }
        }

        private val vsyncFrame = Choreographer.FrameCallback {
            drawFrame()
            scheduleNext()
        }

        private fun scheduleNext() {
            if (!visible) return
            if (smooth) Choreographer.getInstance().postFrameCallback(vsyncFrame) else handler.postDelayed(frame, FRAME_MS)
        }

        private fun stopFrames() {
            handler.removeCallbacks(frame)
            Choreographer.getInstance().removeFrameCallback(vsyncFrame)
        }

        private fun checkLock(nanos: Long) {
            if (nanos - lockCheckedAt < LOCK_CHECK_NS) return
            lockCheckedAt = nanos
            locked = keyguard?.isKeyguardLocked == true
        }

        private fun advanceZoom(dt: Float) {
            val target = if (locked) LOCKED_ZOOM else 1f
            val force = ZOOM_STIFFNESS * (target - zoom) - 2f * sqrt(ZOOM_STIFFNESS) * zoomVelocity
            zoomVelocity += force * dt
            zoom += zoomVelocity * dt
        }

        private fun loadClockStyle() = if (settings.isWallpaperClockEnabled()) WallpaperClockStyle.load(applicationContext, settings) else null

        private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            shown = null
            clockStyle = loadClockStyle()
            theme = settings.getWallpaperTheme()
            if (key == SettingsRepository.KEY_DEBUG_SIMULATED_FIREWORKS) fireworksArmed = true
            if (key == SettingsRepository.KEY_DEBUG_SIMULATED_SKY_TRAFFIC) trafficTime = 0f
            val nextSmooth = settings.isWallpaperSmoothEnabled()
            if (nextSmooth != smooth) {
                smooth = nextSmooth
                stopFrames()
                scheduleNext()
            }
            loadScene()
        }

        private val screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                fireworksArmed = true
                reportColors()
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            ContextCompat.registerReceiver(applicationContext, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
            settings.registerChangeListener(settingsListener)
            scope.launch { SceneCatalog.scenes.drop(1).collect { loadScene() } }
            scope.launch {
                WeatherRepository.ensureLoaded(applicationContext)
                if (WeatherRepository.isStale(applicationContext)) launch { WeatherRepository.refresh(applicationContext) }
                WeatherRepository.state.collect { state ->
                    val placeChanged = state.snapshot?.locationName != realSnapshot?.locationName
                    realSnapshot = state.snapshot
                    shown = null
                    if (placeChanged || scenePlanes == null) loadScene()
                    reportColors()
                }
            }
        }

        private fun loadScene() {
            val current = realSnapshot ?: return
            sceneJob?.cancel()
            sceneJob = scope.launch {
                val scene = runCatching { SceneRepository.current(applicationContext, current.locationName) }.getOrNull()
                ensureActive()
                if (scene == loadedScene && scenePlanes != null) return@launch
                loadedScene = null
                scenePlanes = scene?.let { withContext(Dispatchers.Default) { ScenePlanesStore.get(applicationContext, it) } }
                place = (scene as? LocationScene.Place)?.place
                fadeTop = Float.NaN
                sceneLights = null
                sceneLights = (scene as? LocationScene.Place)?.let { withContext(Dispatchers.Default) { SceneLights.of(it.place) } }
                loadedScene = scene
            }
        }

        private fun runLights() {
            lightsJob?.cancel()
            lightsJob = scope.launch {
                while (true) {
                    val lights = sceneLights
                    val planes = scenePlanes
                    if (planes == null) {
                        delay(LIGHTS_IDLE_MS)
                        continue
                    }
                    val width = surfaceWidth
                    val presentation = present(System.currentTimeMillis())
                    val ink = sceneTint(presentation.palette).toArgb()
                    val wideHaze = haze
                    val fading = withContext(Dispatchers.Default) {
                        val sceneWidth = width * (1f + 2f * PARALLAX)
                        if (planes.prepare(ceil(sceneWidth).toInt(), ceil(width * SCENE_ASPECT).toInt())) planesVersion++
                        lights?.step(planes, presentation.night, SystemClock.uptimeMillis(), presentation.animated, ink, wideHaze) == true || !planes.isReady
                    }
                    delay(if (fading) LIGHTS_FADING_MS else LIGHTS_IDLE_MS)
                }
            }
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? {
            val colors = reportedColors ?: currentColors()?.also { reportedColors = it } ?: return null
            val primary = Color.valueOf(colors.primary)
            val secondary = Color.valueOf(colors.secondary)
            val tertiary = Color.valueOf(colors.tertiary)
            if (!colors.isLight || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return WallpaperColors(primary, secondary, tertiary)
            return WallpaperColors(primary, secondary, tertiary, WallpaperColors.HINT_SUPPORTS_DARK_TEXT)
        }

        private fun currentColors(): ReportedColors? {
            val presentation = present(System.currentTimeMillis())
            if (presentation.snapshot == null) return null
            return with(presentation.palette) { ReportedColors(accent.toArgb(), glow.toArgb(), glowSecondary.toArgb(), isLight) }
        }

        private fun reportColors() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return
            val reported = reportedColors
            val themeChanged = reported != null && reported.isLight != isLightSky()
            if (reported != null && !themeChanged && power?.isInteractive != false) return
            val colors = currentColors() ?: return
            if (colors == reportedColors) return
            reportedColors = colors
            notifyColorsChanged()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            stopFrames()
            lightsJob?.cancel()
            if (visible) {
                clockStyle = loadClockStyle()
                runLights()
                lastFrame = 0L
                lockCheckedAt = 0L
                handler.post(frame)
            } else if (power?.isInteractive == false) {
                zoom = 0f
                zoomVelocity = 0f
                clockReveal = 0f
            }
        }

        override fun onZoomChanged(zoom: Float) {
            systemZoom = zoom.coerceIn(0f, 1f)
            if (!visible && surfaceHolder.surface?.isValid == true) drawFrame()
        }

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xOffsetStep: Float, yOffsetStep: Float, xPixelOffset: Int, yPixelOffset: Int) {
            offsetX = xOffset
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            stopFrames()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            stopFrames()
            applicationContext.unregisterReceiver(screenOffReceiver)
            settings.unregisterChangeListener(settingsListener)
            scope.cancel()
            super.onDestroy()
        }

        private fun isLightSky() = usesLightSky(fullLight = true, themeMode = theme, systemDark = isSystemDark())

        private fun present(now: Long): Presentation {
            val light = isLightSky()
            shown?.takeIf { now / 60_000L == it.minute && it.palette.isLight == light }?.let { return it }
            val simulation = settings.getSimulatedWeather()
            val timeOverride = settings.getSimulatedTimeOfDay()
            val tempOverride = settings.getSimulatedTempC()
            val fetched = realSnapshot
                ?.let { real ->
                    simulation?.let { WeatherSimulation.apply(real, it) }
                        ?: real.atTime(WeatherSimulation.timeFor(real, timeOverride, now)) { WeatherFormat.conditionLabel(applicationContext, it) }
                }
                ?.let { WeatherSimulation.withTimeOfDay(it, timeOverride) }
                ?.let { s -> tempOverride?.let { s.copy(tempC = it) } ?: s }
            val clock = WeatherSimulation.timeFor(fetched, timeOverride, now)
            val snapshot = fetched?.atSkyTime(clock)
            val effects = snapshot != null && settings.isWallpaperEffectsEnabled() && settings.isWeatherEffectsEnabled() && !DeviceUtils.isPowerSaveMode(applicationContext)
            val spec = (if (effects && snapshot != null) simulation?.spec ?: WeatherEffectSpec.from(snapshot) else WeatherEffectSpec.None)
                .let { if (light) it.withoutStars() else it }
            val fireworks = effects && snapshot != null && (settings.isFireworksSimulated() || isNewYearsDay(now, WeatherTime.zoneOf(snapshot)))
            val night = snapshot?.let { NightMoment.of(it, clock) }
            val traffic = snapshot?.let { SkyTraffic.of(night, it.condition, trafficSession, settings.isSkyTrafficSimulated()) } ?: SkyTraffic.None
            return Presentation(snapshot, WeatherPalette.from(snapshot, clock, timeOverride, light), spec, clock, now / 60_000L, fireworks, night, effects, traffic, snapshot?.let { SceneWeather.of(it) } ?: SceneWeather.Clear).also { shown = it }
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                draw(canvas)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
            if (reportedColors?.isLight == !isLightSky()) reportColors()
        }

        private fun draw(canvas: Canvas) {
            val width = canvas.width.toFloat()
            val height = canvas.height.toFloat()
            surfaceWidth = canvas.width
            val now = System.currentTimeMillis()
            val nanos = System.nanoTime()
            checkLock(nanos)
            val dt = if (lastFrame == 0L) 0f else ((nanos - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.1f)
            lastFrame = nanos
            advanceZoom(dt)
            val presentation = present(now)
            val palette = presentation.palette
            val intro = zoom * (1f - systemZoom * OVERLAY_DEPTH)

            val colors = intArrayOf(palette.glow.toArgb(), palette.glowSecondary.toArgb(), palette.base.toArgb(), palette.base.toArgb())
            val key = listOf(height, colors[0], colors[1], colors[2])
            if (key != skyKey) {
                skyPaint.shader = LinearGradient(0f, 0f, 0f, height, colors, floatArrayOf(0f, 0.4f, 0.8f, 1f), Shader.TileMode.CLAMP)
                skyKey = key
            }
            canvas.drawRect(0f, 0f, width, height, skyPaint)

            val composeCanvas = ComposeCanvas(canvas)
            presentation.snapshot?.let { snapshot ->
                val skyHeight = height * SKY_FRACTION
                canvas.save()
                lerp(SKY_START_SCALE, 1f, intro).let { canvas.scale(it, it, width / 2f, skyHeight * 0.66f) }
                drawScope.draw(density, LayoutDirection.Ltr, composeCanvas, Size(width, skyHeight)) { drawSkyBody(snapshot, presentation.clock) }
                canvas.restore()
            }

            if (presentation.fireworks && fireworksArmed && visible && !locked && power?.isInteractive != false) {
                fireworksVolley = Random.nextInt(FIREWORK_VOLLEYS)
                fireworksArmed = false
                fireworksStart = nanos
            }
            val showTime = ((nanos - fireworksStart) / 1_000_000_000f)
                .takeIf { presentation.fireworks && fireworksStart != 0L && it < FIREWORK_VOLLEY_S }
            val bottom = height * SCENE_BOTTOM
            canvas.save()
            lerp(SCENE_START_SCALE, 1f, intro).let { canvas.scale(it, it, width / 2f, bottom) }
            if (presentation.animated && presentation.snapshot != null) {
                motion.spin(presentation.snapshot.windKph, dt)
                trafficTime += dt
                if (!traffic.isBusy(trafficTime)) traffic = presentation.traffic
            }
            val t = (nanos - start) / 1_000_000_000f
            val flash = presentation.spec.layers.filterIsInstance<WeatherEffectLayer.Lightning>().firstOrNull()?.let { lightningGlow(t) * it.intensity } ?: 0f
            advanceAtmosphere(presentation, dt)
            scenePlanes?.let {
                it.haze = (haze * HAZE_STEPS).roundToInt() / HAZE_STEPS * (1f - flash)
                it.snow = (lyingSnow * SNOW_STEPS).roundToInt() / SNOW_STEPS
                it.bladeTurn = motion.bladeTurn
                it.wheelTurn = motion.wheelTurn
            }
            val isSkyBusy = presentation.animated && traffic.isBusy(trafficTime)
            if (showTime != null || isSkyBusy) {
                val sky = canvas.saveLayer(0f, 0f, width, bottom, null)
                drawScope.draw(density, LayoutDirection.Ltr, composeCanvas, Size(width, bottom)) {
                    if (isSkyBusy) drawSkyTraffic(traffic, trafficTime, sceneTint(palette))
                    if (showTime != null) drawFireworks(showTime, volley = fireworksVolley)
                }
                scenePlanes?.hide(canvas, scenePlace(width, bottom, intro))
                canvas.restoreToCount(sky)
            }
            val sceneTime = if (presentation.animated) t else 0f
            scenePlanes?.let { planes ->
                drawScene(canvas, planes, palette, width, bottom, intro, showTime, flash)
                sceneLights?.let { drawLights(canvas, it, planes, width, bottom, intro, sceneTime, showTime) }
            }
            // The lock screen already shows one.
            clockReveal = if (locked) 0f else (clockReveal + dt / CLOCK_ENTER_S).coerceAtMost(1f)
            clockStyle?.let { style ->
                val place = scenePlace(width, bottom, intro)
                val planes = scenePlanes.takeIf { style.behindScene }
                clock.draw(canvas, style, width, height, density.density, now, clockReveal, place.top, palette.onBase.toArgb(), planes?.let { { layer: Canvas -> it.hide(layer, place) } })
            }
            canvas.restore()

            renderer.update(presentation.spec, if (palette.isLight) LIGHT_EFFECT_INK else ComposeColor.White)
            canvas.save()
            lerp(EFFECTS_START_SCALE, 1f, intro).let { canvas.scale(it, it, width / 2f, height / 2f) }
            drawScope.draw(density, LayoutDirection.Ltr, composeCanvas, Size(width, height)) {
                val anchor = presentation.snapshot?.let { sunInEffects(it, presentation.clock, width, height, intro) }
                renderer.draw(this, t, dt, EFFECT_STRENGTH, anchor)
            }
            canvas.restore()
        }

        // The sky and the effects zoom around different points, so the rays' origin is mapped from one to the other.
        private fun DrawScope.sunInEffects(snapshot: WeatherSnapshot, time: Long, width: Float, height: Float, intro: Float): SunAnchor? {
            val skyHeight = height * SKY_FRACTION
            val anchor = skySunAnchor(snapshot, time, Size(width, skyHeight)) ?: return null
            val skyPivot = Offset(width / 2f, skyHeight * 0.66f)
            val effectsPivot = Offset(width / 2f, height / 2f)
            val onScreen = skyPivot + (anchor.offset - skyPivot) * lerp(SKY_START_SCALE, 1f, intro)
            return SunAnchor(effectsPivot + (onScreen - effectsPivot) / lerp(EFFECTS_START_SCALE, 1f, intro), anchor.strength)
        }

        // Steps of half a pixel, so a scene that's as good as still isn't drawn again.
        private fun scenePlace(width: Float, bottom: Float, intro: Float): ScenePlace {
            val bleed = width * PARALLAX
            val height = width * SCENE_ASPECT
            return ScenePlace(
                left = -bleed,
                top = bottom - height,
                width = width + 2 * bleed,
                height = height,
                shift = ((0.5f - offsetX) * 4f * bleed).roundToInt() / 2f,
                sink = ((1f - intro) * width * SCENE_SINK * 2f).roundToInt() / 2f,
            )
        }

        private fun drawScene(canvas: Canvas, planes: ScenePlanes, palette: WeatherPalette, width: Float, bottom: Float, intro: Float, showTime: Float?, flash: Float) {
            if (!planes.isReady) return
            val place = scenePlace(width, bottom, intro)
            val top = place.top
            val right = place.left + place.width
            planePaint.color = stormShade(sceneTint(palette), flash).toArgb()
            snowPaint.color = stormShade(snowTint(palette), flash).toArgb()
            if (top != fadeTop || bottom != fadeBottom) {
                fadePaint.shader = LinearGradient(
                    0f, top, 0f, bottom,
                    intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                    floatArrayOf(0f, if (this.place?.hasWater == true) WATER_FADE_START else SCENE_FADE_START, 1f),
                    Shader.TileMode.CLAMP,
                )
                this.place?.let {
                    val start = lerp(top, bottom, lightsFadeStart(it))
                    lightsFadePaint.shader = LinearGradient(0f, start, 0f, bottom, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                fadeTop = top
                fadeBottom = bottom
            }
            val key = listOf<Any>(
                planes, planesVersion, planePaint.color, snowPaint.color, planes.haze, planes.snow, place.shift, place.sink, width, bottom, flash,
                if (planes.hasBlades) planes.bladeTurn else 0f, if (planes.hasWheels) planes.wheelTurn else 0f, showTime ?: -1f,
            )
            sceneLayer.draw(canvas, key, floor(place.left).toInt(), floor(top).toInt(), ceil(right).toInt(), ceil(bottom).toInt()) { layer ->
                val faint = layer.saveLayer(place.left, top, right, bottom, scenePaint.apply { alpha = (SCENE_ALPHA * 255).toInt() })
                if (flash > 0f) {
                    layer.save()
                    layer.translate(0f, top)
                    drawScope.draw(density, LayoutDirection.Ltr, ComposeCanvas(layer), Size(width, bottom - top)) { drawStormLight(flash) }
                    layer.restore()
                }
                planes.draw(layer, place, planePaint)
                if (planes.snow > 0f) planes.drawSnow(layer, place, snowPaint)
                if (showTime != null) {
                    drawScope.draw(density, LayoutDirection.Ltr, ComposeCanvas(layer), Size(width, bottom)) { drawFireworkGlow(showTime, size, volley = fireworksVolley) }
                }
                layer.drawRect(place.left, top, right, bottom, fadePaint)
                layer.restoreToCount(faint)
            }
        }

        private fun drawLights(canvas: Canvas, lights: SceneLights, planes: ScenePlanes, width: Float, bottom: Float, intro: Float, time: Float, showTime: Float?) {
            if (!planes.isReady) return
            val place = scenePlace(width, bottom, intro)
            val right = place.left + place.width
            if (lights.isDark) {
                val key = listOf<Any>(lights, lights.revision, planes, planesVersion, planes.haze, place.shift, place.sink, width, bottom)
                lightsLayer.draw(canvas, key, floor(place.left).toInt(), floor(place.top).toInt(), ceil(right).toInt(), ceil(bottom).toInt()) { layer ->
                    lights.draw(layer, planes, place)
                    layer.drawRect(place.left, place.top, right, bottom, lightsFadePaint)
                }
            }
            val flares = if (showTime != null && this.place?.hasWater == true) fireworkFlares(showTime, Size(width, bottom), fireworksVolley) else emptyList()
            if (lights.moves) lights.drawMoving(canvas, planes, place, time, flares)
        }

        private fun advanceAtmosphere(presentation: Presentation, dt: Float) {
            if (presentation.snapshot == null) return
            val weather = presentation.weather
            if (sceneWeather == null || !presentation.animated) {
                haze = weather.haze
                lyingSnow = if (presentation.animated) weather.snow * SNOW_HEAD_START else weather.snow
            } else {
                haze += (weather.haze - haze) * (1f - exp(-dt / HAZE_S))
                lyingSnow += (weather.snow - lyingSnow).coerceIn(-dt / SNOW_BUILD_S, dt / SNOW_BUILD_S)
            }
            sceneWeather = weather
        }
    }

    private data class ReportedColors(val primary: Int, val secondary: Int, val tertiary: Int, val isLight: Boolean)

    private class Presentation(
        val snapshot: WeatherSnapshot?,
        val palette: WeatherPalette,
        val spec: WeatherEffectSpec,
        val clock: Long,
        val minute: Long,
        val fireworks: Boolean,
        val night: NightMoment?,
        val animated: Boolean,
        val traffic: SkyTraffic,
        val weather: SceneWeather,
    )

    private companion object {
        const val FRAME_MS = 33L
        const val LOCK_CHECK_NS = 150_000_000L
        const val EFFECT_STRENGTH = 1.7f
        const val CLOCK_ENTER_S = 0.9f
        const val SCENE_SINK = 0.05f
        const val SNOW_STEPS = 12f
        const val HAZE_STEPS = 40f
        const val HAZE_S = 1.5f
        const val LOCKED_ZOOM = 0.55f
        const val OVERLAY_DEPTH = 0.6f
        const val ZOOM_STIFFNESS = 22f
        const val SKY_START_SCALE = 1.35f
        const val SCENE_START_SCALE = 0.9f
        const val EFFECTS_START_SCALE = 1.12f
    }
}
