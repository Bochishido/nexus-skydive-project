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
        // Use realistic dimensions so the encoder is tested with its production
        // minimum maxDimension rather than bypassing its constructor contract.
        val width = 160
        val height = 80
        val y = ByteArray(width * height) { index -> (72 + index % 96).toByte() }
        val u = ByteArray((width / 2) * (height / 2)) { index -> (96 + index % 32).toByte() }
        val v = ByteArray((width / 2) * (height / 2)) { index -> (144 + index % 32).toByte() }
        val frame = LiveVideoFrame(
            sequenceNumber = 1L,
            timestampNs = 1_000_000_000L,
            width = width,
            height = height,
            rotationDegrees = 90,
            cropLeft = 0,
            cropTop = 0,
            cropRight = width,
            cropBottom = height,
            yPlane = LiveVideoPlane(y, rowStride = width, pixelStride = 1),
            uPlane = LiveVideoPlane(u, rowStride = width / 2, pixelStride = 1),
            vPlane = LiveVideoPlane(v, rowStride = width / 2, pixelStride = 1),
        )

        var jpeg: ByteArray? = null
        try {
            jpeg = Yuv420888JpegEncoder(
                maxDimension = 64,
                jpegQuality = 85,
            ).encode(frame)

            check(jpeg!!.size in 1..Yuv420888JpegEncoder.MAX_OUTPUT_BYTES)
            check(jpeg!![0] == 0xFF.toByte() && jpeg!![1] == 0xD8.toByte()) {
                "Encoded payload does not have a JPEG SOI marker."
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg!!, 0, jpeg!!.size, bounds)
            // The source scales to 64x32, then the 90-degree transform swaps axes.
            assertEquals(32, bounds.outWidth)
            assertEquals(64, bounds.outHeight)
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
