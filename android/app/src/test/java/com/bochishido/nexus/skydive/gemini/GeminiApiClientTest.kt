package com.bochishido.nexus.skydive.gemini

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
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
        assertEquals("POST", fake.requestMethod)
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
    ) : HttpURLConnection(url) {
        private val output = ByteArrayOutputStream()
        val headers = linkedMapOf<String, String>()
        var disconnected = false
            private set

        override fun connect() {
            connected = true
        }

        override fun disconnect() {
            disconnected = true
        }

        override fun usingProxy(): Boolean = false

        override fun getOutputStream(): OutputStream = output

        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))

        override fun getResponseCode(): Int = status

        override fun setRequestProperty(key: String, value: String) {
            headers[key] = value
        }

        fun requestBody(): String = output.toString(Charsets.UTF_8.name())
    }
}
