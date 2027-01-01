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
    private const val FEET_PER_METER = 3.28084

    // Providers can leave values out or send NaN/infinity; show a placeholder instead of garbage.
    private inline fun format(value: Double, block: (Double) -> String): String =
        if (value.isFinite()) block(value) else MISSING

    private fun String.localizedIf(enabled: Boolean): String = if (enabled) localized() else this

    fun temperature(celsius: Double, unit: TemperatureUnit, localizeDigits: Boolean = true): String = format(celsius) {
        val converted = when (unit) {
            TemperatureUnit.CELSIUS -> it
            TemperatureUnit.FAHRENHEIT -> it * 9.0 / 5.0 + 32.0
        }
        "${converted.roundToInt()}°".localizedIf(localizeDigits)
    }

    fun wind(kph: Double, unit: WindSpeedUnit, context: Context? = null, localizeDigits: Boolean = true): String = format(kph) {
        val converted = when (unit) {
            WindSpeedUnit.KPH -> it
            WindSpeedUnit.MPH -> it / KM_PER_MILE
            WindSpeedUnit.MPS -> it / 3.6
            WindSpeedUnit.KNOTS -> it / 1.852
        }
        "${converted.roundToInt()} ${unit(context, unit.symbol)}".localizedIf(localizeDigits)
    }

    fun pressure(hpa: Double, unit: PressureUnit, context: Context? = null): String = format(hpa) {
        when (unit) {
            PressureUnit.HPA -> "${it.roundToInt()} ${unit(context, "hPa")}".localized()
            PressureUnit.KPA -> "%.1f ${unit(context, "kPa")}".format(numberLocale(context), it / 10.0).localized()
            PressureUnit.INHG -> "%.2f ${unit(context, "inHg")}".format(numberLocale(context), it * 0.02953).localized()
            PressureUnit.MMHG -> "${(it * 0.750062).roundToInt()} ${unit(context, "mmHg")}".localized()
        }
    }

    fun distance(km: Double, unit: DistanceUnit, context: Context? = null): String = format(km) {
        when (unit) {
            DistanceUnit.KM -> "%.1f ${unit(context, "km")}".format(numberLocale(context), it).localized()
            DistanceUnit.MILES -> "%.1f ${unit(context, "mi")}".format(numberLocale(context), it / KM_PER_MILE).localized()
        }
    }

    fun altitude(meters: Double, unit: DistanceUnit, context: Context? = null): String = format(meters) {
        when (unit) {
            DistanceUnit.KM -> "${it.roundToInt()} ${unit(context, "m")}".localized()
            DistanceUnit.MILES -> "${(it * FEET_PER_METER).roundToInt()} ${unit(context, "ft")}".localized()
        }
    }

    fun precipitation(mm: Double, unit: PrecipitationUnit, context: Context? = null, localizeDigits: Boolean = true): String = format(mm) {
        when (unit) {
            PrecipitationUnit.MM -> "%.1f ${unit(context, "mm")}".format(numberLocale(context), it).localizedIf(localizeDigits)
            PrecipitationUnit.INCHES -> "%.2f ${unit(context, "in")}".format(numberLocale(context), it / 25.4).localizedIf(localizeDigits)
        }
    }

    fun snow(cm: Double, unit: PrecipitationUnit, context: Context? = null): String = format(cm) {
        when (unit) {
            PrecipitationUnit.MM -> "%.1f ${unit(context, "cm")}".format(numberLocale(context), it).localized()
            PrecipitationUnit.INCHES -> "%.1f ${unit(context, "in")}".format(numberLocale(context), it / 2.54).localized()
        }
    }

    private fun numberLocale(context: Context?): Locale =
        context?.resources?.configuration?.locales?.get(0) ?: Locale.US

    fun unit(context: Context?, symbol: String): String {
        if (context == null) return symbol
        val resource = when (symbol) {
            "km/h" -> R.string.weather_unit_kph
            "mph" -> R.string.weather_unit_mph
            "m/s" -> R.string.weather_unit_mps
            "kn" -> R.string.weather_unit_knots
            "hPa" -> R.string.weather_unit_hpa
            "kPa" -> R.string.weather_unit_kpa
            "inHg" -> R.string.weather_unit_inhg
            "mmHg" -> R.string.weather_unit_mmhg
            "km" -> R.string.weather_unit_km
            "mi" -> R.string.weather_unit_mi
            "mm" -> R.string.weather_unit_mm
            "in" -> R.string.weather_unit_in
            "cm" -> R.string.weather_unit_cm
            "m" -> R.string.weather_unit_m
            "ft" -> R.string.weather_unit_ft
            "s" -> R.string.weather_unit_s
            "h" -> R.string.weather_unit_h
            "m³/s" -> R.string.weather_unit_flow
            "µg/m³" -> R.string.weather_unit_concentration
            else -> return localizedSymbol(symbol)
        }
        return context.getString(resource)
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
