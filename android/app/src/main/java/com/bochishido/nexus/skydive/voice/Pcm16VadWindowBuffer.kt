package com.bochishido.nexus.skydive.voice

import com.bochishido.nexus.skydive.audio.AudioCapturePolicy
import com.bochishido.nexus.skydive.audio.AudioPcmFrame

/**
 * Re-packetizes AudioRecord frames into the fixed 32 ms windows used by Silero
 * VAD at 16 kHz. A 100 ms source frame does not divide evenly by 32 ms, so the
 * remaining samples are held in one fixed-size window until the next frame.
 *
 * This buffer does not retain more than 511 PCM samples between calls.
 */
class Pcm16VadWindowBuffer {
    private val pending = ShortArray(VoiceActivitySegmenter.WINDOW_SAMPLES)
    private var pendingSamples = 0
    private var pendingStartedAtNs: Long? = null
    private var previousSequence: Long? = null
    private var previousFrameStartedAtNs: Long? = null

    val pendingSampleCount: Int
        get() = pendingSamples

    @Synchronized
    fun append(frame: AudioPcmFrame): List<Pcm16VadWindow> {
        require(frame.sampleRateHz == SAMPLE_RATE_HZ) { "VAD_SOURCE_SAMPLE_RATE_INVALID" }
        require(frame.sequenceNumber >= 0L) { "VAD_SOURCE_SEQUENCE_INVALID" }
        require(frame.frameStartedAtElapsedRealtimeNs >= 0L) { "VAD_SOURCE_TIMESTAMP_INVALID" }
        require(frame.sampleCount in 1..AudioCapturePolicy.SAMPLES_PER_FRAME) {
            "VAD_SOURCE_SAMPLE_COUNT_INVALID"
        }
        require(frame.pcm16le.size == frame.sampleCount * BYTES_PER_SAMPLE) {
            "VAD_SOURCE_PCM_LENGTH_INVALID"
        }
        val expectedDurationMs =
            frame.sampleCount.toLong() * 1_000L / SAMPLE_RATE_HZ
        require(frame.durationMs == expectedDurationMs) { "VAD_SOURCE_DURATION_INVALID" }

        val oldSequence = previousSequence
        require(oldSequence == null || frame.sequenceNumber == oldSequence + 1L) {
            "NON_CONTIGUOUS_AUDIO_FRAME"
        }
        val oldTimestamp = previousFrameStartedAtNs
        require(oldTimestamp == null || frame.frameStartedAtElapsedRealtimeNs >= oldTimestamp) {
            "NON_MONOTONIC_AUDIO_TIMESTAMP"
        }

        val completed = ArrayList<Pcm16VadWindow>(
            (pendingSamples + frame.sampleCount) / VoiceActivitySegmenter.WINDOW_SAMPLES
        )
        for (sampleIndex in 0 until frame.sampleCount) {
            if (pendingSamples == 0) {
                pendingStartedAtNs = frame.frameStartedAtElapsedRealtimeNs +
                    sampleIndex.toLong() * NANOS_PER_SECOND / SAMPLE_RATE_HZ
            }

            val byteOffset = sampleIndex * BYTES_PER_SAMPLE
            val low = frame.pcm16le[byteOffset].toInt() and 0xff
            val high = frame.pcm16le[byteOffset + 1].toInt()
            pending[pendingSamples++] = (low or (high shl 8)).toShort()

            if (pendingSamples == pending.size) {
                val startNs = checkNotNull(pendingStartedAtNs)
                completed += Pcm16VadWindow(
                    samples = pending.copyOf(),
                    startedAtElapsedRealtimeNs = startNs,
                )
                pending.fill(0)
                pendingSamples = 0
                pendingStartedAtNs = null
            }
        }

        previousSequence = frame.sequenceNumber
        previousFrameStartedAtNs = frame.frameStartedAtElapsedRealtimeNs
        return completed
    }

    /** Wipes a partial window and forgets the current AudioRecord sequence. */
    @Synchronized
    fun reset() {
        pending.fill(0)
        pendingSamples = 0
        pendingStartedAtNs = null
        previousSequence = null
        previousFrameStartedAtNs = null
    }

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val BYTES_PER_SAMPLE = 2
        private const val NANOS_PER_SECOND = 1_000_000_000L
    }
}

data class Pcm16VadWindow(
    val samples: ShortArray,
    val startedAtElapsedRealtimeNs: Long,
)
