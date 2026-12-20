package com.bochishido.nexus.skydive.agent

import java.security.MessageDigest
import java.util.UUID

/** Lifecycle states are deliberately more expressive than Android intent acceptance. */
enum class AgentTaskStatus {
    PROPOSED,
    PLANNED,
    AWAITING_APPROVAL,
    RUNNING,
    PAUSED,
    INTERRUPTED,
    READY_FOR_REVIEW,
    COMPLETED,
    FAILED,
    CANCELLED,
    OUTCOME_UNKNOWN,
}

enum class AgentTaskStepStatus {
    QUEUED,
    AWAITING_APPROVAL,
    APPROVED,
    DENIED,
    DISPATCHED,
    ACCEPTED_UNVERIFIED,
    OBSERVATION_PENDING,
    OBSERVED,
    VERIFYING,
    VERIFIED,
    FAILED,
    INTERRUPTED,
    OUTCOME_UNKNOWN,
    CANCELLED,
}

enum class AgentTaskRisk {
    READ_ONLY,
    PRIVACY_SENSITIVE_READ,
    LOCAL_WRITE,
    DEVICE_CONTROL,
}

data class AgentTaskBudget(
    val maxSteps: Int = 12,
    val maxToolCalls: Int = 12,
    val maxElapsedMs: Long = 60 * 60 * 1_000L,
)

data class AgentTaskStepPlan(
    val id: String,
    val description: String,
    val acceptanceCriteria: String,
    val toolName: String,
    val arguments: Map<String, String> = emptyMap(),
    val dependsOn: List<String> = emptyList(),
    val timeoutMs: Long = 30_000L,
)

data class AgentTaskGraphInput(
    val objective: String,
    val successCriteria: String,
    val steps: List<AgentTaskStepPlan>,
    val budget: AgentTaskBudget = AgentTaskBudget(),
    val knownLimitations: List<String> = emptyList(),
    val id: String = "nx-${UUID.randomUUID().toString().replace("-", "")}",
)

data class AgentTaskVerificationEvidence(
    val id: String,
    val source: String,
    val target: String,
    val observedAtEpochMs: Long,
    val digestSha256: String,
)

data class AgentTaskStep(
    val id: String,
    val description: String,
    val acceptanceCriteria: String,
    val toolName: String,
    val arguments: Map<String, String>,
    val dependsOn: List<String>,
    val risk: AgentTaskRisk,
    val requiresApproval: Boolean,
    val requiresArmedSession: Boolean,
    val targetIdentity: String,
    val timeoutMs: Long,
    val idempotencyKey: String,
    val approvalFingerprintSha256: String,
    val status: AgentTaskStepStatus = AgentTaskStepStatus.QUEUED,
    val attemptCount: Int = 0,
    /** Native task actions are never automatically replayed in the first executor slice. */
    val maxAttempts: Int = 1,
)

data class AgentTaskGraph(
    val schema: String,
    val id: String,
    val objective: String,
    val successCriteria: String,
    val status: AgentTaskStatus,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deadlineAtEpochMs: Long,
    val budget: AgentTaskBudget,
    val toolCallsUsed: Int,
    val cancellationRequested: Boolean,
    val checkpointRevision: Long,
    val verificationEvidence: List<AgentTaskVerificationEvidence>,
    val knownLimitations: List<String>,
    val steps: List<AgentTaskStep>,
)

class AgentTaskGraphException(val code: String) : IllegalArgumentException(code)

/**
 * Native graph contract for Android-local tasks.
 *
 * The cloud Agent Runtime remains authoritative for NEXUS Core runs. This policy
 * is a Kotlin boundary for the smaller, Android-only tool registry: it validates
 * proposals and computes dependency-ready approval candidates, but cannot execute
 * tools, approve operations, persist tasks, or bypass the Android ExecutionGate.
 */
object AgentTaskGraphPolicy {
    const val SCHEMA = "nexus-android-agent-task-graph-1.0"
    const val MAX_STEPS = 12
    const val MAX_TOOL_CALLS = 20
    const val MAX_OBJECTIVE_CHARS = 2_000
    const val MAX_STEP_DESCRIPTION_CHARS = 180
    const val MAX_ACCEPTANCE_CHARS = 400
    const val MAX_ARGUMENT_CHARS = 2_048
    const val MAX_TIMEOUT_MS = 120_000L
    const val MAX_KNOWN_LIMITATIONS = 8
    const val MAX_LIMITATION_CHARS = 200

