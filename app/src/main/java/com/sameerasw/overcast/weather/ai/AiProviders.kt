package com.sameerasw.overcast.weather.ai

import androidx.annotation.StringRes
import com.sameerasw.overcast.R

data class AiProvider(
    val id: String,
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String?,
    val signupUrl: String?,
    val needsBaseUrl: Boolean = false,
    val requiresApiKey: Boolean = true,
    @param:StringRes val descriptionRes: Int? = null,
) {
    val isOff: Boolean get() = id == AiProviders.OFF_ID
    val isChatGpt: Boolean get() = id == AiProviders.CHATGPT_ID
    val isOnDevice: Boolean get() = id == AiProviders.ON_DEVICE_ID
}

object AiProviders {
    const val CHATGPT_ID = "chatgpt"
    const val OFF_ID = "off"
    const val ON_DEVICE_ID = "ondevice"

    val off = AiProvider(
        id = OFF_ID,
        displayName = "",
        defaultModel = "",
        defaultBaseUrl = null,
        signupUrl = null,
    )
    val onDevice = AiProvider(
        id = ON_DEVICE_ID,
        displayName = "",
        defaultModel = "gemini-nano",
        defaultBaseUrl = null,
        signupUrl = null,
        requiresApiKey = false,
        descriptionRes = R.string.ai_about_ondevice,
    )
    val gemini = AiProvider(
        id = "gemini",
        displayName = "Gemini (AI Studio)",
        defaultModel = "gemini-3.5-flash-lite",
        defaultBaseUrl = null,
        signupUrl = "https://aistudio.google.com/apikey",
        descriptionRes = R.string.ai_about_gemini,
    )
    val openai = AiProvider(
        id = "openai",
        displayName = "OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
        signupUrl = "https://platform.openai.com/api-keys",
        descriptionRes = R.string.ai_about_openai,
        needsBaseUrl = true,
    )
    val openrouter = AiProvider(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultModel = "google/gemini-2.5-flash-lite",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        signupUrl = "https://openrouter.ai/keys",
        descriptionRes = R.string.ai_about_openrouter,
        needsBaseUrl = true,
    )

    val chatgpt = AiProvider(
        id = CHATGPT_ID,
        displayName = "ChatGPT",
        defaultModel = ChatGptSession.DEFAULT_MODEL,
        defaultBaseUrl = null,
        signupUrl = null,
        requiresApiKey = false,
        descriptionRes = R.string.ai_about_chatgpt,
    )

    val all: List<AiProvider> = listOf(off, onDevice) + (if (com.sameerasw.overcast.BuildConfig.PLAY_BUILD) emptyList() else listOf(chatgpt)) + listOf(gemini, openai, openrouter)

    fun byId(id: String?): AiProvider = all.firstOrNull { it.id == id } ?: off
}
