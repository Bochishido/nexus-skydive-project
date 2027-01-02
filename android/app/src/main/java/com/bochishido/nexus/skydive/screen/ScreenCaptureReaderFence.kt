package com.bochishido.nexus.skydive.screen

/**
 * Binds one MediaProjection session to exactly one current ImageReader identity.
 *
 * All operations are synchronized because callbacks run on the capture thread while
 * create/resize/stop transitions are driven by the service lifecycle thread.
 */
internal class ScreenCaptureReaderFence {
    private var activeSessionId: Long? = null
    private var activeReader: Any? = null

    @Synchronized
    fun beginSession(sessionId: Long) {
        require(sessionId > 0L) { "Capture session ID must be positive." }
        activeSessionId = sessionId
        activeReader = null
    }

    @Synchronized
    fun installReader(sessionId: Long, reader: Any): Boolean {
        if (activeSessionId != sessionId || activeReader != null) return false
        activeReader = reader
        return true
    }

    @Synchronized
    fun replaceReader(sessionId: Long, expectedReader: Any, replacement: Any): Boolean {
        if (activeSessionId != sessionId || activeReader !== expectedReader) return false
        activeReader = replacement
        return true
    }

    @Synchronized
    fun isCurrent(sessionId: Long, reader: Any): Boolean =
        activeSessionId == sessionId && activeReader === reader

    /**
     * Runs publication while the reader identity is still current. This makes
     * the final reader check and queue handoff atomic with respect to resize/end.
     */
    @Synchronized
    fun offerIfCurrent(sessionId: Long, reader: Any, publish: () -> Boolean): Boolean =
        if (activeSessionId == sessionId && activeReader === reader) publish() else false

    @Synchronized
    fun endSession(sessionId: Long): Boolean {
        if (activeSessionId != sessionId) return false
        activeSessionId = null
        activeReader = null
        return true
    }
}
