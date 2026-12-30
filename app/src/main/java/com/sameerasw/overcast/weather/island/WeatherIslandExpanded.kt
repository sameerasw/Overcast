package com.sameerasw.overcast.weather.island

import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherTime
import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.sameerasw.overcast.ui.features.weather.WeatherPalette
import com.sameerasw.overcast.ui.features.weather.drawSkyBody
import com.sameerasw.overcast.ui.features.weather.rememberLocationScene
import com.sameerasw.overcast.ui.features.weather.rememberScenePainter
import com.sameerasw.overcast.ui.features.weather.rememberMinuteClock
import com.sameerasw.overcast.ui.features.weather.rememberSceneOverlay
import com.sameerasw.overcast.ui.features.weather.sceneOverlay
import com.sameerasw.overcast.ui.features.weather.sceneTint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sameerasw.island.sdk.HostInfo
import com.sameerasw.island.sdk.compose.islandSnapshot
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.theme.AppFontFamily
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.effects.DeviceWeatherHaptics
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.WeatherEffects
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherError
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.ui.features.weather.RollingClock
import com.sameerasw.overcast.ui.features.weather.providerLabel
import com.sameerasw.overcast.ui.features.weather.skySunAnchor
import com.sameerasw.overcast.weather.alerts.AlertTiming
import com.sameerasw.overcast.weather.scene.LocationScene
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val body get() = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, fontFamily = AppFontFamily)
private val title get() = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppFontFamily)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WeatherIslandExpanded(
    host: HostInfo?,
    onOpenApp: () -> Unit,
    onKeepAlive: () -> Unit,
    onRefresh: () -> Unit,
    onHeight: (Int) -> Unit,
    onSnapshot: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val state by WeatherRepository.state.collectAsState()
    val weather by WeatherIslandState.weather.collectAsState()
    val snapshot = weather?.snapshot ?: state.snapshot
    val density = LocalDensity.current
    val units = weather?.units ?: remember(snapshot) { WeatherUnits.from(settings) }
    val iconStyle = weather?.style ?: remember(snapshot) { WeatherIconPacks.resolve(context, settings.getWeatherIconStyle()) }
    val effectSpec = weather?.effectSpec?.takeIf { host?.powerSave != true } ?: WeatherEffectSpec.None
    val haptics = remember(context) { DeviceWeatherHaptics(context).takeIf { settings.isWeatherHapticsEnabled() } }
    val clearTop = with(density) { (host?.cameraClearancePx ?: 0).toDp() }
    val compactHeight = with(density) { (host?.compactHeightPx ?: 0).toDp() }
    val outset = with(density) { (host?.outsetPx ?: 0).toDp() }
    val sidePadding = with(density) { (host?.expandedPaddingPx ?: 0).toDp() } + outset + 8.dp

    val corner = with(density) { (host?.cornerPx ?: 0).toDp() }
    val clock by rememberMinuteClock()
    val timeOverride = weather?.timeOverride
    val now = weather?.now?.takeIf { timeOverride != null } ?: clock
    val scene = rememberLocationScene(snapshot)
    val alert = snapshot?.let { WeatherIslandPayload.severeAlert(it) }
    var openTop by remember { mutableFloatStateOf(0f) }
    var openBottom by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Top, unbounded = true)
            .onSizeChanged { onHeight(it.height) }
            .islandSnapshot(onSnapshot = onSnapshot)
            .clip(RoundedCornerShape(corner))
            .background(Color.Black)
            .clickable(onClick = onOpenApp),
    ) {
        snapshot?.let { IslandSky(it, scene, now, timeOverride, clearTop, { openTop }, { openBottom }, Modifier.matchParentSize()) }
        WeatherEffects(
            spec = effectSpec,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Gone by the lower edge of the hourly strip, which keeps the last row clear.
                    if (openBottom > 0f) {
                        val fade = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = openBottom, endY = openBottom + EFFECTS_FADE.toPx())
                        drawRect(fade, blendMode = BlendMode.DstIn)
                    }
                },
            // Starts under the summary and the alert, so nothing falls across them.
            clearTop = maxOf(clearTop, with(density) { openTop.toDp() }),
            haptics = haptics,
            sunAnchor = {
                snapshot?.takeIf { scene != null }?.let {
                    skySunAnchor(it, now, Size(size.width, (openBottom - openTop).coerceAtLeast(0f)), offsetY = openTop)
                }
            },
        )
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height((clearTop - compactHeight).coerceAtLeast(0.dp)))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(compactHeight)
                    .padding(horizontal = sidePadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                snapshot?.let {
                    WeatherIcon(it.condition, it.isDay, MaterialTheme.colorScheme.primary, Modifier.size(22.dp), iconStyle)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = snapshot?.locationName?.let { DemoMode.name(it) } ?: stringResource(R.string.app_name),
                    style = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                snapshot?.let { RollingClock(WeatherFormat.temperature(it.tempC, units.temperature), Color.Unspecified, null, title.copy(fontSize = 22.sp)) }
            }
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = sidePadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (snapshot == null) {
                    if (state.loading) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { LoadingIndicator() }
                    } else {
                        Text(errorText(state.error), style = body)
                    }
                } else {
                    Summary(snapshot, units)
                    alert?.let { AlertChip(it, now) }
                    if (scene != null) {
                        Spacer(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(SCENE_ROOM)
                                .onPlaced {
                                    openTop = it.positionInRoot().y
                                    openBottom = openTop + it.size.height
                                },
                        )
                    }
                    HourlyStrip(snapshot, units, iconStyle)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DetailChip(R.drawable.rounded_water_drop_24, snapshot.humidity?.let { "$it%".localized() } ?: "–", Modifier.weight(1f))
                        DetailChip(R.drawable.rounded_air_24, WeatherFormat.wind(snapshot.windKph, units.wind, LocalContext.current), Modifier.weight(1f))
                        DetailChip(R.drawable.rounded_rainy_24, snapshot.chanceOfRain?.let { "$it%".localized() } ?: "–", Modifier.weight(1f))
                    }
                    UpdatedRow(snapshot, state.loading, state.error, onKeepAlive, onRefresh)
                }
            }
            Spacer(Modifier.height(12.dp + outset))
        }
    }
}

