package com.bochishido.nexus.skydive.agent

import com.bochishido.nexus.skydive.runtime.ExecutionGate
import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class AgentApprovalCapabilityState {
    PENDING,
    CONSUMED,
    REVOKED,
    EXPIRED,
}

data class AgentTaskApprovalBinding(
    val taskId: String,
    val stepId: String,
    val toolName: String,
    val argumentsDigestSha256: String,
    val targetIdentity: String,
    val checkpointRevision: Long,
    val processSessionId: String,
    val risk: AgentTaskRisk,
)

data class AgentTaskApprovalView(
    val taskId: String,
    val stepId: String,
    val objective: String,
    val stepDescription: String,
    val toolName: String,
    val normalizedArguments: Map<String, String>,
    val targetIdentity: String,
    val risk: AgentTaskRisk,
    val checkpointRevision: Long,
    val expiresAtElapsedRealtimeMs: Long,
)

internal data class IssuedAgentApprovalCapability(
    val view: AgentTaskApprovalView,
    internal val nonce: String,
    internal val approvalId: String,
    internal val processSessionId: String,
    internal val dispatchEpoch: Long = 0L,
)

data class AgentApprovalCapabilityRecord internal constructor(
    val approvalId: String,
    val nonceDigestSha256: String,
    val binding: AgentTaskApprovalBinding,
    val createdAtElapsedRealtimeMs: Long,
    val expiresAtElapsedRealtimeMs: Long,
    val state: AgentApprovalCapabilityState,
)

class AgentApprovalCapabilityException(val code: String) : IllegalStateException(code)

/**
 * Durable one-shot approval metadata. The random nonce itself is never persisted.
 * A raw nonce is returned only to the in-process coordinator and is never shown in
 * Compose, model context or logs. Session-bound PENDING entries are revoked on restart.
 */
