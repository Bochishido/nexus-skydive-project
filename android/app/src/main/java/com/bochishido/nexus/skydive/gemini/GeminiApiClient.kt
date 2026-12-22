package com.bochishido.nexus.skydive.gemini

import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

class GeminiApiException(
    val code: String,
) : Exception(GeminiProviderPolicy.userMessageForError(code))

/**
 * Single-turn Gemini Interactions API client.
 *
 * Only the current prompt and explicitly selected image are sent. Requests use store=false,
 * no previous_interaction_id, no server-side chat history, and no tool declarations.
 * The API key is sent only in the x-goog-api-key header.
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

        var imageBytes: ByteArray? = null
        var requestBody: String? = null

        // Interactions REST streaming is enabled with stream=true in the request body.
        val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/interactions")
        val connectionRef = AtomicReference<HttpURLConnection?>(null)
        // The watcher is a child of this request. Cancellation disconnects the blocking
        // socket from another IO worker instead of waiting for the 90-second read timeout.
        val disconnectOnCancellation = CoroutineScope(currentCoroutineContext()).launch(
            start = CoroutineStart.UNDISPATCHED,
        ) {
            try {
                awaitCancellation()
            } finally {
                connectionRef.get()?.disconnect()
            }
        }

        try {
            imageBytes = imageFile?.let { file ->
                if (!file.isFile || file.length() !in 1..GeminiProviderPolicy.MAX_IMAGE_BYTES.toLong()) {
                    throw GeminiApiException(GeminiProviderPolicy.REQUEST_REJECTED)
                }
                val owned = file.readBytes()
                if (owned.size > GeminiProviderPolicy.MAX_IMAGE_BYTES) {
                    owned.fill(0)
                    throw GeminiApiException(GeminiProviderPolicy.REQUEST_REJECTED)
                }
                owned
            }
            val mimeType = if (imageBytes == null) null else "image/jpeg"
            requestBody = try {
                GeminiProviderPolicy.buildRequestBody(prompt, imageBytes, mimeType)
            } catch (_: IllegalArgumentException) {
                throw GeminiApiException(GeminiProviderPolicy.REQUEST_REJECTED)
            }

            val connection = connectionFactory(endpoint)
            connectionRef.set(connection)
            currentCoroutineContext().ensureActive()
            connection.apply {
                requestMethod = "POST"
                connectTimeout = GeminiProviderPolicy.CONNECT_TIMEOUT_MS
                readTimeout = GeminiProviderPolicy.READ_TIMEOUT_MS
                doOutput = true
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("Api-Revision", "2026-05-20")
                setRequestProperty("x-goog-api-key", normalizedKey)
            }

            val requestBuffer = checkNotNull(requestBody).toByteArray(Charsets.UTF_8)
            try {
                connection.outputStream.use { output ->
                    output.write(requestBuffer)
                    output.flush()
                }
            } finally {
                // This temporary UTF-8 payload can contain Base64 image data.
                requestBuffer.fill(0)
                requestBody = null
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw GeminiApiException(GeminiProviderPolicy.errorCodeForHttpStatus(responseCode))
            }

            var responseCharacters = 0
            var totalStreamCharacters = 0
            var interactionCompleted = false
            val eventData = StringBuilder()
            var eventName = ""
            val line = StringBuilder()

            suspend fun dispatchEvent() {
                if (eventData.isEmpty()) {
                    eventName = ""
                    return
                }
                val parsed = try {
                    GeminiSseParser.parse(eventData.toString(), eventName)
                } catch (failure: GeminiStreamException) {
                    throw GeminiApiException(failure.code)
                }
                if (parsed.text.isNotEmpty()) {
                    responseCharacters += parsed.text.length
                    if (responseCharacters > GeminiProviderPolicy.MAX_RESPONSE_CHARACTERS) {
                        throw GeminiApiException(GeminiProviderPolicy.STREAM_LIMIT_EXCEEDED)
                    }
                    emit(parsed.text)
                }
                if (parsed.interactionCompleted) interactionCompleted = true
                eventData.setLength(0)
                eventName = ""
            }

            suspend fun consumeLine(value: String) {
                when {
                    value.isEmpty() -> dispatchEvent()
                    value.startsWith(":") -> Unit
                    value.startsWith("event:") -> eventName = value.substringAfter("event:").trim()
                    value.startsWith("data:") -> {
                        if (eventData.isNotEmpty()) eventData.append('\n')
                        eventData.append(value.substringAfter("data:").removePrefix(" "))
                        if (eventData.length > GeminiProviderPolicy.MAX_SSE_EVENT_CHARACTERS) {
                            throw GeminiApiException(GeminiProviderPolicy.STREAM_LIMIT_EXCEEDED)
                        }
                    }
                }
            }

            InputStreamReader(connection.inputStream, Charsets.UTF_8).use { reader ->
                val buffer = CharArray(4_096)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = reader.read(buffer)
                    if (count < 0) break
                    totalStreamCharacters += count
                    if (totalStreamCharacters > GeminiProviderPolicy.MAX_STREAM_CHARACTERS) {
                        throw GeminiApiException(GeminiProviderPolicy.STREAM_LIMIT_EXCEEDED)
                    }
                    for (index in 0 until count) {
                        when (val char = buffer[index]) {
                            '\n' -> {
                                consumeLine(line.toString())
                                line.setLength(0)
                            }
                            '\r' -> Unit
                            else -> {
                                if (line.length >= GeminiProviderPolicy.MAX_SSE_LINE_CHARACTERS) {
                                    throw GeminiApiException(GeminiProviderPolicy.STREAM_LIMIT_EXCEEDED)
                                }
                                line.append(char)
                            }
                        }
                    }
                }
            }

            if (line.isNotEmpty()) consumeLine(line.toString())
            if (eventData.isNotEmpty()) dispatchEvent()
            currentCoroutineContext().ensureActive()
            if (!interactionCompleted) {
                throw GeminiApiException(GeminiProviderPolicy.STREAM_INCOMPLETE)
            }
            if (responseCharacters == 0) {
                throw GeminiApiException(GeminiProviderPolicy.EMPTY_RESPONSE)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: GeminiApiException) {
            throw failure
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            throw GeminiApiException(GeminiProviderPolicy.NETWORK_UNAVAILABLE)
        } finally {
            // Wipe the owned image copy on success, HTTP failure, stream failure or cancellation.
            imageBytes?.fill(0)
            requestBody = null
            disconnectOnCancellation.cancel()
            connectionRef.get()?.disconnect()
        }
    }.flowOn(Dispatchers.IO)
}
