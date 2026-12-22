package com.bochishido.nexus.skydive.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Yuv420888FramePackerTest {
    @Test
    fun packsPlanarYuv420IntoNv21VuOrder() {
        val frame = frame(
            width = 4,
            height = 4,
            y = LiveVideoPlane(ByteArray(16) { (it + 1).toByte() }, rowStride = 4, pixelStride = 1),
            u = LiveVideoPlane(byteArrayOf(21, 22, 23, 24), rowStride = 2, pixelStride = 1),
            v = LiveVideoPlane(byteArrayOf(31, 32, 33, 34), rowStride = 2, pixelStride = 1),
        )

        val packed = Yuv420888FramePacker.pack(frame)
        try {
            assertEquals(4, packed.width)
            assertEquals(4, packed.height)
            assertArrayEquals(
                byteArrayOf(
                    1, 2, 3, 4,
                    5, 6, 7, 8,
                    9, 10, 11, 12,
                    13, 14, 15, 16,
                    31, 21, 32, 22, 33, 23, 34, 24,
                ),
                packed.nv21,
            )
        } finally {
            packed.close()
            frame.close()
        }
    }

    @Test
    fun respectsPaddedRowsAndInterleavedPixelStride() {
        val frame = frame(
            width = 4,
            height = 4,
            y = LiveVideoPlane(
                byteArrayOf(1, 2, 3, 4, 99, 99, 5, 6, 7, 8, 99, 99, 9, 10, 11, 12, 99, 99, 13, 14, 15, 16),
                rowStride = 6,
                pixelStride = 1,
            ),
            u = LiveVideoPlane(byteArrayOf(21, 0, 22, 0, 23, 0, 24), rowStride = 4, pixelStride = 2),
            v = LiveVideoPlane(byteArrayOf(31, 0, 32, 0, 33, 0, 34), rowStride = 4, pixelStride = 2),
        )

        val packed = Yuv420888FramePacker.pack(frame)
        try {
            assertArrayEquals(
                byteArrayOf(
                    1, 2, 3, 4,
                    5, 6, 7, 8,
                    9, 10, 11, 12,
                    13, 14, 15, 16,
                    31, 21, 32, 22, 33, 23, 34, 24,
                ),
                packed.nv21,
            )
        } finally {
            packed.close()
            frame.close()
        }
    }

    @Test
    fun alignsCropInwardToEvenYuv420Boundaries() {
        val frame = frame(
            width = 4,
            height = 4,
            crop = intArrayOf(1, 1, 4, 4),
            y = LiveVideoPlane(ByteArray(16) { (it + 1).toByte() }, 4, 1),
            u = LiveVideoPlane(byteArrayOf(21, 22, 23, 24), 2, 1),
            v = LiveVideoPlane(byteArrayOf(31, 32, 33, 34), 2, 1),
        )
        val packed = Yuv420888FramePacker.pack(frame)
        try {
            assertEquals(2, packed.width)
            assertEquals(2, packed.height)
            assertArrayEquals(byteArrayOf(11, 12, 15, 16, 34, 24), packed.nv21)
        } finally {
            packed.close()
            frame.close()
        }
    }

    @Test
    fun appliesNonZeroCameraBufferOffsetsToCroppedPlaneCoordinates() {
        val frame = frame(
            width = 4,
            height = 4,
            crop = intArrayOf(2, 2, 4, 4),
            y = LiveVideoPlane(
                byteArrayOf(9, 10, 11, 12, 13, 14, 15, 16),
                rowStride = 4,
                pixelStride = 1,
                bufferOffset = 8,
            ),
            u = LiveVideoPlane(byteArrayOf(4), rowStride = 2, pixelStride = 1, bufferOffset = 3),
            v = LiveVideoPlane(byteArrayOf(8), rowStride = 2, pixelStride = 1, bufferOffset = 3),
        )
        val packed = Yuv420888FramePacker.pack(frame)
        try {
            assertEquals(2, packed.width)
            assertEquals(2, packed.height)
            assertArrayEquals(byteArrayOf(11, 12, 15, 16, 8, 4), packed.nv21)
        } finally {
            packed.close()
            frame.close()
        }
    }

    @Test
    fun closingPackedFrameWipesItsNv21Buffer() {
        val frame = frame(
            width = 2,
            height = 2,
            y = LiveVideoPlane(byteArrayOf(1, 2, 3, 4), 2, 1),
            u = LiveVideoPlane(byteArrayOf(5), 1, 1),
            v = LiveVideoPlane(byteArrayOf(6), 1, 1),
        )
        val packed = Yuv420888FramePacker.pack(frame)
        val bytes = packed.nv21
        packed.close()
        packed.close()
        assertTrue(packed.isClosed)
        assertTrue(bytes.all { it == 0.toByte() })
        assertFalse(frame.isClosed)
        frame.close()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsClosedCameraFrame() {
        val frame = frame(
            width = 2,
            height = 2,
            y = LiveVideoPlane(byteArrayOf(1, 2, 3, 4), 2, 1),
            u = LiveVideoPlane(byteArrayOf(5), 1, 1),
            v = LiveVideoPlane(byteArrayOf(6), 1, 1),
        )
        frame.close()
        Yuv420888FramePacker.pack(frame)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPlaneStrideThatWouldReadBeyondOwnedBytes() {
        val frame = frame(
            width = 2,
            height = 2,
            y = LiveVideoPlane(byteArrayOf(1, 2, 3), rowStride = 3, pixelStride = 2),
            u = LiveVideoPlane(byteArrayOf(4), 1, 1),
            v = LiveVideoPlane(byteArrayOf(5), 1, 1),
        )
        Yuv420888FramePacker.pack(frame)
    }

    private fun frame(
        width: Int,
        height: Int,
        crop: IntArray = intArrayOf(0, 0, width, height),
        y: LiveVideoPlane,
        u: LiveVideoPlane,
        v: LiveVideoPlane,
    ) = LiveVideoFrame(
        sequenceNumber = 1,
        timestampNs = 1_000,
        width = width,
        height = height,
        rotationDegrees = 0,
        cropLeft = crop[0],
        cropTop = crop[1],
        cropRight = crop[2],
        cropBottom = crop[3],
        yPlane = y,
        uPlane = u,
        vPlane = v,
    )
}
