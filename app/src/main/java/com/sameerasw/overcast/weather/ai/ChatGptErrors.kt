package com.sameerasw.overcast.weather.ai

import org.json.JSONObject

/** Error codes from https://developers.openai.com/siwc/token-sharing-open-source/errors-and-recovery */
internal object ChatGptErrors {
    private val UNUSABLE_REFRESH_TOKEN = setOf(
        "invalid_grant",
        "invalid_refresh_token",
        "token_expired",
        "refresh_token_expired",
        "refresh_token_invalidated",
        "refresh_token_reused",
    )
    private val MISSING_GRANT = setOf(
        "chatpass_v2_scope_not_authorized",
        "chatpass_v2_invalid_authorization_context",
    )

    // AUTHENTICATION drops the saved session, so only codes that say the token is dead may map to it.
    fun token(status: Int, body: String): AiException.Reason = when {
        code(body) in UNUSABLE_REFRESH_TOKEN -> AiException.Reason.AUTHENTICATION
        status == 429 -> AiException.Reason.RATE_LIMITED
        else -> AiException.Reason.UNAVAILABLE
    }

    fun api(status: Int, body: String): AiException.Reason {
        val code = code(body)
        return when {
            code.contains("usage_limit") || status == 429 -> AiException.Reason.RATE_LIMITED
            status == 401 || code in MISSING_GRANT -> AiException.Reason.AUTHENTICATION
            status == 404 || code == "model_not_found" || param(body) == "model" -> AiException.Reason.MODEL_NOT_FOUND
            status in 500..599 -> AiException.Reason.UNAVAILABLE
            else -> AiException.Reason.BAD_RESPONSE
        }
    }

    private fun json(body: String): JSONObject? = runCatching { JSONObject(body) }.getOrNull()

    private fun code(body: String): String {
        val json = json(body) ?: return ""
        val error = json.optJSONObject("error") ?: return json.optString("error").ifBlank { json.optString("code") }
        return error.optString("code").ifBlank { error.optString("type") }
    }

    private fun param(body: String): String = json(body)?.optJSONObject("error")?.optString("param").orEmpty()
}
