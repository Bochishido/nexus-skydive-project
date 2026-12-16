package com.bochishido.nexus.skydive.model

import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Message
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalInferenceResponseAccumulatorTest {
    @Test
    fun aggregatesOnlyModelTextAcrossStreamChunks() {
        val accumulator = LocalInferenceResponseAccumulator()

        accumulator.accept(Message.user("diagnostic prompt"))
        accumulator.accept(Message.tool(Contents.of(Content.Text("tool output"))))
        accumulator.accept(
            Message.model(
                Contents.of(
                    Content.Text("NEXUS "),
                    Content.Text("local inference OK"),
                ),
            ),
        )
        accumulator.accept(Message.model(" — streamed"))

        assertEquals("NEXUS local inference OK — streamed", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.COMPLETE,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }

    @Test
    fun aNormallyCompletedStreamWithoutModelTextIsNotReportedAsSuccess() {
        val accumulator = LocalInferenceResponseAccumulator()

        accumulator.accept(Message.user("prompt"))

        assertEquals("", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.EMPTY_RESPONSE,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }

    @Test
    fun displayOutputIsBoundedAndMarkedAsTruncated() {
        val accumulator = LocalInferenceResponseAccumulator(maxDisplayCharacters = 8)

        accumulator.accept(Message.model("0123456789"))

        assertEquals("01234567", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.DISPLAY_TRUNCATED,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }

    @Test
    fun interruptedStreamIsNotClassifiedAsCompleted() {
        val accumulator = LocalInferenceResponseAccumulator()
        accumulator.accept(Message.model("partial output"))
        assertEquals(
            LocalInferenceResponseOutcome.INTERRUPTED,
            accumulator.outcomeAfterStream(completedNormally = false),
        )
    }

    @Test
    fun truncationNeverSplitsASurrogatePair() {
        val accumulator = LocalInferenceResponseAccumulator(maxDisplayCharacters = 2)
        accumulator.accept(Message.model("😀x"))
        assertEquals("😀", accumulator.text)
        assertEquals(
            LocalInferenceResponseOutcome.DISPLAY_TRUNCATED,
            accumulator.outcomeAfterNormalCompletion(),
        )
    }
}
