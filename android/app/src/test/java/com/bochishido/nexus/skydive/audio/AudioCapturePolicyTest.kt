package com.bochishido.nexus.skydive.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioCapturePolicyTest {
    @Test
    fun captureRequiresPermissionAndRejectsDuplicateStarts() {
        assertTrue(AudioCapturePolicy.canStart(true, false))
        assertFalse(AudioCapturePolicy.canStart(false, false))
        assertFalse(AudioCapturePolicy.canStart(true, true))
    }

    @Test
    fun pcmFormatIsSixteenKhzMonoPcm16WithOneHundredMillisecondFrames() {
        assertEquals(16_000, AudioCapturePolicy.SAMPLE_RATE_HZ)
        assertEquals(1, AudioCapturePolicy.CHANNEL_COUNT)
        assertEquals(2, AudioCapturePolicy.BYTES_PER_SAMPLE)
        assertEquals(1_600, AudioCapturePolicy.SAMPLES_PER_FRAME)
        assertEquals(3_200, AudioCapturePolicy.FRAME_BYTES)
    }

    @Test
    fun recorderAllocationIsPositiveAndCappedAtOneMebibyte() {
        assertEquals(12_800, AudioCapturePolicy.recorderBufferSizeBytes(1_024))
        assertEquals(20_000, AudioCapturePolicy.recorderBufferSizeBytes(20_000))
        assertNull(AudioCapturePolicy.recorderBufferSizeBytes(0))
        assertNull(AudioCapturePolicy.recorderBufferSizeBytes(-1))
        assertNull(AudioCapturePolicy.recorderBufferSizeBytes(1_048_577))
    }

    @Test
    fun monotonicFrameTimestampUsesReadCompletionAndSampleDuration() {
        assertEquals(
            900_000_000L,
            AudioCapturePolicy.frameStartTimestampNs(1_000_000_000L, 1_600),
        )
        assertEquals(
            0L,
            AudioCapturePolicy.frameStartTimestampNs(100_000_000L, 1_600),
        )
        assertNull(AudioCapturePolicy.frameStartTimestampNs(-1L, 1_600))
        assertNull(AudioCapturePolicy.frameStartTimestampNs(99_000_000L, 1_600))
        assertNull(AudioCapturePolicy.frameStartTimestampNs(1_000_000_000L, 0))
        assertNull(AudioCapturePolicy.frameStartTimestampNs(1_000_000_000L, 1_601))
    }
}