    private val taskIdPattern = Regex("[A-Za-z0-9_-]{5,64}")
    // Observation tools do not yet carry an immutable observation/target version.
    // Exclude them until M1.5 can bind approvals to a fresh observation reference.
    private val taskToolAllowlist = setOf("get_skydive_status", "open_installed_app")
    private val stepIdPattern = Regex("[a-z][a-z0-9-]{1,39}")
    private val digestPattern = Regex("[a-f0-9]{64}")

    fun create(input: AgentTaskGraphInput, nowEpochMs: Long): AgentTaskGraph {
        requireCode(nowEpochMs >= 0L, "INVALID_TIMESTAMP")
        requireCode(taskIdPattern.matches(input.id), "INVALID_TASK_ID")
        requireCode(input.objective.trim().length in 8..MAX_OBJECTIVE_CHARS, "OBJECTIVE_LENGTH")
        requireCode(input.successCriteria.trim().length in 8..1_000, "SUCCESS_CRITERIA_LENGTH")
        validateBudget(input.budget)
        requireCode(input.steps.isNotEmpty() && input.steps.size <= MAX_STEPS, "PLAN_STEP_COUNT")
        requireCode(input.steps.size <= input.budget.maxSteps, "PLAN_EXCEEDS_STEP_BUDGET")
        requireCode(input.knownLimitations.size <= MAX_KNOWN_LIMITATIONS, "TOO_MANY_LIMITATIONS")
        requireCode(input.knownLimitations.all { it.isNotBlank() && it.length <= MAX_LIMITATION_CHARS }, "INVALID_LIMITATION")

        val ids = HashSet<String>()
        val steps = input.steps.map { plan ->
            requireCode(stepIdPattern.matches(plan.id) && ids.add(plan.id), "INVALID_OR_DUPLICATE_STEP_ID")
            requireCode(plan.description.isNotBlank() && plan.description.length <= MAX_STEP_DESCRIPTION_CHARS, "INVALID_STEP_DESCRIPTION")
            requireCode(plan.acceptanceCriteria.trim().length in 8..MAX_ACCEPTANCE_CHARS, "INVALID_ACCEPTANCE_CRITERIA")
            requireCode(plan.timeoutMs in 1_000L..MAX_TIMEOUT_MS, "STEP_TIMEOUT_OUT_OF_RANGE")
            requireCode(plan.timeoutMs <= input.budget.maxElapsedMs, "STEP_TIMEOUT_EXCEEDS_TASK_BUDGET")
            requireCode(plan.arguments.entries.sumOf { it.key.length + it.value.length } <= MAX_ARGUMENT_CHARS, "TOOL_ARGUMENTS_TOO_LARGE")

            requireCode(plan.toolName in taskToolAllowlist, "TASK_TOOL_NOT_TASK_SAFE")
            val parsed = AgentToolPolicy.parse(plan.toolName, plan.arguments)
                ?: throw AgentTaskGraphException("TOOL_NOT_REGISTERED_OR_ARGUMENTS_INVALID")
            val safeArguments = parsed.arguments.toMap()
            val risk = riskFor(plan.toolName)
            val target = targetFor(plan.toolName, safeArguments)
            AgentTaskStep(
                id = plan.id,
                description = plan.description.trim(),
                acceptanceCriteria = plan.acceptanceCriteria.trim(),
                toolName = plan.toolName,
                arguments = safeArguments,
                dependsOn = plan.dependsOn.toList(),
                risk = risk,
                // Every native action requires its own approval, including read-only observations.
                requiresApproval = true,
                requiresArmedSession = parsed.requiresArmedSession,
                targetIdentity = target,
                timeoutMs = plan.timeoutMs,
                idempotencyKey = "${input.id}:${plan.id}",
                approvalFingerprintSha256 = approvalFingerprint(input.id, plan.id, plan.toolName, target, safeArguments),
            )
        }

        val stepIds = steps.mapTo(HashSet()) { it.id }
        for (step in steps) {
            requireCode(step.dependsOn.size == step.dependsOn.toSet().size, "DUPLICATE_DEPENDENCY")
            requireCode(step.id !in step.dependsOn, "SELF_DEPENDENCY")
            requireCode(step.dependsOn.all { it in stepIds }, "INVALID_DEPENDENCY_REFERENCE")
        }
        rejectCycles(steps)

        val deadline = try {
            Math.addExact(nowEpochMs, input.budget.maxElapsedMs)
        } catch (_: ArithmeticException) {
            throw AgentTaskGraphException("DEADLINE_OVERFLOW")
        }

        val graph = AgentTaskGraph(
            schema = SCHEMA,
            id = input.id,
            objective = input.objective.trim(),
            successCriteria = input.successCriteria.trim(),
            status = AgentTaskStatus.PROPOSED,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
            deadlineAtEpochMs = deadline,
            budget = input.budget.copy(),
            toolCallsUsed = 0,
            cancellationRequested = false,
            checkpointRevision = 1L,
            verificationEvidence = emptyList(),
            knownLimitations = input.knownLimitations.map { it.trim() },
            steps = steps,
        )
        validate(graph)?.let { throw AgentTaskGraphException(it) }
        return graph
    }

