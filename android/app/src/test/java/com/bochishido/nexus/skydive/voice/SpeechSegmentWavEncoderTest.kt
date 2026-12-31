package com.bochishido.nexus.skydive.voice

import com.bochishido.nexus.skydive.asr.NaraSarAsrPolicy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechSegmentWavEncoderTest {
    @Test
    fun padsShortUtterancesToTheMinimumNaraChunkLength() {
        val segment = SpeechSegment(
            pcm16 = ShortArray(5_000) { 123 },
            startedAtElapsedRealtimeNs = 10_000L,
            endedAtElapsedRealtimeNs = 322_500_000L,
            endReason = SpeechSegmentEndReason.END_OF_SPEECH,
        )

        val chunk = SpeechSegmentWavEncoder.encode(segment, chunkIndex = 4)
        val buffer = ByteBuffer.wrap(chunk.wavPcm16Mono).order(ByteOrder.LITTLE_ENDIAN)

        assertEquals(4L, chunk.chunkIndex)
        assertEquals(null, chunk.voiceTurnId)
        assertEquals(1_000L, chunk.durationMs)
        assertEquals(NaraSarAsrPolicy.SAMPLE_RATE_HZ, buffer.getInt(24))
        assertEquals(32_000, buffer.getInt(40))
        assertEquals(44 + 32_000, chunk.wavPcm16Mono.size)
        assertEquals(123.toShort(), buffer.getShort(44))
        assertEquals(0.toShort(), buffer.getShort(44 + 5_000 * 2))
    }

    @Test
    fun carriesTheVoiceTurnIdThroughTheWavAdapter() {
        val segment = SpeechSegment(
            pcm16 = ShortArray(16_000) { 7 },
            startedAtElapsedRealtimeNs = 10L,
            endedAtElapsedRealtimeNs = 1_000_000_010L,
            endReason = SpeechSegmentEndReason.MAX_DURATION,
        )
        val chunk = SpeechSegmentWavEncoder.encode(segment, chunkIndex = 3, voiceTurnId = "turn-123")
        assertEquals("turn-123", chunk.voiceTurnId)
    }

    @Test
    fun preservesLongUtterancesWithinTheTenSecondLimit() {
        val segment = SpeechSegment(
            pcm16 = ShortArray(32_000) { 456 },
            startedAtElapsedRealtimeNs = 0L,
            endedAtElapsedRealtimeNs = 2_000_000_000L,
            endReason = SpeechSegmentEndReason.USER_STOP,
        )
        val chunk = SpeechSegmentWavEncoder.encode(segment, chunkIndex = 0)
        assertEquals(2_000L, chunk.durationMs)
        assertEquals(32_000, chunk.sampleCount)
        assertTrue(NaraSarAsrPolicy.isValidChunk(chunk.sampleCount))
    }

    @Test
    fun rejectsUtterancesAboveTheNaraMaximum() {
        val segment = SpeechSegment(
            pcm16 = ShortArray(NaraSarAsrPolicy.MAX_CHUNK_SAMPLES + 1),
            startedAtElapsedRealtimeNs = 0L,
            endedAtElapsedRealtimeNs = 0L,
            endReason = SpeechSegmentEndReason.MAX_DURATION,
        )
        assertTrue(runCatching { SpeechSegmentWavEncoder.encode(segment, 0) }.isFailure)
    }
}
