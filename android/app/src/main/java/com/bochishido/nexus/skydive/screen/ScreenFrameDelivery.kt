package com.bochishido.nexus.skydive.screen

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel

/**
 * In-process, capacity-one handoff from MediaProjection to the active app session.
 *
 * Session transitions and frame publication are serialized on this object. A callback
 * that finishes encoding after its session ends cannot publish into a later session.
 * Dropped, stale and abandoned frames are wiped immediately.
 */
object ScreenFrameDelivery {
    private val frames = Channel<ScreenFrame>(
        capacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
        onUndeliveredElement = { frame -> frame.close() },
    )

    private var nextSessionId = 0L
    private var activeSessionId: Long? = null

    @Synchronized
    fun beginSession(): Long {
        activeSessionId = null
        clearPendingLocked()
        check(nextSessionId < Long.MAX_VALUE) { "Screen capture session IDs are exhausted." }
        nextSessionId += 1L
        activeSessionId = nextSessionId
        return nextSessionId
    }

    @Synchronized
    fun isActive(sessionId: Long): Boolean =
        sessionId > 0L && activeSessionId == sessionId

    @Synchronized
    fun currentSessionId(): Long? = activeSessionId

    @Synchronized
    fun offer(frame: ScreenFrame): Boolean {
        if (activeSessionId != frame.sessionId) {
            frame.close()
            return false
        }
        val result = frames.trySend(frame)
        if (result.isFailure) frame.close()
        return result.isSuccess
    }

    suspend fun receive(): ScreenFrame = frames.receive()

    @Synchronized
    fun endSession(sessionId: Long) {
        if (activeSessionId != sessionId) return
        activeSessionId = null
        clearPendingLocked()
    }

    @Synchronized
    fun clearPending() {
        clearPendingLocked()
    }

    private fun clearPendingLocked() {
        while (true) {
            val result = frames.tryReceive()
            if (result.isFailure) break
            result.getOrNull()?.close()
        }
    }
}
