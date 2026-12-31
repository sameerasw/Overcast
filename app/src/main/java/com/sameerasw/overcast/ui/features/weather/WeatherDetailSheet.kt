package com.sameerasw.overcast.ui.features.weather

import com.sameerasw.overcast.weather.location.WeatherPlaces
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.unit.LayoutDirection
import com.sameerasw.overcast.ui.core.sheets.LocalSheetMorphConfig
import com.sameerasw.overcast.ui.core.sheets.SheetMorphConfig
import com.sameerasw.overcast.ui.modifiers.containHorizontalScroll
import com.sameerasw.overcast.ui.modifiers.scrollEdges
import com.sameerasw.overcast.ui.theme.isFullLightMode
import com.sameerasw.overcast.weather.effects.withoutStars
import com.sameerasw.overcast.weather.effects.LIGHT_EFFECT_INK
import com.sameerasw.overcast.ui.theme.SystemBarsAppearance
import com.sameerasw.overcast.ui.theme.isAppInDarkTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.draw.scale
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import com.sameerasw.overcast.ui.activities.SkyViewfinderActivity
import com.sameerasw.overcast.weather.WeatherTime
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.draw.alpha
import com.sameerasw.overcast.ui.core.sheets.LocalSheetAnimatedVisibilityScope
import com.sameerasw.overcast.ui.core.sheets.LocalSheetSharedTransitionScope
import com.sameerasw.overcast.ui.core.sheets.sheetSharedBounds
import com.sameerasw.overcast.ui.core.sheets.sheetSharedContainer
import com.sameerasw.overcast.ui.core.sheets.sheetSharedText
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.sameerasw.overcast.weather.isRtlLocale
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.rtlSign
import com.sameerasw.overcast.weather.share.date
import com.sameerasw.overcast.weather.usesNativeDigits
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import com.sameerasw.overcast.weather.sky.AuroraForecast
import com.sameerasw.overcast.weather.sky.SkyEvent
import com.sameerasw.overcast.weather.sky.SkyEvents
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.mutableStateMapOf
import android.content.Context
import com.sameerasw.overcast.weather.extra.InsightData
import android.content.res.Configuration
import com.sameerasw.overcast.weather.effects.WeatherEffectHaptics
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.layout.Layout
import com.sameerasw.overcast.ui.modifiers.progressiveEdgeBlur
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import com.sameerasw.overcast.ui.navigation.LocalListPaneWidth
import androidx.compose.ui.util.lerp
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import com.sameerasw.overcast.ui.modifiers.heatHaze
import com.sameerasw.overcast.ui.modifiers.rainOnGlass
import com.sameerasw.overcast.weather.effects.RainSurface
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalDensity
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.Surface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.foundation.layout.PaddingValues
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.theme.Shapes
import com.sameerasw.overcast.ui.theme.AppTypography
import com.sameerasw.overcast.ui.theme.SystemFontState
import com.sameerasw.overcast.ui.theme.systemTypeface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.MutableFloatState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import androidx.compose.ui.unit.Velocity
import android.os.Build
import android.view.RoundedCorner
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.pointer.pointerInput
import com.sameerasw.overcast.weather.extra.PlaceConditions
import com.sameerasw.overcast.weather.extra.PlacesRepository
import kotlinx.coroutines.CoroutineStart
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.activity.compose.BackHandler
import android.view.Window
import android.content.ContextWrapper
import android.app.Activity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sameerasw.overcast.weather.conditionLabel
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.localizedWeatherErrorDetail
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.utils.DeviceUtils
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.effects.DeviceWeatherHaptics
import com.sameerasw.overcast.weather.location.DeviceLocationSource
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.SunAnchor
import com.sameerasw.overcast.weather.effects.WeatherEffects
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.ui.components.LocalWeatherIconStyle
import com.sameerasw.overcast.ui.components.WeatherDetailIcon
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.location.WeatherPlace
import androidx.compose.ui.res.pluralStringResource
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherError
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.notify.WeatherNotifications
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.provider.WeatherProviders
import com.sameerasw.overcast.weather.MoonPhase
import com.sameerasw.overcast.weather.moonPhaseAt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer
import com.sameerasw.overcast.weather.sky.MoonPasses
import com.sameerasw.overcast.weather.withoutIsolates
import java.util.concurrent.ConcurrentHashMap

internal class WeatherPresentation(
    val snapshot: WeatherSnapshot?,
    val palette: WeatherPalette,
    val effectSpec: WeatherEffectSpec,
    val units: WeatherUnits,
    val now: Long,
    val haptics: WeatherEffectHaptics?,
    val iconStyle: WeatherIconSet,
    val timeline: WeatherTimeline? = null,
    val clock: () -> Long = { now },
    val clockLabel: Long = now,
    val timelineAtNow: Boolean = true,
    val skyPalette: WeatherPalette = palette,
)

