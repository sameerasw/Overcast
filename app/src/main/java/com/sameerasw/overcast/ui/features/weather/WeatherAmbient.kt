package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.background
import android.content.SharedPreferences
import android.graphics.Paint
import androidx.compose.runtime.DisposableEffect
import com.sameerasw.overcast.data.repository.SettingsRepository
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.scene.SceneRepository
import com.sameerasw.overcast.weather.scene.SceneType
import com.sameerasw.overcast.weather.scene.WATER_FADE_START
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.ui.components.LocalWeatherIconStyle
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.ui.modifiers.rainOnGlass
import com.sameerasw.overcast.weather.effects.WeatherEffectHaptics
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.WeatherEffects
import com.sameerasw.overcast.weather.effects.drawStormLight
import com.sameerasw.overcast.weather.effects.stormShade
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlinx.coroutines.delay
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import com.sameerasw.overcast.utils.HapticUtil
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import java.util.Calendar

internal val AMBIENT_EDGE_GAP = 16.dp
internal val AMBIENT_TEXT_GAP = 24.dp

// The share of the width the temperature takes when the clock and forecast sit beside it.
internal const val AMBIENT_SPLIT = 0.5f

// The share of the height it may fill there, and the empty share above the digits in its text box.
internal const val AMBIENT_SPLIT_FILL = 0.74f
internal const val AMBIENT_TOP_BLANK = 0.09f
private val AMBIENT_SPLIT_MAX_HEIGHT = 600.dp
private val AMBIENT_SPLIT_MIN_WIDTH = 560.dp

// A phone in landscape is too short to stack the clock, temperature and forecast.
internal fun ambientSideBySide(width: Dp, height: Dp): Boolean =
    height > 0.dp && width > height && height < AMBIENT_SPLIT_MAX_HEIGHT && width >= AMBIENT_SPLIT_MIN_WIDTH
internal const val AMBIENT_SURFACE_PREFIX = "ambient-hourly"

// The gradient and the sun or moon, shared by the main screen and the screensaver.
@Composable
internal fun BoxScope.WeatherSkyBackground(
    snapshot: WeatherSnapshot?,
    now: () -> Long,
    palette: WeatherPalette,
    collapse: () -> Float,
    rise: () -> Float = { 1f },
    haptics: WeatherEffectHaptics? = null,
    lightning: State<Float> = remember { mutableFloatStateOf(0f) },
) {
    Box(
        Modifier
            .matchParentSize()
            .background(
                Brush.verticalGradient(
                    0f to palette.glow,
                    0.4f to palette.glowSecondary,
                    0.8f to palette.base,
                    1f to palette.base,
                ),
            ),
    )
    snapshot?.let { SkyBody(it, now, collapse, rise) }
    val fireworks = rememberFireworksShow(snapshot, collapse, haptics)
    val scene = rememberLocationScene(snapshot)
    val motion = rememberSceneMotion(collapse)
    val atmosphere = rememberSceneAtmosphere(snapshot, animate = motion != null, lightning)
    SkyTrafficLayer(scene, snapshot, now, palette, collapse, motion)
    fireworks?.let { FireworksSky(it, scene, motion, collapse) }
    LocationScene(scene, snapshot, now, palette, collapse, motion, fireworks, atmosphere)
}

