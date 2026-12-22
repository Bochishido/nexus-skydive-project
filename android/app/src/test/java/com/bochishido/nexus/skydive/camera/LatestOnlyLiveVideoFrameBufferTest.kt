package com.bochishido.nexus.skydive.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestOnlyLiveVideoFrameBufferTest {
    @Test
    fun newFrameReplacesAndZeroesTheStalePendingFrame() {
        val buffer = LatestOnlyLiveVideoFrameBuffer()
        val old = frame(1L)
        val newest = frame(2L)

        assertEquals(LatestOnlyLiveVideoFrameBuffer.OfferResult.ACCEPTED, buffer.offer(old))
        assertEquals(1, buffer.depth)
        assertEquals(LatestOnlyLiveVideoFrameBuffer.OfferResult.REPLACED_OLDER, buffer.offer(newest))

        assertTrue(old.isClosed)
        assertTrue(old.yPlane.bytes.all { it == 0.toByte() })
        assertEquals(1L, buffer.replacedFrames)
        assertEquals(1, buffer.depth)
        val transferred = buffer.takeLatest()
        assertSame(newest, transferred)
        assertEquals(0, buffer.depth)
        assertFalse(checkNotNull(transferred).isClosed)

        // The buffer no longer owns the frame after takeLatest(); only the consumer can wipe it.
        buffer.close()
        assertFalse(newest.isClosed)
        newest.close()
        assertTrue(newest.isClosed)
        assertTrue(newest.yPlane.bytes.all { it == 0.toByte() })
        assertTrue(newest.uPlane.bytes.all { it == 0.toByte() })
        assertTrue(newest.vPlane.bytes.all { it == 0.toByte() })
    }

    @Test
    fun closeWipesPendingFrameAndRejectsFutureOffers() {
        val buffer = LatestOnlyLiveVideoFrameBuffer()
        val pending = frame(1L)
        buffer.offer(pending)
        buffer.close()

        assertTrue(pending.isClosed)
        assertNull(buffer.takeLatest())
        assertEquals(
            LatestOnlyLiveVideoFrameBuffer.OfferResult.REJECTED_CLOSED,
            buffer.offer(frame(2L)),
        )
        assertFalse(buffer.depth == 1)
    }

    private fun frame(sequence: Long): LiveVideoFrame = LiveVideoFrame(
        sequenceNumber = sequence,
        timestampNs = sequence,
        width = 2,
        height = 2,
        rotationDegrees = 0,
        cropLeft = 0,
        cropTop = 0,
        cropRight = 2,
        cropBottom = 2,
        yPlane = LiveVideoPlane(byteArrayOf(1, 2, 3, 4), rowStride = 2, pixelStride = 1),
        uPlane = LiveVideoPlane(byteArrayOf(5), rowStride = 1, pixelStride = 1),
        vPlane = LiveVideoPlane(byteArrayOf(6), rowStride = 1, pixelStride = 1),
    )
}
