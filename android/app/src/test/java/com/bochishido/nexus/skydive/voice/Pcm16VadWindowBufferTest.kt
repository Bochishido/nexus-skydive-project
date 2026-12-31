package com.bochishido.nexus.skydive.voice

import com.bochishido.nexus.skydive.audio.AudioPcmFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Pcm16VadWindowBufferTest {
    @Test
    fun splitsHundredMillisecondFramesWithoutDroppingBoundarySamples() {
        val buffer = Pcm16VadWindowBuffer()
        val first = buffer.append(frame(0, 0L, 1_000))

        assertEquals(3, first.size)
        assertEquals(64, buffer.pendingSampleCount)
        assertEquals(0L, first[0].startedAtElapsedRealtimeNs)
        assertEquals(32_000_000L, first[1].startedAtElapsedRealtimeNs)
        assertEquals(64_000_000L, first[2].startedAtElapsedRealtimeNs)
        assertEquals(1_000.toShort(), first[0].samples.first())
        assertEquals(1_000.toShort(), first[2].samples.last())

        val second = buffer.append(frame(1, 100_000_000L, 2_000))
        assertEquals(3, second.size)
        assertEquals(128, buffer.pendingSampleCount)
        assertEquals(96_000_000L, second[0].startedAtElapsedRealtimeNs)
        assertEquals(128_000_000L, second[1].startedAtElapsedRealtimeNs)
        assertEquals(160_000_000L, second[2].startedAtElapsedRealtimeNs)
        assertEquals(1_000.toShort(), second[0].samples.first())
        assertEquals(2_000.toShort(), second[0].samples.last())
        assertEquals(2_000.toShort(), second[2].samples.last())
    }

    @Test
    fun resetDiscardsPartialWindowAndRestartsSequence() {
        val buffer = Pcm16VadWindowBuffer()
        buffer.append(frame(0, 0L, 100))
        assertEquals(64, buffer.pendingSampleCount)

        buffer.reset()

        assertEquals(0, buffer.pendingSampleCount)
        val next = buffer.append(frame(0, 500_000_000L, 200))
        assertEquals(3, next.size)
        assertEquals(500_000_000L, next.first().startedAtElapsedRealtimeNs)
    }

    @Test
    fun rejectsMalformedFramesAndNonContiguousSequenceNumbers() {
        val buffer = Pcm16VadWindowBuffer()
        val invalidBytes = frame(0, 0L, 100).copy(pcm16le = ByteArray(10))
        assertTrue(runCatching { buffer.append(invalidBytes) }.exceptionOrNull() is IllegalArgumentException)

        buffer.append(frame(0, 0L, 100))
        assertTrue(
            runCatching { buffer.append(frame(2, 100_000_000L, 200)) }
                .exceptionOrNull()?.message?.contains("NON_CONTIGUOUS_AUDIO_FRAME") == true
        )
    }

    private fun frame(sequence: Long, timestampNs: Long, value: Int): AudioPcmFrame {
        val samples = ShortArray(1_600) { value.toShort() }
        val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            .apply { samples.forEach(::putShort) }
            .array()
        return AudioPcmFrame(
            sequenceNumber = sequence,
            frameStartedAtElapsedRealtimeNs = timestampNs,
            sampleRateHz = 16_000,
            sampleCount = samples.size,
            durationMs = 100,
            normalizedRms = 0.1f,
            pcm16le = bytes,
        )
    }
}