    /** Returns null only for a graph that passes all structural and policy checks. */
    fun validate(graph: AgentTaskGraph): String? {
        if (graph.schema != SCHEMA) return "UNSUPPORTED_SCHEMA"
        if (graph.id.isBlank()) return "INVALID_TASK_ID"
        if (!taskIdPattern.matches(graph.id)) return "INVALID_TASK_ID"
        if (graph.objective.trim().length !in 8..MAX_OBJECTIVE_CHARS) return "OBJECTIVE_LENGTH"
        if (graph.successCriteria.trim().length !in 8..1_000) return "SUCCESS_CRITERIA_LENGTH"
        if (graph.createdAtEpochMs < 0L || graph.updatedAtEpochMs < graph.createdAtEpochMs ||
            graph.deadlineAtEpochMs <= graph.createdAtEpochMs) return "INVALID_TIMESTAMP"
        if (graph.checkpointRevision < 1L || graph.toolCallsUsed !in 0..graph.budget.maxToolCalls) return "INVALID_GRAPH_STATE"
        try {
            validateBudget(graph.budget)
            if (Math.addExact(graph.createdAtEpochMs, graph.budget.maxElapsedMs) != graph.deadlineAtEpochMs) return "INVALID_DEADLINE"
        } catch (error: AgentTaskGraphException) {
            return error.code
        } catch (_: ArithmeticException) {
            return "DEADLINE_OVERFLOW"
        }
        if (graph.steps.isEmpty() || graph.steps.size > MAX_STEPS || graph.steps.size > graph.budget.maxSteps) return "PLAN_STEP_COUNT"
        if (graph.knownLimitations.size > MAX_KNOWN_LIMITATIONS || graph.knownLimitations.any { it.isBlank() || it.length > MAX_LIMITATION_CHARS }) return "INVALID_LIMITATION"
        val evidenceIds = graph.verificationEvidence.map { it.id }
        if (evidenceIds.size > MAX_STEPS || evidenceIds.size != evidenceIds.toSet().size ||
            graph.verificationEvidence.any {
                !stepIdPattern.matches(it.id) || it.source.isBlank() || it.source.length > 80 ||
                    it.target.isBlank() || it.target.length > 240 || it.observedAtEpochMs < graph.createdAtEpochMs ||
                    it.observedAtEpochMs > graph.updatedAtEpochMs || !digestPattern.matches(it.digestSha256)
            }) return "INVALID_VERIFICATION_EVIDENCE"

        if (graph.status in setOf(AgentTaskStatus.READY_FOR_REVIEW, AgentTaskStatus.COMPLETED) &&
            graph.steps.any { it.status != AgentTaskStepStatus.VERIFIED }) return "TASK_REVIEW_REQUIRES_VERIFIED_STEPS"
        if (graph.status == AgentTaskStatus.COMPLETED && graph.cancellationRequested) return "COMPLETED_TASK_WAS_CANCELLED"
        val ids = graph.steps.map { it.id }
        if (evidenceIds.any { it !in ids }) return "INVALID_VERIFICATION_EVIDENCE"
        if (graph.cancellationRequested && graph.status != AgentTaskStatus.CANCELLED) return "CANCELLATION_FLAG_STATE_MISMATCH"

        val approvalPendingCount = graph.steps.count { it.status == AgentTaskStepStatus.AWAITING_APPROVAL }
        if (approvalPendingCount > 1) return "MULTIPLE_PENDING_APPROVALS"
        val unresolvedStatuses = setOf(
            AgentTaskStepStatus.DISPATCHED,
            AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
            AgentTaskStepStatus.OBSERVATION_PENDING,
            AgentTaskStepStatus.OBSERVED,
            AgentTaskStepStatus.VERIFYING,
            AgentTaskStepStatus.INTERRUPTED,
            AgentTaskStepStatus.OUTCOME_UNKNOWN,
        )
        if (graph.steps.count { it.status in unresolvedStatuses } > 1) return "MULTIPLE_UNRESOLVED_STEPS"
        if (graph.status in setOf(AgentTaskStatus.FAILED, AgentTaskStatus.CANCELLED) &&
            graph.steps.any { it.status in unresolvedStatuses }) return "TERMINAL_TASK_HAS_UNRESOLVED_STEP"
        if (graph.status == AgentTaskStatus.OUTCOME_UNKNOWN) {
            if (graph.steps.none { it.status == AgentTaskStepStatus.OUTCOME_UNKNOWN }) return "TASK_UNKNOWN_REQUIRES_UNKNOWN_STEP"
            if (graph.steps.any {
                    it.status in setOf(
                        AgentTaskStepStatus.DISPATCHED,
                        AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                        AgentTaskStepStatus.OBSERVATION_PENDING,
                        AgentTaskStepStatus.OBSERVED,
                        AgentTaskStepStatus.VERIFYING,
                        AgentTaskStepStatus.INTERRUPTED,
                    )
                }) return "TASK_HAS_UNRECONCILED_IN_FLIGHT_STEP"
        }
        if (graph.status in setOf(
                AgentTaskStatus.PROPOSED,
                AgentTaskStatus.PLANNED,
                AgentTaskStatus.AWAITING_APPROVAL,
            ) && graph.steps.any {
                it.status in setOf(
                    AgentTaskStepStatus.DISPATCHED,
                    AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                    AgentTaskStepStatus.OBSERVATION_PENDING,
                    AgentTaskStepStatus.OBSERVED,
                    AgentTaskStepStatus.VERIFYING,
                    AgentTaskStepStatus.INTERRUPTED,
                    AgentTaskStepStatus.OUTCOME_UNKNOWN,
                )
            }) return "TASK_STATE_PRECEDES_STEP_STATE"

        if (ids.any { !stepIdPattern.matches(it) } || ids.size != ids.toSet().size) return "INVALID_OR_DUPLICATE_STEP_ID"
        for (step in graph.steps.filter { it.status == AgentTaskStepStatus.VERIFIED }) {
            val proof = graph.verificationEvidence.firstOrNull { it.id == step.id }
                ?: return "VERIFIED_STEP_EVIDENCE_MISSING"
            if (proof.target != step.targetIdentity) return "VERIFIED_STEP_TARGET_MISMATCH"
        }

        val idSet = ids.toSet()
        for (step in graph.steps) {
            if (step.description.isBlank() || step.description.length > MAX_STEP_DESCRIPTION_CHARS) return "INVALID_STEP_DESCRIPTION"
            if (step.acceptanceCriteria.trim().length !in 8..MAX_ACCEPTANCE_CHARS) return "INVALID_ACCEPTANCE_CRITERIA"
            if (step.timeoutMs !in 1_000L..MAX_TIMEOUT_MS || step.timeoutMs > graph.budget.maxElapsedMs) return "STEP_TIMEOUT_OUT_OF_RANGE"
            if (step.attemptCount !in 0..step.maxAttempts || step.maxAttempts != 1) return "INVALID_ATTEMPT_POLICY"
            if (!step.requiresApproval) return "STEP_APPROVAL_REQUIRED"
            if (step.dependsOn.size != step.dependsOn.toSet().size) return "DUPLICATE_DEPENDENCY"
            if (step.id in step.dependsOn) return "SELF_DEPENDENCY"
            if (step.dependsOn.any { it !in idSet }) return "INVALID_DEPENDENCY_REFERENCE"
            if (step.arguments.entries.sumOf { it.key.length + it.value.length } > MAX_ARGUMENT_CHARS) return "TOOL_ARGUMENTS_TOO_LARGE"
            if (step.toolName !in taskToolAllowlist) return "TASK_TOOL_NOT_TASK_SAFE"
            val parsed = AgentToolPolicy.parse(step.toolName, step.arguments)
                ?: return "TOOL_NOT_REGISTERED_OR_ARGUMENTS_INVALID"
            val normalizedArguments = parsed.arguments
            if (normalizedArguments != step.arguments) return "TOOL_ARGUMENTS_NOT_CANONICAL"
            if (step.risk != riskFor(step.toolName)) return "TOOL_RISK_MISMATCH"
            if (step.requiresArmedSession != parsed.requiresArmedSession) return "TOOL_SESSION_GATE_MISMATCH"
            if (step.targetIdentity != targetFor(step.toolName, step.arguments)) return "TOOL_TARGET_MISMATCH"
            if (step.idempotencyKey != "${graph.id}:${step.id}") return "IDEMPOTENCY_KEY_MISMATCH"
            val expectedFingerprint = approvalFingerprint(graph.id, step.id, step.toolName, step.targetIdentity, step.arguments)
            if (step.approvalFingerprintSha256 != expectedFingerprint) return "APPROVAL_BINDING_MISMATCH"
        }
        return if (hasCycle(graph.steps)) "PLAN_DEPENDENCY_CYCLE" else null
    }

