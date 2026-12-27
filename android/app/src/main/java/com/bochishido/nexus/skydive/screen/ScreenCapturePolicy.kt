package com.bochishido.nexus.skydive.screen

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure admission and resource bounds for user-approved Android screen sharing.
 *
 * The policy intentionally does not own a MediaProjection token or Android
 * resources; those are managed by the foreground capture service.
 */
object ScreenCapturePolicy {
    const val MAX_FRAME_DIMENSION = 1_600
    const val MAX_FRAME_JPEG_BYTES = 2 * 1024 * 1024
    const val MIN_FRAME_INTERVAL_NS = 500_000_000L
    const val MAX_FRAME_AGE_NS = 1_500_000_000L
    const val MAX_PENDING_FRAMES = 1

    data class Dimensions(val width: Int, val height: Int)

    fun canStart(consentGranted: Boolean, alreadyActive: Boolean): Boolean =
        consentGranted && !alreadyActive

    fun canCaptureMicrophone(permissionGranted: Boolean): Boolean = permissionGranted

    /**
     * Android requires the microphone foreground-service type to be active
     * before microphone capture continues outside the visible Activity. The
     * type is selected when the screen-share service starts; do not start a
     * new microphone stream mid-session unless that type was already granted.
     */
    fun canStartMicrophoneDuringScreenShare(
        screenSharingActive: Boolean,
        microphoneForegroundTypeRequested: Boolean,
    ): Boolean = !screenSharingActive || microphoneForegroundTypeRequested

    /** Preserves aspect ratio and never enlarges a small source. */
    fun boundedDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        maxDimension: Int = MAX_FRAME_DIMENSION,
    ): Dimensions? {
        if (sourceWidth <= 0 || sourceHeight <= 0 || maxDimension <= 0) return null
        val scale = min(
            1.0,
            maxDimension.toDouble() / maxOf(sourceWidth, sourceHeight).toDouble(),
        )
        return Dimensions(
            width = (sourceWidth * scale).roundToInt().coerceAtLeast(1),
            height = (sourceHeight * scale).roundToInt().coerceAtLeast(1),
        )
    }

    fun isFramePayloadAllowed(bytes: Int): Boolean =
        bytes in 1..MAX_FRAME_JPEG_BYTES

    /** At most two sampled frames per second; rejects clock regressions. */
    fun shouldAcceptFrame(lastAcceptedAtNs: Long?, nowNs: Long): Boolean {
        if (nowNs < 0L) return false
        if (lastAcceptedAtNs == null) return true
        if (lastAcceptedAtNs < 0L || nowNs < lastAcceptedAtNs) return false
        return nowNs - lastAcceptedAtNs >= MIN_FRAME_INTERVAL_NS
    }

    fun isFrameFresh(capturedAtNs: Long, nowNs: Long): Boolean =
        capturedAtNs >= 0L &&
            nowNs >= capturedAtNs &&
            nowNs - capturedAtNs <= MAX_FRAME_AGE_NS
}
