package com.bochishido.nexus.skydive.gemini

import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiSseParserTest {
    @Test
    fun extractsIncrementalCandidateText() {
        val data = """{"candidates":[{"content":{"parts":[{"text":"Hello "},{"text":"NEXUS"}]}}]}"""
        assertEquals("Hello NEXUS", GeminiSseParser.extractText(data))
    }

    @Test
    fun ignoresMetadataAndTerminalEvents() {
        assertEquals("", GeminiSseParser.extractText("[DONE]"))
        assertEquals("", GeminiSseParser.extractText("""{"usageMetadata":{"promptTokenCount":10}}"""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMalformedStreamPayload() {
        GeminiSseParser.extractText("not-json")
    }
}
