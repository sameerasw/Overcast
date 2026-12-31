package com.sameerasw.overcast.weather.alerts

import com.sameerasw.overcast.weather.model.AlertKind
import com.sameerasw.overcast.weather.model.AlertLevel
import com.sameerasw.overcast.weather.model.AlertSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

class CapAlertsTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()

    private fun info(
        event: String,
        language: String = "en",
        category: String = "Met",
        severity: String = "Severe",
        expires: String = "<expires>2026-12-24T23:59:00+05:30</expires>",
        polygon: String = "6,79 6,81 8,81 8,79 6,79",
    ) = "<info><language>$language</language><category>$category</category><event>$event</event><urgency>Expected</urgency>" +
        "<severity>$severity</severity><onset>2026-12-24T13:00:00+05:30</onset>$expires<senderName>Met Office</senderName>" +
        "<headline>$event warning</headline><area><areaDesc>Area</areaDesc><polygon>$polygon</polygon></area></info>"

    private fun message(id: String, vararg infos: String, type: String = "Alert", references: String = "") = CapAlerts.parse(
        """<?xml version='1.0' encoding='utf-8'?><alert xmlns="urn:oasis:names:tc:emergency:cap:1.2"><identifier>$id</identifier>""" +
            "<status>Actual</status><msgType>$type</msgType><references>$references</references>${infos.joinToString("")}</alert>",
    )!!

    private fun select(vararg messages: CapMessage, locale: Locale = Locale.ENGLISH) =
        CapAlerts.select(messages.toList(), 6.93, 79.86, locale, now)

    @Test fun readsAWarning() {
        val alert = select(message("1", info("Storm"))).single()
        assertEquals("Storm", alert.event)
        assertEquals("Storm warning", alert.headline)
        assertEquals("Met Office", alert.source)
        assertEquals(AlertSeverity.SEVERE, alert.severity)
        assertEquals(Instant.parse("2026-12-24T07:30:00Z").toEpochMilli(), alert.effectiveMillis)
        assertEquals(Instant.parse("2026-12-24T18:29:00Z").toEpochMilli(), alert.expiresMillis)
    }

    @Test fun leavesOutWarningsForSomewhereElse() {
        assertTrue(select(message("1", info("Storm", polygon = "10,79 10,81 12,81 12,79 10,79"))).isEmpty())
    }

    @Test fun leavesOutExpiredUndatedAndOtherHazards() {
        val expired = info("Old", expires = "<expires>2026-12-24T11:00:00-00:00</expires>")
        assertTrue(select(message("1", expired, info("Quake", category = "Geo"), info("Undated", expires = ""))).isEmpty())
    }

    @Test fun cancelledAndReplacedWarningsAreGone() {
        val first = message("1", info("Storm"))
        assertEquals(listOf("Flood"), select(first, message("2", info("Flood"), type = "Update", references = "a@b.c,1,2026-12-24T01:00:00+00:00")).map { it.event })
        assertTrue(select(first, message("3", info("Storm"), type = "Cancel", references = "a@b.c,0,2026-12-23T01:00:00+00:00 a@b.c,1,2026-12-24T01:00:00+00:00")).isEmpty())
    }

    @Test fun showsOneLanguage() {
        val separate = arrayOf(message("1", info("Storm", "en")), message("1", info("Tormenta", "es")))
        assertEquals(listOf("Storm"), select(*separate).map { it.event })
        assertEquals(listOf("Tormenta"), select(*separate, locale = Locale.forLanguageTag("es-MX")).map { it.event })
        val together = message("2", info("Sturm", "de-DE"), info("Storm", "en-GB"), info("Tempête", "fr"))
        assertEquals(listOf("Storm"), select(together, locale = Locale.JAPANESE).map { it.event })
        assertEquals(listOf("Sturm"), select(together, locale = Locale.GERMAN).map { it.event })
    }

    @Test fun norwegianTagsMatchEachOther() {
        assertEquals("no", CapAlerts.bestLanguage(listOf("en-GB", "no"), Locale.forLanguageTag("nb-NO")))
    }

    @Test fun circlesUseKilometres() {
        val circle = CapCircle(6.93, 79.86, 20.0)
        assertTrue(circle.contains(7.05, 79.9))
        assertTrue(!circle.contains(7.2, 79.86))
    }

    @Test fun circlesHandleAntimeridianAndRejectNegativeRadius() {
        val circle = CapCircle(0.0, 179.9, 30.0)
        assertTrue(circle.contains(0.0, -179.95))
        assertTrue(!CapCircle(0.0, 0.0, -10.0).contains(0.0, 0.0))
        assertTrue(!CapCircle(0.0, 0.0, Double.NaN).contains(0.0, 0.0))
    }

    @Test fun aCircleWithABadRadiusMatchesNowhere() {
        listOf("-10", "NaN", "Infinity").forEach { radius ->
            val storm = info("Storm").replace(Regex("<polygon>.*</polygon>"), "<circle>6.93,79.86 $radius</circle>")
            assertTrue(select(message("1", storm)).isEmpty())
        }
    }

    @Test fun findsTheLevelFromTheTagOrAnotherLanguage() {
        val tag = "<parameter><valueName>awareness_level</valueName><value>4; red; Extreme</value></parameter>"
        assertEquals(AlertLevel.RED, select(message("1", info("Wind").replace("<area>", "$tag<area>"))).single().level)
        val translated = message("2", info("Vent", "fr", severity = "Moderate"), info("Amber", "en", severity = "Moderate"))
        assertEquals(AlertLevel.ORANGE, select(translated, locale = Locale.FRENCH).single().level)
    }

    @Test fun findsTheKindFromTheTagOrAnotherLanguage() {
        val tag = "<parameter><valueName>awareness_type</valueName><value>3; Thunderstorm</value></parameter>"
        val tagged = info("Yellow Warning").replace("<area>", "$tag<area>")
        assertEquals(AlertKind.THUNDERSTORM, select(message("1", tagged)).single().kind)
        val translated = message("2", info("ගිගුරුම් සහිත වැසි", "si"), info("Thunderstorms", "en"))
        assertEquals(AlertKind.THUNDERSTORM, select(translated, locale = Locale.forLanguageTag("si-LK")).single().kind)
    }
}
