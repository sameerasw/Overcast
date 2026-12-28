package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.widget.StackPage.HOURLY
import com.sameerasw.overcast.weather.widget.StackPage.SUMMARY
import org.junit.Assert.assertEquals
import org.junit.Test

class StackPagesTest {
    private val hourlyOnly = StackPages(listOf(HOURLY), StackPage.entries - HOURLY)

    @Test fun currentWeatherComesFirst() {
        assertEquals(StackPage.SIMPLE, StackPages.DEFAULT.visible.first())
    }

    @Test fun orderAndHiddenPagesSurviveSaving() {
        for (pages in listOf(StackPages.DEFAULT, StackPages(StackPage.entries.reversed(), emptyList()), hourlyOnly)) {
            assertEquals(pages, StackPages.decode(pages.encode()))
        }
    }

    @Test fun pagesAddedLaterJoinTheEndOfTheirSection() {
        val (shown, hidden) = (StackPage.entries - setOf(SUMMARY, HOURLY)).partition { it.shownByDefault }
        assertEquals(StackPages(listOf(HOURLY, SUMMARY) + shown, hidden), StackPages.decode("HOURLY,SUMMARY|"))
        assertEquals(StackPages(listOf(HOURLY) + shown, listOf(SUMMARY) + hidden), StackPages.decode("HOURLY|SUMMARY"))
    }

    @Test fun unreadableChoicesFallBackToTheDefault() {
        assertEquals(StackPages.DEFAULT, StackPages.decode(null))
        assertEquals(StackPages.DEFAULT, StackPages.decode("REMOVED|"))
        assertEquals(StackPages.DEFAULT, StackPages.decode("|" + StackPage.entries.joinToString(",") { it.name }))
    }

    @Test fun pagesPastTheDividerAreHidden() {
        assertEquals(StackPages(listOf(HOURLY), listOf(SUMMARY)), StackPages.from(listOf(HOURLY, null, SUMMARY)))
        assertEquals(StackPages.DEFAULT, StackPages.from(StackPages.DEFAULT.entries))
    }

    @Test fun onePageAlwaysStaysVisible() {
        assertEquals(StackPages(listOf(HOURLY), listOf(SUMMARY)), StackPages.from(listOf(null, HOURLY, SUMMARY)))
        assertEquals(hourlyOnly, hourlyOnly.toggle(HOURLY))
        assertEquals(listOf(HOURLY, SUMMARY), hourlyOnly.toggle(SUMMARY).visible)
    }
}