    /**
     * Returns the next topologically-ready step for an individual approval request.
     * This is not dispatch permission; every step still requires a separate UI decision.
     */
    fun nextStepReadyForApproval(graph: AgentTaskGraph, nowEpochMs: Long): AgentTaskStep? {
        if (validate(graph) != null) return null
        if (graph.cancellationRequested || nowEpochMs < graph.createdAtEpochMs || nowEpochMs >= graph.deadlineAtEpochMs) return null
        if (graph.toolCallsUsed >= graph.budget.maxToolCalls) return null
        if (graph.status !in setOf(AgentTaskStatus.PLANNED, AgentTaskStatus.RUNNING)) return null
        // The first native execution slice is intentionally serial. Never surface
        // a second approval candidate while any step has an unresolved outcome.
        if (graph.steps.any { it.status !in setOf(AgentTaskStepStatus.QUEUED, AgentTaskStepStatus.VERIFIED) }) return null
        val verified = graph.steps.asSequence()
            .filter { it.status == AgentTaskStepStatus.VERIFIED }
            .map { it.id }
            .toSet()
        return graph.steps.firstOrNull { step ->
            step.status == AgentTaskStepStatus.QUEUED && step.dependsOn.all { dependency -> dependency in verified }
        }
    }

    /** Approval is bound to task, step, tool, canonical target and exact normalized arguments. */
    fun approvalBindingMatches(graph: AgentTaskGraph, stepId: String, arguments: Map<String, String>): Boolean {
        if (validate(graph) != null) return false
        val step = graph.steps.firstOrNull { it.id == stepId } ?: return false
        if (step.toolName !in taskToolAllowlist) return false
        val parsed = AgentToolPolicy.parse(step.toolName, arguments) ?: return false
        val normalized = parsed.arguments
        if (normalized != arguments) return false
        val target = targetFor(step.toolName, normalized)
        return target == step.targetIdentity &&
            approvalFingerprint(graph.id, step.id, step.toolName, target, normalized) == step.approvalFingerprintSha256
    }


