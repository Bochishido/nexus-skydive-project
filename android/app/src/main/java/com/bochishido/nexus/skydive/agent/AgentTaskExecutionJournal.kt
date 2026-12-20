package com.bochishido.nexus.skydive.agent

import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

enum class AgentTaskExecutionReceiptState {
    DISPATCH_STARTED,
    ACCEPTED_UNVERIFIED,
    FAILED_WITHOUT_SIDE_EFFECT,
    OUTCOME_UNKNOWN,
}

/**
 * Durable audit record for one native Android tool dispatch.
 *
 * This journal stores exact bounded adapter result text, not model output, screen
 * text, screenshots, credentials, microphone data or arbitrary app content.
 * A DISPATCH_STARTED record without a terminal adapter result is treated as
 * uncertain after a crash; it is never replayed.
 */
data class AgentTaskExecutionReceipt(
    val receiptId: String,
    val taskId: String,
    val stepId: String,
    val toolName: String,
    val targetIdentity: String,
    val checkpointRevision: Long,
    val processSessionId: String,
    val startedAtElapsedRealtimeMs: Long,
    val completedAtElapsedRealtimeMs: Long?,
    val state: AgentTaskExecutionReceiptState,
    val platformResult: String?,
)

class AgentTaskExecutionJournalException(val code: String) : IllegalStateException(code)

