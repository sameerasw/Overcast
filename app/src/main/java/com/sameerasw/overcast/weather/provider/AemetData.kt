package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.weather.model.WeatherCondition
import java.io.IOException
import java.io.StringReader
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

internal data class AemetHour(
    val timeMillis: Long,
    val tempC: Double,
    val feelsLikeC: Double?,
    val condition: WeatherCondition,
    val description: String,
    val isDay: Boolean,
    val humidity: Int?,
    val windKph: Double?,
    val windDirectionDeg: Double?,
    val gustKph: Double?,
    val precipitationMm: Double?,
    val chanceOfRain: Int,
)

internal data class AemetDay(
    val date: LocalDate,
    val highC: Double,
    val lowC: Double,
    val condition: WeatherCondition,
    val chanceOfRain: Int,
    val windKph: Double?,
    val windDirectionDeg: Double?,
    val uvIndex: Double?,
)

internal class AemetSun(val riseMillis: Long?, val setMillis: Long?)

internal class AemetHours(val province: String, val hours: List<AemetHour>, val sun: Map<LocalDate, AemetSun>)

// https://www.aemet.es/es/eltiempo/prediccion/municipios/ayuda
internal object AemetData {
    private const val TRACE = "Ip"
    private val WHOLE_DAY = setOf("", "00-24")
    private val PARTS_OF_DAY = listOf("12-24", "12-18", "00-12", "06-12", "18-24", "00-06")
    private val DIRECTIONS = mapOf("N" to 0.0, "NE" to 45.0, "E" to 90.0, "SE" to 135.0, "S" to 180.0, "SO" to 225.0, "O" to 270.0, "NO" to 315.0)
    private val CANARY_PROVINCES = setOf("35", "38")

    // Municipality codes start with the province's.
    fun zoneOf(municipality: String): ZoneId = ZoneId.of(if (municipality.take(2) in CANARY_PROVINCES) "Atlantic/Canary" else "Europe/Madrid")

    fun parseHours(xml: String, zone: ZoneId): AemetHours {
        val root = root(xml)
        val days = days(root)
        val chances = days.flatMap { (date, day) -> rainChances(date, day, zone) }
        return AemetHours(
            province = root.child("provincia")?.value().orEmpty(),
            hours = days.flatMap { (date, day) -> hours(date, day, zone, chances) }.sortedBy { it.timeMillis },
            sun = days.associate { (date, day) -> date to AemetSun(clock(date, day.getAttribute("orto"), zone), clock(date, day.getAttribute("ocaso"), zone)) },
        )
    }

    fun parseDays(xml: String): List<AemetDay> = days(root(xml)).mapNotNull { (date, day) ->
        val temperature = day.child("temperatura") ?: return@mapNotNull null
        val wind = day.children("viento").filter { it.child("velocidad")?.number() != null }
        val strongest = wind.firstOrNull { it.getAttribute("periodo") in WHOLE_DAY } ?: wind.maxByOrNull { it.child("velocidad")?.number() ?: 0.0 }
        val chances = day.children("prob_precipitacion")
        AemetDay(
            date = date,
            highC = temperature.child("maxima")?.number() ?: return@mapNotNull null,
            lowC = temperature.child("minima")?.number() ?: return@mapNotNull null,
            condition = conditionFor(day.children("estado_cielo").forWholeDay()?.value().orEmpty()),
            chanceOfRain = (chances.firstOrNull { it.getAttribute("periodo") in WHOLE_DAY }?.number() ?: chances.mapNotNull { it.number() }.maxOrNull() ?: 0.0).toInt(),
            windKph = strongest?.child("velocidad")?.number(),
            windDirectionDeg = strongest?.child("direccion")?.value()?.let(DIRECTIONS::get),
            uvIndex = day.child("uv_max")?.number(),
        )
    }

    // The first digit is what falls and the second how cloudy it is. An n is added at night.
    fun conditionFor(code: String): WeatherCondition = when (code.removeSuffix("n").toIntOrNull()) {
        11 -> WeatherCondition.CLEAR
        12, 13, 17 -> WeatherCondition.PARTLY_CLOUDY
        14, 15, 16 -> WeatherCondition.CLOUDY
        in 20..29 -> WeatherCondition.RAIN
        in 30..39, in 70..79 -> WeatherCondition.SNOW
        in 40..49 -> WeatherCondition.DRIZZLE
        in 50..69 -> WeatherCondition.THUNDERSTORM
        81, 82, 83 -> WeatherCondition.FOG
        else -> WeatherCondition.UNKNOWN
    }

