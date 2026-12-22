package com.bochishido.nexus.skydive.gemini

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiSseParserTest {
    @Test
    fun extractsOnlyTextDeltaEvents() {
        val data = """{"event_type":"step.delta","delta":{"type":"text","text":"Hello NEXUS"}}"""
        assertEquals("Hello NEXUS", GeminiSseParser.parse(data, "step.delta").text)
        assertEquals("", GeminiSseParser.parse(
            """{"event_type":"step.delta","delta":{"type":"thought","text":"private reasoning"}}""",
        ).text)
    }

    @Test
    fun recognizesSuccessfulInteractionCompletion() {
        val result = GeminiSseParser.parse(
            """{"event_type":"interaction.completed","interaction":{"status":"completed"}}""",
            "interaction.completed",
        )
        assertTrue(result.interactionCompleted)
        assertEquals("", result.text)
    }

    @Test
    fun ignoresNonTextAndDoneMetadataEvents() {
        assertEquals(GeminiSseResult(), GeminiSseParser.parse("[DONE]"))
        assertEquals(GeminiSseResult(), GeminiSseParser.parse(
            """{"event_type":"step.delta","delta":{"type":"image","data":"ignored"}}""",
        ))
        assertEquals(GeminiSseResult(), GeminiSseParser.parse(
            """{"event_type":"interaction.start","interaction":{"status":"in_progress"}}""",
        ))
    }

    @Test(expected = GeminiStreamException::class)
    fun rejectsIncompleteInteractions() {
        GeminiSseParser.parse(
            """{"event_type":"interaction.completed","interaction":{"status":"incomplete"}}""",
        )
    }

    @Test(expected = GeminiStreamException::class)
    fun rejectsFailedInteractions() {
        GeminiSseParser.parse(
            """{"event_type":"interaction.failed","interaction":{"status":"failed"}}""",
        )
    }

    @Test(expected = GeminiStreamException::class)
    fun rejectsMalformedStreamPayload() {
        GeminiSseParser.parse("not-json")
    }
}
