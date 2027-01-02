package com.bochishido.nexus.skydive.audio

/**
 * Provenance of an audio block's start time.
 *
 * HARDWARE_BOOTTIME is mapped from AudioRecord's capture-frame timestamp.
 * READ_COMPLETION_ESTIMATE is a conservative fallback, not an equivalent clock measurement.
 * MIXED is used only when a WAV chunk spans blocks with different provenance.
 */
enum class AudioTimestampProvenance {
    HARDWARE_BOOTTIME,
    READ_COMPLETION_ESTIMATE,
    MIXED,
}

data class AudioTimestampAnchor(
    val framePosition: Long,
    val timestampNs: Long,
)

data class AudioFrameTiming(
    val startedAtElapsedRealtimeNs: Long,
    val provenance: AudioTimestampProvenance,
)

/**
 * Maps AudioRecord stream-frame positions into the BOOTTIME clock domain.
 *
 * Create one mapper per AudioRecord session. Reset it when that recorder is replaced.
 * Invalid, stale, discontinuous or unavailable hardware anchors fall back to the
 * read-completion estimate. The mapper never silently clamps a regressing timestamp.
 */
class AudioTimestampMapper(
    private val sampleRateHz: Int = AudioCapturePolicy.SAMPLE_RATE_HZ,
    private val maxAnchorDistanceMs: Long = DEFAULT_MAX_ANCHOR_DISTANCE_MS,
    private val maxAnchorDriftMs: Long = DEFAULT_MAX_ANCHOR_DRIFT_MS,
) {
    private var lastAnchorFramePosition: Long? = null
    private var lastAnchorTimestampNs: Long? = null
    private var lastMappedStartNs: Long? = null
    private var fallbackSessionStartNs: Long? = null
    private var sessionProvenance: AudioTimestampProvenance? = null

    init {
        require(sampleRateHz > 0)
        require(maxAnchorDistanceMs in 1L..60_000L)
        require(maxAnchorDriftMs in 0L..60_000L)
    }

    /**
     * [framesReadBeforeBlock] is the number of PCM sample frames already delivered
     * by this AudioRecord session before the current read. [anchor] may be null
     * when getTimestamp() is unavailable.
     */
    fun mapBlock(
        anchor: AudioTimestampAnchor?,
        framesReadBeforeBlock: Long,
        sampleCount: Int,
        readCompletedAtNs: Long,
    ): AudioFrameTiming? {
        if (framesReadBeforeBlock < 0L || sampleCount !in 1..AudioCapturePolicy.SAMPLES_PER_FRAME) {
            return null
        }
        val fallbackBase = fallbackSessionStartNs
            ?: AudioCapturePolicy.frameStartTimestampNs(readCompletedAtNs, sampleCount)?.also {
                fallbackSessionStartNs = it
            }
            ?: return null
        // Anchor the fallback clock once, then advance by the number of samples
        // actually delivered. AudioRecord can drain buffered reads faster than
        // real time; per-read completion times would compress the audio timeline.
        val fallbackOffset = framesToNs(framesReadBeforeBlock) ?: return null
        val fallbackStart = try {
            Math.addExact(fallbackBase, fallbackOffset)
        } catch (_: ArithmeticException) {
            return null
        }
        val blockEndFrame = try {
            Math.addExact(framesReadBeforeBlock, sampleCount.toLong())
        } catch (_: ArithmeticException) {
            return null
        }

        // Keep one clock source for the lifetime of an AudioRecord session.
        // Switching between hardware and read-completion estimates mid-stream can
        // move timestamps backwards because the fallback cannot know input latency.
        val hardwareStart = if (sessionProvenance == AudioTimestampProvenance.READ_COMPLETION_ESTIMATE) {
            null
        } else {
            anchor?.let {
                mapHardwareAnchor(
                    it,
                    framesReadBeforeBlock,
                    blockEndFrame,
                    readCompletedAtNs,
                )
            }
        }

        val previousMapped = lastMappedStartNs
        val selected = if (hardwareStart != null &&
            (previousMapped == null || hardwareStart >= previousMapped)
        ) {
            sessionProvenance = AudioTimestampProvenance.HARDWARE_BOOTTIME
            AudioFrameTiming(hardwareStart, AudioTimestampProvenance.HARDWARE_BOOTTIME)
        } else {
            if (previousMapped != null && fallbackStart < previousMapped) return null
            sessionProvenance = AudioTimestampProvenance.READ_COMPLETION_ESTIMATE
            AudioFrameTiming(fallbackStart, AudioTimestampProvenance.READ_COMPLETION_ESTIMATE)
        }

        lastMappedStartNs = selected.startedAtElapsedRealtimeNs
        return selected
    }

    /** Clears all frame and clock history before a new AudioRecord session. */
    fun reset() {
        lastAnchorFramePosition = null
        lastAnchorTimestampNs = null
        lastMappedStartNs = null
        fallbackSessionStartNs = null
        sessionProvenance = null
    }

    private fun mapHardwareAnchor(
        anchor: AudioTimestampAnchor,
        blockStartFrame: Long,
        blockEndFrame: Long,
        readCompletedAtNs: Long,
    ): Long? {
        if (anchor.framePosition < 0L || anchor.timestampNs <= 0L) return null

        val previousFrame = lastAnchorFramePosition
        val previousTime = lastAnchorTimestampNs
        if (previousFrame != null && previousTime != null) {
            if (anchor.framePosition <= previousFrame || anchor.timestampNs <= previousTime) return null

            val frameDelta = anchor.framePosition - previousFrame
            val timeDelta = anchor.timestampNs - previousTime
            val expectedDelta = framesToNs(frameDelta) ?: return null
            if (absoluteDifference(timeDelta, expectedDelta) > maxAnchorDriftNs()) return null
        }

        val maxDistanceFrames = maxAnchorDistanceFrames()
        val distanceFromBlock = when {
            anchor.framePosition < blockStartFrame -> blockStartFrame - anchor.framePosition
            anchor.framePosition > blockEndFrame -> anchor.framePosition - blockEndFrame
            else -> 0L
        }
        if (distanceFromBlock > maxDistanceFrames) return null
        val frameOffset = blockStartFrame - anchor.framePosition
        val offsetNs = framesToNs(frameOffset) ?: return null
        val mapped = try {
            Math.addExact(anchor.timestampNs, offsetNs)
        } catch (_: ArithmeticException) {
            return null
        }
        if (mapped < 0L || mapped > readCompletedAtNs) return null
        if (readCompletedAtNs - mapped > maxAnchorDistanceNs()) return null

        // Accept only a plausible anchor. A rejected anchor must not poison the next one.
        lastAnchorFramePosition = anchor.framePosition
        lastAnchorTimestampNs = anchor.timestampNs
        return mapped
    }

    private fun framesToNs(frames: Long): Long? = try {
        Math.multiplyExact(frames, NANOS_PER_SECOND) / sampleRateHz
    } catch (_: ArithmeticException) {
        null
    }

    private fun maxAnchorDistanceFrames(): Long =
        maxAnchorDistanceMs * sampleRateHz / 1_000L

    private fun maxAnchorDistanceNs(): Long =
        maxAnchorDistanceMs * NANOS_PER_MILLISECOND

    private fun maxAnchorDriftNs(): Long =
        maxAnchorDriftMs * NANOS_PER_MILLISECOND

    private fun absoluteDifference(first: Long, second: Long): Long {
        if (first >= second) return first - second
        return second - first
    }

    companion object {
        const val DEFAULT_MAX_ANCHOR_DISTANCE_MS = 2_000L
        const val DEFAULT_MAX_ANCHOR_DRIFT_MS = 250L
        private const val NANOS_PER_SECOND = 1_000_000_000L
        private const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}
