package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.sameerasw.overcast.ui.core.sheets.sheetSharedBounds
import com.sameerasw.overcast.ui.core.sheets.sheetSharedText
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.localized
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import com.sameerasw.overcast.weather.WeatherTime
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.MoonPhase
import com.sameerasw.overcast.weather.moonPhaseAt
import com.sameerasw.overcast.weather.aqi.AqiRepository
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.ZoneId
import java.util.Calendar

enum class Activity(val iconRes: Int, val titleRes: Int) {
    RUNNING(R.drawable.rounded_directions_run_24, R.string.activity_running),
    CYCLING(R.drawable.rounded_directions_bike_24, R.string.activity_cycling),
    LAUNDRY(R.drawable.rounded_local_laundry_service_24, R.string.activity_laundry),
    STARGAZING(R.drawable.rounded_bedtime_24, R.string.activity_stargazing),
}

enum class ActivityRating(val labelRes: Int, val color: Color) {
    GREAT(R.string.activity_great, Color(0xFF7ED491)),
    GOOD(R.string.activity_good, Color(0xFFB8E07A)),
    FAIR(R.string.activity_fair, Color(0xFFFFD166)),
    POOR(R.string.activity_poor, Color(0xFFFF8A6B)),
    ;

    companion object {
        fun from(score: Double): ActivityRating = when {
            score >= 8 -> GREAT
            score >= 6 -> GOOD
            score >= 4 -> FAIR
            else -> POOR
        }
    }
}

// Each score starts at 10 and loses points for whatever makes the activity unpleasant over the next few hours.
internal fun activityScore(activity: Activity, snapshot: WeatherSnapshot, now: Long): Double? =
    windowScore(activity, snapshot.upcomingHours(now).take(windowHours(activity)), snapshot, now)

private fun windowHours(activity: Activity): Int = if (activity == Activity.LAUNDRY) 6 else 3

private fun windowScore(activity: Activity, window: List<HourlyForecast>, snapshot: WeatherSnapshot, now: Long): Double? =
    scoreFactors(activity, window, snapshot, now)?.let { factors -> (10.0 - factors.sumOf { it.lost }).coerceIn(0.0, 10.0) }

private enum class ScoreFactor(val labelRes: Int) {
    TEMPERATURE(R.string.activity_factor_temperature),
    RAIN_CHANCE(R.string.weather_detail_rain_chance),
    RAIN_AMOUNT(R.string.weather_detail_precipitation),
    WIND(R.string.weather_detail_wind),
    HUMIDITY(R.string.weather_detail_humidity),
    UV(R.string.weather_detail_uv),
    AIR(R.string.activity_factor_air),
    CLOUD(R.string.weather_detail_cloud_cover),
    MOON(R.string.activity_factor_moon),
    DAYLIGHT(R.string.weather_detail_daylight),
}

private class Factor(val kind: ScoreFactor, val value: Double?, val lost: Double)

