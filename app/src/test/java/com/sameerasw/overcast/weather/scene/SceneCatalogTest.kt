package com.sameerasw.overcast.weather.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SceneCatalogTest {
    private fun place(id: String, latitude: Double, longitude: Double, radiusKm: Double) =
        PlaceScene(id, id, "", latitude, longitude, radiusKm, "", emptyList(), emptyList())

    private fun entry(id: String, path: String = "M0,0 L1,0 L1,1 Z", latitude: Double = 0.0) =
        """{"id":"$id","name":"$id","country":"X","latitude":$latitude,"longitude":0,"radiusKm":10,"scene":[{"alpha":1,"path":"$path"}],"landmark":[{"alpha":1,"path":"M0,0 L1,0 L1,1 Z"}]}"""

    @Test fun closestCoveringPlaceWins() {
        val places = listOf(place("wide", 7.0, 80.0, 200.0), place("close", 7.5, 80.5, 30.0))
        assertEquals("close", places.nearestTo(7.55, 80.5)?.id)
        assertEquals("wide", places.nearestTo(6.9, 79.9)?.id)
    }

    @Test fun nothingMatchesOutsideEveryRadius() {
        assertNull(listOf(place("a", 51.5, -0.12, 30.0)).nearestTo(48.85, 2.35))
        assertNull(emptyList<PlaceScene>().nearestTo(0.0, 0.0))
    }

    @Test fun matchesAcrossTheDateLine() {
        assertEquals("fiji", listOf(place("fiji", -17.0, 179.95, 30.0)).nearestTo(-17.0, -179.95)?.id)
    }

    @Test fun brokenEntriesAreSkipped() {
        val json = """{"format":1,"revision":3,"scenes":[${entry("good")},${entry("empty", path = "")},${entry("lost", latitude = 120.0)},{"id":"bare"}]}"""
        val data = SceneCatalogData.parse(json)
        assertEquals(3, data?.revision)
        assertEquals(listOf("good"), data?.scenes?.map { it.id })
    }

    @Test fun unusableCataloguesAreRejected() {
        assertNull(SceneCatalogData.parse("<html></html>"))
        assertNull(SceneCatalogData.parse("""{"format":2,"revision":1,"scenes":[${entry("a")}]}"""))
        assertNull(SceneCatalogData.parse("""{"format":1,"revision":1,"scenes":[]}"""))
    }

    @Test fun splitCataloguesListTheirPacks() {
        val hash = "a".repeat(64)
        val data = SceneCatalogData.parse("""{"format":1,"revision":9,"packs":[{"file":"scenes-2.json","sha256":"$hash"}]}""")
        assertEquals(listOf(ScenePack("scenes-2.json", hash)), data?.packs)
        assertEquals(listOf("a", "b"), SceneCatalogData.parsePack("""{"scenes":[${entry("a")},${entry("b")}]}""")?.map { it.id })
    }

    @Test fun unsafePackNamesAreRejected() {
        val hash = "a".repeat(64)
        listOf("../scenes.json", "https://example.com/a.json", "a/b.json", "scenes.json?x=1").forEach {
            assertNull(it, SceneCatalogData.parse("""{"format":1,"revision":9,"scenes":[${entry("a")}],"packs":[{"file":"$it","sha256":"$hash"}]}"""))
        }
    }

    @Test fun bundledCatalogueIsComplete() {
        val file = listOf("src/main/assets/scenes.json", "app/src/main/assets/scenes.json").map(::File).first { it.exists() }
        val text = file.readText()
        val data = SceneCatalogData.parse(text)
        assertNotNull(data)
        assertEquals(Regex("\"id\":").findAll(text).count(), data!!.scenes.size)
        assertTrue(data.scenes.any { it.id == "colombo" })
    }

    @Test fun simulationIdsRoundTrip() {
        val places = listOf(place("colombo", 6.9, 79.8, 25.0))
        assertEquals(LocationScene.Place(places[0]), LocationScene.simulated(LocationScene.simulationId(places[0]), places))
        assertEquals(LocationScene.Generic(SceneType.CITY), LocationScene.simulated("CITY", places))
        assertNull(LocationScene.simulated("place:gone", places))
    }
}
