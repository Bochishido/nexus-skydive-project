package com.bochishido.nexus.skydive.audio

/** Clock source used to establish an audio frame or chunk's first-sample time. */
enum class AudioTimestampProvenance {
    /** AudioRecord frame-position mapping using AudioTimestamp.TIMEBASE_BOOTTIME. */
    AUDIORECORD_BOOTTIME,
    /** Estimate derived from SystemClock.elapsedRealtimeNanos() after AudioRecord.read(). */
    READ_COMPLETION_ESTIMATE,
}

/**
 * Deterministic bounds for the foreground microphone capture path.
 * Model availability is deliberately not required: capture and inference are
 * separate permissions/capabilities.
 */
object AudioCapturePolicy {
    const val SAMPLE_RATE_HZ = 16_000
    const val CHANNEL_COUNT = 1
    const val BYTES_PER_SAMPLE = 2
    const val FRAME_DURATION_MS = 100
    const val SAMPLES_PER_FRAME = SAMPLE_RATE_HZ * FRAME_DURATION_MS / 1_000
    const val FRAME_BYTES = SAMPLES_PER_FRAME * BYTES_PER_SAMPLE
    const val MAX_RECORDER_BUFFER_BYTES = 1_048_576

    fun canStart(permissionGranted: Boolean, alreadyCapturing: Boolean): Boolean =
        permissionGranted && !alreadyCapturing

    fun recorderBufferSizeBytes(platformMinimumBytes: Int): Int? {
        if (platformMinimumBytes <= 0 || platformMinimumBytes > MAX_RECORDER_BUFFER_BYTES) return null
        return maxOf(platformMinimumBytes, FRAME_BYTES * 4)
            .takeIf { it <= MAX_RECORDER_BUFFER_BYTES }
    }

    /**
     * Explicit fallback estimate used only when AudioRecord.getTimestamp() reports
     * ERROR_INVALID_OPERATION. It is not interchangeable with an AudioRecord anchor.
     */
    fun frameStartTimestampNs(readCompletedAtElapsedRealtimeNs: Long, sampleCount: Int): Long? {
        if (readCompletedAtElapsedRealtimeNs < 0L || sampleCount !in 1..SAMPLES_PER_FRAME) return null
        val durationNs = sampleCount.toLong() * 1_000_000_000L / SAMPLE_RATE_HZ
        if (readCompletedAtElapsedRealtimeNs < durationNs) return null
        return readCompletedAtElapsedRealtimeNs - durationNs
    }
}