class AgentTaskExecutionJournal(
    private val file: File,
    private val processSessionId: String = AgentTaskProcessSession.id,
) {
    private val lock = LOCKS.computeIfAbsent(file.absoluteFile.toPath().normalize().toString()) { Any() }

    init {
        require(runCatching { UUID.fromString(processSessionId) }.isSuccess)
    }

    fun recordDispatchStarted(
        graph: AgentTaskGraph,
        step: AgentTaskStep,
        nowElapsedRealtimeMs: Long,
    ): AgentTaskExecutionReceipt = synchronized(lock) {
        validateContext(graph, step, nowElapsedRealtimeMs)
        val snapshot = readSnapshot()
        if (snapshot.any {
                it.taskId == graph.id && it.stepId == step.id &&
                    it.state == AgentTaskExecutionReceiptState.DISPATCH_STARTED
            }
        ) throw AgentTaskExecutionJournalException("DUPLICATE_DISPATCH_START")
        val receipt = AgentTaskExecutionReceipt(
            receiptId = UUID.randomUUID().toString(),
            taskId = graph.id,
            stepId = step.id,
            toolName = step.toolName,
            targetIdentity = step.targetIdentity,
            checkpointRevision = graph.checkpointRevision,
            processSessionId = processSessionId,
            startedAtElapsedRealtimeMs = nowElapsedRealtimeMs,
            completedAtElapsedRealtimeMs = null,
            state = AgentTaskExecutionReceiptState.DISPATCH_STARTED,
            platformResult = null,
        )
        writeSnapshot((snapshot + receipt).takeLast(MAX_RECEIPTS))
        receipt
    }

    fun recordOutcome(
        receiptId: String,
        state: AgentTaskExecutionReceiptState,
        platformResult: String?,
        nowElapsedRealtimeMs: Long,
    ): AgentTaskExecutionReceipt = synchronized(lock) {
        if (state == AgentTaskExecutionReceiptState.DISPATCH_STARTED) {
            throw AgentTaskExecutionJournalException("FINAL_RECEIPT_STATE_REQUIRED")
        }
        if (nowElapsedRealtimeMs < 0L) throw AgentTaskExecutionJournalException("RECEIPT_TIME_INVALID")
        if (platformResult.isNullOrBlank()) {
            throw AgentTaskExecutionJournalException("PLATFORM_RESULT_REQUIRED")
        }
        if (platformResult.length > MAX_RESULT_CHARS) {
            throw AgentTaskExecutionJournalException("PLATFORM_RESULT_TOO_LARGE")
        }
        val snapshot = readSnapshot()
        val index = snapshot.indexOfFirst { it.receiptId == receiptId }
        if (index < 0) throw AgentTaskExecutionJournalException("RECEIPT_NOT_FOUND")
        val existing = snapshot[index]
        if (existing.state != AgentTaskExecutionReceiptState.DISPATCH_STARTED) {
            throw AgentTaskExecutionJournalException("RECEIPT_ALREADY_FINAL")
        }
        if (nowElapsedRealtimeMs < existing.startedAtElapsedRealtimeMs) {
            throw AgentTaskExecutionJournalException("RECEIPT_TIME_REGRESSION")
        }
        val updated = existing.copy(
            completedAtElapsedRealtimeMs = nowElapsedRealtimeMs,
            state = state,
            platformResult = platformResult,
        )
        writeSnapshot(snapshot.toMutableList().also { it[index] = updated })
        updated
    }

    fun records(): List<AgentTaskExecutionReceipt> = synchronized(lock) {
        readSnapshot().toList()
    }

    private fun validateContext(graph: AgentTaskGraph, step: AgentTaskStep, now: Long) {
        if (now < 0L || graph.id.isBlank() || step.id.isBlank() ||
            graph.checkpointRevision < 1L || step.status != AgentTaskStepStatus.DISPATCHED ||
            graph.steps.none { it.id == step.id && it == step } ||
            step.toolName !in setOf("get_skydive_status", "open_installed_app") ||
            step.targetIdentity.isBlank() || step.targetIdentity.length > 240
        ) throw AgentTaskExecutionJournalException("RECEIPT_CONTEXT_INVALID")
    }

    private fun readSnapshot(): List<AgentTaskExecutionReceipt> {
        if (!file.exists()) return emptyList()
        try {
            if (!file.isFile || file.length() !in 1..MAX_FILE_BYTES.toLong()) {
                throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_FILE_INVALID")
            }
            val root = JSONObject(file.readText(Charsets.UTF_8))
            requireKeys(root, ROOT_KEYS, "EXECUTION_JOURNAL_SCHEMA_INVALID")
            if (root.getInt("schemaVersion") != SCHEMA_VERSION) {
                throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_VERSION_UNSUPPORTED")
            }
            val array = root.getJSONArray("records")
            if (array.length() > MAX_RECEIPTS) {
                throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_CAPACITY_EXCEEDED")
            }
            val records = buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    requireKeys(item, RECORD_KEYS, "EXECUTION_RECEIPT_SCHEMA_INVALID")
                    val state = runCatching {
                        AgentTaskExecutionReceiptState.valueOf(item.getString("state"))
                    }.getOrElse { throw AgentTaskExecutionJournalException("EXECUTION_RECEIPT_STATE_INVALID") }
                    val completed = if (item.isNull("completedAtElapsedRealtimeMs")) null
                        else item.getLong("completedAtElapsedRealtimeMs")
                    val result = if (item.isNull("platformResult")) null else item.getString("platformResult")
                    val record = AgentTaskExecutionReceipt(
                        receiptId = item.getString("receiptId").also {
                            if (runCatching { UUID.fromString(it) }.isFailure) {
                                throw AgentTaskExecutionJournalException("EXECUTION_RECEIPT_ID_INVALID")
                            }
                        },
                        taskId = item.getString("taskId"),
                        stepId = item.getString("stepId"),
                        toolName = item.getString("toolName"),
                        targetIdentity = item.getString("targetIdentity"),
                        checkpointRevision = item.getLong("checkpointRevision"),
                        processSessionId = item.getString("processSessionId").also {
                            if (runCatching { UUID.fromString(it) }.isFailure) {
                                throw AgentTaskExecutionJournalException("EXECUTION_RECEIPT_SESSION_INVALID")
                            }
                        },
                        startedAtElapsedRealtimeMs = item.getLong("startedAtElapsedRealtimeMs"),
                        completedAtElapsedRealtimeMs = completed,
                        state = state,
                        platformResult = result,
                    )
                    if (record.taskId.isBlank() || record.taskId.length > 64 ||
                        !record.stepId.matches(Regex("[a-z][a-z0-9-]{1,39}")) ||
                        record.toolName !in setOf("get_skydive_status", "open_installed_app") ||
                        record.targetIdentity.isBlank() || record.targetIdentity.length > 240 ||
                        record.checkpointRevision < 1L || record.startedAtElapsedRealtimeMs < 0L ||
                        (record.state == AgentTaskExecutionReceiptState.DISPATCH_STARTED &&
                            (record.completedAtElapsedRealtimeMs != null || record.platformResult != null)) ||
                        (record.state != AgentTaskExecutionReceiptState.DISPATCH_STARTED &&
                            (record.completedAtElapsedRealtimeMs == null ||
                                record.completedAtElapsedRealtimeMs < record.startedAtElapsedRealtimeMs)) ||
                        (record.platformResult != null && record.platformResult.length > MAX_RESULT_CHARS)
                    ) throw AgentTaskExecutionJournalException("EXECUTION_RECEIPT_INVALID")
                    add(record)
                }
            }
            if (records.map { it.receiptId }.toSet().size != records.size) {
                throw AgentTaskExecutionJournalException("DUPLICATE_RECEIPT_ID")
            }
            if (records.map { "${it.taskId}:${it.stepId}" }.toSet().size != records.size) {
                throw AgentTaskExecutionJournalException("DUPLICATE_TASK_STEP_RECEIPT")
            }
            return records
        } catch (error: AgentTaskExecutionJournalException) {
            throw error
        } catch (_: Exception) {
            throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_CORRUPT")
        }
    }

    private fun writeSnapshot(records: List<AgentTaskExecutionReceipt>) {
        if (records.size > MAX_RECEIPTS) {
            throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_CAPACITY_EXCEEDED")
        }
        val root = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("records", JSONArray().also { array ->
                records.forEach { record ->
                    array.put(
                        JSONObject()
                            .put("receiptId", record.receiptId)
                            .put("taskId", record.taskId)
                            .put("stepId", record.stepId)
                            .put("toolName", record.toolName)
                            .put("targetIdentity", record.targetIdentity)
                            .put("checkpointRevision", record.checkpointRevision)
                            .put("processSessionId", record.processSessionId)
                            .put("startedAtElapsedRealtimeMs", record.startedAtElapsedRealtimeMs)
                            .put("completedAtElapsedRealtimeMs", record.completedAtElapsedRealtimeMs ?: JSONObject.NULL)
                            .put("state", record.state.name)
                            .put("platformResult", record.platformResult ?: JSONObject.NULL),
                    )
                }
            })
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_FILE_BYTES) throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_SIZE_EXCEEDED")
        val parent = file.absoluteFile.parentFile
            ?: throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_PARENT_MISSING")
        if (!parent.exists() && !parent.mkdirs()) {
            throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_DIRECTORY_CREATE_FAILED")
        }
        val temporary = File(parent, file.name + ".tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            try {
                Files.move(
                    temporary.toPath(), file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (error: AtomicMoveNotSupportedException) {
                throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_ATOMIC_REPLACE_UNSUPPORTED")
            }
        } catch (error: AgentTaskExecutionJournalException) {
            throw error
        } catch (_: Exception) {
            throw AgentTaskExecutionJournalException("EXECUTION_JOURNAL_WRITE_FAILED")
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun requireKeys(value: JSONObject, expected: Set<String>, code: String) {
        if (value.keys().asSequence().toSet() != expected) {
            throw AgentTaskExecutionJournalException(code)
        }
    }

    companion object {
        const val MAX_RECEIPTS = 32
        const val MAX_RESULT_CHARS = 2_048
        const val MAX_FILE_BYTES = 96 * 1024
        private const val SCHEMA_VERSION = 1
        private val ROOT_KEYS = setOf("schemaVersion", "records")
        private val RECORD_KEYS = setOf(
            "receiptId", "taskId", "stepId", "toolName", "targetIdentity",
            "checkpointRevision", "processSessionId", "startedAtElapsedRealtimeMs",
            "completedAtElapsedRealtimeMs", "state", "platformResult",
        )
        private val LOCKS = ConcurrentHashMap<String, Any>()
    }
}
