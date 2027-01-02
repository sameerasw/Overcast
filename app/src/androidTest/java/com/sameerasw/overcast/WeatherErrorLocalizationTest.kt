package com.sameerasw.overcast

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sameerasw.overcast.weather.localizedWeatherErrorDetail
import com.sameerasw.overcast.weather.provider.AemetProvider
import com.sameerasw.overcast.weather.provider.ImdData
import com.sameerasw.overcast.weather.provider.ImdProvider
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class WeatherErrorLocalizationTest {
    private fun context(language: String): Context {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        return app.createConfigurationContext(Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        })
    }

    @Test
    fun serviceErrorsUseRussianResources() {
        val ru = context("ru")
        assumeTrue("Russian resources are supplied by a separate PR",
            ru.getString(R.string.weather_error_invalid_response) != context("en").getString(R.string.weather_error_invalid_response))
        assertEquals("Не\u00a0удалось определить муниципалитет для\u00a0AEMET",
            localizedWeatherErrorDetail(ru, AemetProvider.NO_MUNICIPALITY))
        assertEquals("Прогноз устарел", localizedWeatherErrorDetail(ru, AemetProvider.OUTDATED_FORECAST))
        assertEquals("Служба погоды вернула некорректный ответ",
            localizedWeatherErrorDetail(ru, ImdData.errorIn("<html>")!!))
    }

    @Test
    fun serviceErrorsUseUkrainianResources() {
        val uk = context("uk")
        assumeTrue("Ukrainian resources are supplied by a separate PR",
            uk.getString(R.string.weather_error_invalid_response) != context("en").getString(R.string.weather_error_invalid_response))
        assertEquals("Не\u00a0вдалося визначити муніципалітет для\u00a0AEMET",
            localizedWeatherErrorDetail(uk, AemetProvider.NO_MUNICIPALITY))
        assertEquals("Прогноз застарів", localizedWeatherErrorDetail(uk, AemetProvider.OUTDATED_FORECAST))
        assertEquals("Метеослужба повернула некоректну відповідь",
            localizedWeatherErrorDetail(uk, ImdData.errorIn("<html>")!!))
        assertEquals("IMD не\u00a0має прогнозу для\u00a0цього місця",
            localizedWeatherErrorDetail(uk, ImdProvider.NO_FORECAST))
    }

    @Test
    fun englishAndUnrecognizedServerMessagesArePreserved() {
        val en = context("en")
        assertEquals("No municipality here", localizedWeatherErrorDetail(en, AemetProvider.NO_MUNICIPALITY))
        assertEquals("Outdated forecast", localizedWeatherErrorDetail(en, AemetProvider.OUTDATED_FORECAST))
        assertEquals("The weather service returned an invalid response",
            localizedWeatherErrorDetail(en, ImdData.errorIn("<html>")!!))
        val serverMessage = "Access denied by the provider"
        for (language in listOf("en", "ru", "uk")) {
            assertEquals(serverMessage, localizedWeatherErrorDetail(context(language), serverMessage))
        }
    }
}
