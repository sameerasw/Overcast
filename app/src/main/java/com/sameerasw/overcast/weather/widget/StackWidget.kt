package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.VerticalScrollMode
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.aqi.AqiProviders
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.SceneType
import kotlinx.coroutines.withTimeoutOrNull

private val COMPACT_SUMMARY_WIDTH = 180.dp
private val COMPACT_SUMMARY_HEIGHT = 110.dp
private val SUMMARY_ART_MIN_WIDTH = 120.dp
private const val AQI_TIMEOUT_MS = 5_000L

internal val STACK_DEFAULT_BACKGROUND = WidgetBackground.AMBIENT

internal fun isCompactSummary(size: DpSize): Boolean = size.width < COMPACT_SUMMARY_WIDTH || size.height < COMPACT_SUMMARY_HEIGHT

private fun summaryData(context: Context, weather: WidgetWeather): CardData = cardData(context, weather).withoutHours()

private fun CardData.withoutHours() = CardData(location, temperature, highLow, condition, icon, hours = emptyList())

class StackWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = widePreview

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, StackWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context, id)
        val location = widgetLocation(context, id)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val chosen = WidgetConfigStore(context).pages(appWidgetId).visible
        val background = WidgetConfigStore(context).background(appWidgetId, STACK_DEFAULT_BACKGROUND)
        val radar = if (StackPage.RADAR in chosen) StackRadar.picture(context, location) else null
        val scene = if (background == WidgetBackground.AMBIENT) WidgetScenes.scene(context, location) else null
        val aqi = if (StackPage.AIR_QUALITY in chosen) stackAqi(context, location) else null
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                StackRoot(location, aqi, radar, scene)
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.PARTLY_CLOUDY, hour = 9.5f, tempC = 26.0)
        val units = sample.weather.units
        val data = CardData(
            location = context.getString(R.string.widget_preview_city),
            temperature = sample.temperature,
            highLow = context.getString(R.string.weather_high_low, sample.temperature(28.0), sample.temperature(19.0)),
            condition = context.getString(R.string.condition_partly_cloudy),
            icon = sample.icon,
            hours = emptyList(),
        )
        val metrics = listOf(
            DetailMetric(sample.style.art(WeatherDetailSlot.WIND), WeatherFormat.wind(14.0, units.wind, context), context.getString(R.string.weather_detail_wind)),
            DetailMetric(sample.style.art(WeatherDetailSlot.RAIN_CHANCE), "10%".localized(), context.getString(R.string.share_rain)),
            DetailMetric(sample.style.art(WeatherDetailSlot.UV), "2".localized(), context.getString(R.string.weather_detail_uv)),
            DetailMetric(sample.style.art(WeatherDetailSlot.VISIBILITY), WeatherFormat.distance(10.0, units.distance, context), context.getString(R.string.weather_detail_visibility)),
        )
        provideContent {
            GlanceTheme {
                WidgetSurface(WidgetBackground.AMBIENT, sample.weather, scene = LocationScene.Generic(SceneType.CITY)) {
                    SummaryDetails(data, metrics, WidgetBackground.AMBIENT, widgetPadding(WidgetBackground.AMBIENT))
                    PreviewDots(StackPages.DEFAULT.visible.size)
                }
            }
        }
    }
}

class StackWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = StackWidget()
}

private suspend fun stackAqi(context: Context, location: WidgetLocation): AqiData? {
    if (AqiProviders.resolve(SettingsRepository(context).getAqiProvider()) == AqiProviders.OFF_ID) return null
    return withTimeoutOrNull(AQI_TIMEOUT_MS) { loadAqi(context, location) }
}