@Composable
internal fun rememberWeatherPresentation(real: WeatherSnapshot?, timeline: WeatherTimeline? = null, light: Boolean = false, fullLight: Boolean = false): WeatherPresentation {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var settingsVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> settingsVersion++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val simulation = remember(settingsVersion) { settings.getSimulatedWeather() }
    val timeOverride = remember(settingsVersion) { settings.getSimulatedTimeOfDay() }
    val tempOverride = remember(settingsVersion) { settings.getSimulatedTempC() }
    val alertOverride = remember(settingsVersion) { settings.getSimulatedAlertId() }
    val rainOverride = remember(settingsVersion) { settings.getSimulatedRainId() }
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            clock = System.currentTimeMillis()
        }
    }
    val resolvedReal = remember(real, clock / 60_000L) { real?.atTime(clock) { WeatherFormat.conditionLabel(context, it) } }
    val simulated = resolvedReal?.let { r -> simulation?.let { WeatherSimulation.apply(r, it, context) } ?: r }
    val baseSnapshot = simulated?.let { WeatherSimulation.withTimeOfDay(it, timeOverride) }?.let { s -> tempOverride?.let { s.copy(tempC = it) } ?: s }
        ?.let { s -> WeatherSimulation.alertsFor(alertOverride, System.currentTimeMillis(), context)?.let { s.copy(alerts = it) } ?: s }
        ?.let { WeatherSimulation.rainFor(it, rainOverride, System.currentTimeMillis()) }
    val units = remember(settingsVersion) { WeatherUnits.from(settings) }
    val iconStyle = remember(settingsVersion) { WeatherIconPacks.resolve(context, settings.getWeatherIconStyle()) }
    val now = WeatherSimulation.timeFor(baseSnapshot, timeOverride, clock)
    val timelineEnabled = remember(settingsVersion) { settings.isAmbientTimelineEnabled() }
    val looping = timeline?.loop == true
    val points = remember(baseSnapshot, now / 60_000L, looping) { baseSnapshot?.let { timelinePoints(it, now, looping) }.orEmpty() }
    val timelineActive = timeline != null && timelineEnabled && points.size > 1
    SideEffect { timeline?.points = if (timelineEnabled) points else emptyList() }
    val step by remember(timeline) { derivedStateOf { timeline?.value?.roundToInt() ?: 0 } }
    val atNow by remember(timeline) { derivedStateOf { (timeline?.value ?: 0f) < 0.001f } }
    val tempHalfDegrees by remember(timeline) { derivedStateOf { ((timeline?.tempAt(timeline.value) ?: 0.0) * 2).roundToInt() } }
    val virtualQuarterHour by remember(timeline) { derivedStateOf { (timeline?.timeAt(timeline.value) ?: 0L) / QUARTER_HOUR_MS } }
    val snapshot = if (!timelineActive || baseSnapshot == null || atNow) {
        baseSnapshot
    } else {
        val point = points[step.coerceIn(0, points.lastIndex)]
        baseSnapshot.copy(
            tempC = tempHalfDegrees / 2.0,
            condition = point.condition,
            conditionText = point.conditionText ?: conditionLabel(context, point.condition),
            isDay = point.isDay,
            chanceOfRain = point.chanceOfRain ?: baseSnapshot.chanceOfRain,
        )
    }
    val paletteNow = if (timelineActive && !atNow) virtualQuarterHour * QUARTER_HOUR_MS else now
    val palette = animatedPalette(
        remember(snapshot?.condition, snapshot?.isDay, snapshot?.extras?.sunriseMillis, snapshot?.extras?.sunsetMillis, paletteNow / 60_000L, timeOverride, light) {
            WeatherPalette.from(snapshot, paletteNow, timeOverride, light)
        },
    )
    val darkSky = animatedPalette(
        remember(snapshot?.condition, snapshot?.isDay, snapshot?.extras?.sunriseMillis, snapshot?.extras?.sunsetMillis, paletteNow / 60_000L, timeOverride) {
            WeatherPalette.from(snapshot, paletteNow, timeOverride)
        },
    )
    val skyPalette = if (light && !fullLight) darkSky else palette
    val effects = remember(settingsVersion) { settings.isWeatherEffectsEnabled() && !DeviceUtils.isPowerSaveMode(context) }
    val haptics = remember(settingsVersion, effects) {
        DeviceWeatherHaptics(context).takeIf { effects && settings.isWeatherHapticsEnabled() }
    }
    val effectSpec = remember(effects, snapshot?.condition, snapshot?.isDay, snapshot?.windKph, simulation?.id) {
        snapshot?.takeIf { effects }?.let { simulation?.spec ?: WeatherEffectSpec.from(it) } ?: WeatherEffectSpec.None
    }
    val activeTimeline = timeline?.takeIf { timelineActive }
    val clockProvider = remember(activeTimeline, now) { if (activeTimeline != null) ({ activeTimeline.timeAt(activeTimeline.value) }) else ({ now }) }
    val clockLabel = if (timelineActive && step > 0) points[step.coerceIn(0, points.lastIndex)].timeMillis else now
    return WeatherPresentation(snapshot, palette, effectSpec, units, now, haptics, iconStyle, activeTimeline, clockProvider, clockLabel, step == 0, skyPalette)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WeatherScreen(
    onOpenSettings: () -> Unit = {},
    openAlert: String? = null,
    onAlertOpened: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings = remember { SettingsRepository(context) }
    val state by WeatherRepository.state.collectAsState()
    val timeline = remember { WeatherTimeline() }
    val darkTheme = isAppInDarkTheme()
    val fullLight = isFullLightMode()
    SystemBarsAppearance(darkTheme || !fullLight)
    val presentation = rememberWeatherPresentation(state.snapshot, timeline, light = !darkTheme, fullLight = fullLight)
    val snapshot = presentation.snapshot
    val units = presentation.units
    val now = presentation.now
    val palette = presentation.palette
    val skyPalette = presentation.skyPalette
    val effectSpec = presentation.effectSpec
    val effectHaptics = presentation.haptics
    val advice = rememberAiAdvice(state.snapshot, units)
    var showAsk by remember { mutableStateOf(false) }
    val openAsk: (() -> Unit)? = if (rememberAiAvailable()) ({ showAsk = true }) else null
    val visibleSections = rememberVisibleSections()
    val locationVersion = rememberSettingsVersion(settings)
    val onDevice = remember(locationVersion) { settings.getWeatherLocationMode() != "manual" }
    fun selectPlace(place: WeatherPlace) {
        settings.setWeatherManualLocation(place.latitude, place.longitude, place.name)
        settings.setWeatherLocationMode("manual")
        scope.launch {
            WeatherRepository.clear(context)
            WeatherRepository.refresh(context, force = true)
        }
    }
    // By spot rather than by name, which the current location can share with a saved place.
    fun isShowing(place: WeatherPlace): Boolean = settings.getWeatherLocationMode() == "manual" &&
        settings.getWeatherManualLocation()?.let { (latitude, longitude) -> place.sameSpotAs(latitude, longitude) } == true
    fun refreshNow() {
        scope.launch { WeatherRepository.refresh(context, force = true) }
        SceneCatalog.refreshNow(context)
    }
    val sectionHeights = remember { mutableStateMapOf<MainSection, Int>() }
    val leftFixedBottom = remember { mutableIntStateOf(0) }
    val rightFixedBottom = remember { mutableIntStateOf(0) }

    val requestLocation = rememberLocationPermissionRequest { granted ->
        if (granted) scope.launch { WeatherRepository.refresh(context, force = true, pickedCurrent = true) }
    }
    fun selectCurrent() {
        val switching = settings.getWeatherLocationMode() == "manual"
        settings.setWeatherLocationMode("device")
        val permitted = DeviceLocationSource.hasPermission(context)
        scope.launch {
            if (switching) WeatherRepository.clear(context)
            if (permitted) WeatherRepository.refresh(context, force = true, pickedCurrent = true)
        }
        if (!permitted) requestLocation()
    }
    var showLocations by rememberSaveable { mutableStateOf(false) }
    val sheetTop = remember { mutableFloatStateOf(Float.NaN) }
    val sheetOpen = showLocations
    val screenWidthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val screenHeightPx = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val sheetCornerPx = with(LocalDensity.current) { 28.dp.toPx() }

    // Staged intro: content fades in first, the weather effects ease in afterwards, and the network refresh waits until it settles.
    val hasSnapshot = snapshot != null
    var effectsGo by remember { mutableStateOf(false) }
    LaunchedEffect(hasSnapshot) {
        if (hasSnapshot) {
            delay(EFFECTS_DELAY_MS)
            effectsGo = true
        }
    }
    val compatibility = CompatibilityMode.reducedMotion
    val contentAlpha by animateFloatAsState(if (hasSnapshot) 1f else 0f, if (compatibility) snap() else tween(CONTENT_FADE_MS), label = "contentAlpha")
    val effectRamp by animateFloatAsState(if (effectsGo) 1f else 0f, if (compatibility) snap() else tween(EFFECTS_FADE_MS, easing = LinearOutSlowInEasing), label = "effectRamp")

    // Each time the app is opened, since it can stay in memory while the phone travels.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        var askedForLocation = false
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            WeatherRepository.ensureLoaded(context)
            if (WeatherRepository.state.value.snapshot != null) delay(REFRESH_DELAY_MS)
            val needsLocation = settings.getWeatherLocationMode() != "manual" && !DeviceLocationSource.hasPermission(context)
            if (needsLocation) {
                if (!askedForLocation) requestLocation()
                askedForLocation = true
            } else {
                val stale = WeatherRepository.isStale(context)
                val moved = !stale && WeatherRepository.hasMoved(context)
                // On its own, so leaving the app halfway doesn't cancel it.
                if (stale || moved) scope.launch { WeatherRepository.refresh(context, force = moved) }
            }
        }
    }

    val rainSurfaces = remember { androidx.compose.runtime.mutableStateMapOf<String, RainSurfaceSource>() }
    val headerBottom = remember { mutableFloatStateOf(0f) }

    MaterialTheme(
        colorScheme = (if (palette.isLight) lightColorScheme() else darkColorScheme()).copy(
            primary = palette.accent,
            onPrimary = palette.base,
            surface = palette.base,
            onSurface = palette.onBase,
            onSurfaceVariant = palette.onBaseMuted,
            surfaceContainerLowest = palette.surface(0.02f),
            surfaceContainerLow = palette.surface(0.04f),
            surfaceContainer = palette.surface(0.09f),
            surfaceContainerHigh = palette.surface(0.04f),
            surfaceContainerHighest = palette.surface(0.12f),
            surfaceBright = palette.surface(0.11f),
            primaryContainer = palette.accent.copy(alpha = 0.35f).compositeOver(palette.base),
            onPrimaryContainer = palette.onBase,
            secondaryContainer = palette.surface(0.14f),
            onSecondaryContainer = palette.onBase,
            background = palette.base,
            onBackground = palette.onBase,
        ),
        typography = AppTypography,
        shapes = Shapes,
    ) {
        val mapHost = remember { MapFullscreenHost() }
        var savedRadarFullscreen by rememberSaveable { mutableStateOf(false) }
        var savedDayTrendFullscreen by rememberSaveable { mutableStateOf(false) }
        var savedDayTrendView by rememberSaveable { mutableStateOf(DayTrendView.UPCOMING) }
        var savedDialFullscreen by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            mapHost.radarFullscreen = savedRadarFullscreen
            mapHost.dayTrend.view = savedDayTrendView
            mapHost.dayTrend.fullscreen = savedDayTrendFullscreen
            mapHost.dialFullscreen = savedDialFullscreen
        }
        LaunchedEffect(mapHost.radarFullscreen, mapHost.dayTrend.fullscreen, mapHost.dayTrend.view, mapHost.dialFullscreen) {
            savedRadarFullscreen = mapHost.radarFullscreen
            savedDayTrendFullscreen = mapHost.dayTrend.fullscreen
            savedDayTrendView = mapHost.dayTrend.view
            savedDialFullscreen = mapHost.dialFullscreen
        }
        mapHost.dayTrend.transition = updateTransition(mapHost.dayTrend.fullscreen, label = "day_trend_fullscreen")
        var showShare by rememberSaveable { mutableStateOf(false) }
        var savedSheetKey by rememberSaveable { mutableStateOf<String?>(null) }
        var forecastSheetTarget by remember { mutableStateOf<ForecastSheetTarget?>(null) }
        val forecastSheetTransition = updateTransition(forecastSheetTarget, label = "forecast_sheet")
        val hourCardShape = MaterialTheme.shapes.extraLarge
        LaunchedEffect(savedSheetKey, snapshot) {
            val key = savedSheetKey ?: return@LaunchedEffect
            if (forecastSheetTarget != null) return@LaunchedEffect
            val s = snapshot ?: return@LaunchedEffect
            val restored: ForecastSheetTarget? = when {
                key == SHEET_MENU_SURFACE_KEY -> ForecastSheetTarget.Menu
                key.startsWith("hour_") -> {
                    val millis = key.removePrefix("hour_").toLongOrNull()
                    val hour = millis?.let { m -> s.hourly.firstOrNull { it.timeMillis == m } }
                    hour?.let {
                        ForecastSheetTarget.Hour(
                            hour = it,
                            hourLabel = hourCardLabel(context, it.timeMillis),
                            tempLabel = WeatherFormat.temperature(it.tempC, units.temperature),
                            details = hourDetails(context, it, units),
                            key = key,
                            shape = hourCardShape,
                        )
                    }
                }
                key.startsWith("day_") -> {
                    val millis = key.removePrefix("day_").toLongOrNull()
                    val days = s.upcomingDays(now)
                    val index = millis?.let { m -> days.indexOfFirst { it.dayMillis == m } } ?: -1
                    if (index >= 0) {
                        val day = days[index]
                        val dayLabel = if (index == 0) context.getString(R.string.weather_detail_today) else dayName(day.dayMillis)
                        ForecastSheetTarget.Day(
                            day = day,
                            dayLabel = dayLabel,
                            lowLabel = WeatherFormat.temperature(day.lowC, units.temperature),
                            highLabel = WeatherFormat.temperature(day.highC, units.temperature),
                            details = dayDetails(context, day, units),
                            key = key,
                            shape = RoundedCornerShape(28.dp),
                        )
                    } else {
                        null
                    }
                }
                key.startsWith("metric_") -> snapshotDetails(context, s, units, null)
                    .firstOrNull { metricKey(it.label) == key }
                    ?.let { ForecastSheetTarget.Metric(it, key, RoundedCornerShape(28.dp)) }
                key.startsWith("activity_") -> guidance(context, s, units, now)
                    .firstOrNull { activityKey(it.questionRes) == key }
                    ?.let { ForecastSheetTarget.ActivityInfo(it, key, RoundedCornerShape(28.dp)) }
                key.startsWith(ALERT_SHEET_KEY) -> {
                    val id = key.removePrefix(ALERT_SHEET_KEY)
                    val found = (s.activeAlerts() + s.recentEarthquakes()).firstOrNull { it.id == id } ?: WeatherNotifications.findAlert(s, id, context = context)
                    val alert = found?.let { match ->
                        s.mergedAlerts().firstOrNull { it.id == match.id || it.linked.orEmpty().any { linked -> linked.id == match.id } } ?: match
                    }
                    alert?.let { ForecastSheetTarget.Alert(it) }
                }
                else -> null
            }
            if (restored != null) {
                forecastSheetTarget = restored
            } else {
                savedSheetKey = null
            }
        }
        val morphConfig = remember { SheetMorphConfig() }
        val sheetIdle = forecastSheetTransition.currentState == null && forecastSheetTransition.targetState == null
        LaunchedEffect(sheetIdle) {
            if (sheetIdle) morphConfig.enabled = true
        }
        val itemSheetOpen = forecastSheetTransition.targetState.let { it != null && it != ForecastSheetTarget.Menu }
        var itemSheetLingering by remember { mutableStateOf(false) }
        LaunchedEffect(itemSheetOpen) {
            if (!itemSheetOpen) delay(BOTTOM_CHROME_RETURN_MS)
            itemSheetLingering = itemSheetOpen
        }
        val bottomChromeHidden = itemSheetOpen || itemSheetLingering
        val forecastSheetHost = remember(forecastSheetTransition) {
            ForecastSheetHost(
                transition = forecastSheetTransition,
                open = { target ->
                    if (forecastSheetTransition.currentState == forecastSheetTransition.targetState && forecastSheetTarget == null) {
                        morphConfig.enabled = true
                        savedSheetKey = target.key
                        forecastSheetTarget = target
                    }
                },
                close = {
                    savedSheetKey = null
                    forecastSheetTarget = null
                },
            )
        }
        var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
        val shapedDetails = rememberShapedDetails()
        val locationAtTop = rememberLocationAtTop()
        val backdrop = rememberGraphicsLayer()
        val tabOrder = rememberTabOrder()
        var showTabOrder by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(openAlert) {
            val tag = openAlert ?: return@LaunchedEffect
            showLocations = false
            showAsk = false
            showShare = false
            showTabOrder = false
            mapHost.radarFullscreen = false
            mapHost.dayTrend.fullscreen = false
            mapHost.dialFullscreen = false
            forecastSheetHost.close()
            snapshotFlow { forecastSheetTransition.currentState == null && forecastSheetTransition.targetState == null }.first { it }
            savedSheetKey = ALERT_SHEET_KEY + tag
            onAlertOpened()
        }
        val tabs = listOf(WeatherTab.HOME) + tabOrder.filter {
            when (it) {
                WeatherTab.HOME -> false
                WeatherTab.CONDITIONS -> shapedDetails && MainSection.DETAILS in visibleSections
                WeatherTab.ACTIVITIES -> MainSection.ACTIVITIES in visibleSections
                WeatherTab.SKY -> MainSection.SUN in visibleSections || MainSection.SKY_EVENTS in visibleSections
            }
        }
        val currentTabs by rememberUpdatedState(tabs)
        val pagerState = rememberPagerState(pageCount = { currentTabs.size })
        val shownTabs = remember { TabsHolder(tabs) }
        if (shownTabs.tabs != tabs) {
            val previousTab = shownTabs.tabs.getOrNull(pagerState.currentPage)
            shownTabs.tabs = tabs
            val newIndex = previousTab?.let { tabs.indexOf(it) } ?: -1
            pagerState.requestScrollToPage(if (newIndex != -1) newIndex else 0)
        }
        val tab = tabs.getOrElse(pagerState.currentPage) { WeatherTab.HOME }
        val tabSwitchProgress = remember { Animatable(1f) }
        var tabSwitchDirection by remember { mutableFloatStateOf(1f) }
        val jumpToTab: suspend (Int) -> Unit = { target ->
            val current = pagerState.currentPage
            if (abs(target - current) <= 1) {
                pagerState.animateScrollToPage(target)
            } else {
                tabSwitchDirection = if (target > current) 1f else -1f
                tabSwitchProgress.snapTo(0f)
                pagerState.scrollToPage(target)
                tabSwitchProgress.animateTo(1f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
            }
        }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.drop(1).collect { HapticUtil.performHeavyHaptic(view) }
        }
        LaunchedEffect(pagerState) {
            var lastBucket = 0
            snapshotFlow { pagerState.currentPageOffsetFraction }.collect { offset ->
                val fraction = abs(offset)
                val bucket = (fraction * 10).toInt()
                if (bucket != lastBucket) {
                    if (fraction > 0f) HapticUtil.performSliderHaptic(view)
                    lastBucket = bucket
                }
            }
        }
        val tabBackProgress = remember { Animatable(0f) }
        SharedTransitionLayout {
        CompositionLocalProvider(
            LocalRainSurfaces provides rainSurfaces,
            LocalWeatherIconStyle provides presentation.iconStyle,
            LocalMapFullscreenHost provides mapHost,
            LocalSheetSharedTransitionScope provides this,
            LocalForecastSheetHost provides forecastSheetHost,
            LocalSheetMorphConfig provides morphConfig,
        ) {
        if (showLocations) {
            LocationPickerSheet(
                scope = scope,
                onDismissRequest = { showLocations = false },
                onTopChanged = { sheetTop.floatValue = it },
            )
        }
        val density = LocalDensity.current
        val collapse = rememberSaveable { mutableFloatStateOf(0f) }
        val scrollTick = remember { mutableIntStateOf(0) }
        val ambient = rememberSaveable { mutableFloatStateOf(0f) }
        val immersive by remember { derivedStateOf { ambient.floatValue > 0.5f } }
        val ambientShown by remember { derivedStateOf { ambient.floatValue > 0f } }
        val rootHeightPx = remember { mutableIntStateOf(0) }
        val rootWidthPx = remember { mutableIntStateOf(0) }
        val ambientClockPx = remember { mutableIntStateOf(0) }
        val ambientForecastPx = remember { mutableIntStateOf(0) }
        val timelineActive = presentation.timeline != null
        val showTimelineReturn by remember { derivedStateOf { timeline.value > 0.05f } }
        val listPaneWidth = LocalListPaneWidth.current
        val effectiveWidthDp = listPaneWidth ?: if (rootWidthPx.intValue > 0) with(density) { rootWidthPx.intValue.toDp() } else LocalConfiguration.current.screenWidthDp.dp
        val wide = effectiveWidthDp >= TWO_PANE_MIN_WIDTH_DP.dp
        val fold by rememberVerticalFold()
        val rootWidth = rootWidthPx.intValue
        val foldSplit = if (listPaneWidth == null) fold?.takeIf { rootWidth > 0 && it.left > 0 && it.right < rootWidth } else null
        val hasFold = foldSplit != null
        val leftFraction = foldSplit?.let { it.left.toFloat() / rootWidth } ?: TWO_PANE_LEFT_WEIGHT
        val hingeFraction = foldSplit?.let { (it.right - it.left).toFloat() / rootWidth } ?: 0f
        val awayFromHome by remember { derivedStateOf { (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f) } }
        val immersiveMode = rememberImmersiveMode()
        val hiddenAlerts = rememberHiddenAlertIds()
        val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val maxDrawerDp = if (immersiveMode && isLandscape) 384f else 320f
        val drawerWidthDp = foldSplit?.let { with(density) { it.left.toDp() } } ?: (effectiveWidthDp.value * 0.78f).coerceAtMost(maxDrawerDp).dp
        val drawerWidthPx = with(density) { drawerWidthDp.toPx() }.coerceAtLeast(1f)
        val drawerSlidePx = foldSplit?.right?.toFloat()?.coerceAtLeast(1f) ?: drawerWidthPx
        val drawerAnim = remember { Animatable(0f) }
        val drawerOpen by remember { derivedStateOf { drawerAnim.value > 0.5f } }
        val drawerVisible by remember { derivedStateOf { drawerAnim.value > 0.001f } }
        val drawerPull = remember(drawerAnim) { DrawerPull(context.applicationContext, scope, drawerAnim) }
        drawerPull.thresholdPx = with(density) { DRAWER_BREAK_DISTANCE.toPx() }
        drawerPull.deadZonePx = with(density) { DRAWER_RUMBLE_DEAD_ZONE.toPx() }
        drawerPull.slidePx = drawerSlidePx
        drawerPull.reducedMotion = compatibility
        fun settleDrawer(target: Float) {
            drawerPull.cancel()
            scope.launch {
                drawerAnim.animateTo(
                    target,
                    if (compatibility) snap() else spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                )
            }
        }
        val hintPending = rememberDrawerHintPending()
        val showDrawerHint = hintPending && immersiveMode && snapshot != null && !drawerVisible && !sheetOpen && !mapHost.active &&
            forecastSheetTarget == null && pagerState.currentPage == 0 && !immersive
        val drawerNudge = rememberDrawerNudge(showDrawerHint && !compatibility, with(density) { DRAWER_NUDGE_DISTANCE.toPx() })
        LaunchedEffect(drawerOpen) {
            if (drawerOpen) SettingsRepository(context).setDrawerHintPending(false)
        }
        var places by remember { mutableStateOf<List<PlaceConditions>>(emptyList()) }
        LaunchedEffect(snapshot?.updatedAt, showLocations) {
            if (!showLocations) {
                places = try {
                    PlacesRepository.saved(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    places
                }
            }
        }
        val shownPlaces = remember(places, snapshot) {
            places.map {
                if (snapshot != null && it.place.name == snapshot.locationName) {
                    it.copy(tempC = snapshot.tempC, condition = snapshot.condition, isDay = snapshot.isDay)
                } else {
                    it
                }
            }
        }
        LaunchedEffect(pagerState.isScrollInProgress) {
            if (!pagerState.isScrollInProgress && drawerPull.pulling) {
                drawerPull.end(0f)
            } else if (!pagerState.isScrollInProgress && !drawerPull.busy && !drawerAnim.isRunning && drawerAnim.value > 0f && drawerAnim.value < 1f) {
                settleDrawer(if (drawerAnim.value > 0.35f) 1f else 0f)
            }
        }
        LaunchedEffect(immersive) {
            if (!immersive) timeline.animateTo(scope, 0f)
        }
        LaunchedEffect(timeline) {
            snapshotFlow { timeline.value.roundToInt() }.drop(1).collect {
                if (ambient.floatValue > 0.5f) HapticUtil.performLightHaptic(view)
            }
        }
        BackHandler(enabled = immersive) { scope.launch { settleAmbient(ambient, 0f, compatibility) } }
        val window = remember(view) { view.context.findWindow() }
        DisposableEffect(immersive) {
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (immersive) controller?.hide(WindowInsetsCompat.Type.systemBars()) else controller?.show(WindowInsetsCompat.Type.systemBars())
            onDispose {}
        }
        DisposableEffect(Unit) {
            onDispose { window?.let { WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars()) } }
        }
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    overlayOrigin = it.positionInRoot()
                    morphConfig.root = it
                }
                .pointerInput(morphConfig) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            val closing = forecastSheetTransition.targetState == null && forecastSheetTransition.currentState != null
                            if (closing && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                morphConfig.enabled = false
                                break
                            }
                        } while (change.pressed)
                    }
                }
                .onSizeChanged { rootHeightPx.intValue = it.height; rootWidthPx.intValue = it.width }
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = drawerVisible && !pagerState.isScrollInProgress,
                    reverseDirection = isRtlLocale(),
                    state = rememberDraggableState { delta ->
                        if (drawerPull.grabbable) {
                            drawerPull.drag(delta)
                        } else {
                            val next = (drawerAnim.value + delta / drawerSlidePx).coerceIn(0f, 1f)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { drawerAnim.snapTo(next) }
                        }
                    },
                    onDragStopped = { velocity ->
                        if (drawerPull.pulling) {
                            drawerPull.end(velocity)
                            return@draggable
                        }
                        val target = when {
                            velocity < -400f -> 0f
                            velocity > 400f -> 1f
                            drawerAnim.value > 0.5f -> 1f
                            else -> 0f
                        }
                        settleDrawer(target)
                    },
                ),
        ) {
            if (drawerVisible) {
                LocationsRevealDrawer(
                    snapshot = snapshot,
                    places = shownPlaces,
                    units = units,
                    palette = palette,
                    drawerWidth = drawerWidthDp,
                    immersiveMode = immersiveMode,
                    isLandscape = isLandscape,
                    error = state.error,
                    refreshing = state.loading,
                    onRefresh = ::refreshNow,
                    onShare = {
                        settleDrawer(0f)
                        showShare = true
                    },
                    onOpenSettings = {
                        settleDrawer(0f)
                        onOpenSettings()
                    },
                    onOpenPicker = {
                        settleDrawer(0f)
                        showLocations = true
                    },
                    onSelectPlace = { place ->
                        settleDrawer(0f)
                        if (!isShowing(place)) selectPlace(place)
                    },
                    onDevice = onDevice,
                    onSelectCurrent = {
                        settleDrawer(0f)
                        selectCurrent()
                    },
                    onMovePlace = { from, to ->
                        val ids = WeatherPlaces(context).move(from, to).map { it.id }
                        places = places.sortedBy { ids.indexOf(it.place.id) }
                    },
                )
            }
            val drawerP = drawerAnim.value
            val drawerScale = 1f - drawerP * 0.08f
            val fallbackCornerPx = with(density) { 28.dp.toPx() }
            val deviceCornerShape = remember(view, density) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val insets = view.rootWindowInsets
                    val tl = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat()?.takeIf { it > 0f } ?: fallbackCornerPx
                    val tr = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius?.toFloat()?.takeIf { it > 0f } ?: fallbackCornerPx
                    val br = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius?.toFloat()?.takeIf { it > 0f } ?: fallbackCornerPx
                    val bl = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius?.toFloat()?.takeIf { it > 0f } ?: fallbackCornerPx
                    RoundedCornerShape(topStart = tl, topEnd = tr, bottomEnd = br, bottomStart = bl)
                } else {
                    RoundedCornerShape(28.dp)
                }
            }
            val statusBars = WindowInsets.statusBars
            val locationHeightPx = remember(density) { mutableIntStateOf(with(density) { LOCATION_HEIGHT.roundToPx() }) }
            // Eases back up as the location fades out in ambient mode.
            val skyCeiling = {
                if (locationAtTop) {
                    val clearance = with(density) { (LOCATION_TOP_GAP + LOCATION_SKY_GAP + SKY_BODY_RADIUS).toPx() }
                    (statusBars.getTop(density) + locationHeightPx.intValue + clearance) * (1f - ambient.floatValue)
                } else {
                    0f
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = if (hasFold) TransformOrigin(if (isRtlLocale()) 1f else 0f, 0.5f) else TransformOrigin.Center
                        translationX = rtlSign * (drawerP * drawerSlidePx + drawerNudge.value)
                        scaleX = drawerScale
                        scaleY = drawerScale
                        if (drawerP > 0f) {
                            shape = deviceCornerShape
                            clip = true
                            shadowElevation = drawerP * 24.dp.toPx()
                        }
                    }
                    .then(if (mapHost.active || forecastSheetTarget != null) Modifier.unspoken() else Modifier)
                    .background(palette.base)
                    .weatherGlass(effectSpec, snapshot, presentation.clock, { collapse.floatValue }, effectRamp, !sheetOpen && !mapHost.active, ceiling = skyCeiling),
            ) {
                val expandedFadePx = with(density) { 36.dp.toPx() }
                val collapsedFadeExtraPx = with(density) { 16.dp.toPx() }
                val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
                val topFade = remember(expandedFadePx, collapsedFadeExtraPx, wide, statusTopPx) {
                    {
                        val bottom = headerBottom.floatValue
                        val homeFade = if (bottom > 0f) expandedFadePx + (bottom + collapsedFadeExtraPx - expandedFadePx) * collapse.floatValue else 0f
                        if (wide) lerp(homeFade, statusTopPx + expandedFadePx * 0.6f, awayFromHome) else homeFade
                    }
                }
                Box(
                    Modifier
                        .matchParentSize()
                        .drawWithContent {
                            if (locationAtTop) {
                                backdrop.record { this@drawWithContent.drawContent() }
                                drawLayer(backdrop)
                            } else {
                                drawContent()
                            }
                        },
                ) {
                    val lightning = remember { mutableFloatStateOf(0f) }
                    WeatherSkyBackground(
                        snapshot,
                        presentation.clock,
                        skyPalette,
                        collapse = { collapse.floatValue },
                        haptics = effectHaptics.takeIf { effectRamp > 0.6f },
                        lightning = lightning,
                        ceiling = skyCeiling,
                    )
                    if (effectRamp > 0f) {
                        val surfaceBuffer = remember { ArrayList<RainSurface>(24) }
                        WeatherEffects(
                            lightning = lightning,
                            ink = if (skyPalette.isLight) LIGHT_EFFECT_INK else Color.White,
                            spec = if (skyPalette.isLight) effectSpec.withoutStars() else effectSpec,
                            modifier = Modifier.matchParentSize(),
                            strength = 1.7f * effectRamp,
                            sunAnchor = {
                                snapshot?.let {
                                    skySunAnchor(
                                        it,
                                        presentation.clock(),
                                        Size(size.width, SKY_HEIGHT.toPx()),
                                        (1f - collapse.floatValue * 1.6f).coerceIn(0f, 1f),
                                        1f,
                                        -collapse.floatValue * 60.dp.toPx(),
                                        skyCeiling(),
                                    )
                                }
                            },
                            haptics = effectHaptics.takeIf { effectRamp > 0.6f },
                            surfaces = {
                                surfaceBuffer.clear()
                                val isAmbient = ambient.floatValue > 0.3f
                                val top = sheetTop.floatValue
                                val headerH = headerBottom.floatValue
                                for ((key, source) in rainSurfaces) {
                                    val isAmbientSurface = key.startsWith(AMBIENT_SURFACE_PREFIX)
                                    if (isAmbient != isAmbientSurface) continue
                                    val resolved = source.resolve(key) ?: continue
                                    if (isAmbient) {
                                        surfaceBuffer.add(resolved)
                                    } else if (resolved.rect.top >= headerH && (top.isNaN() || resolved.rect.bottom <= top)) {
                                        surfaceBuffer.add(resolved)
                                    }
                                }
                                if (!isAmbient && !top.isNaN()) {
                                    surfaceBuffer.add(RainSurface("locations-sheet", Rect(0f, top, screenWidthPx, screenHeightPx), sheetCornerPx, 0f, screenWidthPx))
                                }
                                surfaceBuffer
                            },
                            scrollTick = { scrollTick.intValue },
                        )
                    }
                }
                val scrollStates = WeatherTab.entries.map { key(it) { rememberScrollState() } }
                val scrollState = scrollStates[tab.ordinal]
                PredictiveBackHandler(enabled = drawerOpen && !immersive && !sheetOpen && !mapHost.active && forecastSheetTarget == null) { progress ->
                    val start = drawerAnim.value
                    try {
                        progress.collect { event ->
                            drawerAnim.snapTo((start * (1f - event.progress)).coerceIn(0f, 1f))
                        }
                        HapticUtil.performLightHaptic(view)
                        settleDrawer(0f)
                    } catch (e: CancellationException) {
                        settleDrawer(1f)
                        throw e
                    }
                }
                PredictiveBackHandler(enabled = !drawerOpen && pagerState.currentPage != 0 && !immersive && !sheetOpen && !mapHost.active && forecastSheetTarget == null) { progress ->
                    try {
                        progress.collect { tabBackProgress.snapTo(it.progress) }
                        scope.launch { jumpToTab(0) }
                        scope.launch { tabBackProgress.animateTo(0f, tween(400)) }
                    } catch (e: CancellationException) {
                        scope.launch { tabBackProgress.animateTo(0f, tween(400)) }
                        throw e
                    }
                }
                var floatingExpanded by rememberSaveable { mutableStateOf(true) }
                LaunchedEffect(scrollState) {
                    var previous = scrollState.value
                    snapshotFlow { scrollState.value }.collect { current ->
                        val delta = current - previous
                        if (current <= 8) {
                            floatingExpanded = true
                            previous = current
                        } else if (delta > 12) {
                            floatingExpanded = false
                            previous = current
                        } else if (delta < -12) {
                            floatingExpanded = true
                            previous = current
                        }
                    }
                }
                val onHome by rememberUpdatedState(tab == WeatherTab.HOME)
                LaunchedEffect(wide) {
                    if (wide) {
                        collapse.floatValue = 0f
                        return@LaunchedEffect
                    }
                    snapshotFlow { (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f) }.collect { away ->
                        val home = if (scrollStates[0].value > 0) 1f else 0f
                        collapse.floatValue = home + (1f - home) * away
                    }
                }
                val maxCollapsePx = with(density) { COLLAPSE_RANGE.toPx() }
                val ambientRangePx = with(density) { AMBIENT_RANGE_DP.dp.toPx() }
                val canOpenDrawer by rememberUpdatedState(
                    snapshot != null &&
                        pagerState.currentPage == 0 &&
                        pagerState.currentPageOffsetFraction <= 0.001f &&
                        !immersive &&
                        !sheetOpen &&
                        !mapHost.active &&
                        forecastSheetTarget == null,
                )
                val connection = remember(maxCollapsePx, ambientRangePx, drawerSlidePx, compatibility, wide) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (drawerPull.grabbable && source == NestedScrollSource.UserInput && available.x != 0f) {
                                return Offset(rtlSign * drawerPull.drag(rtlSign * available.x), 0f)
                            }
                            if (drawerAnim.value > 0f && source == NestedScrollSource.UserInput && available.x != 0f) {
                                val next = (drawerAnim.value + rtlSign * available.x / drawerSlidePx).coerceIn(0f, 1f)
                                val usedX = rtlSign * (next - drawerAnim.value) * drawerSlidePx
                                scope.launch(start = CoroutineStart.UNDISPATCHED) { drawerAnim.snapTo(next) }
                                return Offset(usedX, 0f)
                            }
                            if (available.y != 0f) scrollTick.intValue++
                            if (ambient.floatValue > 0f && source == NestedScrollSource.UserInput) {
                                val next = (ambient.floatValue + available.y / ambientRangePx).coerceIn(0f, 1f)
                                val used = (next - ambient.floatValue) * ambientRangePx
                                ambient.floatValue = next
                                return Offset(0f, used)
                            }
                            if (wide || available.y >= 0f || collapse.floatValue >= 1f) return Offset.Zero
                            val next = (collapse.floatValue - available.y / maxCollapsePx).coerceIn(0f, 1f)
                            val consumed = -(next - collapse.floatValue) * maxCollapsePx
                            collapse.floatValue = next
                            return Offset(0f, consumed)
                        }

                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (canOpenDrawer && drawerAnim.value == 0f && source == NestedScrollSource.UserInput && rtlSign * available.x > 0f) {
                                return Offset(rtlSign * drawerPull.drag(rtlSign * available.x), 0f)
                            }
                            if (onHome && available.y > 0f && collapse.floatValue <= 0f && source == NestedScrollSource.UserInput) {
                                val next = (ambient.floatValue + available.y / ambientRangePx).coerceIn(0f, 1f)
                                val used = (next - ambient.floatValue) * ambientRangePx
                                ambient.floatValue = next
                                return Offset(0f, used)
                            }
                            if (!onHome || available.y <= 0f || collapse.floatValue <= 0f) return Offset.Zero
                            val next = (collapse.floatValue - available.y / maxCollapsePx).coerceIn(0f, 1f)
                            val used = -(next - collapse.floatValue) * maxCollapsePx
                            collapse.floatValue = next
                            return Offset(0f, used)
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (drawerPull.pulling) {
                                drawerPull.end(rtlSign * available.x)
                                return Velocity(available.x, 0f)
                            }
                            if (drawerAnim.value > 0f && drawerAnim.value < 1f) {
                                val target = when {
                                    rtlSign * available.x > 400f -> 1f
                                    rtlSign * available.x < -400f -> 0f
                                    drawerAnim.value > 0.35f -> 1f
                                    else -> 0f
                                }
                                settleDrawer(target)
                                return Velocity(available.x, 0f)
                            }
                            val current = ambient.floatValue
                            if (current <= 0f || current >= 1f) return Velocity.Zero
                            val target = when {
                                available.y > AMBIENT_SETTLE_VELOCITY -> 1f
                                available.y < -AMBIENT_SETTLE_VELOCITY -> 0f
                                current > 0.5f -> 1f
                                else -> 0f
                            }
                            settleAmbient(ambient, target, compatibility)
                            if (target == 1f && current < 1f) HapticUtil.performConfirmHaptic(view)
                            return available
                        }
                    }
                }
                if (snapshot == null) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (state.loading || state.error == null) {
                            LoadingIndicator(Modifier.size(96.dp))
                        } else {
                            IconButton(
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    refreshNow()
                                },
                                modifier = Modifier.size(96.dp),
                            ) {
                                Icon(painterResource(R.drawable.rounded_refresh_24), stringResource(R.string.weather_refresh), tint = skyPalette.onBase, modifier = Modifier.size(40.dp))
                            }
                        }
                        Spacer(Modifier.height(32.dp))
                        FilledTonalButton(
                            onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                showLocations = true
                            },
                        ) {
                            Icon(painterResource(R.drawable.rounded_location_on_24), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.weather_choose_location))
                        }
                        Spacer(Modifier.height(16.dp))
                        IconButton(
                            onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                onOpenSettings()
                            },
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(painterResource(R.drawable.rounded_settings_24), stringResource(R.string.weather_open_settings), tint = skyPalette.onBase, modifier = Modifier.size(28.dp))
                        }
                    }
                } else {
                    var topPx by headerBottom
                    val contentTopPx = remember(density) { { (headerBottom.floatValue + with(density) { 28.dp.toPx() }).roundToInt() } }
                    val bottomFadeExtra = animateDpAsState(
                        targetValue = when {
                            immersiveMode -> 14.dp
                            floatingExpanded -> 120.dp
                            else -> 92.dp
                        },
                        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                        label = "bottomFadeExtra",
                    )
                    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
                    val bottomBlur = remember(density, navBottomPx) {
                        { navBottomPx + with(density) { bottomFadeExtra.value.toPx() } }
                    }
                    // The blur goes by strength rather than height, so its shape never changes.
                    val bottomFadeShown = animateFloatAsState(
                        targetValue = if (bottomChromeHidden) 0f else 1f,
                        animationSpec = tween(if (bottomChromeHidden) 200 else 500),
                        label = "bottomFadeShown",
                    )
                    val bottomBlurStrength = remember { { bottomFadeShown.value } }
                    val bottomFade = remember(density, navBottomPx) {
                        { navBottomPx + with(density) { bottomFadeExtra.value.toPx() } * bottomFadeShown.value }
                    }
                    val fadeColorsTop = remember { listOf(Color.Transparent, Color.Black) }
                    val fadeColorsBottom = remember { listOf(Color.Black, Color.Transparent) }
                    var cachedTopFade by remember { mutableFloatStateOf(-1f) }
                    var cachedTopBrush by remember { mutableStateOf<Brush?>(null) }
                    var cachedBottomH by remember { mutableFloatStateOf(-1f) }
                    var cachedBottomFade by remember { mutableFloatStateOf(-1f) }
                    var cachedBottomBrush by remember { mutableStateOf<Brush?>(null) }
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = contentAlpha }
                                .nestedScroll(connection),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        compositingStrategy = CompositingStrategy.Offscreen
                                        alpha = (1f - ambient.floatValue * 1.8f).coerceIn(0f, 1f)
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        val topFadePx = topFade()
                                        if (topFadePx > 0f) {
                                            if (cachedTopBrush == null || cachedTopFade != topFadePx) {
                                                cachedTopFade = topFadePx
                                                cachedTopBrush = Brush.verticalGradient(fadeColorsTop, startY = 0f, endY = topFadePx)
                                            }
                                            cachedTopBrush?.let { drawRect(brush = it, blendMode = BlendMode.DstIn) }
                                        }
                                        val bottomFadePx = bottomFade()
                                        if (bottomFadePx > 0f) {
                                            if (cachedBottomBrush == null || cachedBottomH != size.height || cachedBottomFade != bottomFadePx) {
                                                cachedBottomH = size.height
                                                cachedBottomFade = bottomFadePx
                                                cachedBottomBrush = Brush.verticalGradient(
                                                    fadeColorsBottom,
                                                    startY = size.height - bottomFadePx,
                                                    endY = size.height,
                                                )
                                            }
                                            cachedBottomBrush?.let {
                                                drawRect(
                                                    brush = it,
                                                    topLeft = Offset(0f, size.height - bottomFadePx),
                                                    size = Size(size.width, bottomFadePx),
                                                    blendMode = BlendMode.DstIn,
                                                )
                                            }
                                        }
                                    },
                            ) {
                                EdgeBlurBox(topFade, bottomBlur, bottomBlurStrength, Modifier.fillMaxSize()) {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scale(1f - tabBackProgress.value * 0.05f)
                                        .alpha(1f - tabBackProgress.value * 0.3f)
                                        .graphicsLayer {
                                            val p = tabSwitchProgress.value
                                            alpha = p.coerceIn(0f, 1f)
                                            translationX = (1f - p) * rtlSign * tabSwitchDirection * 48.dp.toPx()
                                            val scale = 0.96f + 0.04f * p
                                            scaleX = scale
                                            scaleY = scale
                                        },
                                    userScrollEnabled = !immersive && !ambientShown,
                                    key = { currentTabs.getOrNull(it)?.name ?: "page_$it" },
                                ) { targetPage ->
                                val page = currentTabs.getOrElse(targetPage) { WeatherTab.HOME }
                                val scrollState = scrollStates[page.ordinal]
                                if (page != WeatherTab.HOME) {
                                    val nonHomeTopModifier = if (wide) {
                                        Modifier.statusBarsPadding().padding(top = 28.dp)
                                    } else {
                                        Modifier.dynamicTopPadding(contentTopPx)
                                    }
                                    Column(
                                        Modifier
                                            .fillMaxSize()
                                            .verticalScroll(scrollState)
                                            .then(nonHomeTopModifier)
                                            .navigationBarsPadding()
                                            .padding(bottom = 120.dp),
                                        verticalArrangement = Arrangement.spacedBy(20.dp),
                                    ) {
                                        val sectionModifier = Modifier.padding(horizontal = SIDE_PADDING)
                                        when (page) {
                                            WeatherTab.CONDITIONS -> DetailsSection(
                                                snapshot = snapshot,
                                                units = units,
                                                palette = palette,
                                                modifier = sectionModifier,
                                                wide = wide,
                                                hasFold = hasFold,
                                                leftFraction = leftFraction,
                                                hingeFraction = hingeFraction,
                                                scrollState = scrollState,
                                            )
                                            WeatherTab.ACTIVITIES -> {
                                                ActivitySection(
                                                    snapshot = snapshot,
                                                    units = units,
                                                    palette = palette,
                                                    modifier = sectionModifier,
                                                    wide = wide,
                                                    hasFold = hasFold,
                                                    leftFraction = leftFraction,
                                                    hingeFraction = hingeFraction,
                                                )
                                            }
                                            else -> {
                                                val showSun = MainSection.SUN in visibleSections
                                                val showSky = MainSection.SKY_EVENTS in visibleSections
                                                if (!wide) {
                                                    if (showSun) SunSection(snapshot, palette, sectionModifier)
                                                    if (showSky) SkyEventsSection(snapshot, palette, sectionModifier)
                                                } else if (hasFold) {
                                                    val rightFraction = (1f - leftFraction - hingeFraction).coerceAtLeast(0.05f)
                                                    val innerPad = if (hingeFraction > 0f) 10.dp else 8.dp
                                                    Row(Modifier.fillMaxWidth()) {
                                                        Column(Modifier.weight(leftFraction).padding(start = SIDE_PADDING, end = innerPad)) {
                                                            if (showSun) SunSection(snapshot, palette, Modifier.fillMaxWidth())
                                                        }
                                                        if (hingeFraction > 0f) Spacer(Modifier.weight(hingeFraction))
                                                        Column(Modifier.weight(rightFraction).padding(start = innerPad, end = SIDE_PADDING)) {
                                                            if (showSky) SkyEventsSection(snapshot, palette, Modifier.fillMaxWidth())
                                                        }
                                                    }
                                                } else {
                                                    Row(
                                                        Modifier.fillMaxWidth().padding(horizontal = SIDE_PADDING),
                                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                    ) {
                                                        if (showSun) {
                                                            Box(Modifier.weight(1f)) { SunSection(snapshot, palette, Modifier.fillMaxWidth()) }
                                                        }
                                                        if (showSky) {
                                                            Box(Modifier.weight(1f)) { SkyEventsSection(snapshot, palette, Modifier.fillMaxWidth()) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (!wide) {
                                    Column(
                                        Modifier
                                            .fillMaxSize()
                                            .verticalScroll(scrollState)
                                            .dynamicTopPadding(contentTopPx)
                                            .navigationBarsPadding()
                                            .padding(bottom = 120.dp),
                                        verticalArrangement = Arrangement.spacedBy(20.dp),
                                    ) {
                                        WeatherBriefCard(advice, palette, Modifier.padding(horizontal = SIDE_PADDING), onAsk = openAsk)
                                        AlertsSection(snapshot.mergedAlerts(hiddenAlerts), palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        NowcastBanner(snapshot, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        ChangesBanner(units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        HourlySection(snapshot, units.temperature, palette, units = units)
                                        if (MainSection.TREND in visibleSections) TrendSection(snapshot, units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        snapshot.upcomingDays().takeIf { it.isNotEmpty() }
                                            ?.let { DailySection(it, units, palette) }
                                        if (MainSection.HISTORY in visibleSections) DayTrendSection(state.snapshot ?: snapshot, units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        if (!shapedDetails && MainSection.DETAILS in visibleSections) DetailsSection(snapshot, units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        if (MainSection.RADAR in visibleSections) RadarSection(state.snapshot ?: snapshot, units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        if (MainSection.AIR_QUALITY in visibleSections) AqiSection(state.snapshot ?: snapshot, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        if (MainSection.MARINE in visibleSections) MarineSection(state.snapshot ?: snapshot, units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        if (MainSection.RIVER in visibleSections) RiverSection(state.snapshot ?: snapshot, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                        ConfidencePill(state.snapshot ?: snapshot, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                    }
                                } else {
                                    Column(
                                        Modifier
                                            .fillMaxSize()
                                            .verticalScroll(scrollState)
                                            .navigationBarsPadding()
                                            .padding(bottom = 120.dp),
                                    ) {
                                        val gapPx = with(density) { 20.dp.roundToPx() }
                                        val slackPx = with(density) { 48.dp.roundToPx() }
                                        val placedLeft = remember { HashMap<MainSection, Boolean>() }
                                        val floatingSections = BALANCED_SECTIONS.filter { it in visibleSections && it !in TAB_SECTIONS }
                                        var left = leftFixedBottom.intValue
                                        var right = rightFixedBottom.intValue + gapPx
                                        val leftSections = mutableListOf<MainSection>()
                                        val rightSections = mutableListOf<MainSection>()
                                        // Greedy fill of the shorter column; the slack keeps a card where it is when the columns are nearly level.
                                        floatingSections.forEach { section ->
                                            val height = sectionHeights[section] ?: 0
                                            val previous = placedLeft[section]
                                            val goLeft = if (previous != null && abs(left - right) < slackPx) previous else left <= right
                                            placedLeft[section] = goLeft
                                            if (goLeft) {
                                                leftSections += section
                                                left += height
                                            } else {
                                                rightSections += section
                                                right += height
                                            }
                                        }
                                        val balancedSection: @Composable (MainSection) -> Unit = { section ->
                                            Box(Modifier.onSizeChanged { sectionHeights[section] = it.height }) {
                                                val sectionModifier = Modifier.padding(top = 20.dp).padding(horizontal = SIDE_PADDING)
                                                val live = state.snapshot ?: snapshot
                                                when (section) {
                                                    MainSection.SUN -> SunSection(snapshot, palette, sectionModifier)
                                                    MainSection.SKY_EVENTS -> SkyEventsSection(snapshot, palette, sectionModifier)
                                                    MainSection.HISTORY -> DayTrendSection(live, units, palette, sectionModifier)
                                                    MainSection.ACTIVITIES -> ActivitySection(snapshot, units, palette, sectionModifier)
                                                    MainSection.RADAR -> RadarSection(live, units, palette, sectionModifier)
                                                    MainSection.AIR_QUALITY -> AqiSection(live, palette, sectionModifier)
                                                    MainSection.MARINE -> MarineSection(live, units, palette, sectionModifier)
                                                    MainSection.RIVER -> RiverSection(live, palette, sectionModifier)
                                                    else -> Unit
                                                }
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth()) {
                                            Column(
                                                Modifier
                                                    .weight(leftFraction)
                                                    .dynamicTopPadding(contentTopPx),
                                            ) {
                                                Column(
                                                    Modifier.onGloballyPositioned { leftFixedBottom.intValue = (it.positionInRoot().y + it.size.height).roundToInt() },
                                                    verticalArrangement = Arrangement.spacedBy(20.dp),
                                                ) {
                                                    WeatherBriefCard(advice, palette, Modifier.padding(horizontal = SIDE_PADDING), onAsk = openAsk)
                                                    AlertsSection(snapshot.mergedAlerts(hiddenAlerts), palette, Modifier.padding(horizontal = SIDE_PADDING))
                                                    NowcastBanner(snapshot, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                                    ChangesBanner(units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                                    snapshot.upcomingDays().takeIf { it.isNotEmpty() }
                                                        ?.let { DailySection(it, units, palette) }
                                                }
                                                leftSections.forEach { section -> key(section) { balancedSection(section) } }
                                            }
                                            if (hingeFraction > 0f) Spacer(Modifier.weight(hingeFraction))
                                            Column(
                                                Modifier
                                                    .weight((1f - leftFraction - hingeFraction).coerceAtLeast(0.05f))
                                                    .statusBarsPadding()
                                                    .padding(top = 28.dp),
                                            ) {
                                                Column(
                                                    Modifier.onGloballyPositioned { rightFixedBottom.intValue = (it.positionInRoot().y + it.size.height).roundToInt() },
                                                    verticalArrangement = Arrangement.spacedBy(20.dp),
                                                ) {
                                                    HourlySection(snapshot, units.temperature, palette, units = units)
                                                    if (MainSection.TREND in visibleSections) TrendSection(snapshot, units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                                    if (!shapedDetails && MainSection.DETAILS in visibleSections) DetailsSection(snapshot, units, palette, Modifier.padding(horizontal = SIDE_PADDING))
                                                }
                                                rightSections.forEach { section -> key(section) { balancedSection(section) } }
                                                ConfidencePill(state.snapshot ?: snapshot, palette, Modifier.padding(top = 20.dp).padding(horizontal = SIDE_PADDING))
                                            }
                                        }
                                    }
                                }
                                }
                                }
                            }
                            if (timelineActive && immersive) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .timelineSlider(timeline, units.temperature)
                                        .timelineGestures(
                                            timeline = timeline,
                                            scope = scope,
                                            stepPx = (rootWidthPx.intValue / TIMELINE_STEPS_PER_SCREEN).coerceAtLeast(1f),
                                            onVerticalDrag = { dy -> ambient.floatValue = (ambient.floatValue + dy / ambientRangePx).coerceIn(0f, 1f) },
                                            onVerticalEnd = {
                                                scope.launch { settleAmbient(ambient, if (ambient.floatValue > 0.5f) 1f else 0f, compatibility) }
                                            },
                                        ),
                                )
                            }
                            val wantsAmbientForecast = settings.isAmbientForecastEnabled() && !timelineActive
                            val ambientSplit = wide && (wantsAmbientForecast || timelineActive) &&
                                with(density) { ambientSideBySide(rootWidthPx.intValue.toDp(), rootHeightPx.intValue.toDp()) }
                            val showAmbientForecast = wantsAmbientForecast &&
                                (ambientSplit || ambientForecastFits(rootHeightPx.intValue, ambientClockPx.intValue, ambientForecastPx.intValue))
                            if (!wide || awayFromHome < 0.99f) {
                                Column(
                                    Modifier
                                        .align(if (wide) Alignment.TopStart else Alignment.TopCenter)
                                        .then(if (wide) Modifier.fillMaxWidthFraction { lerp(leftFraction, if (ambientSplit) AMBIENT_SPLIT else 1f, ambient.floatValue) } else Modifier.fillMaxWidth())
                                        .graphicsLayer {
                                            if (wide) {
                                                alpha = (1f - awayFromHome).coerceIn(0f, 1f)
                                                if (ambient.floatValue == 0f) {
                                                    translationY = -scrollState.value.toFloat() - awayFromHome * 32.dp.toPx()
                                                }
                                            }
                                        }
                                        .layout { measurable, constraints ->
                                            val placeable = measurable.measure(constraints)
                                            if (ambient.floatValue == 0f && (!wide || awayFromHome == 0f)) topPx = placeable.height.toFloat()
                                            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                                        }
                                        .layout { measurable, constraints ->
                                            val placeable = measurable.measure(constraints)
                                            val pull = (COLLAPSED_STATUS_OVERLAP.toPx() * collapse.floatValue).roundToInt()
                                            layout(placeable.width, (placeable.height - pull).coerceAtLeast(0)) { placeable.place(0, -pull) }
                                        }
                                        .statusBarsPadding(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Spacer(
                                        Modifier.layout { measurable, constraints ->
                                            val height = lerp(LOCATION_TOP_GAP.toPx(), 0f, collapse.floatValue).roundToInt()
                                            val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                                            layout(placeable.width, height) { placeable.place(0, 0) }
                                        },
                                    )
                                    if (locationAtTop) {
                                        Box(Modifier.foldAway { maxOf(((collapse.floatValue - 0.25f) / 0.5f).coerceIn(0f, 1f), ambient.floatValue) }) {
                                            LocationChip(snapshot, skyPalette, backdrop, { overlayOrigin }, Modifier.padding(horizontal = SIDE_PADDING).onSizeChanged { locationHeightPx.intValue = it.height }, onClick = { showLocations = true })
                                        }
                                    }
                                    val menuLabel = stringResource(R.string.action_menu)
                                    val ambientInset = WindowInsets.statusBars.getTop(density) + with(density) { 14.dp.roundToPx() }
                                    val ambientHeight = (rootHeightPx.intValue - ambientInset * 2).coerceAtLeast(0)
                                    Header(
                                        snapshot,
                                        units.temperature,
                                        skyPalette,
                                        { collapse.floatValue },
                                        { ambient.floatValue },
                                        Modifier
                                            .semantics {
                                                // Immersive mode has no toolbar, so the drawer is otherwise only a drag away.
                                                if (immersiveMode) customActions = listOf(CustomAccessibilityAction(menuLabel) { settleDrawer(1f); true })
                                            }
                                            .padding(horizontal = SIDE_PADDING)
                                            .ambientCenter(
                                                { ambient.floatValue },
                                                ambientHeight,
                                                if (ambientSplit) AMBIENT_TOP_BLANK else 0f,
                                                rememberAnimatedAvailable(
                                                    if (ambientSplit) {
                                                        (rootHeightPx.intValue * AMBIENT_SPLIT_FILL).roundToInt()
                                                    } else {
                                                        ambientAvailable(
                                                            rootHeightPx.intValue,
                                                            ambientClockPx.intValue,
                                                            if (showAmbientForecast || timelineActive) ambientForecastPx.intValue else 0,
                                                            with(density) { AMBIENT_TEXT_GAP.roundToPx() },
                                                        )
                                                    },
                                                ),
                                            ),
                                    )
                                }
                            }
                            if (ambientShown) {
                                AmbientSurroundings(
                                    split = ambientSplit,
                                    clock = { modifier ->
                                        AmbientClock(
                                            { ambient.floatValue },
                                            skyPalette,
                                            modifier.onSizeChanged { ambientClockPx.intValue = it.height },
                                            timeMillis = presentation.clockLabel.takeIf { timelineActive },
                                            showReturn = timelineActive && showTimelineReturn,
                                            atNow = presentation.timelineAtNow,
                                            onReturn = {
                                                HapticUtil.performVirtualKeyHaptic(view)
                                                timeline.animateTo(scope, 0f)
                                            },
                                        )
                                    },
                                    forecast = { modifier ->
                                        val measured = modifier.onSizeChanged { ambientForecastPx.intValue = it.height }
                                        if (timelineActive) {
                                            TimelineRain({ ambient.floatValue }, snapshot?.chanceOfRain, skyPalette, measured)
                                        }
                                        if (showAmbientForecast) {
                                            AmbientForecast({ ambient.floatValue }, snapshot, units.temperature, palette, measured)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            if (!immersiveMode) {
                OvercastToolbar(
                    visible = snapshot != null && !immersive && !sheetOpen && !mapHost.active && !bottomChromeHidden,
                    tabs = tabs,
                    selectedIndex = pagerState.currentPage,
                    onSelect = { scope.launch { jumpToTab(it) } },
                    onReorder = { showTabOrder = true },
                    condition = snapshot?.condition ?: WeatherCondition.UNKNOWN,
                    isDay = snapshot?.isDay ?: true,
                    palette = palette,
                    host = forecastSheetHost,
                    onOpenMenu = { forecastSheetHost.open(ForecastSheetTarget.Menu) },
                    leftPaneFraction = leftFraction.takeIf { hasFold },
                    // Stays above a morphing card while it leaves, so nothing is drawn across it.
                    modifier = Modifier
                        .renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = 1f,
                            renderInOverlay = {
                                val involved = forecastSheetTransition.targetState ?: forecastSheetTransition.currentState
                                isTransitionActive && involved != ForecastSheetTarget.Menu
                            },
                        ),
                )
            } else {
                var showPagination by remember { mutableStateOf(false) }
                var pagerInitialized by remember { mutableStateOf(false) }
                LaunchedEffect(pagerState.isScrollInProgress, pagerState.currentPage) {
                    if (!pagerInitialized) {
                        pagerInitialized = true
                        return@LaunchedEffect
                    }
                    if (pagerState.isScrollInProgress) {
                        showPagination = true
                    } else {
                        showPagination = true
                        delay(900L)
                        showPagination = false
                    }
                }
                ImmersivePageIndicator(
                    visible = showPagination && snapshot != null && !immersive && !sheetOpen && !mapHost.active && !drawerVisible,
                    pageCount = tabs.size,
                    currentPage = pagerState.currentPage,
                    pageOffsetFraction = pagerState.currentPageOffsetFraction,
                    palette = palette,
                    leftPaneFraction = leftFraction.takeIf { hasFold },
                )
            }
            if (showDrawerHint) {
                DrawerHintPill(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        settleDrawer(1f)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp),
                )
            }
            if (drawerVisible && !pagerState.isScrollInProgress) {
                val closeLabel = stringResource(R.string.sky_view_close)
                Box(
                    Modifier
                        .fillMaxSize()
                        .semantics {
                            contentDescription = closeLabel
                            onClick { settleDrawer(0f); true }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures {
                                HapticUtil.performVirtualKeyHaptic(view)
                                settleDrawer(0f)
                            }
                        },
                )
            }
            }
            ForecastDetailSheetOverlay(
                host = forecastSheetHost,
                palette = palette,
                overlayOrigin = overlayOrigin,
                snapshot = snapshot,
                error = state.error,
                refreshing = state.loading,
                onRefresh = ::refreshNow,
                onShare = { showShare = true },
                places = shownPlaces,
                units = units,
                onOpenLocations = { showLocations = true },
                onSelectPlace = { place ->
                    if (!isShowing(place)) selectPlace(place)
                },
                onOpenSettings = onOpenSettings,
            )
            FullscreenMapOverlay(mapHost)
            FullscreenDayTrendOverlay(mapHost.dayTrend, units, palette)
            FullscreenDialOverlay(mapHost, units, palette)
            if (showTabOrder) {
                TabOrderSheet(tabs, onDismissRequest = { showTabOrder = false })
            }
            if (showAsk && snapshot != null) {
                AskSheet(snapshot, units, onDismiss = { showAsk = false })
            }
            if (showShare && snapshot != null) {
                ShareSheet(snapshot, units, now, skyPalette.isLight, effectSpec, onDismiss = { showShare = false })
            }
        }
        }
        }
    }
}

internal fun skyState(snapshot: WeatherSnapshot, now: Long): Pair<Float, Boolean>? {
    val rise = snapshot.extras?.sunriseMillis ?: return null
    val set = snapshot.extras?.sunsetMillis ?: return null
    val day = 24 * 60 * 60_000L
    val shift = Math.floorDiv(now - rise, day) * day
    val r = rise + shift
    val s = set + shift
    val isSun = now in r..s
    val t = when {
        isSun -> (now - r).toFloat() / (s - r).coerceAtLeast(1L)
        now > s -> (now - s).toFloat() / ((r + day) - s).coerceAtLeast(1L)
        else -> (now - (s - day)).toFloat() / (r - (s - day)).coerceAtLeast(1L)
    }.coerceIn(0f, 1f)
    return t to isSun
}

internal class BodyInSky(val progress: Float, val isSun: Boolean, val fade: Float)

// The sun by day. By night the moon, but only while it's really up.
internal fun bodyInSky(snapshot: WeatherSnapshot, now: Long): BodyInSky? {
    val (t, isSun) = skyState(snapshot, now) ?: return null
    // Forecasts saved before places were kept with them.
    if (isSun || snapshot.latitude == null || snapshot.longitude == null) return BodyInSky(t, isSun, 1f)
    val progress = MoonPasses.progress(now, snapshot.latitude, snapshot.longitude) ?: return null
    // It can already be high up when the sun sets, so it comes and goes with the dark.
    return BodyInSky(progress, isSun = false, fade = (minOf(t, 1f - t) / DUSK_SHARE).coerceIn(0f, 1f))
}

private const val DUSK_SHARE = 0.05f

// A cached snapshot keeps the day flag from when it was fetched, which can disagree with the body being drawn.
internal fun WeatherSnapshot.atSkyTime(time: Long): WeatherSnapshot =
    skyState(this, time)?.let { (_, isSun) -> copy(isDay = isSun) } ?: this

internal val SKY_HEIGHT = 360.dp
private val DRAWER_NUDGE_DISTANCE = 28.dp
private val SKY_BODY_RADIUS = 20.dp
private val LOCATION_TOP_GAP = 14.dp
private val LOCATION_HEIGHT = 52.dp
private val LOCATION_SKY_GAP = 12.dp

@Composable
internal fun SkyBody(snapshot: WeatherSnapshot, now: () -> Long, collapse: () -> Float, rise: () -> Float = { 1f }, ceiling: () -> Float = { 0f }) {
    val currentCollapse by rememberUpdatedState(collapse)
    val hidden by remember { derivedStateOf { currentCollapse() * 1.6f >= 1f } }
    if (hidden) return
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(SKY_HEIGHT)
            .graphicsLayer { translationY = -collapse() * 60.dp.toPx() },
    ) {
        drawSkyBody(snapshot, now(), (1f - collapse() * 1.6f).coerceIn(0f, 1f), rise(), ceiling())
    }
}

// Rises on the left and sets on the right, the way the hours run.
// The ceiling is the highest the middle of the sun or moon may climb, to stay clear of what is shown above it.
internal fun skyPoint(size: Size, shown: Float, ceiling: Float = 0f): Offset {
    val horizon = size.height * 0.66f
    val climb = minOf(size.height * 0.4f, horizon - ceiling).coerceAtLeast(0f)
    return Offset(size.width * (0.1f + 0.8f * shown), horizon - climb * kotlin.math.sin(Math.PI.toFloat() * shown))
}

internal fun DrawScope.skySunAnchor(
    snapshot: WeatherSnapshot,
    time: Long,
    skySize: Size = size,
    hide: Float = 1f,
    rise: Float = 1f,
    offsetY: Float = 0f,
    ceiling: Float = 0f,
): SunAnchor? {
    val (t, isSun) = skyState(snapshot, time) ?: return null
    if (!isSun) return null
    val shown = t * rise
    val horizonFade = (minOf(shown, 1f - shown) / 0.1f).coerceIn(0f, 1f)
    val point = skyPoint(skySize, shown, ceiling)
    return SunAnchor(Offset(point.x, point.y + offsetY), hide * horizonFade)
}

internal fun DrawScope.drawSkyBody(snapshot: WeatherSnapshot, time: Long, hide: Float = 1f, rise: Float = 1f, ceiling: Float = 0f) {
    val body = bodyInSky(snapshot, time) ?: return
    val isSun = body.isSun
    val color = if (isSun) Color(0xFFFFE2A8) else Color(0xFFE6ECFF)
    val moonPhase = snapshot.moonPhaseAt(time)
    val shown = body.progress * rise
    val horizonFade = (minOf(shown, 1f - shown) / 0.1f).coerceIn(0f, 1f) * body.fade
    val (x, y) = skyPoint(size, shown, ceiling)
    val alpha = 0.5f * hide * horizonFade
    val glowRadius = 110.dp.toPx()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha * 0.55f), Color.Transparent),
            center = Offset(x, y),
            radius = glowRadius,
        ),
        radius = glowRadius,
        center = Offset(x, y),
    )
    if (isSun) {
        drawCircle(color.copy(alpha = alpha * 0.7f), radius = SKY_BODY_RADIUS.toPx(), center = Offset(x, y))
    } else {
        drawMoonPhase(Offset(x, y), SKY_BODY_RADIUS.toPx(), moonPhase, color, litAlpha = alpha * 0.8f, darkAlpha = alpha * 0.16f)
    }
}

internal val LocalRainSurfaces = androidx.compose.runtime.staticCompositionLocalOf<SnapshotStateMap<String, RainSurfaceSource>?> { null }

internal class RainSurfaceSource(val corner: Float, val mask: (() -> Rect)?) {
    var coordinates: LayoutCoordinates? = null

    fun resolve(key: String): RainSurface? {
        val c = coordinates?.takeIf { it.isAttached } ?: return null
        val position = c.positionInRoot()
        val local = Rect(Offset.Zero, Size(c.size.width.toFloat(), c.size.height.toFloat()))
        val visible = (mask?.invoke()?.intersect(local) ?: local).translate(position)
        if (visible.width <= 0f || visible.height <= 0f) return null
        return RainSurface(key, visible, corner, position.x, local.width)
    }
}

@Composable
internal fun Modifier.rainSurface(key: String, corner: Dp = 28.dp, mask: (() -> Rect)? = null): Modifier {
    val registry = LocalRainSurfaces.current ?: return this
    val cornerPx = with(LocalDensity.current) { corner.toPx() }
    val source = remember(key, cornerPx) { RainSurfaceSource(cornerPx, mask) }
    DisposableEffect(key, source) {
        registry[key] = source
        onDispose { registry.remove(key) }
    }
    return this.onGloballyPositioned { source.coordinates = it }
}

internal val SIDE_PADDING = 20.dp
private class TabsHolder(var tabs: List<WeatherTab>)
private val TAB_SECTIONS = setOf(MainSection.ACTIVITIES, MainSection.SUN, MainSection.SKY_EVENTS)
private val BALANCED_SECTIONS = listOf(
    MainSection.ACTIVITIES,
    MainSection.SUN,
    MainSection.SKY_EVENTS,
    MainSection.HISTORY,
    MainSection.RADAR,
    MainSection.AIR_QUALITY,
    MainSection.MARINE,
    MainSection.RIVER,
)
private const val BOTTOM_CHROME_RETURN_MS = 600L
private const val CONTENT_FADE_MS = 500
private const val EFFECTS_DELAY_MS = 450L
private const val EFFECTS_FADE_MS = 1800
private const val REFRESH_DELAY_MS = 600L
private val COLLAPSE_RANGE = 520.dp
private val COLLAPSED_STATUS_OVERLAP = 10.dp
private const val QUARTER_HOUR_MS = 15 * 60_000L
private const val TIMELINE_STEPS_PER_SCREEN = 4f
private val TIMELINE_RETURN_SIZE = 48.dp
private const val TWO_PANE_MIN_WIDTH_DP = 600

@Composable
private fun rememberVerticalFold(): State<android.graphics.Rect?> {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    return produceState<android.graphics.Rect?>(null, activity) {
        if (activity == null) return@produceState
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
            value = info.displayFeatures
                .filterIsInstance<FoldingFeature>()
                .firstOrNull { it.isSeparating && it.orientation == FoldingFeature.Orientation.VERTICAL }
                ?.bounds
        }
    }
}

private const val TWO_PANE_LEFT_WEIGHT = 0.42f
private const val COMBINE_AT = 0.9f
private const val HEADER_EXTRAS_DP = 170f

internal fun Modifier.foldAway(fraction: Float): Modifier = foldAway { fraction }

internal fun Modifier.foldAway(fraction: () -> Float): Modifier =
    this
        .layout { measurable, constraints ->
            val f = fraction()
            val placeable = measurable.measure(constraints)
            layout(placeable.width, (placeable.height * (1f - f)).roundToInt()) {
                if (f < 1f / 1.4f) placeable.placeRelative(0, 0)
            }
        }
        .graphicsLayer { alpha = (1f - fraction() * 1.4f).coerceIn(0f, 1f) }

private fun Modifier.dynamicTopPadding(top: () -> Int): Modifier = layout { measurable, constraints ->
    val pad = top()
    val placeable = measurable.measure(constraints.offset(vertical = -pad))
    layout(constraints.constrainWidth(placeable.width), constraints.constrainHeight(placeable.height + pad)) {
        placeable.placeRelative(0, pad)
    }
}

private fun Modifier.fillMaxWidthFraction(fraction: () -> Float): Modifier = layout { measurable, constraints ->
    val width = (constraints.maxWidth * fraction()).roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth)
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

@Composable
private fun EdgeBlurBox(topFade: () -> Float, bottomFade: () -> Float, bottomStrength: () -> Float, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.progressiveEdgeBlur(blurRadius = 40f, topHeight = topFade, bottomHeight = bottomFade, bottomStrength = bottomStrength),
        content = content,
    )
}

private val temperatureFonts = ConcurrentHashMap<Int, FontFamily>()
private val systemTemperatureFonts = ConcurrentHashMap<Int, FontFamily>()

@OptIn(ExperimentalTextApi::class)
internal fun temperatureFont(widthAxis: Int, weightAxis: Int): FontFamily {
    if (SystemFontState.enabled) return systemTemperatureFonts.getOrPut(weightAxis) { FontFamily(systemTypeface(weightAxis)) }
    return temperatureFonts.getOrPut(widthAxis * 10_000 + weightAxis) {
        FontFamily(
            Font(
                R.font.google_sans_flex,
                weight = FontWeight(weightAxis),
                variationSettings = FontVariation.Settings(
                    FontVariation.width(widthAxis.toFloat()),
                    FontVariation.weight(weightAxis),
                    FontVariation.Setting("ROND", 100f),
                ),
            ),
        )
    }
}

@Composable
internal fun Header(snapshot: WeatherSnapshot, unit: TemperatureUnit, palette: WeatherPalette, progressOf: () -> Float, ambientOf: () -> Float, modifier: Modifier) {
    val progress = progressOf()
    val ambient = ambientOf()
    val signedNumber = WeatherFormat.temperature(snapshot.tempC, unit).withoutIsolates().removeSuffix("°")
    val negative = (signedNumber.toIntOrNull() ?: 0) < 0
    val number = if (negative) signedNumber.removePrefix("-") else signedNumber
    var previousNumber by remember { mutableStateOf(signedNumber) }
    val numberRising = (signedNumber.toIntOrNull() ?: 0) >= (previousNumber.toIntOrNull() ?: 0)
    SideEffect { previousNumber = signedNumber }
    
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val fontScale = LocalDensity.current.fontScale
    
    val heightCap = ((screenHeightDp * 0.6f - HEADER_EXTRAS_DP) / 0.86f / fontScale).coerceAtLeast(64f)
    val expanded = minOf(if (number.length >= 3) 290f else 390f, heightCap)
    val font = temperatureFont(lerp(52f, 125f, progress).roundToInt(), lerp(1f, 800f, progress).roundToInt())
    val ambientMax = screenHeightDp * 0.72f / 0.86f / fontScale
    val letterSpacing = lerp(lerp(-14f, -1f, progress), -14f * ambientMax / 390f, ambient)
    val textMeasurer = rememberTextMeasurer()
    val hazeStrength = ((snapshot.tempC - 30.0) / 12.0).toFloat().coerceIn(0f, 1f) * (1f - progress * 5f).coerceIn(0f, 1f)
    var combined by remember { mutableStateOf(false) }
    if (progress >= COMBINE_AT) combined = true else if (progress < COMBINE_AT - 0.08f) combined = false
    val morph by animateFloatAsState(if (combined) 1f else 0f, tween(320), label = "weatherHeaderMorph")
    BoxWithConstraints(modifier.fillMaxWidth().spokenTogether()) {
        val size = fitDigitSize(textMeasurer, number, negative, font, letterSpacing, lerp(lerp(expanded, COLLAPSED_DIGITS_SP, progress), ambientMax, ambient), constraints.maxWidth * DIGITS_MAX_WIDTH_FRACTION).sp
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(lerp(20f, 0f, progress).dp))
            TemperatureAndCondition(
                progress = morph,
                gap = lerp(4f, 16f, morph).dp,
                digits = {
                    val digitStyle = TextStyle(fontFamily = font, fontSize = size, lineHeight = size * 0.86f, letterSpacing = letterSpacing.sp)
                    val degreeFirst = usesNativeDigits() && isRtlLocale()
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    CenteredDigits(
                        leading = {
                            Row {
                                if (degreeFirst) DegreeSign(size, font, palette.onBase)
                                if (negative) Text("-", color = palette.onBase, style = digitStyle, maxLines = 1, softWrap = false)
                            }
                        },
                        digits = { RollingClock(number, palette.onBase, numberRising, digitStyle) },
                        trailing = { if (!degreeFirst) DegreeSign(size, font, palette.onBase) },
                        modifier = Modifier.heatHaze(hazeStrength).spoken(WeatherFormat.temperature(snapshot.tempC, unit)),
                    )
                    }
                },
                condition = {
                    AnimatedContent(
                        targetState = Triple(snapshot.condition, snapshot.isDay, snapshot.conditionText),
                        transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                        label = "headerCondition",
                    ) { (condition, isDay, text) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            WeatherIcon(condition, isDay, palette.accent, Modifier.size(if (combined) 24.dp else 32.dp))
                            Text(localizedConditionText(LocalContext.current, condition, text, snapshot.conditionTextLanguage ?: "und"), color = palette.onBase, style = if (combined) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
            )
            Column(Modifier.foldAway(maxOf((progress / 0.5f).coerceIn(0f, 1f), ambient))) {
                Spacer(Modifier.height(6.dp))
                val feelsLike = stringResource(R.string.weather_feels_like, WeatherFormat.temperature(snapshot.feelsLikeC, unit))
                Text(
                    listOf(
                        stringResource(R.string.weather_high_low, WeatherFormat.temperature(snapshot.todayHighC(), unit), WeatherFormat.temperature(snapshot.todayLowC(), unit)),
                        feelsLike,
                    ).joinToString(" · "),
                    color = palette.onBaseMuted,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.spoken("${Spoken.highLow(LocalContext.current, snapshot.todayHighC(), snapshot.todayLowC(), unit)}, $feelsLike"),
                )
            }
        }
    }
}

private const val DIGITS_MAX_WIDTH_FRACTION = 0.95f
private const val COLLAPSED_DIGITS_SP = 34f

private fun fitDigitSize(
    measurer: TextMeasurer,
    number: String,
    negative: Boolean,
    font: FontFamily,
    letterSpacing: Float,
    sizeSp: Float,
    maxWidthPx: Float,
): Float {
    if (maxWidthPx <= 0f) return sizeSp
    var size = sizeSp
    repeat(3) {
        val digitStyle = TextStyle(fontFamily = font, fontSize = size.sp, letterSpacing = letterSpacing.sp)
        fun widthOf(char: Char) = measurer.measure(char.toString(), digitStyle, maxLines = 1, softWrap = false).size.width
        // RollingClock lays out every digit on its own, so kerning across the whole number doesn't apply.
        val digits = number.sumOf { widthOf(it) }
        val minus = if (negative) widthOf('-') else 0
        val degree = measurer.measure(
            "\u00b0",
            TextStyle(fontFamily = font, fontSize = (size * 0.42f).sp),
            maxLines = 1,
            softWrap = false,
        ).size.width
        val total = digits + 2 * maxOf(minus, degree)
        if (total <= maxWidthPx) return size
        size *= maxWidthPx / total
    }
    return size
}

// The signs hang off either side in equal slots, so only the digits count towards centring.
@Composable
private fun CenteredDigits(
    leading: @Composable () -> Unit,
    digits: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(leading, digits, trailing), modifier = modifier) { (leadingSlot, digitsSlot, trailingSlot), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = leadingSlot.firstOrNull()?.measure(loose)
        val end = trailingSlot.first().measure(loose)
        val middle = digitsSlot.first().measure(loose)
        val side = maxOf(start?.width ?: 0, end.width)
        layout(middle.width + side * 2, maxOf(middle.height, end.height, start?.height ?: 0)) {
            start?.placeRelative(side - start.width, 0)
            middle.placeRelative(side, 0)
            end.placeRelative(side + middle.width, 0)
        }
    }
}

@Composable
private fun TemperatureAndCondition(
    progress: Float,
    gap: Dp,
    digits: @Composable () -> Unit,
    condition: @Composable () -> Unit,
) {
    Layout(content = { digits(); condition() }) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val d = measurables[0].measure(loose)
        val cMax = lerp(constraints.maxWidth.toFloat(), (constraints.maxWidth - d.width - gapPx).coerceAtLeast(0).toFloat(), progress).roundToInt()
        val c = measurables[1].measure(loose.copy(maxWidth = cMax))
        val width = constraints.maxWidth
        val expandedHeight = d.height + gapPx + c.height
        val collapsedHeight = maxOf(d.height, c.height)
        val height = lerp(expandedHeight.toFloat(), collapsedHeight.toFloat(), progress).roundToInt()
        val total = d.width + gapPx + c.width
        val collapsedStart = (width - total) / 2
        layout(width, height) {
            val dx = lerp(((width - d.width) / 2).toFloat(), collapsedStart.toFloat(), progress).roundToInt()
            val dy = lerp(0f, ((collapsedHeight - d.height) / 2).toFloat(), progress).roundToInt()
            val cx = lerp(((width - c.width) / 2).toFloat(), (collapsedStart + d.width + gapPx).toFloat(), progress).roundToInt()
            val cy = lerp((d.height + gapPx).toFloat(), ((collapsedHeight - c.height) / 2).toFloat(), progress).roundToInt()
            d.placeRelative(dx, dy)
            c.placeRelative(cx, cy)
        }
    }
}

@Composable
private fun DegreeSign(digitSize: TextUnit, font: FontFamily, color: Color) {
    val size = digitSize * 0.42f
    Text(
        "°",
        color = color,
        fontFamily = font,
        fontSize = size,
        lineHeight = size,
        maxLines = 1,
        softWrap = false,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HourlySection(
    snapshot: WeatherSnapshot,
    unit: TemperatureUnit,
    palette: WeatherPalette,
    surfacePrefix: String = "hourly",
    units: WeatherUnits? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val sheetHost = LocalForecastSheetHost.current
    val now by rememberMinuteClock()
    val hours = remember(snapshot, now) { snapshot.upcomingHours(now) }
    if (hours.isEmpty()) return
    val carouselState = key(hours.size) { rememberCarouselState { hours.size } }
    val cardShape = MaterialTheme.shapes.extraLarge
    Column {
        HorizontalMultiBrowseCarousel(
            state = carouselState,
            preferredItemWidth = 104.dp,
            itemSpacing = 4.dp,
            contentPadding = PaddingValues(horizontal = SIDE_PADDING),
            modifier = Modifier.fillMaxWidth().height(176.dp).scrollEdges(SIDE_PADDING, fade = false).containHorizontalScroll(),
        ) { index ->
            val hour = hours[index]
            val itemKey = "hour_${hour.timeMillis}"
            val hourLabel = hourCardLabel(context, hour.timeMillis, now)
            val tempLabel = WeatherFormat.temperature(hour.tempC, unit)

            ForecastCarouselCard(
                surfaceKey = "$surfacePrefix:$index",
                itemKey = itemKey,
                shape = cardShape,
                palette = palette,
                description = Spoken.hour(context, hour, hourLabel, unit),
                sheetHost = sheetHost.takeIf { units != null },
                onClick = if (units != null && sheetHost != null) {
                    {
                        HapticUtil.performVirtualKeyHaptic(view)
                        sheetHost.open(
                            ForecastSheetTarget.Hour(
                                hour = hour,
                                hourLabel = hourLabel,
                                tempLabel = tempLabel,
                                details = hourDetails(context, hour, units),
                                key = itemKey,
                                shape = cardShape,
                            ),
                        )
                    }
                } else {
                    null
                },
            ) {
                Text(
                    hourLabel,
                    color = palette.onBaseMuted,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.sheetSharedText("hour_title_${hour.timeMillis}"),
                )
                WeatherIcon(
                    hour.condition,
                    hour.isDay,
                    palette.accent,
                    Modifier.size(32.dp).sheetSharedBounds("hour_icon_${hour.timeMillis}"),
                )
                Text(
                    tempLabel,
                    color = palette.onBase,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.sheetSharedText("hour_temp_${hour.timeMillis}"),
                )
                Text(
                    "${hour.chanceOfRain}%".localized(),
                    color = palette.accent,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.ForecastCarouselCard(
    surfaceKey: String,
    itemKey: String,
    shape: Shape,
    palette: WeatherPalette,
    description: String,
    sheetHost: ForecastSheetHost?,
    onClick: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val morphConfig = LocalSheetMorphConfig.current
    val sharedScope = LocalSheetSharedTransitionScope.current
    var itemWidth by remember { mutableIntStateOf(0) }
    // The carousel slides items with a layer, which shared element measurements ignore.
    var layerShift by remember { mutableFloatStateOf(0f) }

    val card: @Composable (Modifier) -> Unit = { shared ->
        Box(
            Modifier
                .graphicsLayer { translationX = -layerShift }
                .layout { measurable, constraints ->
                    itemWidth = constraints.maxWidth
                    val mask = carouselItemDrawInfo.maskRect
                    val masked = mask.width > 0.5f
                    val width = if (masked) mask.width.roundToInt() else constraints.maxWidth
                    val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(((if (masked) mask.left else 0f) + layerShift).roundToInt(), 0)
                    }
                }
                .then(shared)
                .clip(shape)
                .background(palette.card)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        ) {
            Column(
                Modifier
                    .spoken(description)
                    .layout { measurable, constraints ->
                        val mask = carouselItemDrawInfo.maskRect
                        val placeable = measurable.measure(Constraints.fixed(itemWidth, constraints.maxHeight))
                        val centre = if (mask.width > 0.5f) mask.center.x else itemWidth / 2f
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place((constraints.maxWidth / 2f - centre).roundToInt(), 0)
                        }
                    }
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                content = content,
            )
        }
    }

    Box(
        Modifier
            .rainSurface(surfaceKey, mask = { carouselItemDrawInfo.maskRect })
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val root = morphConfig.root
                if (sharedScope != null && root != null && root.isAttached) {
                    layerShift = with(sharedScope) {
                        root.localPositionOf(coords, Offset.Zero).x - root.localLookaheadPositionOf(coords).x
                    }
                }
            },
    ) {
        if (sheetHost != null) {
            sheetHost.transition.AnimatedVisibility(
                visible = { it?.key != itemKey },
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                CompositionLocalProvider(LocalSheetAnimatedVisibilityScope provides this) {
                    card(Modifier.sheetSharedContainer(itemKey, shape))
                }
            }
        } else {
            card(Modifier)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailySection(days: List<DailyForecast>, units: WeatherUnits, palette: WeatherPalette) {
    val context = LocalContext.current
    val view = LocalView.current
    val sheetHost = LocalForecastSheetHost.current
    val unit = units.temperature
    val todayLabel = stringResource(R.string.weather_detail_today)
    val low = days.minOf { it.lowC }
    val high = days.maxOf { it.highC }
    val span = (high - low).coerceAtLeast(1.0)
    val hasNights = days.any { it.nightCondition != null }
    val carouselState = key(days.size) { rememberCarouselState { days.size } }
    val cardShape = MaterialTheme.shapes.extraLarge
    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = 88.dp,
        itemSpacing = 4.dp,
        contentPadding = PaddingValues(horizontal = SIDE_PADDING),
        modifier = Modifier.fillMaxWidth().height(320.dp).scrollEdges(SIDE_PADDING, fade = false).containHorizontalScroll(),
    ) { index ->
        val day = days[index]
        val itemKey = "day_${day.dayMillis}"
        val dayLabel = if (index == 0) todayLabel else dayName(day.dayMillis)
        val lowLabel = WeatherFormat.temperature(day.lowC, unit)
        val highLabel = WeatherFormat.temperature(day.highC, unit)

        ForecastCarouselCard(
            surfaceKey = "daily:$index",
            itemKey = itemKey,
            shape = cardShape,
            palette = palette,
            description = Spoken.day(context, day, index == 0, unit),
            sheetHost = sheetHost,
            onClick = {
                HapticUtil.performVirtualKeyHaptic(view)
                sheetHost?.open(
                    ForecastSheetTarget.Day(
                        day = day,
                        dayLabel = dayLabel,
                        lowLabel = lowLabel,
                        highLabel = highLabel,
                        details = dayDetails(context, day, units),
                        key = itemKey,
                        shape = cardShape,
                    ),
                )
            },
        ) {
            Text(
                dayLabel,
                color = palette.onBaseMuted,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.sheetSharedText("day_title_${day.dayMillis}"),
            )
            WeatherIcon(
                day.condition,
                true,
                palette.accent,
                Modifier.padding(top = 12.dp).size(32.dp).sheetSharedBounds("day_icon_${day.dayMillis}"),
            )
            Text(
                highLabel,
                color = palette.onBase,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(top = 12.dp).sheetSharedText("day_high_${day.dayMillis}"),
            )
            val top = ((high - day.highC) / span).toFloat().coerceIn(0f, 1f)
            val bottom = ((day.lowC - low) / span).toFloat().coerceIn(0f, 1f - top)
            Column(
                Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .width(8.dp)
                    .clip(CircleShape)
                    .background(palette.onBase.copy(alpha = 0.12f)),
            ) {
                if (top > 0f) Spacer(Modifier.weight(top))
                Box(Modifier.weight((1f - top - bottom).coerceAtLeast(0.05f)).fillMaxWidth().clip(CircleShape).background(palette.accent))
                if (bottom > 0f) Spacer(Modifier.weight(bottom))
            }
            Text(
                lowLabel,
                color = palette.onBaseMuted,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.sheetSharedText("day_low_${day.dayMillis}"),
            )
            if (hasNights) {
                Box(Modifier.padding(top = 8.dp).size(32.dp)) {
                    day.nightCondition?.let { WeatherIcon(it, false, palette.accent, Modifier.fillMaxSize()) }
                }
            }
            Text(
                "${day.chanceOfRain}%".localized(),
                color = palette.accent,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

internal class Detail(val slot: WeatherDetailSlot, val label: Int, val value: String)

internal fun snapshotDetails(
    context: Context,
    snapshot: WeatherSnapshot,
    units: WeatherUnits,
    insight: InsightData?,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = WeatherTime.zone,
): List<Detail> {
    val extras = snapshot.extras
    return buildList {
        snapshot.humidity?.let { add(Detail(WeatherDetailSlot.HUMIDITY, R.string.weather_detail_humidity, "$it%".localized())) }
        vsUsualDetail(context, snapshot, units, insight)?.let { add(it) }
        snapshot.chanceOfRain?.let { add(Detail(WeatherDetailSlot.RAIN_CHANCE, R.string.weather_detail_rain_chance, "$it%".localized())) }
        (snapshot.upcomingHours(now).firstOrNull()?.uvIndex ?: extras?.uvIndex)?.let {
            add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_uv, uvText(context, it)))
        }
        val direction = extras?.windDirectionDeg?.let { " ${compass(it, context)}" }.orEmpty()
        add(Detail(WeatherDetailSlot.WIND, R.string.weather_detail_wind, WeatherFormat.wind(snapshot.windKph, units.wind, context) + direction))
        extras?.precipitationMm?.let {
            add(Detail(WeatherDetailSlot.PRECIPITATION, R.string.weather_detail_precipitation, WeatherFormat.precipitation(it, units.precipitation, context)))
        }
        extras?.pressureHpa?.let {
            add(Detail(WeatherDetailSlot.PRESSURE, R.string.weather_detail_pressure, WeatherFormat.pressure(it, units.pressure, context)))
        }
        extras?.visibilityKm?.let {
            add(Detail(WeatherDetailSlot.VISIBILITY, R.string.weather_detail_visibility, WeatherFormat.distance(it, units.distance, context)))
        }
        extras?.dewPointC?.let { add(Detail(WeatherDetailSlot.DEW_POINT, R.string.weather_detail_dew_point, WeatherFormat.temperature(it, units.temperature))) }
        extras?.cloudCover?.let { add(Detail(WeatherDetailSlot.CLOUD_COVER, R.string.weather_detail_cloud_cover, "$it%".localized())) }
        val todayDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val today = snapshot.daily?.firstOrNull { it.date(zone) == todayDate }
        today?.sunshineSeconds?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_sunshine, formatDuration(context, it))) }
        today?.daylightSeconds?.let { add(Detail(WeatherDetailSlot.UV, R.string.weather_detail_daylight, formatDuration(context, it))) }
        uvProtectionWindow(snapshot, now, zone)?.let { (start, end) ->
            add(Detail(WeatherDetailSlot.UV, R.string.uv_protection, "${formatHour(context, start, zone)}–${formatHour(context, end, zone)}"))
        }
        extras?.elevationM?.let { add(Detail(WeatherDetailSlot.ALTITUDE, R.string.weather_detail_altitude, WeatherFormat.altitude(it, units.distance, context))) }
        extras?.snowDepthCm?.takeIf { it >= 1 }?.let { add(Detail(WeatherDetailSlot.PRECIPITATION, R.string.weather_detail_snow_depth, WeatherFormat.snow(it, units.precipitation, context))) }
        extras?.freezingLevelM?.takeIf { it < 3000 }?.let { add(Detail(WeatherDetailSlot.DEW_POINT, R.string.weather_detail_freezing_level, "${it.roundToInt()} ${WeatherFormat.unit(context, "m")}".localized())) }
        snapshot.hourly.firstOrNull()?.let { stormRisk(it.cape, it.lightningPotential) }?.takeIf { it != StormRisk.LOW }?.let {
            add(Detail(WeatherDetailSlot.RAIN_CHANCE, R.string.weather_detail_storm_risk, context.getString(stormRiskLabel(it))))
        }
    }
}

@Composable
private fun DetailsSection(
    snapshot: WeatherSnapshot,
    units: WeatherUnits,
    palette: WeatherPalette,
    modifier: Modifier,
    wide: Boolean = false,
    hasFold: Boolean = false,
    leftFraction: Float = 0.5f,
    hingeFraction: Float = 0f,
    scrollState: ScrollState? = null,
) {
    val context = LocalContext.current
    val insight = rememberInsights(snapshot)
    val details = snapshotDetails(context, snapshot, units, insight)
    if (rememberShapedDetails()) {
        ShapedDetails(
            details = details,
            snapshot = snapshot,
            palette = palette,
            modifier = modifier,
            wide = wide,
            hasFold = hasFold,
            leftFraction = leftFraction,
            hingeFraction = hingeFraction,
            scrollState = scrollState,
        )
        return
    }
    val columns = if (wide) 4 else 2
    Column(modifier) {
        Surface(color = palette.card, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.rainSurface("details").fillMaxWidth()) {
            Column(Modifier.padding(vertical = 12.dp, horizontal = 8.dp)) {
                details.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { detail ->
                            Box(Modifier.weight(1f)) {
                                MetricSource(detail, RoundedCornerShape(20.dp)) { shared ->
                                    DetailTile(detail, palette, shared.fillMaxWidth())
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailTile(detail: Detail, palette: WeatherPalette, modifier: Modifier) {
    Row(
        modifier.spokenTogether().padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        WeatherDetailIcon(detail.slot, palette.accent, Modifier.size(26.dp))
        Column {
            Text(stringResource(detail.label), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
            Text(detail.value, color = palette.onBase, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

@Composable
private fun SunSection(snapshot: WeatherSnapshot, palette: WeatherPalette, modifier: Modifier) {
    val now by rememberMinuteClock()
    val phase = snapshot.moonPhaseAt(now)
    Column(modifier) {
        RoundedCardContainer(modifier = Modifier.rainSurface("sun"), spacing = 2.dp, cornerRadius = 28.dp) {
            DayDialCard(snapshot, now, palette)
            MoonTile(phase, palette, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SkyEventsSection(snapshot: WeatherSnapshot, palette: WeatherPalette, modifier: Modifier) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val location = remember(snapshot.updatedAt) { WeatherRepository.lastFetchLocation() }
    val auroraKp by rememberAuroraForecast(location)
    val events = remember(snapshot, location, auroraKp, now / (60 * 60_000L)) {
        SkyEvents.upcoming(context, snapshot, location?.latitude, auroraKp, now)
    }
    if (events.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (location != null) SkyViewfinderCard(palette, Modifier.rainSurface("sky_viewfinder")) { SkyViewfinderActivity.open(context, SkyPick.All) }
        RoundedCardContainer(modifier = Modifier.rainSurface("sky_events"), spacing = 2.dp, cornerRadius = 28.dp) {
            events.forEach { event ->
                SkyEventRow(event, palette, now, onShowSky = if (event.target != null && location != null) ({ SkyViewfinderActivity.open(context, SkyPick.Event(event)) }) else null)
            }
        }
    }
}

@Composable
internal fun rememberAuroraForecast(location: WeatherLocation?): State<List<Pair<Long, Double>>> = produceState(emptyList(), location) {
    if (location == null || abs(location.latitude) < AURORA_MIN_LATITUDE) return@produceState
    value = try {
        AuroraForecast.kpForecast()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

@Composable
private fun SkyViewfinderCard(palette: WeatherPalette, modifier: Modifier, onClick: () -> Unit) {
    val view = LocalView.current
    Surface(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onClick()
        },
        color = palette.card,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(painterResource(R.drawable.rounded_explore_24), contentDescription = null, tint = palette.accent, modifier = Modifier.size(32.dp))
            Text(stringResource(R.string.sky_viewfinder), color = palette.onBase, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.rounded_chevron_right_24), contentDescription = null, tint = palette.onBaseMuted, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun skyEventTitle(event: SkyEvent): String =
    event.name?.let { stringResource(event.titleRes, it) } ?: stringResource(event.titleRes)

internal fun searchSkyEvent(context: Context, title: String, event: SkyEvent) {
    val year = WeatherTime.calendar(event.timeMillis).get(Calendar.YEAR)
    openUrl(context, SettingsRepository(context).getSearchEngine().urlFor("$title $year"))
}

@Composable
private fun SkyEventRow(event: SkyEvent, palette: WeatherPalette, now: Long, onShowSky: (() -> Unit)?) {
    val context = LocalContext.current
    val view = LocalView.current
    val title = skyEventTitle(event)
    val past = event.timeMillis < now - 60 * 60_000L
    val distance = abs(event.timeMillis - now)
    // From a week away the relative time is a full date itself.
    val relative = when {
        distance < 60 * 60_000L -> stringResource(R.string.sky_now)
        distance < DateUtils.WEEK_IN_MILLIS -> DateUtils.getRelativeTimeSpanString(event.timeMillis, now, DateUtils.DAY_IN_MILLIS).toString()
        else -> null
    }
    val sameYear = WeatherTime.calendar(event.timeMillis).get(Calendar.YEAR) == WeatherTime.calendar(now).get(Calendar.YEAR)
    val day = WeatherTime.dateFormatter(if (relative != null || sameYear) "EEEdMMM" else "yMMMEEEd").format(Date(event.timeMillis))
    val detail = listOfNotNull(event.detailRes?.let { context.getString(it) }, event.detail).takeIf { !past }.orEmpty()
    Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .spokenTogether()
                .then(
                    if (onShowSky != null || event.searchable) {
                        Modifier.clickable {
                            HapticUtil.performVirtualKeyHaptic(view)
                            if (onShowSky != null) onShowSky() else searchSkyEvent(context, title, event)
                        }
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer { alpha = if (past) 0.4f else 1f }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(painterResource(event.kind.iconRes), contentDescription = null, tint = if (past) palette.onBaseMuted else palette.accent, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = palette.onBase, style = MaterialTheme.typography.titleSmall)
                Text(
                    (listOfNotNull(relative, day) + detail).joinToString(" · "),
                    color = palette.onBaseMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if ((onShowSky != null || event.searchable) && !past) {
                Icon(painterResource(if (onShowSky != null) R.drawable.rounded_explore_24 else R.drawable.rounded_arrow_outward_24), contentDescription = null, tint = palette.onBaseMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private const val AURORA_MIN_LATITUDE = 44.0

@Composable
private fun MoonTile(phase: Double, palette: WeatherPalette, modifier: Modifier) {
    Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = modifier) {
        Row(Modifier.spokenTogether().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Canvas(Modifier.size(40.dp)) {
                if (palette.isLight) {
                    drawMoonPhase(
                        center, size.minDimension / 2f - 1.dp.toPx(), phase, MOON_LIGHT_LIT,
                        litAlpha = 1f, darkAlpha = 0.6f,
                        darkColor = MOON_LIGHT_INK, outline = MOON_LIGHT_INK,
                    )
                } else {
                    drawMoonPhase(center, size.minDimension / 2f, phase, palette.onBase, litAlpha = 0.95f, darkAlpha = 0.18f)
                }
            }
            Column {
                Text(stringResource(R.string.weather_detail_moon), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(MoonPhase.nameRes(phase)), color = palette.onBase, style = MaterialTheme.typography.headlineSmall)
                Text("${MoonPhase.illuminationPercent(phase)}%".localized(), color = palette.onBaseMuted, style = MaterialTheme.typography.bodyMedium)
                val daysToFull = (((0.5 - phase) % 1.0 + 1.0) % 1.0 * MoonPhase.SYNODIC_DAYS).roundToInt()
                Text(
                    if (daysToFull == 0 || daysToFull >= 29) stringResource(R.string.moon_full_tonight) else pluralStringResource(R.plurals.moon_full_in_days, daysToFull, daysToFull).localized(),
                    color = palette.onBaseMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SettingsButton(palette: WeatherPalette, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    Button(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onClick()
        },
        colors = ButtonDefaults.buttonColors(containerColor = palette.card, contentColor = palette.onBase),
        modifier = modifier.fillMaxWidth(),
    ) {
        Icon(painterResource(R.drawable.rounded_settings_24), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.weather_open_settings))
    }
}

internal fun errorLabel(context: Context, error: WeatherError?): String {
    val base = context.getString(
        when (error) {
            WeatherError.MissingApiKey -> R.string.weather_error_missing_key
            WeatherError.InvalidApiKey -> R.string.weather_error_invalid_key
            WeatherError.LocationPermission -> R.string.weather_error_location_permission
            WeatherError.NoLocation -> R.string.weather_error_no_location
            WeatherError.Network -> R.string.weather_error_network
            WeatherError.RateLimited -> R.string.weather_error_rate_limited
            is WeatherError.Unknown, null -> R.string.weather_error_unknown
        },
    )
    val detail = (error as? WeatherError.Unknown)?.message?.takeIf { it.isNotBlank() }
    return if (detail != null) "$base: ${localizedWeatherErrorDetail(context, detail)}" else base
}

internal fun compass(degrees: Double, context: Context? = null): String {
    val points = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = (((degrees % 360 + 360) % 360) / 45.0).roundToInt() % 8
    val resources = listOf(R.string.compass_n, R.string.compass_ne, R.string.compass_e, R.string.compass_se, R.string.compass_s, R.string.compass_sw, R.string.compass_w, R.string.compass_nw)
    return context?.getString(resources[index]) ?: points[index]
}

private const val DAY_MS = 24 * 60 * 60_000L

private fun hourCardLabel(context: Context, millis: Long, now: Long = System.currentTimeMillis()): String =
    if (millis - now < DAY_MS) formatHour(context, millis) else "${dayName(millis)} ${formatHour(context, millis)}"

internal fun dayName(millis: Long): String = WeatherTime.formatter("EEE").format(Date(millis))

internal fun formatTime(context: Context, millis: Long): String {
    return WeatherTime.formatter(WeatherTime.timePattern(context)).format(Date(millis))
}

internal fun formatHour(context: Context, millis: Long, zone: ZoneId = WeatherTime.zone): String {
    return WeatherTime.formatter(WeatherTime.hourPattern(context), zone).format(Date(millis)).lowercase(Locale.getDefault())
}

@Composable
internal fun RefreshIcon(refreshing: Boolean, tint: Color) {
    if (refreshing) {
        val angle by rememberInfiniteTransition(label = "refreshSpin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "refreshAngle",
        )
        Icon(painterResource(R.drawable.rounded_refresh_24), null, tint = tint, modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = angle })
    } else {
        Icon(painterResource(R.drawable.rounded_refresh_24), stringResource(R.string.weather_refresh), tint = tint, modifier = Modifier.size(24.dp))
    }
}

private tailrec fun Context.findWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findWindow()
    else -> null
}

private const val AMBIENT_RANGE_DP = 260
private const val AMBIENT_SETTLE_VELOCITY = 1200f

internal fun ambientAvailable(rootPx: Int, clockPx: Int, forecastPx: Int, gapPx: Int = 0): Int =
    if (rootPx <= 0 || clockPx <= 0) 0 else (rootPx - 2 * maxOf(clockPx, if (forecastPx > 0) forecastPx + gapPx else 0)).coerceAtLeast(1)

internal fun ambientForecastFits(rootPx: Int, clockPx: Int, forecastPx: Int): Boolean =
    rootPx <= 0 || ambientAvailable(rootPx, clockPx, forecastPx) >= rootPx / 3

internal fun ambientFit(contentPx: Int, fullPx: Int, availablePx: Int): Float {
    val limit = if (availablePx > 0) minOf(availablePx, fullPx) else fullPx
    return if (contentPx > limit) limit.toFloat() / contentPx else 1f
}

// topBlank is the empty share at the top of the content, which is left out so that the visible part is what gets centred.
internal fun Modifier.ambientCenter(fractionOf: () -> Float, fullHeightPx: Int, topBlank: Float = 0f, availablePx: () -> Int = { 0 }): Modifier = layout { measurable, constraints ->
    val fraction = fractionOf()
    // Measured without a height limit, as large digits report a cut-off height otherwise and end up too big and off centre.
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val full = if (fullHeightPx > 0) fullHeightPx else placeable.height
    val height = lerp(placeable.height.toFloat(), full.toFloat(), fraction).roundToInt()
    val blank = placeable.height * topBlank
    val fit = ambientFit((placeable.height - blank).roundToInt(), full, availablePx())
    val scale = lerp(1f, fit, fraction)
    layout(placeable.width, height) {
        placeable.placeRelativeWithLayer(0, ((height - placeable.height - blank * fit) / 2f * fraction).roundToInt()) {
            scaleX = scale
            scaleY = scale
        }
    }
}

private suspend fun settleAmbient(state: MutableFloatState, target: Float, instant: Boolean) {
    if (instant) {
        state.floatValue = target
        return
    }
    animate(state.floatValue, target, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { value, _ ->
        state.floatValue = value
    }
}

@Composable
internal fun AmbientClock(
    ambient: () -> Float,
    palette: WeatherPalette,
    modifier: Modifier,
    timeMillis: Long? = null,
    showReturn: Boolean = false,
    atNow: Boolean = true,
    onReturn: () -> Unit = {},
) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L)
        }
    }
    val is24Hour = DateFormat.is24HourFormat(context)
    val pattern = if (is24Hour) "HH:mm" else "h:mm"
    val shown = timeMillis ?: now
    val text = remember(shown, pattern, WeatherTime.zone) { WeatherTime.formatter(pattern).format(Date(shown)) }
    var previous by remember { mutableLongStateOf(shown) }
    val forward = shown >= previous
    SideEffect { previous = shown }
    val meridiem = remember(shown, WeatherTime.zone, is24Hour) { if (is24Hour) null else WeatherTime.formatter("a").format(Date(shown)) }
    val meridiemLeads = remember(is24Hour) { WeatherTime.meridiemLeads() }
    val clockStyle = TextStyle(fontFamily = temperatureFont(70, 200), fontSize = 40.sp)
    Column(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .padding(top = AMBIENT_EDGE_GAP)
            .graphicsLayer {
                val reveal = ((ambient() - 0.4f) / 0.6f).coerceIn(0f, 1f)
                alpha = reveal
                translationY = (1f - reveal) * 16.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (timeMillis != null) {
            val dayLabel = if (atNow) context.getString(R.string.timeline_now) else timelineDayLabel(context, shown, now)
            CounterText(
                if (meridiem != null && meridiemLeads) "$dayLabel $meridiem" else dayLabel,
                palette.onBaseMuted, MaterialTheme.typography.titleMedium, forward = forward,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
        if (timeMillis != null) {
            Box(Modifier.size(TIMELINE_RETURN_SIZE), contentAlignment = Alignment.Center) {
                val reveal by animateFloatAsState(if (showReturn) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "timelineReturn")
                IconButton(
                    onClick = onReturn,
                    enabled = showReturn,
                    modifier = Modifier.graphicsLayer {
                        alpha = reveal
                        scaleX = 0.6f + 0.4f * reveal
                        scaleY = 0.6f + 0.4f * reveal
                    },
                ) {
                    Icon(painterResource(R.drawable.rounded_history_24), stringResource(R.string.timeline_back_to_now), tint = palette.onBase)
                }
            }
        }
        RollingClock(text, palette.onBase, forward, clockStyle)
        if (timeMillis != null) {
            Box(Modifier.width(TIMELINE_RETURN_SIZE).align(Alignment.Bottom).padding(start = 4.dp, bottom = 8.dp)) {
                if (meridiem != null && !meridiemLeads) {
                    CounterText(meridiem, palette.onBase, TextStyle(fontFamily = temperatureFont(70, 200), fontSize = 16.sp), forward = forward)
                }
            }
        }
        }
    }
}

internal fun timelineDayLabel(context: Context, shown: Long, now: Long): String {
    val zone = WeatherTime.zone
    val days = java.time.temporal.ChronoUnit.DAYS.between(
        java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate(),
        java.time.Instant.ofEpochMilli(shown).atZone(zone).toLocalDate(),
    )
    return when (days) {
        0L -> context.getString(R.string.weather_detail_today)
        1L -> context.getString(R.string.timeline_tomorrow)
        else -> WeatherTime.formatter("EEEE").format(Date(shown))
    }
}

@Composable
internal fun TimelineRain(ambient: () -> Float, chance: Int?, palette: WeatherPalette, modifier: Modifier = Modifier) {
    var last by remember { mutableIntStateOf(chance ?: 0) }
    val shown = chance ?: last
    val forward = shown >= last
    SideEffect { last = shown }
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .padding(bottom = AMBIENT_EDGE_GAP)
            .graphicsLayer {
                val reveal = ((ambient() - 0.4f) / 0.6f).coerceIn(0f, 1f)
                alpha = if (chance == null) 0f else reveal
                translationY = (1f - reveal) * 16.dp.toPx()
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(R.drawable.rounded_rainy_24), null, tint = palette.accent, modifier = Modifier.size(28.dp))
        RollingClock("$shown%".localized(), palette.onBase, forward, MaterialTheme.typography.headlineMedium)
    }
}

@Composable
internal fun providerLabel(providerId: String): String {
    val provider = WeatherProviders.byId(providerId)
    return provider.attributionRes?.let { stringResource(it) } ?: provider.displayName
}
