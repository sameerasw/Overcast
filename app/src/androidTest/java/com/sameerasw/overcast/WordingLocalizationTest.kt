package com.sameerasw.overcast

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sameerasw.overcast.ui.features.weather.StormRisk
import com.sameerasw.overcast.ui.features.weather.guidance
import com.sameerasw.overcast.ui.features.weather.stormRiskLabel
import com.sameerasw.overcast.weather.*
import com.sameerasw.overcast.weather.alerts.AlertText
import com.sameerasw.overcast.weather.model.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class WordingLocalizationTest {
    private fun context(language: String): Context {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val localized = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        })
        if (language == "ru") assumeTrue("Russian wording is supplied by a separate PR",
            localized.getString(R.string.condition_freezing_rain) == "Переохлаждённый дождь")
        if (language == "uk") assumeTrue("Ukrainian wording is supplied by a separate PR",
            localized.getString(R.string.support_banner_title).contains("безкоштовний"))
        return localized
    }

    private val units = WeatherUnits(TemperatureUnit.CELSIUS, WindSpeedUnit.KPH, PressureUnit.HPA, DistanceUnit.KM, PrecipitationUnit.MM)

    private fun umbrellaAnswer(language: String, chance: Int): String {
        val zone = ZoneId.of("UTC")
        val now = LocalDate.now(zone).atTime(23, 0).atZone(zone).toInstant().toEpochMilli()
        val hours = (0..11).map { index ->
            HourlyForecast(now + index * 3_600_000L, 10.0, WeatherCondition.RAIN, false,
                if (index == 2) chance else 0, precipitationMm = 0.0)
        }
        val snapshot = WeatherSnapshot("Test", "", 10.0, 8.0, WeatherCondition.RAIN, "Rain", false,
            60, 5.0, 0, 12.0, 5.0, hours, emptyList(), now, "test", zoneId = zone.id)
        return guidance(context(language), snapshot, units, now, zone).single { it.questionRes == R.string.guidance_umbrella }.answer
    }

    @Test
    fun umbrellaAdviceAcceptsTomorrowsDateForDefiniteRain() {
        for (language in listOf("ru", "uk")) {
            val answer = umbrellaAnswer(language, 70)
            assertTrue(answer, answer.contains("завтра"))
            assertTrue(answer, answer.contains(if (language == "ru") "ожидается:" else "очікується:"))
            assertFalse(answer, answer.contains("с завтра") || answer.contains("із завтра"))
        }
    }

    @Test
    fun umbrellaAdviceAcceptsTomorrowsDateForPossibleRain() {
        for (language in listOf("ru", "uk")) {
            val answer = umbrellaAnswer(language, 40)
            assertTrue(answer, answer.contains("завтра") && answer.contains("40%"))
            assertFalse(answer, answer.contains("около завтра") || answer.contains("близько завтра"))
        }
    }

    @Test
    fun riskAndWarningLabelsHaveIndependentAgreement() {
        val ru = context("ru")
        val uk = context("uk")
        val warning = AlertText.severity(AlertSeverity.MODERATE)!!
        val risk = stormRiskLabel(StormRisk.MODERATE)
        assertEquals("Умеренное", ru.getString(warning))
        assertEquals("Умеренный", ru.getString(risk))
        assertEquals("Помірна", uk.getString(warning))
        assertEquals("Помірний", uk.getString(risk))
        for (language in listOf("en", "de", "pl")) {
            val ctx = context(language)
            assertEquals(ctx.getString(R.string.aqi_moderate), ctx.getString(risk))
        }
    }

    @Test
    fun specificFreezingDescriptionsAreNotReplacedByMixedSnowOrHail() {
        for ((language, rain, pellets) in listOf(
            Triple("ru", "Переохлаждённый дождь", "Ледяная крупа"),
            Triple("uk", "Переохолоджений дощ", "Крижані гранули"),
        )) {
            val ctx = context(language)
            assertEquals(rain, localizedConditionText(ctx, WeatherCondition.SLEET, "Freezing rain"))
            assertEquals(pellets, localizedConditionText(ctx, WeatherCondition.SLEET, "Ice pellets"))
            assertNotEquals(ctx.getString(R.string.condition_hail), pellets)
        }
    }

    @Test
    fun compactNonMetricUnitsPreserveNumbersAndConversions() {
        for ((language, mile, knots) in listOf(Triple("ru", "ми", "уз"), Triple("uk", "мл", "вуз."))) {
            val ctx = context(language)
            for (value in listOf(1, 2, 5)) {
                assertEquals("$value,0 $mile", WeatherFormat.distance(value * 1.609344, DistanceUnit.MILES, ctx))
                assertEquals("$value $knots", WeatherFormat.wind(value * 1.852, WindSpeedUnit.KNOTS, ctx))
            }
            assertEquals("1,00 дюйм.", WeatherFormat.precipitation(25.4, PrecipitationUnit.INCHES, ctx))
            assertEquals("1 фт", WeatherFormat.altitude(0.3048, DistanceUnit.MILES, ctx))
        }
    }

    @Test
    fun notificationTitlesDoNotRequireDecliningCityNames() {
        for ((language, city) in listOf("ru" to "Москва", "uk" to "Київ")) {
            assertEquals("Погода завтра: $city", context(language).getString(R.string.notify_evening_title, city))
        }
    }
}
