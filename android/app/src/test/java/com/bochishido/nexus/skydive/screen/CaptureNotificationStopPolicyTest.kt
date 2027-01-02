package com.bochishido.nexus.skydive.screen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureNotificationStopPolicyTest {
    @Test
    fun microphoneNotificationStopCancelsActivityCaptureEvenWhileActivityIsStarted() {
        assertTrue(
            CaptureNotificationStopPolicy.shouldStopMicrophone(
                CaptureNotificationAction.MICROPHONE_STOP,
                activityStarted = true,
            ),
        )
        assertTrue(
            CaptureNotificationStopPolicy.shouldStopMicrophone(
                CaptureNotificationAction.MICROPHONE_STOP,
                activityStarted = false,
            ),
        )
    }

    @Test
    fun newProjectionSessionClearsAnOlderPendingScreenStopState() {
        assertTrue(ScreenShareStopRequestPolicy.shouldClearForNewSession(11L, 12L))
        assertTrue(ScreenShareStopRequestPolicy.shouldClearForNewSession(null, 12L))
        assertFalse(ScreenShareStopRequestPolicy.shouldClearForNewSession(12L, 12L))
        assertFalse(ScreenShareStopRequestPolicy.shouldClearForNewSession(12L, null))
    }

    @Test
    fun activityLeavingDuringScreenStopKeepsForegroundUntilMicrophoneRelease() {
        assertTrue(
            ScreenShareStopReleasePolicy.shouldDeferServiceShutdown(
                stopRequestedWhilePending = false,
                microphoneStopRequestPending = false,
                forceStopPending = true,
            ),
        )
    }

    @Test
    fun screenStopShutdownWaitsForPendingMicrophoneReleaseAcknowledgement() {
        assertTrue(
            ScreenShareStopReleasePolicy.shouldDeferServiceShutdown(
                stopRequestedWhilePending = true,
                microphoneStopRequestPending = true,
            ),
        )
        assertFalse(
            ScreenShareStopReleasePolicy.shouldDeferServiceShutdown(
                stopRequestedWhilePending = true,
                microphoneStopRequestPending = false,
            ),
        )
        assertFalse(
            ScreenShareStopReleasePolicy.shouldDeferServiceShutdown(
                stopRequestedWhilePending = false,
                microphoneStopRequestPending = true,
            ),
        )
    }

    @Test
    fun laterMicrophoneStopOverridesEarlierScreenStopKeepDecision() {
        assertFalse(
            CaptureNotificationStopPolicy.shouldKeepMicrophoneAfterScreenShareStop(
                microphoneActive = true,
                activityStarted = true,
                stopRequestedWhilePending = true,
            ),
        )
        assertTrue(
            CaptureNotificationStopPolicy.shouldKeepMicrophoneAfterScreenShareStop(
                microphoneActive = true,
                activityStarted = true,
                stopRequestedWhilePending = false,
            ),
        )
    }

    @Test
    fun screenShareStopRetainsMicrophoneOnlyWhenItIsActiveAndActivityIsForeground() {
        assertTrue(
            CaptureNotificationStopPolicy.shouldKeepMicrophoneAfterScreenShareStop(
                microphoneActive = true,
                activityStarted = true,
            ),
        )
        assertFalse(
            CaptureNotificationStopPolicy.shouldKeepMicrophoneAfterScreenShareStop(
                microphoneActive = true,
                activityStarted = false,
            ),
        )
        assertFalse(
            CaptureNotificationStopPolicy.shouldKeepMicrophoneAfterScreenShareStop(
                microphoneActive = false,
                activityStarted = true,
            ),
        )
    }

    @Test
    fun screenShareStopPreservesForegroundListenButStopsBackgroundListen() {
        assertFalse(
            CaptureNotificationStopPolicy.shouldStopMicrophone(
                CaptureNotificationAction.SCREEN_SHARE_STOP,
                activityStarted = true,
            ),
        )
        assertTrue(
            CaptureNotificationStopPolicy.shouldStopMicrophone(
                CaptureNotificationAction.SCREEN_SHARE_STOP,
                activityStarted = false,
            ),
        )
    }

    @Test
    fun delayedScreenShareStopCannotTerminateANewerProjectionSession() {
        assertFalse(ScreenShareStopRequestPolicy.shouldApply(11L, 12L))
        assertFalse(ScreenShareStopRequestPolicy.shouldApply(null, 12L))
        assertTrue(ScreenShareStopRequestPolicy.shouldApply(11L, 11L))
        assertFalse(ScreenShareStopRequestPolicy.shouldApply(11L, null))
        assertTrue(ScreenShareStopRequestPolicy.shouldApply(null, null))
    }
}
