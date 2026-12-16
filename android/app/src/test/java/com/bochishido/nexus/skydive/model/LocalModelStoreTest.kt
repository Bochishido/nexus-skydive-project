package com.bochishido.nexus.skydive.model

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalModelStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun payload(): ByteArray =
        ByteArray(LocalModelFilePolicy.MIN_MODEL_BYTES.toInt() + 257) { (it % 239).toByte() }

    private fun hash(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    @Test
    fun importsSelectedModelAndRecordsVerifiedSha256() {
        val data = payload()
        val root = temporaryFolder.newFolder("models")
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = { data.size.toLong() + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/1",
            displayName = "gemma-3n-e2b-it.litertlm",
            declaredSizeBytes = data.size.toLong(),
        )

        assertTrue(result.isSuccess)
        val stored = requireNotNull(result.model)
        assertEquals(hash(data), stored.sha256)
        assertEquals(data.size.toLong(), stored.sizeBytes)
        assertEquals(data.toList(), stored.file.readBytes().toList())
        assertEquals(stored, store.currentModel())
    }

    @Test
    fun rejectsInvalidMetadataBeforeOpeningTheSelectedUri() {
        val root = temporaryFolder.newFolder("models")
        var opened = false
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider {
                opened = true
                ByteArrayInputStream(payload())
            },
            usableBytesProvider = { 10_000_000L },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/2",
            displayName = "model.bin",
            declaredSizeBytes = payload().size.toLong(),
        )

        assertEquals(ModelImportError.INVALID_FILE_NAME, result.error)
        assertFalse(opened)
        assertNull(store.currentModel())
    }

    @Test
    fun declaredLengthMismatchDoesNotActivatePartialModel() {
        val data = payload()
        val root = temporaryFolder.newFolder("models")
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = { 1_000_000_000L },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/3",
            displayName = "model.litertlm",
            declaredSizeBytes = data.size.toLong() + 1L,
        )

        assertEquals(ModelImportError.SIZE_MISMATCH, result.error)
        assertFalse(result.isSuccess)
        assertNull(store.currentModel())
        assertFalse(root.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }

    @Test
    fun failedReplacementLeavesThePreviousVerifiedModelActive() {
        val first = payload()
        val root = temporaryFolder.newFolder("models")
        var sourceCount = 0
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider {
                sourceCount += 1
                if (sourceCount == 1) ByteArrayInputStream(first)
                else throw IOException("simulated source interruption")
            },
            usableBytesProvider = { 1_000_000_000L },
        )

        val firstResult = store.importModel(
            sourceUri = "content://picker/model/first",
            displayName = "first.litertlm",
            declaredSizeBytes = first.size.toLong(),
        )
        assertTrue(firstResult.isSuccess)
        val firstModel = requireNotNull(firstResult.model)

        val secondResult = store.importModel(
            sourceUri = "content://picker/model/second",
            displayName = "second.litertlm",
            declaredSizeBytes = first.size.toLong(),
        )

        assertEquals(ModelImportError.SOURCE_READ_FAILED, secondResult.error)
        assertEquals(firstModel, store.currentModel())
        assertTrue(firstModel.file.exists())
        assertFalse(root.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }

    @Test
    fun insufficientStorageDoesNotOpenOrReplaceTheModel() {
        val data = payload()
        val root = temporaryFolder.newFolder("models")
        var opened = false
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider {
                opened = true
                ByteArrayInputStream(data)
            },
            usableBytesProvider = { data.size.toLong() },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/4",
            displayName = "model.litertlm",
            declaredSizeBytes = data.size.toLong(),
        )

        assertEquals(ModelImportError.INSUFFICIENT_STORAGE, result.error)
        assertFalse(opened)
        assertNull(store.currentModel())
    }

    @Test
    fun activeModelIsNotReportedWhenMetadataPointsToMissingFile() {
        val root = temporaryFolder.newFolder("models")
        val metadata = File(root, "active.properties")
        metadata.writeText(
            "sha256=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\n" +
                "sizeBytes=2048\n" +
                "displayName=missing.litertlm\n",
        )
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(payload()) },
            usableBytesProvider = { 1_000_000_000L },
        )

        assertNull(store.currentModel())
    }
}
