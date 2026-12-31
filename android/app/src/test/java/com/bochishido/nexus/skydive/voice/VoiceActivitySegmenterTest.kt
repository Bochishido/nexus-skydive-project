package com.bochishido.nexus.skydive.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceActivitySegmenterTest {
    @Test
    fun keepsBoundedPreRollAndEmitsOnlyAfterEndSilence() {
        val segmenter = VoiceActivitySegmenter()
        repeat(5) { index ->
            val update = segmenter.process(window(100 + index), 0.05f, timestamp(index))
            assertFalse(update.speechActive)
        }

        val start = segmenter.process(window(200), 0.92f, timestamp(5))
        assertFalse(start.speechStarted)
        assertTrue(start.speechActive)
        assertNull(start.completedSegment)

        repeat(6) { index ->
            val update = segmenter.process(window(210 + index), 0.90f, timestamp(6 + index))
            assertFalse(update.speechStarted)
            assertTrue(update.speechActive)
            assertNull(update.completedSegment)
        }
        val confirmed = segmenter.process(window(220), 0.90f, timestamp(12))
        assertTrue(confirmed.speechStarted)
        assertTrue(confirmed.speechActive)
        assertNull(confirmed.completedSegment)

        repeat(2) { index ->
            val update = segmenter.process(window(221 + index), 0.90f, timestamp(13 + index))
            assertFalse(update.speechStarted)
            assertTrue(update.speechActive)
            assertNull(update.completedSegment)
        }

        var finalUpdate: VoiceActivityUpdate? = null
        repeat(19) { index ->
            finalUpdate = segmenter.process(window(0), 0.02f, timestamp(15 + index))
        }

        val update = assertNotNullAndReturn(finalUpdate)
        val segment = assertNotNullAndReturn(update.completedSegment)
        assertTrue(update.speechEnded)
        assertFalse(update.speechActive)
        assertEquals(SpeechSegmentEndReason.END_OF_SPEECH, segment.endReason)
        assertEquals(19 * VoiceActivitySegmenter.WINDOW_SAMPLES, segment.pcm16.size)
        assertEquals(100.toShort(), segment.pcm16.first())
        assertEquals(timestamp(0), segment.startedAtElapsedRealtimeNs)
    }

    @Test
    fun bargeInStartSignalWaitsForMinimumSpeechDuration() {
        val segmenter = VoiceActivitySegmenter()

        repeat(7) { index ->
            val update = segmenter.process(window(1_000), 0.95f, timestamp(index))
            assertFalse(update.speechStarted)
        }
        val confirmed = segmenter.process(window(1_000), 0.95f, timestamp(7))
        assertTrue(confirmed.speechStarted)
        assertTrue(confirmed.speechActive)

        val continued = segmenter.process(window(1_000), 0.95f, timestamp(8))
        assertFalse(continued.speechStarted)
    }

    @Test
    fun doesNotStartForSilenceOrLowSpeechProbability() {
        val segmenter = VoiceActivitySegmenter()
        repeat(30) { index ->
            val update = segmenter.process(window(0), 0.49f, timestamp(index))
            assertFalse(update.speechStarted)
            assertFalse(update.speechActive)
            assertNull(update.completedSegment)
        }
    }

    @Test
    fun shortNoiseDoesNotBecomeACompletedUtterance() {
        val segmenter = VoiceActivitySegmenter()
        val started = segmenter.process(window(1_000), 0.95f, timestamp(0))
        assertFalse(started.speechStarted)

        var last: VoiceActivityUpdate? = null
        repeat(19) { index ->
            last = segmenter.process(window(0), 0.01f, timestamp(index + 1))
        }

        val update = assertNotNullAndReturn(last)
        assertTrue(update.speechEnded)
        assertNull(update.completedSegment)
        assertFalse(segmenter.isSpeechActive)
    }

    @Test
    fun briefPausesDoNotEndSpeech() {
        val segmenter = VoiceActivitySegmenter()
        segmenter.process(window(1_000), 0.95f, timestamp(0))
        repeat(12) { index ->
            val update = segmenter.process(window(0), 0.05f, timestamp(index + 1))
            assertTrue(update.speechActive)
            assertNull(update.completedSegment)
        }

        val resumed = segmenter.process(window(1_200), 0.88f, timestamp(13))
        assertTrue(resumed.speechActive)
        assertNull(resumed.completedSegment)
    }

    @Test
    fun flushReturnsTheCurrentUtteranceWhenUserStops() {
        val segmenter = VoiceActivitySegmenter()
        repeat(10) { index ->
            segmenter.process(window(1_000), 0.93f, timestamp(index))
        }

        val segment = assertNotNullAndReturn(segmenter.flush())
        assertEquals(SpeechSegmentEndReason.USER_STOP, segment.endReason)
        assertEquals(10 * VoiceActivitySegmenter.WINDOW_SAMPLES, segment.pcm16.size)
        assertFalse(segmenter.isSpeechActive)
        assertNull(segmenter.flush())
    }

    @Test
    fun capsUtteranceSizeAndContinuesWithAContextOverlap() {
        val segmenter = VoiceActivitySegmenter()
        repeat(5) { index ->
            segmenter.process(window(0), 0.02f, timestamp(index))
        }
        segmenter.process(window(1_000), 0.95f, timestamp(5))

        var maxSegment: SpeechSegment? = null
        repeat(306) { index ->
            val update = segmenter.process(window(1_100), 0.92f, timestamp(6 + index))
            if (update.completedSegment != null) maxSegment = update.completedSegment
        }

        val completed = assertNotNullAndReturn(maxSegment)
        assertEquals(SpeechSegmentEndReason.MAX_DURATION, completed.endReason)
        assertEquals(VoiceActivitySegmenter.MAX_SEGMENT_SAMPLES, completed.pcm16.size)
        assertTrue(segmenter.isSpeechActive)
        assertTrue(segmenter.bufferedSampleCount <= VoiceActivitySegmenter.MAX_SEGMENT_SAMPLES)

        repeat(10) { index ->
            segmenter.process(window(1_200), 0.91f, timestamp(312 + index))
        }
        val tail = assertNotNullAndReturn(segmenter.flush())
        assertEquals(SpeechSegmentEndReason.USER_STOP, tail.endReason)
        assertTrue(tail.pcm16.size < VoiceActivitySegmenter.MAX_SEGMENT_SAMPLES)
    }

    @Test
    fun endSilenceHangoverSurvivesMaximumSegmentBoundary() {
        val segmenter = VoiceActivitySegmenter()
        repeat(5) { index ->
            segmenter.process(window(0), 0.01f, timestamp(index))
        }
        segmenter.process(window(1_000), 0.95f, timestamp(5))
        repeat(305) { index ->
            segmenter.process(window(1_100), 0.92f, timestamp(6 + index))
        }

        val maximumBoundary = segmenter.process(window(0), 0.02f, timestamp(311))
        val firstSegment = assertNotNullAndReturn(maximumBoundary.completedSegment)
        assertEquals(SpeechSegmentEndReason.MAX_DURATION, firstSegment.endReason)
        assertTrue(segmenter.isSpeechActive)

        // One 32 ms silence window was already observed at the split. Eighteen
        // more windows should complete the configured 608 ms end-silence window.
        var endUpdate: VoiceActivityUpdate? = null
        repeat(18) { index ->
            endUpdate = segmenter.process(window(0), 0.02f, timestamp(312 + index))
        }

        val completedUpdate = assertNotNullAndReturn(endUpdate)
        assertTrue(completedUpdate.speechEnded)
        assertNull(completedUpdate.completedSegment)
        assertFalse(segmenter.isSpeechActive)
    }

    @Test
    fun retainsShortSpeechTailAfterMaximumSegmentBoundary() {
        val segmenter = VoiceActivitySegmenter()
        repeat(5) { index ->
            segmenter.process(window(0), 0.01f, timestamp(index))
        }
        segmenter.process(window(1_000), 0.95f, timestamp(5))
        repeat(305) { index ->
            segmenter.process(window(1_100), 0.92f, timestamp(6 + index))
        }

        val maximumBoundary = segmenter.process(window(0), 0.02f, timestamp(311))
        val firstSegment = assertNotNullAndReturn(maximumBoundary.completedSegment)
        assertEquals(SpeechSegmentEndReason.MAX_DURATION, firstSegment.endReason)
        assertTrue(segmenter.isSpeechActive)

        // A short final phrase after the split is still part of the already
        // confirmed utterance. It must not be discarded by the 250 ms onset gate.
        segmenter.process(window(1_200), 0.92f, timestamp(312))
        var endUpdate: VoiceActivityUpdate? = null
        repeat(19) { index ->
            endUpdate = segmenter.process(window(0), 0.02f, timestamp(313 + index))
        }

        val completedUpdate = assertNotNullAndReturn(endUpdate)
        assertTrue(completedUpdate.speechEnded)
        val tailSegment = assertNotNullAndReturn(completedUpdate.completedSegment)
        assertEquals(SpeechSegmentEndReason.END_OF_SPEECH, tailSegment.endReason)
        assertTrue(tailSegment.pcm16.contains(1_200.toShort()))
        assertFalse(segmenter.isSpeechActive)
    }

    @Test
    fun resetDropsPendingAudioAndRestartsTimestampSequence() {
        val segmenter = VoiceActivitySegmenter()
        segmenter.process(window(1_000), 0.95f, timestamp(50))
        assertTrue(segmenter.isSpeechActive)

        segmenter.reset()

        assertFalse(segmenter.isSpeechActive)
        assertEquals(0, segmenter.bufferedSampleCount)
        var restarted = segmenter.process(window(2_000), 0.95f, timestamp(0))
        assertFalse(restarted.speechStarted)
        repeat(7) { index ->
            restarted = segmenter.process(
                window(2_001 + index),
                0.95f,
                timestamp(index + 1),
            )
        }
        assertTrue(restarted.speechStarted)
        assertTrue(restarted.speechActive)
    }

    @Test
    fun rejectsInvalidProbabilityWindowAndNonMonotonicTimestamp() {
        val segmenter = VoiceActivitySegmenter()
        assertTrue(runCatching {
            segmenter.process(ShortArray(10), 0.9f, timestamp(0))
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            segmenter.process(window(0), Float.NaN, timestamp(0))
        }.exceptionOrNull() is IllegalArgumentException)

        segmenter.process(window(0), 0.0f, timestamp(10))
        assertTrue(runCatching {
            segmenter.process(window(0), 0.0f, timestamp(9))
        }.exceptionOrNull() is IllegalArgumentException)
    }

    private fun window(value: Int): ShortArray =
        ShortArray(VoiceActivitySegmenter.WINDOW_SAMPLES) { value.toShort() }

    private fun timestamp(index: Int): Long =
        index * VoiceActivitySegmenter.WINDOW_DURATION_NS

    private fun assertNotNullAndReturn(update: VoiceActivityUpdate?): VoiceActivityUpdate {
        assertNotNull(update)
        return update!!
    }

    private fun assertNotNullAndReturn(segment: SpeechSegment?): SpeechSegment {
        assertNotNull(segment)
        return segment!!
    }
}
