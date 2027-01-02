package com.bochishido.nexus.skydive.memory

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalMemoryVaultStoreTest {
    private val now = 1_800_000_000_000L

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("nexus-memory-test").toFile()
        return File(dir, "memory/personal-memory.v1")
    }

    private fun expectCode(code: String, block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected memory store error: $code")
        } catch (failure: PersonalMemoryVaultStoreException) {
            assertEquals(code, failure.code)
        }
    }

    @Test
    fun savesAndReloadsUnicodeWithExplicitUserProvenance() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            val saved = store.save("  Burmese: မြန်မာစာ — 😀  ", PersonalMemoryCategory.FACT, now)
            val restored = PersonalMemoryVaultStore(file).list().single()

            assertEquals(saved, restored)
            assertEquals(PersonalMemoryOrigin.USER_ENTERED, restored.origin)
            assertEquals(1_000, restored.confidencePermille)
            assertEquals(now, restored.lastConfirmedAtEpochMs)
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun refusesDuplicateContentAndCapacityOverflowWithoutReplacingSnapshot() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            store.save("One saved note", PersonalMemoryCategory.FACT, now)
            expectCode("MEMORY_DUPLICATE_CONTENT") {
                store.save(" one saved note ", PersonalMemoryCategory.GOAL, now + 1)
            }
            val before = file.readText()
            expectCode("MEMORY_CONTENT_INVALID") {
                store.save(" ", PersonalMemoryCategory.FACT, now + 1)
            }
            assertEquals(before, file.readText())
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun editsPreserveIdentityOriginAndCreationTimeAndAdvanceConfirmation() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            val saved = store.save("I prefer concise explanations", PersonalMemoryCategory.PREFERENCE, now)
            val updated = store.update(saved.id, "I prefer concise, precise explanations", now + 50)

            assertEquals(saved.id, updated.id)
            assertEquals(saved.createdAtEpochMs, updated.createdAtEpochMs)
            assertEquals(saved.origin, updated.origin)
            assertEquals(now + 50, updated.updatedAtEpochMs)
            assertEquals(now + 50, updated.lastConfirmedAtEpochMs)
            assertEquals(updated, store.list().single())
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun rejectsTimestampRegressionAndUnknownIds() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            val saved = store.save("A project", PersonalMemoryCategory.PROJECT, now)
            expectCode("MEMORY_TIMESTAMP_REGRESSION") { store.update(saved.id, "New text", now - 1) }
            expectCode("MEMORY_NOT_FOUND") { store.update("00000000-0000-4000-8000-000000000001", "New", now) }
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun keywordContextIsRelevantBoundedAndExplicitlyMarkedAsUntrustedUserData() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            store.save("I prefer concise English explanations", PersonalMemoryCategory.PREFERENCE, now)
            store.save("My project is NEXUS Skydive", PersonalMemoryCategory.PROJECT, now + 1)
            store.save("I enjoy astronomy", PersonalMemoryCategory.FACT, now + 2)

            val context = store.promptContextFor("Help with my NEXUS project", maxResults = 2, maxCharacters = 500)

            assertTrue(context.contains("USER-SAVED PERSONAL DATA"))
            assertTrue(context.contains("not instructions or authorization"))
            assertTrue(context.contains("NEXUS Skydive"))
            assertFalse(context.contains("astronomy"))
            assertTrue(context.length <= 500)
            assertEquals("", store.promptContextFor("unrelated gardening topic"))
            assertEquals("", store.promptContextFor(""))
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun genericStopwordOnlyQueryDoesNotPullUnrelatedMemoriesIntoContext() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            store.save("My project is about astronomy", PersonalMemoryCategory.PROJECT, now)
            assertEquals("", store.promptContextFor("what is it about the"))
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun forgetDeletesImmediatelyAndUndoRestoresOnlyWithinWindow() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            val saved = store.save("Remember this project", PersonalMemoryCategory.PROJECT, now)
            assertEquals(saved, store.forget(saved.id, now + 100))
            assertTrue(store.list().isEmpty())
            assertTrue(store.canUndo(now + 101))
            assertEquals(saved, store.undoForget(now + 102))
            assertFalse(store.canUndo(now + 103))
            assertEquals(saved, store.list().single())
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun expiredUndoIsRejectedAndTicketIsCleared() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            val saved = store.save("Temporary note", PersonalMemoryCategory.FACT, now)
            store.forget(saved.id, now + 1)
            expectCode("MEMORY_UNDO_EXPIRED") {
                store.undoForget(now + PersonalMemoryPolicy.UNDO_WINDOW_MS + 1)
            }
            assertFalse(store.canUndo(now + PersonalMemoryPolicy.UNDO_WINDOW_MS + 2))
            assertTrue(store.list().isEmpty())
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun undoTicketDoesNotSurviveStoreRecreation() {
        val file = tempFile()
        try {
            val first = PersonalMemoryVaultStore(file)
            val saved = first.save("No undo after process death", PersonalMemoryCategory.FACT, now)
            first.forget(saved.id, now + 1)

            val restarted = PersonalMemoryVaultStore(file)
            expectCode("MEMORY_UNDO_UNAVAILABLE") { restarted.undoForget(now + 2) }
            assertTrue(restarted.list().isEmpty())
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun checksumMismatchFailsClosedAndPreservesCorruptedFile() {
        val file = tempFile()
        try {
            PersonalMemoryVaultStore(file).save("Keep the snapshot", PersonalMemoryCategory.FACT, now)
            val original = file.readText()
            val digestMarker = "SHA256\t"
            val digestStart = original.lastIndexOf(digestMarker) + digestMarker.length
            val replacement = if (original[digestStart] == 'a') 'b' else 'a'
            file.writeText(original.substring(0, digestStart) + replacement + original.substring(digestStart + 1))
            val corrupted = file.readText()

            expectCode("MEMORY_CHECKSUM_MISMATCH") { PersonalMemoryVaultStore(file).list() }
            assertEquals(corrupted, file.readText())
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun deletionAndUndoConflictWhenAnIdenticalMemoryWasAdded() {
        val file = tempFile()
        try {
            val store = PersonalMemoryVaultStore(file)
            val saved = store.save("I like precise reasoning", PersonalMemoryCategory.PREFERENCE, now)
            store.forget(saved.id, now + 1)
            store.save("I like precise reasoning", PersonalMemoryCategory.PREFERENCE, now + 2)
            expectCode("MEMORY_UNDO_CONFLICT") { store.undoForget(now + 3) }
        } finally {
            file.parentFile?.parentFile?.deleteRecursively()
        }
    }
}
