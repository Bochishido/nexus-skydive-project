package com.bochishido.nexus.skydive.agent

import com.bochishido.nexus.skydive.runtime.ExecutionGate
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTaskEmergencyStopConcurrencyTest {
    private val wallNow = 1_800_000_000_000L
    private val elapsedNow = 25_000L

    private fun tempFile(): File =
        File.createTempFile("nexus-stop", ".json").also { it.delete() }

    @Test
    fun emergencyStopDisarmsGateBeforeBlockedAdapterIsReleased() {
        val taskFile = tempFile()
        val approvalFile = tempFile()
        val journalFile = tempFile()
        val executor = Executors.newFixedThreadPool(2)
        val adapterEntered = CountDownLatch(1)
        val releaseAdapter = CountDownLatch(1)
        var gateSubscription: AutoCloseable? = null

        try {
            AgentTaskExecutionCoordinator.resetForTests()
            ExecutionGate.resetForTests()
            ExecutionGate.updateAccessibilityEnabled(true)
            ExecutionGate.onServiceConnected()
            assertTrue(ExecutionGate.armSession())

            val taskStore = AgentTaskGraphStore(taskFile)
            val approvalStore = AgentApprovalCapabilityStore(approvalFile)
            val journal = AgentTaskExecutionJournal(journalFile)
            val coordinator = AgentTaskExecutionCoordinator(
                taskStore = taskStore,
                capabilityStore = approvalStore,
                executionJournal = journal,
                gateSnapshot = { ExecutionGate.snapshot() },
                adapter = object : RegisteredAndroidTaskToolAdapter {
                    override fun dispatch(
                        step: com.bochishido.nexus.skydive.agent.AgentTaskStep,
                    ): AgentTaskDispatchResult =
                        dispatch(step, ExecutionGate.snapshot().dispatchEpoch)

                    override fun dispatch(
                        step: com.bochishido.nexus.skydive.agent.AgentTaskStep,
                        dispatchEpoch: Long,
                    ): AgentTaskDispatchResult {
                        adapterEntered.countDown()
                        if (!releaseAdapter.await(5, TimeUnit.SECONDS)) {
                            throw IllegalStateException("Test adapter release deadline exceeded.")
                        }
                        val latestGate = ExecutionGate.snapshot()
                        return if (latestGate.canDispatch && latestGate.dispatchEpoch == dispatchEpoch) {
                            AgentTaskDispatchResult.AcceptedUnverified("adapter completed in the same authorized epoch")
                        } else {
                            AgentTaskDispatchResult.FailedWithoutSideEffect("Emergency stop invalidated the approved dispatch epoch.")
                        }
                    }
                },
            )

            val proposal = coordinator.createLocalTask(
                AgentTaskGraphInput(
                    objective = "Open Android Settings through the approved local tool",
                    successCriteria = "The adapter reports whether Android accepted the launch request",
                    steps = listOf(
                        AgentTaskStepPlan(
                            id = "open-settings",
                            description = "Open Android Settings",
                            acceptanceCriteria = "The registered adapter returns a bounded launch result",
                            toolName = "open_installed_app",
                            arguments = mapOf(
                                "package_name" to "com.android.settings",
                                "reason" to "Verify the emergency-stop dispatch boundary",
                            ),
                            timeoutMs = 10_000L,
                        ),
                    ),
                    budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 1, maxElapsedMs = 30_000L),
                    id = "nx-stop-01",
                ),
                wallNow,
            )
            val planned = coordinator.acceptLocalTask(
                proposal.id,
                proposal.checkpointRevision,
                wallNow + 1,
            )
            val approval = coordinator.requestApproval(
                taskId = planned.id,
                stepId = planned.steps.single().id,
                expectedRevision = planned.checkpointRevision,
                nowEpochMs = wallNow + 2,
                nowElapsedRealtimeMs = elapsedNow,
            )

            val approvalFuture = executor.submit<AgentTaskExecutionResult> {
                coordinator.approve(
                    approval.taskId,
                    approval.stepId,
                    approval.checkpointRevision,
                    wallNow + 3,
                    elapsedNow + 1,
                )
            }
            assertTrue("The adapter should be entered before the stop request.", adapterEntered.await(3, TimeUnit.SECONDS))

            val stopObserved = CountDownLatch(1)
            gateSubscription = ExecutionGate.observe { snapshot ->
                if (!snapshot.canDispatch && snapshot.emergencyStopped) {
                    stopObserved.countDown()
                }
            }
            val stopFuture = executor.submit {
                coordinator.emergencyStop()
            }

            try {
                assertTrue(
                    "Emergency stop must disarm the platform gate without waiting for the adapter-held coordinator lock.",
                    stopObserved.await(1, TimeUnit.SECONDS),
                )
                // Explicit re-arm must not revive the already-approved callback.
                assertTrue(ExecutionGate.armSession())
            } finally {
                releaseAdapter.countDown()
            }

            stopFuture.get(3, TimeUnit.SECONDS)
            val result = approvalFuture.get(3, TimeUnit.SECONDS)
            assertTrue(result is AgentTaskExecutionResult.Failed)
            assertEquals(
                AgentTaskStatus.FAILED,
                (result as AgentTaskExecutionResult.Failed).graph.status,
            )
            assertTrue(ExecutionGate.snapshot().canDispatch)
        } finally {
            releaseAdapter.countDown()
            gateSubscription?.close()
            executor.shutdownNow()
            AgentTaskExecutionCoordinator.resetForTests()
            ExecutionGate.resetForTests()
            taskFile.delete()
            approvalFile.delete()
            journalFile.delete()
            File(taskFile.parentFile, taskFile.name + ".tmp").delete()
            File(approvalFile.parentFile, approvalFile.name + ".tmp").delete()
            File(journalFile.parentFile, journalFile.name + ".tmp").delete()
        }
    }

    @Test
    fun emergencyStopRevokesPendingApprovalAndCancelsBeforeDispatch() {
        val taskFile = tempFile()
        val approvalFile = tempFile()
        val journalFile = tempFile()
        val dispatchCount = java.util.concurrent.atomic.AtomicInteger()
        try {
            AgentTaskExecutionCoordinator.resetForTests()
            ExecutionGate.resetForTests()

            val taskStore = AgentTaskGraphStore(taskFile)
            val approvalStore = AgentApprovalCapabilityStore(approvalFile)
            val journal = AgentTaskExecutionJournal(journalFile)
            val coordinator = AgentTaskExecutionCoordinator(
                taskStore = taskStore,
                capabilityStore = approvalStore,
                executionJournal = journal,
                adapter = RegisteredAndroidTaskToolAdapter {
                    dispatchCount.incrementAndGet()
                    AgentTaskDispatchResult.AcceptedUnverified("must not run after emergency stop")
                },
            )
            val baseTime = System.currentTimeMillis() - 10_000L
            val proposal = coordinator.createLocalTask(
                AgentTaskGraphInput(
                    objective = "Read the local runtime status",
                    successCriteria = "A status result is returned by the registered read-only adapter",
                    steps = listOf(
                        AgentTaskStepPlan(
                            id = "read-status",
                            description = "Read local runtime status",
                            acceptanceCriteria = "The local status adapter returns a bounded result",
                            toolName = "get_skydive_status",
                            timeoutMs = 10_000L,
                        ),
                    ),
                    budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 1, maxElapsedMs = 30_000L),
                    id = "nx-stop-02",
                ),
                baseTime,
            )
            val planned = coordinator.acceptLocalTask(
                proposal.id,
                proposal.checkpointRevision,
                baseTime + 1,
            )
            val approval = coordinator.requestApproval(
                taskId = planned.id,
                stepId = planned.steps.single().id,
                expectedRevision = planned.checkpointRevision,
                nowEpochMs = baseTime + 2,
                nowElapsedRealtimeMs = elapsedNow,
            )

            coordinator.emergencyStop()

            assertEquals(null, coordinator.pendingApproval())
            assertEquals(AgentTaskStatus.CANCELLED, taskStore.get(approval.taskId)!!.status)
            assertEquals(AgentTaskStepStatus.CANCELLED, taskStore.get(approval.taskId)!!.steps.single().status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, approvalStore.records().single().state)
            assertEquals(0, dispatchCount.get())
        } finally {
            AgentTaskExecutionCoordinator.resetForTests()
            ExecutionGate.resetForTests()
            taskFile.delete()
            approvalFile.delete()
            journalFile.delete()
            File(taskFile.parentFile, taskFile.name + ".tmp").delete()
            File(approvalFile.parentFile, approvalFile.name + ".tmp").delete()
            File(journalFile.parentFile, journalFile.name + ".tmp").delete()
        }
    }
    @Test
    fun lateExplicitNoSideEffectResultRemainsFailedAndConsistentWithReceipt() {
        val taskFile = tempFile()
        val approvalFile = tempFile()
        val journalFile = tempFile()
        val dispatchCount = java.util.concurrent.atomic.AtomicInteger()
        try {
            AgentTaskExecutionCoordinator.resetForTests()
            val taskStore = AgentTaskGraphStore(taskFile)
            val approvalStore = AgentApprovalCapabilityStore(approvalFile)
            val journal = AgentTaskExecutionJournal(journalFile)
            val coordinator = AgentTaskExecutionCoordinator(
                taskStore = taskStore,
                capabilityStore = approvalStore,
                executionJournal = journal,
                adapter = RegisteredAndroidTaskToolAdapter {
                    dispatchCount.incrementAndGet()
                    Thread.sleep(1_100L)
                    AgentTaskDispatchResult.FailedWithoutSideEffect("The package was unavailable; no launch was submitted.")
                },
            )
            val proposal = coordinator.createLocalTask(
                AgentTaskGraphInput(
                    objective = "Read the local runtime status",
                    successCriteria = "The registered adapter returns a bounded status result",
                    steps = listOf(
                        AgentTaskStepPlan(
                            id = "read-status",
                            description = "Read local runtime status",
                            acceptanceCriteria = "The read-only adapter returns a status value",
                            toolName = "get_skydive_status",
                            timeoutMs = 1_000L,
                        ),
                    ),
                    budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 1, maxElapsedMs = 5_000L),
                    id = "nx-late-01",
                ),
                wallNow,
            )
            val planned = coordinator.acceptLocalTask(
                proposal.id,
                proposal.checkpointRevision,
                wallNow + 1,
            )
            val approval = coordinator.requestApproval(
                taskId = planned.id,
                stepId = planned.steps.single().id,
                expectedRevision = planned.checkpointRevision,
                nowEpochMs = wallNow + 2,
                nowElapsedRealtimeMs = elapsedNow,
            )

            val result = coordinator.approve(
                approval.taskId,
                approval.stepId,
                approval.checkpointRevision,
                wallNow + 3,
                elapsedNow + 1,
            )

            assertTrue(result is AgentTaskExecutionResult.Failed)
            assertEquals(AgentTaskStatus.FAILED, taskStore.get(approval.taskId)!!.status)
            assertEquals(AgentTaskExecutionReceiptState.FAILED_WITHOUT_SIDE_EFFECT, journal.records().single().state)
            assertEquals(1, dispatchCount.get())
        } finally {
            AgentTaskExecutionCoordinator.resetForTests()
            taskFile.delete()
            approvalFile.delete()
            journalFile.delete()
            File(taskFile.parentFile, taskFile.name + ".tmp").delete()
            File(approvalFile.parentFile, approvalFile.name + ".tmp").delete()
            File(journalFile.parentFile, journalFile.name + ".tmp").delete()
        }
    }

}
