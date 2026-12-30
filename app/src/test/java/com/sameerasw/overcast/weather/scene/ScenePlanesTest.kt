package com.sameerasw.overcast.weather.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScenePlanesTest {
    private fun parsed(planes: String): List<Int>? {
        val layer = """{"alpha":1,"path":"M0,0 L1,0 L1,1 Z"}"""
        val scene = """{"id":"a","name":"a","country":"X","latitude":0,"longitude":0,"radiusKm":10,"scene":[$layer,$layer,$layer],"landmark":[$layer],"planes":$planes}"""
        return SceneCatalogData.parse("""{"format":1,"revision":1,"scenes":[$scene]}""")!!.scenes.single().planes
    }

    @Test fun darkerLayersStartNewPlanes() {
        assertEquals(listOf(1, 1, 1), planeSizes(listOf(0.35f, 0.6f, 1f)))
        assertEquals(listOf(1, 2, 1), planeSizes(listOf(0.35f, 0.6f, 0.61f, 1f)))
    }

    @Test fun fainterDetailsStayWithTheLayerBelow() {
        assertEquals(listOf(1, 2, 1, 1), planeSizes(listOf(0.22f, 0.38f, 0.13f, 0.58f, 1f)))
    }

    @Test fun depthsRunFromFarToNear() {
        assertEquals(listOf(0f, 0.5f, 1f), planeDepths(listOf(0.5f, 0.75f, 0.25f, 1f), listOf(1, 2, 1)))
        assertEquals(listOf(1f), planeDepths(listOf(0.35f, 1f), listOf(2)))
    }

    @Test fun groupingIsIgnoredUnlessItCoversEveryLayer() {
        assertEquals(listOf(1, 2), parsed("[1,2]"))
        assertNull(parsed("[1,1]"))
        assertNull(parsed("[0,3]"))
        assertNull(parsed("\"x\""))
    }

    @Test fun pathsSplitIntoTheirShapes() {
        assertEquals(listOf("M0,0 L1,0 Z", "M2,2 h1 v1 Z"), splitPath("M0,0 L1,0 Z M2,2 h1 v1 Z"))
    }

    @Test fun onlyWaterAtTheEndOfTheDrawingRunsOn() {
        fun place(water: String?) =
            PlaceScene("a", "a", "", 0.0, 0.0, 1.0, "", listOf(SceneLayer(1f, "M0,0 L1,0 Z", water = water)), emptyList())
        assertEquals(true, place("M1.1,128.3 L364.5,128.3 L364.5,140 L1.1,140 Z").waterRunsOn)
        assertEquals(false, place("M200,60 L300,60 L300,84.7 L200,84.7 Z").waterRunsOn)
        assertEquals(false, place(null).hasWater)
        assertEquals(false, place(null).waterRunsOn)
    }
}
