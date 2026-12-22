package com.bochishido.nexus.skydive.gemini

import org.json.JSONArray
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
        assertNull(GeminiProviderPolicy.normalizeApiKey(fixtureValue + "é"))
    }

    @Test
    fun cloudRequestsRequireBothExplicitOptInAndSavedCredential() {
        assertFalse(GeminiProviderPolicy.isRequestAllowed(providerEnabled = false, credentialSaved = false))
        assertFalse(GeminiProviderPolicy.isRequestAllowed(providerEnabled = false, credentialSaved = true))
        assertFalse(GeminiProviderPolicy.isRequestAllowed(providerEnabled = true, credentialSaved = false))
        assertTrue(GeminiProviderPolicy.isRequestAllowed(providerEnabled = true, credentialSaved = true))
    }

    @Test
    fun allowsOnlyTheReviewedGeminiModel() {
        assertTrue(GeminiProviderPolicy.isSupportedModel("gemini-helium"))
        assertFalse(GeminiProviderPolicy.isSupportedModel("gemini-3.5-flash-lite"))
        assertFalse(GeminiProviderPolicy.isSupportedModel("gemini-2.5-flash"))
    }

    @Test
    fun boundsPromptAndRejectsControlInjection() {
        assertEquals("hello", GeminiProviderPolicy.normalizePrompt("  hello  "))
        assertNull(GeminiProviderPolicy.normalizePrompt("  "))
        assertNull(GeminiProviderPolicy.normalizePrompt("a".repeat(GeminiProviderPolicy.MAX_PROMPT_CHARACTERS + 1)))
        assertNull(GeminiProviderPolicy.normalizePrompt("safe" + 0.toChar() + "unsafe"))
    }

    @Test
    fun createsSingleTurnStatelessStreamingRequestWithoutHistoryOrTools() {
        val body = JSONObject(GeminiProviderPolicy.buildRequestBody("only this message"))
        assertEquals("gemini-helium", body.getString("model"))
        assertEquals(false, body.getBoolean("store"))
        assertEquals(true, body.getBoolean("stream"))
        assertEquals(1, body.getJSONArray("input").length())
        assertEquals("text", body.getJSONArray("input").getJSONObject(0).getString("type"))
        assertEquals("only this message", body.getJSONArray("input").getJSONObject(0).getString("text"))
        assertNotNull(body.getString("system_instruction"))
        assertTrue(body.has("generation_config"))
        assertEquals("low", body.getJSONObject("generation_config").getString("thinking_level"))
        assertEquals(4_096, body.getJSONObject("generation_config").getInt("max_output_tokens"))
        assertFalse(body.getJSONObject("generation_config").has("temperature"))
        assertFalse(body.has("previous_interaction_id"))
        assertFalse(body.has("tools"))
        assertFalse(body.toString().contains("functionDeclarations"))
    }

    @Test
    fun includesBoundedImageAsInlineInputOnlyWhenSelected() {
        val body = JSONObject(
            GeminiProviderPolicy.buildRequestBody(
                prompt = "Describe this selected image.",
                imageBytes = byteArrayOf(1, 2, 3),
                imageMimeType = "image/jpeg",
            ),
        )
        val input = body.getJSONArray("input")
        assertEquals(2, input.length())
        assertEquals("text", input.getJSONObject(0).getString("type"))
        assertEquals("Describe this selected image.", input.getJSONObject(0).getString("text"))
        assertEquals("image", input.getJSONObject(1).getString("type"))
        assertEquals("image/jpeg", input.getJSONObject(1).getString("mime_type"))
        assertTrue(input.getJSONObject(1).getString("data").isNotBlank())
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
        assertEquals(GeminiProviderPolicy.PROVIDER_UNAVAILABLE, GeminiProviderPolicy.errorCodeForHttpStatus(500))
        assertEquals(GeminiProviderPolicy.PROVIDER_UNAVAILABLE, GeminiProviderPolicy.errorCodeForHttpStatus(502))
        assertEquals(GeminiProviderPolicy.PROVIDER_UNAVAILABLE, GeminiProviderPolicy.errorCodeForHttpStatus(503))
        assertEquals(GeminiProviderPolicy.PROVIDER_UNAVAILABLE, GeminiProviderPolicy.errorCodeForHttpStatus(599))
        assertEquals(
            "Gemini quota or rate limit reached. No automatic retry or paid fallback was attempted.",
            GeminiProviderPolicy.userMessageForError(GeminiProviderPolicy.QUOTA_EXCEEDED),
        )
    }
}
