package com.sameerasw.overcast.weather.model

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.sameerasw.overcast.R
import java.util.Locale

// The first match wins, so the more specific hazards come first and plain wind and storm last.
@Keep
enum class AlertKind(@param:DrawableRes val iconRes: Int, private val awarenessTypes: Set<Int>, words: String) {
    EARTHQUAKE(R.drawable.rounded_radar_24, emptySet(), "earthquake|seismic"),
    TORNADO(R.drawable.rounded_tornado_24, emptySet(), "tornado|waterspout|trąb|смерч|龙卷|龍捲"),
    COASTAL(
        R.drawable.rounded_waves_24,
        setOf(7),
        "storm ?surge|coastal|\\bsurf\\b|rip current|tsunami|high waves|sturmflut|submersion|oleaje|costero|ressaca|mareggiat|风暴潮|風暴潮|海浪",
    ),
    HURRICANE(R.drawable.rounded_cyclone_24, emptySet(), "hurricane|tropical|typhoon|cyclon|cicl[oó]n|hurac[aá]n|furac[aã]o|ураган|台风|颱風"),
    AVALANCHE(R.drawable.rounded_landslide_24, setOf(9), "avalanch|landslide|mudslide|lawin|valang|snøskred|lavin|лавин"),
    FIRE(R.drawable.rounded_local_fire_department_24, setOf(8), "\\bfire|wildfire|red flag|waldbrand|incend|pożar|пожар|пожеж|火险|火險"),
    WINTER(
        R.drawable.rounded_weather_snowy_24,
        setOf(2),
        "snow|\\bice\\b|\\bicy|\\bicing|winter|blizzard|sleet|freezing (rain|drizzle|spray)|schnee|glätte|glatteis|neige|verglas|nieve|nevad|" +
            "\\bneve|ghiacc|śnieg|oblodz|zawie|zamie|гололед|гололёд|ожелед|снег|снеж|сніг|метел|snø|snö|雪|结冰|結冰",
    ),
    THUNDERSTORM(
        R.drawable.rounded_thunderstorm_24,
        setOf(3),
        "thunder|lightning|\\bhail|gewitter|hagel|orage|grêle|tormenta|granizo|tempestade|trovoad|temporal|burz|гроз|petir|καταιγ|καταγ|雷|冰雹",
    ),
    FLOOD(
        R.drawable.rounded_flood_24,
        setOf(11, 12),
        "flood|hochwasser|überschwemm|inond|\\bcrue|inundac|inundaç|enchente|alluvion|powód|powodz|wezbra|паводок|паводк|наводн|повін|flom|översvämn|洪",
    ),
    DUST(R.drawable.rounded_blur_on_24, emptySet(), "\\bdust|\\bsand|\\bhaze|\\bsmoke|\\bash\\b|brume.s[eè]che|polvo|poeira|polver|calima|пыл|沙|霾"),
    FOG(R.drawable.rounded_foggy_24, setOf(4), "fog|\\bmist\\b|nebel|brouillard|brume|niebla|nevoeiro|neblina|nebbia|mgł|туман|tåke|dimma|rūk|雾|霧"),
    RAIN(R.drawable.rounded_rainy_heavy_24, setOf(10), "\\brain|shower|regen|pluie|lluvia|chuva|piogg|deszcz|дожд|дощ|ливн|злив|regn|βροχ|hujan|雨"),
    HEAT(R.drawable.rounded_thermostat_24, setOf(5), "\\bheat|\\bhot\\b|high temp|hitze|canicule|chaleur|calor|t[eé]rmica elevada|\\bcaldo|upał|жар|спек|高温|高溫"),
    COLD(
        R.drawable.rounded_ac_unit_24,
        setOf(6),
        "\\bcold|frost|freez|chill|low temp|kälte|grand froid|\\bfr[ií]o\\b|geada|helada|\\bgelo|mróz|mroz|мороз|заморозк|寒|低温|低溫|霜",
    ),
    WIND(
        R.drawable.rounded_air_24,
        setOf(1),
        "wind|gale|squall|gust|storm|small craft|sturm|\\bvent|tempête|rafale|viento|vento|vendaval|wiatr|wichur|ветер|ветр|вітер|вітр|шквал|шторм|" +
            "kuling|vjetar|大风|大風",
    ),
    OTHER(R.drawable.rounded_warning_24, emptySet(), ""),
    ;

    private val pattern = Regex(words)

    companion object {
        fun fromText(text: String): AlertKind {
            val lower = text.lowercase(Locale.ROOT)
            return entries.firstOrNull { it != OTHER && it.pattern.containsMatchIn(lower) } ?: OTHER
        }

        // Meteoalarm offices tag warnings with a number and a name, such as "3; Thunderstorm".
        fun fromAwarenessType(value: String): AlertKind? =
            value.substringBefore(';').trim().toIntOrNull()?.let { type -> entries.firstOrNull { type in it.awarenessTypes } }
    }
}
