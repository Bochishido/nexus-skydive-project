package com.bochishido.nexus.skydive.screen

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenCaptureSessionFenceTest {
    @Test
    fun stoppedSessionCannotPublishAfterANewSessionStarts() {
        val fence = CaptureSessionFence()
        val first = fence.begin()
        assertTrue(fence.isCurrent(first))
        assertTrue(fence.end(first))

        val second = fence.begin()
        assertNotEquals(first, second)
        assertFalse(fence.isCurrent(first))
        assertTrue(fence.isCurrent(second))

        val oldPublished = AtomicBoolean(false)
        val currentPublished = AtomicBoolean(false)
        assertFalse(fence.publishIfCurrent(first) { oldPublished.set(true) })
        assertTrue(fence.publishIfCurrent(second) { currentPublished.set(true) })
        assertFalse(oldPublished.get())
        assertTrue(currentPublished.get())
    }

    @Test
    fun endingASessionWaitsForAnAlreadyAdmittedPublishToFinish() {
        val fence = CaptureSessionFence()
        val session = fence.begin()
        val publishEntered = CountDownLatch(1)
        val releasePublish = CountDownLatch(1)
        val stopFinished = CountDownLatch(1)
        val published = AtomicBoolean(false)

        val publisher = thread(name = "capture-session-publisher") {
            assertTrue(
                fence.publishIfCurrent(session) {
                    publishEntered.countDown()
                    check(releasePublish.await(2, TimeUnit.SECONDS))
                    published.set(true)
                },
            )
        }

        assertTrue(publishEntered.await(2, TimeUnit.SECONDS))
        val stopper = thread(name = "capture-session-stopper") {
            fence.end(session)
            stopFinished.countDown()
        }

        assertFalse(stopFinished.await(50, TimeUnit.MILLISECONDS))
        releasePublish.countDown()
        publisher.join(2_000)
        stopper.join(2_000)

        assertTrue(stopFinished.await(0, TimeUnit.MILLISECONDS))
        assertTrue(published.get())
        assertFalse(fence.isCurrent(session))
        assertFalse(fence.publishIfCurrent(session) { published.set(false) })
        assertTrue(published.get())
    }

    @Test
    fun staleStopCannotInvalidateANewerCaptureSession() {
        val fence = CaptureSessionFence()
        val oldSession = fence.begin()
        val newSession = fence.begin()

        assertFalse(fence.end(oldSession))
        assertTrue(fence.isCurrent(newSession))
        assertTrue(fence.end(newSession))
        assertFalse(fence.isCurrent(newSession))
    }
}