class AgentApprovalCapabilityStore(
    private val file: File,
    private val processSessionId: String = AgentTaskProcessSession.id,
    private val secureRandom: SecureRandom = SecureRandom(),
) {
    private val lock = LOCKS.computeIfAbsent(file.absoluteFile.toPath().normalize().toString()) { Any() }

    init {
        require(runCatching { UUID.fromString(processSessionId) }.isSuccess) {
            "A valid process-session UUID is required."
        }
    }

    fun recoverAfterProcessRestart(): List<AgentApprovalCapabilityRecord> = synchronized(lock) {
        val snapshot = readSnapshot()
        if (snapshot.sessionId == processSessionId) return snapshot.records
        val revoked = snapshot.records.map { record ->
            if (record.state == AgentApprovalCapabilityState.PENDING) {
                record.copy(state = AgentApprovalCapabilityState.REVOKED)
            } else record
        }
        writeSnapshot(revoked)
        revoked
    }

    internal fun issue(
        binding: AgentTaskApprovalBinding,
        nowElapsedRealtimeMs: Long,
        ttlMs: Long = DEFAULT_TTL_MS,
    ): IssuedAgentApprovalCapability = synchronized(lock) {
        if (nowElapsedRealtimeMs < 0L) throw AgentApprovalCapabilityException("APPROVAL_CLOCK_INVALID")
        if (ttlMs !in 1_000L..MAX_TTL_MS) throw AgentApprovalCapabilityException("APPROVAL_TTL_INVALID")
        val snapshot = readSnapshot()
        requireCurrentSession(snapshot)
        if (snapshot.records.any { it.state == AgentApprovalCapabilityState.PENDING }) {
            throw AgentApprovalCapabilityException("ANOTHER_APPROVAL_PENDING")
        }
        validateBinding(binding)
        val nonceBytes = ByteArray(NONCE_BYTES).also(secureRandom::nextBytes)
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes)
        nonceBytes.fill(0)
        val expiry = try {
            Math.addExact(nowElapsedRealtimeMs, ttlMs)
        } catch (_: ArithmeticException) {
            throw AgentApprovalCapabilityException("APPROVAL_EXPIRY_OVERFLOW")
        }
        val record = AgentApprovalCapabilityRecord(
            approvalId = UUID.randomUUID().toString(),
            nonceDigestSha256 = sha256(nonce.toByteArray(StandardCharsets.US_ASCII)),
            binding = binding,
            createdAtElapsedRealtimeMs = nowElapsedRealtimeMs,
            expiresAtElapsedRealtimeMs = expiry,
            state = AgentApprovalCapabilityState.PENDING,
        )
        writeSnapshot((snapshot.records + record).takeLast(MAX_RECORDS))
        return IssuedAgentApprovalCapability(
            view = AgentTaskApprovalView(
                taskId = binding.taskId,
                stepId = binding.stepId,
                objective = "",
                stepDescription = "",
                toolName = binding.toolName,
                normalizedArguments = emptyMap(),
                targetIdentity = binding.targetIdentity,
                risk = binding.risk,
                checkpointRevision = binding.checkpointRevision,
                expiresAtElapsedRealtimeMs = expiry,
            ),
            nonce = nonce,
            approvalId = record.approvalId,
            processSessionId = binding.processSessionId,
        )
    }

    internal fun consume(
        issued: IssuedAgentApprovalCapability,
        expectedBinding: AgentTaskApprovalBinding,
        nowElapsedRealtimeMs: Long,
    ): AgentApprovalCapabilityRecord = synchronized(lock) {
        val snapshot = readSnapshot()
        requireCurrentSession(snapshot)
        val index = snapshot.records.indexOfFirst { it.approvalId == issued.approvalId }
        if (index < 0) throw AgentApprovalCapabilityException("APPROVAL_NOT_FOUND")
        val record = snapshot.records[index]
        if (record.state != AgentApprovalCapabilityState.PENDING) {
            throw AgentApprovalCapabilityException(
                when (record.state) {
                    AgentApprovalCapabilityState.CONSUMED -> "APPROVAL_ALREADY_CONSUMED"
                    AgentApprovalCapabilityState.REVOKED -> "APPROVAL_REVOKED"
                    AgentApprovalCapabilityState.EXPIRED -> "APPROVAL_EXPIRED"
                    AgentApprovalCapabilityState.PENDING -> "APPROVAL_STATE_INVALID"
                },
            )
        }
        if (nowElapsedRealtimeMs < record.createdAtElapsedRealtimeMs ||
            nowElapsedRealtimeMs >= record.expiresAtElapsedRealtimeMs
        ) {
            replaceRecord(snapshot, index, record.copy(state = AgentApprovalCapabilityState.EXPIRED))
            throw AgentApprovalCapabilityException("APPROVAL_EXPIRED")
        }
        val suppliedDigest = sha256(issued.nonce.toByteArray(StandardCharsets.US_ASCII))
        if (!constantTimeEquals(suppliedDigest, record.nonceDigestSha256)) {
            replaceRecord(snapshot, index, record.copy(state = AgentApprovalCapabilityState.REVOKED))
            throw AgentApprovalCapabilityException("APPROVAL_NONCE_INVALID")
        }
        if (record.binding != expectedBinding) {
            replaceRecord(snapshot, index, record.copy(state = AgentApprovalCapabilityState.REVOKED))
            throw AgentApprovalCapabilityException("APPROVAL_BINDING_MISMATCH")
        }
        val consumed = record.copy(state = AgentApprovalCapabilityState.CONSUMED)
        replaceRecord(snapshot, index, consumed)
        consumed
    }

    fun revoke(taskId: String, stepId: String): Boolean = synchronized(lock) {
        val snapshot = readSnapshot()
        requireCurrentSession(snapshot)
        val index = snapshot.records.indexOfLast {
            it.binding.taskId == taskId && it.binding.stepId == stepId &&
                it.state == AgentApprovalCapabilityState.PENDING
        }
        if (index < 0) return false
        replaceRecord(snapshot, index, snapshot.records[index].copy(state = AgentApprovalCapabilityState.REVOKED))
        true
    }

    fun records(): List<AgentApprovalCapabilityRecord> = synchronized(lock) {
        val snapshot = readSnapshot()
        requireCurrentSession(snapshot)
        snapshot.records.toList()
    }

    private data class Snapshot(
        val sessionId: String,
        val records: List<AgentApprovalCapabilityRecord>,
    )

    private fun replaceRecord(
        snapshot: Snapshot,
        index: Int,
        updated: AgentApprovalCapabilityRecord,
    ) {
        writeSnapshot(snapshot.records.toMutableList().also { it[index] = updated })
    }

    private fun readSnapshot(): Snapshot {
        if (!file.exists()) return Snapshot(processSessionId, emptyList())
        try {
            if (!file.isFile || file.length() !in 1..MAX_FILE_BYTES.toLong()) {
                throw AgentApprovalCapabilityException("APPROVAL_STORE_FILE_INVALID")
            }
            val root = JSONObject(file.readText(Charsets.UTF_8))
            requireKeys(root, ROOT_KEYS, "APPROVAL_STORE_SCHEMA_INVALID")
            if (root.getInt("schemaVersion") != SCHEMA_VERSION) {
                throw AgentApprovalCapabilityException("APPROVAL_STORE_VERSION_UNSUPPORTED")
            }
            val session = root.getString("processSessionId")
            if (runCatching { UUID.fromString(session) }.isFailure) {
                throw AgentApprovalCapabilityException("APPROVAL_SESSION_INVALID")
            }
            val array = root.getJSONArray("records")
            if (array.length() > MAX_RECORDS) throw AgentApprovalCapabilityException("APPROVAL_STORE_CAPACITY_EXCEEDED")
            val records = buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    requireKeys(item, RECORD_KEYS, "APPROVAL_RECORD_SCHEMA_INVALID")
                    val bindingJson = item.getJSONObject("binding")
                    requireKeys(bindingJson, BINDING_KEYS, "APPROVAL_BINDING_SCHEMA_INVALID")
                    val binding = AgentTaskApprovalBinding(
                        taskId = bindingJson.getString("taskId"),
                        stepId = bindingJson.getString("stepId"),
                        toolName = bindingJson.getString("toolName"),
                        argumentsDigestSha256 = bindingJson.getString("argumentsDigestSha256"),
                        targetIdentity = bindingJson.getString("targetIdentity"),
                        checkpointRevision = bindingJson.getLong("checkpointRevision"),
                        processSessionId = bindingJson.getString("processSessionId"),
                        risk = runCatching { AgentTaskRisk.valueOf(bindingJson.getString("risk")) }
                            .getOrElse { throw AgentApprovalCapabilityException("APPROVAL_RISK_INVALID") },
                    )
                    validateBinding(binding, requireCurrentSession = false)
                    val state = runCatching {
                        AgentApprovalCapabilityState.valueOf(item.getString("state"))
                    }.getOrElse { throw AgentApprovalCapabilityException("APPROVAL_STATE_INVALID") }
                    val record = AgentApprovalCapabilityRecord(
                        approvalId = item.getString("approvalId").also {
                            if (runCatching { UUID.fromString(it) }.isFailure) {
                                throw AgentApprovalCapabilityException("APPROVAL_ID_INVALID")
                            }
                        },
                        nonceDigestSha256 = item.getString("nonceDigestSha256").also {
                            if (!DIGEST.matches(it)) throw AgentApprovalCapabilityException("APPROVAL_NONCE_DIGEST_INVALID")
                        },
                        binding = binding,
                        createdAtElapsedRealtimeMs = item.getLong("createdAtElapsedRealtimeMs"),
                        expiresAtElapsedRealtimeMs = item.getLong("expiresAtElapsedRealtimeMs"),
                        state = state,
                    )
                    if (record.createdAtElapsedRealtimeMs < 0L ||
                        record.expiresAtElapsedRealtimeMs <= record.createdAtElapsedRealtimeMs ||
                        record.expiresAtElapsedRealtimeMs - record.createdAtElapsedRealtimeMs > MAX_TTL_MS
                    ) throw AgentApprovalCapabilityException("APPROVAL_TIME_RANGE_INVALID")
                    add(record)
                }
            }
            if (records.map { it.approvalId }.toSet().size != records.size) {
                throw AgentApprovalCapabilityException("DUPLICATE_APPROVAL_ID")
            }
            return Snapshot(session, records)
        } catch (error: AgentApprovalCapabilityException) {
            throw error
        } catch (error: Exception) {
            throw AgentApprovalCapabilityException("APPROVAL_STORE_CORRUPT")
        }
    }

    private fun writeSnapshot(records: List<AgentApprovalCapabilityRecord>) {
        if (records.size > MAX_RECORDS) throw AgentApprovalCapabilityException("APPROVAL_STORE_CAPACITY_EXCEEDED")
        val root = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("processSessionId", processSessionId)
            .put("records", JSONArray().also { array -> records.forEach { array.put(recordJson(it)) } })
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_FILE_BYTES) throw AgentApprovalCapabilityException("APPROVAL_STORE_SIZE_EXCEEDED")
        val parent = file.absoluteFile.parentFile
            ?: throw AgentApprovalCapabilityException("APPROVAL_STORE_PARENT_MISSING")
        if (!parent.exists() && !parent.mkdirs()) {
            throw AgentApprovalCapabilityException("APPROVAL_STORE_DIRECTORY_CREATE_FAILED")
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
                throw AgentApprovalCapabilityException("APPROVAL_STORE_ATOMIC_REPLACE_UNSUPPORTED")
            }
        } catch (error: AgentApprovalCapabilityException) {
            throw error
        } catch (error: Exception) {
            throw AgentApprovalCapabilityException("APPROVAL_STORE_WRITE_FAILED")
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun recordJson(record: AgentApprovalCapabilityRecord): JSONObject =
        JSONObject()
            .put("approvalId", record.approvalId)
            .put("nonceDigestSha256", record.nonceDigestSha256)
            .put("binding", JSONObject()
                .put("taskId", record.binding.taskId)
                .put("stepId", record.binding.stepId)
                .put("toolName", record.binding.toolName)
                .put("argumentsDigestSha256", record.binding.argumentsDigestSha256)
                .put("targetIdentity", record.binding.targetIdentity)
                .put("checkpointRevision", record.binding.checkpointRevision)
                .put("processSessionId", record.binding.processSessionId)
                .put("risk", record.binding.risk.name))
            .put("createdAtElapsedRealtimeMs", record.createdAtElapsedRealtimeMs)
            .put("expiresAtElapsedRealtimeMs", record.expiresAtElapsedRealtimeMs)
            .put("state", record.state.name)

    private fun requireCurrentSession(snapshot: Snapshot) {
        if (snapshot.sessionId != processSessionId) {
            throw AgentApprovalCapabilityException("PROCESS_RESTART_RECONCILIATION_REQUIRED")
        }
    }

    private fun validateBinding(binding: AgentTaskApprovalBinding, requireCurrentSession: Boolean = true) {
        if (binding.taskId.isBlank() || binding.taskId.length > 64 ||
            !binding.stepId.matches(Regex("[a-z][a-z0-9-]{1,39}")) ||
            !binding.toolName.matches(Regex("[a-z_]{1,64}")) ||
            !DIGEST.matches(binding.argumentsDigestSha256) ||
            binding.targetIdentity.isBlank() || binding.targetIdentity.length > 240 ||
            binding.checkpointRevision < 1L ||
            runCatching { UUID.fromString(binding.processSessionId) }.isFailure ||
            (requireCurrentSession && binding.processSessionId != processSessionId)
        ) throw AgentApprovalCapabilityException("APPROVAL_BINDING_INVALID")
    }

    private fun requireKeys(value: JSONObject, expected: Set<String>, code: String) {
        val actual = value.keys().asSequence().toSet()
        if (actual != expected) throw AgentApprovalCapabilityException(code)
    }

    companion object {
        const val DEFAULT_TTL_MS = 30_000L
        const val MAX_TTL_MS = 60_000L
        const val MAX_RECORDS = 32
        const val MAX_FILE_BYTES = 64 * 1024
        private const val SCHEMA_VERSION = 1
        private const val NONCE_BYTES = 32
        private val ROOT_KEYS = setOf("schemaVersion", "processSessionId", "records")
        private val RECORD_KEYS = setOf(
            "approvalId", "nonceDigestSha256", "binding",
            "createdAtElapsedRealtimeMs", "expiresAtElapsedRealtimeMs", "state",
        )
        private val BINDING_KEYS = setOf(
            "taskId", "stepId", "toolName", "argumentsDigestSha256",
            "targetIdentity", "checkpointRevision", "processSessionId", "risk",
        )
        private val DIGEST = Regex("[a-f0-9]{64}")
        private val LOCKS = ConcurrentHashMap<String, Any>()

        fun argumentsDigest(arguments: Map<String, String>): String {
            val canonical = arguments.toSortedMap().entries.joinToString("&") { (key, value) ->
                "${key.length}:$key${value.length}:$value"
            }
            return sha256(canonical.toByteArray(StandardCharsets.UTF_8))
        }

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }

        private fun constantTimeEquals(left: String, right: String): Boolean =
            MessageDigest.isEqual(
                left.toByteArray(StandardCharsets.US_ASCII),
                right.toByteArray(StandardCharsets.US_ASCII),
            )
    }
}

