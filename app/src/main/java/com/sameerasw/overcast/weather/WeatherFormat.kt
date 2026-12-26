package com.sameerasw.overcast.weather

import android.content.Context
import androidx.annotation.StringRes
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.model.WeatherCondition
import java.util.Locale
import kotlin.math.roundToInt

object WeatherFormat {
    private const val MISSING = "--"
    private const val KM_PER_MILE = 1.609344

    // Providers can leave values out or send NaN/infinity; show a placeholder instead of garbage.
    private inline fun format(value: Double, block: (Double) -> String): String =
        if (value.isFinite()) block(value) else MISSING

    fun temperature(celsius: Double, unit: TemperatureUnit): String = format(celsius) {
        val converted = when (unit) {
            TemperatureUnit.CELSIUS -> it
            TemperatureUnit.FAHRENHEIT -> it * 9.0 / 5.0 + 32.0
        }
        "${converted.roundToInt()}°".localized()
    }

    fun wind(kph: Double, unit: WindSpeedUnit): String = format(kph) {
        val converted = when (unit) {
            WindSpeedUnit.KPH -> it
            WindSpeedUnit.MPH -> it / KM_PER_MILE
            WindSpeedUnit.MPS -> it / 3.6
            WindSpeedUnit.KNOTS -> it / 1.852
        }
        "${converted.roundToInt()} ${unit.symbol}".localized()
    }

    fun pressure(hpa: Double, unit: PressureUnit): String = format(hpa) {
        when (unit) {
            PressureUnit.HPA -> "${it.roundToInt()} hPa".localized()
            PressureUnit.KPA -> "%.1f kPa".format(Locale.US, it / 10.0).localized()
            PressureUnit.INHG -> "%.2f inHg".format(Locale.US, it * 0.02953).localized()
            PressureUnit.MMHG -> "${(it * 0.750062).roundToInt()} mmHg".localized()
        }
    }

    fun distance(km: Double, unit: DistanceUnit): String = format(km) {
        when (unit) {
            DistanceUnit.KM -> "%.1f km".format(Locale.US, it).localized()
            DistanceUnit.MILES -> "%.1f mi".format(Locale.US, it / KM_PER_MILE).localized()
        }
    }

    fun precipitation(mm: Double, unit: PrecipitationUnit): String = format(mm) {
        when (unit) {
            PrecipitationUnit.MM -> "%.1f mm".format(Locale.US, it).localized()
            PrecipitationUnit.INCHES -> "%.2f in".format(Locale.US, it / 25.4).localized()
        }
    }

    fun snow(cm: Double, unit: PrecipitationUnit): String = format(cm) {
        when (unit) {
            PrecipitationUnit.MM -> "%.1f cm".format(Locale.US, it).localized()
            PrecipitationUnit.INCHES -> "%.1f in".format(Locale.US, it / 2.54).localized()
        }
    }

    @StringRes
    fun conditionLabelRes(condition: WeatherCondition): Int = when (condition) {
        WeatherCondition.CLEAR -> R.string.condition_clear
        WeatherCondition.PARTLY_CLOUDY -> R.string.condition_partly_cloudy
        WeatherCondition.CLOUDY -> R.string.condition_cloudy
        WeatherCondition.FOG -> R.string.condition_fog
        WeatherCondition.DRIZZLE -> R.string.condition_drizzle
        WeatherCondition.RAIN -> R.string.condition_rain
        WeatherCondition.HEAVY_RAIN -> R.string.condition_heavy_rain
        WeatherCondition.SLEET -> R.string.condition_sleet
        WeatherCondition.SNOW -> R.string.condition_snow
        WeatherCondition.HAIL -> R.string.condition_hail
        WeatherCondition.THUNDERSTORM -> R.string.condition_thunderstorm
        WeatherCondition.UNKNOWN -> R.string.condition_unknown
    }

    fun conditionLabel(context: Context, condition: WeatherCondition): String =
        context.getString(conditionLabelRes(condition))
}
