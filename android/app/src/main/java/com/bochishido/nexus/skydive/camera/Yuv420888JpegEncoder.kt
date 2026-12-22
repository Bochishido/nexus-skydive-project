package com.bochishido.nexus.skydive.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import java.io.ByteArrayOutputStream

/**
 * Converts one bounded owned CameraX YUV frame to a model-ready JPEG.
 *
 * Processing is synchronous and intended for Dispatchers.IO. It downsizes to
 * a small visual context frame, applies camera rotation, and returns one
 * bounded JPEG byte array without writing a temporary media file.
 *
 * Input frame ownership stays with the caller. All intermediate packed YUV,
 * JPEG, output-stream and bitmap storage is wiped/released before returning.
 */
class Yuv420888JpegEncoder(
    private val maxDimension: Int = DEFAULT_MAX_DIMENSION,
    private val jpegQuality: Int = DEFAULT_JPEG_QUALITY,
    private val maxOutputBytes: Int = MAX_OUTPUT_BYTES,
) {
    init {
        require(maxDimension in 64..LiveVideoFramePolicy.MAX_DIMENSION)
        require(jpegQuality in 40..95)
        require(maxOutputBytes in 1..LiveVideoFramePolicy.MAX_FRAME_BYTES.toInt())
    }

    fun encode(frame: LiveVideoFrame): ByteArray {
        val packed = Yuv420888FramePacker.pack(frame)
        try {
            val intermediateJpeg = WipingByteArrayOutputStream()
            try {
                val success = YuvImage(
                    packed.nv21,
                    ImageFormat.NV21,
                    packed.width,
                    packed.height,
                    null,
                ).compressToJpeg(
                    Rect(0, 0, packed.width, packed.height),
                    jpegQuality,
                    intermediateJpeg,
                )
                check(success) { "YUV_TO_JPEG_COMPRESSION_FAILED" }

                val encoded = intermediateJpeg.toByteArray()
                try {
                    val options = BitmapFactory.Options().apply { inMutable = true }
                    val source = BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options)
                        ?: error("JPEG_FRAME_DECODE_FAILED")
                    try {
                        val rotation = normalizeRotation(frame.rotationDegrees)
                        val rotated = if (rotation == 0) {
                            source
                        } else {
                            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                            Bitmap.createBitmap(
                                source,
                                0,
                                0,
                                source.width,
                                source.height,
                                matrix,
                                true,
                            )
                        }
                        try {
                            val scale = minOf(
                                1.0,
                                maxDimension.toDouble() / maxOf(rotated.width, rotated.height).toDouble(),
                            )
                            val outputWidth = (rotated.width * scale).toInt().coerceAtLeast(1)
                            val outputHeight = (rotated.height * scale).toInt().coerceAtLeast(1)
                            val outputBitmap =
                                if (outputWidth == rotated.width && outputHeight == rotated.height) {
                                    rotated
                                } else {
                                    Bitmap.createScaledBitmap(rotated, outputWidth, outputHeight, true)
                                }
                            try {
                                val output = WipingByteArrayOutputStream()
                                try {
                                    check(outputBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)) {
                                        "JPEG_FRAME_ENCODING_FAILED"
                                    }
                                    val result = output.toByteArray()
                                    if (result.isEmpty() || result.size > maxOutputBytes) {
                                        result.fill(0)
                                        error("ENCODED_JPEG_EXCEEDS_MEMORY_BOUND")
                                    }
                                    return result
                                } finally {
                                    output.wipe()
                                }
                            } finally {
                                if (outputBitmap !== rotated) wipeAndRecycle(outputBitmap)
                            }
                        } finally {
                            if (rotated !== source) wipeAndRecycle(rotated)
                        }
                    } finally {
                        wipeAndRecycle(source)
                    }
                } finally {
                    encoded.fill(0)
                }
            } finally {
                intermediateJpeg.wipe()
            }
        } finally {
            packed.close()
        }
    }

    private fun normalizeRotation(rotationDegrees: Int): Int {
        require(rotationDegrees % 90 == 0) { "INVALID_CAMERA_ROTATION" }
        return ((rotationDegrees % 360) + 360) % 360
    }

    private fun wipeAndRecycle(bitmap: Bitmap) {
        runCatching { bitmap.eraseColor(Color.TRANSPARENT) }
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    companion object {
        const val DEFAULT_MAX_DIMENSION = 640
        const val DEFAULT_JPEG_QUALITY = 75
        const val MAX_OUTPUT_BYTES = 2 * 1024 * 1024
    }
}

/** ByteArrayOutputStream whose internal backing array can be explicitly zeroed. */
private class WipingByteArrayOutputStream : ByteArrayOutputStream() {
    fun wipe() {
        buf.fill(0)
        reset()
    }
}
