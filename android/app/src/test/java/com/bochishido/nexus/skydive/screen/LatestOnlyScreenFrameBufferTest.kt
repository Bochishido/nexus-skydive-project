package com.bochishido.nexus.skydive.screen

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestOnlyScreenFrameBufferTest {
    private fun frame(value: Byte): ScreenFrame =
        ScreenFrame(
            sessionId = 1L,
            width = 320,
            height = 640,
            capturedAtNs = value.toLong() + 1L,
            jpegBytes = byteArrayOf(value, 2, 3),
        )

    @Test
    fun bufferKeepsOnlyNewestFrameAndWipesDisplacedPayload() {
        val buffer = LatestOnlyScreenFrameBuffer()
        val first = frame(1)
        val second = frame(4)

        assertTrue(buffer.offer(first))
        assertEquals(1, buffer.depth)
        assertTrue(buffer.offer(second))
        assertTrue(first.isClosed)
        assertEquals(0, first.byteCount)
        assertEquals(1, buffer.depth)

        val received = checkNotNull(buffer.takeLatest())
        assertTrue(received === second)
        assertEquals(0, buffer.depth)
        assertArrayEquals(byteArrayOf(4, 2, 3), received.copyJpegBytes())
        received.close()
        assertTrue(second.isClosed)
        buffer.close()
    }

    @Test
    fun closeWipesPendingFrameAndRejectsFutureFrames() {
        val buffer = LatestOnlyScreenFrameBuffer()
        val pending = frame(7)
        assertTrue(buffer.offer(pending))

        buffer.close()

        assertTrue(pending.isClosed)
        assertEquals(0, buffer.depth)
        val rejected = frame(9)
        assertFalse(buffer.offer(rejected))
        assertTrue(rejected.isClosed)
        assertNull(buffer.takeLatest())
    }

    @Test
    fun frameCopiesInputAndReturnedPayloadCannotMutateOwnedBytes() {
        val input = byteArrayOf(5, 6, 7)
        val frame = ScreenFrame(sessionId = 1L, width = 320, height = 640, capturedAtNs = 123L, jpegBytes = input)
        input.fill(0)
        val copy = frame.copyJpegBytes()
        assertArrayEquals(byteArrayOf(5, 6, 7), copy)
        copy.fill(0)
        assertArrayEquals(byteArrayOf(5, 6, 7), frame.copyJpegBytes())
        frame.close()
        assertTrue(frame.isClosed)
    }

    @Test(expected = IllegalArgumentException::class)
    fun frameRejectsPayloadAboveConfiguredBound() {
        ScreenFrame(
            sessionId = 1L,
            width = 320,
            height = 640,
            capturedAtNs = 1L,
            jpegBytes = ByteArray(ScreenCapturePolicy.MAX_FRAME_JPEG_BYTES + 1),
        )
    }
}
