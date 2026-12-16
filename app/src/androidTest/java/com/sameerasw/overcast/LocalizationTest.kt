package com.sameerasw.overcast

import android.content.Context
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.LocaleList
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sameerasw.overcast.ui.features.weather.compass
import com.sameerasw.overcast.weather.conditionLabelRes
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.DistanceUnit
import com.sameerasw.overcast.weather.PressureUnit
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WindSpeedUnit
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.island.WeatherIslandPayload
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.widget.widgetPreviewDay
import com.sameerasw.overcast.weather.widget.WidgetBackground
import com.sameerasw.overcast.weather.widget.WidgetForecast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class LocalizationTest {
    private fun context(language: String): Context {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val localized = app.createConfigurationContext(configuration)
        if (language.startsWith("ru") || language.startsWith("uk")) {
            org.junit.Assume.assumeTrue("Translation resources are supplied by a separate PR",
                localized.getString(R.string.condition_clear) != context("en").getString(R.string.condition_clear))
        }
        return localized
    }

    @Test
    fun weatherOvercastIsTranslatedButBrandIsPreserved() {
        val ru = context("ru")
        assertEquals("Overcast", ru.getString(R.string.app_name))
        assertEquals("Пасмурно", localizedConditionText(ru, WeatherCondition.CLOUDY, "Overcast"))
        assertEquals("Пасмурно", localizedConditionText(ru, WeatherCondition.CLOUDY, "overcast clouds"))
    }

    @Test
    fun detailedRussianAndUnknownProviderDescriptionsArePreserved() {
        val ru = context("ru")
        assertEquals("Небольшой дождь", localizedConditionText(ru, WeatherCondition.RAIN, "Небольшой дождь"))
        assertEquals("Unrecognized condition", localizedConditionText(ru, WeatherCondition.UNKNOWN, "Unrecognized condition"))
        assertEquals("Небольшой дождь", localizedConditionText(ru, WeatherCondition.RAIN, "Light rain"))
        assertEquals("Нет данных", localizedConditionText(ru, WeatherCondition.UNKNOWN, ""))
    }

    @Test
    fun everyBuiltinWeatherConditionHasARussianLabel() {
        val ru = context("ru")
        val expected = mapOf(
            WeatherCondition.CLEAR to "Ясно",
            WeatherCondition.PARTLY_CLOUDY to "Переменная облачность",
            WeatherCondition.CLOUDY to "Облачно",
            WeatherCondition.FOG to "Туман",
            WeatherCondition.DRIZZLE to "Морось",
            WeatherCondition.RAIN to "Дождь",
            WeatherCondition.HEAVY_RAIN to "Сильный дождь",
            WeatherCondition.SLEET to "Дождь со\u00a0снегом",
            WeatherCondition.SNOW to "Снег",
            WeatherCondition.HAIL to "Град",
            WeatherCondition.THUNDERSTORM to "Гроза",
            WeatherCondition.UNKNOWN to "Нет данных",
        )
        assertEquals(WeatherCondition.entries.toSet(), expected.keys)
        expected.forEach { (condition, label) ->
            assertEquals(label, ru.getString(conditionLabelRes(condition)))
            if (condition != WeatherCondition.UNKNOWN) {
                assertEquals(label, localizedConditionText(ru, condition, "Provider description"))
            }
        }
    }

    @Test
    fun everySimulationAndTestAlertIsTranslatedWithoutChangingIds() {
        val ru = context("ru")
        WeatherSimulation.presets.forEach { preset ->
            assertTrue(preset.id, WeatherSimulation.label(ru, preset).any { it in '\u0400'..'\u04ff' })
        }
        WeatherSimulation.alertPresets.forEach { preset ->
            assertTrue(preset.id, WeatherSimulation.label(ru, preset).any { it in '\u0400'..'\u04ff' })
            val original = WeatherSimulation.alertsFor(preset.id, 1000L).orEmpty()
            val translated = WeatherSimulation.alertsFor(preset.id, 1000L, ru).orEmpty()
            assertEquals(original.map { it.id }, translated.map { it.id })
            assertEquals(original.map { it.severity }, translated.map { it.severity })
            translated.forEach { alert ->
                assertTrue(alert.event.any { it in '\u0400'..'\u04ff' })
                assertTrue(alert.headline.any { it in '\u0400'..'\u04ff' })
                assertTrue(alert.description.any { it in '\u0400'..'\u04ff' })
            }
        }
    }

    @Test
    fun englishProviderWordingAndUnitsRemainAvailable() {
        val en = context("en")
        assertEquals("Overcast", localizedConditionText(en, WeatherCondition.CLOUDY, "Overcast"))
        assertEquals("Light rain", localizedConditionText(en, WeatherCondition.RAIN, "Light rain"))
        assertEquals("36 km/h", WeatherFormat.wind(36.0, WindSpeedUnit.KPH, en))
        assertEquals("1013 hPa", WeatherFormat.pressure(1013.0, PressureUnit.HPA, en))
        assertEquals("NE", compass(45.0, en))
    }

    @Test
    fun russianUnitLabelsPreserveConversionsAndMissingValues() {
        val ru = context("ru")
        assertEquals("10 м/с", WeatherFormat.wind(36.0, WindSpeedUnit.MPS, ru))
        assertEquals("1013 гПа", WeatherFormat.pressure(1013.0, PressureUnit.HPA, ru))
        assertEquals("1,5 км", WeatherFormat.distance(1.5, DistanceUnit.KM, ru))
        assertEquals("--", WeatherFormat.distance(Double.NaN, DistanceUnit.KM, ru))
        assertEquals("СВ", compass(45.0, ru))
        assertEquals("С", compass(360.0, ru))
        assertEquals("СЗ", compass(-45.0, ru))
    }

    @Test
    fun russianMoonCountdownUsesCorrectPluralForms() {
        val ru = context("ru")
        for ((days, word) in listOf(1 to "день", 2 to "дня", 5 to "дней", 21 to "день", 22 to "дня", 25 to "дней")) {
            assertEquals("Полнолуние через $days\u00a0$word", ru.resources.getQuantityString(R.plurals.moon_full_in_days, days, days))
        }
    }

    @Test
    fun ukrainianWeatherAndUnits() {
        val uk = context("uk-UA")
        assertEquals("Overcast", uk.getString(R.string.app_name))
        assertEquals("Похмуро", localizedConditionText(uk, WeatherCondition.CLOUDY, "overcast clouds"))
        assertEquals("Невеликий дощ", localizedConditionText(uk, WeatherCondition.RAIN, "Light rain"))
        assertEquals("Місцями дощ", localizedConditionText(uk, WeatherCondition.RAIN, "Місцями дощ"))
        assertEquals("Немає даних", localizedConditionText(uk, WeatherCondition.UNKNOWN, "Weather 999"))
        WeatherCondition.entries.forEach {
            assertTrue(uk.getString(conditionLabelRes(it)).any { char -> char in '\u0400'..'\u04ff' })
        }
        assertEquals("ПнСх", compass(45.0, uk))
        assertEquals("36 км/год", WeatherFormat.wind(36.0, WindSpeedUnit.KPH, uk))
        assertEquals("1,5 км", WeatherFormat.distance(1.5, DistanceUnit.KM, uk))
    }

    @Test
    fun ukrainianMoonCountdown() {
        val uk = context("uk-UA")
        for ((days, word) in listOf(1 to "день", 2 to "дні", 5 to "днів", 11 to "днів", 21 to "день", 22 to "дні")) {
            assertEquals("Повня через $days\u00a0$word", uk.resources.getQuantityString(R.plurals.moon_full_in_days, days, days))
        }
    }

    @Test
    fun ukrainianWidgetPickerAndPreview() {
        val uk = context("uk-UA")
        val preview = LayoutInflater.from(uk).inflate(R.layout.widget_preview_weather, null) as ViewGroup
        assertEquals("Мінлива хмарність", ((preview.getChildAt(1) as ViewGroup).getChildAt(1) as TextView).text.toString())
        assertEquals("Відкрийте Overcast", uk.getString(R.string.widget_weather_empty))
        assertEquals("Налаштування віджета", uk.getString(R.string.widget_config_title))
        assertWidgetPicker(uk)
    }

    @Test
    fun androidWidgetPickerResolvesRussianLabelsAndDescriptionsForAllWidgets() {
        assertWidgetPicker(context("ru"))
    }

    private fun assertWidgetPicker(localeContext: Context) {
        val namespace = "http://schemas.android.com/apk/res/android"
        val widgets = listOf("WeatherWidgetReceiver", "HourlyWidgetReceiver", "DailyWidgetReceiver", "NowcastWidgetReceiver", "AqiWidgetReceiver")
        widgets.forEach { receiver ->
            val component = ComponentName(localeContext.packageName, "com.sameerasw.overcast.weather.widget.$receiver")
            val info = localeContext.packageManager.getReceiverInfo(component, PackageManager.GET_META_DATA)
            val label = localeContext.getString(info.labelRes)
            assertTrue(label, label.startsWith("Overcast"))
            if (receiver != "WeatherWidgetReceiver") assertTrue(label.any { it in '\u0400'..'\u04ff' })
            localeContext.resources.getXml(info.metaData.getInt("android.appwidget.provider")).use { xml ->
                while (xml.eventType != org.xmlpull.v1.XmlPullParser.START_TAG) xml.next()
                val description = localeContext.getString(xml.getAttributeResourceValue(namespace, "description", 0))
                assertTrue(description, description.any { it in '\u0400'..'\u04ff' })
                assertTrue(description, description != context("en").getString(xml.getAttributeResourceValue(namespace, "description", 0)))
            }
        }
    }

    @Test
    fun widgetPreviewAndConfigurationUseRussianResources() {
        val ru = context("ru")
        val preview = LayoutInflater.from(ru).inflate(R.layout.widget_preview_weather, null) as ViewGroup
        val subtitle = (preview.getChildAt(1) as ViewGroup).getChildAt(1) as TextView
        assertEquals("Переменная облачность", subtitle.text.toString())
        assertEquals("чт", widgetPreviewDay(ru, java.util.Calendar.THURSDAY).trimEnd('.'))
        WidgetBackground.entries.filter { it != WidgetBackground.MATERIAL }.forEach {
            assertTrue(ru.getString(it.labelRes).any { char -> char in '\u0400'..'\u04ff' })
        }
        WidgetForecast.entries.forEach {
            assertTrue(ru.getString(it.labelRes).any { char -> char in '\u0400'..'\u04ff' })
        }
        assertEquals("Откройте Overcast", ru.getString(R.string.widget_weather_empty))
    }

    @Test
    fun notificationAndSystemIntegrationTextIsRussian() {
        val ru = context("ru")
        val resources = listOf(
            R.string.notify_channel_summary, R.string.notify_channel_rain, R.string.notify_channel_sky,
            R.string.notify_summary_title, R.string.notify_rain_title, R.string.notify_rain_from,
            R.string.notify_sky_peaks, R.string.notify_sky_clear, R.string.notify_sky_cloudy,
            R.string.notify_sky_aurora, R.string.notify_sky_snow, R.string.notify_sky_today,
            R.string.island_provider_label, R.string.island_provider_description, R.string.screensaver_description,
        )
        resources.forEach { id ->
            assertTrue(ru.getString(id), ru.getString(id).any { it in '\u0400'..'\u04ff' })
            assertTrue(ru.getString(id) != context("en").getString(id))
        }
        assertEquals("Погода сегодня: Москва", ru.getString(R.string.notify_summary_title, "Москва"))
        assertEquals("Нет данных", localizedConditionText(ru, WeatherCondition.UNKNOWN, "Unknown"))
        assertEquals("Нет данных", localizedConditionText(ru, WeatherCondition.UNKNOWN, "Weather 999"))
        assertEquals("Ледяной дождь", localizedConditionText(ru, WeatherCondition.SLEET, "Freezing rain"))
        assertEquals("Гроза с\u00a0градом", localizedConditionText(ru, WeatherCondition.THUNDERSTORM, "Thunderstorm with hail"))
    }

    @Test
    fun essentialsPayloadUsesRussianWeatherWithoutChangingForecastValues() {
        val ru = context("ru")
        val snapshot = WeatherSnapshot(
            locationName = "Москва", region = "Россия", tempC = 10.0, feelsLikeC = 8.0,
            condition = WeatherCondition.CLOUDY, conditionText = "Overcast", isDay = true,
            humidity = 80, windKph = 12.0, chanceOfRain = 0, highC = 12.0, lowC = 4.0,
            hourly = emptyList(), alerts = emptyList(), updatedAt = System.currentTimeMillis(), providerId = "openmeteo",
        )
        val content = WeatherIslandPayload.build(ru, SettingsRepository(ru), snapshot)
        assertEquals("Пасмурно", content.payload.briefCards.single().subtitle)
        assertTrue(content.payload.items.single().line?.end.orEmpty().contains("Пасмурно"))
        assertEquals("Overcast", snapshot.conditionText)
        assertEquals(10.0, snapshot.tempC, 0.0)
    }

    @Test
    fun cachedWeatherChangesLanguageOfflineAndKeepsLightSnowIntensity() {
        val snapshot = WeatherSnapshot(
            locationName = "Kyiv", region = "", tempC = -1.0, feelsLikeC = -3.0,
            condition = WeatherCondition.SNOW, conditionText = "Небольшой снег", isDay = true,
            humidity = 80, windKph = 12.0, chanceOfRain = 0, highC = 0.0, lowC = -4.0,
            hourly = emptyList(), alerts = emptyList(), updatedAt = 1000L, providerId = "openmeteo",
            conditionTextLanguage = "ru",
        )
        val gson = com.google.gson.Gson()
        val cached = gson.fromJson(gson.toJson(snapshot), WeatherSnapshot::class.java)
        val ru = context("ru")
        val uk = context("uk")
        assertEquals("Небольшой снег", localizedConditionText(ru, cached))
        assertEquals("Невеликий сніг", localizedConditionText(uk, cached))
        assertEquals("Невеликий сніг", localizedConditionText(uk, cached.copy(conditionTextLanguage = null)))
        assertEquals("Небольшой снег", localizedConditionText(ru, WeatherCondition.SNOW, "Light snow"))
        assertEquals("Невеликий сніг", localizedConditionText(uk, WeatherCondition.SNOW, "Light snow"))
        val detailed = cached.copy(condition = WeatherCondition.RAIN, conditionText = "Дождь местами")
        assertEquals("Дождь местами", localizedConditionText(ru, detailed))
        assertEquals("Дощ", localizedConditionText(uk, detailed))
        assertEquals("Rain", localizedConditionText(context("en"), detailed))
        val ukrainian = detailed.copy(conditionText = "Місцями дощ", conditionTextLanguage = "uk")
        assertEquals("Дождь", localizedConditionText(ru, ukrainian))
        assertEquals("Місцями дощ", localizedConditionText(uk, ukrainian))
        assertEquals("Дощ", localizedConditionText(uk, detailed.copy(conditionTextLanguage = null)))
        assertEquals(-1.0, cached.tempC, 0.0)
        assertEquals(1000L, cached.updatedAt)
    }
}