@Composable
private fun IslandSky(snapshot: WeatherSnapshot, scene: LocationScene?, now: Long, timeOverride: String?, clearTop: Dp, openTop: () -> Float, openBottom: () -> Float, modifier: Modifier) {
    val palette = remember(snapshot, now / 60_000L, timeOverride) { WeatherPalette.from(snapshot, now, timeOverride) }
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val start = clearTop.toPx() * 0.5f
                    val end = clearTop.toPx() + SKY_TOP_FADE.toPx()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.25f to Color.Black.copy(alpha = 0.08f),
                            0.5f to Color.Black.copy(alpha = 0.3f),
                            0.75f to Color.Black.copy(alpha = 0.68f),
                            1f to Color.Black,
                            startY = start,
                            endY = end,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.verticalGradient(0f to palette.glow, 0.55f to palette.glowSecondary, 1f to palette.base))
            }
        }
        if (scene != null) {
            // The sun and moon only cross the open part.
            Canvas(Modifier.matchParentSize()) {
                val top = openTop().coerceIn(0f, size.height)
                val bottom = openBottom().coerceIn(top, size.height)
                if (bottom > top) inset(left = 0f, top = top, right = 0f, bottom = size.height - bottom) { drawSkyBody(snapshot, now) }
            }
            val overlay = rememberSceneOverlay(scene, snapshot, now, palette)
            Image(
                painter = rememberScenePainter(scene),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                colorFilter = ColorFilter.tint(sceneTint(palette)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // Stands on the hourly strip, with the bare ground tucked in behind it.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val bottom = openBottom()
                        layout(placeable.width, placeable.height) {
                            if (bottom > 0f) placeable.place(0, (bottom + placeable.height * GROUND_SHARE - placeable.height).roundToInt())
                        }
                    }
                    .graphicsLayer {
                        alpha = 0.9f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0.88f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    }
                    .sceneOverlay(overlay),
            )
        }
    }
}