private fun scoreFactors(activity: Activity, window: List<HourlyForecast>, snapshot: WeatherSnapshot, now: Long): List<Factor>? {
    if (window.isEmpty()) return null
    fun avg(selector: (HourlyForecast) -> Double?) = window.mapNotNull(selector).takeIf { it.isNotEmpty() }?.average()
    val temp = window.map { it.tempC }.average()
    val rainChance = window.maxOf { it.chanceOfRain }.toDouble()
    val rainMm = window.sumOf { it.precipitationMm ?: 0.0 }
    val wind = avg { it.windKph } ?: snapshot.windKph
    val humidity = avg { it.humidity?.toDouble() } ?: snapshot.humidity?.toDouble() ?: 60.0
    val uv = avg { it.uvIndex } ?: 0.0
    val cloud = avg { it.cloudCover?.toDouble() } ?: snapshot.extras?.cloudCover?.toDouble() ?: 50.0
    val aqi = AqiRepository.cached()?.aqi

    fun outside(value: Double, low: Double, high: Double, perUnit: Double) =
        ((low - value).coerceAtLeast(0.0) + (value - high).coerceAtLeast(0.0)) * perUnit
    fun above(value: Double, limit: Double) = (value - limit).coerceAtLeast(0.0)
    return buildList {
        fun add(kind: ScoreFactor, value: Double?, lost: Double) = add(Factor(kind, value, lost))
        when (activity) {
            Activity.RUNNING -> {
                add(ScoreFactor.TEMPERATURE, temp, outside(temp, 6.0, 20.0, 0.4))
                add(ScoreFactor.RAIN_CHANCE, rainChance, rainChance / 15)
                add(ScoreFactor.RAIN_AMOUNT, rainMm, rainMm * 1.5)
                add(ScoreFactor.WIND, wind, above(wind, 25.0) / 5)
                add(ScoreFactor.HUMIDITY, humidity, above(humidity, 80.0) / 8)
                add(ScoreFactor.UV, uv, above(uv, 6.0) * 0.6)
                aqi?.let { add(ScoreFactor.AIR, it.toDouble(), above(it.toDouble(), 100.0) / 20) }
            }
            Activity.CYCLING -> {
                add(ScoreFactor.TEMPERATURE, temp, outside(temp, 10.0, 25.0, 0.35))
                add(ScoreFactor.RAIN_CHANCE, rainChance, rainChance / 12)
                add(ScoreFactor.RAIN_AMOUNT, rainMm, rainMm * 2)
                add(ScoreFactor.WIND, wind, above(wind, 15.0) / 4)
                aqi?.let { add(ScoreFactor.AIR, it.toDouble(), above(it.toDouble(), 100.0) / 25) }
            }
            Activity.LAUNDRY -> {
                add(ScoreFactor.RAIN_CHANCE, rainChance, rainChance / 8)
                add(ScoreFactor.RAIN_AMOUNT, rainMm, rainMm * 3)
                add(ScoreFactor.HUMIDITY, humidity, above(humidity, 60.0) / 6)
                add(ScoreFactor.WIND, wind, if (wind < 5) 1.5 else 0.0)
                add(ScoreFactor.TEMPERATURE, temp, (10 - temp).coerceAtLeast(0.0) * 0.3)
                add(ScoreFactor.CLOUD, cloud, cloud / 40)
                add(ScoreFactor.DAYLIGHT, null, if (window.first().isDay) 0.0 else 3.0)
            }
            Activity.STARGAZING -> {
                val moon = MoonPhase.illumination(snapshot.moonPhaseAt(now))
                add(ScoreFactor.CLOUD, cloud, cloud / 10)
                add(ScoreFactor.RAIN_CHANCE, rainChance, rainChance / 15)
                add(ScoreFactor.MOON, moon * 100, moon * 3)
                add(ScoreFactor.DAYLIGHT, null, if (window.first().isDay) 2.0 else 0.0)
            }
        }
    }
}

internal fun activityKey(questionRes: Int) = "activity_$questionRes"

internal class Guidance(val iconRes: Int, val questionRes: Int, val answer: String, val rating: ActivityRating, val activity: Activity? = null)

private const val HOUR_MS = 60 * 60_000L

