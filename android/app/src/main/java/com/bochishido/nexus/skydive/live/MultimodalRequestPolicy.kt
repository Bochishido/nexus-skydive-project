package com.bochishido.nexus.skydive.live

/**
 * Bounds camera/audio work before it reaches the single local model lane.
 * The coordinator should retain only the newest frame and at most one audio
 * segment while inference is busy.
 */
object MultimodalRequestPolicy {
    const val DEFAULT_FRAME_INTERVAL_MS = 1_000L
    const val MAX_PENDING_FRAMES = 1
    const val MAX_PENDING_AUDIO_SEGMENTS = 1

    fun mayCapture(nowMs: Long, lastCaptureMs: Long?): Boolean {
        if (nowMs < 0L) return false
        if (lastCaptureMs == null) return true
        if (lastCaptureMs < 0L || nowMs < lastCaptureMs) return false
        return nowMs - lastCaptureMs >= DEFAULT_FRAME_INTERVAL_MS
    }

    fun maySubmit(modelReady: Boolean, sessionActive: Boolean, busy: Boolean): Boolean =
        modelReady && sessionActive && !busy

    fun shouldReplacePendingFrame(hasPendingFrame: Boolean): Boolean = hasPendingFrame
}