@Composable
private fun LocationScene(
    scene: LocationScene?,
    snapshot: WeatherSnapshot?,
    now: () -> Long,
    palette: WeatherPalette,
    collapse: () -> Float,
    motion: SceneMotion?,
    fireworks: FireworksShow?,
    atmosphere: SceneAtmosphere,
) {
    Crossfade(scene, animationSpec = tween(1200), label = "locationScene") { shown ->
        if (shown == null) return@Crossfade
        Box(Modifier.fillMaxWidth().height(SCENE_AREA_HEIGHT)) {
            val planes = rememberScenePlanes(shown) ?: return@Box
            var widthPx by remember { mutableIntStateOf(0) }
            val prepared = rememberPreparedPlanes(planes, widthPx)
            SpinEffect(planes, motion, snapshot?.windKph ?: 0.0, collapse)
            val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
            val snowPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
            Spacer(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .sceneHeight()
                    .onSizeChanged { widthPx = it.width }
                    .graphicsLayer {
                        alpha = SCENE_ALPHA * sceneVisibility(collapse())
                        translationY = -collapse() * 30.dp.toPx()
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawBehind {
                        if (prepared == 0) return@drawBehind
                        val flash = atmosphere.flash
                        val place = scenePlace(motion, collapse())
                        if (planes.spins) {
                            planes.bladeTurn = motion?.bladeTurn ?: 0f
                            planes.wheelTurn = motion?.wheelTurn ?: 0f
                        }
                        planes.haze = atmosphere.haze * (1f - flash)
                        planes.snow = atmosphere.snow
                        drawStormLight(flash)
                        paint.color = stormShade(sceneTint(palette), flash).toArgb()
                        drawIntoCanvas { planes.draw(it.nativeCanvas, place, paint) }
                        if (planes.snow > 0f) {
                            snowPaint.color = stormShade(snowTint(palette), flash).toArgb()
                            drawIntoCanvas { planes.drawSnow(it.nativeCanvas, place, snowPaint) }
                        }
                        fireworks?.run { drawGlow(Size(size.width, SCENE_AREA_HEIGHT.toPx())) }
                        val shownHeight = minOf(size.width * SCENE_ASPECT, size.height)
                        val fadeStart = if ((shown as? LocationScene.Place)?.place?.hasWater == true) WATER_FADE_START else SCENE_FADE_START
                        drawRect(
                            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - shownHeight * (1f - fadeStart), endY = size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
            if (prepared > 0) SceneLightsLayer(shown, planes, snapshot, now, palette, collapse, motion, atmosphere, fireworks)
        }
    }
}

// What's drawn below the scene, in the scene's own units, hangs out of the layout.
internal fun Modifier.sceneHeight(below: Float = 0f): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth + 2 * SCENE_REACH.toPx()
    val height = (width * SCENE_ASPECT).roundToInt().coerceAtMost(constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, height + (width * below / PlaceScene.SCENE_WIDTH).roundToInt()))
    layout(placeable.width, height) { placeable.place(0, 0) }
}

@Composable
internal fun rememberSettingsVersion(settings: SettingsRepository): Int {
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> version++ }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return version
}

// Scenes by place id, or null while location visualization is off.
@Composable
internal fun rememberKnownScenes(places: List<WeatherPlace>): Map<String, LocationScene>? {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    val enabled = remember(settingsVersion) { settings.isLocationSceneEnabled() }
    val catalog by SceneCatalog.scenes.collectAsState()
    val scenes by produceState(emptyMap<String, LocationScene>(), places, enabled, catalog, DemoMode.enabled) {
        value = if (!enabled) {
            emptyMap()
        } else {
            places.mapNotNull { place -> SceneRepository.knownScene(context, place.latitude, place.longitude)?.let { place.id to it } }.toMap()
        }
    }
    return if (enabled) scenes else null
}

@Composable
internal fun BoxScope.PlaceCardBackground(palette: WeatherPalette, scene: LocationScene?, moment: NightMoment? = null, snow: Float = 0f) {
    val overlay = rememberSceneOverlay(scene, moment, snow, snowTint(palette).toArgb(), CARD_OVERLAY_PX)
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(palette.glow, palette.glowSecondary)))) {
        if (scene != null) {
            Image(
                painter = rememberScenePainter(scene),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(sceneTint(palette)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxHeight()
                    .aspectRatio(PlaceScene.SCENE_WIDTH / PlaceScene.SCENE_HEIGHT, matchHeightConstraintsFirst = true)
                    .graphicsLayer {
                        alpha = 0.8f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color.Black), blendMode = BlendMode.DstIn)
                    }
                    .sceneOverlay(overlay),
            )
        }
    }
}

