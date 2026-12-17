package com.bochishido.nexus.skydive.camera

import kotlin.math.min
import kotlin.math.roundToInt

/** Pure permission, byte and dimension bounds for one user-initiated camera still. */
object CameraCapturePolicy {
    const val MAX_SOURCE_JPEG_BYTES = 24L * 1024L * 1024L
    const val MAX_MODEL_IMAGE_BYTES = 6L * 1024L * 1024L
    const val MAX_MODEL_IMAGE_DIMENSION = 1_280

    data class ImageDimensions(val width: Int, val height: Int)

    fun canStart(permissionGranted: Boolean, alreadyActive: Boolean): Boolean =
        permissionGranted && !alreadyActive

    fun isSourceCaptureSizeAllowed(bytes: Long): Boolean =
        bytes in 1L..MAX_SOURCE_JPEG_BYTES

    fun isModelInputSizeAllowed(bytes: Long): Boolean =
        bytes in 1L..MAX_MODEL_IMAGE_BYTES

    /** Preserves aspect ratio and never upscales. */
    fun boundedDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        maxDimension: Int = MAX_MODEL_IMAGE_DIMENSION,
    ): ImageDimensions? {
        if (sourceWidth <= 0 || sourceHeight <= 0 || maxDimension <= 0) return null
        val scale = min(
            1.0,
            maxDimension.toDouble() / maxOf(sourceWidth, sourceHeight).toDouble(),
        )
        return ImageDimensions(
            width = (sourceWidth * scale).roundToInt().coerceAtLeast(1),
            height = (sourceHeight * scale).roundToInt().coerceAtLeast(1),
        )
    }

    /** Power-of-two decode sampling bounds the intermediate bitmap before final resize. */
    fun decodeSampleSize(
        sourceWidth: Int,
        sourceHeight: Int,
        maxDimension: Int = MAX_MODEL_IMAGE_DIMENSION,
    ): Int {
        require(sourceWidth > 0 && sourceHeight > 0 && maxDimension > 0)
        var sampleSize = 1
        val largest = maxOf(sourceWidth, sourceHeight)
        while (largest.toLong() / sampleSize.toLong() > maxDimension.toLong() * 2L &&
            sampleSize <= (1 shl 29)
        ) {
            sampleSize *= 2
        }
        return sampleSize
    }
}
