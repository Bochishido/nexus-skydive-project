package com.bochishido.nexus.skydive.model

/**
 * Memory and payload limits for one local live audiovisual model request.
 *
 * Audio is expected to be a complete, model-compatible bounded segment
 * (for example a short WAV byte array), not an open-ended PCM stream. Images
 * are a single bounded encoded frame. The caller remains responsible for
 * converting CameraX YUV planes with correct strides, crop and rotation.
 */
object LiveMultimodalInputPolicy {
    const val MAX_IMAGE_BYTES = 2 * 1024 * 1024
    const val MAX_AUDIO_BYTES = 512 * 1024
    const val MAX_TOTAL_MEDIA_BYTES = MAX_IMAGE_BYTES + MAX_AUDIO_BYTES

    fun isWithinBounds(imageBytes: Int?, audioBytes: Int?): Boolean {
        if (imageBytes == null && audioBytes == null) return false

        var totalBytes = 0L
        if (imageBytes != null) {
            if (imageBytes !in 1..MAX_IMAGE_BYTES) return false
            totalBytes += imageBytes.toLong()
        }
        if (audioBytes != null) {
            if (audioBytes !in 1..MAX_AUDIO_BYTES) return false
            totalBytes += audioBytes.toLong()
        }
        return totalBytes in 1L..MAX_TOTAL_MEDIA_BYTES.toLong()
    }
}
