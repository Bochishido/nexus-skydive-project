package com.bochishido.nexus.skydive.live

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSessionPolicyTest {
    @Test
    fun startingRequiresModelAndBothMediaPermissions() {
        assertTrue(
            LiveSessionPolicy.canStart(
                modelReady = true,
                cameraGranted = true,
                microphoneGranted = true,
            ),
        )
        assertFalse(
            LiveSessionPolicy.canStart(
                modelReady = false,
                cameraGranted = true,
                microphoneGranted = true,
            ),
        )
        assertFalse(
            LiveSessionPolicy.canStart(
                modelReady = true,
                cameraGranted = false,
                microphoneGranted = true,
            ),
        )
        assertFalse(
            LiveSessionPolicy.canStart(
                modelReady = true,
                cameraGranted = true,
                microphoneGranted = false,
            ),
        )
    }

    @Test
    fun firstFrameCanBeSampledImmediately() {
        assertTrue(
            LiveSessionPolicy.shouldSampleFrame(
                nowMs = 10_000L,
                lastFrameMs = null,
            ),
        )
    }

    @Test
    fun frameSamplingHonorsMinimumInterval() {
        assertFalse(
            LiveSessionPolicy.shouldSampleFrame(
                nowMs = 1_999L,
                lastFrameMs = 1_000L,
                minimumIntervalMs = 1_000L,
            ),
        )
        assertTrue(
            LiveSessionPolicy.shouldSampleFrame(
                nowMs = 2_000L,
                lastFrameMs = 1_000L,
                minimumIntervalMs = 1_000L,
            ),
        )
    }

    @Test
    fun invalidOrNonMonotonicTimestampsAreRejected() {
        assertFalse(
            LiveSessionPolicy.shouldSampleFrame(
                nowMs = 100L,
                lastFrameMs = 200L,
            ),
        )
        assertFalse(
            LiveSessionPolicy.shouldSampleFrame(
                nowMs = -1L,
                lastFrameMs = null,
            ),
        )
        assertFalse(
            LiveSessionPolicy.shouldSampleFrame(
                nowMs = 200L,
                lastFrameMs = 100L,
                minimumIntervalMs = 0L,
            ),
        )
    }

    @Test
    fun inferenceIsNeverQueuedWhenBusyOrSessionIsStopped() {
        assertTrue(
            LiveSessionPolicy.shouldSubmitInference(
                modelReady = true,
                sessionActive = true,
                inferenceBusy = false,
            ),
        )
        assertFalse(
            LiveSessionPolicy.shouldSubmitInference(
                modelReady = true,
                sessionActive = true,
                inferenceBusy = true,
            ),
        )
        assertFalse(
            LiveSessionPolicy.shouldSubmitInference(
                modelReady = false,
                sessionActive = true,
                inferenceBusy = false,
            ),
        )
        assertFalse(
            LiveSessionPolicy.shouldSubmitInference(
                modelReady = true,
                sessionActive = false,
                inferenceBusy = false,
            ),
        )
    }
}
