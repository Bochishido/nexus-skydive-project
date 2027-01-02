package com.bochishido.nexus.skydive.agent

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

enum class AgentActionJournalStatus(val label: String, val terminal: Boolean) {
    PROPOSED("Approval requested", false),
    EXPIRED("Approval expired", true),
    DENIED("Rejected by user", true),
    APPROVED("Approved by user", false),
    ACTION_STARTED("Action dispatch started", false),
    ACTION_QUEUED_FOR_TARGET("Approved · waiting for target app", false),
    COMPLETED("Completed · result explicitly confirmed", true),
    ACCEPTED_UNVERIFIED("Android accepted · resulting state not verified", false),
    ACCEPTED_PENDING_OBSERVATION("Request accepted · observation pending", false),
    FAILED("Not completed", true),
    CANCELLED_AFTER_RESTART("Cancelled after process restart", true),
    OUTCOME_UNKNOWN("Outcome unknown · verify manually", true),
}

data class AgentActionJournalEntry(
    val actionId: String,
    val toolName: String,
    val packageName: String?,
    val status: AgentActionJournalStatus,
    val timestampEpochMs: Long,
) {
    val summary: String
        get() = buildString {
            append(status.label)
            append(" · ").append(toolName)
            if (!packageName.isNullOrBlank()) append(" · ").append(packageName)
            if (status == AgentActionJournalStatus.OUTCOME_UNKNOWN) {
                append(" · never replayed")
            }
        }
}

/**
 * Bounded, app-private, atomic journal for approval and device-action outcomes.
 * It stores no prompts, screen text, reasons, credentials, media, or model output.
 */
class AgentActionJournal(private val file: File) {
    @Synchronized
    fun append(
        actionId: String,
        toolName: String,
        packageName: String?,
        status: AgentActionJournalStatus,
        timestampEpochMs: Long,
    ): List<AgentActionJournalEntry> {
        validateActionId(actionId)
        validateToolName(toolName)
        val safePackage = packageName?.takeIf { it.isNotBlank() }?.also {
            require(PACKAGE_PATTERN.matches(it)) { "Invalid package identifier." }
        }

        val entries = readEntries()
        val existing = entries.lastOrNull { it.actionId == actionId }
        require(existing == null || !existing.status.terminal) {
            "A terminal action record cannot be changed."
        }
        require(existing == null || existing.toolName == toolName) {
            "An action ID cannot be reused for another tool."
        }
        require(existing == null || existing.packageName == safePackage) {
            "An action ID cannot be rebound to another package."
        }
        require(isAllowedTransition(existing?.status, status)) {
            "Invalid action-journal state transition."
        }

        val updated = (entries + AgentActionJournalEntry(
            actionId = actionId,
            toolName = toolName,
            packageName = safePackage,
            status = status,
            timestampEpochMs = timestampEpochMs.coerceAtLeast(0L),
        )).takeLast(MAX_ENTRIES)
        writeEntries(updated)
        return updated
    }

    /**
     * A retained approval can survive Activity recreation. Every other
     * nonterminal request is reconciled; dispatch-started outcomes are unknown,
     * never replayed.
     */
    @Synchronized
    fun recoverInterrupted(
        nowEpochMs: Long,
        preservedApprovalId: String? = null,
    ): List<AgentActionJournalEntry> {
        val entries = readEntries()
        val latestByAction = LinkedHashMap<String, AgentActionJournalEntry>()
        entries.forEach { latestByAction[it.actionId] = it }
        var updated = entries

        latestByAction.values.forEach { latest ->
            if (latest.actionId == preservedApprovalId || latest.status.terminal) return@forEach
            val recoveredStatus = when (latest.status) {
                AgentActionJournalStatus.ACTION_STARTED -> AgentActionJournalStatus.OUTCOME_UNKNOWN
                AgentActionJournalStatus.PROPOSED,
                AgentActionJournalStatus.APPROVED,
                AgentActionJournalStatus.ACCEPTED_PENDING_OBSERVATION -> AgentActionJournalStatus.CANCELLED_AFTER_RESTART
                AgentActionJournalStatus.ACTION_QUEUED_FOR_TARGET -> AgentActionJournalStatus.OUTCOME_UNKNOWN
                AgentActionJournalStatus.ACCEPTED_UNVERIFIED -> AgentActionJournalStatus.OUTCOME_UNKNOWN
                else -> return@forEach
            }
            updated = (updated + latest.copy(
                status = recoveredStatus,
                timestampEpochMs = nowEpochMs.coerceAtLeast(0L),
            )).takeLast(MAX_ENTRIES)
        }
        if (updated != entries) writeEntries(updated)
        return updated
    }

    @Synchronized
    fun recent(): List<AgentActionJournalEntry> = readEntries()

