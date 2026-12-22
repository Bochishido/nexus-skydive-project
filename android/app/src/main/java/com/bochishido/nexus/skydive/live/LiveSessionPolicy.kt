package com.bochishido.nexus.skydive.live

/**
 * Deterministic admission policy for foreground camera/microphone sessions.
 *
 * This does not replace Android runtime permission checks or the task
 * authorization policy. It prevents capture from starting without its local
 * model and both media permissions, rejects non-monotonic sampling times,
 * and prevents a second model request from building an unbounded queue.
 */
object LiveSessionPolicy {
    const val DEFAULT_FRAME_INTERVAL_MS = 1_000L
    const val AUDIO_CHUNK_DURATION_MS = 4_000L

    fun canStart(
        modelReady: Boolean,
        cameraGranted: Boolean,
        microphoneGranted: Boolean,
    ): Boolean = modelReady && cameraGranted && microphoneGranted

    fun shouldSampleFrame(
        nowMs: Long,
        lastFrameMs: Long?,
        minimumIntervalMs: Long = DEFAULT_FRAME_INTERVAL_MS,
    ): Boolean {
        if (nowMs < 0L || minimumIntervalMs <= 0L) return false
        if (lastFrameMs == null) return true
        if (lastFrameMs < 0L || nowMs < lastFrameMs) return false
        return nowMs - lastFrameMs >= minimumIntervalMs
    }

    /**
     * Live inference is single-flight. Busy requests are dropped; callers must
     * keep only the newest frame rather than enqueue stale media.
     */
    fun shouldSubmitInference(
        modelReady: Boolean,
        sessionActive: Boolean,
        inferenceBusy: Boolean,
    ): Boolean = modelReady && sessionActive && !inferenceBusy
}
