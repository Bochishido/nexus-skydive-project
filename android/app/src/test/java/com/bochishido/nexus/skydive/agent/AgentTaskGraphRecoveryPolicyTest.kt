package com.bochishido.nexus.skydive.agent

import org.junit.Assert.*
import org.junit.Test

class AgentTaskGraphRecoveryPolicyTest {
    private val now = 1_800_000_000_000L

    private fun graph(id: String = "nx-recovery-01"): AgentTaskGraph =
        AgentTaskGraphPolicy.create(
            AgentTaskGraphInput(
                objective = "Persist a task before process death",
                successCriteria = "Only safe recovery states remain",
                steps = listOf(
                    AgentTaskStepPlan(
                        id = "read-status",
                        description = "Read local runtime status",
                        acceptanceCriteria = "A fresh status result is recorded",
                        toolName = "get_skydive_status",
                    ),
                ),
                id = id,
            ),
            now,
        )

    private fun awaitingApproval(): AgentTaskGraph {
        var value = graph()
        value = AgentTaskGraphPolicy.transitionTask(value, AgentTaskStatus.PLANNED, now + 1, 1)
        value = AgentTaskGraphPolicy.transitionTask(value, AgentTaskStatus.AWAITING_APPROVAL, now + 2, 2)
        return AgentTaskGraphPolicy.transitionStep(
            value, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL, now + 3, 3,
        )
    }

    private fun dispatched(): AgentTaskGraph {
        var value = awaitingApproval()
        value = AgentTaskGraphPolicy.transitionStep(
            value, "read-status", AgentTaskStepStatus.APPROVED, now + 4, 4,
        )
        value = AgentTaskGraphPolicy.transitionTask(value, AgentTaskStatus.RUNNING, now + 5, 5)
        return AgentTaskGraphPolicy.transitionStep(
            value, "read-status", AgentTaskStepStatus.DISPATCHED, now + 6, 6,
        )
    }

    @Test
    fun preDispatchApprovalIsCancelledAndNeverReplayed() {
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(awaitingApproval(), now + 10)
        assertEquals(AgentTaskStatus.CANCELLED, recovered.status)
        assertEquals(AgentTaskStepStatus.CANCELLED, recovered.steps.single().status)
        assertEquals(null, AgentTaskGraphPolicy.nextStepReadyForApproval(recovered, now + 11))
    }

