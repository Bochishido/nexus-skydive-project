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


    @Test
    fun verifiesStoredModelHashAndDetectsSameLengthTampering() {
        val data = payload()
        val root = temporaryFolder.newFolder("models")
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = { data.size.toLong() + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES },
        )
        val imported = store.importModel(
            sourceUri = "content://picker/model/integrity",
            displayName = "model.litertlm",
            declaredSizeBytes = data.size.toLong(),
        )
        val model = requireNotNull(imported.model)

        assertTrue(store.verifyModelIntegrity())

        val tampered = data.copyOf().apply { this[0] = (this[0].toInt() xor 0x7f).toByte() }
        model.file.writeBytes(tampered)

        assertFalse(store.verifyModelIntegrity())
    }

    @Test
    fun cancellationDoesNotActivatePartialModelOrLeaveTemporaryFiles() {
        val data = payload()
        val root = temporaryFolder.newFolder("models")
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider {
                Thread.currentThread().interrupt()
                ByteArrayInputStream(data)
            },
            usableBytesProvider = { data.size.toLong() + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES },
        )

        try {
            val result = store.importModel(
                sourceUri = "content://picker/model/cancel",
                displayName = "model.litertlm",
                declaredSizeBytes = data.size.toLong(),
            )

            assertEquals(ModelImportError.CANCELLED, result.error)
            assertNull(store.currentModel())
            assertFalse(root.listFiles().orEmpty().any { it.name.endsWith(".part") })
        } finally {
            // Clear the interrupt flag so JUnit can safely execute later tests.
            Thread.interrupted()
        }
    }

    @Test
    fun emitsMonotonicBoundedProgressDuringStreamingCopy() {
        val data = payload()
        val root = temporaryFolder.newFolder("models")
        val updates = mutableListOf<Pair<Long, Long>>()
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = { data.size.toLong() + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/progress",
            displayName = "model.litertlm",
            declaredSizeBytes = data.size.toLong(),
            onProgress = { copied, total -> updates.add(copied to total) },
        )

        assertTrue(result.isSuccess)
        assertTrue(updates.isNotEmpty())
        assertEquals(data.size.toLong(), updates.last().first)
        assertEquals(data.size.toLong(), updates.last().second)
        assertTrue(updates.all { (copied, total) -> copied in 0..total })
        assertTrue(updates.zipWithNext().all { (left, right) -> right.first >= left.first })
    }

    @Test
    fun removesAbandonedPartialFilesBeforeStartingANewImport() {
        val data = payload()
        val root = temporaryFolder.newFolder("models")
        val abandoned = File(root, ".nexus-model-abandoned.part").apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = { data.size.toLong() + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/cleanup",
            displayName = "model.litertlm",
            declaredSizeBytes = data.size.toLong(),
        )

        assertTrue(result.isSuccess)
        assertFalse(abandoned.exists())
    }


    @Test
    fun importsModelWhenDocumentProviderDoesNotReportItsSize() {
        val data = payload()
        val root = temporaryFolder.newFolder("unknown-size-models")
        val updates = mutableListOf<Pair<Long, Long>>()
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = {
                data.size.toLong() + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES
            },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/unknown-size",
            displayName = "provider-omitted-size.litertlm",
            declaredSizeBytes = LocalModelFilePolicy.UNKNOWN_SIZE_BYTES,
            onProgress = { copied, total -> updates.add(copied to total) },
        )

        assertTrue(result.isSuccess)
        val stored = requireNotNull(result.model)
        assertEquals(data.size.toLong(), stored.sizeBytes)
        assertEquals(hash(data), stored.sha256)
        assertEquals(data.toList(), stored.file.readBytes().toList())
        assertEquals(stored, store.currentModel())
        assertTrue(store.verifyModelIntegrity())
        assertTrue(updates.isNotEmpty())
        assertEquals(data.size.toLong(), updates.last().first)
        assertEquals(LocalModelFilePolicy.UNKNOWN_SIZE_BYTES, updates.last().second)
    }

    @Test
    fun unknownSizeImportRejectsStreamBelowMinimumLength() {
        val data = ByteArray(LocalModelFilePolicy.MIN_MODEL_BYTES.toInt() - 1)
        val root = temporaryFolder.newFolder("undersized-unknown-model")
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = {
                LocalModelFilePolicy.MIN_MODEL_BYTES + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES
            },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/undersized-unknown",
            displayName = "undersized.litertlm",
            declaredSizeBytes = LocalModelFilePolicy.UNKNOWN_SIZE_BYTES,
        )

        assertEquals(ModelImportError.INVALID_FILE_SIZE, result.error)
        assertNull(store.currentModel())
        assertFalse(root.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }

    @Test
    fun unknownSizeImportStopsBeforeConsumingReservedStorageHeadroom() {
        val data = ByteArray((ModelImportStoragePolicy.UNKNOWN_SIZE_RECHECK_INTERVAL_BYTES + 257L).toInt())
        val root = temporaryFolder.newFolder("low-headroom-unknown-model")
        var storageChecks = 0
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = {
                storageChecks += 1
                if (storageChecks == 1) {
                    LocalModelFilePolicy.MIN_MODEL_BYTES + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES
                } else {
                    LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES
                }
            },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/low-headroom",
            displayName = "low-headroom.litertlm",
            declaredSizeBytes = LocalModelFilePolicy.UNKNOWN_SIZE_BYTES,
        )

        assertEquals(ModelImportError.INSUFFICIENT_STORAGE, result.error)
        assertNull(store.currentModel())
        assertFalse(root.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }

    @Test
    fun knownSizeImportDoesNotQueryStorageForEveryCopyBuffer() {
        val data = ByteArray(2 * 1024 * 1024 + 257)
        val root = temporaryFolder.newFolder("bounded-storage-checks")
        var storageChecks = 0
        val store = LocalModelStore(
            modelDirectory = root,
            inputProvider = ModelInputProvider { ByteArrayInputStream(data) },
            usableBytesProvider = {
                storageChecks += 1
                data.size.toLong() + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES
            },
        )

        val result = store.importModel(
            sourceUri = "content://picker/model/bounded-storage-checks",
            displayName = "bounded-storage-checks.litertlm",
            declaredSizeBytes = data.size.toLong(),
        )

        assertTrue(result.isSuccess)
        assertEquals(1, storageChecks)
    }

}
