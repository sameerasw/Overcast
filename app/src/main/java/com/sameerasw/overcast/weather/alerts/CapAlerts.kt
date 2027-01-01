package com.sameerasw.overcast.weather.alerts

import com.sameerasw.overcast.weather.model.AlertKind
import com.sameerasw.overcast.weather.model.AlertLevel
import com.sameerasw.overcast.weather.model.AlertSeverity
import com.sameerasw.overcast.weather.model.WeatherAlert
import java.io.StringReader
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos
import kotlin.math.hypot
import org.w3c.dom.Element
import org.xml.sax.InputSource

internal class CapMessage(
    val identifier: String,
    val current: Boolean,
    val replaces: Set<String>,
    val infos: List<CapInfo>,
)

internal class CapInfo(
    val language: String,
    val event: String,
    val headline: String,
    val description: String,
    val severity: AlertSeverity,
    val startsMillis: Long?,
    val expiresMillis: Long?,
    val source: String?,
    val awarenessType: String?,
    val awarenessLevel: String?,
    val aboutWeather: Boolean,
    val areas: List<CapArea>,
)

internal sealed interface CapArea {
    fun contains(latitude: Double, longitude: Double): Boolean
}

internal class CapPolygon(private val points: List<Pair<Double, Double>>) : CapArea {
    override fun contains(latitude: Double, longitude: Double): Boolean {
        var inside = false
        var previous = points.last()
        for (point in points) {
            val (lat, lon) = point
            val (previousLat, previousLon) = previous
            if ((lat > latitude) != (previousLat > latitude) &&
                longitude < (previousLon - lon) * (latitude - lat) / (previousLat - lat) + lon
            ) {
                inside = !inside
            }
            previous = point
        }
        return inside
    }
}

internal class CapCircle(private val latitude: Double, private val longitude: Double, private val radiusKm: Double) : CapArea {
    override fun contains(latitude: Double, longitude: Double): Boolean {
        if (radiusKm < 0.0 || !radiusKm.isFinite()) return false
        val north = (latitude - this.latitude) * KM_PER_DEGREE
        val deltaLon = ((longitude - this.longitude + 540.0) % 360.0) - 180.0
        val east = deltaLon * KM_PER_DEGREE * cos(Math.toRadians(latitude))
        return hypot(north, east) <= radiusKm
    }

    private companion object {
        const val KM_PER_DEGREE = 111.2
    }
}

// https://docs.oasis-open.org/emergency/cap/v1.2/CAP-v1.2.html
internal object CapAlerts {
    private const val DEFAULT_LANGUAGE = "en-US"
    private val WHITESPACE = Regex("\\s+")

