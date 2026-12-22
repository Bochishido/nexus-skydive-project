package com.bochishido.nexus.skydive.gemini

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiApiClientTest {
    @Test
    fun sendsOnlyStatelessPromptAndStreamsThroughInteractionsApi() = runBlocking {
        val fixtureKey = syntheticApiKey()
        val stream = """
            event: step.delta
            data: {"event_type":"step.delta","delta":{"type":"text","text":"Hello "}}

            event: step.delta
            data: {"event_type":"step.delta","delta":{"type":"text","text":"NEXUS"}}

            event: interaction.completed
            data: {"event_type":"interaction.completed","interaction":{"status":"completed"}}

        """.trimIndent().replace("\\n", "\n") + "\n"
        lateinit var fake: FakeGeminiConnection
        val client = GeminiApiClient(
            apiKey = fixtureKey,
            connectionFactory = { url -> FakeGeminiConnection(url, 200, stream).also { fake = it } },
        )

        val chunks = client.streamText("current turn only").toList()
        assertEquals(listOf("Hello ", "NEXUS"), chunks)
        assertEquals("/v1beta/interactions", fake.url.path)
        assertEquals("alt=sse", fake.url.query)
        assertEquals("POST", fake.requestMethod)
        assertEquals(GeminiProviderPolicy.CONNECT_TIMEOUT_MS, fake.connectTimeoutValue)
        assertEquals(GeminiProviderPolicy.READ_TIMEOUT_MS, fake.readTimeoutValue)
        assertEquals(fixtureKey, fake.headers["x-goog-api-key"])
        assertEquals("2026-05-20", fake.headers["Api-Revision"])
        assertFalse(fake.url.toString().contains(fixtureKey))
        val body = JSONObject(fake.requestBody())
        assertEquals("gemini-helium", body.getString("model"))
        assertEquals(false, body.getBoolean("store"))
        assertEquals(true, body.getBoolean("stream"))
        assertFalse(body.has("previous_interaction_id"))
        assertEquals(1, body.getJSONArray("input").length())
        assertEquals("current turn only", body.getJSONArray("input").getJSONObject(0).getString("text"))
        assertTrue(fake.disconnected)
    }

    @Test
    fun sendsSelectedImageInlineOnlyWhenExplicitlyProvided() = runBlocking {
        val imageFile = java.io.File.createTempFile("gemini-selected-", ".jpg")
        val originalImage = byteArrayOf(7, 11, 19, 23)
        imageFile.writeBytes(originalImage)
        val fixtureKey = syntheticApiKey()
        val stream = """
            event: step.delta
            data: {"event_type":"step.delta","delta":{"type":"text","text":"Image received."}}

            event: interaction.completed
            data: {"event_type":"interaction.completed","interaction":{"status":"completed"}}

        """.trimIndent() + "\n"
        lateinit var fake: FakeGeminiConnection
        try {
            GeminiApiClient(
                apiKey = fixtureKey,
                connectionFactory = { url -> FakeGeminiConnection(url, 200, stream).also { fake = it } },
            ).streamText("Describe only this image.", imageFile).toList()

            val input = JSONObject(fake.requestBody()).getJSONArray("input")
            assertEquals(2, input.length())
            assertEquals("text", input.getJSONObject(0).getString("type"))
            assertEquals("Describe only this image.", input.getJSONObject(0).getString("text"))
            assertEquals("image", input.getJSONObject(1).getString("type"))
            assertEquals("image/jpeg", input.getJSONObject(1).getString("mime_type"))
            val encoded = input.getJSONObject(1).getString("data")
            assertTrue(java.util.Arrays.equals(originalImage, java.util.Base64.getDecoder().decode(encoded)))
        } finally {
            imageFile.delete()
        }
    }

    @Test
    fun cancellationDisconnectsTheBlockingResponseStream() = runBlocking {
        val readStarted = CountDownLatch(1)
        val releaseRead = CountDownLatch(1)
        val blockingInput = object : InputStream() {
            override fun read(): Int {
                readStarted.countDown()
                releaseRead.await(5, TimeUnit.SECONDS)
                return -1
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                readStarted.countDown()
                releaseRead.await(5, TimeUnit.SECONDS)
                return -1
            }
        }
        lateinit var fake: FakeGeminiConnection
        val client = GeminiApiClient(
            apiKey = syntheticApiKey(),
            connectionFactory = { url ->
                FakeGeminiConnection(url, 200, "", blockingInput, releaseRead).also { fake = it }
            },
        )

        val job = launch { client.streamText("cancel this request").collect { /* discard test chunk */ } }
        val reachedRead = withContext(Dispatchers.IO) { readStarted.await(3, TimeUnit.SECONDS) }
        assertTrue("The fake connection never reached its blocking read.", reachedRead)
        job.cancelAndJoin()
        assertTrue("Cancelling the flow must disconnect the active HTTP connection.", fake.disconnected)
    }

    @Test
    fun rejectsAStreamThatEndsWithoutSuccessfulInteractionCompletion() = runBlocking {
        val fixtureKey = syntheticApiKey()
        val incompleteStream = """
            event: step.delta
            data: {"event_type":"step.delta","delta":{"type":"text","text":"partial only"}}

        """.trimIndent() + "\n"
        val failure = runCatching {
            GeminiApiClient(
                apiKey = fixtureKey,
                connectionFactory = { url -> FakeGeminiConnection(url, 200, incompleteStream) },
            ).streamText("incomplete test").toList()
        }.exceptionOrNull()
        assertEquals(GeminiProviderPolicy.STREAM_INCOMPLETE, (failure as? GeminiApiException)?.code)
    }

    @Test
    fun mapsQuotaResponseWithoutExposingBody() = runBlocking {
        val fixtureKey = syntheticApiKey()
        val fakeBody = """{"error":{"message":"private server detail"}}"""
        var fake: FakeGeminiConnection? = null
        val failure = runCatching {
            GeminiApiClient(
                apiKey = fixtureKey,
                connectionFactory = { url -> FakeGeminiConnection(url, 429, fakeBody).also { fake = it } },
            ).streamText("quota test").toList()
        }.exceptionOrNull()
        val apiFailure = failure as? GeminiApiException
        assertEquals(GeminiProviderPolicy.QUOTA_EXCEEDED, apiFailure?.code)
        assertFalse(apiFailure?.message.orEmpty().contains("private server detail"))
        assertTrue(fake?.disconnected == true)
    }

    private fun syntheticApiKey(): String =
        listOf("nexus", "test", "fixture", "1234567890").joinToString("-")

    private class FakeGeminiConnection(
        url: URL,
        private val status: Int,
        private val body: String,
        private val providedInput: InputStream? = null,
        private val releaseOnDisconnect: CountDownLatch? = null,
    ) : HttpURLConnection(url) {
        private val output = ByteArrayOutputStream()
        val headers = linkedMapOf<String, String>()
        var disconnected = false
            private set
        var connectTimeoutValue = 0
            private set
        var readTimeoutValue = 0
            private set

        override fun setConnectTimeout(timeout: Int) {
            connectTimeoutValue = timeout
        }

        override fun setReadTimeout(timeout: Int) {
            readTimeoutValue = timeout
        }

        override fun connect() {
            connected = true
        }

        override fun disconnect() {
            disconnected = true
            releaseOnDisconnect?.countDown()
        }

        override fun usingProxy(): Boolean = false

        override fun getOutputStream(): OutputStream = output

        override fun getInputStream(): InputStream =
            providedInput ?: ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))

        override fun getResponseCode(): Int = status

        override fun setRequestProperty(key: String, value: String) {
            headers[key] = value
        }

        fun requestBody(): String = output.toString(Charsets.UTF_8.name())
    }
}
