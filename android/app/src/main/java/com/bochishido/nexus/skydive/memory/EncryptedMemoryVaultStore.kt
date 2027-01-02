package com.bochishido.nexus.skydive.memory

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.io.Closeable
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MemoryVaultException(
    val code: String,
    cause: Throwable? = null,
) : IllegalStateException(code, cause)

/**
 * App-private SQLite index with AES-GCM encrypted record payloads.
 *
 * The database stores only random record IDs, creation timestamps and authenticated
 * ciphertext. Search decrypts the bounded local record set in memory; no plaintext
 * index, embeddings, network request or automatic model-generated memory write exists.
 */
class EncryptedMemoryVaultStore(
    context: Context,
    databaseName: String = DEFAULT_DATABASE_NAME,
    private val keyAliasPrefix: String = DEFAULT_KEY_ALIAS_PREFIX,
) : Closeable {
    private val lock = Any()
    private val helper = MemoryDatabaseHelper(context.applicationContext, databaseName)
    private val undoExpiryHandler = Handler(Looper.getMainLooper())
    private var pendingUndo: List<MemoryRecord>? = null
    private var pendingUndoUntilElapsedMs: Long = 0L
    private var pendingUndoExpiryCallback: Runnable? = null

    val canUndoForget: Boolean
        get() = synchronized(lock) {
            if (pendingUndo != null && SystemClock.elapsedRealtime() >= pendingUndoUntilElapsedMs) {
                clearUndo()
            }
            pendingUndo != null
        }

    fun listActive(): List<MemoryRecord> = synchronized(lock) {
        readAll(helper.readableDatabase).filter {
            it.state == MemoryRecordState.ACTIVE &&
                it.verification == MemoryVerification.USER_CONFIRMED
        }.sortedWith(compareByDescending<MemoryRecord> { it.updatedAtEpochMs }.thenBy { it.id })
    }

    fun search(query: String, limit: Int = MemoryVaultPolicy.MAX_CONTEXT_RECORDS): List<MemoryRecord> =
        MemoryVaultPolicy.search(listActive(), query, limit)

    fun modelContext(query: String): String =
        MemoryVaultPolicy.formatForModel(search(query, MemoryVaultPolicy.MAX_CONTEXT_RECORDS))

    fun save(
        draft: MemoryDraft,
        explicitlyConfirmed: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): MemoryRecord = synchronized(lock) {
        MemoryVaultPolicy.validateDraft(draft, explicitlyConfirmed)?.let { fail(it) }
        val db = helper.writableDatabase
        val current = readAll(db)
        if (current.size >= MemoryVaultPolicy.MAX_RECORDS) fail("MEMORY_CAPACITY_EXCEEDED")
        val normalized = MemoryVaultPolicy.normalizeDraft(draft)
        val record = MemoryRecord(
            id = java.util.UUID.randomUUID().toString(),
            title = normalized.title,
            content = normalized.content,
            category = normalized.category,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
            confidence = normalized.confidence,
            verification = MemoryVerification.USER_CONFIRMED,
            origin = MemoryOrigin.USER_STATED,
            source = normalized.source?.copy(attachedAtEpochMs = nowEpochMs),
        )
        db.beginTransaction()
        try {
            insertRecord(db, record)
            db.setTransactionSuccessful()
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_SAVE_FAILED", failure)
        } finally {
            db.endTransaction()
        }
        record
    }

    /** Editing creates a new active version and preserves the old version as superseded. */
    fun replace(
        id: String,
        draft: MemoryDraft,
        explicitlyConfirmed: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): MemoryRecord = synchronized(lock) {
        MemoryVaultPolicy.validateDraft(draft, explicitlyConfirmed)?.let { fail(it) }
        val db = helper.writableDatabase
        val all = readAll(db)
        val previous = all.singleOrNull { it.id == id } ?: fail("MEMORY_NOT_FOUND")
        if (previous.state != MemoryRecordState.ACTIVE) fail("MEMORY_NOT_ACTIVE")
        if (all.size >= MemoryVaultPolicy.MAX_RECORDS) fail("MEMORY_CAPACITY_EXCEEDED")
        val normalized = MemoryVaultPolicy.normalizeDraft(
            if (draft.source == null) draft.copy(source = previous.source) else draft,
        )
        val record = MemoryRecord(
            id = java.util.UUID.randomUUID().toString(),
            title = normalized.title,
            content = normalized.content,
            category = normalized.category,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
            confidence = normalized.confidence,
            verification = MemoryVerification.USER_CONFIRMED,
            origin = MemoryOrigin.USER_EDITED,
            supersedesId = previous.id,
            source = normalized.source?.copy(attachedAtEpochMs = nowEpochMs),
        )
        db.beginTransaction()
        try {
            updateRecord(db, previous.copy(
                state = MemoryRecordState.SUPERSEDED,
                supersededBy = record.id,
                updatedAtEpochMs = nowEpochMs,
            ))
            insertRecord(db, record)
            db.setTransactionSuccessful()
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_REPLACE_FAILED", failure)
        } finally {
            db.endTransaction()
        }
        record
    }

    fun archive(id: String, nowEpochMs: Long = System.currentTimeMillis()) = synchronized(lock) {
        val db = helper.writableDatabase
        val record = readAll(db).singleOrNull { it.id == id } ?: fail("MEMORY_NOT_FOUND")
        if (record.state != MemoryRecordState.ACTIVE) fail("MEMORY_NOT_ACTIVE")
        updateRecord(db, record.copy(state = MemoryRecordState.ARCHIVED, updatedAtEpochMs = nowEpochMs))
    }

    /**
     * Forget removes the complete edit/supersession chain in one SQLite transaction.
     * The only undo copy is process-local and expires after ten minutes; deleted text
     * is never retained in the database or written to logs.
     */
    fun forget(id: String): Boolean = synchronized(lock) {
        val db = helper.writableDatabase
        val all = readAll(db)
        if (all.none { it.id == id }) return false
        val chainIds = linkedHistoryIds(id, all)
        val removed = all.filter { it.id in chainIds }
        if (removed.isEmpty()) return false
        db.beginTransaction()
        try {
            chainIds.forEach { recordId ->
                db.delete(TABLE_RECORDS, "id = ?", arrayOf(recordId))
            }
            db.setTransactionSuccessful()
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_FORGET_FAILED", failure)
        } finally {
            db.endTransaction()
        }
        pendingUndo = removed
        pendingUndoUntilElapsedMs = SystemClock.elapsedRealtime() + UNDO_WINDOW_MS
        scheduleUndoExpiry(pendingUndoUntilElapsedMs)
        val keyDeletionFailures = removed.mapNotNull { record ->
            runCatching { deleteRecordKey(record.id) }.exceptionOrNull()
        }
        if (keyDeletionFailures.isNotEmpty()) {
            throw MemoryVaultException("MEMORY_KEY_DELETE_FAILED", keyDeletionFailures.first())
        }
        true
    }

    /** Undo is single-use, in-process only, and never restores after its deadline. */
    fun undoForget(): Boolean = synchronized(lock) {
        val records = pendingUndo ?: return false
        if (SystemClock.elapsedRealtime() >= pendingUndoUntilElapsedMs) {
            clearUndo()
            return false
        }
        val db = helper.writableDatabase
        val currentIds = readAll(db).mapTo(mutableSetOf()) { it.id }
        if (records.any { it.id in currentIds }) fail("MEMORY_UNDO_CONFLICT")
        if (currentIds.size + records.size > MemoryVaultPolicy.MAX_RECORDS) fail("MEMORY_CAPACITY_EXCEEDED")
        db.beginTransaction()
        try {
            records.forEach { insertRecord(db, it) }
            db.setTransactionSuccessful()
        } catch (failure: Exception) {
            records.forEach { record -> runCatching { deleteRecordKey(record.id) } }
            throw MemoryVaultException("MEMORY_UNDO_FAILED", failure)
        } finally {
            db.endTransaction()
        }
        clearUndo()
        true
    }

    /** Permanently removes every encrypted record and the per-install encryption key. */
    fun forgetEverything() = synchronized(lock) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_RECORDS, null, null)
            db.setTransactionSuccessful()
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_CLEAR_FAILED", failure)
        } finally {
            db.endTransaction()
        }
        clearUndo()
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val aliases = keyStore.aliases()
            val failures = mutableListOf<Throwable>()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                if (alias.startsWith(keyAliasPrefix)) {
                    runCatching { keyStore.deleteEntry(alias) }.onFailure(failures::add)
                }
            }
            if (failures.isNotEmpty()) {
                throw MemoryVaultException("MEMORY_KEY_DELETE_FAILED", failures.first())
            }
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_KEY_DELETE_FAILED", failure)
        }
    }

    override fun close() {
        synchronized(lock) {
            helper.close()
            clearUndo()
        }
    }

    private fun scheduleUndoExpiry(deadlineElapsedMs: Long) {
        pendingUndoExpiryCallback?.let(undoExpiryHandler::removeCallbacks)
        val callback = Runnable {
            synchronized(lock) {
                if (pendingUndoUntilElapsedMs == deadlineElapsedMs &&
                    SystemClock.elapsedRealtime() >= deadlineElapsedMs
                ) {
                    clearUndo()
                }
            }
        }
        pendingUndoExpiryCallback = callback
        undoExpiryHandler.postDelayed(
            callback,
            (deadlineElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L),
        )
    }

    private fun clearUndo() {
        pendingUndoExpiryCallback?.let(undoExpiryHandler::removeCallbacks)
        pendingUndoExpiryCallback = null
        pendingUndo = null
        pendingUndoUntilElapsedMs = 0L
    }

    private fun linkedHistoryIds(startId: String, records: List<MemoryRecord>): Set<String> {
        val ids = mutableSetOf(startId)
        var changed: Boolean
        do {
            changed = false
            records.forEach { record ->
                if (record.id in ids ||
                    record.supersedesId?.let { it in ids } == true ||
                    record.supersededBy?.let { it in ids } == true
                ) {
                    if (ids.add(record.id)) changed = true
                    record.supersedesId?.let { if (ids.add(it)) changed = true }
                    record.supersededBy?.let { if (ids.add(it)) changed = true }
                }
            }
        } while (changed)
        return ids
    }

    private fun readAll(db: SQLiteDatabase): List<MemoryRecord> {
        val result = ArrayList<MemoryRecord>()
        try {
            db.query(TABLE_RECORDS, arrayOf(COLUMN_ID, COLUMN_PAYLOAD), null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: fail("MEMORY_ROW_INVALID")
                    val payload = cursor.getBlob(1) ?: fail("MEMORY_ROW_INVALID")
                    val clearText = decrypt(payload, id)
                    val record = try {
                        decodeRecord(clearText)
                    } finally {
                        clearText.fill(0)
                    }
                    if (record.id != id) fail("MEMORY_ROW_ID_MISMATCH")
                    result += record
                }
            }
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_READ_FAILED", failure)
        }
        return result
    }

    private fun insertRecord(db: SQLiteDatabase, record: MemoryRecord) {
        val values = ContentValues().apply {
            put(COLUMN_ID, record.id)
            put(COLUMN_CREATED_AT, record.createdAtEpochMs)
            put(COLUMN_PAYLOAD, encrypt(encodeRecord(record), record.id))
        }
        try {
            db.insertOrThrow(TABLE_RECORDS, null, values)
        } catch (failure: MemoryVaultException) {
            runCatching { deleteRecordKey(record.id) }
            throw failure
        } catch (failure: Exception) {
            runCatching { deleteRecordKey(record.id) }
            throw MemoryVaultException("MEMORY_INSERT_FAILED", failure)
        }
    }

    private fun updateRecord(db: SQLiteDatabase, record: MemoryRecord) {
        val values = ContentValues().apply {
            put(COLUMN_CREATED_AT, record.createdAtEpochMs)
            put(COLUMN_PAYLOAD, encrypt(encodeRecord(record), record.id))
        }
        val updated = db.update(TABLE_RECORDS, values, "id = ?", arrayOf(record.id))
        if (updated != 1) fail("MEMORY_UPDATE_NOT_FOUND")
    }

    private fun encodeRecord(record: MemoryRecord): ByteArray {
        val source = record.source?.let {
            JSONObject()
                .put("title", it.title)
                .put("url", it.url)
                .put("publishedAtEpochMs", it.publishedAtEpochMs)
                .put("attachedAtEpochMs", it.attachedAtEpochMs)
                .put("userReviewed", it.userReviewed)
        }
        val json = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("id", record.id)
            .put("title", record.title)
            .put("content", record.content)
            .put("category", record.category)
            .put("createdAtEpochMs", record.createdAtEpochMs)
            .put("updatedAtEpochMs", record.updatedAtEpochMs)
            .put("confidence", record.confidence.name)
            .put("verification", record.verification.name)
            .put("origin", record.origin.name)
            .put("state", record.state.name)
            .put("supersedesId", record.supersedesId)
            .put("supersededBy", record.supersededBy)
            .put("source", source)
            .toString()
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > MAX_ENCRYPTED_CLEAR_BYTES) {
            bytes.fill(0)
            fail("MEMORY_RECORD_TOO_LARGE")
        }
        return bytes
    }

    private fun decodeRecord(bytes: ByteArray): MemoryRecord {
        if (bytes.size !in 1..MAX_ENCRYPTED_CLEAR_BYTES) fail("MEMORY_PAYLOAD_INVALID")
        try {
            val json = JSONObject(String(bytes, StandardCharsets.UTF_8))
            if (json.getInt("schemaVersion") != SCHEMA_VERSION) fail("MEMORY_SCHEMA_UNSUPPORTED")
            val sourceJson = json.optJSONObject("source")
            val source = sourceJson?.let {
                MemorySource(
                    title = it.getString("title"),
                    url = it.optString("url").takeIf { value -> value.isNotBlank() && value != "null" },
                    publishedAtEpochMs = if (it.isNull("publishedAtEpochMs")) null else it.getLong("publishedAtEpochMs"),
                    attachedAtEpochMs = if (it.isNull("attachedAtEpochMs")) null else it.getLong("attachedAtEpochMs"),
                    userReviewed = it.optBoolean("userReviewed", false),
                )
            }
            val record = MemoryRecord(
                id = json.getString("id"),
                title = json.getString("title"),
                content = json.getString("content"),
                category = json.getString("category"),
                createdAtEpochMs = json.getLong("createdAtEpochMs"),
                updatedAtEpochMs = json.getLong("updatedAtEpochMs"),
                confidence = MemoryConfidence.valueOf(json.getString("confidence")),
                verification = MemoryVerification.valueOf(json.getString("verification")),
                origin = MemoryOrigin.valueOf(json.getString("origin")),
                state = MemoryRecordState.valueOf(json.getString("state")),
                supersedesId = json.optString("supersedesId").takeIf { it.isNotBlank() && it != "null" },
                supersededBy = json.optString("supersededBy").takeIf { it.isNotBlank() && it != "null" },
                source = source,
            )
            if (MemoryVaultPolicy.validateDraft(
                    MemoryDraft(record.title, record.content, record.category, record.confidence, record.source),
                    explicitlyConfirmed = record.verification == MemoryVerification.USER_CONFIRMED,
                ) != null
            ) fail("MEMORY_PAYLOAD_INVALID")
            return record
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_PAYLOAD_INVALID", failure)
        }
    }

    private fun encrypt(clearText: ByteArray, recordId: String): ByteArray {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(recordId))
            cipher.updateAAD(recordId.toByteArray(StandardCharsets.UTF_8))
            val iv = cipher.iv
            val encrypted = try {
                cipher.doFinal(clearText)
            } finally {
                clearText.fill(0)
            }
            if (iv.isEmpty() || iv.size > 255) fail("MEMORY_CIPHER_IV_INVALID")
            return byteArrayOf(ENVELOPE_VERSION.toByte(), iv.size.toByte()) + iv + encrypted
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_ENCRYPTION_FAILED", failure)
        }
    }

    private fun decrypt(envelope: ByteArray, recordId: String): ByteArray {
        if (envelope.size < MIN_ENVELOPE_BYTES ||
            envelope[0].toInt() != ENVELOPE_VERSION
        ) fail("MEMORY_CIPHERTEXT_INVALID")
        val ivLength = envelope[1].toInt() and 0xff
        if (ivLength != GCM_IV_BYTES || envelope.size <= 2 + ivLength + GCM_TAG_BYTES) {
            fail("MEMORY_CIPHERTEXT_INVALID")
        }
        try {
            val iv = envelope.copyOfRange(2, 2 + ivLength)
            val ciphertext = envelope.copyOfRange(2 + ivLength, envelope.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getExistingKey(recordId), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(recordId.toByteArray(StandardCharsets.UTF_8))
            return cipher.doFinal(ciphertext)
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_AUTHENTICATION_FAILED", failure)
        }
    }

    private fun getExistingKey(recordId: String): SecretKey {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val key = keyStore.getKey(keyAliasFor(recordId), null) as? SecretKey
            return key ?: fail("MEMORY_KEY_MISSING")
        } catch (failure: MemoryVaultException) {
            throw failure
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_KEY_UNAVAILABLE", failure)
        }
    }

    private fun getOrCreateKey(recordId: String): SecretKey {
        val alias = keyAliasFor(recordId)
        val existing = runCatching { getExistingKey(recordId) }.getOrNull()
        if (existing != null) return existing
        try {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            return generator.generateKey()
        } catch (failure: Exception) {
            throw MemoryVaultException("MEMORY_KEY_CREATE_FAILED", failure)
        }
    }

    private fun deleteRecordKey(recordId: String) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val alias = keyAliasFor(recordId)
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }

    private fun keyAliasFor(recordId: String): String {
        if (!recordId.matches(Regex("^[0-9a-fA-F-]{36}$"))) fail("MEMORY_RECORD_ID_INVALID")
        return keyAliasPrefix + recordId
    }

    private fun fail(code: String): Nothing = throw MemoryVaultException(code)

    private class MemoryDatabaseHelper(
        context: Context,
        databaseName: String,
    ) : SQLiteOpenHelper(context, databaseName, null, DATABASE_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE_RECORDS (" +
                    "$COLUMN_ID TEXT PRIMARY KEY NOT NULL, " +
                    "$COLUMN_CREATED_AT INTEGER NOT NULL, " +
                    "$COLUMN_PAYLOAD BLOB NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX memory_records_created_idx ON $TABLE_RECORDS ($COLUMN_CREATED_AT DESC)",
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            throw IllegalStateException("MEMORY_DATABASE_MIGRATION_REQUIRED")
        }
    }

    companion object {
        const val UNDO_WINDOW_MS = 10 * 60_000L
        const val DEFAULT_DATABASE_NAME = "nexus-memory-vault-v1.db"
        const val DEFAULT_KEY_ALIAS_PREFIX = "nexus.skydive.memory.record.v1."
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TABLE_RECORDS = "memory_records"
        private const val COLUMN_ID = "id"
        private const val COLUMN_CREATED_AT = "created_at"
        private const val COLUMN_PAYLOAD = "payload"
        private const val DATABASE_VERSION = 1
        private const val SCHEMA_VERSION = 1
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENVELOPE_VERSION = 1
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val MIN_ENVELOPE_BYTES = 2 + GCM_IV_BYTES + GCM_TAG_BYTES + 1
        private const val MAX_ENCRYPTED_CLEAR_BYTES = 16 * 1024
    }
}