    @Test
    fun consumedApprovalCrashBeforeDispatchedCheckpointIsCancelledWithoutReplay() {
        var approved = awaitingApproval()
        approved = AgentTaskGraphPolicy.transitionStep(
            approved, "read-status", AgentTaskStepStatus.APPROVED, now + 4, approved.checkpointRevision,
        )
        approved = AgentTaskGraphPolicy.transitionTask(
            approved, AgentTaskStatus.RUNNING, now + 5, approved.checkpointRevision,
        )

        // This is the crash window after the one-shot approval is consumed but before DISPATCHED is committed.
        assertEquals(AgentTaskStepStatus.APPROVED, approved.steps.single().status)
        assertEquals(0, approved.toolCallsUsed)
        assertEquals(0, approved.steps.single().attemptCount)

        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(approved, now + 10)
        assertEquals(AgentTaskStatus.CANCELLED, recovered.status)
        assertEquals(AgentTaskStepStatus.CANCELLED, recovered.steps.single().status)
        assertEquals(0, recovered.toolCallsUsed)
        assertEquals(0, recovered.steps.single().attemptCount)
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(recovered, now + 11))
    }

    @Test
    fun consumedApprovalCrashBeforeTaskRunningCheckpointIsCancelledWithoutReplay() {
        var awaiting = awaitingApproval()
        awaiting = AgentTaskGraphPolicy.transitionStep(
            awaiting, "read-status", AgentTaskStepStatus.APPROVED,
            now + 4, awaiting.checkpointRevision,
        )

        // The task remains AWAITING_APPROVAL while the step has already consumed approval.
        assertEquals(AgentTaskStatus.AWAITING_APPROVAL, awaiting.status)
        assertEquals(AgentTaskStepStatus.APPROVED, awaiting.steps.single().status)
        assertEquals(0, awaiting.toolCallsUsed)
        assertEquals(0, awaiting.steps.single().attemptCount)

        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(awaiting, now + 10)
        assertEquals(AgentTaskStatus.CANCELLED, recovered.status)
        assertEquals(AgentTaskStepStatus.CANCELLED, recovered.steps.single().status)
        assertEquals(0, recovered.toolCallsUsed)
        assertEquals(0, recovered.steps.single().attemptCount)
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(recovered, now + 11))
    }

    @Test
    fun dispatchedActionWithoutDurableResultBecomesOutcomeUnknown() {
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(dispatched(), now + 10)
        assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, recovered.status)
        assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, recovered.steps.single().status)
        assertEquals(1, recovered.steps.single().attemptCount)
        assertEquals(1, recovered.toolCallsUsed)
    }

    @Test
    fun acceptedButUnverifiedLaunchBecomesOutcomeUnknown() {
        val started = dispatched()
        val accepted = AgentTaskGraphPolicy.transitionStep(
            started,
            "read-status",
            AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
            now + 7,
            started.checkpointRevision,
        )
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(accepted, now + 10)
        assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, recovered.status)
        assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, recovered.steps.single().status)
    }

    @Test
    fun pendingObservationRequestIsCancelledRatherThanPretendingObservationOccurred() {
        val started = dispatched()
        val pending = AgentTaskGraphPolicy.transitionStep(
            started,
            "read-status",
            AgentTaskStepStatus.OBSERVATION_PENDING,
            now + 7,
            started.checkpointRevision,
        )
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(pending, now + 10)
        assertEquals(AgentTaskStatus.CANCELLED, recovered.status)
        assertEquals(AgentTaskStepStatus.CANCELLED, recovered.steps.single().status)
    }

    @Test
    fun observedButNotVerifiedStepBecomesOutcomeUnknown() {
        val started = dispatched()
        val observed = AgentTaskGraphPolicy.transitionStep(
            started,
            "read-status",
            AgentTaskStepStatus.OBSERVED,
            now + 7,
            started.checkpointRevision,
        )
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(observed, now + 10)
        assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, recovered.status)
        assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, recovered.steps.single().status)
    }

    @Test
    fun interruptedStepBecomesOutcomeUnknown() {
        val started = dispatched()
        val interrupted = AgentTaskGraphPolicy.transitionStep(
            started,
            "read-status",
            AgentTaskStepStatus.INTERRUPTED,
            now + 7,
            started.checkpointRevision,
        )
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(interrupted, now + 10)
        assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, recovered.status)
        assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, recovered.steps.single().status)
    }

    @Test
    fun userPauseWithoutAnInFlightActionRemainsPaused() {
        var value = graph()
        value = AgentTaskGraphPolicy.transitionTask(value, AgentTaskStatus.PLANNED, now + 1, 1)
        value = AgentTaskGraphPolicy.transitionTask(value, AgentTaskStatus.PAUSED, now + 2, 2)
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(value, now + 10)
        assertEquals(AgentTaskStatus.PAUSED, recovered.status)
        assertEquals(AgentTaskStepStatus.QUEUED, recovered.steps.single().status)
        val resumed = AgentTaskGraphPolicy.transitionTask(
            recovered, AgentTaskStatus.RUNNING, now + 11, recovered.checkpointRevision,
        )
        assertEquals("read-status", AgentTaskGraphPolicy.nextStepReadyForApproval(resumed, now + 11)?.id)
    }

    @Test
    fun pausedTaskWithOnlyAnInvalidatedApprovalIsCancelledInsteadOfSticking() {
        val awaiting = awaitingApproval()
        val paused = AgentTaskGraphPolicy.transitionTask(
            awaiting, AgentTaskStatus.PAUSED, now + 4, awaiting.checkpointRevision,
        )
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(paused, now + 10)
        assertEquals(AgentTaskStatus.CANCELLED, recovered.status)
        assertEquals(AgentTaskStepStatus.CANCELLED, recovered.steps.single().status)
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(recovered, now + 11))
    }

    @Test
    fun pausedTaskWithInvalidatedApprovalCannotResumeDownstreamSteps() {
        var value = AgentTaskGraphPolicy.create(
            AgentTaskGraphInput(
                objective = "Check a device status and then prepare a settings action",
                successCriteria = "The approved local sequence is verified step by step",
                steps = listOf(
                    AgentTaskStepPlan(
                        id = "first-step",
                        description = "Read current device status",
                        acceptanceCriteria = "The device status is freshly recorded",
                        toolName = "get_skydive_status",
                    ),
                    AgentTaskStepPlan(
                        id = "second-step",
                        description = "Open Android Settings",
                        acceptanceCriteria = "Android accepts the exact launch request",
                        toolName = "open_installed_app",
                        arguments = mapOf(
                            "package_name" to "com.android.settings",
                            "reason" to "Open network settings for the user task",
                        ),
                        dependsOn = listOf("first-step"),
                    ),
                ),
                id = "nx-paused-dependency",
            ),
            now,
        )
        value = AgentTaskGraphPolicy.transitionTask(value, AgentTaskStatus.PLANNED, now + 1, 1)
        value = AgentTaskGraphPolicy.transitionTask(value, AgentTaskStatus.AWAITING_APPROVAL, now + 2, 2)
        value = AgentTaskGraphPolicy.transitionStep(
            value, "first-step", AgentTaskStepStatus.AWAITING_APPROVAL, now + 3, 3,
        )
        value = AgentTaskGraphPolicy.transitionStep(
            value, "first-step", AgentTaskStepStatus.APPROVED, now + 4, 4,
        )
        value = AgentTaskGraphPolicy.transitionTask(
            value, AgentTaskStatus.PAUSED, now + 5, 5,
        )

        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(value, now + 10)
        assertEquals(AgentTaskStatus.CANCELLED, recovered.status)
        assertEquals(AgentTaskStepStatus.CANCELLED, recovered.steps.first().status)
        assertEquals(AgentTaskStepStatus.QUEUED, recovered.steps.last().status)
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(recovered, now + 11))
    }

    @Test
    fun pausedTaskWithUncertainDispatchBecomesOutcomeUnknown() {
        val started = dispatched()
        val paused = AgentTaskGraphPolicy.transitionTask(
            started, AgentTaskStatus.PAUSED, now + 7, started.checkpointRevision,
        )
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(paused, now + 10)
        assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, recovered.status)
        assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, recovered.steps.single().status)
    }

    @Test
    fun allVerifiedRunningTaskRecoversToReview() {
        val initial = graph()
        var running = AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.PLANNED, now + 1, 1)
        running = AgentTaskGraphPolicy.transitionTask(running, AgentTaskStatus.AWAITING_APPROVAL, now + 2, 2)
        running = AgentTaskGraphPolicy.transitionStep(
            running, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL, now + 3, 3,
        )
        running = AgentTaskGraphPolicy.transitionStep(
            running, "read-status", AgentTaskStepStatus.APPROVED, now + 4, 4,
        )
        running = AgentTaskGraphPolicy.transitionTask(
            running, AgentTaskStatus.RUNNING, now + 5, 5,
        )
        running = AgentTaskGraphPolicy.transitionStep(
            running, "read-status", AgentTaskStepStatus.DISPATCHED, now + 6, 6,
        )
        running = AgentTaskGraphPolicy.transitionStep(
            running, "read-status", AgentTaskStepStatus.OBSERVED, now + 7, 7,
        )
        running = AgentTaskGraphPolicy.transitionStep(
            running, "read-status", AgentTaskStepStatus.VERIFYING, now + 8, 8,
        )
        val verified = AgentTaskGraphPolicy.transitionStep(
            running,
            "read-status",
            AgentTaskStepStatus.VERIFIED,
            now + 9,
            9,
            AgentTaskVerificationEvidence(
                id = "read-status",
                source = "deterministic-local-check",
                target = "device-runtime",
                observedAtEpochMs = now + 8,
                digestSha256 = "a".repeat(64),
            ),
        )
        val recovered = AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(verified, now + 10)
        assertEquals(AgentTaskStatus.READY_FOR_REVIEW, recovered.status)
        assertEquals(AgentTaskStepStatus.VERIFIED, recovered.steps.single().status)
    }

    @Test
    fun terminalTasksArePreserved() {
        val initial = graph()
        val cancelled = AgentTaskGraphPolicy.transitionTask(
            initial, AgentTaskStatus.CANCELLED, now + 1, 1,
        )
        assertEquals(cancelled, AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(cancelled, now + 10))
    }

    @Test
    fun recoveryRejectsTimeRegression() {
        try {
            AgentTaskGraphRecoveryPolicy.reconcileAfterProcessRestart(graph(), now - 1)
            fail("Expected recovery timestamp regression rejection")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("Recovery time"))
        }
    }
}
