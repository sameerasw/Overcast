package com.sameerasw.overcast.weather.widget

import android.content.Context
import androidx.annotation.StringRes
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.utils.DeviceUtils

enum class WidgetBackground(val id: String, @StringRes val labelRes: Int) {
    NONE("none", R.string.widget_bg_none),
    AMBIENT("ambient", R.string.widget_bg_ambient),
    MATERIAL("material", R.string.widget_bg_material),
    BLUR("blur", R.string.widget_bg_blur),
    ;

    // Draws its own surface, so content takes the theme colours rather than white.
    val plated: Boolean get() = this == MATERIAL || this == BLUR

    val canShowScene: Boolean get() = this == AMBIENT || this == MATERIAL

    companion object {
        val available: List<WidgetBackground> get() = entries.filter { it != BLUR || DeviceUtils.supportsWidgetBlur }

        fun fromId(id: String?): WidgetBackground = available.firstOrNull { it.id == id } ?: NONE
    }
}

enum class WidgetForecast(val id: String, @StringRes val labelRes: Int) {
    OFF("off", R.string.widget_forecast_off),
    HOURLY("hourly", R.string.widget_forecast_hourly),
    DAILY("daily", R.string.widget_forecast_daily),
    ;

    companion object {
        fun fromId(id: String?): WidgetForecast = entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class WidgetTheme(val id: String, @StringRes val labelRes: Int) {
    SYSTEM("system", R.string.widget_theme_system),
    LIGHT("light", R.string.widget_theme_light),
    DARK("dark", R.string.widget_theme_dark),
    ;

    companion object {
        fun fromId(id: String?): WidgetTheme = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

// Each placed widget remembers its own location, background and forecast row.
class WidgetConfigStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("overcast_widget_prefs", Context.MODE_PRIVATE)

    fun background(appWidgetId: Int, default: WidgetBackground = WidgetBackground.NONE): WidgetBackground =
        prefs.getString(key(appWidgetId), null)?.let(WidgetBackground::fromId) ?: default

    fun theme(appWidgetId: Int): WidgetTheme = WidgetTheme.fromId(prefs.getString("theme_$appWidgetId", null))

    fun setTheme(appWidgetId: Int, theme: WidgetTheme) {
        prefs.edit().putString("theme_$appWidgetId", theme.id).apply()
    }

    fun setBackground(appWidgetId: Int, background: WidgetBackground) {
        prefs.edit().putString(key(appWidgetId), background.id).apply()
    }

    fun forecast(appWidgetId: Int): WidgetForecast = WidgetForecast.fromId(prefs.getString("forecast_$appWidgetId", null))

    fun setForecast(appWidgetId: Int, forecast: WidgetForecast) {
        prefs.edit().putString("forecast_$appWidgetId", forecast.id).apply()
    }

    fun animate(appWidgetId: Int): Boolean = prefs.getBoolean("animate_$appWidgetId", false)

    fun setAnimate(appWidgetId: Int, animate: Boolean) {
        prefs.edit().putBoolean("animate_$appWidgetId", animate).apply()
    }

    // Follows the app's own setting until it's changed for this widget. The Material style only shows it when asked to.
    fun showsScene(appWidgetId: Int, background: WidgetBackground): Boolean = when (background) {
        WidgetBackground.MATERIAL -> prefs.getBoolean("scene_material_$appWidgetId", false)
        WidgetBackground.AMBIENT ->
            if (prefs.contains("scene_$appWidgetId")) prefs.getBoolean("scene_$appWidgetId", true) else SettingsRepository(app).isLocationSceneEnabled()
        else -> false
    }

    fun setShowsScene(appWidgetId: Int, background: WidgetBackground, shows: Boolean) {
        prefs.edit().putBoolean(if (background == WidgetBackground.MATERIAL) "scene_material_$appWidgetId" else "scene_$appWidgetId", shows).apply()
    }

    internal fun pages(appWidgetId: Int): StackPages = StackPages.decode(prefs.getString("pages_$appWidgetId", null))

    internal fun setPages(appWidgetId: Int, pages: StackPages) {
        prefs.edit().putString("pages_$appWidgetId", pages.encode()).apply()
    }

    fun showsClock(appWidgetId: Int): Boolean = prefs.getBoolean("clock_$appWidgetId", true)

    fun setShowsClock(appWidgetId: Int, shows: Boolean) {
        prefs.edit().putBoolean("clock_$appWidgetId", shows).apply()
    }

    fun clockFont(appWidgetId: Int): ClockFont = ClockFont.fromId(prefs.getString("clock_font_$appWidgetId", null))

    fun setClockFont(appWidgetId: Int, font: ClockFont) {
        prefs.edit().putString("clock_font_$appWidgetId", font.id).apply()
    }

    fun spacing(appWidgetId: Int): Float? = prefs.getFloat("spacing_$appWidgetId", Float.NaN).takeUnless { it.isNaN() }

    fun setSpacing(appWidgetId: Int, spacing: Float) {
        prefs.edit().putFloat("spacing_$appWidgetId", spacing).apply()
    }

    fun location(appWidgetId: Int): WidgetLocation = locations(appWidgetId).first()

    fun locations(appWidgetId: Int): List<WidgetLocation> =
        places(appWidgetId).ifEmpty { listOf(WidgetLocation.decode(prefs.getString("location_$appWidgetId", null))) }

    // Empty unless the widget is set to show several places.
    fun places(appWidgetId: Int): List<WidgetLocation> = WidgetLocation.decodeAll(prefs.getString("places_$appWidgetId", null))

    fun setPlaces(appWidgetId: Int, places: List<WidgetLocation>) {
        val editor = prefs.edit()
        if (places.isEmpty()) editor.remove("places_$appWidgetId") else editor.putString("places_$appWidgetId", WidgetLocation.encodeAll(places))
        editor.apply()
    }

    fun setLocation(appWidgetId: Int, location: WidgetLocation) {
        prefs.edit().putString("location_$appWidgetId", WidgetLocation.encode(location)).apply()
    }

    fun remove(appWidgetId: Int) {
        prefs.edit().remove(key(appWidgetId)).remove("forecast_$appWidgetId").remove("spacing_$appWidgetId").remove("theme_$appWidgetId")
            .remove("location_$appWidgetId").remove("animate_$appWidgetId").remove("pages_$appWidgetId").remove("scene_$appWidgetId")
            .remove("scene_material_$appWidgetId")
            .remove("clock_$appWidgetId").remove("clock_font_$appWidgetId").remove("places_$appWidgetId").apply()
    }

    private fun key(appWidgetId: Int) = "background_$appWidgetId"
}