@Composable
internal fun rememberLocationScene(snapshot: WeatherSnapshot?): LocationScene? {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    val enabled = remember(settingsVersion) { settings.isLocationSceneEnabled() }
    val places by SceneCatalog.scenes.collectAsState()
    val simulatedId = remember(settingsVersion) { settings.getSimulatedScene() }
    val scene by produceState<LocationScene?>(null, snapshot?.locationName, enabled, simulatedId, places) {
        value = null
        if (!enabled) return@produceState
        val simulated = simulatedId?.let { LocationScene.simulated(it, SceneCatalog.load(context)) }
        if (simulated != null) {
            value = simulated
            return@produceState
        }
        if (snapshot == null) return@produceState
        val location = WeatherRepository.lastKnownLocation(context) ?: return@produceState
        value = SceneRepository.sceneFor(context, location.latitude, location.longitude, snapshot.locationName)
    }
    return scene
}

@Composable
internal fun rememberScenePainter(scene: LocationScene): Painter = when (scene) {
    is LocationScene.Generic -> painterResource(scene.type.drawableRes)
    is LocationScene.Place -> rememberVectorPainter(remember(scene.place) { scene.place.sceneVector() })
}

private fun PlaceScene.sceneVector(): ImageVector =
    ImageVector.Builder(id, PlaceScene.SCENE_WIDTH.dp, PlaceScene.SCENE_HEIGHT.dp, PlaceScene.SCENE_WIDTH, PlaceScene.SCENE_HEIGHT)
        .apply {
            scene.forEach { layer ->
                addPath(
                    pathData = layer.nodes,
                    pathFillType = if (layer.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                    fill = SolidColor(Color.Black),
                    fillAlpha = layer.alpha,
                )
            }
        }
        .build()

private const val SCENE_ALPHA = 0.85f
internal const val SCENE_FADE_START = 0.45f
private val SCENE_DROP = 150.dp
internal val SCENE_AREA_HEIGHT = SKY_HEIGHT + SCENE_DROP

internal fun sceneVisibility(collapse: Float): Float = (1f - collapse * 1.4f).coerceIn(0f, 1f)

internal fun sceneTint(palette: WeatherPalette): Color =
    if (palette.isLight) lerp(palette.glow, palette.accent, 0.35f) else if (palette.glow.luminance() < 0.03f) lerp(palette.glow, palette.accent, 0.2f) else palette.base

internal val SceneType.drawableRes: Int
    get() = when (this) {
        SceneType.CITY -> R.drawable.scene_city
        SceneType.COASTAL_CITY -> R.drawable.scene_coastal_city
        SceneType.COAST -> R.drawable.scene_coast
        SceneType.MOUNTAINS -> R.drawable.scene_mountains
        SceneType.SNOWY_MOUNTAINS -> R.drawable.scene_mountains_snow
        SceneType.HILLS -> R.drawable.scene_hills
        SceneType.FOREST -> R.drawable.scene_forest
        SceneType.FIELDS -> R.drawable.scene_fields
        SceneType.DESERT -> R.drawable.scene_desert
    }

// The rain-on-glass refraction, lit from wherever the sun or moon currently is.
@Composable
internal fun Modifier.weatherGlass(
    spec: WeatherEffectSpec,
    snapshot: WeatherSnapshot?,
    now: () -> Long,
    collapse: () -> Float,
    intensityScale: Float = 1f,
    enabled: Boolean = true,
    rise: () -> Float = { 1f },
): Modifier {
    val density = LocalDensity.current
    val rain = spec.layers.filterIsInstance<WeatherEffectLayer.Rain>().maxByOrNull { it.intensity }.takeIf { enabled }
    val skyHeightPx = with(density) { SKY_HEIGHT.toPx() }
    val collapseShiftPx = with(density) { 60.dp.toPx() }
    val fallbackYPx = with(density) { 150.dp.toPx() }
    return rainOnGlass((rain?.intensity ?: 0f) * intensityScale, rain?.slant ?: 0f) {
        val sky = snapshot?.let { skyState(it, now()) }
        if (sky == null) {
            Offset(0.5f, fallbackYPx - collapse() * collapseShiftPx)
        } else {
            val t = sky.first * rise()
            Offset(
                0.9f - 0.8f * t,
                skyHeightPx * (0.66f - 0.4f * kotlin.math.sin(Math.PI.toFloat() * t)) - collapse() * collapseShiftPx,
            )
        }
    }
}

@Composable
internal fun rememberMinuteClock(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(60_000L - value % 60_000L)
    }
}

