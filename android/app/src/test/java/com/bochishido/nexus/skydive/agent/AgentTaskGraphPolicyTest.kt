package com.bochishido.nexus.skydive.agent

import org.junit.Assert.*
import org.junit.Test

class AgentTaskGraphPolicyTest {
    private val now = 1_800_000_000_000L

    private fun statusStep(id: String = "read-status", dependsOn: List<String> = emptyList()) =
        AgentTaskStepPlan(
            id = id,
            description = "Read local runtime status",
            acceptanceCriteria = "A fresh status result is recorded",
            toolName = "get_skydive_status",
            dependsOn = dependsOn,
        )

    private fun graph(
        steps: List<AgentTaskStepPlan> = listOf(
            statusStep(),
            AgentTaskStepPlan(
                id = "open-settings",
                description = "Open Android Settings",
                acceptanceCriteria = "Android accepts the exact launch request",
                toolName = "open_installed_app",
                arguments = mapOf(
                    "package_name" to "com.android.settings",
                    "reason" to "Open network settings for the user task",
                ),
                dependsOn = listOf("read-status"),
            ),
        ),
        budget: AgentTaskBudget = AgentTaskBudget(),
        id: String = "nx-task-test-01",
    ) = AgentTaskGraphPolicy.create(
        AgentTaskGraphInput(
            objective = "Open settings and inspect connection state",
            successCriteria = "The requested state is independently verified",
            steps = steps,
            budget = budget,
            id = id,
        ),
        now,
    )

    private fun expectCode(code: String, block: () -> Unit) {
        try {
            block()
            fail("Expected graph validation error: $code")
        } catch (error: AgentTaskGraphException) {
            assertEquals(code, error.code)
        }
    }

    @Test
    fun createsBoundedGraphWithoutExecutingAnyTool() {
        val value = graph()
        assertEquals(AgentTaskGraphPolicy.SCHEMA, value.schema)
        assertEquals(AgentTaskStatus.PROPOSED, value.status)
        assertEquals(1L, value.checkpointRevision)
        assertEquals(0, value.toolCallsUsed)
        assertTrue(value.steps.all { it.status == AgentTaskStepStatus.QUEUED })
        assertEquals("nx-task-test-01:read-status", value.steps.first().idempotencyKey)
        assertTrue(value.steps.all { it.requiresApproval })
        assertEquals(null, AgentTaskGraphPolicy.validate(value))
    }

    @Test
    fun rejectsUnregisteredAndObservationToolsUntilTargetsCanBeBound() {
        expectCode("TASK_TOOL_NOT_TASK_SAFE") {
            graph(listOf(AgentTaskStepPlan("screen-read", "Read current screen", "The intended screen is observed", "read_current_screen_observation")))
        }
        expectCode("TASK_TOOL_NOT_TASK_SAFE") {
            graph(listOf(AgentTaskStepPlan("bad-tool", "Run arbitrary command", "A result is checked", "run_shell")))
        }
        expectCode("TOOL_NOT_REGISTERED_OR_ARGUMENTS_INVALID") {
            graph(listOf(AgentTaskStepPlan("bad-args", "Read status", "A fresh status result is recorded", "get_skydive_status", mapOf("path" to "/"))))
        }
    }

