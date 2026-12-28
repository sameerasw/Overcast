package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.data.repository.SettingsRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLightSkyTest {
    @Test fun followsThePhoneWhenTheAppDoes() {
        assertTrue(usesLightSky(fullLight = true, SettingsRepository.THEME_SYSTEM, systemDark = false))
        assertFalse(usesLightSky(fullLight = true, SettingsRepository.THEME_SYSTEM, systemDark = true))
    }

    @Test fun theAppsOwnThemeWinsOverThePhone() {
        assertTrue(usesLightSky(fullLight = true, SettingsRepository.THEME_LIGHT, systemDark = true))
        assertFalse(usesLightSky(fullLight = true, SettingsRepository.THEME_DARK, systemDark = false))
    }

    @Test fun staysDarkWithoutFullLightMode() {
        assertFalse(usesLightSky(fullLight = false, SettingsRepository.THEME_LIGHT, systemDark = false))
    }
}
