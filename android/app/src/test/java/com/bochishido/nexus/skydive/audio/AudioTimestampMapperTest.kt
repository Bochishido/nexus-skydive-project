package com.bochishido.nexus.skydive.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTimestampMapperTest {
    @Test
    fun mapsAudioRecordFramePositionIntoElapsedRealtimeBoottime() {
        val mapper = AudioTimestampMapper()
        val timing = mapper.mapBlock(
            anchor = AudioTimestampAnchor(framePosition = 3_200L, timestampNs = 1_200_000_000L),
            framesReadBeforeBlock = 1_600L,
            sampleCount = 1_600,
            readCompletedAtNs = 1_400_000_000L,
        )

        assertEquals(1_100_000_000L, timing?.startedAtElapsedRealtimeNs)
        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, timing?.provenance)
    }

    @Test
    fun successiveAnchorsProduceMonotonicBlockStarts() {
        val mapper = AudioTimestampMapper()
        val first = mapper.mapBlock(
            AudioTimestampAnchor(3_200L, 1_200_000_000L),
            1_600L,
            1_600,
            1_400_000_000L,
        )
        val second = mapper.mapBlock(
            AudioTimestampAnchor(4_800L, 1_300_000_000L),
            3_200L,
            1_600,
            1_500_000_000L,
        )

        assertEquals(1_100_000_000L, first?.startedAtElapsedRealtimeNs)
        assertEquals(1_200_000_000L, second?.startedAtElapsedRealtimeNs)
        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, second?.provenance)
    }

    @Test
    fun mapsShortPartialReadUsingTheCumulativeFramePosition() {
        val timing = AudioTimestampMapper().mapBlock(
            anchor = AudioTimestampAnchor(framePosition = 2_000L, timestampNs = 1_200_000_000L),
            framesReadBeforeBlock = 1_600L,
            sampleCount = 400,
            readCompletedAtNs = 1_300_000_000L,
        )

        assertEquals(1_175_000_000L, timing?.startedAtElapsedRealtimeNs)
        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, timing?.provenance)
    }

    @Test
    fun unavailableAnchorUsesExplicitReadCompletionEstimate() {
        val timing = AudioTimestampMapper().mapBlock(
            anchor = null,
            framesReadBeforeBlock = 0L,
            sampleCount = 1_600,
            readCompletedAtNs = 1_000_000_000L,
        )

        assertEquals(900_000_000L, timing?.startedAtElapsedRealtimeNs)
        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, timing?.provenance)
    }

    @Test
    fun futureHardwareTimestampFallsBackInsteadOfBeingAccepted() {
        val timing = AudioTimestampMapper().mapBlock(
            anchor = AudioTimestampAnchor(framePosition = 3_200L, timestampNs = 1_600_000_000L),
            framesReadBeforeBlock = 1_600L,
            sampleCount = 1_600,
            readCompletedAtNs = 1_400_000_000L,
        )

        assertEquals(1_300_000_000L, timing?.startedAtElapsedRealtimeNs)
        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, timing?.provenance)
    }

    @Test
    fun anchorDriftAtTheConfiguredBoundaryIsAccepted() {
        val mapper = AudioTimestampMapper()
        val first = mapper.mapBlock(
            AudioTimestampAnchor(3_200L, 1_200_000_000L),
            1_600L,
            1_600,
            1_400_000_000L,
        )
        // Frame delta = 100 ms; timestamp delta = 150 ms. The 50 ms
        // boundary is accepted, but anything above it is rejected.
        val second = mapper.mapBlock(
            AudioTimestampAnchor(4_800L, 1_350_000_000L),
            3_200L,
            1_600,
            1_500_000_000L,
        )

        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, first?.provenance)
        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, second?.provenance)
    }

    @Test
    fun fallbackContinuityFloorPreservesAudioDurationWhenBufferedReadsReturnQuickly() {
        val mapper = AudioTimestampMapper()
        val first = mapper.mapBlock(null, 0L, 1_600, 1_000_000_000L)
        val second = mapper.mapBlock(null, 1_600L, 1_600, 1_010_000_000L)
        val third = mapper.mapBlock(null, 3_200L, 1_600, 1_020_000_000L)

        assertEquals(900_000_000L, first?.startedAtElapsedRealtimeNs)
        assertEquals(1_000_000_000L, second?.startedAtElapsedRealtimeNs)
        assertEquals(1_100_000_000L, third?.startedAtElapsedRealtimeNs)
        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, third?.provenance)
    }

    @Test
    fun invalidAndNegativeAnchorsFallBackWithoutThrowing() {
        val invalidAnchors = listOf(
            AudioTimestampAnchor(-1L, 1_200_000_000L),
            AudioTimestampAnchor(3_200L, -1L),
            AudioTimestampAnchor(3_200L, 0L),
            AudioTimestampAnchor(100_000L, 1_200_000_000L),
        )

        invalidAnchors.forEach { anchor ->
            val timing = AudioTimestampMapper().mapBlock(
                anchor,
                1_600L,
                1_600,
                1_400_000_000L,
            )
            assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, timing?.provenance)
            assertEquals(1_300_000_000L, timing?.startedAtElapsedRealtimeNs)
        }
    }

    @Test
    fun regressingFramePositionFallsBackForTheRestOfTheRecorderSession() {
        val mapper = AudioTimestampMapper()
        val first = mapper.mapBlock(AudioTimestampAnchor(3_200L, 1_200_000_000L), 1_600L, 1_600, 1_400_000_000L)
        val regressing = mapper.mapBlock(AudioTimestampAnchor(3_000L, 1_250_000_000L), 3_200L, 1_600, 1_500_000_000L)
        val laterHardware = mapper.mapBlock(AudioTimestampAnchor(4_800L, 1_300_000_000L), 4_800L, 1_600, 1_700_000_000L)

        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, first?.provenance)
        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, regressing?.provenance)
        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, laterHardware?.provenance)
    }

    @Test
    fun implausibleAnchorClockDriftFallsBack() {
        val mapper = AudioTimestampMapper()
        mapper.mapBlock(AudioTimestampAnchor(3_200L, 1_200_000_000L), 1_600L, 1_600, 1_400_000_000L)
        // The frame delta represents 100 ms, but the time delta is 151 ms.
        // Its 51 ms error exceeds the tightened 50 ms base tolerance.
        val timing = mapper.mapBlock(
            AudioTimestampAnchor(4_800L, 1_351_000_000L),
            3_200L,
            1_600,
            1_500_000_000L,
        )

        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, timing?.provenance)
    }

    @Test
    fun fallbackModeRemainsStableForTheLifetimeOfAnAudioRecordSession() {
        val mapper = AudioTimestampMapper()
        val fallback = mapper.mapBlock(null, 0L, 1_600, 1_300_000_000L)
        val laterAvailableHardware = mapper.mapBlock(
            AudioTimestampAnchor(3_200L, 1_200_000_000L),
            1_600L,
            1_600,
            1_400_000_000L,
        )

        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, fallback?.provenance)
        assertEquals(AudioTimestampProvenance.READ_COMPLETION_ESTIMATE, laterAvailableHardware?.provenance)
        assertTrue(laterAvailableHardware!!.startedAtElapsedRealtimeNs >= fallback!!.startedAtElapsedRealtimeNs)
    }

    @Test
    fun resetAllowsFramePositionAndClockToRestartForNewRecorderSession() {
        val mapper = AudioTimestampMapper()
        val first = mapper.mapBlock(AudioTimestampAnchor(3_200L, 1_200_000_000L), 1_600L, 1_600, 1_400_000_000L)
        mapper.reset()
        val nextSession = mapper.mapBlock(
            AudioTimestampAnchor(1_600L, 500_000_000L),
            0L,
            1_600,
            700_000_000L,
        )

        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, first?.provenance)
        assertEquals(400_000_000L, nextSession?.startedAtElapsedRealtimeNs)
        assertEquals(AudioTimestampProvenance.HARDWARE_BOOTTIME, nextSession?.provenance)
    }

    @Test
    fun rejectsInvalidReadMetadataAndArithmeticOverflow() {
        val mapper = AudioTimestampMapper()
        assertNull(mapper.mapBlock(null, -1L, 1_600, 1_000_000_000L))
        assertNull(mapper.mapBlock(null, 0L, 0, 1_000_000_000L))
        assertNull(mapper.mapBlock(null, 0L, 1_601, 1_000_000_000L))
        assertNull(mapper.mapBlock(null, Long.MAX_VALUE, 1, 1_000_000_000L))
    }
}