sealed interface AgentTaskDispatchResult {
    data class AcceptedUnverified(val platformResult: String) : AgentTaskDispatchResult
    data class FailedWithoutSideEffect(val reason: String) : AgentTaskDispatchResult
}

fun interface RegisteredAndroidTaskToolAdapter {
    /** Must be a bounded, synchronous allowlisted adapter; throwing is treated as outcome unknown. */
    fun dispatch(step: AgentTaskStep): AgentTaskDispatchResult

    /**
     * Carries the authorization epoch captured when the user requested approval.
     * Legacy/test adapters may ignore it; Android device adapters must recheck it
     * immediately before the platform side effect.
     */
    fun dispatch(step: AgentTaskStep, dispatchEpoch: Long): AgentTaskDispatchResult = dispatch(step)
}

sealed interface AgentTaskExecutionResult {
    data class AcceptedUnverified(val graph: AgentTaskGraph, val platformResult: String) : AgentTaskExecutionResult
    data class Failed(val graph: AgentTaskGraph, val reason: String) : AgentTaskExecutionResult
    data class OutcomeUnknown(val graph: AgentTaskGraph, val reason: String) : AgentTaskExecutionResult
}

/**
 * Serial, explicit-user-approval coordinator for the native task store.
 * Cloud plans never enter this class automatically. Every dispatch is persisted first.
 */
