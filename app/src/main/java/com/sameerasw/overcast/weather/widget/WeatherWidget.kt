package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.ui.theme.SystemFontState
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LocalAppWidgetOptions
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WeatherWidget : GlanceAppWidget() {
    // Exact gives us the real size on every resize, so the temperature is redrawn to fit rather than picked from presets.
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = SizeMode.Responsive(
        squarePreview.sizes + setOf(DpSize(160.dp, 70.dp), DpSize(320.dp, 140.dp)),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, WeatherWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context, id)
        if (AnimatedWeatherWidget.publish(context, id)) return
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                WeatherWidgetRoot()
            }
        }
    }

    // Android 15+ asks for this when it shows the widget picker; it follows the chosen icon style.
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.PARTLY_CLOUDY, hour = 7.1f)
        provideContent {
            GlanceTheme {
                WeatherWidgetContent(
                    temperature = sample.temperature,
                    subtitle = context.getString(R.string.condition_partly_cloudy),
                    icon = sample.icon,
                    mode = WidgetBackground.AMBIENT,
                    weather = sample.weather,
                )
            }
        }
    }
}

class WeatherWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

internal class WeatherWidgetData(
    val temperature: String,
    val subtitle: String,
    val icon: WeatherIconArt,
    val forecast: List<ForecastItem>,
    val description: String,
)

internal fun weatherWidgetData(context: Context, weather: WidgetWeather, forecast: WidgetForecast): WeatherWidgetData {
    val snapshot = weather.snapshot
    val condition = snapshot?.let { localizedConditionText(context, it) } ?: context.getString(R.string.widget_weather_empty)
    return WeatherWidgetData(
        temperature = snapshot?.let { WeatherFormat.temperature(it.tempC, weather.units.temperature) } ?: "--°",
        subtitle = weather.ownPlace ?: condition,
        icon = snapshot?.let { weather.style.art(it.condition, it.isDay) } ?: weather.style.art(WeatherIconSlot.CLOUDY),
        forecast = when (forecast) {
            WidgetForecast.HOURLY -> hourlyItems(context, weather)
            WidgetForecast.DAILY -> dailyItems(context, weather)
            WidgetForecast.OFF -> emptyList()
        },
        description = listOfNotNull(weather.ownPlace, condition).joinToString(", "),
    )
}

@Composable
private fun WeatherWidgetRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather = rememberWidgetWeather()
    val revision by WidgetHub.revision.collectAsState()
    val mode = remember(revision) { WidgetConfigStore(context).background(GlanceAppWidgetManager(context).getAppWidgetId(glanceId)) }
    val forecast = remember(revision) { WidgetConfigStore(context).forecast(GlanceAppWidgetManager(context).getAppWidgetId(glanceId)) }
    val spacing = remember(revision, mode) { resolveSpacing(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId), mode) }
    val current = weather ?: return
    val data = remember(current, forecast) { weatherWidgetData(context, current, forecast) }
    WeatherWidgetContent(data.temperature, data.subtitle, data.icon, mode, current, data.forecast, spacing, data.description)
}

@Composable
private fun WeatherWidgetContent(
    temperature: String,
    subtitle: String,
    icon: WeatherIconArt,
    mode: WidgetBackground,
    weather: WidgetWeather?,
    forecastItems: List<ForecastItem> = emptyList(),
    spacing: Dp = widgetPadding(mode),
    description: String = subtitle,
) {
    WidgetSurface(mode, weather) { WeatherBody(temperature, subtitle, icon, mode, spacing, forecastItems, description) }
}

