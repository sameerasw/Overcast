package com.sameerasw.overcast.weather

import java.text.Bidi
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalizedTest {
    private fun onScreen(text: String): String {
        val bidi = Bidi(text, Bidi.DIRECTION_RIGHT_TO_LEFT)
        val levels = ByteArray(text.length) { bidi.getLevelAt(it).toByte() }
        val order = arrayOfNulls<Any>(text.length)
        text.forEachIndexed { index, char -> order[index] = char }
        Bidi.reorderVisually(levels, 0, order, 0, order.size)
        return order.joinToString("").withoutIsolates()
    }

    @Test
    fun latinDigitsKeepTheSignOnTheRight() {
        listOf("25°", "-5°", "+1.5°", "-0.4°", "40%", "-10%").forEach { assertEquals(it, onScreen(isolateSigned(it, nativeDigits = false))) }
    }

    @Test
    fun arabicDigitsHaveTheSignOnTheLeft() {
        assertEquals("°٢٥", onScreen(isolateSigned("٢٥°", nativeDigits = true)))
        assertEquals("°-٥", onScreen(isolateSigned("-٥°", nativeDigits = true)))
    }

    @Test
    fun rangesAndDatesAreLeftAlone() {
        listOf("5-10", "2026-12-30", "A-1").forEach { assertEquals(it, isolateSigned(it, nativeDigits = false)) }
    }
}
