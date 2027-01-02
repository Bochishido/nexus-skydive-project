package com.bochishido.nexus.skydive.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTimestampMapperTest {
    @Test
    fun mapsReadBlockStartFromTheHardwareFramePosition() {
        val mapper = AudioTimestampMapper()

        val result = mapper.mapFrameStartTimestampNs(
            anchor = AudioTimestampAnchor(framePosition = 3_200L, nanoTimeNs = 1_200_000_000L),
            firstFramePosition = 1_600L,
            sampleCount = 1_600,
            readCompletedAtElapsedRealtimeNs = 1_400_000_000L,
        )

        assertEquals(1_100_000_000L, result)
    }

    @Test
    fun mapsSuccessiveBlocksUsingTheSameBootTimeAndSampleClock() {
        val mapper = AudioTimestampMapper()

        val first = mapper.mapFrameStartTimestampNs(
            AudioTimestampAnchor(1_600L, 1_000_000_000L),
            firstFramePosition = 0L,
            sampleCount = 1_600,
            readCompletedAtElapsedRealtimeNs = 1_200_000_000L,
        )
        val second = mapper.mapFrameStartTimestampNs(
            AudioTimestampAnchor(3_200L, 1_100_000_000L),
            firstFramePosition = 1_600L,
            sampleCount = 1_600,
            readCompletedAtElapsedRealtimeNs = 1_300_000_000L,
        )

        assertEquals(900_000_000L, first)
        assertEquals(1_000_000_000L, second)
    }

    @Test
    fun rejectsFramePositionRegressionAndClockRegression() {
        val frameRegression = AudioTimestampMapper()
        assertEquals(
            900_000_000L,
            frameRegression.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_000_000_000L),
                0L,
                1_600,
                1_200_000_000L,
            ),
        )
        assertNull(
            frameRegression.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_500L, 1_100_000_000L),
                1_600L,
                1_600,
                1_300_000_000L,
            ),
        )

        val clockRegression = AudioTimestampMapper()
        assertEquals(
            900_000_000L,
            clockRegression.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_000_000_000L),
                0L,
                1_600,
                1_200_000_000L,
            ),
        )
        assertNull(
            clockRegression.mapFrameStartTimestampNs(
                AudioTimestampAnchor(3_200L, 900_000_000L),
                1_600L,
                1_600,
                1_300_000_000L,
            ),
        )
    }

    @Test
    fun rejectsDuplicateAnchorAndImplausibleClockDrift() {
        val duplicateMapper = AudioTimestampMapper()
        assertEquals(
            900_000_000L,
            duplicateMapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_000_000_000L),
                0L,
                1_600,
                1_200_000_000L,
            ),
        )
        assertNull(
            duplicateMapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_100_000_000L),
                1_600L,
                1_600,
                1_300_000_000L,
            ),
        )

        val driftMapper = AudioTimestampMapper()
        assertEquals(
            900_000_000L,
            driftMapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_000_000_000L),
                0L,
                1_600,
                1_200_000_000L,
            ),
        )
        assertNull(
            driftMapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(3_200L, 1_500_000_000L),
                1_600L,
                1_600,
                1_700_000_000L,
            ),
        )
    }

    @Test
    fun rejectsStaleFutureAndNegativeMappedTimestamps() {
        val staleAnchor = AudioTimestampMapper(maxRecorderBufferBytes = 64_000).mapFrameStartTimestampNs(
            AudioTimestampAnchor(0L, 1_000_000_000L),
            firstFramePosition = 33_601L,
            sampleCount = 1_600,
            readCompletedAtElapsedRealtimeNs = 3_200_000_000L,
        )
        assertNull(staleAnchor)

        val staleCaptureTime = AudioTimestampMapper(maxRecorderBufferBytes = 64_000)
            .mapFrameStartTimestampNs(
                AudioTimestampAnchor(30_000L, 3_000_000_000L),
                firstFramePosition = 0L,
                sampleCount = 1_600,
                readCompletedAtElapsedRealtimeNs = 3_600_000_000L,
            )
        assertNull(staleCaptureTime)

        val futureTimestamp = AudioTimestampMapper().mapFrameStartTimestampNs(
            AudioTimestampAnchor(0L, 1_000_000_000L),
            firstFramePosition = 32_000L,
            sampleCount = 1_600,
            readCompletedAtElapsedRealtimeNs = 1_100_000_000L,
        )
        assertNull(futureTimestamp)

        val negativeTimestamp = AudioTimestampMapper().mapFrameStartTimestampNs(
            AudioTimestampAnchor(1_600L, 50_000_000L),
            firstFramePosition = 0L,
            sampleCount = 1_600,
            readCompletedAtElapsedRealtimeNs = 200_000_000L,
        )
        assertNull(negativeTimestamp)
    }

    @Test
    fun acceptsOffsetsWithinTheConfiguredRecorderBufferBudget() {
        val mapper = AudioTimestampMapper(maxRecorderBufferBytes = 64_000)

        val result = mapper.mapFrameStartTimestampNs(
            anchor = AudioTimestampAnchor(0L, 1_000_000_000L),
            firstFramePosition = 33_600L,
            sampleCount = 1_600,
            readCompletedAtElapsedRealtimeNs = 3_400_000_000L,
        )

        assertEquals(3_100_000_000L, result)
    }

    @Test
    fun rejectsLargeDriftOnShortSuccessiveAnchors() {
        val mapper = AudioTimestampMapper()
        assertEquals(
            900_000_000L,
            mapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_000_000_000L),
                firstFramePosition = 0L,
                sampleCount = 1_600,
                readCompletedAtElapsedRealtimeNs = 1_200_000_000L,
            ),
        )

        // The sample-position delta represents 100 ms, but the supplied clock
        // delta is 200 ms. A 100 ms discrepancy exceeds the 50 ms base tolerance.
        assertNull(
            mapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(3_200L, 1_200_000_000L),
                firstFramePosition = 1_600L,
                sampleCount = 1_600,
                readCompletedAtElapsedRealtimeNs = 1_400_000_000L,
            ),
        )
    }

    @Test
    fun rejectsRecorderBufferBudgetsOutsideTheGlobalBound() {
        val zeroBudget = runCatching { AudioTimestampMapper(0) }.exceptionOrNull()
        val overBudget = runCatching {
            AudioTimestampMapper(AudioCapturePolicy.MAX_RECORDER_BUFFER_BYTES + 1)
        }.exceptionOrNull()

        assertTrue(zeroBudget is IllegalArgumentException)
        assertTrue(overBudget is IllegalArgumentException)
    }

    @Test
    fun rejectsMalformedMetadataAndPositionOverflow() {
        val mapper = AudioTimestampMapper()
        val anchor = AudioTimestampAnchor(1_600L, 1_000_000_000L)

        assertNull(mapper.mapFrameStartTimestampNs(anchor.copy(framePosition = -1L), 0L, 1_600, 1_200_000_000L))
        assertNull(mapper.mapFrameStartTimestampNs(anchor.copy(nanoTimeNs = -1L), 0L, 1_600, 1_200_000_000L))
        assertNull(mapper.mapFrameStartTimestampNs(anchor, -1L, 1_600, 1_200_000_000L))
        assertNull(mapper.mapFrameStartTimestampNs(anchor, 0L, 0, 1_200_000_000L))
        assertNull(mapper.mapFrameStartTimestampNs(anchor, 0L, 1_601, 1_200_000_000L))
        assertNull(mapper.mapFrameStartTimestampNs(anchor, 0L, 1_600, -1L))
        assertNull(
            mapper.mapFrameStartTimestampNs(
                anchor.copy(framePosition = 0L),
                Long.MAX_VALUE - 10L,
                1_600,
                1_200_000_000L,
            ),
        )
    }

    @Test
    fun resetStartsANewRecorderFramePositionEpoch() {
        val mapper = AudioTimestampMapper()
        assertEquals(
            900_000_000L,
            mapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_000_000_000L),
                0L,
                1_600,
                1_200_000_000L,
            ),
        )

        mapper.reset()

        assertEquals(
            4_900_000_000L,
            mapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 5_000_000_000L),
                0L,
                1_600,
                5_200_000_000L,
            ),
        )
    }

    @Test
    fun invalidAnchorDoesNotReplaceTheLastAcceptedAnchor() {
        val mapper = AudioTimestampMapper()
        assertEquals(
            900_000_000L,
            mapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(1_600L, 1_000_000_000L),
                0L,
                1_600,
                1_200_000_000L,
            ),
        )

        assertNull(
            mapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(3_200L, 2_000_000_000L),
                1_600L,
                1_600,
                2_200_000_000L,
            ),
        )
        assertEquals(
            1_000_000_000L,
            mapper.mapFrameStartTimestampNs(
                AudioTimestampAnchor(3_200L, 1_100_000_000L),
                1_600L,
                1_600,
                1_300_000_000L,
            ),
        )
    }
}
