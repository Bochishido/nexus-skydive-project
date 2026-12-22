package com.bochishido.nexus.skydive.camera

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveVideoFramePolicyTest {
    @Test
    fun firstFrameIsAcceptedAndLaterFramesAreThrottled() {
        assertTrue(LiveVideoFramePolicy.shouldSample(0L, null))
        assertFalse(LiveVideoFramePolicy.shouldSample(999_999_999L, 0L))
        assertTrue(LiveVideoFramePolicy.shouldSample(1_000_000_000L, 0L))
    }

    @Test
    fun negativeDuplicateAndBackwardsTimestampsAreRejected() {
        assertFalse(LiveVideoFramePolicy.shouldSample(-1L, null))
        assertFalse(LiveVideoFramePolicy.shouldSample(100L, 100L))
        assertFalse(LiveVideoFramePolicy.shouldSample(99L, 100L))
        assertFalse(LiveVideoFramePolicy.shouldSample(200L, 100L, 0L))
    }

    @Test
    fun dimensionsAndAllYuvPlanesMustFitTheMemoryBudget() {
        assertTrue(LiveVideoFramePolicy.isFrameWithinBounds(640, 480, listOf(307_200L, 76_800L, 76_800L)))
        assertFalse(LiveVideoFramePolicy.isFrameWithinBounds(0, 480, listOf(1L, 1L, 1L)))
        assertFalse(LiveVideoFramePolicy.isFrameWithinBounds(1_920, 1_080, listOf(1L, 1L, 1L)))
        assertFalse(LiveVideoFramePolicy.isFrameWithinBounds(640, 480, listOf(1L, 1L)))
        assertFalse(LiveVideoFramePolicy.isFrameWithinBounds(640, 480, listOf(0L, 1L, 1L)))
        assertFalse(
            LiveVideoFramePolicy.isFrameWithinBounds(
                640,
                480,
                listOf(LiveVideoFramePolicy.MAX_FRAME_BYTES, 1L, 1L),
            ),
        )
    }
}
