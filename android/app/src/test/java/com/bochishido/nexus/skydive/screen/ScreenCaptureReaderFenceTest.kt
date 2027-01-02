package com.bochishido.nexus.skydive.screen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenCaptureReaderFenceTest {
    @Test
    fun readerReplacementImmediatelyInvalidatesCallbacksFromOldReader() {
        val fence = ScreenCaptureReaderFence()
        val oldReader = Any()
        val newReader = Any()

        fence.beginSession(11L)
        assertTrue(fence.installReader(11L, oldReader))
        assertTrue(fence.replaceReader(11L, oldReader, newReader))

        assertFalse(fence.isCurrent(11L, oldReader))
        var staleFramePublished = false
        assertFalse(
            fence.offerIfCurrent(11L, oldReader) {
                staleFramePublished = true
                true
            },
        )
        assertFalse(staleFramePublished)
        assertTrue(fence.isCurrent(11L, newReader))
    }

    @Test
    fun lateResizeFromPreviousSessionCannotReplaceNewReader() {
        val fence = ScreenCaptureReaderFence()
        val oldReader = Any()
        val currentReader = Any()
        val staleReplacement = Any()

        fence.beginSession(21L)
        assertTrue(fence.installReader(21L, oldReader))

        fence.beginSession(22L)
        assertTrue(fence.installReader(22L, currentReader))

        assertFalse(fence.replaceReader(21L, oldReader, staleReplacement))
        assertFalse(fence.isCurrent(21L, oldReader))
        assertTrue(fence.isCurrent(22L, currentReader))
        assertFalse(fence.isCurrent(22L, staleReplacement))
    }

    @Test
    fun failedResizeCanRestoreTheOriginalReaderWithoutAcceptingStaleReplacement() {
        val fence = ScreenCaptureReaderFence()
        val oldReader = Any()
        val replacement = Any()

        fence.beginSession(41L)
        assertTrue(fence.installReader(41L, oldReader))
        assertTrue(fence.replaceReader(41L, oldReader, replacement))
        assertFalse(fence.isCurrent(41L, oldReader))
        assertTrue(fence.isCurrent(41L, replacement))

        assertTrue(fence.replaceReader(41L, replacement, oldReader))
        assertTrue(fence.isCurrent(41L, oldReader))
        assertFalse(fence.isCurrent(41L, replacement))
    }

    @Test
    fun endingPreviousSessionCannotClearCurrentReader() {
        val fence = ScreenCaptureReaderFence()
        val oldReader = Any()
        val currentReader = Any()

        fence.beginSession(31L)
        assertTrue(fence.installReader(31L, oldReader))
        fence.beginSession(32L)
        assertTrue(fence.installReader(32L, currentReader))

        assertFalse(fence.endSession(31L))
        assertTrue(fence.isCurrent(32L, currentReader))
    }
}
