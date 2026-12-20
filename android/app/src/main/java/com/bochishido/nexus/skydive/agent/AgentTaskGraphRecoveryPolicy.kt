package com.bochishido.nexus.skydive.agent

/**
 * Conservative process-death reconciliation for native task graphs.
 *
 * The process-session boundary is owned by AgentTaskGraphStore. This policy is
 * invoked only when a persisted snapshot belongs to a different app process.
 * It never dispatches or retries an operation.
 */
object AgentTaskGraphRecoveryPolicy {
    fun reconcileAfterProcessRestart(
        graph: AgentTaskGraph,
        nowEpochMs: Long,
    ): AgentTaskGraph {
        AgentTaskGraphPolicy.validate(graph)?.let {
            throw AgentTaskGraphException("INVALID_RECOVERY_CHECKPOINT:$it")
        }
        require(nowEpochMs >= graph.updatedAtEpochMs) {
            "Recovery time must not precede the last durable checkpoint."
        }
        if (graph.status in setOf(
                AgentTaskStatus.COMPLETED,
                AgentTaskStatus.FAILED,
                AgentTaskStatus.CANCELLED,
            )
        ) return graph

        var recovered = graph
        // Persisted approval is not a replayable capability after process death.
        // Dispatch without a durable result and accepted-but-unverified work are uncertain.
        for (step in graph.steps) {
            val next = when (step.status) {
                AgentTaskStepStatus.QUEUED -> if (graph.status == AgentTaskStatus.PAUSED) {
                    null // A user-paused, never-dispatched step remains safely resumable.
                } else {
                    AgentTaskStepStatus.CANCELLED
                }

                AgentTaskStepStatus.AWAITING_APPROVAL,
                AgentTaskStepStatus.APPROVED,
                AgentTaskStepStatus.OBSERVATION_PENDING -> AgentTaskStepStatus.CANCELLED

                AgentTaskStepStatus.DISPATCHED,
                AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                AgentTaskStepStatus.OBSERVED,
                AgentTaskStepStatus.VERIFYING,
                AgentTaskStepStatus.INTERRUPTED -> AgentTaskStepStatus.OUTCOME_UNKNOWN

                AgentTaskStepStatus.VERIFIED,
                AgentTaskStepStatus.DENIED,
                AgentTaskStepStatus.FAILED,
                AgentTaskStepStatus.OUTCOME_UNKNOWN,
                AgentTaskStepStatus.CANCELLED -> null
            }
            if (next != null) {
                recovered = AgentTaskGraphPolicy.transitionStep(
                    graph = recovered,
                    stepId = step.id,
                    next = next,
                    nowEpochMs = nowEpochMs,
                    expectedRevision = recovered.checkpointRevision,
                )
            }
        }

        val hasUnknown = recovered.steps.any { it.status == AgentTaskStepStatus.OUTCOME_UNKNOWN }
        val hasFailed = recovered.steps.any { it.status == AgentTaskStepStatus.FAILED }
        val hasDenied = recovered.steps.any { it.status == AgentTaskStepStatus.DENIED }
        val allVerified = recovered.steps.all { it.status == AgentTaskStepStatus.VERIFIED }

        val nextTaskStatus = when (recovered.status) {
            AgentTaskStatus.COMPLETED,
            AgentTaskStatus.FAILED,
            AgentTaskStatus.CANCELLED,
            AgentTaskStatus.READY_FOR_REVIEW,
            AgentTaskStatus.OUTCOME_UNKNOWN -> null

            AgentTaskStatus.PAUSED -> when {
                hasUnknown -> AgentTaskStatus.OUTCOME_UNKNOWN
                hasFailed -> AgentTaskStatus.FAILED
                allVerified -> null // Preserve the user pause while awaiting completion review.
                graph.steps.any {
                    it.status in setOf(
                        AgentTaskStepStatus.AWAITING_APPROVAL,
                        AgentTaskStepStatus.APPROVED,
                        AgentTaskStepStatus.OBSERVATION_PENDING,
                        AgentTaskStepStatus.DENIED,
                    )
                } -> AgentTaskStatus.CANCELLED // A required approval/observation was invalidated.
                recovered.steps.any { it.status == AgentTaskStepStatus.QUEUED } -> null
                else -> AgentTaskStatus.CANCELLED
            }

            AgentTaskStatus.INTERRUPTED -> if (hasUnknown) {
                AgentTaskStatus.OUTCOME_UNKNOWN
            } else {
                AgentTaskStatus.FAILED
            }

            AgentTaskStatus.RUNNING -> when {
                hasUnknown -> AgentTaskStatus.OUTCOME_UNKNOWN
                hasFailed -> AgentTaskStatus.FAILED
                allVerified -> AgentTaskStatus.READY_FOR_REVIEW
                hasDenied -> AgentTaskStatus.CANCELLED
                else -> AgentTaskStatus.CANCELLED
            }

            AgentTaskStatus.PROPOSED,
            AgentTaskStatus.PLANNED,
            AgentTaskStatus.AWAITING_APPROVAL -> AgentTaskStatus.CANCELLED
        }

        if (nextTaskStatus != null && nextTaskStatus != recovered.status) {
            recovered = AgentTaskGraphPolicy.transitionTask(
                graph = recovered,
                next = nextTaskStatus,
                nowEpochMs = nowEpochMs,
                expectedRevision = recovered.checkpointRevision,
            )
        }
        AgentTaskGraphPolicy.validate(recovered)?.let {
            throw AgentTaskGraphException("RECOVERED_CHECKPOINT_INVALID:$it")
        }
        return recovered
    }
}