    private class RainChance(val from: Long, val until: Long, val percent: Int)

    private fun hours(date: LocalDate, day: Element, zone: ZoneId, chances: List<RainChance>): List<AemetHour> {
        val temperatures = day.byHour("temperatura")
        val feels = day.byHour("sens_termica")
        val skies = day.byHour("estado_cielo")
        val humidity = day.byHour("humedad_relativa")
        val winds = day.byHour("viento")
        val gusts = day.byHour("racha_max")
        val rain = day.byHour("precipitacion")
        return temperatures.mapNotNull { (hour, element) ->
            val time = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
            val sky = skies[hour]
            val code = sky?.value().orEmpty()
            AemetHour(
                timeMillis = time,
                tempC = element.number() ?: return@mapNotNull null,
                feelsLikeC = feels[hour]?.number(),
                condition = conditionFor(code),
                description = sky?.getAttribute("descripcion")?.trim().orEmpty(),
                isDay = !code.endsWith("n"),
                humidity = humidity[hour]?.number()?.toInt(),
                windKph = winds[hour]?.child("velocidad")?.number(),
                windDirectionDeg = winds[hour]?.child("direccion")?.value()?.let(DIRECTIONS::get),
                gustKph = gusts[hour]?.number(),
                precipitationMm = rain[hour]?.let { if (it.value() == TRACE) 0.0 else it.number() },
                chanceOfRain = chances.firstOrNull { time >= it.from && time < it.until }?.percent ?: 0,
            )
        }
    }

    // Given for spans such as "0713", the last of which, "1901", ends on the next day.
    private fun rainChances(date: LocalDate, day: Element, zone: ZoneId): List<RainChance> = day.children("prob_precipitacion").mapNotNull { element ->
        val span = element.getAttribute("periodo").takeIf { it.length == 4 } ?: return@mapNotNull null
        val from = span.take(2).toIntOrNull()?.takeIf { it in 0..23 } ?: return@mapNotNull null
        val until = span.drop(2).toIntOrNull()?.takeIf { it in 0..23 } ?: return@mapNotNull null
        val lastDate = if (until <= from) date.plusDays(1) else date
        RainChance(
            from = date.atTime(from, 0).atZone(zone).toInstant().toEpochMilli(),
            until = lastDate.atTime(until, 0).atZone(zone).toInstant().toEpochMilli(),
            percent = element.number()?.toInt() ?: return@mapNotNull null,
        )
    }

    // What is left of today has no value for the whole day, only for its parts.
    private fun List<Element>.forWholeDay(): Element? {
        val filled = filter { it.value().isNotEmpty() }
        return filled.firstOrNull { it.getAttribute("periodo") in WHOLE_DAY }
            ?: PARTS_OF_DAY.firstNotNullOfOrNull { part -> filled.firstOrNull { it.getAttribute("periodo") == part } }
    }

    private fun root(xml: String): Element = try {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isExpandEntityReferences = false
        }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        builder.parse(InputSource(StringReader(xml))).documentElement
    } catch (e: SAXException) {
        throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
    } catch (e: IOException) {
        throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
    }

    private fun days(root: Element): List<Pair<LocalDate, Element>> = root.child("prediccion")?.children("dia").orEmpty().mapNotNull { day ->
        try {
            LocalDate.parse(day.getAttribute("fecha").take(10)) to day
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun clock(date: LocalDate, value: String, zone: ZoneId): Long? = try {
        date.atTime(LocalTime.parse(value)).atZone(zone).toInstant().toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }

    private fun Element.children(name: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == name }

    private fun Element.child(name: String): Element? = children(name).firstOrNull()

    private fun Element.byHour(name: String): Map<Int, Element> =
        children(name).mapNotNull { element -> element.getAttribute("periodo").toIntOrNull()?.takeIf { it in 0..23 }?.let { it to element } }.toMap()

    private fun Element.value(): String = textContent.orEmpty().trim()

    private fun Element.number(): Double? = value().toDoubleOrNull()
}
