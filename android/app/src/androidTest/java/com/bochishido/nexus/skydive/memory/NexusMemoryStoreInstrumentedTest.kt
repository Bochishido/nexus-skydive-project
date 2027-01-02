package com.bochishido.nexus.skydive.memory

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NexusMemoryStoreInstrumentedTest {
    private fun draft(
        title: String = "Phone preference",
        content: String = "Keep the assistant local-first and ask before external actions.",
        approved: Boolean = true,
        origin: MemoryOrigin = MemoryOrigin.USER_STATED,
        verification: MemoryVerification = MemoryVerification.USER_STATED,
    ) = MemoryDraft(
        title = title,
        content = content,
        kind = MemoryKind.CORE,
        origin = origin,
        confidence = MemoryConfidence.UNRATED,
        verification = verification,
        explicitlyApproved = approved,
    )

    @Test
    fun persistsApprovedMemoryAndRejectsUnapprovedWrites() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "memory-test-${UUID.randomUUID()}.db"
        try {
            NexusMemoryStore(context, databaseName).use { store ->
                val saved = store.save(draft())
                assertNotNull(store.get(saved.id))
                assertEquals(1, store.listRecent().size)
                try {
                    store.save(draft(title = "Unapproved", approved = false))
                    throw AssertionError("Unapproved memory must not be stored.")
                } catch (failure: MemoryStoreException) {
                    assertEquals("MEMORY_REVIEW_REQUIRED", failure.code)
                }
            }
            NexusMemoryStore(context, databaseName).use { reopened ->
                assertEquals("Phone preference", reopened.listRecent().single().title)
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun editsArchiveAndRestoreOnlyWithExplicitApproval() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "memory-test-${UUID.randomUUID()}.db"
        try {
            NexusMemoryStore(context, databaseName).use { store ->
                val saved = store.save(draft())
                val edited = store.update(
                    saved.id,
                    draft(title = "Updated preference", content = "Verify outcomes before reporting task completion."),
                )
                assertEquals(MemoryOrigin.USER_EDITED, edited.origin)
                assertEquals("Updated preference", store.get(saved.id)?.title)
                var archiveDenied = false
                try {
                    store.setArchived(saved.id, archived = true, explicitlyApproved = false)
                } catch (failure: MemoryStoreException) {
                    archiveDenied = failure.code == "MEMORY_REVIEW_REQUIRED"
                }
                assertTrue(archiveDenied)
                assertTrue(store.setArchived(saved.id, archived = true, explicitlyApproved = true))
                assertTrue(store.listRecent().isEmpty())
                assertEquals(1, store.listRecent(includeArchived = true).size)
                assertTrue(store.setArchived(saved.id, archived = false, explicitlyApproved = true))
                assertEquals(1, store.listRecent().size)
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun forgetDeletesDatabaseRowAndAllowsOneTimeShortLivedUndo() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "memory-test-${UUID.randomUUID()}.db"
        try {
            var elapsed = 10_000L
            NexusMemoryStore(context, databaseName, elapsedRealtimeMs = { elapsed }).use { store ->
                val saved = store.save(draft())
                val receipt = store.forget(saved.id, explicitlyApproved = true)
                assertNotNull(receipt)
                assertNull(store.get(saved.id))
                assertNotNull(store.undoForget(receipt!!.token, explicitlyApproved = true))
                assertNotNull(store.get(saved.id))
                assertNull(store.undoForget(receipt.token, explicitlyApproved = true))
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun forgetUndoExpiresAndIsNotAvailableAfterStoreRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "memory-test-${UUID.randomUUID()}.db"
        try {
            var elapsed = 5_000L
            val savedId: String
            val token: String
            NexusMemoryStore(context, databaseName, elapsedRealtimeMs = { elapsed }).use { store ->
                val saved = store.save(draft())
                savedId = saved.id
                token = store.forget(saved.id, explicitlyApproved = true)!!.token
                assertNotNull(token)
            }
            NexusMemoryStore(context, databaseName, elapsedRealtimeMs = { elapsed }).use { reopened ->
                assertNull(reopened.undoForget(token, explicitlyApproved = true))
                assertNull(reopened.get(savedId))
            }
            NexusMemoryStore(context, databaseName, elapsedRealtimeMs = { elapsed }).use { store ->
                val saved = store.save(draft(title = "Temporary note"))
                val receipt = store.forget(saved.id, explicitlyApproved = true)!!
                elapsed += MemoryPolicy.FORGET_UNDO_WINDOW_MS + 1L
                assertNull(store.undoForget(receipt.token, explicitlyApproved = true))
                assertNull(store.get(saved.id))
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun modelExtractedMemoriesAreNotReturnedForRecallUntilReviewed() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "memory-test-${UUID.randomUUID()}.db"
        try {
            NexusMemoryStore(context, databaseName).use { store ->
                val unreviewed = store.save(
                    draft(
                        title = "Suggested preference",
                        content = "The model guessed a possible preference.",
                        origin = MemoryOrigin.MODEL_EXTRACTED,
                        verification = MemoryVerification.UNVERIFIED,
                    ),
                )
                assertNotNull(store.get(unreviewed.id))
                assertTrue(store.recallForPrompt("preference").isEmpty())
                val reviewed = store.save(
                    draft(
                        title = "Confirmed preference",
                        content = "The user reviewed and confirmed the language preference.",
                        origin = MemoryOrigin.IMPORTED,
                        verification = MemoryVerification.USER_REVIEWED,
                    ),
                )
                assertEquals(reviewed.id, store.recallForPrompt("language preference").single().id)
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
    @Test
    fun recordAccessUpdatesOnlyActiveDistinctIdsAndHonorsRecallLimit() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "memory-test-${UUID.randomUUID()}.db"
        var clock = 10_000L
        try {
            NexusMemoryStore(context, databaseName, wallClockMs = { clock }).use { store ->
                val records = (0 until MemoryPolicy.MAX_RECALL_RECORDS + 1).map { index ->
                    store.save(draft(title = "Access record $index"))
                }
                val archived = store.save(draft(title = "Archived access record"))
                assertTrue(store.setArchived(archived.id, archived = true, explicitlyApproved = true))

                clock = 20_000L
                store.recordAccess(records.map { it.id } + archived.id + records.first().id)

                records.forEachIndexed { index, record ->
                    val updated = store.get(record.id)!!
                    assertEquals(if (index < MemoryPolicy.MAX_RECALL_RECORDS) 1 else 0, updated.accessCount)
                    assertEquals(
                        if (index < MemoryPolicy.MAX_RECALL_RECORDS) clock else null,
                        updated.lastAccessedAtEpochMillis,
                    )
                }
                val archivedRecord = store.get(archived.id)!!
                assertEquals(0, archivedRecord.accessCount)
                assertNull(archivedRecord.lastAccessedAtEpochMillis)
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

}
