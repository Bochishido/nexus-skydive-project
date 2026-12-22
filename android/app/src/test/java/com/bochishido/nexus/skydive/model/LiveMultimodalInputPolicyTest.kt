package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveMultimodalInputPolicyTest {
    @Test
    fun rejectsEmptyMediaAndZeroLengthPayloads() {
        assertFalse(LiveMultimodalInputPolicy.isWithinBounds(null, null))
        assertFalse(LiveMultimodalInputPolicy.isWithinBounds(0, null))
        assertFalse(LiveMultimodalInputPolicy.isWithinBounds(null, 0))
    }

    @Test
    fun acceptsEachSupportedMediaPayloadAtItsExactLimit() {
        assertTrue(
            LiveMultimodalInputPolicy.isWithinBounds(
                imageBytes = LiveMultimodalInputPolicy.MAX_IMAGE_BYTES,
                audioBytes = null,
            ),
        )
        assertTrue(
            LiveMultimodalInputPolicy.isWithinBounds(
                imageBytes = null,
                audioBytes = LiveMultimodalInputPolicy.MAX_AUDIO_BYTES,
            ),
        )
    }

    @Test
    fun rejectsOversizedImageOrAudioPayloads() {
        assertFalse(
            LiveMultimodalInputPolicy.isWithinBounds(
                imageBytes = LiveMultimodalInputPolicy.MAX_IMAGE_BYTES + 1,
                audioBytes = null,
            ),
        )
        assertFalse(
            LiveMultimodalInputPolicy.isWithinBounds(
                imageBytes = null,
                audioBytes = LiveMultimodalInputPolicy.MAX_AUDIO_BYTES + 1,
            ),
        )
    }

    @Test
    fun acceptsTheCombinedBoundAndRejectsNegativeLengths() {
        assertTrue(
            LiveMultimodalInputPolicy.isWithinBounds(
                imageBytes = LiveMultimodalInputPolicy.MAX_IMAGE_BYTES,
                audioBytes = LiveMultimodalInputPolicy.MAX_AUDIO_BYTES,
            ),
        )
        assertFalse(LiveMultimodalInputPolicy.isWithinBounds(-1, null))
        assertFalse(LiveMultimodalInputPolicy.isWithinBounds(null, -1))
    }
}