    fun canTransitionTask(from: AgentTaskStatus, to: AgentTaskStatus): Boolean {
        if (to == AgentTaskStatus.CANCELLED) {
            return from !in setOf(AgentTaskStatus.COMPLETED, AgentTaskStatus.FAILED, AgentTaskStatus.CANCELLED)
        }
        return when (from) {
            AgentTaskStatus.PROPOSED -> to == AgentTaskStatus.PLANNED
            AgentTaskStatus.PLANNED -> to in setOf(AgentTaskStatus.AWAITING_APPROVAL, AgentTaskStatus.PAUSED, AgentTaskStatus.FAILED)
            AgentTaskStatus.AWAITING_APPROVAL -> to in setOf(AgentTaskStatus.PLANNED, AgentTaskStatus.RUNNING, AgentTaskStatus.PAUSED, AgentTaskStatus.FAILED)
            AgentTaskStatus.RUNNING -> to in setOf(
                AgentTaskStatus.AWAITING_APPROVAL, AgentTaskStatus.PAUSED,
                AgentTaskStatus.INTERRUPTED, AgentTaskStatus.READY_FOR_REVIEW,
                AgentTaskStatus.FAILED, AgentTaskStatus.OUTCOME_UNKNOWN,
            )
            AgentTaskStatus.PAUSED -> to in setOf(AgentTaskStatus.RUNNING, AgentTaskStatus.FAILED, AgentTaskStatus.OUTCOME_UNKNOWN)
            AgentTaskStatus.INTERRUPTED -> to in setOf(AgentTaskStatus.OUTCOME_UNKNOWN, AgentTaskStatus.FAILED)
            AgentTaskStatus.READY_FOR_REVIEW -> to in setOf(AgentTaskStatus.COMPLETED, AgentTaskStatus.FAILED)
            AgentTaskStatus.OUTCOME_UNKNOWN -> to == AgentTaskStatus.FAILED
            AgentTaskStatus.COMPLETED, AgentTaskStatus.FAILED, AgentTaskStatus.CANCELLED -> false
        }
    }