class AgentTaskExecutionCoordinator(
    private val taskStore: AgentTaskGraphStore,
    private val capabilityStore: AgentApprovalCapabilityStore,
    private val executionJournal: AgentTaskExecutionJournal,
    private val gateSnapshot: () -> ExecutionGateSnapshot = { ExecutionGate.snapshot() },
    private val adapter: RegisteredAndroidTaskToolAdapter,
    private val processSessionId: String = AgentTaskProcessSession.id,
) {
    @Volatile
    private var capabilityStoreFailureCode: String? = null

    init {
        try {
            capabilityStore.recoverAfterProcessRestart()
            synchronized(COORDINATOR_LOCK) {
                if (activeCapability?.processSessionId != null &&
                    activeCapability?.processSessionId != processSessionId
                ) {
                    // A coordinator created for a new process session must not expose
                    // an approval nonce retained by an old in-process test/session.
                    activeCapability = null
                }
            }
        } catch (failure: Exception) {
            // Corrupt approval metadata must disable execution, not crash the app.
            capabilityStoreFailureCode = (failure as? AgentApprovalCapabilityException)?.code
                ?: "APPROVAL_STORE_UNAVAILABLE"
            synchronized(COORDINATOR_LOCK) { activeCapability = null }
        }
    }

    private fun requireCapabilityStoreHealthy() {
        capabilityStoreFailureCode?.let { reject("APPROVAL_STORE_UNAVAILABLE:$it") }
    }

    fun createLocalTask(input: AgentTaskGraphInput, nowEpochMs: Long): AgentTaskGraph =
        synchronized(COORDINATOR_LOCK) {
            val graph = AgentTaskGraphPolicy.create(input, nowEpochMs)
            taskStore.create(graph)
        }

    fun acceptLocalTask(taskId: String, expectedRevision: Long, nowEpochMs: Long): AgentTaskGraph =
        synchronized(COORDINATOR_LOCK) {
            val graph = currentTask(taskId, expectedRevision)
            if (graph.status != AgentTaskStatus.PROPOSED) reject("TASK_NOT_AWAITING_LOCAL_ACCEPTANCE")
            taskStore.transitionTask(
                taskId, AgentTaskStatus.PLANNED, nowEpochMs, expectedRevision,
            )
        }

    fun requestApproval(
        taskId: String,
        stepId: String,
        expectedRevision: Long,
        nowEpochMs: Long,
        nowElapsedRealtimeMs: Long,
        ttlMs: Long = AgentApprovalCapabilityStore.DEFAULT_TTL_MS,
    ): AgentTaskApprovalView = synchronized(COORDINATOR_LOCK) {
        requireCapabilityStoreHealthy()
        if (activeCapability != null) reject("ANOTHER_APPROVAL_PENDING")
        ensureNoUnresolvedDeviceAction()
        var graph = currentTask(taskId, expectedRevision)
        if (graph.status !in setOf(AgentTaskStatus.PLANNED, AgentTaskStatus.RUNNING)) {
            reject("TASK_NOT_READY_FOR_APPROVAL")
        }
        val candidate = AgentTaskGraphPolicy.nextStepReadyForApproval(graph, nowEpochMs)
            ?: reject("TASK_STEP_NOT_READY")
        if (candidate.id != stepId) reject("TASK_STEP_NOT_READY")
        if (graph.status == AgentTaskStatus.PLANNED) {
            graph = taskStore.transitionTask(
                taskId, AgentTaskStatus.AWAITING_APPROVAL, nowEpochMs, graph.checkpointRevision,
            )
        }
        graph = taskStore.transitionStep(
            taskId, stepId, AgentTaskStepStatus.AWAITING_APPROVAL, nowEpochMs, graph.checkpointRevision,
        )
        val step = graph.steps.first { it.id == stepId }
        val binding = bindingFor(graph, step)
        val approvedDispatchEpoch = gateSnapshot().dispatchEpoch
        val issued = try {
            capabilityStore.issue(binding, nowElapsedRealtimeMs, ttlMs)
                .copy(dispatchEpoch = approvedDispatchEpoch)
        } catch (failure: Exception) {
            cancelAwaitingApproval(graph, nowEpochMs)
            activeCapability = null
            throw failure
        }
        val view = issued.view.copy(
            objective = graph.objective,
            stepDescription = step.description,
            normalizedArguments = step.arguments.toMap(),
        )
        activeCapability = issued.copy(view = view)
        view
    }

    fun approve(
        taskId: String,
        stepId: String,
        expectedRevision: Long,
        nowEpochMs: Long,
        nowElapsedRealtimeMs: Long,
    ): AgentTaskExecutionResult = synchronized(COORDINATOR_LOCK) {
        requireCapabilityStoreHealthy()
        val issued = activeCapability ?: reject("APPROVAL_NOT_PENDING")
        if (issued.view.taskId != taskId || issued.view.stepId != stepId) reject("STALE_APPROVAL_UI")
        val graph = taskStore.get(taskId) ?: reject("TASK_NOT_FOUND")
        if (graph.checkpointRevision != expectedRevision ||
            graph.checkpointRevision != issued.view.checkpointRevision
        ) {
            capabilityStore.revoke(taskId, stepId)
            activeCapability = null
            if (graph.status in setOf(AgentTaskStatus.AWAITING_APPROVAL, AgentTaskStatus.RUNNING) &&
                graph.steps.any { it.id == stepId && it.status == AgentTaskStepStatus.AWAITING_APPROVAL }
            ) cancelAwaitingApproval(graph, nowEpochMs)
            reject("STALE_APPROVAL_REVISION")
        }
        if (graph.status !in setOf(AgentTaskStatus.AWAITING_APPROVAL, AgentTaskStatus.RUNNING)) {
            capabilityStore.revoke(taskId, stepId)
            activeCapability = null
            reject("TASK_NOT_AWAITING_APPROVAL")
        }
        if (nowEpochMs >= graph.deadlineAtEpochMs) {
            capabilityStore.revoke(taskId, stepId)
            activeCapability = null
            cancelAwaitingApproval(graph, nowEpochMs)
            reject("TASK_DEADLINE_EXCEEDED")
        }
        val step = graph.steps.firstOrNull { it.id == stepId } ?: reject("TASK_STEP_NOT_FOUND")
        if (step.status != AgentTaskStepStatus.AWAITING_APPROVAL ||
            !AgentTaskGraphPolicy.approvalBindingMatches(graph, stepId, step.arguments)
        ) {
            capabilityStore.revoke(taskId, stepId)
            activeCapability = null
            if (graph.status == AgentTaskStatus.AWAITING_APPROVAL) cancelAwaitingApproval(graph, nowEpochMs)
            reject("APPROVAL_TASK_BINDING_INVALID")
        }
        if (step.dependsOn.any { dependency ->
                graph.steps.firstOrNull { it.id == dependency }?.status != AgentTaskStepStatus.VERIFIED
            }
        ) reject("DEPENDENCY_NOT_VERIFIED")
        if (step.requiresArmedSession) {
            val gateAtApproval = gateSnapshot()
            if (!gateAtApproval.canDispatch || gateAtApproval.dispatchEpoch != issued.dispatchEpoch) {
                capabilityStore.revoke(taskId, stepId)
                activeCapability = null
                cancelAwaitingApproval(graph, nowEpochMs)
                reject(
                    if (!gateAtApproval.canDispatch) {
                        "DEVICE_ACTION_GATE_NOT_ARMED"
                    } else {
                        "DEVICE_ACTION_GATE_SESSION_CHANGED"
                    },
                )
            }
        }
        ensureNoUnresolvedDeviceAction()

        val binding = bindingFor(graph, step)
        try {
            capabilityStore.consume(issued, binding, nowElapsedRealtimeMs)
        } catch (failure: AgentApprovalCapabilityException) {
            activeCapability = null
            cancelAwaitingApproval(graph, nowEpochMs)
            throw failure
        }
        activeCapability = null

        var current = taskStore.transitionStep(
            taskId, stepId, AgentTaskStepStatus.APPROVED, nowEpochMs, graph.checkpointRevision,
        )
        if (current.status == AgentTaskStatus.AWAITING_APPROVAL) {
            current = taskStore.transitionTask(
                taskId, AgentTaskStatus.RUNNING, nowEpochMs, current.checkpointRevision,
            )
        }
        // DISPATCHED is durably committed before the registered adapter can produce a side effect.
        current = taskStore.transitionStep(
            taskId, stepId, AgentTaskStepStatus.DISPATCHED, nowEpochMs, current.checkpointRevision,
        )
        val dispatchedStep = current.steps.first { it.id == stepId }
        val receipt = try {
            executionJournal.recordDispatchStarted(
                graph = current,
                step = dispatchedStep,
                nowElapsedRealtimeMs = monotonicNowMs(),
            )
        } catch (failure: AgentTaskExecutionJournalException) {
            // No adapter invocation has occurred yet; this is a known pre-dispatch failure.
            val failed = taskStore.transitionStep(
                taskId, stepId, AgentTaskStepStatus.FAILED, nowEpochMs, current.checkpointRevision,
            )
            val failedTask = taskStore.transitionTask(
                taskId, AgentTaskStatus.FAILED, nowEpochMs, failed.checkpointRevision,
            )
            return@synchronized AgentTaskExecutionResult.Failed(
                failedTask, "Dispatch was not invoked because its durable receipt could not be written (${failure.code}).",
            )
        }

        val dispatchStartedAt = monotonicNowMs()
        val dispatchResult = try {
            val gateBeforeDispatch = gateSnapshot()
            if (step.requiresArmedSession &&
                (!gateBeforeDispatch.canDispatch || gateBeforeDispatch.dispatchEpoch != issued.dispatchEpoch)
            ) {
                AgentTaskDispatchResult.FailedWithoutSideEffect(
                    "Device-action authorization changed after approval; no new platform request was submitted.",
                )
            } else {
                adapter.dispatch(step, issued.dispatchEpoch)
            }
        } catch (failure: Exception) {
            null
        }
        val dispatchElapsedMs = (monotonicNowMs() - dispatchStartedAt).coerceAtLeast(0L)
        val timedOutAfterReturn = dispatchElapsedMs > step.timeoutMs
        // A typed no-side-effect result remains trustworthy even if it arrived late;
        // only an accepted or absent result after the deadline is ambiguous.
        val boundedResult = if (timedOutAfterReturn && dispatchResult !is AgentTaskDispatchResult.FailedWithoutSideEffect) null else dispatchResult

        val receiptState: AgentTaskExecutionReceiptState
        val receiptResult: String
        when (dispatchResult) {
            is AgentTaskDispatchResult.AcceptedUnverified -> {
                receiptState = if (timedOutAfterReturn) {
                    AgentTaskExecutionReceiptState.OUTCOME_UNKNOWN
                } else {
                    AgentTaskExecutionReceiptState.ACCEPTED_UNVERIFIED
                }
                receiptResult = if (timedOutAfterReturn) {
                    "TIMEOUT_AFTER_RETURN: ${dispatchResult.platformResult}"
                } else {
                    dispatchResult.platformResult
                }
            }
            is AgentTaskDispatchResult.FailedWithoutSideEffect -> {
                receiptState = AgentTaskExecutionReceiptState.FAILED_WITHOUT_SIDE_EFFECT
                receiptResult = dispatchResult.reason
            }
            null -> {
                receiptState = AgentTaskExecutionReceiptState.OUTCOME_UNKNOWN
                receiptResult = "NO_TRUSTWORTHY_ADAPTER_RESULT_RETURNED"
            }
        }
        try {
            executionJournal.recordOutcome(
                receiptId = receipt.receiptId,
                state = receiptState,
                platformResult = receiptResult,
                nowElapsedRealtimeMs = monotonicNowMs(),
            )
        } catch (failure: AgentTaskExecutionJournalException) {
            val unknown = taskStore.transitionStep(
                taskId, stepId, AgentTaskStepStatus.OUTCOME_UNKNOWN,
                nowEpochMs, current.checkpointRevision,
            )
            val unknownTask = taskStore.transitionTask(
                taskId, AgentTaskStatus.OUTCOME_UNKNOWN, nowEpochMs, unknown.checkpointRevision,
            )
            return@synchronized AgentTaskExecutionResult.OutcomeUnknown(
                unknownTask,
                "The adapter ran, but its exact result could not be durably recorded (${failure.code}). No retry was attempted.",
            )
        }

        when (boundedResult) {
            is AgentTaskDispatchResult.AcceptedUnverified -> {
                val updated = taskStore.transitionStep(
                    taskId, stepId, AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                    nowEpochMs, current.checkpointRevision,
                )
                AgentTaskExecutionResult.AcceptedUnverified(updated, boundedResult.platformResult)
            }
            is AgentTaskDispatchResult.FailedWithoutSideEffect -> {
                val updated = taskStore.transitionStep(
                    taskId, stepId, AgentTaskStepStatus.FAILED,
                    nowEpochMs, current.checkpointRevision,
                )
                val failedTask = taskStore.transitionTask(
                    taskId, AgentTaskStatus.FAILED, nowEpochMs, updated.checkpointRevision,
                )
                AgentTaskExecutionResult.Failed(failedTask, boundedResult.reason)
            }
            null -> {
                val unknown = taskStore.transitionStep(
                    taskId, stepId, AgentTaskStepStatus.OUTCOME_UNKNOWN,
                    nowEpochMs, current.checkpointRevision,
                )
                val unknownTask = taskStore.transitionTask(
                    taskId, AgentTaskStatus.OUTCOME_UNKNOWN, nowEpochMs, unknown.checkpointRevision,
                )
                AgentTaskExecutionResult.OutcomeUnknown(
                    unknownTask,
                    if (timedOutAfterReturn) {
                        "The adapter returned after its bounded timeout. The effect may have occurred. No retry was attempted."
                    } else {
                        "The adapter did not return a trustworthy result. No retry was attempted."
                    },
                )
            }
        }
    }

    fun deny(
        taskId: String,
        stepId: String,
        expectedRevision: Long,
        nowEpochMs: Long,
    ): AgentTaskGraph = synchronized(COORDINATOR_LOCK) {
        val issued = activeCapability ?: reject("APPROVAL_NOT_PENDING")
        if (issued.view.taskId != taskId || issued.view.stepId != stepId) reject("STALE_APPROVAL_UI")
        val graph = currentTask(taskId, expectedRevision)
        if (graph.status !in setOf(AgentTaskStatus.AWAITING_APPROVAL, AgentTaskStatus.RUNNING)) {
            reject("TASK_NOT_AWAITING_APPROVAL")
        }
        val step = graph.steps.firstOrNull { it.id == stepId } ?: reject("TASK_STEP_NOT_FOUND")
        if (step.status != AgentTaskStepStatus.AWAITING_APPROVAL) reject("TASK_STEP_NOT_AWAITING_APPROVAL")
        revokeCapabilitySafely(taskId, stepId)
        activeCapability = null
        val denied = taskStore.transitionStep(
            taskId, stepId, AgentTaskStepStatus.DENIED, nowEpochMs, graph.checkpointRevision,
        )
        taskStore.transitionTask(
            taskId, AgentTaskStatus.CANCELLED, nowEpochMs, denied.checkpointRevision,
        )
    }

    fun cancel(
        taskId: String,
        expectedRevision: Long,
        nowEpochMs: Long,
    ): AgentTaskGraph = synchronized(COORDINATOR_LOCK) {
        var graph = currentTask(taskId, expectedRevision)
        activeCapability?.takeIf { it.view.taskId == taskId }?.let {
            revokeCapabilitySafely(it.view.taskId, it.view.stepId)
            activeCapability = null
        }
        val inFlight = graph.steps.firstOrNull {
            it.status in setOf(
                AgentTaskStepStatus.DISPATCHED,
                AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                AgentTaskStepStatus.OBSERVATION_PENDING,
                AgentTaskStepStatus.OBSERVED,
                AgentTaskStepStatus.VERIFYING,
                AgentTaskStepStatus.INTERRUPTED,
            )
        }
        if (inFlight != null) {
            graph = taskStore.transitionStep(
                taskId, inFlight.id, AgentTaskStepStatus.OUTCOME_UNKNOWN,
                nowEpochMs, graph.checkpointRevision,
            )
            taskStore.transitionTask(
                taskId, AgentTaskStatus.OUTCOME_UNKNOWN, nowEpochMs, graph.checkpointRevision,
            )
        } else {
            val pending = graph.steps.firstOrNull { it.status == AgentTaskStepStatus.AWAITING_APPROVAL }
            if (pending != null) {
                graph = taskStore.transitionStep(
                    taskId, pending.id, AgentTaskStepStatus.CANCELLED,
                    nowEpochMs, graph.checkpointRevision,
                )
            }
            taskStore.transitionTask(
                taskId, AgentTaskStatus.CANCELLED, nowEpochMs, graph.checkpointRevision,
            )
        }
    }

    fun pause(
        taskId: String,
        expectedRevision: Long,
        nowEpochMs: Long,
    ): AgentTaskGraph = synchronized(COORDINATOR_LOCK) {
        var graph = currentTask(taskId, expectedRevision)
        if (graph.status !in setOf(
                AgentTaskStatus.PLANNED,
                AgentTaskStatus.AWAITING_APPROVAL,
                AgentTaskStatus.RUNNING,
            )
        ) reject("TASK_NOT_PAUSABLE")
        if (graph.steps.any {
                it.status in setOf(
                    AgentTaskStepStatus.DISPATCHED,
                    AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                    AgentTaskStepStatus.OBSERVATION_PENDING,
                    AgentTaskStepStatus.OBSERVED,
                    AgentTaskStepStatus.VERIFYING,
                    AgentTaskStepStatus.INTERRUPTED,
                    AgentTaskStepStatus.OUTCOME_UNKNOWN,
                )
            }
        ) reject("TASK_HAS_UNRESOLVED_ACTION_OUTCOME")
        activeCapability?.takeIf { it.view.taskId == taskId }?.let {
            revokeCapabilitySafely(it.view.taskId, it.view.stepId)
            activeCapability = null
        }
        val pending = graph.steps.firstOrNull { it.status == AgentTaskStepStatus.AWAITING_APPROVAL }
        if (pending != null) {
            graph = taskStore.transitionStep(
                taskId, pending.id, AgentTaskStepStatus.QUEUED, nowEpochMs, graph.checkpointRevision,
            )
        }
        taskStore.transitionTask(
            taskId, AgentTaskStatus.PAUSED, nowEpochMs, graph.checkpointRevision,
        )
    }

    fun resume(
        taskId: String,
        expectedRevision: Long,
        nowEpochMs: Long,
    ): AgentTaskGraph = synchronized(COORDINATOR_LOCK) {
        val graph = currentTask(taskId, expectedRevision)
        if (graph.status != AgentTaskStatus.PAUSED) reject("TASK_NOT_PAUSED")
        if (graph.steps.any {
                it.status in setOf(
                    AgentTaskStepStatus.DISPATCHED,
                    AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                    AgentTaskStepStatus.OBSERVATION_PENDING,
                    AgentTaskStepStatus.OBSERVED,
                    AgentTaskStepStatus.VERIFYING,
                    AgentTaskStepStatus.INTERRUPTED,
                    AgentTaskStepStatus.OUTCOME_UNKNOWN,
                )
            }
        ) reject("TASK_HAS_UNRESOLVED_ACTION_OUTCOME")
        taskStore.transitionTask(
            taskId, AgentTaskStatus.RUNNING, nowEpochMs, graph.checkpointRevision,
        )
    }

    fun emergencyStop() {
        // Disarm before acquiring COORDINATOR_LOCK. approve() holds that lock while
        // performing bounded synchronous adapter dispatch, so the stop signal must
        // not wait for the adapter or its main-thread handoff to return.
        ExecutionGate.emergencyStop()
        synchronized(COORDINATOR_LOCK) {
            val issued = activeCapability ?: return@synchronized
            try {
                revokeCapabilitySafely(issued.view.taskId, issued.view.stepId)
                val graph = taskStore.get(issued.view.taskId)
                if (graph != null &&
                    graph.status in setOf(AgentTaskStatus.AWAITING_APPROVAL, AgentTaskStatus.RUNNING) &&
                    graph.steps.any { it.id == issued.view.stepId && it.status == AgentTaskStepStatus.AWAITING_APPROVAL }
                ) {
                    cancelAwaitingApproval(graph, System.currentTimeMillis())
                }
            } finally {
                activeCapability = null
            }
        }
    }

    fun pendingApproval(): AgentTaskApprovalView? = synchronized(COORDINATOR_LOCK) {
        if (capabilityStoreFailureCode != null) null else activeCapability?.view
    }

    private fun revokeCapabilitySafely(taskId: String, stepId: String) {
        try {
            capabilityStore.revoke(taskId, stepId)
        } catch (failure: Exception) {
            capabilityStoreFailureCode =
                (failure as? AgentApprovalCapabilityException)?.code ?: "APPROVAL_STORE_UNAVAILABLE"
            // Dropping the process-only nonce prevents a stale in-memory approval from being reused.
            activeCapability = null
        }
    }

    private fun cancelAwaitingApproval(graph: AgentTaskGraph, nowEpochMs: Long): AgentTaskGraph {
        var updated = graph
        val step = graph.steps.firstOrNull { it.status == AgentTaskStepStatus.AWAITING_APPROVAL }
        if (step != null) {
            updated = taskStore.transitionStep(
                graph.id, step.id, AgentTaskStepStatus.CANCELLED, nowEpochMs, graph.checkpointRevision,
            )
        }
        return taskStore.transitionTask(
            graph.id, AgentTaskStatus.CANCELLED, nowEpochMs, updated.checkpointRevision,
        )
    }

    private fun currentTask(taskId: String, expectedRevision: Long): AgentTaskGraph {
        val graph = taskStore.get(taskId) ?: reject("TASK_NOT_FOUND")
        if (graph.checkpointRevision != expectedRevision) reject("CHECKPOINT_CONFLICT")
        return graph
    }

    private fun ensureNoUnresolvedDeviceAction() {
        val inFlight = setOf(
            AgentTaskStepStatus.DISPATCHED,
            AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
            AgentTaskStepStatus.OBSERVATION_PENDING,
            AgentTaskStepStatus.OBSERVED,
            AgentTaskStepStatus.VERIFYING,
            AgentTaskStepStatus.INTERRUPTED,
            AgentTaskStepStatus.OUTCOME_UNKNOWN,
        )
        val occupied = taskStore.list().any { graph ->
            graph.steps.any { it.status in inFlight }
        }
        if (occupied) reject("UNRESOLVED_DEVICE_ACTION_EXISTS")
    }

    private fun bindingFor(graph: AgentTaskGraph, step: AgentTaskStep) =
        AgentTaskApprovalBinding(
            taskId = graph.id,
            stepId = step.id,
            toolName = step.toolName,
            argumentsDigestSha256 = AgentApprovalCapabilityStore.argumentsDigest(step.arguments),
            targetIdentity = step.targetIdentity,
            checkpointRevision = graph.checkpointRevision,
            processSessionId = processSessionId,
            risk = step.risk,
        )

    private fun reject(code: String): Nothing = throw AgentTaskExecutionCoordinatorException(code)

    private fun monotonicNowMs(): Long = System.nanoTime() / 1_000_000L

    companion object {
        private val COORDINATOR_LOCK = Any()
        // Survives Activity recreation within this process; lost on process death.
        // Raw nonces remain process memory only and are never exposed to UI/model state.
        private var activeCapability: IssuedAgentApprovalCapability? = null

        internal fun resetForTests() {
            synchronized(COORDINATOR_LOCK) { activeCapability = null }
        }
    }
}

class AgentTaskExecutionCoordinatorException(val code: String) : IllegalStateException(code)
