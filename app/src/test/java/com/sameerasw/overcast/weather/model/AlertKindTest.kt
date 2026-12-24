package com.sameerasw.overcast.weather.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AlertKindTest {
    private fun check(kind: AlertKind, vararg events: String) = events.forEach { assertEquals(it, kind, AlertKind.fromText(it)) }

    @Test fun readsEnglishNames() {
        check(AlertKind.TORNADO, "Tornado Warning")
        check(AlertKind.COASTAL, "Coastal Flood Advisory", "High Surf Warning", "Rip Current Statement", "STORMSURGE WARNING")
        check(AlertKind.HURRICANE, "Hurricane Watch", "Tropical Storm Warning")
        check(AlertKind.AVALANCHE, "Moderate avalanches warning")
        check(AlertKind.FIRE, "Red Flag Warning", "Fire Weather Watch")
        check(AlertKind.WINTER, "Winter Storm Warning", "Icy Road", "Snow-Icewarning", "Freezing Rain Advisory", "Ice Storm Warning")
        check(AlertKind.THUNDERSTORM, "Severe Thunderstorm warning", "Hail")
        check(AlertKind.FLOOD, "Flash Flood Warning", "Riverine Flood")
        check(AlertKind.DUST, "Dust Storm Warning")
        check(AlertKind.FOG, "Dense Fog Advisory", "Freezing Fog Advisory")
        check(AlertKind.RAIN, "Rainwarning", "Strong rainfall")
        check(AlertKind.HEAT, "Excessive Heat Warning", "Extreme high temperature")
        check(AlertKind.COLD, "Freeze Warning", "Wind Chill Warning", "Extreme Cold Watch")
        check(AlertKind.WIND, "Wind Advisory", "Gale Warning", "storm-force gusts", "Small Craft Advisory")
        check(AlertKind.OTHER, "Yellow Warning", "Special Weather Statement", "Training notice", "Air policy")
    }

    @Test fun readsOtherLanguages() {
        check(AlertKind.THUNDERSTORM, "Burze z gradem", "Tempestade", "Tormentas", "Chuva moderada a forte e trovoada", "Гроза", "雷雨大风")
        check(AlertKind.WINTER, "Oblodzenie", "Schneewarnung", "Giallo Neve-ghiaccio Allerta", "道路结冰", "Гололед")
        check(AlertKind.WIND, "Silny wiatr", "Vigilance jaune vent-violent", "Viento", "Kuling", "Шквалы сильного ветра", "大风")
        check(AlertKind.HEAT, "Upał", "Onda de Calor", "Vague de chaleur", "SENSACIÓN TÉRMICA ELEVADA")
        check(AlertKind.COLD, "Silny mróz", "Grand froid", "Geada")
        check(AlertKind.FOG, "Gęsta mgła", "Туман", "Aviso de nieblas de nivel amarillo", "大雾")
        check(AlertKind.RAIN, "Intensywne opady deszczu", "Regenwarnung", "Fortes pluies", "Chuvas Intensas")
        check(AlertKind.DUST, "Brume-Seche")
    }

    @Test fun readsAwarenessTypes() {
        assertEquals(AlertKind.WIND, AlertKind.fromAwarenessType("1; Wind"))
        assertEquals(AlertKind.FLOOD, AlertKind.fromAwarenessType("12; rain-flood"))
        assertEquals(null, AlertKind.fromAwarenessType("unknown"))
    }
}