    fun canTransitionStep(from: AgentTaskStepStatus, to: AgentTaskStepStatus): Boolean {
        if (to == AgentTaskStepStatus.CANCELLED) {
            return from in setOf(
                AgentTaskStepStatus.QUEUED,
                AgentTaskStepStatus.AWAITING_APPROVAL,
                AgentTaskStepStatus.APPROVED,
                AgentTaskStepStatus.OBSERVATION_PENDING,
                AgentTaskStepStatus.OBSERVED,
                AgentTaskStepStatus.VERIFYING,
            )
        }
        return when (from) {
            AgentTaskStepStatus.QUEUED -> to == AgentTaskStepStatus.AWAITING_APPROVAL
            AgentTaskStepStatus.AWAITING_APPROVAL -> to in setOf(AgentTaskStepStatus.QUEUED, AgentTaskStepStatus.APPROVED, AgentTaskStepStatus.DENIED)
            AgentTaskStepStatus.APPROVED -> to == AgentTaskStepStatus.DISPATCHED
            AgentTaskStepStatus.DISPATCHED -> to in setOf(
                AgentTaskStepStatus.ACCEPTED_UNVERIFIED, AgentTaskStepStatus.OBSERVATION_PENDING,
                AgentTaskStepStatus.OBSERVED, AgentTaskStepStatus.FAILED,
                AgentTaskStepStatus.INTERRUPTED, AgentTaskStepStatus.OUTCOME_UNKNOWN,
            )
            AgentTaskStepStatus.ACCEPTED_UNVERIFIED -> to in setOf(
                AgentTaskStepStatus.OBSERVATION_PENDING, AgentTaskStepStatus.OUTCOME_UNKNOWN,
                AgentTaskStepStatus.FAILED,
            )
            AgentTaskStepStatus.OBSERVATION_PENDING -> to in setOf(
                AgentTaskStepStatus.OBSERVED, AgentTaskStepStatus.OUTCOME_UNKNOWN,
            )
            AgentTaskStepStatus.OBSERVED -> to in setOf(AgentTaskStepStatus.VERIFYING, AgentTaskStepStatus.OUTCOME_UNKNOWN)
            AgentTaskStepStatus.VERIFYING -> to in setOf(
                AgentTaskStepStatus.VERIFIED, AgentTaskStepStatus.FAILED, AgentTaskStepStatus.OUTCOME_UNKNOWN,
            )
            AgentTaskStepStatus.INTERRUPTED -> to == AgentTaskStepStatus.OUTCOME_UNKNOWN
            AgentTaskStepStatus.OUTCOME_UNKNOWN -> to == AgentTaskStepStatus.FAILED
            AgentTaskStepStatus.VERIFIED, AgentTaskStepStatus.FAILED, AgentTaskStepStatus.DENIED, AgentTaskStepStatus.CANCELLED -> false
        }
    }