@Composable
internal fun WeatherBody(
    temperature: String,
    subtitle: String,
    icon: WeatherIconArt,
    mode: WidgetBackground,
    spacing: Dp,
    forecastItems: List<ForecastItem> = emptyList(),
    description: String = subtitle,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val resources = context.resources
    val density = resources.displayMetrics.density
    val textColor = widgetTextColor(mode)
    val textArgb = WIDGET_TEXT_ARGB
    
    val shadow = mode == WidgetBackground.NONE
    val padding = size.fitSpacing(spacing)
    
    val sectionGap = padding * 0.5f
    // The forecast row only appears once the widget is tall enough to hold it alongside the temperature.
    val showForecast = forecastItems.isNotEmpty() && size.height - padding * 2 - sectionGap >= 88.dp
    val forecastHeight = if (showForecast) (size.height * 0.36f).coerceIn(56.dp, 120.dp) else 0.dp
    val forecastGap = if (showForecast) sectionGap else 0.dp
    val topHeight = size.height - padding * 2 - forecastHeight - forecastGap
    val innerWidth = size.width - padding * 2
    val inline = useInlineWeather(innerWidth, topHeight)
    val textScale = size.textScale(DpSize(220.dp, 180.dp))
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(padding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (inline) {
            InlineWeather(temperature, subtitle, description, icon, mode, innerWidth, topHeight, textScale)
        } else {
            val showSubtitle = topHeight >= 72.dp
            val subtitleHeight = if (showSubtitle) (topHeight * 0.2f).coerceIn(24.dp, 34.dp) * textScale else 0.dp
            val subtitleGap = if (showSubtitle) sectionGap else 0.dp
            val iconSize = subtitleHeight * 0.7f
            val tempWidth = ((size.width - padding * 2).value * density).toInt().coerceAtLeast(1)
            val tempHeight = ((topHeight - subtitleHeight - subtitleGap).value * density).toInt().coerceAtLeast(1)
            val bitmap = remember(temperature, tempWidth, tempHeight, textArgb, shadow, SystemFontState.enabled) {
                WidgetTemperatureRenderer.render(context, temperature, tempWidth, tempHeight, textArgb, shadow = shadow)
            }
            val subtitleSp = (subtitleHeight.value * 0.5f).coerceIn(10f, 15f)
            val subtitleMaxWidth = ((size.width - padding * 2 - iconSize - 6.dp).value * density).toInt()
            val subtitleBitmap = remember(subtitle, subtitleSp, subtitleMaxWidth, textArgb, shadow, SystemFontState.enabled) {
                WidgetTemperatureRenderer.renderText(
                    context, subtitle, subtitleSp * density * context.widgetFontScale, subtitleMaxWidth, textArgb, shadow = shadow,
                )
            }
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = temperature,
                contentScale = ContentScale.Fit,
                colorFilter = widgetTextTint(mode),
                modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(horizontal = innerWidth * 0.05f, vertical = topHeight * 0.04f),
            )
            if (showSubtitle) {
                Spacer(GlanceModifier.height(subtitleGap))
                Row(
                    modifier = GlanceModifier.fillMaxWidth().height(subtitleHeight),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = icon.imageProvider(iconSize),
                        contentDescription = null,
                        colorFilter = if (icon.tintable) ColorFilter.tint(textColor) else null,
                        modifier = GlanceModifier.size(iconSize),
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Image(
                        provider = ImageProvider(subtitleBitmap),
                        contentDescription = description,
                        colorFilter = widgetTextTint(mode),
                    )
                }
            }
        }
        if (showForecast) {
            Spacer(GlanceModifier.height(forecastGap))
            ForecastRow(
                items = forecastItems,
                mode = mode,
                width = size.width - padding * 2,
                height = forecastHeight,
                gap = padding * 0.35f,
                modifier = GlanceModifier.fillMaxWidth().height(forecastHeight),
            )
        }
    }
}

// Use the space left above the optional forecast, which can itself be a short strip.
internal fun useInlineWeather(width: Dp, height: Dp): Boolean =
    width >= 112.dp && (height < 72.dp || width >= height * 1.9f)

@Composable
private fun InlineWeather(
    temperature: String,
    subtitle: String,
    description: String,
    icon: WeatherIconArt,
    mode: WidgetBackground,
    width: Dp,
    height: Dp,
    textScale: Float,
) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val density = metrics.density
    val fontScale = context.widgetFontScale
    val shadow = mode == WidgetBackground.NONE
    val gap = (width * 0.055f).coerceIn(8.dp, 22.dp)
    val iconSize = if (width >= 190.dp) (height * 0.4f).coerceIn(18.dp, 40.dp) * textScale else 0.dp
    val tempWidth = width * 0.36f * textScale
    val tempHeight = minOf(height * 0.86f, width * 0.26f) * textScale
    val digits = remember(temperature, tempWidth, tempHeight, density, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.render(
            context, temperature, (tempWidth.value * density).toInt(),
            (tempHeight.value * density).toInt(), WIDGET_TEXT_ARGB, shadow = shadow,
        )
    }
    val digitsWidth = (digits.width / density).dp
    val iconGap = if (iconSize > 0.dp) 8.dp else 0.dp
    val textWidth = width - digitsWidth - gap - iconSize - iconGap - 2.dp
    val textSize = minOf((width.value * 0.085f).coerceIn(12f, 22f) * textScale * fontScale, height.value * 0.45f)
    val label = remember(subtitle, textSize, textWidth, density, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.renderText(
            context, subtitle, textSize * density, (textWidth.value * density).toInt().coerceAtLeast(1),
            WIDGET_TEXT_ARGB, shadow = shadow,
        )
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(height),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(digits),
            contentDescription = temperature,
            colorFilter = widgetTextTint(mode),
            modifier = GlanceModifier.size(digitsWidth, (digits.height / density).dp),
        )
        Spacer(GlanceModifier.width(gap))
        if (iconSize > 0.dp) {
            Image(
                provider = icon.imageProvider(iconSize),
                contentDescription = null,
                colorFilter = if (icon.tintable) ColorFilter.tint(widgetTextColor(mode)) else null,
                modifier = GlanceModifier.size(iconSize),
            )
            Spacer(GlanceModifier.width(iconGap))
        }
        Image(
            provider = ImageProvider(label),
            contentDescription = description,
            colorFilter = widgetTextTint(mode),
            modifier = GlanceModifier.size(minOf(textWidth, (label.width / density).dp), (label.height / density).dp),
        )
    }
}

