package com.bochishido.nexus.skydive.tts

import dev.amkyaw.nara.core.NaraVoice
import com.bochishido.nexus.skydive.model.LocalInferenceResponseOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NaraTtsPolicyTest {
    @Test
    fun exposesFourPinnedVoiceChoicesWithThreeSha256FilesEach() {
        assertEquals(4, NaraTtsVoiceCatalog.voices.size)
        assertEquals(4, NaraTtsVoiceCatalog.voices.map { it.id }.distinct().size)
        NaraTtsVoiceCatalog.voices.forEach { voice ->
            assertEquals(3, voice.files.size)
            voice.files.forEach { file ->
                assertTrue(file.sha256.matches(Regex("[a-f0-9]{64}")))
                assertTrue(file.maxBytes > 0L)
            }
        }
        assertNotNull(NaraTtsVoiceCatalog.find("shoon"))
        assertNull(NaraTtsVoiceCatalog.find("../shoon"))
    }

    @Test
    fun modelDoesNotLoadWhenAndroidReportsLowMemory() {
        assertEquals(
            NaraTtsMemoryPolicy.SYSTEM_LOW_MEMORY,
            NaraTtsMemoryPolicy.validate(2L * 1024L * 1024L * 1024L, true),
        )
    }

    @Test
    fun modelRequiresAtLeast768MibAvailableRam() {
        assertEquals(
            NaraTtsMemoryPolicy.INSUFFICIENT_HEADROOM,
            NaraTtsMemoryPolicy.validate(
                NaraTtsMemoryPolicy.MIN_AVAILABLE_MEMORY_BYTES - 1,
                false,
            ),
        )
        assertNull(
            NaraTtsMemoryPolicy.validate(
                NaraTtsMemoryPolicy.MIN_AVAILABLE_MEMORY_BYTES,
                false,
            ),
        )
    }

    @Test
    fun unavailableMemoryFailsClosed() {
        assertEquals(
            NaraTtsMemoryPolicy.MEMORY_UNAVAILABLE,
            NaraTtsMemoryPolicy.validate(-1L, false),
        )
    }

    @Test
    fun voiceMetadataParserHandlesTheModelVocabularyAndSampleRate() {
        val voice = NaraVoice.fromJson(
            "test",
            """{"vocab":{"a":5,"b":6},"centers":[2],"styles":[[0.1,0.2]],"sample_rate":24000}""",
        )

        assertEquals(24_000, voice.sampleRate)
        assertTrue(voice.tokenize("aba").contentEquals(intArrayOf(5, 6, 5)))
        assertEquals(0.1f, voice.styleFor(2)[0], 0.0001f)
    }
    @Test
    fun automaticSpeechRequiresOptInInstalledVoiceAndCompleteResponse() {
        assertTrue(
            NaraTtsAutoSpeakPolicy.shouldSpeakReply(
                enabled = true,
                voiceInstalled = true,
                outcome = LocalInferenceResponseOutcome.COMPLETE,
            ),
        )
        assertFalse(
            NaraTtsAutoSpeakPolicy.shouldSpeakReply(
                enabled = false,
                voiceInstalled = true,
                outcome = LocalInferenceResponseOutcome.COMPLETE,
            ),
        )
        assertFalse(
            NaraTtsAutoSpeakPolicy.shouldSpeakReply(
                enabled = true,
                voiceInstalled = false,
                outcome = LocalInferenceResponseOutcome.COMPLETE,
            ),
        )
        listOf(
            LocalInferenceResponseOutcome.DISPLAY_TRUNCATED,
            LocalInferenceResponseOutcome.EMPTY_RESPONSE,
            LocalInferenceResponseOutcome.INTERRUPTED,
        ).forEach { outcome ->
            assertFalse(NaraTtsAutoSpeakPolicy.shouldSpeakReply(true, true, outcome))
        }
    }

}