    /**
     * Applies one deterministic task-state transition using optimistic checkpoint revision.
     * This records lifecycle state only; it is not an approval token or permission to dispatch.
     */
    fun transitionTask(
        graph: AgentTaskGraph,
        next: AgentTaskStatus,
        nowEpochMs: Long,
        expectedRevision: Long,
        userAcceptedCompletion: Boolean = false,
    ): AgentTaskGraph {
        validate(graph)?.let { throw AgentTaskGraphException(it) }
        requireCode(expectedRevision == graph.checkpointRevision, "STALE_CHECKPOINT_REVISION")
        requireCode(nowEpochMs >= graph.updatedAtEpochMs, "TASK_TIMESTAMP_REGRESSION")
        requireCode(canTransitionTask(graph.status, next), "TASK_TRANSITION_NOT_ALLOWED")
        requireCode(userAcceptedCompletion == (next == AgentTaskStatus.COMPLETED), "EXPLICIT_COMPLETION_REVIEW_REQUIRED")
        if (nowEpochMs >= graph.deadlineAtEpochMs) {
            requireCode(next in setOf(AgentTaskStatus.FAILED, AgentTaskStatus.CANCELLED, AgentTaskStatus.OUTCOME_UNKNOWN), "TASK_DEADLINE_EXCEEDED")
        }
        val uncertainSteps = setOf(
            AgentTaskStepStatus.DISPATCHED,
            AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
            AgentTaskStepStatus.OBSERVATION_PENDING,
            AgentTaskStepStatus.INTERRUPTED,
            AgentTaskStepStatus.OUTCOME_UNKNOWN,
        )
        if (next == AgentTaskStatus.CANCELLED || next == AgentTaskStatus.FAILED) {
            requireCode(graph.steps.none { it.status in uncertainSteps }, "TASK_HAS_UNRESOLVED_ACTION_OUTCOME")
        }
        if (next == AgentTaskStatus.OUTCOME_UNKNOWN) {
            requireCode(graph.steps.any { it.status == AgentTaskStepStatus.OUTCOME_UNKNOWN }, "TASK_UNKNOWN_REQUIRES_UNKNOWN_STEP")
            requireCode(graph.steps.none {
                it.status in setOf(AgentTaskStepStatus.DISPATCHED, AgentTaskStepStatus.ACCEPTED_UNVERIFIED, AgentTaskStepStatus.INTERRUPTED)
            }, "TASK_HAS_UNRECONCILED_IN_FLIGHT_STEP")
        }
        if (next == AgentTaskStatus.READY_FOR_REVIEW || next == AgentTaskStatus.COMPLETED) {
            requireCode(graph.steps.all { it.status == AgentTaskStepStatus.VERIFIED }, "TASK_REVIEW_REQUIRES_VERIFIED_STEPS")
        }
        val nextRevision = try {
            Math.addExact(graph.checkpointRevision, 1L)
        } catch (_: ArithmeticException) {
            throw AgentTaskGraphException("CHECKPOINT_REVISION_OVERFLOW")
        }
        val updated = graph.copy(
            status = next,
            updatedAtEpochMs = nowEpochMs,
            cancellationRequested = graph.cancellationRequested || next == AgentTaskStatus.CANCELLED,
            checkpointRevision = nextRevision,
        )
        validate(updated)?.let { throw AgentTaskGraphException(it) }
        return updated
    }

    /**
     * Applies one step-state transition. DISPATCHED consumes a call before the host
     * can perform a side effect. VERIFIED requires fresh, step/target-bound evidence.
     * A host must still independently enforce ExecutionGate and durable approval.
     */
    fun transitionStep(
        graph: AgentTaskGraph,
        stepId: String,
        next: AgentTaskStepStatus,
        nowEpochMs: Long,
        expectedRevision: Long,
        evidence: AgentTaskVerificationEvidence? = null,
    ): AgentTaskGraph {
        validate(graph)?.let { throw AgentTaskGraphException(it) }
        requireCode(expectedRevision == graph.checkpointRevision, "STALE_CHECKPOINT_REVISION")
        requireCode(nowEpochMs >= graph.updatedAtEpochMs, "STEP_TIMESTAMP_REGRESSION")
        val index = graph.steps.indexOfFirst { it.id == stepId }
        requireCode(index >= 0, "STEP_NOT_FOUND")
        val step = graph.steps[index]
        requireCode(canTransitionStep(step.status, next), "STEP_TRANSITION_NOT_ALLOWED")
        requireCode(evidence == null || next == AgentTaskStepStatus.VERIFIED, "UNEXPECTED_VERIFICATION_EVIDENCE")
        if (nowEpochMs >= graph.deadlineAtEpochMs) {
            requireCode(next in setOf(AgentTaskStepStatus.FAILED, AgentTaskStepStatus.INTERRUPTED, AgentTaskStepStatus.OUTCOME_UNKNOWN, AgentTaskStepStatus.CANCELLED), "TASK_DEADLINE_EXCEEDED")
        }
        var callsUsed = graph.toolCallsUsed
        var attemptCount = step.attemptCount
        if (next == AgentTaskStepStatus.DISPATCHED) {
            requireCode(graph.status == AgentTaskStatus.RUNNING, "TASK_NOT_RUNNING")
            requireCode(step.dependsOn.all { dependencyId ->
                graph.steps.firstOrNull { it.id == dependencyId }?.status == AgentTaskStepStatus.VERIFIED
            }, "DEPENDENCY_NOT_VERIFIED")
            val unresolved = setOf(
                AgentTaskStepStatus.DISPATCHED,
                AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                AgentTaskStepStatus.OBSERVATION_PENDING,
                AgentTaskStepStatus.OBSERVED,
                AgentTaskStepStatus.VERIFYING,
                AgentTaskStepStatus.INTERRUPTED,
                AgentTaskStepStatus.OUTCOME_UNKNOWN,
            )
            requireCode(graph.steps.none { it.id != step.id && it.status in unresolved }, "TASK_STEP_ALREADY_IN_FLIGHT")
            requireCode(step.attemptCount < step.maxAttempts, "STEP_ATTEMPTS_EXHAUSTED")
            requireCode(graph.toolCallsUsed < graph.budget.maxToolCalls, "TOOL_CALL_BUDGET_EXCEEDED")
            attemptCount += 1
            callsUsed += 1
        }
        var updatedEvidence = graph.verificationEvidence
        if (next == AgentTaskStepStatus.VERIFIED) {
            val supplied = evidence ?: throw AgentTaskGraphException("VERIFICATION_EVIDENCE_REQUIRED")
            requireCode(supplied.id == step.id, "VERIFICATION_STEP_MISMATCH")
            requireCode(supplied.target == step.targetIdentity, "VERIFICATION_TARGET_MISMATCH")
            requireCode(supplied.source.isNotBlank() && supplied.source.length <= 80, "INVALID_VERIFICATION_SOURCE")
            requireCode(supplied.observedAtEpochMs in graph.createdAtEpochMs..nowEpochMs, "STALE_VERIFICATION_EVIDENCE")
            requireCode(supplied.digestSha256.matches(digestPattern), "INVALID_VERIFICATION_DIGEST")
            updatedEvidence = graph.verificationEvidence.filterNot { it.id == step.id } + supplied
        }
        val updatedSteps = graph.steps.toMutableList().also { steps ->
            steps[index] = step.copy(status = next, attemptCount = attemptCount)
        }
        val nextRevision = try {
            Math.addExact(graph.checkpointRevision, 1L)
        } catch (_: ArithmeticException) {
            throw AgentTaskGraphException("CHECKPOINT_REVISION_OVERFLOW")
        }
        val updated = graph.copy(
            updatedAtEpochMs = nowEpochMs,
            toolCallsUsed = callsUsed,
            checkpointRevision = nextRevision,
            verificationEvidence = updatedEvidence,
            steps = updatedSteps,
        )
        validate(updated)?.let { throw AgentTaskGraphException(it) }
        return updated
    }

