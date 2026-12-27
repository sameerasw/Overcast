package com.sameerasw.overcast.weather.ai

import org.junit.Assert.*
import org.junit.Test

class ChatGptReturnPageTest {
    @Test fun targetedLinksAreDifferentForTestAndRetail() {
        val retail = ChatGptReturnPage.returnLink("com.sameerasw.overcast")
        val test = ChatGptReturnPage.returnLink("com.sameerasw.overcast.debug")
        assertNotEquals(retail, test)
        assertEquals("intent://return#Intent;scheme=com.sameerasw.overcast.debug.oauth;package=com.sameerasw.overcast.debug;end", test)
    }
    @Test fun pageContainsAutomaticAndManualReturnWithoutOAuthParameters() {
        val html = ChatGptReturnPage.html("com.sameerasw.overcast.debug")
        assertTrue(html.contains("href=\"intent://return#Intent;"))
        assertTrue(html.contains("location.href=\"intent://return#Intent;"))
        assertFalse(html.contains("code="))
        assertFalse(html.contains("state="))
        assertFalse(html.contains("token="))
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsMalformedPackage() {
        ChatGptReturnPage.returnLink("foo;package=evil")
    }
}