internal fun guidance(
    context: Context,
    snapshot: WeatherSnapshot,
    units: WeatherUnits,
    now: Long,
    zone: ZoneId = WeatherTime.zone,
): List<Guidance> {
    val hours = snapshot.upcomingHours(now)
    if (hours.isEmpty()) return emptyList()
    fun at(millis: Long): String {
        val time = formatHour(context, millis, zone)
        return if (WeatherTime.isToday(millis, zone = zone)) time else context.getString(R.string.guidance_tomorrow_at, time)
    }
    fun isNow(millis: Long) = millis <= now
    fun bestStart(activity: Activity, horizon: Int, accept: (HourlyForecast) -> Boolean): Pair<HourlyForecast, Double>? {
        val size = windowHours(activity)
        return hours.take(horizon).indices.mapNotNull { i ->
            val start = hours[i]
            if (!accept(start)) return@mapNotNull null
            windowScore(activity, hours.subList(i, minOf(i + size, hours.size)), snapshot, start.timeMillis)?.let { start to it }
        }.maxByOrNull { it.second }
    }
    fun localHour(millis: Long) = WeatherTime.calendar(millis, zone).get(Calendar.HOUR_OF_DAY)
    val result = mutableListOf<Guidance>()

    val next = hours.take(12)
    val wet = next.firstOrNull { it.chanceOfRain >= 50 || (it.precipitationMm ?: 0.0) >= 0.3 }
    val maybe = next.filter { it.chanceOfRain >= 30 }.maxByOrNull { it.chanceOfRain }
    result += when {
        wet != null && isNow(wet.timeMillis) -> Guidance(R.drawable.rounded_rainy_24, R.string.guidance_umbrella, context.getString(R.string.guidance_umbrella_now), ActivityRating.POOR)
        wet != null -> Guidance(R.drawable.rounded_rainy_24, R.string.guidance_umbrella, context.getString(R.string.guidance_umbrella_from, at(wet.timeMillis)), ActivityRating.POOR)
        maybe != null -> Guidance(R.drawable.rounded_rainy_24, R.string.guidance_umbrella, context.getString(R.string.guidance_umbrella_maybe, maybe.chanceOfRain, at(maybe.timeMillis)).localized(), ActivityRating.FAIR)
        else -> Guidance(R.drawable.rounded_rainy_24, R.string.guidance_umbrella, context.getString(R.string.guidance_umbrella_no, at(next.last().timeMillis + HOUR_MS)), ActivityRating.GREAT)
    }

    for ((activity, question) in listOf(Activity.RUNNING to R.string.guidance_run, Activity.CYCLING to R.string.guidance_ride)) {
        val best = bestStart(activity, 16) { localHour(it.timeMillis) in 5..20 } ?: continue
        val rating = ActivityRating.from(best.second)
        val answer = when {
            rating == ActivityRating.POOR -> context.getString(R.string.guidance_not_today)
            isNow(best.first.timeMillis) -> context.getString(R.string.guidance_now_good)
            else -> context.getString(R.string.guidance_best_at, at(best.first.timeMillis), WeatherFormat.temperature(best.first.tempC, units.temperature))
        }
        result += Guidance(activity.iconRes, question, answer, rating, activity)
    }

    val laundryNow = activityScore(Activity.LAUNDRY, snapshot, now)
    if (laundryNow != null) {
        result += if (laundryNow >= 6) {
            val until = hours.drop(1).firstOrNull { !it.isDay || it.chanceOfRain >= 40 }?.timeMillis
            Guidance(
                Activity.LAUNDRY.iconRes,
                R.string.guidance_laundry,
                until?.let { context.getString(R.string.guidance_laundry_until, at(it)) } ?: context.getString(R.string.guidance_laundry_yes),
                ActivityRating.from(laundryNow),
                Activity.LAUNDRY,
            )
        } else {
            val later = bestStart(Activity.LAUNDRY, 30) { it.isDay && it.timeMillis > now }?.takeIf { it.second >= 6 }
            Guidance(
                Activity.LAUNDRY.iconRes,
                R.string.guidance_laundry,
                later?.let { context.getString(R.string.guidance_wait_until, at(it.first.timeMillis)) } ?: context.getString(R.string.guidance_not_today),
                ActivityRating.from(laundryNow),
                Activity.LAUNDRY,
            )
        }
    }

    bestStart(Activity.STARGAZING, 18) { !it.isDay }?.let { (hour, score) ->
        val rating = ActivityRating.from(score)
        val answer = if (rating == ActivityRating.POOR || rating == ActivityRating.FAIR) {
            context.getString(R.string.guidance_stars_cloudy)
        } else {
            context.getString(R.string.guidance_stars_at, at(hour.timeMillis))
        }
        result += Guidance(Activity.STARGAZING.iconRes, R.string.guidance_stars, answer, rating, Activity.STARGAZING)
    }

    val uv = uvProtectionWindow(snapshot, now, zone)?.takeIf { it.second > now }
    result += if (uv != null) {
        Guidance(R.drawable.rounded_wb_sunny_24, R.string.guidance_sunscreen, context.getString(R.string.guidance_sunscreen_yes, formatHour(context, maxOf(uv.first, now), zone), formatHour(context, uv.second, zone)), ActivityRating.FAIR)
    } else {
        Guidance(R.drawable.rounded_wb_sunny_24, R.string.guidance_sunscreen, context.getString(R.string.guidance_sunscreen_no), ActivityRating.GREAT)
    }
    return result
}

internal fun guidanceFacts(context: Context, snapshot: WeatherSnapshot, units: WeatherUnits, now: Long): List<String> =
    guidance(context, snapshot, units, now).map { "${context.getString(it.questionRes)} ${it.answer}" }

