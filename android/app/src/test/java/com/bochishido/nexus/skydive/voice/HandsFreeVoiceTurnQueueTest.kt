package com.bochishido.nexus.skydive.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandsFreeVoiceTurnQueueTest {
    @Test
    fun acceptsOneTurnAndPreservesFifoText() {
        val queue = HandsFreeVoiceTurnQueue()

        assertEquals(HandsFreeVoiceTurnOffer.ACCEPTED, queue.offer("turn-1", "  hello nexus  "))
        assertEquals(1, queue.pendingCount())
        assertEquals(HandsFreeVoiceTurn("turn-1", "hello nexus"), queue.poll())
        assertEquals(0, queue.pendingCount())
        assertNull(queue.poll())
    }

    @Test
    fun rejectsDuplicateAfterTurnHasBeenConsumed() {
        val queue = HandsFreeVoiceTurnQueue()

        assertEquals(HandsFreeVoiceTurnOffer.ACCEPTED, queue.offer("turn-1", "hello"))
        queue.poll()

        assertEquals(HandsFreeVoiceTurnOffer.DUPLICATE, queue.offer("turn-1", "hello again"))
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun keepsOnlyConfiguredNumberOfPendingTurns() {
        val queue = HandsFreeVoiceTurnQueue(maxPending = 1)

        assertEquals(HandsFreeVoiceTurnOffer.ACCEPTED, queue.offer("turn-1", "first"))
        assertEquals(HandsFreeVoiceTurnOffer.QUEUE_FULL, queue.offer("turn-2", "second"))
        assertEquals(listOf(HandsFreeVoiceTurn("turn-1", "first")), queue.drain())
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun rejectsEmptyInvalidAndOversizedTranscripts() {
        val queue = HandsFreeVoiceTurnQueue(maxTranscriptCharacters = 8)

        assertEquals(HandsFreeVoiceTurnOffer.EMPTY, queue.offer("turn-1", "  "))
        assertEquals(HandsFreeVoiceTurnOffer.INVALID, queue.offer("", "hello"))
        assertEquals(HandsFreeVoiceTurnOffer.INVALID, queue.offer("turn-2", "123456789"))
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun drainRemovesPendingTurnsInOrderAndClearResetsDedupeHistory() {
        val queue = HandsFreeVoiceTurnQueue(maxPending = 2)

        assertEquals(HandsFreeVoiceTurnOffer.ACCEPTED, queue.offer("turn-1", "one"))
        assertEquals(HandsFreeVoiceTurnOffer.ACCEPTED, queue.offer("turn-2", "two"))
        assertEquals(
            listOf(
                HandsFreeVoiceTurn("turn-1", "one"),
                HandsFreeVoiceTurn("turn-2", "two"),
            ),
            queue.drain(),
        )
        assertTrue(queue.drain().isEmpty())
        queue.clear()
        assertEquals(HandsFreeVoiceTurnOffer.ACCEPTED, queue.offer("turn-1", "one again"))
    }
}
