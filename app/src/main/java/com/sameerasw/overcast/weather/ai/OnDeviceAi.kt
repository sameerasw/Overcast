package com.sameerasw.overcast.weather.ai

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

object OnDeviceAi {
    private const val TAG = "OnDeviceAi"
    private const val CHECK_ATTEMPTS = 3
    private const val RETRY_DELAY_MS = 600L

    @Volatile private var supported: Boolean? = null

    fun isSupportedCached(): Boolean? = supported

    suspend fun isSupported(): Boolean {
        supported?.let { return it }
        return withContext(Dispatchers.IO) {
            repeat(CHECK_ATTEMPTS) { attempt ->
                var client: GenerativeModel? = null
                val status = try {
                    client = Generation.getClient()
                    client.checkStatus()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "checkStatus failed (attempt ${attempt + 1})", e)
                    null
                } finally {
                    client?.close()
                }
                if (status != null) {
                    val result = status == FeatureStatus.AVAILABLE || status == FeatureStatus.DOWNLOADABLE || status == FeatureStatus.DOWNLOADING
                    supported = result
                    return@withContext result
                }
                if (attempt < CHECK_ATTEMPTS - 1) delay(RETRY_DELAY_MS)
            }
            false
        }
    }

    suspend fun generate(prompt: String, creativity: Float = 0.6f): String = withContext(Dispatchers.IO) {
        val client = Generation.getClient()
        try {
            ensureModel(client)
            val request = generateContentRequest(TextPart(prompt)) {
                temperature = creativity
                maxOutputTokens = 256
            }
            val response = client.generateContent(request)
            response.candidates.firstOrNull()?.text?.trim()?.takeIf { it.isNotBlank() }
                ?: throw AiException(AiException.Reason.BAD_RESPONSE, response.candidates.firstOrNull()?.finishReason?.toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException(AiException.Reason.BAD_RESPONSE, e.message)
        } finally {
            client.close()
        }
    }

    private suspend fun ensureModel(client: GenerativeModel) {
        when (client.checkStatus()) {
            FeatureStatus.UNAVAILABLE -> {
                supported = false
                throw AiException(AiException.Reason.UNSUPPORTED)
            }

            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                supported = true
                var failure: String? = null
                client.download().collect { status ->
                    if (status is DownloadStatus.DownloadFailed) failure = status.e.message.orEmpty()
                }
                failure?.let { throw AiException(AiException.Reason.DOWNLOAD_FAILED, it.ifBlank { null }) }
            }

            else -> supported = true
        }
    }
}
