package com.bochishido.nexus.skydive.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPcmWavChunkerTest {
    @Test
    fun emitsCanonicalTenSecondMonoPcm16Wav() {
        val chunker = AudioPcmWavChunker()
        var result: AudioPcmWavChunk? = null

        repeat(100) { index ->
            result = chunker.append(frame(index.toLong(), index * 100_000_000L))
            if (index < 99) assertNull(result)
        }

        val chunk = assertNotNullAndReturn(result)
        assertEquals(0L, chunk.chunkIndex)
        assertEquals(10_000L, chunk.durationMs)
        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, chunk.timestampProvenance)
        assertEquals(160_000, chunk.sampleCount)
        assertEquals(320_044, chunk.wavPcm16Mono.size)
        assertEquals("RIFF", String(chunk.wavPcm16Mono, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(chunk.wavPcm16Mono, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(chunk.wavPcm16Mono, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(chunk.wavPcm16Mono, 36, 4, Charsets.US_ASCII))
        val header = ByteBuffer.wrap(chunk.wavPcm16Mono).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(320_036, header.getInt(4))
        assertEquals(1, header.getShort(20).toInt())
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(16_000, header.getInt(24))
        assertEquals(32_000, header.getInt(28))
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(320_000, header.getInt(40))
    }

    @Test
    fun emitsConsecutiveChunksWithoutGrowingTheInternalWindow() {
        val chunker = AudioPcmWavChunker()
        var first: AudioPcmWavChunk? = null
        var second: AudioPcmWavChunk? = null

        repeat(200) { index ->
            val chunk = chunker.append(frame(index.toLong(), index * 100_000_000L))
            if (chunk != null && first == null) first = chunk else if (chunk != null) second = chunk
        }

        assertEquals(0L, assertNotNullAndReturn(first).chunkIndex)
        assertEquals(1L, assertNotNullAndReturn(second).chunkIndex)
        assertEquals(10_000L, second?.durationMs)
    }

    @Test
    fun flushEmitsOnlyPartialChunksAtLeastOneSecondLong() {
        val shortChunker = AudioPcmWavChunker()
        repeat(9) { shortChunker.append(frame(it.toLong(), it * 100_000_000L)) }
        assertNull(shortChunker.flush())

        val partialChunker = AudioPcmWavChunker()
        repeat(15) { partialChunker.append(frame(it.toLong(), it * 100_000_000L)) }
        val partial = assertNotNullAndReturn(partialChunker.flush())
        assertEquals(1_500L, partial.durationMs)
        assertEquals(48_044, partial.wavPcm16Mono.size)
        assertNull(partialChunker.flush())
    }

    @Test
    fun preservesSamplesWhenChunkBoundaryFallsInsideAnAudioFrame() {
        val chunker = AudioPcmWavChunker(chunkDurationMs = 1_501)
        var completed: AudioPcmWavChunk? = null

        // Fifteen full 100 ms frames leave a 1 ms gap to the 1,501 ms
        // boundary. The next 100 ms frame must split across two chunks.
        repeat(16) { index ->
            val chunk = chunker.append(frame(index.toLong(), index * 100_000_000L))
            if (chunk != null) completed = chunk
        }

        val first = assertNotNullAndReturn(completed)
        assertEquals(1_501L, first.durationMs)
        assertEquals(24_016, first.sampleCount)

        // The 99 ms frame tail must remain buffered, then combine with ten
        // further frames into a complete >=1 second partial chunk.
        repeat(10) { index ->
            assertNull(
                chunker.append(
                    frame(
                        sequence = 16L + index,
                        timestampNs = (16L + index) * 100_000_000L,
                    ),
                ),
            )
        }

        val remainder = assertNotNullAndReturn(chunker.flush())
        assertEquals(1_099L, remainder.durationMs)
        assertEquals(17_584, remainder.sampleCount)
        assertEquals(1_501_000_000L, remainder.startedAtElapsedRealtimeNs)
        val firstPreservedSample = ByteBuffer.wrap(remainder.wavPcm16Mono)
            .order(ByteOrder.LITTLE_ENDIAN)
            .getShort(AudioPcmWavChunker.WAV_HEADER_BYTES)
            .toInt()
        assertEquals(1_600, firstPreservedSample)
    }

    @Test
    fun rejectsOutOfOrderOrDuplicatedFrames() {
        val chunker = AudioPcmWavChunker()
        // Keep the accepted baseline timestamp positive so the later
        // sequence-valid frame can genuinely be out of time order.
        chunker.append(frame(0L, 100_000_000L))
        val sequenceFailure = runCatching { chunker.append(frame(2L, 200_000_000L)) }.exceptionOrNull()
        assertNotNull(sequenceFailure)
        assertTrue(sequenceFailure?.message?.contains("NON_CONTIGUOUS_FRAME_SEQUENCE") == true)

        val timestampFailure = runCatching { chunker.append(frame(1L, 99_000_000L)) }.exceptionOrNull()
        assertNotNull(timestampFailure)
        assertTrue(timestampFailure?.message?.contains("NON_MONOTONIC_FRAME_TIMESTAMP") == true)
    }

    @Test
    fun rejectsMalformedPcmFrameMetadata() {
        val chunker = AudioPcmWavChunker()
        val invalid = frame(0L, 0L).copy(sampleCount = 1_601)
        val failure = runCatching { chunker.append(invalid) }.exceptionOrNull()
        assertNotNull(failure)
        assertFalse(chunker.flush() != null)
    }

    @Test
    fun clearDiscardsPendingAudioAndResetsOrderingState() {
        val chunker = AudioPcmWavChunker()
        chunker.append(frame(0L, 0L))
        chunker.clear()
        assertNull(chunker.flush())
        assertNull(chunker.append(frame(0L, 0L)))
    }

    @Test
    fun completedChunkWipeClearsPcmAndIsIdempotent() {
        val chunker = AudioPcmWavChunker(chunkDurationMs = 1_000)
        var chunk: AudioPcmWavChunk? = null
        repeat(10) { index ->
            chunk = chunker.append(frame(index.toLong(), index * 100_000_000L))
        }
        val output = assertNotNullAndReturn(chunk)
        assertTrue(output.wavPcm16Mono.any { it.toInt() != 0 })

        output.wipePcm()
        assertTrue(output.wavPcm16Mono.all { it.toInt() == 0 })
        output.wipePcm()
        assertTrue(output.wavPcm16Mono.all { it.toInt() == 0 })
    }

    @Test
    fun chunkerOwnsPcmBeforeCaptureCanWipeTheTransportFrame() {
        val chunker = AudioPcmWavChunker(chunkDurationMs = 1_000)
        val originalSample = 12_345.toShort()
        val transportPcm = ByteBuffer.allocate(1_600 * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .apply { repeat(1_600) { putShort(originalSample) } }
            .array()

        assertNull(
            chunker.append(
                frame(0L, 0L).copy(pcm16le = transportPcm),
            ),
        )
        // AndroidMicrophoneCapture wipes this transport array after Flow.emit returns.
        transportPcm.fill(0)

        var completed: AudioPcmWavChunk? = null
        repeat(9) { index ->
            completed = chunker.append(
                frame(
                    sequence = index.toLong() + 1L,
                    timestampNs = (index.toLong() + 1L) * 100_000_000L,
                ),
            )
        }

        val output = assertNotNullAndReturn(completed)
        val firstOutputSample = ByteBuffer.wrap(output.wavPcm16Mono)
            .order(ByteOrder.LITTLE_ENDIAN)
            .getShort(AudioPcmWavChunker.WAV_HEADER_BYTES)
            .toInt()
        assertEquals(originalSample.toInt(), firstOutputSample)
    }

    @Test
    fun marksChunkMixedWhenTimestampProvenanceChangesWithinItsAudioWindow() {
        val chunker = AudioPcmWavChunker()
        var completed: AudioPcmWavChunk? = null

        repeat(100) { index ->
            val provenance = if (index == 0) {
                AudioTimestampProvenance.READ_COMPLETION_ESTIMATE
            } else {
                AudioTimestampProvenance.HARDWARE_BOOTTIME
            }
            val chunk = chunker.append(frame(index.toLong(), index * 100_000_000L, provenance))
            if (chunk != null) completed = chunk
        }

        assertEquals(AudioTimestampProvenance.MIXED, assertNotNullAndReturn(completed).timestampProvenance)
    }

    private fun frame(
        sequence: Long,
        timestampNs: Long,
        provenance: AudioTimestampProvenance = AudioTimestampProvenance.READ_COMPLETION_ESTIMATE,
    ): AudioPcmFrame {
        val samples = ShortArray(1_600) { index -> ((index % 100) * 100).toShort() }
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
            timestampProvenance = provenance,
        )
    }

    private fun assertNotNullAndReturn(chunk: AudioPcmWavChunk?): AudioPcmWavChunk {
        assertNotNull(chunk)
        return chunk!!
    }
}
