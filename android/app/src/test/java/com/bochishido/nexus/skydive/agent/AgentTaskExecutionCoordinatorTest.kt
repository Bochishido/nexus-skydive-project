package com.bochishido.nexus.skydive.agent

import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class AgentTaskExecutionCoordinatorTest {
    private val wallNow = 1_800_000_000_000L
    private val elapsedNow = 25_000L
    private val sessionA = "11111111-1111-4111-8111-111111111111"
    private val sessionB = "22222222-2222-4222-8222-222222222222"

    private fun tempFile(): File =
        File.createTempFile("nexus-m14", ".json").also { it.delete() }

    @Before
    fun resetProcessApproval() {
        AgentTaskExecutionCoordinator.resetForTests()
        fThrowingAdapterCounter.set(0)
    }

    private fun statusPlan(timeoutMs: Long = 30_000L) = AgentTaskStepPlan(
        id = "read-status",
        description = "Read local runtime status",
        acceptanceCriteria = "A direct runtime status result is returned",
        toolName = "get_skydive_status",
        timeoutMs = timeoutMs,
    )

    private fun openAppPlan(timeoutMs: Long = 30_000L) = AgentTaskStepPlan(
        id = "open-settings",
        description = "Open Android Settings",
        acceptanceCriteria = "Android accepts the exact launch request",
        toolName = "open_installed_app",
        arguments = mapOf(
            "package_name" to "com.android.settings",
            "reason" to "Open system settings for the requested task",
        ),
        timeoutMs = timeoutMs,
    )

    private fun input(
        id: String = "nx-m14-01",
        plans: List<AgentTaskStepPlan> = listOf(statusPlan()),
        budget: AgentTaskBudget = AgentTaskBudget(),
    ) = AgentTaskGraphInput(
        objective = "Perform one bounded local Android task",
        successCriteria = "The requested platform result is explicitly recorded",
        steps = plans,
        budget = budget,
        id = id,
    )

    private fun binding(
        session: String = sessionA,
        revision: Long = 4L,
        risk: AgentTaskRisk = AgentTaskRisk.DEVICE_CONTROL,
    ) = AgentTaskApprovalBinding(
        taskId = "nx-m14-01",
        stepId = "open-settings",
        toolName = "open_installed_app",
        argumentsDigestSha256 = AgentApprovalCapabilityStore.argumentsDigest(
            mapOf(
                "package_name" to "com.android.settings",
                "reason" to "Open system settings for the requested task",
            ),
        ),
        targetIdentity = "com.android.settings",
        checkpointRevision = revision,
        processSessionId = session,
        risk = risk,
    )

    private fun expectCapabilityCode(code: String, block: () -> Unit) {
        try {
            block()
            fail("Expected approval capability failure: $code")
        } catch (failure: AgentApprovalCapabilityException) {
            assertEquals(code, failure.code)
        }
    }

    private fun expectCoordinatorCode(code: String, block: () -> Unit) {
        try {
            block()
            fail("Expected task execution coordinator failure: $code")
        } catch (failure: AgentTaskExecutionCoordinatorException) {
            assertEquals(code, failure.code)
        }
    }

    private fun expectStoreCode(code: String, block: () -> Unit) {
        try {
            block()
            fail("Expected task store failure: $code")
        } catch (failure: AgentTaskGraphStoreException) {
            assertEquals(code, failure.code)
        }
    }

    private data class Fixture(
        val taskFile: File,
        val approvalFile: File,
        val journalFile: File,
        val taskStore: AgentTaskGraphStore,
        val approvalStore: AgentApprovalCapabilityStore,
        val executionJournal: AgentTaskExecutionJournal,
        val coordinator: AgentTaskExecutionCoordinator,
        val dispatchCount: AtomicInteger,
        val initial: AgentTaskGraph,
        val planned: AgentTaskGraph,
        val gate: () -> ExecutionGateSnapshot,
        val close: () -> Unit,
    )

    private fun fixture(
        taskId: String = "nx-m14-01",
        plans: List<AgentTaskStepPlan> = listOf(statusPlan()),
        budget: AgentTaskBudget = AgentTaskBudget(),
        gateProvider: (() -> ExecutionGateSnapshot)? = null,
        adapter: RegisteredAndroidTaskToolAdapter? = null,
        session: String = sessionA,
    ): Fixture {
        val taskFile = tempFile()
        val approvalFile = tempFile()
        val journalFile = tempFile()
        val dispatchCount = AtomicInteger()
        var currentGate = ExecutionGateSnapshot()
        val gate = gateProvider ?: { currentGate }
        val taskStore = AgentTaskGraphStore(taskFile, session)
        val approvalStore = AgentApprovalCapabilityStore(approvalFile, session)
        val executionJournal = AgentTaskExecutionJournal(journalFile, session)
        val actualAdapter = adapter ?: RegisteredAndroidTaskToolAdapter {
            dispatchCount.incrementAndGet()
            AgentTaskDispatchResult.AcceptedUnverified("platform accepted request")
        }
        val coordinator = AgentTaskExecutionCoordinator(
            taskStore = taskStore,
            capabilityStore = approvalStore,
            executionJournal = executionJournal,
            gateSnapshot = gate,
            adapter = actualAdapter,
            processSessionId = session,
        )
        val initial = coordinator.createLocalTask(input(taskId, plans, budget), wallNow)
        val planned = coordinator.acceptLocalTask(initial.id, initial.checkpointRevision, wallNow + 1)
        return Fixture(
            taskFile, approvalFile, journalFile, taskStore, approvalStore, executionJournal, coordinator,
            dispatchCount, initial, planned, gate,
        ) {
            taskFile.delete()
            approvalFile.delete()
            journalFile.delete()
            File(taskFile.parentFile, taskFile.name + ".tmp").delete()
            File(approvalFile.parentFile, approvalFile.name + ".tmp").delete()
            File(journalFile.parentFile, journalFile.name + ".tmp").delete()
        }
    }

    private fun request(f: Fixture, stepId: String = f.planned.steps.first().id) =
        f.coordinator.requestApproval(
            taskId = f.planned.id,
            stepId = stepId,
            expectedRevision = f.planned.checkpointRevision,
            nowEpochMs = wallNow + 2,
            nowElapsedRealtimeMs = elapsedNow,
        )

    @Test
    fun expiryBeforeDispatchCancelsApprovalAndNeverInvokesAdapter() {
        val f = fixture()
        try {
            val approval = request(f)
            expectCapabilityCode("APPROVAL_EXPIRED") {
                f.coordinator.approve(
                    approval.taskId, approval.stepId, approval.checkpointRevision,
                    wallNow + 3, approval.expiresAtElapsedRealtimeMs,
                )
            }
            assertEquals(0, f.dispatchCount.get())
            assertEquals(AgentTaskStatus.CANCELLED, f.taskStore.get(approval.taskId)!!.status)
            assertEquals(AgentApprovalCapabilityState.EXPIRED, f.approvalStore.records().single().state)
        } finally {
            f.close()
        }
    }

    @Test
    fun staleDenialFromAnotherTaskCannotRevokeCurrentApproval() {
        val first = fixture(taskId = "nx-m14-01")
        val second = fixture(taskId = "nx-m14-02")
        try {
            val approval = request(first)
            expectCoordinatorCode("STALE_APPROVAL_UI") {
                second.coordinator.deny(
                    second.planned.id,
                    second.planned.steps.single().id,
                    second.planned.checkpointRevision,
                    wallNow + 3,
                )
            }
            assertEquals(approval, first.coordinator.pendingApproval())
            val result = first.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 4, elapsedNow + 1,
            )
            assertTrue(result is AgentTaskExecutionResult.AcceptedUnverified)
            assertEquals(1, first.dispatchCount.get())
            assertEquals(0, second.dispatchCount.get())
        } finally {
            second.close()
            first.close()
        }
    }

    @Test
    fun corruptApprovalStoreDoesNotCrashCoordinatorButDisablesApproval() {
        val taskFile = tempFile()
        val approvalFile = tempFile()
        val journalFile = tempFile()
        val counter = AtomicInteger()
        try {
            approvalFile.writeText("""{"schemaVersion":1,"unexpected":"corrupt"}""")
            val taskStore = AgentTaskGraphStore(taskFile, sessionA)
            val approvals = AgentApprovalCapabilityStore(approvalFile, sessionA)
            val journal = AgentTaskExecutionJournal(journalFile, sessionA)
            val coordinator = AgentTaskExecutionCoordinator(
                taskStore = taskStore,
                capabilityStore = approvals,
                executionJournal = journal,
                gateSnapshot = { ExecutionGateSnapshot() },
                adapter = RegisteredAndroidTaskToolAdapter {
                    counter.incrementAndGet()
                    AgentTaskDispatchResult.AcceptedUnverified("must never run")
                },
                processSessionId = sessionA,
            )
            val proposal = coordinator.createLocalTask(input(), wallNow)
            val planned = coordinator.acceptLocalTask(proposal.id, proposal.checkpointRevision, wallNow + 1)

            expectCoordinatorCode("APPROVAL_STORE_UNAVAILABLE:APPROVAL_STORE_SCHEMA_INVALID") {
                coordinator.requestApproval(
                    planned.id, planned.steps.single().id, planned.checkpointRevision,
                    wallNow + 2, elapsedNow,
                )
            }
            assertEquals(AgentTaskStatus.PLANNED, taskStore.get(planned.id)!!.status)
            assertEquals(0, counter.get())
            assertEquals("""{"schemaVersion":1,"unexpected":"corrupt"}""", approvalFile.readText())
        } finally {
            taskFile.delete()
            approvalFile.delete()
            journalFile.delete()
        }
    }

    @Test
    fun approvalNonceIsNeverPersistedAndOnlyItsDigestIsStored() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            val record = store.records().single()
            val bytes = file.readText()
            assertFalse(bytes.contains(issued.nonce))
            assertTrue(bytes.contains(record.nonceDigestSha256))
            assertEquals(64, record.nonceDigestSha256.length)
            assertEquals(AgentApprovalCapabilityState.PENDING, record.state)
        } finally {
            file.delete()
        }
    }

    @Test
    fun approvalExpiresAtItsExactMonotonicDeadline() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow, ttlMs = 5_000L)
            expectCapabilityCode("APPROVAL_EXPIRED") {
                store.consume(issued, binding(), elapsedNow + 5_000L)
            }
            assertEquals(AgentApprovalCapabilityState.EXPIRED, store.records().single().state)
        } finally {
            file.delete()
        }
    }

    @Test
    fun approvalCanBeConsumedExactlyOnce() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            assertEquals(AgentApprovalCapabilityState.CONSUMED, store.consume(issued, binding(), elapsedNow + 1).state)
            expectCapabilityCode("APPROVAL_ALREADY_CONSUMED") {
                store.consume(issued, binding(), elapsedNow + 2)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun concurrentDuplicateConsumptionHasExactlyOneWinner() {
        val file = tempFile()
        val pool = Executors.newFixedThreadPool(2)
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            val ready = CountDownLatch(2)
            val start = CountDownLatch(1)
            val succeeded = AtomicInteger()
            val rejected = AtomicInteger()
            repeat(2) {
                pool.submit {
                    ready.countDown()
                    start.await()
                    try {
                        store.consume(issued, binding(), elapsedNow + 1)
                        succeeded.incrementAndGet()
                    } catch (failure: AgentApprovalCapabilityException) {
                        if (failure.code == "APPROVAL_ALREADY_CONSUMED") rejected.incrementAndGet()
                        else throw failure
                    }
                }
            }
            assertTrue(ready.await(3, TimeUnit.SECONDS))
            start.countDown()
            pool.shutdown()
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
            assertEquals(1, succeeded.get())
            assertEquals(1, rejected.get())
            assertEquals(AgentApprovalCapabilityState.CONSUMED, store.records().single().state)
        } finally {
            pool.shutdownNow()
            file.delete()
        }
    }

    @Test
    fun taskIdentityMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(issued, binding().copy(taskId = "nx-other-01"), elapsedNow + 1)
            }
            assertEquals(AgentApprovalCapabilityState.REVOKED, store.records().single().state)
        } finally {
            file.delete()
        }
    }

    @Test
    fun stepIdentityMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(issued, binding().copy(stepId = "read-other"), elapsedNow + 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun toolIdentityMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(issued, binding().copy(toolName = "get_skydive_status"), elapsedNow + 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun normalizedArgumentMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(
                    issued,
                    binding().copy(argumentsDigestSha256 = AgentApprovalCapabilityStore.argumentsDigest(mapOf("package_name" to "com.android.settings"))),
                    elapsedNow + 1,
                )
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun targetIdentityMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(issued, binding().copy(targetIdentity = "com.android.chrome"), elapsedNow + 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun checkpointRevisionMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(issued, binding().copy(checkpointRevision = 5L), elapsedNow + 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun processSessionMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(issued, binding().copy(processSessionId = sessionB), elapsedNow + 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun riskMutationRevokesApproval() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            val issued = store.issue(binding(), elapsedNow)
            expectCapabilityCode("APPROVAL_BINDING_MISMATCH") {
                store.consume(issued, binding().copy(risk = AgentTaskRisk.READ_ONLY), elapsedNow + 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun corruptPersistedApprovalMetadataFailsClosed() {
        val file = tempFile()
        try {
            file.writeText("""{"schemaVersion":1,"unexpected":"not-a-valid-envelope"}""")
            val store = AgentApprovalCapabilityStore(file, sessionA)
            expectCapabilityCode("APPROVAL_STORE_SCHEMA_INVALID") {
                store.recoverAfterProcessRestart()
            }
            assertTrue(file.isFile)
        } finally {
            file.delete()
        }
    }

    @Test
    fun processRestartRevokesUnconsumedApprovalWithoutRestoringRawNonce() {
        val file = tempFile()
        try {
            val oldProcess = AgentApprovalCapabilityStore(file, sessionA)
            oldProcess.issue(binding(), elapsedNow)
            val newProcess = AgentApprovalCapabilityStore(file, sessionB)
            val recovered = newProcess.recoverAfterProcessRestart()
            assertEquals(AgentApprovalCapabilityState.REVOKED, recovered.single().state)
            assertEquals(sessionA, recovered.single().binding.processSessionId)
            assertEquals(AgentApprovalCapabilityState.REVOKED, newProcess.records().single().state)
        } finally {
            file.delete()
        }
    }

    @Test
    fun onlyOnePendingCapabilityMayExistAtATime() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            store.issue(binding(), elapsedNow)
            expectCapabilityCode("ANOTHER_APPROVAL_PENDING") {
                store.issue(binding().copy(stepId = "other-step"), elapsedNow + 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun invalidExpiryAndOversizedTtlAreRejected() {
        val file = tempFile()
        try {
            val store = AgentApprovalCapabilityStore(file, sessionA)
            expectCapabilityCode("APPROVAL_TTL_INVALID") {
                store.issue(binding(), elapsedNow, ttlMs = 61_000L)
            }
            expectCapabilityCode("APPROVAL_TTL_INVALID") {
                store.issue(binding(), elapsedNow, ttlMs = 999L)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun localTaskProposalIsNotDispatchedUntilAnExplicitApprovalCall() {
        val f = fixture()
        try {
            val approval = request(f)
            assertEquals(f.initial.id, approval.taskId)
            assertEquals("get_skydive_status", approval.toolName)
            assertEquals("device-runtime", approval.targetIdentity)
            assertEquals(AgentTaskRisk.READ_ONLY, approval.risk)
            assertEquals(0, f.dispatchCount.get())
            assertEquals(AgentTaskStepStatus.AWAITING_APPROVAL, f.taskStore.get(approval.taskId)!!.steps.single().status)
        } finally {
            f.close()
        }
    }

    @Test
    fun sameProcessActivityRecreationRetainsOnlyInMemoryApprovalHandle() {
        val f = fixture()
        try {
            val approval = request(f)
            val recreated = AgentTaskExecutionCoordinator(
                f.taskStore,
                f.approvalStore,
                f.executionJournal,
                gateSnapshot = f.gate,
                adapter = RegisteredAndroidTaskToolAdapter {
                    f.dispatchCount.incrementAndGet()
                    AgentTaskDispatchResult.AcceptedUnverified("recreated adapter accepted")
                },
                processSessionId = sessionA,
            )
            assertEquals(approval, recreated.pendingApproval())
            val result = recreated.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            )
            assertTrue(result is AgentTaskExecutionResult.AcceptedUnverified)
            assertEquals(1, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun statusReadDoesNotRequireDeviceActionGateButStillRequiresApproval() {
        val f = fixture()
        try {
            val approval = request(f)
            assertFalse(f.gate().canDispatch)
            val result = f.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            )
            assertTrue(result is AgentTaskExecutionResult.AcceptedUnverified)
            assertEquals(1, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun installedAppDispatchIsBlockedWhenArmedSessionIsLost() {
        val f = fixture(plans = listOf(openAppPlan()))
        try {
            val approval = request(f)
            expectCoordinatorCode("DEVICE_ACTION_GATE_NOT_ARMED") {
                f.coordinator.approve(
                    approval.taskId, approval.stepId, approval.checkpointRevision,
                    wallNow + 3, elapsedNow + 1,
                )
            }
            assertEquals(0, f.dispatchCount.get())
            assertEquals(AgentTaskStatus.CANCELLED, f.taskStore.get(approval.taskId)!!.status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, f.approvalStore.records().single().state)
        } finally {
            f.close()
        }
    }

    @Test
    fun installedAppDispatchRequiresAndRechecksArmedSession() {
        val f = fixture(
            plans = listOf(openAppPlan()),
            gateProvider = { ExecutionGateSnapshot(true, true, true, false) },
        )
        try {
            val approval = request(f)
            val result = f.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            )
            assertTrue(result is AgentTaskExecutionResult.AcceptedUnverified)
            assertEquals(1, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun permissionLossAfterApprovalRequestRevokesBeforeDispatch() {
        val reads = AtomicInteger()
        val f = fixture(
            plans = listOf(openAppPlan()),
            gateProvider = {
                if (reads.incrementAndGet() == 1) ExecutionGateSnapshot(true, true, true, false)
                else ExecutionGateSnapshot(true, false, false, true)
            },
        )
        try {
            val approval = request(f)
            expectCoordinatorCode("DEVICE_ACTION_GATE_NOT_ARMED") {
                f.coordinator.approve(
                    approval.taskId, approval.stepId, approval.checkpointRevision,
                    wallNow + 3, elapsedNow + 1,
                )
            }
            val graph = f.taskStore.get(approval.taskId)!!
            assertEquals(0, f.dispatchCount.get())
            assertEquals(AgentTaskStatus.CANCELLED, graph.status)
            assertEquals(AgentTaskStepStatus.CANCELLED, graph.steps.single().status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, f.approvalStore.records().single().state)
            assertTrue(f.executionJournal.records().isEmpty())
        } finally {
            f.close()
        }
    }

    @Test
    fun explicitDenialRevokesCapabilityAndNeverDispatches() {
        val f = fixture()
        try {
            val approval = request(f)
            val denied = f.coordinator.deny(
                approval.taskId, approval.stepId, approval.checkpointRevision, wallNow + 3,
            )
            assertEquals(AgentTaskStatus.CANCELLED, denied.status)
            assertEquals(AgentTaskStepStatus.DENIED, denied.steps.single().status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, f.approvalStore.records().single().state)
            assertEquals(0, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun userCancellationDuringApprovalInvalidatesCapability() {
        val f = fixture()
        try {
            val approval = request(f)
            val cancelled = f.coordinator.cancel(
                approval.taskId, approval.checkpointRevision, wallNow + 3,
            )
            assertEquals(AgentTaskStatus.CANCELLED, cancelled.status)
            assertEquals(AgentTaskStepStatus.CANCELLED, cancelled.steps.single().status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, f.approvalStore.records().single().state)
            expectCoordinatorCode("APPROVAL_NOT_PENDING") {
                f.coordinator.approve(
                    approval.taskId, approval.stepId, approval.checkpointRevision,
                    wallNow + 4, elapsedNow + 2,
                )
            }
        } finally {
            f.close()
        }
    }

    @Test
    fun pauseInvalidatesPendingApprovalWithoutDispatch() {
        val f = fixture()
        try {
            val approval = request(f)
            val paused = f.coordinator.pause(
                approval.taskId, approval.checkpointRevision, wallNow + 3,
            )
            assertEquals(AgentTaskStatus.PAUSED, paused.status)
            assertEquals(AgentTaskStepStatus.QUEUED, paused.steps.single().status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, f.approvalStore.records().single().state)
            assertEquals(0, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun dependencyBypassIsRejectedBeforeApprovalIsIssued() {
        val f = fixture(
            plans = listOf(
                statusPlan(),
                AgentTaskStepPlan(
                    id = "open-settings",
                    description = "Open Android Settings",
                    acceptanceCriteria = "Android accepts the exact launch request",
                    toolName = "open_installed_app",
                    arguments = mapOf(
                        "package_name" to "com.android.settings",
                        "reason" to "Open system settings for the requested task",
                    ),
                    dependsOn = listOf("read-status"),
                ),
            ),
        )
        try {
            expectCoordinatorCode("TASK_STEP_NOT_READY") {
                request(f, "open-settings")
            }
            assertTrue(f.approvalStore.records().isEmpty())
            assertEquals(0, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun staleApprovalUiRevisionCannotDispatch() {
        val f = fixture()
        try {
            val approval = request(f)
            val paused = f.taskStore.transitionTask(
                approval.taskId, AgentTaskStatus.PAUSED,
                wallNow + 3, approval.checkpointRevision,
            )
            expectCoordinatorCode("STALE_APPROVAL_REVISION") {
                f.coordinator.approve(
                    approval.taskId, approval.stepId, approval.checkpointRevision,
                    wallNow + 4, elapsedNow + 2,
                )
            }
            val cancelled = f.coordinator.cancel(
                approval.taskId, paused.checkpointRevision, wallNow + 5,
            )
            assertEquals(AgentTaskStatus.CANCELLED, cancelled.status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, f.approvalStore.records().single().state)
            assertEquals(0, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun toolCallBudgetExhaustionPreventsNextApproval() {
        val f = fixture(
            plans = listOf(statusPlan(), openAppPlan()),
            budget = AgentTaskBudget(maxSteps = 2, maxToolCalls = 1, maxElapsedMs = 60_000L),
        )
        try {
            val exhausted = f.planned.copy(toolCallsUsed = f.planned.budget.maxToolCalls)
            assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(exhausted, wallNow + 2))
            assertTrue(f.approvalStore.records().isEmpty())
            assertEquals(0, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun taskDeadlineExhaustionPreventsApproval() {
        val f = fixture(
            plans = listOf(statusPlan(timeoutMs = 1_000L)),
            budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 1, maxElapsedMs = 1_000L),
        )
        try {
            expectCoordinatorCode("TASK_STEP_NOT_READY") {
                f.coordinator.requestApproval(
                    f.planned.id, "read-status", f.planned.checkpointRevision,
                    wallNow + 1_001L, elapsedNow,
                )
            }
            assertEquals(0, f.dispatchCount.get())
            assertTrue(f.approvalStore.records().isEmpty())
        } finally {
            f.close()
        }
    }

    @Test
    fun adapterExceptionProducesUnknownOutcomeAndNeverRetries() {
        val f = fixture(adapter = RegisteredAndroidTaskToolAdapter {
            fThrowingAdapterCounter.incrementAndGet()
            throw IllegalStateException("unknown side-effect boundary")
        })
        try {
            val approval = request(f)
            val result = f.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            )
            assertTrue(result is AgentTaskExecutionResult.OutcomeUnknown)
            val graph = f.taskStore.get(approval.taskId)!!
            assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, graph.status)
            assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, graph.steps.single().status)
            assertEquals(1, fThrowingAdapterCounter.get())
            assertEquals(1, graph.toolCallsUsed)
        } finally {
            f.close()
        }
    }

    @Test
    fun acceptedPlatformDispatchRemainsUnverifiedAndBlocksAnotherDeviceAction() {
        val f = fixture()
        try {
            val approval = request(f)
            val result = f.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            )
            val accepted = result as AgentTaskExecutionResult.AcceptedUnverified
            assertEquals(AgentTaskStatus.RUNNING, accepted.graph.status)
            assertEquals(AgentTaskStepStatus.ACCEPTED_UNVERIFIED, accepted.graph.steps.single().status)
            assertEquals(1, accepted.graph.toolCallsUsed)
            assertEquals(1, accepted.graph.steps.single().attemptCount)
            assertTrue(accepted.graph.verificationEvidence.isEmpty())

            val secondProposal = f.coordinator.createLocalTask(
                input(id = "nx-m14-02"),
                wallNow + 10,
            )
            val secondPlanned = f.coordinator.acceptLocalTask(
                secondProposal.id, secondProposal.checkpointRevision, wallNow + 11,
            )
            expectCoordinatorCode("UNRESOLVED_DEVICE_ACTION_EXISTS") {
                f.coordinator.requestApproval(
                    secondPlanned.id,
                    secondPlanned.steps.single().id,
                    secondPlanned.checkpointRevision,
                    wallNow + 12,
                    elapsedNow + 2,
                )
            }
            assertEquals(AgentTaskStatus.PLANNED, f.taskStore.get(secondPlanned.id)!!.status)
            assertTrue(f.approvalStore.records().none { it.binding.taskId == secondPlanned.id })
            assertEquals(1, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun acceptedPlatformResultIsDurablyRecordedBeforeReturningUnverifiedState() {
        val f = fixture()
        try {
            val approval = request(f)
            val result = f.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            ) as AgentTaskExecutionResult.AcceptedUnverified

            assertEquals(AgentTaskStepStatus.ACCEPTED_UNVERIFIED, result.graph.steps.single().status)
            val receipt = f.executionJournal.records().single()
            assertEquals(AgentTaskExecutionReceiptState.ACCEPTED_UNVERIFIED, receipt.state)
            assertEquals("platform accepted request", receipt.platformResult)
            assertTrue(receipt.startedAtElapsedRealtimeMs <= receipt.completedAtElapsedRealtimeMs!!)
            assertEquals("get_skydive_status", receipt.toolName)
            assertEquals("device-runtime", receipt.targetIdentity)
            assertEquals(result.graph.checkpointRevision - 1, receipt.checkpointRevision)
        } finally {
            f.close()
        }
    }

    @Test
    fun dispatchTimeoutIsReconciledAsUnknownRatherThanRetried() {
        val f = fixture(
            plans = listOf(statusPlan(timeoutMs = 1_000L)),
            adapter = RegisteredAndroidTaskToolAdapter {
                Thread.sleep(1_100L)
                AgentTaskDispatchResult.AcceptedUnverified("returned after the configured timeout")
            },
        )
        try {
            val approval = request(f)
            val result = f.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            )
            assertTrue(result is AgentTaskExecutionResult.OutcomeUnknown)
            assertEquals(1, f.taskStore.get(approval.taskId)!!.toolCallsUsed)
        } finally {
            f.close()
        }
    }

    @Test
    fun processDeathBeforeDispatchRevokesApprovalAndCancelsTask() {
        val f = fixture()
        try {
            val approval = request(f)
            val newTaskStore = AgentTaskGraphStore(f.taskFile, sessionB)
            val recoveredTask = newTaskStore.recoverAfterProcessRestart(wallNow + 4).single()
            val newApprovalStore = AgentApprovalCapabilityStore(f.approvalFile, sessionB)
            val recoveredApprovals = newApprovalStore.recoverAfterProcessRestart()
            val newJournal = AgentTaskExecutionJournal(f.journalFile, sessionB)
            val afterRestart = AgentTaskExecutionCoordinator(
                newTaskStore, newApprovalStore, newJournal,
                gateSnapshot = f.gate,
                adapter = RegisteredAndroidTaskToolAdapter {
                    f.dispatchCount.incrementAndGet()
                    AgentTaskDispatchResult.AcceptedUnverified("should never be called")
                },
                processSessionId = sessionB,
            )
            assertEquals(AgentTaskStatus.CANCELLED, recoveredTask.status)
            assertEquals(AgentTaskStepStatus.CANCELLED, recoveredTask.steps.single().status)
            assertEquals(AgentApprovalCapabilityState.REVOKED, recoveredApprovals.single().state)
            assertNull(afterRestart.pendingApproval())
            assertEquals(0, f.dispatchCount.get())
        } finally {
            f.close()
        }
    }

    @Test
    fun processDeathAfterDispatchStartKeepsOutcomeUnknownWithoutReplay() {
        val f = fixture(adapter = RegisteredAndroidTaskToolAdapter {
            fThrowingAdapterCounter.incrementAndGet()
            throw IllegalStateException("platform outcome uncertain")
        })
        try {
            val approval = request(f)
            val result = f.coordinator.approve(
                approval.taskId, approval.stepId, approval.checkpointRevision,
                wallNow + 3, elapsedNow + 1,
            ) as AgentTaskExecutionResult.OutcomeUnknown
            val recovered = AgentTaskGraphStore(f.taskFile, sessionB)
                .recoverAfterProcessRestart(wallNow + 4).single()
            assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, recovered.status)
            assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, recovered.steps.single().status)
            assertEquals(1, fThrowingAdapterCounter.get())
            assertEquals(result.graph.toolCallsUsed, recovered.toolCallsUsed)
        } finally {
            f.close()
        }
    }

    @Test
    fun capabilityStoreRecoveryPreservesCorruptionInsteadOfResetting() {
        val file = tempFile()
        try {
            file.writeText("not-json")
            val store = AgentApprovalCapabilityStore(file, sessionA)
            expectCapabilityCode("APPROVAL_STORE_CORRUPT") {
                store.recoverAfterProcessRestart()
            }
            assertEquals("not-json", file.readText())
        } finally {
            file.delete()
        }
    }

    companion object {
        private val fThrowingAdapterCounter = AtomicInteger()
    }
}
