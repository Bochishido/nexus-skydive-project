package com.bochishido.nexus.skydive.camera

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Yuv420888JpegEncoderInstrumentedTest {
    @Test
    fun encodesRotatedFrameToBoundedJpegAndWipesOwnedSourcePlanesOnClose() {
        val y = ByteArray(16 * 8) { index -> (72 + index % 96).toByte() }
        val u = ByteArray(8 * 4) { index -> (96 + index % 32).toByte() }
        val v = ByteArray(8 * 4) { index -> (144 + index % 32).toByte() }
        val frame = LiveVideoFrame(
            sequenceNumber = 1L,
            timestampNs = 1_000_000_000L,
            width = 16,
            height = 8,
            rotationDegrees = 90,
            cropLeft = 0,
            cropTop = 0,
            cropRight = 16,
            cropBottom = 8,
            yPlane = LiveVideoPlane(y, rowStride = 16, pixelStride = 1),
            uPlane = LiveVideoPlane(u, rowStride = 8, pixelStride = 1),
            vPlane = LiveVideoPlane(v, rowStride = 8, pixelStride = 1),
        )

        var jpeg: ByteArray? = null
        try {
            jpeg = Yuv420888JpegEncoder(
                maxDimension = 12,
                jpegQuality = 85,
            ).encode(frame)

            check(jpeg!!.size in 1..Yuv420888JpegEncoder.MAX_OUTPUT_BYTES)
            check(jpeg!![0] == 0xFF.toByte() && jpeg!![1] == 0xD8.toByte()) {
                "Encoded payload does not have a JPEG SOI marker."
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg!!, 0, jpeg!!.size, bounds)
            assertEquals(6, bounds.outWidth)
            assertEquals(12, bounds.outHeight)
        } finally {
            jpeg?.fill(0)
            frame.close()
        }

        assertTrue(frame.isClosed)
        assertTrue(y.all { it == 0.toByte() })
        assertTrue(u.all { it == 0.toByte() })
        assertTrue(v.all { it == 0.toByte() })
    }
}
