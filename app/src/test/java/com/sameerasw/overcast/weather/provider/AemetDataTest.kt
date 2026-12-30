package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.weather.model.WeatherCondition
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AemetDataTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 12, 30)

    private val hours = """<?xml version='1.0' encoding='ISO-8859-15'?><root id="25243"><provincia>Lleida</provincia><prediccion>
        <dia fecha="2026-12-30" orto="08:26" ocaso="17:32">
        <estado_cielo periodo="22" descripcion="Cubierto con nieve">36n</estado_cielo><estado_cielo periodo="23" descripcion="Niebla ">81n</estado_cielo>
        <precipitacion periodo="22">0.5</precipitacion><precipitacion periodo="23">Ip</precipitacion>
        <prob_precipitacion periodo="1319">5</prob_precipitacion><prob_precipitacion periodo="1901">95</prob_precipitacion>
        <temperatura periodo="22">-1</temperatura><temperatura periodo="23">0</temperatura><sens_termica periodo="22">-4</sens_termica>
        <humedad_relativa periodo="22">90</humedad_relativa>
        <viento periodo="22"><direccion>NO</direccion><velocidad>10</velocidad></viento><viento periodo="23"><direccion>C</direccion><velocidad>0</velocidad></viento>
        </dia><dia fecha="2026-12-31" orto="08:26" ocaso="17:33">
        <estado_cielo periodo="00" descripcion="Despejado">11n</estado_cielo><estado_cielo periodo="01" descripcion="Despejado">11n</estado_cielo>
        <estado_cielo periodo="02" descripcion="Despejado">11n</estado_cielo><prob_precipitacion periodo="0107">20</prob_precipitacion>
        <temperatura periodo="00">1</temperatura><temperatura periodo="01">1</temperatura></dia></prediccion></root>"""

    private val days = """<root><prediccion><dia fecha="2026-12-30">
        <prob_precipitacion periodo="00-24"/><prob_precipitacion periodo="12-18">30</prob_precipitacion><prob_precipitacion periodo="18-24">95</prob_precipitacion>
        <estado_cielo periodo="00-24" descripcion=""/><estado_cielo periodo="12-24" descripcion="Cubierto con nieve">36</estado_cielo>
        <viento periodo="00-24"><direccion></direccion><velocidad></velocidad></viento><viento periodo="12-18"><direccion>S</direccion><velocidad>15</velocidad></viento>
        <temperatura><maxima>11</maxima><minima>0</minima></temperatura><uv_max>1</uv_max></dia>
        <dia fecha="2027-01-05"><prob_precipitacion>80</prob_precipitacion><estado_cielo descripcion="Cubierto con lluvia">26</estado_cielo>
        <viento><direccion>N</direccion><velocidad>5</velocidad></viento><temperatura><maxima>8</maxima><minima>2</minima></temperatura></dia>
        <dia fecha="2027-01-06"><temperatura><maxima></maxima><minima></minima></temperatura></dia></prediccion></root>"""

    private fun at(day: LocalDate, hour: Int, zone: ZoneId = madrid) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun hoursKeepTheirValues() {
        val parsed = AemetData.parseHours(hours, madrid)
        assertEquals("Lleida", parsed.province)
        assertEquals(listOf(at(date, 22), at(date, 23), at(date.plusDays(1), 0), at(date.plusDays(1), 1)), parsed.hours.map { it.timeMillis })
        val first = parsed.hours.first()
        assertEquals(WeatherCondition.SNOW, first.condition)
        assertFalse(first.isDay)
        assertEquals(-4.0, first.feelsLikeC!!, 0.0)
        assertEquals(315.0, first.windDirectionDeg!!, 0.0)
        assertEquals(0.5, first.precipitationMm!!, 0.0)
    }

    @Test
    fun tracesOfRainAndCalmWindAreNotErrors() {
        val late = AemetData.parseHours(hours, madrid).hours[1]
        assertEquals(0.0, late.precipitationMm!!, 0.0)
        assertNull(late.windDirectionDeg)
        assertEquals("Niebla", late.description)
    }

    @Test
    fun rainChanceCarriesOnPastMidnight() {
        assertEquals(listOf(95, 95, 95, 20), AemetData.parseHours(hours, madrid).hours.map { it.chanceOfRain })
    }

    @Test
    fun todayUsesThePartsThatAreLeft() {
        val parsed = AemetData.parseDays(days)
        assertEquals(listOf(date, LocalDate.of(2027, 1, 5)), parsed.map { it.date })
        assertEquals(WeatherCondition.SNOW, parsed[0].condition)
        assertEquals(95, parsed[0].chanceOfRain)
        assertEquals(180.0, parsed[0].windDirectionDeg!!, 0.0)
        assertEquals(WeatherCondition.RAIN, parsed[1].condition)
        assertNull(parsed[1].uvIndex)
    }

    @Test
    fun snapshotStartsAtTheCurrentHour() {
        val now = at(date, 23) + 30 * 60_000L
        val snapshot = AemetProvider.snapshot("Vielha", AemetData.parseHours(hours, madrid), AemetData.parseDays(days), madrid, now) { it.description }
        assertEquals(0.0, snapshot.tempC, 0.0)
        assertEquals("Niebla", snapshot.conditionText)
        assertEquals(11.0, snapshot.highC, 0.0)
        assertEquals(3, snapshot.hourly.size)
        assertEquals("Europe/Madrid", snapshot.zoneId)
        assertThrows(WeatherProviderException::class.java) {
            AemetProvider.snapshot("Vielha", AemetData.parseHours(hours, madrid), AemetData.parseDays(days), madrid, at(date.plusDays(9), 0)) { "" }
        }
    }

    @Test
    fun canaryIslandsHaveTheirOwnTime() {
        assertEquals("Atlantic/Canary", AemetData.zoneOf("35016").id)
        assertEquals("Atlantic/Canary", AemetData.zoneOf("38038").id)
        assertEquals("Europe/Madrid", AemetData.zoneOf("51001").id)
    }

    @Test
    fun brokenFilesAreReported() {
        assertThrows(WeatherProviderException::class.java) { AemetData.parseDays("<html><p></html>") }
    }

    @Test
    fun spainIsToldApartFromItsNeighbours() {
        listOf(40.42 to -3.7, 41.39 to 2.17, 42.05 to -8.64, 38.88 to -6.97, 42.43 to 1.93, 39.57 to 2.65, 28.12 to -15.43, 35.89 to -5.32, 35.29 to -2.94)
            .forEach { (latitude, longitude) -> assertTrue("$latitude,$longitude", SpainArea.contains(latitude, longitude)) }
        listOf(38.72 to -9.14, 41.15 to -8.61, 37.02 to -7.93, 42.51 to 1.52, 43.48 to -1.56, 42.7 to 2.9, 35.77 to -5.8, 32.65 to -16.9)
            .forEach { (latitude, longitude) -> assertFalse("$latitude,$longitude", SpainArea.contains(latitude, longitude)) }
    }
}
