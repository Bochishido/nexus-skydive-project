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
}
