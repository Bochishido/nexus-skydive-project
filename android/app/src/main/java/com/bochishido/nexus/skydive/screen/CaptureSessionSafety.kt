package com.bochishido.nexus.skydive.screen

/** Identifies which capture control the user invoked from a persistent notification. */
enum class CaptureNotificationAction {
    MICROPHONE_STOP,
    SCREEN_SHARE_STOP,
}

/** Keeps visible Listen independent from screen sharing while making mic Stop unconditional. */
object CaptureNotificationStopPolicy {
    fun shouldStopMicrophone(
        action: CaptureNotificationAction,
        activityStarted: Boolean,
    ): Boolean = when (action) {
        CaptureNotificationAction.MICROPHONE_STOP -> true
        CaptureNotificationAction.SCREEN_SHARE_STOP -> !activityStarted
    }

    fun shouldKeepMicrophoneAfterScreenShareStop(
        microphoneActive: Boolean,
        activityStarted: Boolean,
        stopRequestedWhilePending: Boolean = false,
    ): Boolean =
        microphoneActive &&
            !stopRequestedWhilePending &&
            !shouldStopMicrophone(CaptureNotificationAction.SCREEN_SHARE_STOP, activityStarted)
}

/** Rejects a delayed Stop tap if a newer projection session has already started. */
object ScreenShareStopRequestPolicy {
    fun shouldApply(requestedSessionId: Long?, currentSessionId: Long?): Boolean =
        currentSessionId == requestedSessionId

    fun shouldClearForNewSession(
        pendingStopSessionId: Long?,
        observedSessionId: Long?,
    ): Boolean =
        observedSessionId != null && observedSessionId != pendingStopSessionId
}

/** Keep the foreground microphone service alive until its own ordered stop acknowledgement. */
object ScreenShareStopReleasePolicy {
    fun shouldDeferServiceShutdown(
        stopRequestedWhilePending: Boolean,
        microphoneStopRequestPending: Boolean,
        forceStopPending: Boolean = false,
    ): Boolean =
        forceStopPending ||
            (stopRequestedWhilePending && microphoneStopRequestPending)
}
