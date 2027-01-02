package com.bochishido.nexus.skydive.memory

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import java.util.UUID

/**
 * App-private persistent memory. It uses Android's bundled SQLite support and
 * adds no runtime dependency or network route. Call from Dispatchers.IO.
 *
 * Forget is a real database delete. The optional ten-minute undo copy exists
 * only in this store instance's memory and is lost on process death.
 */
class NexusMemoryStore(
    context: Context,
    databaseName: String = DEFAULT_DATABASE_NAME,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
) : AutoCloseable {
    private val lock = Any()
    private val helper = MemoryDatabaseHelper(context.applicationContext, databaseName)
    private data class PendingUndo(val record: MemoryRecord, val createdAtElapsedMs: Long)
    private val pendingUndo = mutableMapOf<String, PendingUndo>()

    fun save(draft: MemoryDraft): MemoryRecord = synchronized(lock) {
        validate(draft)
        val db = helper.writableDatabase
        val count = db.rawQuery("SELECT COUNT(*) FROM memories", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        if (count >= MemoryPolicy.MAX_RECORDS) throw MemoryStoreException("MEMORY_CAPACITY_REACHED")
        val now = wallClockMs()
        val sources = if (draft.sources.isEmpty()) {
            listOf(MemorySource(MemorySourceType.USER_ENTRY, "Manually saved by user", observedAtEpochMillis = now))
        } else draft.sources
        val record = MemoryRecord(
            id = UUID.randomUUID().toString(),
            title = draft.title.trim(),
            content = draft.content.trim(),
            kind = draft.kind,
            origin = draft.origin,
            confidence = draft.confidence,
            verification = draft.verification,
            status = MemoryStatus.ACTIVE,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now,
            lastAccessedAtEpochMillis = null,
            accessCount = 0,
            sources = sources,
        )
        db.beginTransaction()
        try {
            insertRecord(db, record)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        record
    }

    fun get(memoryId: String): MemoryRecord? = synchronized(lock) {
        getLocked(helper.readableDatabase, memoryId)
    }

    fun listRecent(limit: Int = 50, includeArchived: Boolean = false): List<MemoryRecord> = synchronized(lock) {
        require(limit in 1..MemoryPolicy.MAX_RECORDS)
        val db = helper.readableDatabase
        val sql = if (includeArchived) {
            "SELECT * FROM memories ORDER BY updated_at DESC LIMIT ?"
        } else {
            "SELECT * FROM memories WHERE status = ? ORDER BY updated_at DESC LIMIT ?"
        }
        val args = if (includeArchived) arrayOf(limit.toString()) else arrayOf(MemoryStatus.ACTIVE.name, limit.toString())
        db.rawQuery(sql, args).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(readRecord(db, cursor))
            }
        }
    }

    /** User-facing search can include unreviewed entries; model recall never can. */
    fun search(query: String, limit: Int = 20, includeUnreviewed: Boolean = true): List<MemoryRecord> = synchronized(lock) {
        require(limit in 1..MemoryPolicy.MAX_RECORDS)
        val candidates = listRecent(limit = MemoryPolicy.MAX_RECORDS)
            .filter { includeUnreviewed || MemoryPolicy.isRecallEligible(it) }
        val tokens = MemoryPolicy.queryTokens(query)
        if (tokens.isEmpty()) return@synchronized candidates.take(limit)
        candidates.map { it to MemoryPolicy.searchScore(it, query) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<MemoryRecord, Int>> { it.second }
                .thenByDescending { it.first.updatedAtEpochMillis })
            .take(limit)
            .map { it.first }
    }

    fun recallForPrompt(query: String): List<MemoryRecord> = synchronized(lock) {
        val candidates = listRecent(MemoryPolicy.MAX_RECORDS)
            .filter(MemoryPolicy::isRecallEligible)
        val tokens = MemoryPolicy.queryTokens(query)
        val ranked = if (tokens.isEmpty()) {
            candidates.sortedByDescending { it.updatedAtEpochMillis }
        } else {
            candidates.map { it to MemoryPolicy.searchScore(it, query) }
                .filter { it.second > 0 }
                .sortedWith(compareByDescending<Pair<MemoryRecord, Int>> { it.second }
                    .thenByDescending { it.first.updatedAtEpochMillis })
                .map { it.first }
        }
        ranked.take(MemoryPolicy.MAX_RECALL_RECORDS)
    }

    fun update(memoryId: String, draft: MemoryDraft): MemoryRecord = synchronized(lock) {
        validate(draft)
        val db = helper.writableDatabase
        val existing = getLocked(db, memoryId) ?: throw MemoryStoreException("MEMORY_NOT_FOUND")
        if (draft.sources.size >= MemoryPolicy.MAX_SOURCES) {
            throw MemoryStoreException("MEMORY_SOURCE_LIMIT")
        }
        val now = wallClockMs()
        val editedSource = MemorySource(
            type = MemorySourceType.USER_EDIT,
            label = "Edited by user",
            observedAtEpochMillis = now,
        )
        val record = existing.copy(
            title = draft.title.trim(),
            content = draft.content.trim(),
            kind = draft.kind,
            origin = MemoryOrigin.USER_EDITED,
            confidence = draft.confidence,
            verification = MemoryVerification.USER_STATED,
            status = MemoryStatus.ACTIVE,
            updatedAtEpochMillis = now,
            sources = draft.sources + editedSource,
        )
        db.beginTransaction()
        try {
            replaceRecord(db, record)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        record
    }

    fun setArchived(memoryId: String, archived: Boolean, explicitlyApproved: Boolean): Boolean = synchronized(lock) {
        requireApproval(explicitlyApproved)
        val status = if (archived) MemoryStatus.ARCHIVED else MemoryStatus.ACTIVE
        val values = ContentValues().apply {
            put("status", status.name)
            put("updated_at", wallClockMs())
        }
        helper.writableDatabase.update(
            "memories",
            values,
            "id = ?",
            arrayOf(memoryId),
        ) == 1
    }

    fun forget(memoryId: String, explicitlyApproved: Boolean): MemoryForgetReceipt? = synchronized(lock) {
        requireApproval(explicitlyApproved)
        val db = helper.writableDatabase
        val record = getLocked(db, memoryId) ?: return@synchronized null
        val token = UUID.randomUUID().toString()
        db.beginTransaction()
        try {
            db.delete("memories", "id = ?", arrayOf(memoryId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        val now = elapsedRealtimeMs()
        pendingUndo.entries.removeAll {
            now - it.value.createdAtElapsedMs > MemoryPolicy.FORGET_UNDO_WINDOW_MS
        }
        pendingUndo[token] = PendingUndo(record, now)
        MemoryForgetReceipt(
            token = token,
            memoryId = memoryId,
            expiresAtElapsedRealtimeMs = now + MemoryPolicy.FORGET_UNDO_WINDOW_MS,
        )
    }

    fun undoForget(token: String, explicitlyApproved: Boolean): MemoryRecord? = synchronized(lock) {
        requireApproval(explicitlyApproved)
        val pending = pendingUndo[token] ?: return@synchronized null
        val now = elapsedRealtimeMs()
        if (now < pending.createdAtElapsedMs ||
            now - pending.createdAtElapsedMs > MemoryPolicy.FORGET_UNDO_WINDOW_MS
        ) {
            pendingUndo.remove(token)
            return@synchronized null
        }
        val db = helper.writableDatabase
        if (getLocked(db, pending.record.id) != null) {
            pendingUndo.remove(token)
            return@synchronized null
        }
        db.beginTransaction()
        try {
            insertRecord(db, pending.record)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        pendingUndo.remove(token)
        pending.record
    }

    fun recordAccess(memoryIds: Collection<String>) = synchronized(lock) {
        if (memoryIds.isEmpty()) return@synchronized
        val now = wallClockMs()
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            memoryIds.distinct().take(MemoryPolicy.MAX_RECALL_RECORDS).forEach { id ->
                db.execSQL(
                    "UPDATE memories SET last_accessed_at = ?, access_count = access_count + 1 WHERE id = ? AND status = ?",
                    arrayOf<Any?>(now, id, MemoryStatus.ACTIVE.name),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun recallContext(query: String): String {
        val records = recallForPrompt(query)
        recordAccess(records.map { it.id })
        return MemoryPolicy.buildRecallContext(records)
    }

    override fun close() = synchronized(lock) {
        pendingUndo.clear()
        helper.close()
    }

    private fun validate(draft: MemoryDraft) {
        MemoryPolicy.validateDraft(draft)?.let { throw MemoryStoreException(it) }
    }

    private fun requireApproval(approved: Boolean) {
        if (!approved) throw MemoryStoreException("MEMORY_REVIEW_REQUIRED")
    }

    private fun getLocked(db: SQLiteDatabase, memoryId: String): MemoryRecord? =
        db.query("memories", null, "id = ?", arrayOf(memoryId), null, null, null, "1").use { cursor ->
            if (cursor.moveToFirst()) readRecord(db, cursor) else null
        }

    private fun insertRecord(db: SQLiteDatabase, record: MemoryRecord) {
        db.insertOrThrow("memories", null, recordValues(record))
        insertSources(db, record)
    }

    private fun replaceRecord(db: SQLiteDatabase, record: MemoryRecord) {
        val changed = db.update("memories", recordValues(record), "id = ?", arrayOf(record.id))
        if (changed != 1) throw MemoryStoreException("MEMORY_NOT_FOUND")
        db.delete("memory_sources", "memory_id = ?", arrayOf(record.id))
        insertSources(db, record)
    }

    private fun recordValues(record: MemoryRecord): ContentValues = ContentValues().apply {
        put("id", record.id)
        put("title", record.title)
        put("content", record.content)
        put("kind", record.kind.name)
        put("origin", record.origin.name)
        put("confidence", record.confidence.name)
        put("verification", record.verification.name)
        put("status", record.status.name)
        put("created_at", record.createdAtEpochMillis)
        put("updated_at", record.updatedAtEpochMillis)
        if (record.lastAccessedAtEpochMillis == null) putNull("last_accessed_at")
        else put("last_accessed_at", record.lastAccessedAtEpochMillis)
        put("access_count", record.accessCount)
    }

    private fun insertSources(db: SQLiteDatabase, record: MemoryRecord) {
        record.sources.forEach { source ->
            val values = ContentValues().apply {
                put("memory_id", record.id)
                put("source_type", source.type.name)
                put("label", source.label)
                if (source.reference == null) putNull("reference") else put("reference", source.reference)
                if (source.observedAtEpochMillis == null) putNull("observed_at") else put("observed_at", source.observedAtEpochMillis)
                if (source.contentSha256 == null) putNull("content_sha256") else put("content_sha256", source.contentSha256)
            }
            db.insertOrThrow("memory_sources", null, values)
        }
    }

    private fun readRecord(db: SQLiteDatabase, cursor: Cursor): MemoryRecord {
        val id = cursor.getString(cursor.getColumnIndexOrThrow("id"))
        val sources = db.query(
            "memory_sources",
            null,
            "memory_id = ?",
            arrayOf(id),
            null,
            null,
            "id ASC",
        ).use { sourceCursor ->
            buildList {
                while (sourceCursor.moveToNext()) {
                    add(
                        MemorySource(
                            type = enumValue(sourceCursor.getString(sourceCursor.getColumnIndexOrThrow("source_type"))),
                            label = sourceCursor.getString(sourceCursor.getColumnIndexOrThrow("label")),
                            reference = sourceCursor.getStringOrNull("reference"),
                            observedAtEpochMillis = sourceCursor.getLongOrNull("observed_at"),
                            contentSha256 = sourceCursor.getStringOrNull("content_sha256"),
                        ),
                    )
                }
            }
        }
        return MemoryRecord(
            id = id,
            title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
            content = cursor.getString(cursor.getColumnIndexOrThrow("content")),
            kind = enumValue(cursor.getString(cursor.getColumnIndexOrThrow("kind"))),
            origin = enumValue(cursor.getString(cursor.getColumnIndexOrThrow("origin"))),
            confidence = enumValue(cursor.getString(cursor.getColumnIndexOrThrow("confidence"))),
            verification = enumValue(cursor.getString(cursor.getColumnIndexOrThrow("verification"))),
            status = enumValue(cursor.getString(cursor.getColumnIndexOrThrow("status"))),
            createdAtEpochMillis = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
            updatedAtEpochMillis = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at")),
            lastAccessedAtEpochMillis = cursor.getLongOrNull("last_accessed_at"),
            accessCount = cursor.getInt(cursor.getColumnIndexOrThrow("access_count")),
            sources = sources,
        )
    }

    private inline fun <reified T : Enum<T>> enumValue(value: String): T =
        runCatching { enumValueOf<T>(value) }.getOrElse {
            throw MemoryStoreException("MEMORY_SCHEMA_VALUE_INVALID")
        }

    private fun Cursor.getStringOrNull(column: String): String? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getString(index)
    }

    private fun Cursor.getLongOrNull(column: String): Long? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getLong(index)
    }

    private class MemoryDatabaseHelper(
        context: Context,
        name: String,
    ) : SQLiteOpenHelper(context, name, null, DATABASE_VERSION) {
        override fun onConfigure(db: SQLiteDatabase) {
            super.onConfigure(db)
            db.setForeignKeyConstraintsEnabled(true)
        }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE memories (
                    id TEXT PRIMARY KEY NOT NULL,
                    title TEXT NOT NULL,
                    content TEXT NOT NULL,
                    kind TEXT NOT NULL,
                    origin TEXT NOT NULL,
                    confidence TEXT NOT NULL,
                    verification TEXT NOT NULL,
                    status TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    last_accessed_at INTEGER,
                    access_count INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_memories_status_updated ON memories(status, updated_at DESC)")
            db.execSQL(
                """
                CREATE TABLE memory_sources (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    memory_id TEXT NOT NULL REFERENCES memories(id) ON DELETE CASCADE,
                    source_type TEXT NOT NULL,
                    label TEXT NOT NULL,
                    reference TEXT,
                    observed_at INTEGER,
                    content_sha256 TEXT
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_memory_sources_memory_id ON memory_sources(memory_id)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // Future schema changes must use explicit, data-preserving migrations.
        }

        companion object {
            private const val DATABASE_VERSION = 1
        }
    }

    companion object {
        const val DEFAULT_DATABASE_NAME = "nexus_memory_v1.db"
    }
}
