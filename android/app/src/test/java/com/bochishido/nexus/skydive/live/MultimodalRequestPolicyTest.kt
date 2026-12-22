package com.bochishido.nexus.skydive.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultimodalRequestPolicyTest {
    @Test fun firstFrameCanBeCaptured() {
        assertTrue(MultimodalRequestPolicy.mayCapture(1_000L, null))
    }

    @Test fun frameSamplingIsBoundedAndMonotonic() {
        assertFalse(MultimodalRequestPolicy.mayCapture(1_999L, 1_000L))
        assertTrue(MultimodalRequestPolicy.mayCapture(2_000L, 1_000L))
        assertFalse(MultimodalRequestPolicy.mayCapture(900L, 1_000L))
        assertFalse(MultimodalRequestPolicy.mayCapture(-1L, null))
    }

    @Test fun inferenceRequiresReadyModelActiveSessionAndIdleLane() {
        assertTrue(MultimodalRequestPolicy.maySubmit(true, true, false))
        assertFalse(MultimodalRequestPolicy.maySubmit(false, true, false))
        assertFalse(MultimodalRequestPolicy.maySubmit(true, false, false))
        assertFalse(MultimodalRequestPolicy.maySubmit(true, true, true))
    }

    @Test fun backlogIsIntentionallyLimitedToLatestFrameAndOneAudioSegment() {
        assertEquals(1, MultimodalRequestPolicy.MAX_PENDING_FRAMES)
        assertEquals(1, MultimodalRequestPolicy.MAX_PENDING_AUDIO_SEGMENTS)
        assertTrue(MultimodalRequestPolicy.shouldReplacePendingFrame(true))
        assertFalse(MultimodalRequestPolicy.shouldReplacePendingFrame(false))
    }
}
