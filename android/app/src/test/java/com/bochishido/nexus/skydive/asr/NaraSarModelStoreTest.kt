package com.bochishido.nexus.skydive.asr

import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NaraSarModelStoreTest {
    @Test
    fun rejectsPartialDownloadsWithoutReadyMarker() {
        val root = Files.createTempDirectory("nara-sar-store-").toFile()
        try {
            val store = NaraSarModelStore(File(root, "model"))
            assertTrue(store.directory.mkdirs())
            NaraSarModelCatalog.assets.forEach { asset ->
                File(store.directory, asset.fileName + ".part").writeBytes(byteArrayOf(1, 2, 3))
            }
            assertFalse(store.isInstalled())
            assertFalse(store.verifyInstalled())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rechecksSha256EvenWhenReadyMarkerAndAssetSizesLookValid() {
        val root = Files.createTempDirectory("nara-sar-integrity-").toFile()
        try {
            val store = NaraSarModelStore(File(root, "model"))
            assertTrue(store.directory.mkdirs())
            NaraSarModelCatalog.assets.forEach { asset ->
                File(store.directory, asset.fileName).writeBytes(byteArrayOf(1, 2, 3))
            }
            File(store.directory, ".nara-sar-ready")
                .writeText(NaraSarModelCatalog.REVISION, Charsets.UTF_8)

            assertTrue(store.isInstalled())
            assertFalse(store.verifyInstalled())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun refusesDownloadBeforeCreatingFilesWhenStorageReserveIsUnavailable() = runBlocking {
        val root = Files.createTempDirectory("nara-sar-space-").toFile()
        try {
            val directory = File(root, "model")
            val store = NaraSarModelStore(
                directory = directory,
                usableBytesProvider = { NaraSarModelCatalog.requiredStorageBytes - 1L },
            )
            val result = runCatching { store.ensureDownloaded() }
            assertTrue(result.exceptionOrNull() is IOException)
            assertFalse(directory.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