abstract class WeatherWidgetProvider : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRedraw.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRedraw.cancelIfUnused(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        WeatherWidgetUpdater.watchResize(context, appWidgetId, newOptions)
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = WidgetConfigStore(context)
        appWidgetIds.forEach { store.remove(it) }
    }
}

object WeatherWidgetUpdater {
    // Glance copies a mutable RemoteViews tree while composing. Keep those operations serial.
    private val compositionDispatcher = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Cheap to call from anywhere; does nothing when no widget is placed.
    fun updateAll(context: Context) {
        val app = context.applicationContext
        scope.launch { redrawAll(app) }
    }

    internal fun refreshPlacesLater(context: Context, maxAgeMs: Long) {
        val app = context.applicationContext
        scope.launch { refreshPlaces(app, maxAgeMs) }
    }

    internal suspend fun refreshPlaces(app: Context, maxAgeMs: Long, only: WidgetLocation? = null) {
        if (WidgetPlaces.refresh(app, maxAgeMs, only)) redrawAll(app)
    }

    internal fun openInApp(context: Context, key: String) {
        val app = context.applicationContext
        scope.launch { WidgetPlaces.openInApp(app, key) }
    }

    internal fun placedLocations(context: Context): List<WidgetLocation> {
        val manager = AppWidgetManager.getInstance(context) ?: return emptyList()
        val store = WidgetConfigStore(context)
        return hosts.flatMap { (receiver, _) -> manager.getAppWidgetIds(ComponentName(context, receiver)).map(store::location) }.distinctBy { it.key }
    }

    internal fun sceneLocations(context: Context): Set<String> {
        val manager = AppWidgetManager.getInstance(context) ?: return emptySet()
        val store = WidgetConfigStore(context)
        return hosts.flatMap { (receiver, _) ->
            val default = defaultWidgetBackground(receiver.name)
            manager.getAppWidgetIds(ComponentName(context, receiver))
                .filter { store.background(it, default) == WidgetBackground.AMBIENT && store.showsScene(it) }
        }.map { store.location(it).key }.toSet()
    }

    internal suspend fun redrawAll(app: Context) {
        runCatching { WidgetHub.refresh(app) }
        runCatching { updateHosted(app) }
    }

