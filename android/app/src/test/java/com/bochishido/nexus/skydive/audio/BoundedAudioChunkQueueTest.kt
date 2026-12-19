package com.bochishido.nexus.skydive.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedAudioChunkQueueTest {
    @Test
    fun acceptsEntriesUpToCapacityAndPreservesFifoOrder() {
        val queue = BoundedAudioChunkQueue<String>(2)

        assertTrue(queue.offer("first"))
        assertTrue(queue.offer("second"))
        assertFalse(queue.offer("third"))
        assertEquals(2, queue.size)
        assertEquals("first", queue.poll())
        assertTrue(queue.offer("third"))
        assertEquals("second", queue.poll())
        assertEquals("third", queue.poll())
        assertNull(queue.poll())
        assertEquals(0, queue.size)
    }

    @Test
    fun drainReturnsAllPendingEntriesInOrderAndEmptiesQueue() {
        val queue = BoundedAudioChunkQueue<Int>(3)
        queue.offer(1)
        queue.offer(2)
        queue.offer(3)

        assertEquals(listOf(1, 2, 3), queue.drain())
        assertEquals(0, queue.size)
        assertNull(queue.poll())
    }

    @Test
    fun rejectsNonPositiveCapacity() {
        val failure = runCatching { BoundedAudioChunkQueue<String>(0) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals("QUEUE_CAPACITY_MUST_BE_POSITIVE", failure?.message)
    }
}
