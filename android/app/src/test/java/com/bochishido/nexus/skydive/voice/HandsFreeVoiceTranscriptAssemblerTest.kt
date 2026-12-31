package com.bochishido.nexus.skydive.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandsFreeVoiceTranscriptAssemblerTest {
    @Test
    fun combinesMultipleAudioDecodesOnlyAfterSpeechActuallyEnds() {
        val assembler = HandsFreeVoiceTranscriptAssembler()
        assertTrue(assembler.registerSegment("turn-1"))
        assertTrue(assembler.registerSegment("turn-1"))

        assertNull(assembler.completeSegment("turn-1", "first half"))
        assertNull(assembler.completeSegment("turn-1", "second half"))

        val result = assembler.endTurn("turn-1")
        assertEquals(
            HandsFreeVoiceTranscriptAssembly("turn-1", "first half\nsecond half", true),
            result,
        )
        assertEquals(0, assembler.activeTurnCount())
    }

    @Test
    fun speechEndWaitsForTheLastActiveDecode() {
        val assembler = HandsFreeVoiceTranscriptAssembler()
        assertTrue(assembler.registerSegment("turn-1"))
        assertTrue(assembler.registerSegment("turn-1"))

        assertNull(assembler.completeSegment("turn-1", "first"))
        assertNull(assembler.endTurn("turn-1"))
        assertEquals(
            HandsFreeVoiceTranscriptAssembly("turn-1", "first\nsecond", true),
            assembler.completeSegment("turn-1", "second"),
        )
    }

    @Test
    fun oneDecodeCanCompleteAShortUtterance() {
        val assembler = HandsFreeVoiceTranscriptAssembler()
        assertTrue(assembler.registerSegment("turn-1"))
        assertNull(assembler.completeSegment("turn-1", "hello"))
        assertEquals(
            HandsFreeVoiceTranscriptAssembly("turn-1", "hello", true),
            assembler.endTurn("turn-1"),
        )
    }

    @Test
    fun failedSegmentPreventsPartialTranscriptFromBeingAutoSendable() {
        val assembler = HandsFreeVoiceTranscriptAssembler()
        assertTrue(assembler.registerSegment("turn-1"))
        assertTrue(assembler.registerSegment("turn-1"))

        assertNull(assembler.completeSegment("turn-1", "recognized part"))
        assertNull(assembler.failSegment("turn-1"))
        assertEquals(
            HandsFreeVoiceTranscriptAssembly("turn-1", "recognized part", false),
            assembler.endTurn("turn-1"),
        )
    }

    @Test
    fun pendingSegmentLimitMarksTheWholeTurnIncomplete() {
        val assembler = HandsFreeVoiceTranscriptAssembler(maxPendingSegmentsPerTurn = 1)
        assertTrue(assembler.registerSegment("turn-1"))
        assertFalse(assembler.registerSegment("turn-1"))
        assertNull(assembler.completeSegment("turn-1", "first segment"))
        assertEquals(
            HandsFreeVoiceTranscriptAssembly("turn-1", "first segment", false),
            assembler.endTurn("turn-1"),
        )
    }

    @Test
    fun oversizedTextIsTruncatedAndReturnedAsIncomplete() {
        val assembler = HandsFreeVoiceTranscriptAssembler(maxTranscriptCharacters = 8)
        assertTrue(assembler.registerSegment("turn-1"))
        assertNull(assembler.completeSegment("turn-1", "this text is too long"))
        assertEquals(
            HandsFreeVoiceTranscriptAssembly("turn-1", "this tex", false),
            assembler.endTurn("turn-1"),
        )
    }

    @Test
    fun abortDoesNotReturnPartialTextAsComplete() {
        val assembler = HandsFreeVoiceTranscriptAssembler()
        assertTrue(assembler.registerSegment("turn-1"))
        assertNull(assembler.completeSegment("turn-1", "partial text"))
        assertEquals(
            HandsFreeVoiceTranscriptAssembly("turn-1", "partial text", false),
            assembler.abortTurn("turn-1"),
        )
    }

    @Test
    fun clearDiscardsPendingSegmentsAndAllowsAConversationToRestart() {
        val assembler = HandsFreeVoiceTranscriptAssembler()
        assertTrue(assembler.registerSegment("turn-1"))
        assembler.clear()
        assertEquals(0, assembler.activeTurnCount())
        assertNull(assembler.endTurn("turn-1"))
        assertTrue(assembler.registerSegment("turn-1"))
    }

    @Test
    fun rejectsInvalidTurnIds() {
        val assembler = HandsFreeVoiceTranscriptAssembler()
        assertFalse(assembler.registerSegment(" "))
        assertFalse(assembler.registerSegment("x".repeat(129)))
        assertEquals(0, assembler.activeTurnCount())
    }
}