    internal fun hasWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return hosts.any { (receiver, _) -> manager.getAppWidgetIds(ComponentName(context, receiver)).isNotEmpty() }
    }

    private val hosts = listOf(
        WeatherWidgetReceiver::class.java to WeatherWidget(),
        HourlyWidgetReceiver::class.java to HourlyWidget(),
        DailyWidgetReceiver::class.java to DailyWidget(),
        CardWidgetReceiver::class.java to CardWidget(),
        DetailsWidgetReceiver::class.java to DetailsWidget(),
        StackWidgetReceiver::class.java to StackWidget(),
        PillWidgetReceiver::class.java to PillWidget(),
        NowcastWidgetReceiver::class.java to NowcastWidget(),
        AqiWidgetReceiver::class.java to AqiWidget(),
    )

    @Suppress("DEPRECATION")
    private fun Bundle.widgetBounds() = listOf(
        getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
        getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
        getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
        getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
    ) to if (Build.VERSION.SDK_INT >= 31) {
        getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
    } else null

    private val resizing = ConcurrentHashMap<Int, Bundle>()

    // A live Glance session normally recomposes within a frame. WorkManager can stop
    // that session mid-drag, leaving later resize events queued until a retry.
    internal fun watchResize(context: Context, id: Int, options: Bundle) {
        val app = context.applicationContext
        resizing[id] = options
        scope.launch {
            delay(64)
            if (resizing.remove(id, options)) requestRender(app, id)
        }
    }

    @Composable
    internal fun ConfirmResize() {
        val context = LocalContext.current
        val glanceId = LocalGlanceId.current
        val options = LocalAppWidgetOptions.current
        val weather by WidgetHub.weather.collectAsState()
        val revision by WidgetHub.revision.collectAsState()
        LaunchedEffect(weather, revision) {
            val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
            if (AnimatedWeatherWidget.isEnabled(context, id)) {
                delay(500)
                AnimatedWeatherWidget.publish(context.applicationContext, id)
            }
        }
        SideEffect {
            if (resizing.isNotEmpty()) {
                val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
                val expected = resizing[id]
                if (expected != null && expected.widgetBounds() == options.widgetBounds()) {
                    resizing.remove(id, expected)
                }
            }
        }
    }

    // Only one unmanaged Glance composition can own an ID. During a drag, fold
    // intermediate requests into one more pass using the latest launcher bounds.
    private val rendering = mutableSetOf<Int>()
    private val pending = mutableSetOf<Int>()

    fun applyConfiguration(context: Context, appWidgetId: Int) {
        val app = context.applicationContext
        scope.launch {
            val location = WidgetConfigStore(app).location(appWidgetId)
            runCatching { WidgetHub.refresh(app, location) }
            requestRender(app, appWidgetId)
            refreshPlaces(app, NEW_PLACE_MAX_AGE_MS, location)
        }
    }

    private const val NEW_PLACE_MAX_AGE_MS = 15 * 60_000L

    private fun requestRender(context: Context, appWidgetId: Int) {
        val app = context.applicationContext
        synchronized(rendering) {
            if (!rendering.add(appWidgetId)) {
                pending.add(appWidgetId)
                return
            }
        }
        scope.launch {
            try {
                publishSnapshot(app, appWidgetId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("WeatherWidgetUpdater", "Falling back to scheduled widget update", e)
                updateAll(app)
            } finally {
                synchronized(rendering) {
                    rendering.remove(appWidgetId)
                    if (pending.remove(appWidgetId)) requestRender(app, appWidgetId)
                }
            }
        }
    }

    private suspend fun publishSnapshot(app: Context, appWidgetId: Int) {
        if (AnimatedWeatherWidget.publish(app, appWidgetId)) return
        val manager = AppWidgetManager.getInstance(app)
        val provider = manager.getAppWidgetInfo(appWidgetId)?.provider ?: return
        val widget = hosts.firstOrNull { ComponentName(app, it.first) == provider }?.second ?: return
        val id = GlanceAppWidgetManager(app).getGlanceIdBy(appWidgetId)
        val options = manager.getAppWidgetOptions(appWidgetId)
        val views = withContext(compositionDispatcher) { widget.compose(app, id, options) }
        if (manager.getAppWidgetInfo(appWidgetId)?.provider != provider) return
        if (options.widgetBounds() != manager.getAppWidgetOptions(appWidgetId).widgetBounds()) {
            requestRender(app, appWidgetId)
            return
        }
        manager.updateAppWidget(appWidgetId, views)
    }

    private suspend fun updateHosted(app: Context) {
        val appWidgets = AppWidgetManager.getInstance(app)
        val glance = GlanceAppWidgetManager(app)
        hosts.forEach { (receiver, widget) ->
            appWidgets.getAppWidgetIds(ComponentName(app, receiver)).forEach { appWidgetId ->
                runCatching {
                    if (!AnimatedWeatherWidget.publish(app, appWidgetId)) widget.update(app, glance.getGlanceIdBy(appWidgetId))
                }
            }
        }
    }

    // Generated previews only exist on Android 15+, and the system rate-limits how often they can be set.
    fun refreshPreview(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val app = context.applicationContext
        scope.launch {
            val manager = GlanceAppWidgetManager(app)
            runCatching { manager.setWidgetPreviews(WeatherWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(HourlyWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(DailyWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(CardWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(DetailsWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(StackWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(PillWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(NowcastWidgetReceiver::class) }
            runCatching { manager.setWidgetPreviews(AqiWidgetReceiver::class) }
        }
    }
}
