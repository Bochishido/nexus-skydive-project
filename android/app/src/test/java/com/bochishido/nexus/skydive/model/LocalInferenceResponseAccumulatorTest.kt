package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalInferenceResponseAccumulatorTest {
    @Test
    fun aggregatesOnlyModelTextAcrossStreamChunks() {
        val accumulator = LocalInferenceResponseAccumulator()

        accumulator.acceptModelTextParts(isModelMessage = false, textParts = listOf("user prompt"))
        accumulator.acceptModelTextParts(isModelMessage = false, textParts = listOf("tool output"))
        accumulator.acceptModelTextParts(
            isModelMessage = true,
            textParts = listOf("NEXUS ", "local inference OK"),
        )
        accumulator.acceptModelTextParts(isModelMessage = true, textParts = listOf(" — streamed"))

        assertEquals("NEXUS local inference OK — streamed", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.COMPLETE,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }

    @Test
    fun aNormallyCompletedStreamWithoutModelTextIsNotReportedAsSuccess() {
        val accumulator = LocalInferenceResponseAccumulator()

        accumulator.acceptModelTextParts(isModelMessage = false, textParts = listOf("prompt"))

        assertEquals("", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.EMPTY_RESPONSE,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }

    @Test
    fun displayOutputIsBoundedAndMarkedAsTruncated() {
        val accumulator = LocalInferenceResponseAccumulator(maxDisplayCharacters = 8)

        accumulator.acceptModelTextParts(isModelMessage = true, textParts = listOf("0123456789"))

        assertEquals("01234567", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.DISPLAY_TRUNCATED,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }

    @Test
    fun interruptedStreamIsNotClassifiedAsCompleted() {
        val accumulator = LocalInferenceResponseAccumulator()
        accumulator.acceptModelTextParts(isModelMessage = true, textParts = listOf("partial output"))
        assertEquals(
            LocalInferenceResponseOutcome.INTERRUPTED,
            accumulator.outcomeAfterStream(completedNormally = false),
        )
    }

    @Test
    fun truncationNeverSplitsASurrogatePair() {
        val accumulator = LocalInferenceResponseAccumulator(maxDisplayCharacters = 2)
        accumulator.acceptModelTextParts(isModelMessage = true, textParts = listOf("😀x"))
        assertEquals("😀", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.DISPLAY_TRUNCATED,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }
}
