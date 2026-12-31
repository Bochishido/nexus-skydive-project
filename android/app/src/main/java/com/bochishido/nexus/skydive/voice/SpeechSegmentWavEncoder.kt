package com.bochishido.nexus.skydive.voice

import com.bochishido.nexus.skydive.asr.NaraSarAsrPolicy
import com.bochishido.nexus.skydive.audio.AudioPcmWavChunk
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encodes a VAD-completed utterance as bounded canonical PCM16 WAV for Nara SAR. */
object SpeechSegmentWavEncoder {
    const val WAV_HEADER_BYTES = 44

    fun encode(
        segment: SpeechSegment,
        chunkIndex: Long,
        voiceTurnId: String? = null,
    ): AudioPcmWavChunk {
        require(chunkIndex >= 0L) { "SPEECH_SEGMENT_INDEX_INVALID" }
        require(segment.pcm16.isNotEmpty()) { "SPEECH_SEGMENT_EMPTY" }
        require(segment.pcm16.size <= NaraSarAsrPolicy.MAX_CHUNK_SAMPLES) {
            "SPEECH_SEGMENT_TOO_LARGE"
        }

        // Nara SAR accepts chunks from one to ten seconds. Pad short natural
        // utterances with transient silence instead of dropping short commands.
        val outputSamples = maxOf(
            segment.pcm16.size,
            NaraSarAsrPolicy.SAMPLE_RATE_HZ * NaraSarAsrPolicy.MIN_CHUNK_DURATION_MS / 1_000,
        )
        require(NaraSarAsrPolicy.isValidChunk(outputSamples)) { "SPEECH_SEGMENT_DURATION_INVALID" }
        val dataBytes = outputSamples * NaraSarAsrPolicy.BYTES_PER_SAMPLE
        val output = ByteBuffer.allocate(WAV_HEADER_BYTES + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        output.put("RIFF".toByteArray(Charsets.US_ASCII))
        output.putInt(36 + dataBytes)
        output.put("WAVE".toByteArray(Charsets.US_ASCII))
        output.put("fmt ".toByteArray(Charsets.US_ASCII))
        output.putInt(16)
        output.putShort(1)
        output.putShort(NaraSarAsrPolicy.CHANNELS.toShort())
        output.putInt(NaraSarAsrPolicy.SAMPLE_RATE_HZ)
        output.putInt(NaraSarAsrPolicy.SAMPLE_RATE_HZ * NaraSarAsrPolicy.BYTES_PER_SAMPLE)
        output.putShort(NaraSarAsrPolicy.BYTES_PER_SAMPLE.toShort())
        output.putShort(16)
        output.put("data".toByteArray(Charsets.US_ASCII))
        output.putInt(dataBytes)
        segment.pcm16.forEach { output.putShort(it) }
        repeat(outputSamples - segment.pcm16.size) { output.putShort(0) }

        return AudioPcmWavChunk(
            chunkIndex = chunkIndex,
            startedAtElapsedRealtimeNs = segment.startedAtElapsedRealtimeNs,
            sampleCount = outputSamples,
            durationMs = outputSamples.toLong() * 1_000L / NaraSarAsrPolicy.SAMPLE_RATE_HZ,
            wavPcm16Mono = output.array(),
            voiceTurnId = voiceTurnId,
        )
    }
}
