package com.bochishido.nexus.skydive.audio

/**
 * One AudioRecord stream-position/time anchor. The caller must request
 * AudioTimestamp.TIMEBASE_BOOTTIME so [nanoTimeNs] shares the elapsed-realtime clock.
 */
internal data class AudioTimestampAnchor(
    val framePosition: Long,
    val nanoTimeNs: Long,
)

/**
 * Maps the first sample of an AudioRecord.read() block onto elapsed-realtime nanoseconds.
 *
 * An instance belongs to one AudioRecord recording session. Android resets the
 * stream frame counter when startRecording() follows stop(), so anchor history
 * must not leak between recording sessions.
 *
 * Only bounded, monotonic and internally consistent anchors are accepted.
 */
internal class AudioTimestampMapper(
    maxRecorderBufferBytes: Int = AudioCapturePolicy.MAX_RECORDER_BUFFER_BYTES,
) {
    private val maxAnchorDistanceFrames: Long
    private val maxCaptureAgeNs: Long
    private var lastAcceptedAnchor: AudioTimestampAnchor? = null

    init {
        require(maxRecorderBufferBytes in 1..AudioCapturePolicy.MAX_RECORDER_BUFFER_BYTES) {
            "INVALID_RECORDER_BUFFER_SIZE"
        }
        // The stream timestamp can lead or trail the app's read cursor by the
        // bounded AudioRecord buffer. Add one read block for boundary rounding.
        maxAnchorDistanceFrames =
            maxRecorderBufferBytes.toLong() / AudioCapturePolicy.BYTES_PER_SAMPLE +
                AudioCapturePolicy.SAMPLES_PER_FRAME.toLong()
        maxCaptureAgeNs =
            maxAnchorDistanceFrames * NANOSECONDS_PER_SECOND /
                AudioCapturePolicy.SAMPLE_RATE_HZ +
                MAX_CAPTURE_AGE_MARGIN_NS
    }

    /**
     * Returns the first-sample time for this read block, or null if the anchor
     * is malformed, stale, future-dated, regressing, discontinuous or implausible.
     *
     * [firstFramePosition] is the number of PCM sample frames already read from
     * this AudioRecord session before the current block.
     */
    fun mapFrameStartTimestampNs(
        anchor: AudioTimestampAnchor,
        firstFramePosition: Long,
        sampleCount: Int,
        readCompletedAtElapsedRealtimeNs: Long,
    ): Long? {
        if (
            anchor.framePosition < 0L ||
            anchor.nanoTimeNs < 0L ||
            firstFramePosition < 0L ||
            sampleCount !in 1..AudioCapturePolicy.SAMPLES_PER_FRAME ||
            readCompletedAtElapsedRealtimeNs < 0L
        ) return null

        val sampleCountLong = sampleCount.toLong()
        if (firstFramePosition > Long.MAX_VALUE - sampleCountLong) return null

        val offsetFrames = if (firstFramePosition >= anchor.framePosition) {
            val distance = firstFramePosition - anchor.framePosition
            if (distance > maxAnchorDistanceFrames) return null
            distance
        } else {
            val distance = anchor.framePosition - firstFramePosition
            if (distance > maxAnchorDistanceFrames) return null
            -distance
        }

        val previous = lastAcceptedAnchor
        if (previous != null && !isConsistentSuccessor(previous, anchor)) return null

        // offsetFrames is bounded by the configured recorder buffer, so this
        // multiplication remains safely inside Long for the permitted 1 MiB maximum.
        val offsetNs = offsetFrames * NANOSECONDS_PER_SECOND /
            AudioCapturePolicy.SAMPLE_RATE_HZ
        val mappedTimestampNs = try {
            Math.addExact(anchor.nanoTimeNs, offsetNs)
        } catch (_: ArithmeticException) {
            return null
        }
        if (mappedTimestampNs < 0L) return null

        if (mappedTimestampNs > readCompletedAtElapsedRealtimeNs) {
            if (mappedTimestampNs - readCompletedAtElapsedRealtimeNs > MAX_FUTURE_SKEW_NS) {
                return null
            }
        } else if (readCompletedAtElapsedRealtimeNs - mappedTimestampNs > maxCaptureAgeNs) {
            return null
        }

        // Invalid anchors never replace the previous accepted baseline.
        lastAcceptedAnchor = anchor
        return mappedTimestampNs
    }

    /** Clear anchor history when the AudioRecord stream is restarted. */
    fun reset() {
        lastAcceptedAnchor = null
    }

    private fun isConsistentSuccessor(
        previous: AudioTimestampAnchor,
        current: AudioTimestampAnchor,
    ): Boolean {
        if (
            current.framePosition <= previous.framePosition ||
            current.nanoTimeNs <= previous.nanoTimeNs
        ) return false

        val frameDelta = current.framePosition - previous.framePosition
        val maxAnchorIntervalFrames =
            AudioCapturePolicy.SAMPLE_RATE_HZ.toLong() * MAX_ANCHOR_INTERVAL_MS / 1_000L
        if (frameDelta > maxAnchorIntervalFrames) return false

        val expectedDeltaNs = frameDelta * NANOSECONDS_PER_SECOND /
            AudioCapturePolicy.SAMPLE_RATE_HZ
        val actualDeltaNs = current.nanoTimeNs - previous.nanoTimeNs
        val driftNs = if (actualDeltaNs >= expectedDeltaNs) {
            actualDeltaNs - expectedDeltaNs
        } else {
            expectedDeltaNs - actualDeltaNs
        }
        val allowedDriftNs = maxOf(
            MAX_BASE_ANCHOR_DRIFT_NS,
            expectedDeltaNs / ANCHOR_DRIFT_RATIO_DENOMINATOR,
        )
        return driftNs <= allowedDriftNs
    }

    companion object {
        private const val NANOSECONDS_PER_SECOND = 1_000_000_000L
        private const val MAX_ANCHOR_INTERVAL_MS = 60_000L
        private const val ANCHOR_DRIFT_RATIO_DENOMINATOR = 100L
        private const val MAX_BASE_ANCHOR_DRIFT_NS = 250_000_000L
        private const val MAX_FUTURE_SKEW_NS = 100_000_000L
        private const val MAX_CAPTURE_AGE_MARGIN_NS = 250_000_000L
    }
}