@Composable
fun ActivitySection(
    snapshot: WeatherSnapshot,
    units: WeatherUnits,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    hasFold: Boolean = false,
    leftFraction: Float = 0.5f,
    hingeFraction: Float = 0f,
) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val items = remember(snapshot, units, now / (15 * 60_000L)) { guidance(context, snapshot, units, now) }
    if (items.isEmpty()) return
    if (!wide) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.forEach { item -> ActivityCard(item, snapshot, units, palette, now) }
        }
        return
    }
    val leftItems = items.filterIndexed { index, _ -> index % 2 == 0 }
    val rightItems = items.filterIndexed { index, _ -> index % 2 == 1 }
    if (hasFold) {
        val rightFraction = (1f - leftFraction - hingeFraction).coerceAtLeast(0.05f)
        val innerPad = if (hingeFraction > 0f) 10.dp else 8.dp
        Row(Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .weight(leftFraction)
                    .padding(start = SIDE_PADDING, end = innerPad),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                leftItems.forEach { item -> ActivityCard(item, snapshot, units, palette, now) }
            }
            if (hingeFraction > 0f) Spacer(Modifier.weight(hingeFraction))
            Column(
                Modifier
                    .weight(rightFraction)
                    .padding(start = innerPad, end = SIDE_PADDING),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rightItems.forEach { item -> ActivityCard(item, snapshot, units, palette, now) }
            }
        }
    } else {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                leftItems.forEach { item -> ActivityCard(item, snapshot, units, palette, now) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rightItems.forEach { item -> ActivityCard(item, snapshot, units, palette, now) }
            }
        }
    }
}

