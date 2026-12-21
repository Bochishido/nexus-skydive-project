package com.bochishido.nexus.skydive.gemini

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers

class GeminiApiException(
    val code: String,
) : Exception(GeminiProviderPolicy.userMessageForError(code))

/**
 * Minimal REST adapter for the Gemini Developer API.
 *
 * The API key is sent only in the x-goog-api-key header, never in the URL.
 * No request body, prompt, response, or credential is logged or persisted here.
 * Requests are single-turn: restored local chat history is deliberately not sent.
 */
class GeminiApiClient(
    private val apiKey: String,
    private val modelId: String = GeminiProviderPolicy.DEFAULT_MODEL_ID,
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    fun streamText(prompt: String, imageFile: File? = null): Flow<String> = flow {
        val normalizedKey = GeminiProviderPolicy.normalizeApiKey(apiKey)
            ?: throw GeminiApiException(GeminiProviderPolicy.API_KEY_INVALID)
        if (!GeminiProviderPolicy.isSupportedModel(modelId)) {
            throw GeminiApiException(GeminiProviderPolicy.MODEL_UNAVAILABLE)
        }
        val imageBytes = imageFile?.let { file ->
            if (!file.isFile || file.length() !in 1..GeminiProviderPolicy.MAX_IMAGE_BYTES.toLong()) {
                throw GeminiApiException(GeminiProviderPolicy.REQUEST_REJECTED)
            }
            file.readBytes().also {
                if (it.size > GeminiProviderPolicy.MAX_IMAGE_BYTES) {
                    throw GeminiApiException(GeminiProviderPolicy.REQUEST_REJECTED)
                }
            }
        }
        val mimeType = if (imageBytes == null) null else "image/jpeg"
        val requestBody = GeminiProviderPolicy.buildRequestBody(prompt, imageBytes, mimeType)
        val endpoint = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/" +
                modelId + ":streamGenerateContent?alt=sse",
        )
        var connection: HttpURLConnection? = null
        try {
            connection = connectionFactory(endpoint).apply {
                requestMethod = "POST"
                connectTimeout = GeminiProviderPolicy.CONNECT_TIMEOUT_MS
                readTimeout = GeminiProviderPolicy.READ_TIMEOUT_MS
                doOutput = true
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("x-goog-api-key", normalizedKey)
            }
            connection.outputStream.use { output ->
                output.write(requestBody.toByteArray(Charsets.UTF_8))
                output.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw GeminiApiException(GeminiProviderPolicy.errorCodeForHttpStatus(responseCode))
            }

            BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                val eventData = StringBuilder()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    when {
                        line.isEmpty() -> {
                            emitEvent(eventData.toString()) { emit(it) }
                            eventData.setLength(0)
                        }
                        line.startsWith("data:") -> {
                            if (eventData.isNotEmpty()) eventData.append('\n')
                            eventData.append(line.substringAfter("data:").trimStart())
                        }
                        line.startsWith(":") -> Unit
                    }
                }
                if (eventData.isNotEmpty()) {
                    emitEvent(eventData.toString()) { emit(it) }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: GeminiApiException) {
            throw failure
        } catch (_: Exception) {
            throw GeminiApiException(GeminiProviderPolicy.NETWORK_UNAVAILABLE)
        } finally {
            connection?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun emitEvent(
        data: String,
        emitText: suspend (String) -> Unit,
    ) {
        if (data.isBlank() || data.trim() == "[DONE]") return
        val text = try {
            GeminiSseParser.extractText(data)
        } catch (_: Exception) {
            throw GeminiApiException(GeminiProviderPolicy.REQUEST_REJECTED)
        }
        if (text.isNotEmpty()) emitText(text)
    }
}