    fun parse(xml: String): CapMessage? {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
        }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        val alert = builder.parse(InputSource(StringReader(xml))).documentElement
        val identifier = alert.text("identifier") ?: return null
        val type = alert.text("msgType")
        return CapMessage(
            identifier = identifier,
            current = alert.text("status") == "Actual" && (type == "Alert" || type == "Update"),
            replaces = alert.text("references").orEmpty().split(WHITESPACE).mapNotNull { it.split(',').getOrNull(1) }.toSet() - identifier,
            infos = alert.children("info").map(::parseInfo),
        )
    }

    fun select(messages: List<CapMessage>, latitude: Double, longitude: Double, locale: Locale, now: Long): List<WeatherAlert> {
        val replaced = messages.flatMap { it.replaces }.toSet()
        return messages
            .filter { it.current && it.identifier !in replaced }
            // Some offices send every language as its own message under one identifier.
            .groupBy { it.identifier }
            .flatMap { (identifier, translations) ->
                val infos = translations.flatMap { it.infos }.filter { info ->
                    info.aboutWeather && info.event.isNotEmpty() && (info.expiresMillis ?: 0L) > now &&
                        (info.areas.isEmpty() || info.areas.any { it.contains(latitude, longitude) })
                }
                val language = bestLanguage(infos.map { it.language }.distinct(), locale)
                infos.filter { it.language == language }.map { info ->
                    val versions = versionsOf(info, infos)
                    WeatherAlert(
                        id = "$identifier:${info.event}:${info.startsMillis}".hashCode().toString(),
                        event = info.event,
                        headline = info.headline.ifEmpty { info.event },
                        severity = info.severity,
                        description = info.description,
                        effectiveMillis = info.startsMillis,
                        expiresMillis = info.expiresMillis,
                        source = info.source,
                        knownKind = kindOf(versions),
                        knownLevel = levelOf(versions),
                    )
                }
            }
            .distinctBy { listOf(it.event, it.severity, it.effectiveMillis, it.expiresMillis) }
    }

    // A name we can't read is often clear in one of the warning's other languages.
    private fun versionsOf(info: CapInfo, all: List<CapInfo>): List<CapInfo> =
        listOf(info) + all.filter { it.startsMillis == info.startsMillis && it.expiresMillis == info.expiresMillis && it.severity == info.severity }

    private fun kindOf(versions: List<CapInfo>): AlertKind? =
        versions.firstNotNullOfOrNull { it.awarenessType?.let(AlertKind::fromAwarenessType) }
            ?: versions.firstNotNullOfOrNull { version -> AlertKind.fromText(version.event).takeIf { it != AlertKind.OTHER } }

    private fun levelOf(versions: List<CapInfo>): AlertLevel? =
        versions.firstNotNullOfOrNull { it.awarenessLevel?.let(AlertLevel::fromAwarenessLevel) }
            ?: versions.firstNotNullOfOrNull { AlertLevel.fromText(it.headline) ?: AlertLevel.fromText(it.event) }

    internal fun bestLanguage(tags: List<String>, locale: Locale): String? {
        fun closest(language: String) = tags.filter { languageOf(it) == language }.minByOrNull { it.length }
        return tags.firstOrNull { it.equals(locale.toLanguageTag(), ignoreCase = true) }
            ?: closest(languageOf(locale.toLanguageTag()))
            ?: closest("en")
            ?: tags.firstOrNull()
    }

    private fun languageOf(tag: String): String = when (val language = Locale.forLanguageTag(tag.replace('_', '-')).language) {
        "nb", "nn" -> "no"
        else -> language
    }

    private fun parseInfo(info: Element) = CapInfo(
        language = info.text("language") ?: DEFAULT_LANGUAGE,
        event = info.text("event").orEmpty(),
        headline = info.text("headline").orEmpty(),
        description = listOfNotNull(info.text("description"), info.text("instruction")).joinToString("\n\n"),
        severity = when (info.text("severity")?.lowercase(Locale.ROOT)) {
            "minor" -> AlertSeverity.MINOR
            "moderate" -> AlertSeverity.MODERATE
            "severe" -> AlertSeverity.SEVERE
            "extreme" -> AlertSeverity.EXTREME
            else -> AlertSeverity.UNKNOWN
        },
        startsMillis = info.time("onset") ?: info.time("effective"),
        expiresMillis = info.time("expires"),
        source = info.text("senderName"),
        awarenessType = info.parameter("awareness_type"),
        awarenessLevel = info.parameter("awareness_level"),
        aboutWeather = info.children("category").any { it.textContent.trim() == "Met" } &&
            info.text("urgency") != "Past" &&
            info.children("responseType").none { it.textContent.trim() == "AllClear" },
        areas = info.children("area").flatMap { area ->
            area.children("polygon").mapNotNull { parsePolygon(it.textContent) } + area.children("circle").mapNotNull { parseCircle(it.textContent) }
        },
    )

    private fun parsePolygon(text: String): CapPolygon? =
        text.trim().split(WHITESPACE).mapNotNull(::parsePoint).takeIf { it.size >= 3 }?.let(::CapPolygon)

    private fun parseCircle(text: String): CapCircle? {
        val (center, radius) = text.trim().split(WHITESPACE).takeIf { it.size == 2 } ?: return null
        val (latitude, longitude) = parsePoint(center) ?: return null
        return CapCircle(latitude, longitude, radius.toDoubleOrNull() ?: return null)
    }

    private fun parsePoint(text: String): Pair<Double, Double>? {
        val latitude = text.substringBefore(',').toDoubleOrNull() ?: return null
        val longitude = text.substringAfter(',').toDoubleOrNull() ?: return null
        return latitude to longitude
    }

    private fun Element.children(name: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.localName == name }

    private fun Element.text(name: String): String? = children(name).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    private fun Element.parameter(name: String): String? =
        children("parameter").firstOrNull { it.text("valueName") == name }?.text("value")

    private fun Element.time(name: String): Long? = try {
        text(name)?.let { OffsetDateTime.parse(it).toInstant().toEpochMilli() }
    } catch (_: DateTimeException) {
        null
    }
}
