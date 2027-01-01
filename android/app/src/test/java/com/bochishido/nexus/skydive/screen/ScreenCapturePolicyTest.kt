package com.bochishido.nexus.skydive.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenCapturePolicyTest {
    @Test
    fun screenCaptureRequiresFreshConsentAndRejectsDuplicateSession() {
        assertTrue(ScreenCapturePolicy.canStart(consentGranted = true, alreadyActive = false))
        assertFalse(ScreenCapturePolicy.canStart(consentGranted = false, alreadyActive = false))
        assertFalse(ScreenCapturePolicy.canStart(consentGranted = true, alreadyActive = true))
        assertFalse(ScreenCapturePolicy.canStart(consentGranted = false, alreadyActive = true))
    }

    @Test
    fun microphonePermissionIsIndependentFromScreenShareConsent() {
        assertTrue(ScreenCapturePolicy.canCaptureMicrophone(permissionGranted = true))
        assertFalse(ScreenCapturePolicy.canCaptureMicrophone(permissionGranted = false))
        // Screen-only sharing remains possible; microphone permission is not a
        // prerequisite for MediaProjection itself.
        assertTrue(ScreenCapturePolicy.canStart(consentGranted = true, alreadyActive = false))
    }

    @Test
    fun microphoneCanJoinScreenShareOnlyWhenForegroundTypeWasEstablishedAtSessionStart() {
        assertTrue(ScreenCapturePolicy.canStartMicrophoneDuringScreenShare(false, false))
        assertTrue(ScreenCapturePolicy.canStartMicrophoneDuringScreenShare(false, true))
        assertTrue(ScreenCapturePolicy.canStartMicrophoneDuringScreenShare(true, true))
        assertFalse(ScreenCapturePolicy.canStartMicrophoneDuringScreenShare(true, false))
    }

    @Test
    fun dimensionsAreDownscaledWithoutUpscalingOrDistortion() {
        assertEquals(ScreenCapturePolicy.Dimensions(720, 1600), ScreenCapturePolicy.boundedDimensions(1080, 2400))
        assertEquals(ScreenCapturePolicy.Dimensions(1280, 720), ScreenCapturePolicy.boundedDimensions(1280, 720))
        assertEquals(ScreenCapturePolicy.Dimensions(360, 800), ScreenCapturePolicy.boundedDimensions(360, 800))
        assertNull(ScreenCapturePolicy.boundedDimensions(0, 800))
        assertNull(ScreenCapturePolicy.boundedDimensions(800, -1))
    }

    @Test
    fun framePayloadMustBeNonEmptyAndWithinTwoMebibytes() {
        assertTrue(ScreenCapturePolicy.isFramePayloadAllowed(1))
        assertTrue(ScreenCapturePolicy.isFramePayloadAllowed(ScreenCapturePolicy.MAX_FRAME_JPEG_BYTES))
        assertFalse(ScreenCapturePolicy.isFramePayloadAllowed(0))
        assertFalse(ScreenCapturePolicy.isFramePayloadAllowed(-1))
        assertFalse(ScreenCapturePolicy.isFramePayloadAllowed(ScreenCapturePolicy.MAX_FRAME_JPEG_BYTES + 1))
    }

    @Test
    fun frameSamplingIsLimitedToTwoFramesPerSecondAndRejectsClockRegression() {
        assertTrue(ScreenCapturePolicy.shouldAcceptFrame(lastAcceptedAtNs = null, nowNs = 1_000_000_000L))
        assertFalse(ScreenCapturePolicy.shouldAcceptFrame(lastAcceptedAtNs = 1_000_000_000L, nowNs = 1_499_999_999L))
        assertTrue(ScreenCapturePolicy.shouldAcceptFrame(lastAcceptedAtNs = 1_000_000_000L, nowNs = 1_500_000_000L))
        assertFalse(ScreenCapturePolicy.shouldAcceptFrame(lastAcceptedAtNs = 2_000_000_000L, nowNs = 1_900_000_000L))
        assertFalse(ScreenCapturePolicy.shouldAcceptFrame(lastAcceptedAtNs = null, nowNs = -1L))
    }

    @Test
    fun frameFreshnessIsBoundedAndUsesMonotonicTime() {
        assertTrue(ScreenCapturePolicy.isFrameFresh(1_000_000_000L, 2_500_000_000L))
        assertFalse(ScreenCapturePolicy.isFrameFresh(1_000_000_000L, 2_500_000_001L))
        assertFalse(ScreenCapturePolicy.isFrameFresh(2_000_000_000L, 1_999_999_999L))
        assertFalse(ScreenCapturePolicy.isFrameFresh(-1L, 1_000_000_000L))
    }
}
