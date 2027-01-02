package com.bochishido.nexus.skydive.memory

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MemoryVaultStoreInstrumentedTest {
    private lateinit var context: Context
    private lateinit var databaseName: String
    private lateinit var keyAlias: String
    private lateinit var store: EncryptedMemoryVaultStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val suffix = UUID.randomUUID().toString().replace("-", "")
        databaseName = "memory-vault-test-$suffix.db"
        keyAlias = "nexus.skydive.memory.test.$suffix."
        store = EncryptedMemoryVaultStore(context, databaseName, keyAliasPrefix = keyAlias)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase(databaseName)
        runCatching {
            val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val aliases = keyStore.aliases()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                if (alias.startsWith(keyAlias)) keyStore.deleteEntry(alias)
            }
        }
    }

    @Test
    fun persistsAcrossRepositoryRecreationAndDoesNotStorePlaintext() {
        val saved = store.save(
            MemoryDraft(
                title = "Language preference",
                content = "Reply in English unless I use another language.",
                category = "preferences",
                source = MemorySource("User statement"),
            ),
            explicitlyConfirmed = true,
        )
        assertEquals(listOf(saved.id), store.listActive().map { it.id })

        val db = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        val ciphertext = try {
            db.rawQuery("SELECT payload FROM memory_records WHERE id = ?", arrayOf(saved.id)).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getBlob(0)
            }
        } finally {
            db.close()
        }
        val encoded = String(ciphertext, Charsets.ISO_8859_1)
        assertFalse(encoded.contains("Language preference"))
        assertFalse(encoded.contains("Reply in English"))

        store.close()
        store = EncryptedMemoryVaultStore(context, databaseName, keyAlias)
        assertEquals("Language preference", store.listActive().single().title)
    }

    @Test
    fun replacingSupersedesOldVersionAndForgetRemovesWholeHistoryChain() {
        val first = store.save(
            MemoryDraft("Preferred language", "English"),
            explicitlyConfirmed = true,
        )
        val second = store.replace(
            first.id,
            MemoryDraft("Preferred language", "English first; Burmese when requested."),
            explicitlyConfirmed = true,
        )
        assertEquals(second.id, store.listActive().single().id)
        assertTrue(store.forget(second.id))
        assertTrue(store.listActive().isEmpty())
        assertTrue(store.canUndoForget)
        assertFalse(hasMemoryKey(first.id))
        assertFalse(hasMemoryKey(second.id))
        assertTrue(store.undoForget())
        assertEquals(second.id, store.listActive().single().id)
        assertTrue(hasMemoryKey(second.id))
    }


    @Test
    fun editingCanRemovePreviouslyAttachedSourceProvenance() {
        val first = store.save(
            MemoryDraft(
                title = "Research note",
                content = "Keep the claim but remove the external source.",
                source = MemorySource("Old source", "https://example.com/old-source", userReviewed = true),
            ),
            explicitlyConfirmed = true,
        )
        val updated = store.replace(
            first.id,
            MemoryDraft(
                title = "Research note",
                content = "Keep the claim without the source link.",
            ),
            explicitlyConfirmed = true,
        )
        assertEquals(null, updated.source)
        assertEquals(null, store.listActive().single().source)
    }

    @Test
    fun archivedNotesAreNotReturnedToSearchOrModelContext() {
        val saved = store.save(
            MemoryDraft("Old project", "This project is archived."),
            explicitlyConfirmed = true,
        )
        store.archive(saved.id)
        assertTrue(store.listActive().isEmpty())
        assertTrue(store.search("project").isEmpty())
        assertEquals("", store.modelContext("project"))
    }

    private fun hasMemoryKey(recordId: String): Boolean =
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            .containsAlias(keyAlias + recordId)

    private fun deleteMemoryKey(recordId: String) {
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            .deleteEntry(keyAlias + recordId)
    }


    @Test
    fun missingPerRecordKeyFailsClosedWithoutRecreatingOrDeletingCiphertext() {
        val saved = store.save(
            MemoryDraft("Protected note", "This content must remain unreadable without its key."),
            explicitlyConfirmed = true,
        )
        assertTrue(hasMemoryKey(saved.id))
        deleteMemoryKey(saved.id)

        val failure = runCatching { store.listActive() }.exceptionOrNull()
        assertTrue(failure is MemoryVaultException)
        assertEquals("MEMORY_KEY_MISSING", (failure as MemoryVaultException).code)
        assertFalse(hasMemoryKey(saved.id))

        val db = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        try {
            db.rawQuery("SELECT id FROM memory_records WHERE id = ?", arrayOf(saved.id)).use { cursor ->
                assertTrue("Ciphertext row should remain for explicit recovery/diagnostics.", cursor.moveToFirst())
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun forgetUndoIsNotRestoredAfterRepositoryRecreation() {
        val saved = store.save(
            MemoryDraft("Temporary note", "This note should be forgotten."),
            explicitlyConfirmed = true,
        )
        assertTrue(store.forget(saved.id))
        store.close()
        store = EncryptedMemoryVaultStore(context, databaseName, keyAlias)
        assertFalse(store.canUndoForget)
        assertFalse(store.undoForget())
        assertTrue(store.listActive().isEmpty())
    }
}
