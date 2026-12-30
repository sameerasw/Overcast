package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.VerticalScrollMode
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import kotlin.math.roundToInt

internal const val MAX_WIDGET_PLACES = 10

// The sky stops growing at 600 px and text at about the same, so larger pages don't cost more than this.
private const val MAX_PAGE_PIXELS = 700_000f
private val NAME_HEIGHT = 30.dp
private val NAME_MIN_HEIGHT = 84.dp

// Set inside a page of a widget that shows several places.
internal val LocalPaged = staticCompositionLocalOf { false }

private val LocalPlaceName = staticCompositionLocalOf<String?> { null }

// Named pages get the place above their content, for widgets that don't already show it.
@Composable
internal fun WidgetPages(mode: WidgetBackground, named: Boolean = false, page: @Composable (WidgetWeather) -> Unit) {
    val weathers = rememberWidgetWeathers()
    if (weathers.isEmpty()) return
    if (weathers.size == 1) {
        page(weathers.single())
        return
    }
    val context = LocalContext.current
    val size = LocalSize.current
    val snaps = Build.VERSION.SDK_INT >= 37 && mode != WidgetBackground.BLUR
    val metrics = context.resources.displayMetrics
    val pagePixels = (size.width.value * size.height.value * metrics.density * metrics.density).coerceAtMost(MAX_PAGE_PIXELS)
    remember(snaps) { snaps && LiveClock.isReady }
    val scale = if (snaps) {
        snapBitmapScale(pagePixels, weathers.size)
    } else {
        pageBitmapScale(metrics.widthPixels.toFloat() * metrics.heightPixels, pagePixels, weathers.size)
    }
    val scrollMode = if (Build.VERSION.SDK_INT >= 37 && snaps) VerticalScrollMode.SnapScrollMatchHeight(size.height) else VerticalScrollMode.Normal
    val pageContext = remember(context, scale) { context.withDensityScale(scale) }
    CompositionLocalProvider(LocalSnapScroll provides snaps) {
        PagesFrame(mode) {
            LazyColumn(modifier = GlanceModifier.fillMaxSize(), verticalScrollMode = scrollMode) {
                itemsIndexed(weathers, itemId = { index, _ -> index.toLong() }) { _, weather ->
                    key(scale) {
                        CompositionLocalProvider(
                            LocalPaged provides true,
                            LocalContext provides pageContext,
                            LocalPlaceName provides weather.ownPlace.takeIf { named },
                        ) {
                            Box(modifier = GlanceModifier.fillMaxWidth().height(size.height)) { page(weather) }
                        }
                    }
                }
            }
        }
    }
}

// Each place brings its own sky, but they all share one Material or blurred plate.
@Composable
private fun PagesFrame(mode: WidgetBackground, content: @Composable () -> Unit) {
    when (mode) {
        WidgetBackground.MATERIAL, WidgetBackground.BLUR -> WidgetSurface(mode, null, opensApp = false, content = content)
        WidgetBackground.AMBIENT -> Box(modifier = GlanceModifier.fillMaxSize().cornerRadius(WIDGET_CORNER)) { content() }
        WidgetBackground.NONE -> Box(modifier = GlanceModifier.fillMaxSize()) { content() }
    }
}

@Composable
internal fun NamedContent(mode: WidgetBackground, content: @Composable () -> Unit) {
    val name = LocalPlaceName.current
    val size = LocalSize.current
    if (name.isNullOrEmpty() || size.height < NAME_MIN_HEIGHT) {
        content()
        return
    }
    val below = DpSize(size.width, size.height - NAME_HEIGHT)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Box(modifier = GlanceModifier.fillMaxWidth().height(NAME_HEIGHT).padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
            PageText(name, 13f, size.width - 40.dp, mode)
        }
        CompositionLocalProvider(LocalSize provides below) {
            Box(modifier = GlanceModifier.fillMaxWidth().height(below.height)) { content() }
        }
    }
}

@Composable
private fun rememberWidgetWeathers(): List<WidgetWeather> {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather by WidgetHub.weather.collectAsState()
    val revision by WidgetHub.revision.collectAsState()
    return remember(weather, revision) {
        val store = WidgetConfigStore(context)
        val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        val locations = store.locations(id)
        val showsScene = showsScene(context, id)
        locations.mapNotNull { weather[it.key] }
            .map { if (showsScene) it else it.withScene(null) }
            .map { if (locations.size > 1) it.withPlaceName() else it }
    }
}

// Widgets draw their text at the context's density, so this makes the pictures smaller without changing the layout.
private fun Context.withDensityScale(scale: Float): Context {
    if (scale >= 1f) return this
    val current = resources.configuration
    return createConfigurationContext(Configuration(current).apply { densityDpi = (current.densityDpi * scale).roundToInt() })
}