private val SKY_TOP_FADE = 90.dp
private val EFFECTS_FADE = 64.dp
private const val GROUND_SHARE = 0.1f

// Width to height of the space left for the scene, which is all of it above the ground.
private const val SCENE_ROOM = 2.6f

private val cardColor @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
private fun Summary(snapshot: WeatherSnapshot, units: WeatherUnits) {
    Text(
        text = listOf(
            localizedConditionText(LocalContext.current, snapshot),
            stringResource(
                R.string.weather_high_low,
                WeatherFormat.temperature(snapshot.todayHighC(), units.temperature),
                WeatherFormat.temperature(snapshot.todayLowC(), units.temperature),
            ),
            stringResource(R.string.weather_feels_like, WeatherFormat.temperature(snapshot.feelsLikeC, units.temperature)),
        ).filter { it.isNotBlank() }.joinToString(" · "),
        style = body,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun errorText(error: WeatherError?): String = stringResource(
    when (error) {
        WeatherError.LocationPermission -> R.string.weather_error_location_permission
        WeatherError.NoLocation -> R.string.weather_error_no_location
        else -> R.string.weather_error_unknown
    },
)

@Composable
private fun AlertChip(alert: WeatherAlert, now: Long) {
    val color = Color(alert.level.color)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.24f).compositeOver(cardColor))
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(24.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(alert.kind.iconRes), null, tint = Color(alert.level.onColor), modifier = Modifier.size(15.dp))
        }
        Text(
            alert.event,
            style = body.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        AlertTiming.label(LocalContext.current, alert, now)?.let {
            Text(it, style = body.copy(fontSize = 11.sp), maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun HourlyStrip(snapshot: WeatherSnapshot, units: WeatherUnits, iconStyle: WeatherIconSet) {
    val context = LocalContext.current
    val hours = snapshot.upcomingHours().take(6)
    if (hours.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardColor)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        hours.forEach { hour ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(formatHour(context, hour.timeMillis), style = body.copy(fontSize = 11.sp))
                WeatherIcon(hour.condition, hour.isDay, Color.White, Modifier.size(18.dp), iconStyle)
                RollingClock(WeatherFormat.temperature(hour.tempC, units.temperature), Color.Unspecified, null, body.copy(color = Color.White))
            }
        }
    }
}

@Composable
private fun DetailChip(icon: Int, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(cardColor)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        RollingClock(text, Color.Unspecified, null, body.copy(color = Color.White, fontSize = 12.sp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UpdatedRow(
    snapshot: WeatherSnapshot,
    loading: Boolean,
    error: WeatherError?,
    onKeepAlive: () -> Unit,
    onRefresh: () -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(snapshot.updatedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000L)
        }
    }
    val age = DateUtils.getRelativeTimeSpanString(
        snapshot.updatedAt,
        maxOf(now, snapshot.updatedAt),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (error != null) errorText(error) else "${providerLabel(snapshot.providerId)} - $age",
            style = body.copy(fontSize = 11.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (loading) {
            LoadingIndicator(Modifier.size(28.dp))
        } else {
            Icon(
                painterResource(R.drawable.rounded_refresh_24),
                null,
                tint = Color.White,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable {
                        onKeepAlive()
                        onRefresh()
                    }
                    .padding(6.dp),
            )
        }
    }
}

private fun formatHour(context: Context, millis: Long): String {
    return WeatherTime.formatter(WeatherTime.hourPattern(context, whole = "HH")).format(Date(millis)).lowercase(Locale.getDefault())
}
