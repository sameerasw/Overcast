package com.sameerasw.overcast.weather.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ChatGptSessionTest {
    private val delta = """data: {"type":"response.output_text.delta","delta":"Sunny"}"""
    private val completed = """data: {"type":"response.completed"}"""
    @Test fun chatGptIsAvailableInEveryDistribution() {
        assertEquals(listOf("off", "ondevice", "chatgpt", "gemini", "openai", "openrouter"),
            AiProviders.all.map { it.id })
        assertEquals(AiProviders.chatgpt, AiProviders.byId(AiProviders.CHATGPT_ID))
        assertEquals(false, AiProviders.chatgpt.requiresApiKey)
    }
    @Test fun completedStream() {
        assertEquals("Sunny", ChatGptSession.parseStream("$delta\n\n$completed\n\n"))
    }
    @Test fun partialStreamRejected() {
        assertThrows(AiException::class.java) { ChatGptSession.parseStream("$delta\n\n") }
    }
    @Test fun usageLimitRejectedEvenAfterPartialText() {
        val failed = """data: {"type":"response.failed","response":{"error":{"code":"subscription_sharing_usage_limit_exceeded"}}}"""
        val error=assertThrows(AiException::class.java) { ChatGptSession.parseStream("$delta\n\n$failed\n\n") }
        assertEquals(AiException.Reason.RATE_LIMITED,error.reason)
    }
    @Test fun explicitIncompleteRejected() {
        assertThrows(AiException::class.java) { ChatGptSession.parseStream("""data: {"type":"response.incomplete"}""") }
    }
    @Test fun formEncodesRedirectExactly() {
        assertEquals("redirect_uri=http%3A%2F%2F127.0.0.1%3A1455%2Fauth%2Fcallback",
            ChatGptSession.form(mapOf("redirect_uri" to "http://127.0.0.1:1455/auth/callback")))
    }
}
