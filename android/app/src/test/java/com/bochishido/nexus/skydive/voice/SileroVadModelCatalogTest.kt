package com.bochishido.nexus.skydive.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SileroVadModelCatalogTest {
    @Test
    fun modelIdentityIsPinnedToTheUpstreamV63Commit() {
        assertEquals(
            "63d4a2a7bfce8cd9bb39ed8fa0afcb5236d73e01",
            SileroVadModelCatalog.REVISION,
        )
        assertEquals("silero_vad_16k_op15.onnx", SileroVadModelCatalog.FILE_NAME)
        assertEquals(1_250_932L, SileroVadModelCatalog.FILE_BYTES)
        assertTrue(SileroVadModelCatalog.hasValidDigest(SileroVadModelCatalog.SHA256))
        assertTrue(SileroVadModelCatalog.DOWNLOAD_URL.contains(SileroVadModelCatalog.REVISION))
        assertTrue(SileroVadModelCatalog.DOWNLOAD_URL.startsWith("https://raw.githubusercontent.com/"))
    }

    @Test
    fun onlyExpectedModelSizeIsAccepted() {
        assertTrue(SileroVadModelCatalog.hasValidFileSize(SileroVadModelCatalog.FILE_BYTES))
        assertFalse(SileroVadModelCatalog.hasValidFileSize(SileroVadModelCatalog.FILE_BYTES - 1))
        assertFalse(SileroVadModelCatalog.hasValidFileSize(SileroVadModelCatalog.MAX_FILE_BYTES + 1))
    }
}