    @Test
    fun enforcesStepAndTaskBudgetBounds() {
        expectCode("BUDGET_STEPS_OUT_OF_RANGE") {
            graph(budget = AgentTaskBudget(maxSteps = AgentTaskGraphPolicy.MAX_STEPS + 1))
        }
        expectCode("BUDGET_TOOL_CALLS_OUT_OF_RANGE") {
            graph(budget = AgentTaskBudget(maxToolCalls = AgentTaskGraphPolicy.MAX_TOOL_CALLS + 1))
        }
        expectCode("PLAN_EXCEEDS_STEP_BUDGET") {
            graph(budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 2, maxElapsedMs = 60_000))
        }
    }

    @Test
    fun rejectsDuplicateUnknownAndSelfDependencies() {
        expectCode("DUPLICATE_DEPENDENCY") {
            graph(listOf(statusStep(), statusStep(id = "next", dependsOn = listOf("read-status", "read-status"))))
        }
        expectCode("INVALID_DEPENDENCY_REFERENCE") {
            graph(listOf(statusStep(dependsOn = listOf("missing"))))
        }
        expectCode("SELF_DEPENDENCY") {
            graph(listOf(statusStep(dependsOn = listOf("read-status"))))
        }
    }

    @Test
    fun rejectsCircularDependencies() {
        expectCode("PLAN_DEPENDENCY_CYCLE") {
            graph(listOf(statusStep("step-one", listOf("step-two")), statusStep("step-two", listOf("step-one"))))
        }
    }

    @Test
    fun schedulerRequiresEveryDependencyToBeVerified() {
        val initial = graph()
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(initial, now))
        val planned = AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.PLANNED, now + 1, 1)
        assertEquals("read-status", AgentTaskGraphPolicy.nextStepReadyForApproval(planned, now + 1)?.id)
        val observedOnly = planned.copy(
            updatedAtEpochMs = now + 2,
            steps = planned.steps.map { if (it.id == "read-status") it.copy(status = AgentTaskStepStatus.OBSERVED) else it },
        )
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(observedOnly, now + 2))
        val verified = planned.copy(
            updatedAtEpochMs = now + 10,
            steps = planned.steps.map { if (it.id == "read-status") it.copy(status = AgentTaskStepStatus.VERIFIED) else it },
            verificationEvidence = listOf(
                AgentTaskVerificationEvidence(
                    id = "read-status",
                    source = "status-read",
                    target = "device-runtime",
                    observedAtEpochMs = now + 5,
                    digestSha256 = "a".repeat(64),
                ),
            ),
        )
        assertEquals("open-settings", AgentTaskGraphPolicy.nextStepReadyForApproval(verified, now + 11)?.id)
    }

    @Test
    fun schedulerAllowsOnlyOneUnresolvedStepApprovalAtATime() {
        val base = graph()
        val pendingApproval = base.copy(
            status = AgentTaskStatus.AWAITING_APPROVAL,
            steps = base.steps.map { if (it.id == "read-status") it.copy(status = AgentTaskStepStatus.AWAITING_APPROVAL) else it },
        )
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(pendingApproval, now))

        val dispatchInFlight = base.copy(
            status = AgentTaskStatus.RUNNING,
            steps = base.steps.map { if (it.id == "read-status") it.copy(status = AgentTaskStepStatus.DISPATCHED, attemptCount = 1) else it },
        )
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(dispatchInFlight, now))
    }

    @Test
    fun schedulerStopsForPausedCancelledUnknownOrExpiredTasks() {
        val base = graph()
        listOf(
            base.copy(status = AgentTaskStatus.PAUSED),
            base.copy(status = AgentTaskStatus.CANCELLED),
            base.copy(status = AgentTaskStatus.OUTCOME_UNKNOWN),
            base.copy(cancellationRequested = true),
            base.copy(toolCallsUsed = base.budget.maxToolCalls),
        ).forEach { assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(it, now)) }
        assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(base, base.deadlineAtEpochMs))
    }

    @Test
    fun approvalBindingIncludesTaskStepToolTargetAndExactArguments() {
        val base = graph()
        assertTrue(AgentTaskGraphPolicy.approvalBindingMatches(
            base,
            "open-settings",
            base.steps.last().arguments,
        ))
        val changedTarget = base.steps.last().arguments + ("package_name" to "com.android.chrome")
        assertFalse(AgentTaskGraphPolicy.approvalBindingMatches(base, "open-settings", changedTarget))
        assertFalse(AgentTaskGraphPolicy.approvalBindingMatches(base, "missing-step", emptyMap()))
    }

    @Test
    fun deviceControlRiskAndSessionRequirementAreDerivedFromRegisteredTool() {
        val open = graph().steps.last()
        assertEquals(AgentTaskRisk.DEVICE_CONTROL, open.risk)
        assertTrue(open.requiresArmedSession)
        val read = graph().steps.first()
        assertEquals(AgentTaskRisk.READ_ONLY, read.risk)
        assertFalse(read.requiresArmedSession)
        assertTrue(open.requiresApproval)
        assertTrue(read.requiresApproval)
    }

    @Test
    fun stripsBidirectionalFormattingControlsBeforeBindingArguments() {
        val bidi = "\u202E"
        val value = graph(listOf(
            AgentTaskStepPlan(
                id = "open-settings",
                description = "Open settings",
                acceptanceCriteria = "Android accepts the launch request",
                toolName = "open_installed_app",
                arguments = mapOf("package_name" to "com.android.settings", "reason" to "Open $bidi network settings now"),
            ),
        ))
        val step = value.steps.single()
        assertEquals("Open  network settings now", step.arguments["reason"])
        assertTrue(AgentTaskGraphPolicy.approvalBindingMatches(value, step.id, step.arguments))
        assertFalse(AgentTaskGraphPolicy.approvalBindingMatches(value, step.id, mapOf(
            "package_name" to "com.android.settings", "reason" to "Open $bidi network settings now",
        )))
    }

    @Test
    fun evidenceMetadataMustReferenceUniqueStepsAndValidDigests() {
        val base = graph()
        val valid = AgentTaskVerificationEvidence(
            id = "read-status",
            source = "local-status-tool",
            target = "device-runtime",
            observedAtEpochMs = now,
            digestSha256 = "a".repeat(64),
        )
        assertEquals(null, AgentTaskGraphPolicy.validate(base.copy(verificationEvidence = listOf(valid))))
        assertEquals(
            "INVALID_VERIFICATION_EVIDENCE",
            AgentTaskGraphPolicy.validate(base.copy(verificationEvidence = listOf(valid, valid))),
        )
        assertEquals(
            "INVALID_VERIFICATION_EVIDENCE",
            AgentTaskGraphPolicy.validate(base.copy(verificationEvidence = listOf(valid.copy(id = "missing-step")))),
        )
    }

    @Test
    fun noAutomaticActionRetriesAreAllowedByTheNativeContract() {
        assertTrue(graph().steps.all { it.maxAttempts == 1 && it.attemptCount == 0 })
        val tampered = graph().copy(steps = graph().steps.map { it.copy(maxAttempts = 2) })
        assertEquals("INVALID_ATTEMPT_POLICY", AgentTaskGraphPolicy.validate(tampered))
    }

    @Test
    fun deadlineOverflowAndOutOfRangeStepTimeoutAreRejected() {
        expectCode("DEADLINE_OVERFLOW") {
            AgentTaskGraphPolicy.create(
                AgentTaskGraphInput(
                    objective = "Check a local device state",
                    successCriteria = "A verified local status result exists",
                    steps = listOf(statusStep()),
                ),
                Long.MAX_VALUE - 100,
            )
        }
        expectCode("STEP_TIMEOUT_OUT_OF_RANGE") {
            graph(listOf(statusStep().copy(timeoutMs = AgentTaskGraphPolicy.MAX_TIMEOUT_MS + 1)))
        }
    }

    @Test
    fun taskAndStepIdentityMustRemainStable() {
        val base = graph()
        val tamperedStep = base.steps.first().copy(idempotencyKey = "other-task:read-status")
        assertEquals(
            "IDEMPOTENCY_KEY_MISMATCH",
            AgentTaskGraphPolicy.validate(base.copy(steps = listOf(tamperedStep) + base.steps.drop(1))),
        )
        assertEquals("INVALID_TASK_ID", runCatching { graph(id = "../bad") }.exceptionOrNull()?.let { (it as AgentTaskGraphException).code })
    }

    @Test
    fun taskTransitionsUseAnExplicitAllowlistAndCheckpointRevision() {
        val initial = graph()
        val planned = AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.PLANNED, now + 1, 1)
        val awaiting = AgentTaskGraphPolicy.transitionTask(planned, AgentTaskStatus.AWAITING_APPROVAL, now + 2, 2)
        val running = AgentTaskGraphPolicy.transitionTask(awaiting, AgentTaskStatus.RUNNING, now + 3, 3)
        val paused = AgentTaskGraphPolicy.transitionTask(running, AgentTaskStatus.PAUSED, now + 4, 4)
        val resumed = AgentTaskGraphPolicy.transitionTask(paused, AgentTaskStatus.RUNNING, now + 5, 5)
        assertEquals(AgentTaskStatus.RUNNING, resumed.status)
        assertEquals(6L, resumed.checkpointRevision)
        assertEquals(false, AgentTaskGraphPolicy.canTransitionTask(AgentTaskStatus.COMPLETED, AgentTaskStatus.RUNNING))
        assertEquals(false, AgentTaskGraphPolicy.canTransitionTask(AgentTaskStatus.INTERRUPTED, AgentTaskStatus.RUNNING))
    }

    @Test
    fun taskTransitionsRejectSkippedStatesAndStaleRevisions() {
        val initial = graph()
        expectCode("TASK_TRANSITION_NOT_ALLOWED") {
            AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.RUNNING, now + 1, 1)
        }
        expectCode("STALE_CHECKPOINT_REVISION") {
            AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.PLANNED, now + 1, 0)
        }
        expectCode("TASK_TIMESTAMP_REGRESSION") {
            AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.PLANNED, now - 1, 1)
        }
    }

    @Test
    fun completionRequiresVerifiedStepsAndExplicitUserAcceptance() {
        val initial = graph()
        expectCode("TASK_TRANSITION_NOT_ALLOWED") {
            AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.READY_FOR_REVIEW, now + 1, 1)
        }
        val verified = initial.copy(
            status = AgentTaskStatus.RUNNING,
            updatedAtEpochMs = now + 10,
            steps = initial.steps.map { it.copy(status = AgentTaskStepStatus.VERIFIED) },
            verificationEvidence = initial.steps.map { step ->
                AgentTaskVerificationEvidence(
                    id = step.id,
                    source = "independent-check",
                    target = step.targetIdentity,
                    observedAtEpochMs = now + 5,
                    digestSha256 = "b".repeat(64),
                )
            },
        )
        val ready = AgentTaskGraphPolicy.transitionTask(verified, AgentTaskStatus.READY_FOR_REVIEW, now + 11, 1)
        expectCode("EXPLICIT_COMPLETION_REVIEW_REQUIRED") {
            AgentTaskGraphPolicy.transitionTask(ready, AgentTaskStatus.COMPLETED, now + 12, 2)
        }
        val completed = AgentTaskGraphPolicy.transitionTask(
            ready,
            AgentTaskStatus.COMPLETED,
            now + 12,
            2,
            userAcceptedCompletion = true,
        )
        assertEquals(AgentTaskStatus.COMPLETED, completed.status)
    }

    @Test
    fun dispatchedStepConsumesBudgetOnceAndRequiresRunningTask() {
        val initial = graph(steps = listOf(statusStep()))
        val planned = AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.PLANNED, now + 1, 1)
        val awaiting = AgentTaskGraphPolicy.transitionTask(planned, AgentTaskStatus.AWAITING_APPROVAL, now + 2, 2)
        val queued = AgentTaskGraphPolicy.transitionStep(
            awaiting, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL, now + 3, 3,
        )
        val approved = AgentTaskGraphPolicy.transitionStep(
            queued, "read-status", AgentTaskStepStatus.APPROVED, now + 4, 4,
        )
        expectCode("TASK_NOT_RUNNING") {
            AgentTaskGraphPolicy.transitionStep(
                approved, "read-status", AgentTaskStepStatus.DISPATCHED, now + 5, 5,
            )
        }
        val running = AgentTaskGraphPolicy.transitionTask(approved, AgentTaskStatus.RUNNING, now + 5, 5)
        val dispatched = AgentTaskGraphPolicy.transitionStep(
            running, "read-status", AgentTaskStepStatus.DISPATCHED, now + 6, 6,
        )
        assertEquals(1, dispatched.toolCallsUsed)
        assertEquals(1, dispatched.steps.single().attemptCount)
        expectCode("STEP_TRANSITION_NOT_ALLOWED") {
            AgentTaskGraphPolicy.transitionStep(
                dispatched, "read-status", AgentTaskStepStatus.DISPATCHED, now + 7, 7,
            )
        }
    }

    @Test
    fun verifiedStepRequiresFreshEvidenceBoundToItsExactTarget() {
        val initial = graph(steps = listOf(statusStep()), id = "nx-evidence-fixture")
        val base = initial.copy(
            status = AgentTaskStatus.RUNNING,
            updatedAtEpochMs = now + 10,
            steps = initial.steps.map { it.copy(status = AgentTaskStepStatus.VERIFYING) },
        )
        expectCode("VERIFICATION_EVIDENCE_REQUIRED") {
            AgentTaskGraphPolicy.transitionStep(
                base, "read-status", AgentTaskStepStatus.VERIFIED, now + 20, 1,
            )
        }
        val wrongTarget = AgentTaskVerificationEvidence(
            id = "read-status",
            source = "independent-check",
            target = "com.android.settings",
            observedAtEpochMs = now + 15,
            digestSha256 = "c".repeat(64),
        )
        expectCode("VERIFICATION_TARGET_MISMATCH") {
            AgentTaskGraphPolicy.transitionStep(
                base, "read-status", AgentTaskStepStatus.VERIFIED, now + 20, 1, wrongTarget,
            )
        }
        val futureEvidence = wrongTarget.copy(target = "device-runtime", observedAtEpochMs = now + 21)
        expectCode("STALE_VERIFICATION_EVIDENCE") {
            AgentTaskGraphPolicy.transitionStep(
                base, "read-status", AgentTaskStepStatus.VERIFIED, now + 20, 1, futureEvidence,
            )
        }
        val validEvidence = wrongTarget.copy(target = "device-runtime", observedAtEpochMs = now + 15)
        val verified = AgentTaskGraphPolicy.transitionStep(
            base, "read-status", AgentTaskStepStatus.VERIFIED, now + 20, 1, validEvidence,
        )
        assertEquals(AgentTaskStepStatus.VERIFIED, verified.steps.single().status)
        assertEquals(null, AgentTaskGraphPolicy.validate(verified))
    }

    @Test
    fun evidenceCannotBeAttachedToNonVerificationTransitions() {
        val base = graph(steps = listOf(statusStep()))
        val evidence = AgentTaskVerificationEvidence(
            id = "read-status",
            source = "check",
            target = "device-runtime",
            observedAtEpochMs = now,
            digestSha256 = "d".repeat(64),
        )
        expectCode("UNEXPECTED_VERIFICATION_EVIDENCE") {
            AgentTaskGraphPolicy.transitionStep(
                base, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL, now + 1, 1, evidence,
            )
        }
    }

    @Test
    fun deadlineAllowsOnlyFailClosedTerminalReconciliation() {
        val base = graph(steps = listOf(statusStep()))
        expectCode("TASK_DEADLINE_EXCEEDED") {
            AgentTaskGraphPolicy.transitionTask(base, AgentTaskStatus.PLANNED, base.deadlineAtEpochMs, 1)
        }
        val failed = AgentTaskGraphPolicy.transitionTask(
            base, AgentTaskStatus.CANCELLED, base.deadlineAtEpochMs, 1,
        )
        assertTrue(failed.cancellationRequested)
    }

    @Test
    fun verifiedStatesWithoutTargetBoundEvidenceAreRejected() {
        val base = graph(steps = listOf(statusStep()))
        val tampered = base.copy(steps = base.steps.map { it.copy(status = AgentTaskStepStatus.VERIFIED) })
        assertEquals("VERIFIED_STEP_EVIDENCE_MISSING", AgentTaskGraphPolicy.validate(tampered))
    }


    @Test
    fun dispatchCannotBypassUnverifiedDependenciesByCallingTransitionDirectly() {
        val initial = graph(
            steps = listOf(
                statusStep("first-step"),
                statusStep("second-step", dependsOn = listOf("first-step")),
            ),
        )
        val running = initial.copy(
            status = AgentTaskStatus.RUNNING,
            steps = initial.steps.map {
                if (it.id == "second-step") it.copy(status = AgentTaskStepStatus.APPROVED) else it
            },
        )
        expectCode("DEPENDENCY_NOT_VERIFIED") {
            AgentTaskGraphPolicy.transitionStep(
                running,
                "second-step",
                AgentTaskStepStatus.DISPATCHED,
                now + 1,
                running.checkpointRevision,
            )
        }
    }

    @Test
    fun dispatchTransitionRejectsConcurrentUnresolvedStep() {
        val initial = graph(
            steps = listOf(statusStep("first-step"), statusStep("second-step")),
        )
        val running = initial.copy(
            status = AgentTaskStatus.RUNNING,
            toolCallsUsed = 1,
            steps = initial.steps.map {
                when (it.id) {
                    "first-step" -> it.copy(status = AgentTaskStepStatus.DISPATCHED, attemptCount = 1)
                    "second-step" -> it.copy(status = AgentTaskStepStatus.APPROVED)
                    else -> it
                }
            },
        )
        expectCode("TASK_STEP_ALREADY_IN_FLIGHT") {
            AgentTaskGraphPolicy.transitionStep(
                running,
                "second-step",
                AgentTaskStepStatus.DISPATCHED,
                now + 1,
                running.checkpointRevision,
            )
        }
    }

    @Test
    fun explicitDenialIsTerminalAndCannotBecomeAnApproval() {
        val initial = graph(steps = listOf(statusStep()))
        val planned = AgentTaskGraphPolicy.transitionTask(initial, AgentTaskStatus.PLANNED, now + 1, 1)
        val awaiting = AgentTaskGraphPolicy.transitionTask(planned, AgentTaskStatus.AWAITING_APPROVAL, now + 2, 2)
        val approvalCard = AgentTaskGraphPolicy.transitionStep(
            awaiting, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL, now + 3, 3,
        )
        val denied = AgentTaskGraphPolicy.transitionStep(
            approvalCard, "read-status", AgentTaskStepStatus.DENIED, now + 4, 4,
        )
        assertEquals(AgentTaskStepStatus.DENIED, denied.steps.single().status)
        assertFalse(AgentTaskGraphPolicy.canTransitionStep(AgentTaskStepStatus.DENIED, AgentTaskStepStatus.APPROVED))
        val cancelled = AgentTaskGraphPolicy.transitionTask(
            denied, AgentTaskStatus.CANCELLED, now + 5, 5,
        )
        assertEquals(AgentTaskStatus.CANCELLED, cancelled.status)
        assertTrue(cancelled.cancellationRequested)
    }


    @Test
    fun pausedTaskCanTransitionToOutcomeUnknownAfterRestartReconciliation() {
        val base = graph(steps = listOf(statusStep())).copy(
            status = AgentTaskStatus.PAUSED,
            steps = listOf(
                graph(steps = listOf(statusStep())).steps.single().copy(
                    status = AgentTaskStepStatus.OUTCOME_UNKNOWN,
                    attemptCount = 1,
                ),
            ),
        )
        val unknown = AgentTaskGraphPolicy.transitionTask(
            base,
            AgentTaskStatus.OUTCOME_UNKNOWN,
            now + 1,
            base.checkpointRevision,
        )
        assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, unknown.status)
    }

}