@Composable
private fun ActivityCard(item: Guidance, snapshot: WeatherSnapshot, units: WeatherUnits, palette: WeatherPalette, now: Long) {
    val context = LocalContext.current
    val hours = snapshot.upcomingHours(now)
    val activity = item.activity
    val scores = remember(snapshot, activity, now / (15 * 60_000L)) {
        if (activity == null) {
            emptyList()
        } else {
            hours.take(TIMELINE_HOURS).indices.mapNotNull { i ->
                val window = hours.subList(i, minOf(i + windowHours(activity), hours.size))
                windowScore(activity, window, snapshot, hours[i].timeMillis)?.let { hours[i] to it }
            }
        }
    }
    val current = scores.firstOrNull()?.second
    val rating = current?.let { ActivityRating.from(it) } ?: item.rating
    val host = LocalForecastSheetHost.current
    val view = LocalView.current
    val key = activityKey(item.questionRes)
    val shape = RoundedCornerShape(CARD_CORNER)
    val body: @Composable (Modifier) -> Unit = { shared ->
        Surface(
            color = palette.card,
            shape = shape,
            modifier = shared.rainSurface(key).fillMaxWidth(),
        ) {
            Column(
                Modifier
                    .clickable(enabled = host != null) {
                        HapticUtil.performVirtualKeyHaptic(view)
                        host?.open(ForecastSheetTarget.ActivityInfo(item, key, shape))
                    }
                    .spokenTogether()
                    .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(item.iconRes), contentDescription = null, tint = lerp(rating.color, palette.onBase, 0.35f), modifier = Modifier.size(26.dp).sheetSharedBounds("${key}_icon"))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(item.questionRes), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.sheetSharedText("${key}_title"))
                        Text(item.answer, color = palette.onBase, style = MaterialTheme.typography.titleMedium)
                    }
                    current?.let {
                        val score = "${it.roundToInt()}/10".localized()
                        Text(
                            score,
                            color = lerp(rating.color, palette.onBase, if (palette.isLight) 0.45f else 0f),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.spoken("$score, ${stringResource(rating.labelRes)}"),
                        )
                    }
                }
                if (activity != null && current != null) {
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        scores.forEach { (_, score) ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight((score / 10).toFloat().coerceAtLeast(0.12f))
                                    .clip(CircleShape)
                                    .background(ActivityRating.from(score).color),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().unspoken(), horizontalArrangement = Arrangement.SpaceBetween) {
                        scores.filterIndexed { index, _ -> index % 3 == 0 }.forEach { (hour, _) ->
                            Text(formatHour(context, hour.timeMillis), color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    val window = hours.take(windowHours(activity))
                    Text(
                        listOf(
                            WeatherFormat.temperature(window.map { it.tempC }.average(), units.temperature),
                            context.getString(R.string.activity_rain_chance, window.maxOf { it.chanceOfRain }).localized(),
                            WeatherFormat.wind(window.mapNotNull { it.windKph }.ifEmpty { listOf(snapshot.windKph) }.average(), units.wind, context),
                        ).joinToString(" · "),
                        color = palette.onBaseMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    if (host == null) body(Modifier) else MorphSource(host, key, shape, isOpen = { it?.key == key }, content = body)
}

private fun factorValue(context: Context, factor: Factor, units: WeatherUnits): String? = factor.value?.let { value ->
    when (factor.kind) {
        ScoreFactor.TEMPERATURE -> WeatherFormat.temperature(value, units.temperature)
        ScoreFactor.RAIN_AMOUNT -> WeatherFormat.precipitation(value, units.precipitation, context)
        ScoreFactor.WIND -> WeatherFormat.wind(value, units.wind, context)
        ScoreFactor.RAIN_CHANCE, ScoreFactor.HUMIDITY, ScoreFactor.CLOUD, ScoreFactor.MOON -> "${value.roundToInt()}%".localized()
        ScoreFactor.UV, ScoreFactor.AIR -> "${value.roundToInt()}".localized()
        ScoreFactor.DAYLIGHT -> null
    }
}

private fun explanation(context: Context, item: Guidance, units: WeatherUnits): String {
    fun degrees(celsius: Double) = WeatherFormat.temperature(celsius, units.temperature)
    return when (item.questionRes) {
        R.string.guidance_run -> context.getString(R.string.activity_about_run, degrees(6.0), degrees(20.0))
        R.string.guidance_ride -> context.getString(R.string.activity_about_ride, degrees(10.0), degrees(25.0))
        R.string.guidance_laundry -> context.getString(R.string.activity_about_laundry)
        R.string.guidance_stars -> context.getString(R.string.activity_about_stars)
        R.string.guidance_umbrella -> context.getString(R.string.activity_about_umbrella)
        else -> context.getString(R.string.activity_about_sunscreen)
    }
}

@Composable
internal fun ActivitySheetContent(item: Guidance, snapshot: WeatherSnapshot?, units: WeatherUnits, palette: WeatherPalette) {
    val context = LocalContext.current
    val key = activityKey(item.questionRes)
    val now by rememberMinuteClock()
    val activity = item.activity
    val hours = snapshot?.upcomingHours(now).orEmpty()
    val factors = if (activity != null && snapshot != null) scoreFactors(activity, hours.take(windowHours(activity)), snapshot, now) else null
    val score = if (activity != null && snapshot != null) windowScore(activity, hours.take(windowHours(activity)), snapshot, now) else null
    val rating = score?.let { ActivityRating.from(it) } ?: item.rating

    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(item.iconRes), contentDescription = null, tint = lerp(rating.color, palette.onBase, 0.35f), modifier = Modifier.size(32.dp).sheetSharedBounds("${key}_icon"))
            Text(
                stringResource(item.questionRes),
                color = palette.onBase,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f).sheetSharedText("${key}_title").semantics { heading() },
            )
        }
        Text(item.answer, color = palette.onBase, style = MaterialTheme.typography.headlineMedium)
        score?.let {
            Text(
                "${it.roundToInt()}/10".localized() + " · " + stringResource(rating.labelRes),
                color = lerp(rating.color, palette.onBase, if (palette.isLight) 0.45f else 0f),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Text(explanation(context, item, units), color = palette.onBaseMuted, style = MaterialTheme.typography.bodyLarge)
        factors?.let { list ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.activity_factors), color = palette.onBase, style = MaterialTheme.typography.titleMedium)
                list.forEach { factor ->
                    Row(Modifier.fillMaxWidth().spokenTogether(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(factor.kind.labelRes), color = palette.onBase, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        factorValue(context, factor, units)?.let { Text(it, color = palette.onBaseMuted, style = MaterialTheme.typography.bodyLarge) }
                        val lost = factor.lost >= 0.05
                        Text(
                            if (lost) "-%.1f".format(factor.lost).localized() else "✓",
                            color = lerp((if (lost) ActivityRating.POOR else ActivityRating.GREAT).color, palette.onBase, if (palette.isLight) 0.45f else 0f),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(44.dp),
                        )
                    }
                }
            }
        }
        if (snapshot != null) {
            if (activity != null) {
                val bars = hours.take(SHEET_HOURS).indices.mapNotNull { i ->
                    val window = hours.subList(i, minOf(i + windowHours(activity), hours.size))
                    windowScore(activity, window, snapshot, hours[i].timeMillis)?.let {
                        Bar(formatHour(context, hours[i].timeMillis), it, "${it.roundToInt()}".localized(), ActivityRating.from(it).color)
                    }
                }
                if (bars.size > 1) BarChart(Chart(R.string.detail_chart_hourly, bars, 10.0), palette)
            } else {
                val label = if (item.questionRes == R.string.guidance_umbrella) R.string.weather_detail_rain_chance else R.string.weather_detail_uv
                charts(context, label, snapshot, units).forEach { BarChart(it, palette) }
            }
        }
    }
}

private const val SHEET_HOURS = 24
private const val TIMELINE_HOURS = 12
private val CARD_CORNER = 28.dp
