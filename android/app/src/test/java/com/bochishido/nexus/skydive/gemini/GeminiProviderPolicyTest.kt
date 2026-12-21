package com.bochishido.nexus.skydive.gemini

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiProviderPolicyTest {
    @Test
    fun validatesApiKeyWithoutPersistingOrTransformingIt() {
        val fixtureValue = "nexus-test-fixture-1234567890"
        assertEquals(fixtureValue, GeminiProviderPolicy.normalizeApiKey(fixtureValue))
        assertEquals(fixtureValue, GeminiProviderPolicy.normalizeApiKey("  $fixtureValue  "))
        assertNull(GeminiProviderPolicy.normalizeApiKey("short"))
        assertNull(GeminiProviderPolicy.normalizeApiKey(fixtureValue.take(8) + " " + fixtureValue.drop(8)))
        assertNull(GeminiProviderPolicy.normalizeApiKey(fixtureValue.take(8) + "\\n" + fixtureValue.drop(8)))
    }

    @Test
    fun permitsOnlyTheReviewedFreeTierDefaultModel() {
        assertTrue(GeminiProviderPolicy.isSupportedModel("gemini-3.5-flash-lite"))
        assertFalse(GeminiProviderPolicy.isSupportedModel("gemini-4-carbon"))
        assertFalse(GeminiProviderPolicy.isSupportedModel("gemini-2.5-flash"))
    }

    @Test
    fun boundsPromptAndRejectsControlInjection() {
        assertEquals("hello", GeminiProviderPolicy.normalizePrompt("  hello  "))
        assertNull(GeminiProviderPolicy.normalizePrompt("  "))
        assertNull(GeminiProviderPolicy.normalizePrompt("a".repeat(GeminiProviderPolicy.MAX_PROMPT_CHARACTERS + 1)))
        assertNull(GeminiProviderPolicy.normalizePrompt("safe\u0000unsafe"))
    }

    @Test
    fun createsSingleTurnRequestWithoutChatHistoryOrTools() {
        val body = JSONObject(GeminiProviderPolicy.buildRequestBody("only this message"))
        assertEquals(1, body.getJSONArray("contents").length())
        assertEquals("user", body.getJSONArray("contents").getJSONObject(0).getString("role"))
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("only this message", parts.getJSONObject(0).getString("text"))
        assertNotNull(body.getJSONObject("systemInstruction"))
        assertTrue(body.has("generationConfig"))
        assertFalse(body.toString().contains("functionDeclarations"))
    }

    @Test
    fun includesBoundedImageAsInlineDataOnlyWhenSelected() {
        val body = JSONObject(
            GeminiProviderPolicy.buildRequestBody(
                prompt = "Describe this selected image.",
                imageBytes = byteArrayOf(1, 2, 3),
                imageMimeType = "image/jpeg",
            ),
        )
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(2, parts.length())
        assertEquals("image/jpeg", parts.getJSONObject(0).getJSONObject("inlineData").getString("mimeType"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedImageBeforeNetworkDispatch() {
        GeminiProviderPolicy.buildRequestBody(
            prompt = "describe",
            imageBytes = ByteArray(GeminiProviderPolicy.MAX_IMAGE_BYTES + 1),
            imageMimeType = "image/jpeg",
        )
    }

    @Test
    fun mapsProviderFailuresWithoutExposingResponseBodies() {
        assertEquals(GeminiProviderPolicy.API_KEY_REJECTED, GeminiProviderPolicy.errorCodeForHttpStatus(401))
        assertEquals(GeminiProviderPolicy.PROJECT_NOT_ALLOWED, GeminiProviderPolicy.errorCodeForHttpStatus(403))
        assertEquals(GeminiProviderPolicy.MODEL_UNAVAILABLE, GeminiProviderPolicy.errorCodeForHttpStatus(404))
        assertEquals(GeminiProviderPolicy.QUOTA_EXCEEDED, GeminiProviderPolicy.errorCodeForHttpStatus(429))
        assertEquals(GeminiProviderPolicy.PROVIDER_UNAVAILABLE, GeminiProviderPolicy.errorCodeForHttpStatus(503))
        assertEquals(
            "Gemini quota or rate limit reached. No automatic retry or paid fallback was attempted.",
            GeminiProviderPolicy.userMessageForError(GeminiProviderPolicy.QUOTA_EXCEEDED),
        )
    }
}
