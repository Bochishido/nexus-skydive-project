package com.bochishido.nexus.skydive.asr

import kotlin.math.sqrt

/** Deterministic admission and preprocessing rules matching the Nara SAR release. */
object NaraSarAsrPolicy {
    const val SAMPLE_RATE_HZ = 16_000
    const val CHANNELS = 1
    const val BYTES_PER_SAMPLE = 2
    const val MIN_CHUNK_DURATION_MS = 1_000
    const val MAX_CHUNK_DURATION_MS = 10_000
    const val MAX_CHUNK_SAMPLES = SAMPLE_RATE_HZ * MAX_CHUNK_DURATION_MS / 1_000
    const val VOCAB_SIZE = 9_865
    const val BLANK_ID = 0
    const val BEAM_WIDTH = 16
    const val TOP_K = 10
    const val CPU_THREADS = 2
    const val MIN_AVAILABLE_MEMORY_BYTES = 1_073_741_824L

    fun canInitialize(availableMemoryBytes: Long, systemLowMemory: Boolean): Boolean =
        !systemLowMemory && availableMemoryBytes >= MIN_AVAILABLE_MEMORY_BYTES

    fun canInstall(availableStorageBytes: Long): Boolean =
        availableStorageBytes >= NaraSarModelCatalog.requiredStorageBytes

    fun isValidChunk(sampleCount: Int, sampleRateHz: Int = SAMPLE_RATE_HZ): Boolean =
        sampleRateHz == SAMPLE_RATE_HZ &&
            sampleCount in (SAMPLE_RATE_HZ * MIN_CHUNK_DURATION_MS / 1_000)..MAX_CHUNK_SAMPLES

    /** Nara's exact per-chunk zero-mean / unit-variance normalization with epsilon 1e-5. */
    fun normalizePcm16(samples: ShortArray): FloatArray {
        require(isValidChunk(samples.size)) { "NARA_SAR_AUDIO_CHUNK_OUT_OF_RANGE" }
        var mean = 0.0
        for (sample in samples) mean += sample.toDouble() / 32_768.0
        mean /= samples.size

        val values = FloatArray(samples.size)
        var squared = 0.0
        for (index in samples.indices) {
            val centered = samples[index].toDouble() / 32_768.0 - mean
            values[index] = centered.toFloat()
            squared += centered * centered
        }
        val scale = sqrt(squared / samples.size + 1e-5)
        require(scale.isFinite() && scale > 0.0) { "NARA_SAR_AUDIO_NORMALIZATION_FAILED" }
        for (index in values.indices) {
            values[index] = (values[index] / scale).toFloat()
        }
        return values
    }
}
