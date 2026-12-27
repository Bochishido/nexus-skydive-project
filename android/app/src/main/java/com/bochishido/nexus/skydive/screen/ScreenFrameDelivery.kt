package com.bochishido.nexus.skydive.screen

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel

/**
 * In-process, capacity-one handoff from the MediaProjection service to the
 * active app session. Dropped or abandoned frames are wiped immediately.
 */
object ScreenFrameDelivery {
    private val frames = Channel<ScreenFrame>(
        capacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
        onUndeliveredElement = { frame -> frame.close() },
    )

    fun offer(frame: ScreenFrame): Boolean {
        val result = frames.trySend(frame)
        if (result.isFailure) frame.close()
        return result.isSuccess
    }

    suspend fun receive(): ScreenFrame = frames.receive()

    fun clearPending() {
        while (true) {
            val result = frames.tryReceive()
            if (result.isFailure) break
            result.getOrNull()?.close()
        }
    }
}
