package com.sameerasw.overcast.weather.ai

import com.sameerasw.overcast.weather.ai.AiException.Reason
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatGptErrorsTest {
    private fun error(code: String, param: String = "") = """{"error":{"code":"$code","param":"$param"}}"""

    @Test fun deadRefreshTokensNeedANewSignIn() {
        assertEquals(Reason.AUTHENTICATION, ChatGptErrors.token(400, """{"error":"invalid_grant"}"""))
        assertEquals(Reason.AUTHENTICATION, ChatGptErrors.token(401, error("refresh_token_reused")))
        assertEquals(Reason.AUTHENTICATION, ChatGptErrors.token(400, """{"error":"refresh_token_expired"}"""))
    }

    @Test fun blockedRefreshesKeepTheSession() {
        assertEquals(Reason.UNAVAILABLE, ChatGptErrors.token(403, "<html>Blocked</html>"))
        assertEquals(Reason.UNAVAILABLE, ChatGptErrors.token(400, ""))
        assertEquals(Reason.UNAVAILABLE, ChatGptErrors.token(401, """{"error":"invalid_client"}"""))
        assertEquals(Reason.UNAVAILABLE, ChatGptErrors.token(503, ""))
        assertEquals(Reason.RATE_LIMITED, ChatGptErrors.token(429, ""))
    }

    @Test fun onlyAccountProblemsAskForASignIn() {
        assertEquals(Reason.AUTHENTICATION, ChatGptErrors.api(401, """{"detail":"Unauthorized"}"""))
        assertEquals(Reason.AUTHENTICATION, ChatGptErrors.api(403, error("chatpass_v2_scope_not_authorized")))
        assertEquals(Reason.BAD_RESPONSE, ChatGptErrors.api(403, error("subscription_sharing_user_not_eligible")))
        assertEquals(Reason.BAD_RESPONSE, ChatGptErrors.api(403, """{"detail":"Region not supported"}"""))
    }

    @Test fun modelProblemsAreNamed() {
        assertEquals(Reason.MODEL_NOT_FOUND, ChatGptErrors.api(400, error("subscription_sharing_unsupported_capability", "model")))
        assertEquals(Reason.MODEL_NOT_FOUND, ChatGptErrors.api(404, ""))
        assertEquals(Reason.BAD_RESPONSE, ChatGptErrors.api(400, error("subscription_sharing_unsupported_capability", "reasoning")))
    }

    @Test fun limitsAndOutages() {
        assertEquals(Reason.RATE_LIMITED, ChatGptErrors.api(429, error("subscription_sharing_usage_limit_exceeded")))
        assertEquals(Reason.UNAVAILABLE, ChatGptErrors.api(503, error("subscription_sharing_usage_unavailable")))
    }
}