@Composable
private fun StackRoot(loadedFor: WidgetLocation, loaded: AqiData?, loadedRadar: RadarPicture?, loadedScene: LocationScene?) {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather = rememberWidgetWeather()
    val revision by WidgetHub.revision.collectAsState()
    val appWidgetId = remember(glanceId) { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }
    val mode = remember(revision) { WidgetConfigStore(context).background(appWidgetId, STACK_DEFAULT_BACKGROUND) }
    val spacing = remember(revision, mode) { resolveSpacing(context, appWidgetId, mode) }
    val chosen = remember(revision) { WidgetConfigStore(context).pages(appWidgetId).visible }
    val location = remember(revision) { widgetLocation(context, glanceId) }
    val showsAir = StackPage.AIR_QUALITY in chosen
    val aqi by produceState(loaded, location, showsAir, weather?.snapshot?.updatedAt) {
        value = when {
            !showsAir -> null
            location == loadedFor && loaded != null -> loaded
            else -> stackAqi(context, location)
        }
    }
    val showsRadar = StackPage.RADAR in chosen
    val radar by produceState(loadedRadar, location, showsRadar, revision) {
        value = if (showsRadar) StackRadar.picture(context, location) else null
    }
    val scene by produceState(loadedScene, location, mode, revision) {
        value = if (mode == WidgetBackground.AMBIENT) WidgetScenes.scene(context, location) else null
    }
    val current = weather ?: return
    val pages = remember(current, chosen, aqi, radar) { stackPages(current, chosen, aqi, radar) }
    val size = LocalSize.current
    val snaps = Build.VERSION.SDK_INT >= 37 && pages.size > 1 && mode != WidgetBackground.BLUR
    val scale = if (snaps) {
        1f
    } else {
        val metrics = context.resources.displayMetrics
        pageBitmapScale(metrics.widthPixels.toFloat() * metrics.heightPixels, size.width.value * size.height.value * metrics.density * metrics.density, pages.size)
    }
    CompositionLocalProvider(LocalSnapScroll provides snaps, LocalPageScale provides scale) {
        WidgetSurface(mode, current, opensApp = false, scene = scene) {
            if (pages.size == 1) {
                StackPageContent(pages.single(), current, aqi, radar, mode, spacing)
            } else {
                val scrollMode = if (Build.VERSION.SDK_INT >= 37 && snaps) {
                    VerticalScrollMode.SnapScrollMatchHeight(size.height)
                } else {
                    VerticalScrollMode.Normal
                }
                LazyColumn(modifier = GlanceModifier.fillMaxSize(), verticalScrollMode = scrollMode) {
                    items(pages, itemId = { it.ordinal.toLong() }) { page -> StackPageContent(page, current, aqi, radar, mode, spacing) }
                }
            }
        }
    }
}

@Composable
private fun StackPageContent(
    page: StackPage,
    weather: WidgetWeather,
    aqi: AqiData?,
    radar: RadarPicture?,
    mode: WidgetBackground,
    spacing: Dp,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(LocalSize.current.height)
            .clickable(actionStartActivity(openAppIntent(LocalContext.current, weather.location))),
    ) {
        when (page) {
            StackPage.SUMMARY -> SummaryPage(weather, mode, spacing)
            StackPage.HOURLY -> HourlyPage(weather, mode, spacing)
            StackPage.DAILY -> DailyPage(weather, mode, spacing)
            StackPage.BRIEF -> BriefPage(weather, mode, spacing)
            StackPage.TREND -> TrendPage(weather, mode, spacing)
            StackPage.TILES -> TilesPage(weather, mode, spacing)
            StackPage.AIR_QUALITY -> aqi?.let { AirQualityPage(it, mode, spacing) }
            StackPage.ACTIVITIES -> ActivitiesPage(weather, mode, spacing)
            StackPage.ASTRO -> AstroPage(weather, mode, spacing)
            StackPage.RADAR -> radar?.let { RadarPage(it, weather, spacing) }
        }
    }
}

@Composable
private fun PreviewDots(count: Int) {
    val height = LocalSize.current.height
    val density = LocalContext.current.resources.displayMetrics.density
    val dots = remember(count, density) { pageDots(count, density) }
    Box(modifier = GlanceModifier.fillMaxWidth().height(height).padding(end = 3.dp), contentAlignment = Alignment.CenterEnd) {
        BitmapImage(dots, null, null, density)
    }
}

@Composable
private fun SummaryPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    if (isCompactSummary(LocalSize.current)) {
        val data = remember(weather) { weatherWidgetData(context, weather, WidgetForecast.OFF) }
        WeatherBody(data.temperature, data.subtitle, data.icon, mode, spacing, description = data.description)
        return
    }
    val demo = DemoMode.enabled
    val data = remember(weather, demo) { summaryData(context, weather) }
    val metrics = remember(weather) { detailMetrics(context, weather) }
    SummaryDetails(data, metrics, mode, spacing)
}

@Composable
private fun SummaryDetails(data: CardData, metrics: List<DetailMetric>, mode: WidgetBackground, spacing: Dp) {
    DetailsBody(data, metrics, mode, spacing, showCondition = true, artMinWidth = SUMMARY_ART_MIN_WIDTH)
}

@Composable
private fun HourlyPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val items = remember(weather) { hourlyItems(context, weather) }
    ForecastBody(items, context.getString(R.string.widget_weather_empty), mode, spacing)
}
