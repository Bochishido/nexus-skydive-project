package com.bochishido.nexus.skydive.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NaraSarAsrPolicyTest {
    @Test
    fun admitsOnlySufficientMemoryAndStorage() {
        assertTrue(NaraSarAsrPolicy.canInitialize(1_500_000_000L, false))
        assertFalse(NaraSarAsrPolicy.canInitialize(1_000_000_000L, false))
        assertFalse(NaraSarAsrPolicy.canInitialize(2_000_000_000L, true))
        assertTrue(NaraSarAsrPolicy.canInstall(NaraSarModelCatalog.requiredStorageBytes))
        assertFalse(NaraSarAsrPolicy.canInstall(NaraSarModelCatalog.requiredStorageBytes - 1L))
    }

    @Test
    fun restrictsAudioToOneToTenSecondsAtSixteenKilohertz() {
        assertTrue(NaraSarAsrPolicy.isValidChunk(16_000))
        assertTrue(NaraSarAsrPolicy.isValidChunk(160_000))
        assertFalse(NaraSarAsrPolicy.isValidChunk(15_999))
        assertFalse(NaraSarAsrPolicy.isValidChunk(160_001))
        assertFalse(NaraSarAsrPolicy.isValidChunk(160_000, 48_000))
    }

    @Test
    fun normalizationProducesZeroMeanAndApproximatelyUnitVariance() {
        val source = ShortArray(16_000) { index ->
            (((index % 101) - 50) * 250).toShort()
        }
        val normalized = NaraSarAsrPolicy.normalizePcm16(source)
        assertEquals(source.size, normalized.size)
        val mean = normalized.average()
        val variance = normalized.sumOf { value -> (value - mean) * (value - mean) } / normalized.size
        assertTrue(abs(mean) < 0.0001)
        assertTrue(abs(variance - 1.0) < 0.002)
    }

    @Test
    fun rejectsAudioOutsideModelBounds() {
        val error = runCatching {
            NaraSarAsrPolicy.normalizePcm16(ShortArray(2_000))
        }.exceptionOrNull()
        assertEquals("NARA_SAR_AUDIO_CHUNK_OUT_OF_RANGE", error?.message)
    }

    @Test
    fun upstreamRevisionAndAssetHashesArePinned() {
        assertEquals("d3c838894d9be4f4e8195a7abccaf00ebeb407ef", NaraSarModelCatalog.REVISION)
        assertEquals(3, NaraSarModelCatalog.assets.size)
        assertTrue(NaraSarModelCatalog.assets.all { it.sha256.length == 64 })
        assertTrue(NaraSarModelCatalog.assets.all { it.url.startsWith("https://huggingface.co/") })
    }
}
