package com.bochishido.nexus.skydive.voice

import java.util.ArrayDeque
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class SpeechSegmentEndReason {
    END_OF_SPEECH,
    MAX_DURATION,
    USER_STOP,
}

data class SpeechSegment(
    val pcm16: ShortArray,
    val startedAtElapsedRealtimeNs: Long,
    val endedAtElapsedRealtimeNs: Long,
    val endReason: SpeechSegmentEndReason,
)

data class VoiceActivityUpdate(
    val speechStarted: Boolean,
    val speechEnded: Boolean,
    val speechActive: Boolean,
    val completedSegment: SpeechSegment?,
)

/**
 * Converts per-window speech probabilities into bounded utterances.
 *
 * The probability is supplied by a streaming VAD model (Silero in the planned
 * runtime adapter); this class owns only deterministic turn boundaries and
 * bounded PCM retention. It does not infer speech from loudness.
 *
 * Input windows are 512 PCM16 samples at 16 kHz (32 ms). The pre-roll protects
 * initial consonants, hysteresis tolerates brief probability dips, and a
 * maximum segment size keeps the output within Nara SAR's 1–10 second limit.
 */
class VoiceActivitySegmenter(
    private val startThreshold: Float = DEFAULT_START_THRESHOLD,
    private val endThreshold: Float = DEFAULT_END_THRESHOLD,
    minSpeechDurationMs: Int = DEFAULT_MIN_SPEECH_DURATION_MS,
    endSilenceDurationMs: Int = DEFAULT_END_SILENCE_DURATION_MS,
    preRollDurationMs: Int = DEFAULT_PRE_ROLL_DURATION_MS,
    trailingPaddingMs: Int = DEFAULT_TRAILING_PADDING_MS,
    maxSegmentDurationMs: Int = DEFAULT_MAX_SEGMENT_DURATION_MS,
) {
    private data class PreRollWindow(
        val samples: ShortArray,
        val startedAtNs: Long,
    )

    private val minSpeechSamples = millisecondsToSamples(minSpeechDurationMs)
    private val requiredSilenceSamples = ceilToWindowSamples(millisecondsToSamples(endSilenceDurationMs))
    private val preRollSamples = millisecondsToSamples(preRollDurationMs)
    private val trailingPaddingSamples = millisecondsToSamples(trailingPaddingMs)
    private val maxSegmentSamples = floorToWindowSamples(millisecondsToSamples(maxSegmentDurationMs))
    private val maxPreRollWindows = preRollSamples / WINDOW_SAMPLES
    private val preRoll = ArrayDeque<PreRollWindow>()
    private var utterance = ShortArray(maxSegmentSamples)
    private var utteranceSampleCount = 0
    private var speechSampleCount = 0
    private var silenceSampleCount = 0
    private var utteranceStartedAtNs = 0L
    private var speechActive = false
    // Barge-in is signalled only after enough sustained speech to reject short
    // clicks/noise; audio is still buffered from the first positive VAD window.
    private var speechStartAnnounced = false
    private var lastWindowStartNs: Long? = null

    init {
        require(startThreshold.isFinite() && startThreshold in 0f..1f) {
            "VAD_START_THRESHOLD_INVALID"
        }
        require(endThreshold.isFinite() && endThreshold in 0f..1f && endThreshold < startThreshold) {
            "VAD_END_THRESHOLD_INVALID"
        }
        require(minSpeechDurationMs > 0) { "VAD_MIN_SPEECH_DURATION_INVALID" }
        require(endSilenceDurationMs > 0) { "VAD_END_SILENCE_DURATION_INVALID" }
        require(preRollDurationMs >= 0 && preRollDurationMs % 32 == 0) {
            "VAD_PRE_ROLL_MUST_ALIGN_TO_WINDOWS"
        }
        require(trailingPaddingMs >= 0 && trailingPaddingMs % 32 == 0) {
            "VAD_TRAILING_PADDING_MUST_ALIGN_TO_WINDOWS"
        }
        require(maxSegmentDurationMs >= 1_000 && maxSegmentSamples > preRollSamples) {
            "VAD_MAX_SEGMENT_DURATION_INVALID"
        }
    }

    val isSpeechActive: Boolean
        get() = speechActive

    /** Current retained PCM samples, including pre-roll when a turn is active. */
    val bufferedSampleCount: Int
        get() = utteranceSampleCount

    /**
     * Consume one VAD window and its matching PCM samples.
     *
     * Timestamps must be monotonic. A segment is emitted after sustained
     * silence, at the bounded maximum duration, or when [flush] is called.
     */
    @Synchronized
    fun process(
        pcm16Window: ShortArray,
        speechProbability: Float,
        windowStartedAtElapsedRealtimeNs: Long,
    ): VoiceActivityUpdate {
        require(pcm16Window.size == WINDOW_SAMPLES) { "VAD_WINDOW_SIZE_INVALID" }
        require(speechProbability.isFinite() && speechProbability in 0f..1f) {
            "VAD_PROBABILITY_INVALID"
        }
        require(windowStartedAtElapsedRealtimeNs >= 0L) { "VAD_TIMESTAMP_INVALID" }
        val previousTimestamp = lastWindowStartNs
        require(previousTimestamp == null || windowStartedAtElapsedRealtimeNs > previousTimestamp) {
            "VAD_TIMESTAMP_NOT_MONOTONIC"
        }
        lastWindowStartNs = windowStartedAtElapsedRealtimeNs

        if (!speechActive) {
            if (speechProbability >= startThreshold) {
                beginSpeech(pcm16Window, windowStartedAtElapsedRealtimeNs)
                val speechStarted = confirmSpeechStartIfReady()
                return VoiceActivityUpdate(
                    speechStarted = speechStarted,
                    speechEnded = false,
                    speechActive = true,
                    completedSegment = null,
                )
            }
            appendPreRoll(pcm16Window, windowStartedAtElapsedRealtimeNs)
            return VoiceActivityUpdate(false, false, false, null)
        }

        appendToUtterance(pcm16Window)
        if (speechProbability >= endThreshold) {
            speechSampleCount += WINDOW_SAMPLES
            silenceSampleCount = 0
        } else {
            silenceSampleCount += WINDOW_SAMPLES
        }

        val speechStarted = confirmSpeechStartIfReady()

        if (silenceSampleCount >= requiredSilenceSamples) {
            val completed = buildSegment(SpeechSegmentEndReason.END_OF_SPEECH, trimTrailingSilence = true)
            seedPreRollFromUtteranceTail()
            clearCurrentUtterance()
            speechActive = false
            return VoiceActivityUpdate(false, true, false, completed)
        }

        if (utteranceSampleCount >= maxSegmentSamples) {
            val completed = buildSegment(SpeechSegmentEndReason.MAX_DURATION, trimTrailingSilence = false)
            continueWithOverlap()
            return VoiceActivityUpdate(speechStarted, false, true, completed)
        }

        return VoiceActivityUpdate(speechStarted, false, true, null)
    }

    /**
     * Flush the active turn on an explicit user Stop or session shutdown.
     * No speech is emitted for a short noise burst below the minimum duration.
     */
    @Synchronized
    fun flush(): SpeechSegment? {
        if (!speechActive) {
            clearPreRoll()
            return null
        }
        val completed = buildSegment(SpeechSegmentEndReason.USER_STOP, trimTrailingSilence = true)
        clearCurrentUtterance()
        clearPreRoll()
        speechActive = false
        lastWindowStartNs = null
        return completed
    }

    /** Discard buffered speech and VAD timing state after cancellation or failure. */
    @Synchronized
    fun reset() {
        clearPreRoll()
        clearCurrentUtterance()
        speechActive = false
        lastWindowStartNs = null
    }

    private fun beginSpeech(window: ShortArray, timestampNs: Long) {
        val firstPreRoll = preRoll.peekFirst()
        utteranceStartedAtNs = firstPreRoll?.startedAtNs ?: timestampNs
        utteranceSampleCount = 0
        speechSampleCount = 0
        silenceSampleCount = 0
        while (preRoll.isNotEmpty()) {
            val retained = preRoll.removeFirst()
            appendToUtterance(retained.samples)
            retained.samples.fill(0)
        }
        appendToUtterance(window)
        speechSampleCount = WINDOW_SAMPLES
        speechActive = true
    }

    private fun confirmSpeechStartIfReady(): Boolean {
        if (speechStartAnnounced || speechSampleCount < minSpeechSamples) return false
        speechStartAnnounced = true
        return true
    }

    private fun appendPreRoll(window: ShortArray, timestampNs: Long) {
        if (maxPreRollWindows == 0) return
        preRoll.addLast(PreRollWindow(window.copyOf(), timestampNs))
        while (preRoll.size > maxPreRollWindows) {
            preRoll.removeFirst().samples.fill(0)
        }
    }

    private fun appendToUtterance(window: ShortArray) {
        require(utteranceSampleCount + window.size <= maxSegmentSamples) {
            "VAD_UTTERANCE_BUFFER_OVERFLOW"
        }
        window.copyInto(utterance, destinationOffset = utteranceSampleCount)
        utteranceSampleCount += window.size
    }

    private fun buildSegment(
        reason: SpeechSegmentEndReason,
        trimTrailingSilence: Boolean,
    ): SpeechSegment? {
        if (!speechStartAnnounced || speechSampleCount == 0 || utteranceSampleCount == 0) return null
        val trimSamples = if (trimTrailingSilence) {
            min(utteranceSampleCount, max(0, silenceSampleCount - trailingPaddingSamples))
        } else {
            0
        }
        val outputCount = utteranceSampleCount - trimSamples
        if (outputCount <= 0) return null
        val pcm = utterance.copyOf(outputCount)
        val durationNs = outputCount.toLong() * NANOS_PER_SECOND / SAMPLE_RATE_HZ
        return SpeechSegment(
            pcm16 = pcm,
            startedAtElapsedRealtimeNs = utteranceStartedAtNs,
            endedAtElapsedRealtimeNs = utteranceStartedAtNs + durationNs,
            endReason = reason,
        )
    }

    private fun seedPreRollFromUtteranceTail() {
        clearPreRoll()
        if (maxPreRollWindows == 0 || utteranceSampleCount == 0) return
        val samplesToKeep = min(utteranceSampleCount, preRollSamples)
        val firstSample = utteranceSampleCount - samplesToKeep
        val startNs = utteranceStartedAtNs +
            firstSample.toLong() * NANOS_PER_SECOND / SAMPLE_RATE_HZ
        var offset = firstSample
        while (offset < utteranceSampleCount) {
            val take = min(WINDOW_SAMPLES, utteranceSampleCount - offset)
            preRoll.addLast(
                PreRollWindow(
                    samples = utterance.copyOfRange(offset, offset + take),
                    startedAtNs = startNs + (offset - firstSample).toLong() * NANOS_PER_SECOND / SAMPLE_RATE_HZ,
                ),
            )
            offset += take
        }
    }

    private fun continueWithOverlap() {
        val overlapCount = min(preRollSamples, utteranceSampleCount)
        val overlapStart = utteranceSampleCount - overlapCount
        val overlap = utterance.copyOfRange(overlapStart, utteranceSampleCount)
        val nextStartNs = utteranceStartedAtNs +
            overlapStart.toLong() * NANOS_PER_SECOND / SAMPLE_RATE_HZ
        val pendingSilenceSamples = silenceSampleCount
        val wasSpeechStartAnnounced = speechStartAnnounced
        clearCurrentUtterance()
        utteranceStartedAtNs = nextStartNs
        overlap.copyInto(utterance)
        overlap.fill(0)
        utteranceSampleCount = overlapCount
        // The overlap provides audio context, not new speech evidence. Keep the
        // silence hangover so a pause spanning the segment boundary ends on time.
        speechSampleCount = 0
        silenceSampleCount = pendingSilenceSamples
        speechActive = true
        speechStartAnnounced = wasSpeechStartAnnounced
    }

    /** Zero every retained pre-roll copy before dropping its reference. */
    private fun clearPreRoll() {
        while (preRoll.isNotEmpty()) {
            preRoll.removeFirst().samples.fill(0)
        }
    }

    private fun clearCurrentUtterance() {
        utterance.fill(0)
        utteranceSampleCount = 0
        speechSampleCount = 0
        silenceSampleCount = 0
        utteranceStartedAtNs = 0L
        speechStartAnnounced = false
    }

    private fun millisecondsToSamples(milliseconds: Int): Int =
        (milliseconds.toLong() * SAMPLE_RATE_HZ / 1_000L).toInt()

    private fun ceilToWindowSamples(samples: Int): Int =
        ((samples + WINDOW_SAMPLES - 1) / WINDOW_SAMPLES) * WINDOW_SAMPLES

    private fun floorToWindowSamples(samples: Int): Int =
        (samples / WINDOW_SAMPLES) * WINDOW_SAMPLES

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val WINDOW_SAMPLES = 512
        const val WINDOW_DURATION_NS = 32_000_000L
        const val DEFAULT_START_THRESHOLD = 0.60f
        const val DEFAULT_END_THRESHOLD = 0.45f
        const val DEFAULT_MIN_SPEECH_DURATION_MS = 250
        const val DEFAULT_END_SILENCE_DURATION_MS = 600
        const val DEFAULT_PRE_ROLL_DURATION_MS = 160
        const val DEFAULT_TRAILING_PADDING_MS = 128
        const val DEFAULT_MAX_SEGMENT_DURATION_MS = 10_000
        const val MAX_SEGMENT_SAMPLES =
            (DEFAULT_MAX_SEGMENT_DURATION_MS * SAMPLE_RATE_HZ / 1_000 / WINDOW_SAMPLES) * WINDOW_SAMPLES
        private const val NANOS_PER_SECOND = 1_000_000_000L
    }
}
