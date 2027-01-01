package com.bochishido.nexus.skydive.screen

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenFrameDeliverySessionTest {
    private fun frame(sessionId: Long, value: Byte): ScreenFrame =
        ScreenFrame(
            sessionId = sessionId,
            width = 320,
            height = 640,
            capturedAtNs = value.toLong() + 1L,
            jpegBytes = byteArrayOf(value, 2, 3),
        )

    @Test
    fun frameCapturedByPreviousSessionCannotEnterNewSession() = runBlocking {
        val previousSession = ScreenFrameDelivery.beginSession()
        val currentSession = ScreenFrameDelivery.beginSession()

        val latePreviousFrame = frame(previousSession, 1)
        assertFalse(ScreenFrameDelivery.offer(latePreviousFrame))
        assertTrue(latePreviousFrame.isClosed)

        val currentFrame = frame(currentSession, 4)
        assertTrue(ScreenFrameDelivery.offer(currentFrame))

        val received = ScreenFrameDelivery.receive()
        assertEquals(currentSession, received.sessionId)
        assertTrue(received === currentFrame)
        received.close()
        ScreenFrameDelivery.endSession(currentSession)
    }

    @Test
    fun endingAnOldSessionCannotEndTheCurrentSession() {
        val previousSession = ScreenFrameDelivery.beginSession()
        val currentSession = ScreenFrameDelivery.beginSession()

        ScreenFrameDelivery.endSession(previousSession)

        assertTrue(ScreenFrameDelivery.isActive(currentSession))
        ScreenFrameDelivery.endSession(currentSession)
        assertFalse(ScreenFrameDelivery.isActive(currentSession))
    }

    @Test
    fun oldSessionCleanupCannotClearTheNewSessionsPendingFrame() = runBlocking {
        val previousSession = ScreenFrameDelivery.beginSession()
        val previousFrame = frame(previousSession, 1)
        assertTrue(ScreenFrameDelivery.offer(previousFrame))

        val currentSession = ScreenFrameDelivery.beginSession()
        assertTrue(previousFrame.isClosed)
        val currentFrame = frame(currentSession, 4)
        assertTrue(ScreenFrameDelivery.offer(currentFrame))

        ScreenFrameDelivery.endSession(previousSession)

        assertEquals(currentSession, ScreenFrameDelivery.currentSessionId())
        val received = ScreenFrameDelivery.receive()
        assertTrue(received === currentFrame)
        received.close()
        ScreenFrameDelivery.endSession(currentSession)
    }

    @Test
    fun framesOfferedAfterSessionEndAreRejectedAndWiped() {
        val sessionId = ScreenFrameDelivery.beginSession()
        ScreenFrameDelivery.endSession(sessionId)

        val lateFrame = frame(sessionId, 7)

        assertFalse(ScreenFrameDelivery.offer(lateFrame))
        assertTrue(lateFrame.isClosed)
    }
}