// The hourly forecast pinned to the bottom edge, with the same gap the clock leaves at the top.
@Composable
internal fun AmbientForecast(
    ambient: () -> Float,
    snapshot: WeatherSnapshot,
    unit: com.sameerasw.overcast.weather.TemperatureUnit,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .padding(bottom = AMBIENT_EDGE_GAP)
            .graphicsLayer {
                val reveal = ((ambient() - 0.4f) / 0.6f).coerceIn(0f, 1f)
                alpha = reveal
                translationY = (1f - reveal) * 16.dp.toPx()
            },
    ) {
        HourlySection(snapshot, unit, palette, AMBIENT_SURFACE_PREFIX)
    }
}

private fun Modifier.shrinkToFitHeight(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val height = placeable.height.coerceAtMost(constraints.maxHeight)
    val scale = if (placeable.height > height) height.toFloat() / placeable.height else 1f
    layout(placeable.width, height) {
        placeable.placeRelativeWithLayer(0, (height - placeable.height) / 2) {
            scaleX = scale
            scaleY = scale
        }
    }
}

// Places the clock and forecast above and below the temperature, or together in the other half of a short, wide screen.
@Composable
internal fun BoxScope.AmbientSurroundings(
    split: Boolean,
    clock: @Composable (Modifier) -> Unit,
    forecast: @Composable (Modifier) -> Unit,
) {
    if (split) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(1f - AMBIENT_SPLIT)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                .shrinkToFitHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AMBIENT_EDGE_GAP),
        ) {
            clock(Modifier)
            forecast(Modifier)
        }
    } else {
        clock(Modifier.align(Alignment.TopCenter))
        forecast(Modifier.align(Alignment.BottomCenter))
    }
}

