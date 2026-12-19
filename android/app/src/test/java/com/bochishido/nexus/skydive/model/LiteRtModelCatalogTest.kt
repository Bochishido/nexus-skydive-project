package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteRtModelCatalogTest {
    @Test
    fun gemma4E2bCandidateFitsCurrentImporterAndIsMultimodal() {
        assertTrue(
            LiteRtModelCatalog.isWithinCurrentImportLimit(
                LiteRtModelCatalog.GEMMA4_E2B_FILE_SIZE_BYTES,
            ),
        )
        assertEquals(8, LiteRtModelCatalog.GEMMA4_E2B_MIN_DEVICE_MEMORY_GB)
        assertTrue(LiteRtModelCatalog.GEMMA4_E2B_SUPPORTS_IMAGE)
        assertTrue(LiteRtModelCatalog.GEMMA4_E2B_SUPPORTS_AUDIO)
        assertEquals(40, LiteRtModelCatalog.GEMMA4_E2B_REVISION.length)
        assertTrue(LiteRtModelCatalog.GEMMA4_E2B_DOWNLOAD_URL.contains(LiteRtModelCatalog.GEMMA4_E2B_REVISION))
    }

    @Test
    fun legacyGemma3nE2bArtifactIsRejectedByCurrentImporterLimit() {
        assertFalse(
            LiteRtModelCatalog.isWithinCurrentImportLimit(
                LiteRtModelCatalog.GEMMA3N_E2B_FILE_SIZE_BYTES,
            ),
        )
    }

    @Test
    fun smallerGemma3OneBillionCandidateIsTextOnly() {
        assertTrue(
            LiteRtModelCatalog.isWithinCurrentImportLimit(
                LiteRtModelCatalog.GEMMA3_1B_FILE_SIZE_BYTES,
            ),
        )
        assertFalse(LiteRtModelCatalog.GEMMA3_1B_SUPPORTS_IMAGE)
        assertFalse(LiteRtModelCatalog.GEMMA3_1B_SUPPORTS_AUDIO)
    }

    @Test
    fun pinnedGemma4IdentityIsRequiredForGpuVisionPath() {
        assertTrue(
            LiteRtModelCatalog.requiresGpuVisionBackend(
                LiteRtModelCatalog.GEMMA4_E2B_FILE_NAME,
                LiteRtModelCatalog.GEMMA4_E2B_FILE_SIZE_BYTES,
            ),
        )
        assertFalse(
            LiteRtModelCatalog.requiresGpuVisionBackend(
                "renamed-" + LiteRtModelCatalog.GEMMA4_E2B_FILE_NAME,
                LiteRtModelCatalog.GEMMA4_E2B_FILE_SIZE_BYTES,
            ),
        )
        assertFalse(
            LiteRtModelCatalog.requiresGpuVisionBackend(
                LiteRtModelCatalog.GEMMA4_E2B_FILE_NAME,
                LiteRtModelCatalog.GEMMA4_E2B_FILE_SIZE_BYTES + 1L,
            ),
        )
    }
}
