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
}

/**
 * Serializes capture-session invalidation with frame publication.
 *
 * A callback may finish encoding after Stop. It can publish only if the
 * session captured by its ImageReader listener is still the active session.
 */
class CaptureSessionFence {
    private val lock = Any()
    private var nextSessionId = 0L
    private var activeSessionId: Long? = null

    fun begin(): Long = synchronized(lock) {
        check(nextSessionId < Long.MAX_VALUE) { "Capture session identifier space exhausted." }
        val sessionId = ++nextSessionId
        activeSessionId = sessionId
        sessionId
    }

    fun isCurrent(sessionId: Long): Boolean = synchronized(lock) {
        activeSessionId == sessionId
    }

    fun end(sessionId: Long): Boolean = synchronized(lock) {
        if (activeSessionId != sessionId) {
            false
        } else {
            activeSessionId = null
            true
        }
    }

    /**
     * Runs a short, non-blocking publish operation only while [sessionId] is
     * current. Ending the session waits for a publication already admitted.
     */
    fun publishIfCurrent(sessionId: Long, publish: () -> Unit): Boolean =
        synchronized(lock) {
            if (activeSessionId != sessionId) {
                false
            } else {
                publish()
                true
            }
        }
}
