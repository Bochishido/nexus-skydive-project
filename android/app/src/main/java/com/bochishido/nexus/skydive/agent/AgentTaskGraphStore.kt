package com.bochishido.nexus.skydive.agent

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Stable for an Activity lifetime and all Activity recreations in one app process. */
object AgentTaskProcessSession {
    val id: String = UUID.randomUUID().toString()
}

class AgentTaskGraphStoreException(
    val code: String,
    cause: Throwable? = null,
) : IllegalStateException(code, cause)

/**
 * Single-process, app-private task snapshot repository.
 *
 * Every checkpoint uses compare-and-set revision control and atomic replacement.
 * A SHA-256 envelope detects accidental corruption; it is not a keyed authenticator
 * against code that already has access to the app-private directory.
 *
 * Only bounded task metadata is stored. Screenshots, accessibility text, microphone
 * data, credentials and raw model output are deliberately excluded.
 */
class AgentTaskGraphStore(
    private val file: File,
    private val sessionId: String = AgentTaskProcessSession.id,
) {
    private val storeLock = PROCESS_LOCKS.computeIfAbsent(file.absoluteFile.toPath().normalize().toString()) { Any() }

    init {
        if (runCatching { UUID.fromString(sessionId) }.isFailure) {
            throw IllegalArgumentException("A valid process-session UUID is required.")
        }
    }

    fun create(graph: AgentTaskGraph): AgentTaskGraph = synchronized(storeLock) {
        validateGraph(graph)
        if (graph.checkpointRevision != INITIAL_REVISION) fail("NEW_TASK_REVISION_INVALID")
        if (graph.status != AgentTaskStatus.PROPOSED ||
            graph.updatedAtEpochMs != graph.createdAtEpochMs ||
            graph.cancellationRequested ||
            graph.toolCallsUsed != 0 ||
            graph.verificationEvidence.isNotEmpty() ||
            graph.steps.any { it.status != AgentTaskStepStatus.QUEUED || it.attemptCount != 0 }
        ) fail("TASK_INITIAL_STATE_INVALID")
        val state = readSnapshot()
        requireCurrentSession(state)
        if (state.tasks.any { it.id == graph.id }) fail("TASK_ALREADY_EXISTS")
        if (state.tasks.size >= MAX_TASKS) fail("TASK_CAPACITY_EXCEEDED")
        writeSnapshot(state.tasks + graph)
        return graph
    }

    fun get(taskId: String): AgentTaskGraph? = synchronized(storeLock) {
        validateTaskId(taskId)
        val state = readSnapshot()
        requireCurrentSession(state)
        return state.tasks.firstOrNull { it.id == taskId }
    }

    fun list(): List<AgentTaskGraph> = synchronized(storeLock) {
        val state = readSnapshot()
        requireCurrentSession(state)
        state.tasks.sortedWith(compareByDescending<AgentTaskGraph> { it.updatedAtEpochMs }.thenBy { it.id })
    }

    /** Persist a single task transition derived by the deterministic lifecycle policy. */
    fun transitionTask(
        taskId: String,
        next: AgentTaskStatus,
        nowEpochMs: Long,
        expectedRevision: Long,
        userAcceptedCompletion: Boolean = false,
    ): AgentTaskGraph = synchronized(storeLock) {
        validateTaskId(taskId)
        val state = readSnapshot()
        requireCurrentSession(state)
        val index = state.tasks.indexOfFirst { it.id == taskId }
        if (index < 0) fail("TASK_NOT_FOUND")
        val current = state.tasks[index]
        if (current.checkpointRevision != expectedRevision) fail("CHECKPOINT_CONFLICT")
        val updated = try {
            AgentTaskGraphPolicy.transitionTask(
                graph = current,
                next = next,
                nowEpochMs = nowEpochMs,
                expectedRevision = expectedRevision,
                userAcceptedCompletion = userAcceptedCompletion,
            )
        } catch (failure: AgentTaskGraphException) {
            throw AgentTaskGraphStoreException("TASK_TRANSITION_REJECTED:" + failure.code, failure)
        }
        persistPolicyTransition(state, index, current, updated, expectedRevision)
    }

    /** Persist a single step transition derived by the deterministic lifecycle policy. */
    fun transitionStep(
        taskId: String,
        stepId: String,
        next: AgentTaskStepStatus,
        nowEpochMs: Long,
        expectedRevision: Long,
        evidence: AgentTaskVerificationEvidence? = null,
    ): AgentTaskGraph = synchronized(storeLock) {
        validateTaskId(taskId)
        val state = readSnapshot()
        requireCurrentSession(state)
        val index = state.tasks.indexOfFirst { it.id == taskId }
        if (index < 0) fail("TASK_NOT_FOUND")
        val current = state.tasks[index]
        if (current.checkpointRevision != expectedRevision) fail("CHECKPOINT_CONFLICT")
        val updated = try {
            AgentTaskGraphPolicy.transitionStep(
                graph = current,
                stepId = stepId,
                next = next,
                nowEpochMs = nowEpochMs,
                expectedRevision = expectedRevision,
                evidence = evidence,
            )
        } catch (failure: AgentTaskGraphException) {
            throw AgentTaskGraphStoreException("STEP_TRANSITION_REJECTED:" + failure.code, failure)
        }
        persistPolicyTransition(state, index, current, updated, expectedRevision)
    }

    private fun persistPolicyTransition(
        state: Snapshot,
        index: Int,
        current: AgentTaskGraph,
        updated: AgentTaskGraph,
        expectedRevision: Long,
    ): AgentTaskGraph {
        val nextRevision = try {
            Math.addExact(expectedRevision, 1L)
        } catch (_: ArithmeticException) {
            fail("CHECKPOINT_REVISION_OVERFLOW")
        }
        if (updated.checkpointRevision != nextRevision) fail("POLICY_REVISION_INVALID")
        if (!samePlan(current, updated)) fail("IMMUTABLE_TASK_PLAN_CHANGED")
        validateGraph(updated)
        val updatedTasks = state.tasks.toMutableList().also { it[index] = updated }
        writeSnapshot(updatedTasks)
        return updated
    }

    /** Individual deletion is limited to terminal, reconciled tasks. */
    fun deleteTerminalTask(taskId: String, expectedRevision: Long) = synchronized(storeLock) {
        validateTaskId(taskId)
        val state = readSnapshot()
        requireCurrentSession(state)
        val current = state.tasks.firstOrNull { it.id == taskId } ?: fail("TASK_NOT_FOUND")
        if (current.checkpointRevision != expectedRevision) fail("CHECKPOINT_CONFLICT")
        if (current.status !in TERMINAL_TASK_STATES) fail("ACTIVE_TASK_CANNOT_BE_DELETED")
        if (current.steps.any { it.status in UNCERTAIN_STEP_STATES }) {
            fail("UNRESOLVED_ACTION_CANNOT_BE_DELETED")
        }
        writeSnapshot(state.tasks.filterNot { it.id == taskId })
    }

    /**
     * Run once during process startup. A matching session means this is only an
     * Activity recreation; a different session triggers conservative recovery.
     */
    fun recoverAfterProcessRestart(nowEpochMs: Long): List<AgentTaskGraph> = synchronized(storeLock) {
        if (nowEpochMs < 0L) fail("RECOVERY_TIMESTAMP_INVALID")
        val state = readSnapshot()
        if (state.sessionId == sessionId) return state.tasks
        val recovered = state.tasks.map { graph ->
            try {
                AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(graph, nowEpochMs)
            } catch (failure: Exception) {
                throw AgentTaskGraphStoreException("TASK_RECOVERY_FAILED:" + graph.id, failure)
            }
        }
        writeSnapshot(recovered)
        return recovered.sortedWith(compareByDescending<AgentTaskGraph> { it.updatedAtEpochMs }.thenBy { it.id })
    }

    private data class Snapshot(val sessionId: String, val tasks: List<AgentTaskGraph>)

    private fun readSnapshot(): Snapshot {
        if (!file.exists()) return Snapshot(sessionId, emptyList())
        if (!file.isFile || file.length() !in 1..MAX_FILE_BYTES.toLong()) fail("TASK_STORE_FILE_INVALID")
        try {
            val envelope = JSONObject(file.readText(Charsets.UTF_8))
            requireKeys(envelope, ENVELOPE_KEYS, "STORE_ENVELOPE_SCHEMA_INVALID")
            if (envelope.intValue("envelopeVersion") != ENVELOPE_VERSION) fail("STORE_ENVELOPE_VERSION_UNSUPPORTED")
            val payloadBytes = try {
                Base64.getDecoder().decode(envelope.stringValue("payloadBase64"))
            } catch (error: IllegalArgumentException) {
                throw AgentTaskGraphStoreException("STORE_PAYLOAD_ENCODING_INVALID", error)
            }
            if (payloadBytes.isEmpty() || payloadBytes.size > MAX_PAYLOAD_BYTES) fail("STORE_PAYLOAD_SIZE_INVALID")
            val expectedDigest = envelope.stringValue("sha256")
            if (!DIGEST_PATTERN.matches(expectedDigest)) fail("STORE_CHECKSUM_FORMAT_INVALID")
            val actualDigest = sha256(payloadBytes)
            if (!MessageDigest.isEqual(
                    expectedDigest.toByteArray(StandardCharsets.US_ASCII),
                    actualDigest.toByteArray(StandardCharsets.US_ASCII),
                )
            ) fail("STORE_CHECKSUM_MISMATCH")

            val payload = JSONObject(String(payloadBytes, Charsets.UTF_8))
            requireKeys(payload, PAYLOAD_KEYS, "STORE_PAYLOAD_SCHEMA_INVALID")
            if (payload.intValue("schemaVersion") != STORE_SCHEMA_VERSION) fail("STORE_SCHEMA_VERSION_UNSUPPORTED")
            val savedSession = payload.stringValue("sessionId")
            if (runCatching { UUID.fromString(savedSession) }.isFailure) fail("STORE_SESSION_ID_INVALID")
            val array = payload.arrayValue("tasks")
            if (array.length() > MAX_TASKS) fail("TASK_CAPACITY_EXCEEDED")
            val tasks = buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val item = array.get(i) as? JSONObject ?: fail("TASK_RECORD_INVALID")
                    val graph = parseGraph(item)
                    validateGraph(graph)
                    add(graph)
                }
            }
            if (tasks.map { it.id }.toSet().size != tasks.size) fail("DUPLICATE_TASK_ID")
            return Snapshot(savedSession, tasks)
        } catch (error: AgentTaskGraphStoreException) {
            throw error
        } catch (error: Exception) {
            throw AgentTaskGraphStoreException("TASK_STORE_CORRUPT", error)
        }
    }

    private fun writeSnapshot(tasks: List<AgentTaskGraph>) {
        if (tasks.size > MAX_TASKS) fail("TASK_CAPACITY_EXCEEDED")
        if (tasks.map { it.id }.toSet().size != tasks.size) fail("DUPLICATE_TASK_ID")
        tasks.forEach(::validateGraph)

        val payload = JSONObject()
            .put("schemaVersion", STORE_SCHEMA_VERSION)
            .put("sessionId", sessionId)
            .put("tasks", JSONArray().also { array ->
                tasks.sortedBy { it.id }.forEach { array.put(graphToJson(it)) }
            })
        val payloadBytes = payload.toString().toByteArray(Charsets.UTF_8)
        if (payloadBytes.size > MAX_PAYLOAD_BYTES) fail("STORE_PAYLOAD_SIZE_EXCEEDED")
        val bytes = JSONObject()
            .put("envelopeVersion", ENVELOPE_VERSION)
            .put("payloadBase64", Base64.getEncoder().encodeToString(payloadBytes))
            .put("sha256", sha256(payloadBytes))
            .toString()
            .toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_FILE_BYTES) fail("TASK_STORE_SIZE_EXCEEDED")

        val parent = file.absoluteFile.parentFile ?: fail("TASK_STORE_PARENT_MISSING")
        if (!parent.exists() && !parent.mkdirs()) fail("TASK_STORE_DIRECTORY_CREATE_FAILED")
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
                throw AgentTaskGraphStoreException("TASK_STORE_ATOMIC_REPLACE_UNSUPPORTED", error)
            }
        } catch (error: AgentTaskGraphStoreException) {
            throw error
        } catch (error: Exception) {
            throw AgentTaskGraphStoreException("TASK_STORE_WRITE_FAILED", error)
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun requireCurrentSession(state: Snapshot) {
        if (state.sessionId != sessionId) fail("PROCESS_RESTART_RECONCILIATION_REQUIRED")
    }

    private fun validateGraph(graph: AgentTaskGraph) {
        AgentTaskGraphPolicy.validate(graph)?.let { fail("TASK_GRAPH_INVALID:" + it) }
    }

    private fun validateTaskId(taskId: String) {
        if (taskId.isBlank() || taskId.length > 64) fail("TASK_ID_INVALID")
    }

    private fun samePlan(before: AgentTaskGraph, after: AgentTaskGraph): Boolean {
        if (before.schema != after.schema ||
            before.id != after.id ||
            before.objective != after.objective ||
            before.successCriteria != after.successCriteria ||
            before.createdAtEpochMs != after.createdAtEpochMs ||
            before.deadlineAtEpochMs != after.deadlineAtEpochMs ||
            before.budget != after.budget ||
            before.knownLimitations != after.knownLimitations ||
            before.steps.size != after.steps.size
        ) return false
        return before.steps.zip(after.steps).all { (old, new) ->
            old.copy(status = new.status, attemptCount = new.attemptCount) == new
        }
    }

    private fun graphToJson(graph: AgentTaskGraph): JSONObject = JSONObject()
        .put("schema", graph.schema)
        .put("id", graph.id)
        .put("objective", graph.objective)
        .put("successCriteria", graph.successCriteria)
        .put("status", graph.status.name)
        .put("createdAtEpochMs", graph.createdAtEpochMs)
        .put("updatedAtEpochMs", graph.updatedAtEpochMs)
        .put("deadlineAtEpochMs", graph.deadlineAtEpochMs)
        .put("budget", JSONObject()
            .put("maxSteps", graph.budget.maxSteps)
            .put("maxToolCalls", graph.budget.maxToolCalls)
            .put("maxElapsedMs", graph.budget.maxElapsedMs))
        .put("toolCallsUsed", graph.toolCallsUsed)
        .put("cancellationRequested", graph.cancellationRequested)
        .put("checkpointRevision", graph.checkpointRevision)
        .put("verificationEvidence", JSONArray().also { array ->
            graph.verificationEvidence.sortedBy { it.id }.forEach { item ->
                array.put(JSONObject()
                    .put("id", item.id)
                    .put("source", item.source)
                    .put("target", item.target)
                    .put("observedAtEpochMs", item.observedAtEpochMs)
                    .put("digestSha256", item.digestSha256))
            }
        })
        .put("knownLimitations", stringArray(graph.knownLimitations))
        .put("steps", JSONArray().also { array ->
            graph.steps.forEach { array.put(stepToJson(it)) }
        })

    private fun stepToJson(step: AgentTaskStep): JSONObject = JSONObject()
        .put("id", step.id)
        .put("description", step.description)
        .put("acceptanceCriteria", step.acceptanceCriteria)
        .put("toolName", step.toolName)
        .put("arguments", JSONObject().also { args ->
            step.arguments.toSortedMap().forEach { (key, value) -> args.put(key, value) }
        })
        .put("dependsOn", stringArray(step.dependsOn))
        .put("risk", step.risk.name)
        .put("requiresApproval", step.requiresApproval)
        .put("requiresArmedSession", step.requiresArmedSession)
        .put("targetIdentity", step.targetIdentity)
        .put("timeoutMs", step.timeoutMs)
        .put("idempotencyKey", step.idempotencyKey)
        .put("approvalFingerprintSha256", step.approvalFingerprintSha256)
        .put("status", step.status.name)
        .put("attemptCount", step.attemptCount)
        .put("maxAttempts", step.maxAttempts)

    private fun parseGraph(value: JSONObject): AgentTaskGraph {
        requireKeys(value, GRAPH_KEYS, "TASK_RECORD_SCHEMA_INVALID")
        val budget = value.objectValue("budget")
        requireKeys(budget, BUDGET_KEYS, "TASK_BUDGET_SCHEMA_INVALID")
        val evidence = value.arrayValue("verificationEvidence")
        if (evidence.length() > AgentTaskGraphPolicy.MAX_STEPS) fail("VERIFICATION_EVIDENCE_LIMIT_EXCEEDED")
        val steps = value.arrayValue("steps")
        if (steps.length() !in 1..AgentTaskGraphPolicy.MAX_STEPS) fail("TASK_STEP_COUNT_INVALID")
        return AgentTaskGraph(
            schema = value.stringValue("schema"),
            id = value.stringValue("id"),
            objective = value.stringValue("objective"),
            successCriteria = value.stringValue("successCriteria"),
            status = enumValue<AgentTaskStatus>(value.stringValue("status"), "TASK_STATUS_INVALID"),
            createdAtEpochMs = value.longValue("createdAtEpochMs"),
            updatedAtEpochMs = value.longValue("updatedAtEpochMs"),
            deadlineAtEpochMs = value.longValue("deadlineAtEpochMs"),
            budget = AgentTaskBudget(
                maxSteps = budget.intValue("maxSteps"),
                maxToolCalls = budget.intValue("maxToolCalls"),
                maxElapsedMs = budget.longValue("maxElapsedMs"),
            ),
            toolCallsUsed = value.intValue("toolCallsUsed"),
            cancellationRequested = value.booleanValue("cancellationRequested"),
            checkpointRevision = value.longValue("checkpointRevision"),
            verificationEvidence = buildList(evidence.length()) {
                for (i in 0 until evidence.length()) {
                    val item = evidence.get(i) as? JSONObject ?: fail("VERIFICATION_EVIDENCE_INVALID")
                    requireKeys(item, EVIDENCE_KEYS, "VERIFICATION_EVIDENCE_SCHEMA_INVALID")
                    add(AgentTaskVerificationEvidence(
                        id = item.stringValue("id"),
                        source = item.stringValue("source"),
                        target = item.stringValue("target"),
                        observedAtEpochMs = item.longValue("observedAtEpochMs"),
                        digestSha256 = item.stringValue("digestSha256"),
                    ))
                }
            },
            knownLimitations = parseStringArray(
                value.arrayValue("knownLimitations"),
                AgentTaskGraphPolicy.MAX_KNOWN_LIMITATIONS,
            ),
            steps = buildList(steps.length()) {
                for (i in 0 until steps.length()) {
                    val item = steps.get(i) as? JSONObject ?: fail("TASK_STEP_INVALID")
                    add(parseStep(item))
                }
            },
        )
    }

    private fun parseStep(value: JSONObject): AgentTaskStep {
        requireKeys(value, STEP_KEYS, "TASK_STEP_SCHEMA_INVALID")
        val args = value.objectValue("arguments")
        val parsedArguments = LinkedHashMap<String, String>()
        args.keys().asSequence().sorted().forEach { key ->
            val item = args.get(key) as? String ?: fail("TASK_ARGUMENT_TYPE_INVALID")
            parsedArguments[key] = item
        }
        return AgentTaskStep(
            id = value.stringValue("id"),
            description = value.stringValue("description"),
            acceptanceCriteria = value.stringValue("acceptanceCriteria"),
            toolName = value.stringValue("toolName"),
            arguments = parsedArguments.toMap(),
            dependsOn = parseStringArray(value.arrayValue("dependsOn"), AgentTaskGraphPolicy.MAX_STEPS),
            risk = enumValue<AgentTaskRisk>(value.stringValue("risk"), "TASK_RISK_INVALID"),
            requiresApproval = value.booleanValue("requiresApproval"),
            requiresArmedSession = value.booleanValue("requiresArmedSession"),
            targetIdentity = value.stringValue("targetIdentity"),
            timeoutMs = value.longValue("timeoutMs"),
            idempotencyKey = value.stringValue("idempotencyKey"),
            approvalFingerprintSha256 = value.stringValue("approvalFingerprintSha256"),
            status = enumValue<AgentTaskStepStatus>(value.stringValue("status"), "TASK_STEP_STATUS_INVALID"),
            attemptCount = value.intValue("attemptCount"),
            maxAttempts = value.intValue("maxAttempts"),
        )
    }

    private fun parseStringArray(array: JSONArray, limit: Int): List<String> {
        if (array.length() > limit) fail("STRING_ARRAY_LIMIT_EXCEEDED")
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                add(array.get(i) as? String ?: fail("STRING_ARRAY_ITEM_INVALID"))
            }
        }
    }

    private fun stringArray(items: List<String>): JSONArray =
        JSONArray().also { array -> items.forEach { array.put(it) } }

    private inline fun <reified T : Enum<T>> enumValue(value: String, code: String): T =
        runCatching { enumValueOf<T>(value) }
            .getOrElse { throw AgentTaskGraphStoreException(code, it) }

    private fun JSONObject.stringValue(key: String): String =
        get(key) as? String ?: fail("JSON_STRING_REQUIRED:" + key)

    private fun JSONObject.booleanValue(key: String): Boolean =
        get(key) as? Boolean ?: fail("JSON_BOOLEAN_REQUIRED:" + key)

    private fun JSONObject.intValue(key: String): Int {
        val number = get(key) as? Number ?: fail("JSON_INTEGER_REQUIRED:" + key)
        val value = number.toLong()
        if (number.toDouble() != value.toDouble() || value !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
            fail("JSON_INTEGER_INVALID:" + key)
        }
        return value.toInt()
    }

    private fun JSONObject.longValue(key: String): Long {
        val number = get(key) as? Number ?: fail("JSON_LONG_REQUIRED:" + key)
        val value = number.toLong()
        if (!number.toDouble().isFinite() || number.toDouble() != value.toDouble()) {
            fail("JSON_LONG_INVALID:" + key)
        }
        return value
    }

    private fun JSONObject.objectValue(key: String): JSONObject =
        get(key) as? JSONObject ?: fail("JSON_OBJECT_REQUIRED:" + key)

    private fun JSONObject.arrayValue(key: String): JSONArray =
        get(key) as? JSONArray ?: fail("JSON_ARRAY_REQUIRED:" + key)

    private fun requireKeys(value: JSONObject, expected: Set<String>, code: String) {
        if (value.keys().asSequence().toSet() != expected) fail(code)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun fail(code: String): Nothing = throw AgentTaskGraphStoreException(code)

    companion object {
        private val PROCESS_LOCKS = ConcurrentHashMap<String, Any>()
        const val MAX_TASKS = 20
        const val MAX_FILE_BYTES = 1_500_000
        const val MAX_PAYLOAD_BYTES = 1_000_000
        private const val ENVELOPE_VERSION = 1
        private const val STORE_SCHEMA_VERSION = 1
        private const val INITIAL_REVISION = 1L
        private val DIGEST_PATTERN = Regex("[a-f0-9]{64}")
        private val ENVELOPE_KEYS = setOf("envelopeVersion", "payloadBase64", "sha256")
        private val PAYLOAD_KEYS = setOf("schemaVersion", "sessionId", "tasks")
        private val GRAPH_KEYS = setOf(
            "schema", "id", "objective", "successCriteria", "status",
            "createdAtEpochMs", "updatedAtEpochMs", "deadlineAtEpochMs", "budget",
            "toolCallsUsed", "cancellationRequested", "checkpointRevision",
            "verificationEvidence", "knownLimitations", "steps",
        )
        private val BUDGET_KEYS = setOf("maxSteps", "maxToolCalls", "maxElapsedMs")
        private val EVIDENCE_KEYS = setOf("id", "source", "target", "observedAtEpochMs", "digestSha256")
        private val STEP_KEYS = setOf(
            "id", "description", "acceptanceCriteria", "toolName", "arguments", "dependsOn",
            "risk", "requiresApproval", "requiresArmedSession", "targetIdentity", "timeoutMs",
            "idempotencyKey", "approvalFingerprintSha256", "status", "attemptCount", "maxAttempts",
        )
        private val TERMINAL_TASK_STATES = setOf(
            AgentTaskStatus.COMPLETED,
            AgentTaskStatus.FAILED,
            AgentTaskStatus.CANCELLED,
        )
        private val UNCERTAIN_STEP_STATES = setOf(
            AgentTaskStepStatus.DISPATCHED,
            AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
            AgentTaskStepStatus.OBSERVATION_PENDING,
            AgentTaskStepStatus.OBSERVED,
            AgentTaskStepStatus.VERIFYING,
            AgentTaskStepStatus.INTERRUPTED,
            AgentTaskStepStatus.OUTCOME_UNKNOWN,
        )
    }
}
