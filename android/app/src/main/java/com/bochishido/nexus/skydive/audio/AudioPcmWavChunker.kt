package com.bochishido.nexus.skydive.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Converts ordered PCM16 capture frames into bounded, canonical 16 kHz mono
 * WAV chunks. It keeps at most one ten-second PCM buffer and emits an owned
 * byte array only when a complete chunk is ready.
 *
 * This class does not persist, upload, transcribe or interpret audio.
 */
class AudioPcmWavChunker(
    chunkDurationMs: Int = DEFAULT_CHUNK_DURATION_MS,
    private val minimumFlushDurationMs: Int = MIN_FLUSH_DURATION_MS,
) {
    private val chunkSamples: Int
    private val minimumFlushSamples: Int
    private val pcmBuffer: ByteArray
    private var samplesInBuffer = 0
    private var chunkStartedAtNs = 0L
    private var chunkTimestampProvenance: AudioTimestampProvenance? = null
    private var nextChunkIndex = 0L
    private var lastFrameSequence: Long? = null
    private var lastFrameTimestampNs: Long? = null

    init {
        require(chunkDurationMs in MIN_FLUSH_DURATION_MS..MAX_CHUNK_DURATION_MS)
        require(minimumFlushDurationMs in MIN_FLUSH_DURATION_MS..chunkDurationMs)
        require(chunkDurationMs * AudioCapturePolicy.SAMPLE_RATE_HZ % 1_000 == 0)
        require(minimumFlushDurationMs * AudioCapturePolicy.SAMPLE_RATE_HZ % 1_000 == 0)
        chunkSamples = chunkDurationMs * AudioCapturePolicy.SAMPLE_RATE_HZ / 1_000
        minimumFlushSamples = minimumFlushDurationMs * AudioCapturePolicy.SAMPLE_RATE_HZ / 1_000
        pcmBuffer = ByteArray(chunkSamples * AudioCapturePolicy.BYTES_PER_SAMPLE)
    }

    /**
     * Returns one completed WAV chunk when the fixed duration is reached.
     * The sequence and timestamp checks reject frame reordering rather than
     * silently joining incompatible audio segments.
     */
    fun append(frame: AudioPcmFrame): AudioPcmWavChunk? {
        require(frame.sampleRateHz == AudioCapturePolicy.SAMPLE_RATE_HZ) { "UNSUPPORTED_SAMPLE_RATE" }
        require(frame.sequenceNumber >= 0L) { "INVALID_FRAME_SEQUENCE" }
        require(frame.frameStartedAtElapsedRealtimeNs >= 0L) { "INVALID_FRAME_TIMESTAMP" }
        require(frame.sampleCount in 1..AudioCapturePolicy.SAMPLES_PER_FRAME) { "INVALID_FRAME_SAMPLE_COUNT" }
        require(frame.pcm16le.size == frame.sampleCount * AudioCapturePolicy.BYTES_PER_SAMPLE) {
            "INVALID_FRAME_PCM_LENGTH"
        }
        val expectedDurationMs =
            frame.sampleCount.toLong() * 1_000L / AudioCapturePolicy.SAMPLE_RATE_HZ
        require(frame.durationMs == expectedDurationMs) { "INVALID_FRAME_DURATION" }

        val previousSequence = lastFrameSequence
        require(previousSequence == null || frame.sequenceNumber == previousSequence + 1L) {
            "NON_CONTIGUOUS_FRAME_SEQUENCE"
        }
        val previousTimestamp = lastFrameTimestampNs
        require(previousTimestamp == null || frame.frameStartedAtElapsedRealtimeNs >= previousTimestamp) {
            "NON_MONOTONIC_FRAME_TIMESTAMP"
        }

        var sourceSampleOffset = 0
        var completedChunk: AudioPcmWavChunk? = null
        while (sourceSampleOffset < frame.sampleCount) {
            if (samplesInBuffer == 0) {
                chunkStartedAtNs = frame.frameStartedAtElapsedRealtimeNs +
                    sourceSampleOffset.toLong() * 1_000_000_000L /
                    AudioCapturePolicy.SAMPLE_RATE_HZ
                chunkTimestampProvenance = frame.timestampProvenance
            } else if (chunkTimestampProvenance != frame.timestampProvenance) {
                chunkTimestampProvenance = AudioTimestampProvenance.MIXED
            }

            val count = minOf(frame.sampleCount - sourceSampleOffset, chunkSamples - samplesInBuffer)
            val sourceByteOffset = sourceSampleOffset * AudioCapturePolicy.BYTES_PER_SAMPLE
            val targetByteOffset = samplesInBuffer * AudioCapturePolicy.BYTES_PER_SAMPLE
            val byteCount = count * AudioCapturePolicy.BYTES_PER_SAMPLE
            System.arraycopy(frame.pcm16le, sourceByteOffset, pcmBuffer, targetByteOffset, byteCount)

            sourceSampleOffset += count
            samplesInBuffer += count

            if (samplesInBuffer == chunkSamples) {
                // AudioRecord may return a short or partial read. Preserve the
                // unconsumed tail of that same frame in the next WAV buffer
                // instead of returning early and silently dropping samples.
                check(completedChunk == null) { "MULTIPLE_CHUNKS_PER_AUDIO_FRAME" }
                completedChunk = buildChunk()
                clearPcmBuffer()
            }
        }

        lastFrameSequence = frame.sequenceNumber
        lastFrameTimestampNs = frame.frameStartedAtElapsedRealtimeNs
        return completedChunk
    }

    /**
     * Emits a final partial chunk only when it contains at least one second
     * of audio. Shorter fragments are zeroed and discarded.
     */
    fun flush(): AudioPcmWavChunk? {
        if (samplesInBuffer < minimumFlushSamples) {
            clearPcmBuffer()
            return null
        }
        val chunk = buildChunk()
        clearPcmBuffer()
        return chunk
    }

    /** Clears pending PCM immediately. */
    fun clear() {
        clearPcmBuffer()
        lastFrameSequence = null
        lastFrameTimestampNs = null
    }

    private fun buildChunk(): AudioPcmWavChunk {
        val sampleCount = samplesInBuffer
        val dataBytes = sampleCount * AudioCapturePolicy.BYTES_PER_SAMPLE
        val wav = ByteBuffer.allocate(WAV_HEADER_BYTES + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray(Charsets.US_ASCII))
        wav.putInt(36 + dataBytes)
        wav.put("WAVE".toByteArray(Charsets.US_ASCII))
        wav.put("fmt ".toByteArray(Charsets.US_ASCII))
        wav.putInt(16) // PCM fmt chunk length
        wav.putShort(1) // integer PCM
        wav.putShort(AudioCapturePolicy.CHANNEL_COUNT.toShort())
        wav.putInt(AudioCapturePolicy.SAMPLE_RATE_HZ)
        wav.putInt(AudioCapturePolicy.SAMPLE_RATE_HZ * AudioCapturePolicy.BYTES_PER_SAMPLE)
        wav.putShort(AudioCapturePolicy.BYTES_PER_SAMPLE.toShort())
        wav.putShort(16)
        wav.put("data".toByteArray(Charsets.US_ASCII))
        wav.putInt(dataBytes)
        wav.put(pcmBuffer, 0, dataBytes)

        return AudioPcmWavChunk(
            chunkIndex = nextChunkIndex++,
            startedAtElapsedRealtimeNs = chunkStartedAtNs,
            sampleCount = sampleCount,
            durationMs = sampleCount.toLong() * 1_000L / AudioCapturePolicy.SAMPLE_RATE_HZ,
            wavPcm16Mono = wav.array(),
            timestampProvenance = checkNotNull(chunkTimestampProvenance),
        )
    }

    private fun clearPcmBuffer() {
        pcmBuffer.fill(0)
        samplesInBuffer = 0
        chunkStartedAtNs = 0L
        chunkTimestampProvenance = null
    }

    companion object {
        const val MIN_FLUSH_DURATION_MS = 1_000
        const val DEFAULT_CHUNK_DURATION_MS = 10_000
        const val MAX_CHUNK_DURATION_MS = 10_000
        const val WAV_HEADER_BYTES = 44
    }
}

data class AudioPcmWavChunk(
    val chunkIndex: Long,
    val startedAtElapsedRealtimeNs: Long,
    val sampleCount: Int,
    val durationMs: Long,
    val wavPcm16Mono: ByteArray,
    val timestampProvenance: AudioTimestampProvenance = AudioTimestampProvenance.READ_COMPLETION_ESTIMATE,
) {
    /** Clears this chunk's sensitive PCM buffer; safe to call more than once. */
    fun wipePcm() {
        wavPcm16Mono.fill(0)
    }
}
