package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.widget.StackPage.HOURLY
import com.sameerasw.overcast.weather.widget.StackPage.SUMMARY
import org.junit.Assert.assertEquals
import org.junit.Test

class StackPagesTest {
    private val hourlyOnly = StackPages(listOf(HOURLY), listOf(SUMMARY))

    @Test fun orderAndHiddenPagesSurviveSaving() {
        for (pages in listOf(StackPages.DEFAULT, StackPages(listOf(HOURLY, SUMMARY), emptyList()), hourlyOnly)) {
            assertEquals(pages, StackPages.decode(pages.encode()))
        }
    }

    @Test fun unknownAndMissingPagesAreHandled() {
        assertEquals(StackPages.DEFAULT, StackPages.decode(null))
        assertEquals(StackPages.DEFAULT, StackPages.decode("REMOVED|"))
        assertEquals(StackPages(listOf(HOURLY, SUMMARY), emptyList()), StackPages.decode("HOURLY|"))
        assertEquals(StackPages.DEFAULT, StackPages.decode("|SUMMARY,HOURLY"))
    }

    @Test fun pagesPastTheDividerAreHidden() {
        assertEquals(hourlyOnly, StackPages.from(listOf(HOURLY, null, SUMMARY)))
        assertEquals(StackPages.DEFAULT, StackPages.from(StackPages.DEFAULT.entries))
    }

    @Test fun onePageAlwaysStaysVisible() {
        assertEquals(hourlyOnly, StackPages.from(listOf(null, HOURLY, SUMMARY)))
        assertEquals(hourlyOnly, hourlyOnly.toggle(HOURLY))
        assertEquals(StackPages(listOf(HOURLY, SUMMARY), emptyList()), hourlyOnly.toggle(SUMMARY))
    }
}
