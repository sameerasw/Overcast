package com.sameerasw.overcast.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaleIconsTest {
    private fun icon(vararg argb: Long) = IntArray(argb.size) { argb[it].toInt() }

    @Test fun paleGreyIconsAreDarkened() {
        val tone = toneOnLight(icon(0xFFC8C8D4, 0xFFC8C8D4, 0x00000000))
        assertTrue(tone.brightness in 0.5f..0.75f)
        assertEquals(1f, tone.alpha, 0f)
    }

    @Test fun seeThroughIconsAreFilledIn() {
        assertEquals(2f, toneOnLight(icon(0x80FFFFFF, 0x80FFFFFF)).alpha, 0.02f)
    }

    @Test fun colourfulOrDarkIconsStayAsTheyAre() {
        assertEquals(IconTone.Unchanged, toneOnLight(icon(0xFFFFB31A, 0xFFFFB31A)))
        assertEquals(IconTone.Unchanged, toneOnLight(icon(0xFF1D5BD8, 0xFF1D5BD8)))
        assertEquals(IconTone.Unchanged, toneOnLight(icon(0xFF2B3A4A, 0xFFFFFFFF)))
        assertEquals(IconTone.Unchanged, toneOnLight(icon(0x00000000)))
    }
}