// The screensaver: the main screen's ambient mode, standing on its own.
@Composable
internal fun AmbientWeatherScene(
    presentation: WeatherPresentation,
    showForecast: Boolean,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    animateIntro: Boolean = false,
    autoAnimate: Boolean = false,
) {
    val snapshot = presentation.snapshot
    val spec = presentation.effectSpec
    val minute by rememberMinuteClock()
    // A slow drift keeps static text from sitting on the same pixels for hours.
    val steps = Calendar.getInstance().apply { timeInMillis = minute }.get(Calendar.MINUTE) / 5
    val clockPx = remember { mutableIntStateOf(0) }
    val forecastPx = remember { mutableIntStateOf(0) }
    val rainSurfaces = remember { mutableStateMapOf<String, RainSurfaceSource>() }
    val cards = { rainSurfaces.entries.mapNotNull { (key, source) -> source.resolve(key) } }
    val timeline = presentation.timeline
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() } / TIMELINE_STEPS_PER_SCREEN
    val showReturn by remember(timeline) { derivedStateOf { (timeline?.value ?: 0f) > 0.05f } }
    SideEffect { timeline?.loop = autoAnimate }
    LaunchedEffect(timeline, autoAnimate) {
        if (timeline == null || !autoAnimate) return@LaunchedEffect
        while (true) {
            delay(TIMELINE_IDLE_MS)
            val end = timeline.maxPosition
            animate(0f, end, animationSpec = tween((end * TIMELINE_STEP_MS).toInt(), easing = LinearEasing)) { v, _ -> timeline.set(v) }
            timeline.set(0f)
        }
    }
    val animate = animateIntro && !CompatibilityMode.reducedMotion
    val intro = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (animate) intro.animateTo(1f, tween(AMBIENT_INTRO_MS, easing = LinearEasing))
    }
    val stage = { from: Float, to: Float -> FastOutSlowInEasing.transform(((intro.value - from) / (to - from)).coerceIn(0f, 1f)) }
    val riseStage = { stage(0f, 0.9f) }
    CompositionLocalProvider(LocalWeatherIconStyle provides presentation.iconStyle, LocalRainSurfaces provides rainSurfaces) {
        BoxWithConstraints(
            modifier.fillMaxSize()
                .weatherGlass(spec, snapshot, presentation.clock, { 0f }, rise = riseStage)
                .dismissOnTouch(onDismiss)
                .then(if (timeline != null && !autoAnimate) Modifier.timelineGestures(timeline, scope, stepPx, onVerticalDrag = {}, onVerticalEnd = {}) else Modifier),
        ) {
            val lightning = remember { mutableFloatStateOf(0f) }
            WeatherSkyBackground(snapshot, presentation.clock, presentation.palette, { 0f }, riseStage, lightning = lightning)
            WeatherEffects(
                lightning = lightning,
                spec = spec,
                modifier = Modifier.matchParentSize(),
                strength = 1.7f * stage(0.1f, 0.6f),
                surfaces = cards,
                sunAnchor = {
                    snapshot?.let { skySunAnchor(it, presentation.clock(), Size(size.width, SKY_HEIGHT.toPx()), 1f, riseStage()) }
                },
            )
            if (snapshot != null) {
                val maxHeightPx = this@BoxWithConstraints.constraints.maxHeight
                val wantsForecast = showForecast && timeline == null
                val split = (wantsForecast || timeline != null) && ambientSideBySide(maxWidth, maxHeight)
                val forecastShown = wantsForecast && (split || ambientForecastFits(maxHeightPx, clockPx.intValue, forecastPx.intValue))
                val available = with(LocalDensity.current) {
                    if (split) {
                        (maxHeightPx * AMBIENT_SPLIT_FILL).roundToInt()
                    } else {
                        ambientAvailable(maxHeightPx, clockPx.intValue, if (forecastShown || timeline != null) forecastPx.intValue else 0, AMBIENT_TEXT_GAP.roundToPx())
                    }
                }
                Box(Modifier.fillMaxSize().offset(x = ((steps % 5) - 2).dp * 3, y = (((steps / 5) % 3) - 1).dp * 3)) {
                    Header(
                        snapshot,
                        presentation.units.temperature,
                        presentation.palette,
                        { 0f },
                        { 1f },
                        Modifier
                            .fillMaxWidth(if (split) AMBIENT_SPLIT else 1f)
                            .padding(horizontal = SIDE_PADDING)
                            .ambientCenter({ 1f }, maxHeightPx, if (split) AMBIENT_TOP_BLANK else 0f, rememberAnimatedAvailable(available))
                            .graphicsLayer {
                                val reveal = stage(0.15f, 0.65f)
                                alpha = reveal
                                translationY = (1f - reveal) * 48.dp.toPx()
                            },
                    )
                    AmbientSurroundings(
                        split = split,
                        clock = { clockModifier ->
                            AmbientClock(
                                { 0.4f + 0.6f * stage(0.3f, 0.75f) },
                                presentation.palette,
                                clockModifier.onSizeChanged { clockPx.intValue = it.height },
                                timeMillis = presentation.clockLabel.takeIf { timeline != null },
                                showReturn = showReturn && !autoAnimate,
                                atNow = presentation.timelineAtNow,
                                onReturn = { timeline?.animateTo(scope, 0f) },
                            )
                        },
                        forecast = { forecastModifier ->
                            val measured = forecastModifier.onSizeChanged { forecastPx.intValue = it.height }
                            val reveal = { 0.4f + 0.6f * stage(0.45f, 0.95f) }
                            if (timeline != null) {
                                TimelineRain(reveal, snapshot.chanceOfRain, presentation.palette, measured)
                            }
                            if (forecastShown) {
                                AmbientForecast(reveal, snapshot, presentation.units.temperature, presentation.palette, measured)
                            }
                        },
                    )
                }
            }
        }
    }
}

private const val AMBIENT_INTRO_MS = 2600
private const val TIMELINE_STEPS_PER_SCREEN = 4f
private const val TIMELINE_IDLE_MS = 14_000L
private const val TIMELINE_STEP_MS = 900

private fun Modifier.dismissOnTouch(onDismiss: (() -> Unit)?): Modifier =
    if (onDismiss == null) {
        this
    } else {
        this.pointerInput(onDismiss) { detectTapGestures(onTap = { onDismiss() }) }
    }