    private fun validateBudget(budget: AgentTaskBudget) {
        requireCode(budget.maxSteps in 1..MAX_STEPS, "BUDGET_STEPS_OUT_OF_RANGE")
        requireCode(budget.maxToolCalls in 1..MAX_TOOL_CALLS, "BUDGET_TOOL_CALLS_OUT_OF_RANGE")
        requireCode(budget.maxElapsedMs in 1_000L..86_400_000L, "BUDGET_ELAPSED_OUT_OF_RANGE")
    }

    private fun riskFor(toolName: String): AgentTaskRisk = when (toolName) {
        "get_skydive_status" -> AgentTaskRisk.READ_ONLY
        "open_installed_app" -> AgentTaskRisk.DEVICE_CONTROL
        else -> throw AgentTaskGraphException("TOOL_NOT_REGISTERED")
    }

    private fun targetFor(toolName: String, arguments: Map<String, String>): String = when (toolName) {
        "open_installed_app" -> arguments["package_name"] ?: throw AgentTaskGraphException("TOOL_TARGET_REQUIRED")
        "get_skydive_status" -> "device-runtime"
        else -> throw AgentTaskGraphException("TOOL_NOT_REGISTERED")
    }

    private fun approvalFingerprint(
        taskId: String,
        stepId: String,
        toolName: String,
        target: String,
        arguments: Map<String, String>,
    ): String {
        val canonicalArguments = arguments.toSortedMap().entries.joinToString("&") { (key, value) ->
            "${key.length}:$key${value.length}:$value"
        }
        val material = listOf(taskId, stepId, toolName, target, canonicalArguments).joinToString("\n")
        val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun rejectCycles(steps: List<AgentTaskStep>) {
        if (hasCycle(steps)) throw AgentTaskGraphException("PLAN_DEPENDENCY_CYCLE")
    }

    private fun hasCycle(steps: List<AgentTaskStep>): Boolean {
        val byId = steps.associateBy { it.id }
        val visiting = HashSet<String>()
        val visited = HashSet<String>()
        fun visit(id: String): Boolean {
            if (id in visiting) return true
            if (id in visited) return false
            visiting += id
            byId[id]?.dependsOn?.forEach { dependency ->
                if (visit(dependency)) return true
            }
            visiting -= id
            visited += id
            return false
        }
        return steps.any { visit(it.id) }
    }

    private fun requireCode(condition: Boolean, code: String) {
        if (!condition) throw AgentTaskGraphException(code)
    }
}