    private fun readEntries(): List<AgentActionJournalEntry> {
        if (!file.exists()) return emptyList()
        require(file.isFile && file.length() in 1..MAX_FILE_BYTES.toLong()) {
            "Action journal file is invalid or exceeds its size limit."
        }
        val root = JSONObject(file.readText(Charsets.UTF_8))
        require(root.optInt("schemaVersion", -1) == SCHEMA_VERSION) {
            "Unsupported action journal schema."
        }
        val array = root.optJSONArray("entries")
            ?: throw IllegalStateException("Action journal entries are missing.")
        require(array.length() <= MAX_ENTRIES) { "Action journal entry limit exceeded." }

        return buildList(array.length()) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index)
                    ?: throw IllegalStateException("Invalid action journal entry.")
                val status = runCatching {
                    AgentActionJournalStatus.valueOf(item.getString("status"))
                }.getOrElse {
                    throw IllegalStateException("Unknown action journal status.", it)
                }
                val actionId = item.getString("actionId")
                validateActionId(actionId)
                val toolName = item.getString("toolName")
                validateToolName(toolName)
                val packageName = item.optString("packageName").takeIf { it.isNotBlank() }
                if (packageName != null) {
                    require(PACKAGE_PATTERN.matches(packageName)) {
                        "Invalid journal package identifier."
                    }
                }
                add(
                    AgentActionJournalEntry(
                        actionId = actionId,
                        toolName = toolName,
                        packageName = packageName,
                        status = status,
                        timestampEpochMs = item.getLong("timestampEpochMs").coerceAtLeast(0L),
                    )
                )
            }
        }
    }

    private fun writeEntries(entries: List<AgentActionJournalEntry>) {
        require(entries.size <= MAX_ENTRIES)
        val root = JSONObject().put("schemaVersion", SCHEMA_VERSION)
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("actionId", entry.actionId)
                    .put("toolName", entry.toolName)
                    .put("packageName", entry.packageName ?: "")
                    .put("status", entry.status.name)
                    .put("timestampEpochMs", entry.timestampEpochMs)
            )
        }
        root.put("entries", array)
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_FILE_BYTES) { "Action journal size limit exceeded." }

        val parent = file.absoluteFile.parentFile
            ?: throw IllegalStateException("Action journal has no parent directory.")
        check(parent.exists() || parent.mkdirs()) {
            "Unable to create action journal directory."
        }

        val temporary = File(parent, file.name + ".tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            try {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun isAllowedTransition(
        previous: AgentActionJournalStatus?,
        next: AgentActionJournalStatus,
    ): Boolean = when (previous) {
        null -> next == AgentActionJournalStatus.PROPOSED
        AgentActionJournalStatus.PROPOSED ->
            next == AgentActionJournalStatus.APPROVED ||
                next == AgentActionJournalStatus.DENIED ||
                next == AgentActionJournalStatus.EXPIRED ||
                next == AgentActionJournalStatus.CANCELLED_AFTER_RESTART
        AgentActionJournalStatus.APPROVED ->
            next == AgentActionJournalStatus.ACTION_STARTED ||
                next == AgentActionJournalStatus.CANCELLED_AFTER_RESTART
        AgentActionJournalStatus.ACTION_STARTED ->
            next == AgentActionJournalStatus.COMPLETED ||
                next == AgentActionJournalStatus.ACCEPTED_UNVERIFIED ||
                next == AgentActionJournalStatus.ACCEPTED_PENDING_OBSERVATION ||
                next == AgentActionJournalStatus.ACTION_QUEUED_FOR_TARGET ||
                next == AgentActionJournalStatus.FAILED ||
                next == AgentActionJournalStatus.OUTCOME_UNKNOWN
        AgentActionJournalStatus.ACCEPTED_UNVERIFIED ->
            next == AgentActionJournalStatus.OUTCOME_UNKNOWN
        AgentActionJournalStatus.ACCEPTED_PENDING_OBSERVATION ->
            next == AgentActionJournalStatus.CANCELLED_AFTER_RESTART
        AgentActionJournalStatus.ACTION_QUEUED_FOR_TARGET ->
            next == AgentActionJournalStatus.ACCEPTED_UNVERIFIED ||
                next == AgentActionJournalStatus.FAILED ||
                next == AgentActionJournalStatus.OUTCOME_UNKNOWN ||
                next == AgentActionJournalStatus.CANCELLED_AFTER_RESTART
        else -> false
    }

    private fun validateActionId(value: String) {
        UUID.fromString(value)
    }

    private fun validateToolName(value: String) {
        require(value.matches(Regex("[a-z_]{1,64}"))) { "Invalid tool name." }
    }

    companion object {
        const val MAX_ENTRIES = 100
        const val MAX_FILE_BYTES = 64 * 1024
        private const val SCHEMA_VERSION = 1
        private val PACKAGE_PATTERN =
            Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    }
}
