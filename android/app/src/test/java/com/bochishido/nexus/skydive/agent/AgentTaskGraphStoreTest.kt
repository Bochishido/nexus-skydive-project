package com.bochishido.nexus.skydive.agent

import java.io.File
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.*
import org.junit.Test

class AgentTaskGraphStoreTest {
    private val now = 1_800_000_000_000L
    private val sessionA = "11111111-1111-4111-8111-111111111111"
    private val sessionB = "22222222-2222-4222-8222-222222222222"

    private fun tempFile(): File = File.createTempFile("nexus-task-store", ".json").also { it.delete() }

    private fun graph(id: String = "nx-store-01"): AgentTaskGraph =
        AgentTaskGraphPolicy.create(
            AgentTaskGraphInput(
                objective = "Persist a bounded local device task",
                successCriteria = "The complete task checkpoint reloads without mutation",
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

    private fun createStoredApprovalPendingGraph(
        store: AgentTaskGraphStore,
        id: String = "nx-store-03",
    ): AgentTaskGraph {
        var value = graph(id)
        store.create(value)
        value = store.transitionTask(value.id, AgentTaskStatus.PLANNED, now + 1, value.checkpointRevision)
        value = store.transitionTask(
            value.id, AgentTaskStatus.AWAITING_APPROVAL, now + 2, value.checkpointRevision,
        )
        return store.transitionStep(
            value.id, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL,
            now + 3, value.checkpointRevision,
        )
    }

    private fun createStoredDispatchedGraph(
        store: AgentTaskGraphStore,
        id: String = "nx-store-02",
    ): AgentTaskGraph {
        var value = graph(id)
        store.create(value)
        value = store.transitionTask(value.id, AgentTaskStatus.PLANNED, now + 1, value.checkpointRevision)
        value = store.transitionTask(value.id, AgentTaskStatus.AWAITING_APPROVAL, now + 2, value.checkpointRevision)
        value = store.transitionStep(
            value.id, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL, now + 3, value.checkpointRevision,
        )
        value = store.transitionStep(
            value.id, "read-status", AgentTaskStepStatus.APPROVED, now + 4, value.checkpointRevision,
        )
        value = store.transitionTask(value.id, AgentTaskStatus.RUNNING, now + 5, value.checkpointRevision)
        value = store.transitionStep(
            value.id, "read-status", AgentTaskStepStatus.DISPATCHED, now + 6, value.checkpointRevision,
        )
        return value
    }

    private fun expectStoreCode(code: String, block: () -> Unit) {
        try {
            block()
            fail("Expected task-store error: $code")
        } catch (error: AgentTaskGraphStoreException) {
            assertEquals(code, error.code)
        }
    }

    @Test
    fun createAndReloadRoundTripsTheWholeTaskGraph() {
        val file = tempFile()
        try {
            val original = graph()
            val store = AgentTaskGraphStore(file, sessionA)
            store.create(original)
            assertEquals(original, AgentTaskGraphStore(file, sessionA).get(original.id))
            assertEquals(listOf(original), store.list())
            assertTrue(file.isFile)
            assertTrue(file.length() in 1..AgentTaskGraphStore.MAX_FILE_BYTES.toLong())
        } finally {
            file.delete()
        }
    }

    @Test
    fun policyTransitionUsesCompareAndSetRevisionAndPersistsNextRevision() {
        val file = tempFile()
        try {
            val store = AgentTaskGraphStore(file, sessionA)
            val original = graph()
            store.create(original)
            val planned = store.transitionTask(original.id, AgentTaskStatus.PLANNED, now + 1, 1)
            assertEquals(2L, planned.checkpointRevision)
            assertEquals(planned, store.get(original.id))
            expectStoreCode("CHECKPOINT_CONFLICT") {
                store.transitionTask(original.id, AgentTaskStatus.AWAITING_APPROVAL, now + 2, 1)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun createRejectsNonPristineLifecycleStateWithAnOtherwiseValidInitialRevision() {
        val pristine = graph()
        val planned = AgentTaskGraphPolicy.transitionTask(
            pristine, AgentTaskStatus.PLANNED, now + 1, pristine.checkpointRevision,
        ).copy(checkpointRevision = 1L)

        assertNull(AgentTaskGraphPolicy.validate(planned))
        expectStoreCode("TASK_INITIAL_STATE_INVALID") {
            AgentTaskGraphStore(tempFile(), sessionA).create(planned)
        }
    }

    @Test
    fun createRejectsNonInitialRevisionOnAnOtherwisePristineProposal() {
        val invalidRevision = graph().copy(
            checkpointRevision = 2L,
        )

        assertNull(AgentTaskGraphPolicy.validate(invalidRevision))
        expectStoreCode("NEW_TASK_REVISION_INVALID") {
            AgentTaskGraphStore(tempFile(), sessionA).create(invalidRevision)
        }
    }

    @Test
    fun createRejectsCancellationFlagOnNonCancelledProposal() {
        val invalidCancellation = graph().copy(cancellationRequested = true)

        expectStoreCode("TASK_GRAPH_INVALID:CANCELLATION_FLAG_STATE_MISMATCH") {
            AgentTaskGraphStore(tempFile(), sessionA).create(invalidCancellation)
        }
    }

    @Test
    fun createRejectsConsumedToolCallOnOtherwiseValidProposal() {
        val consumedCall = graph().copy(toolCallsUsed = 1)

        assertNull(AgentTaskGraphPolicy.validate(consumedCall))
        expectStoreCode("TASK_INITIAL_STATE_INVALID") {
            AgentTaskGraphStore(tempFile(), sessionA).create(consumedCall)
        }
    }

    @Test
    fun createRejectsNonQueuedStepOnOtherwiseValidProposal() {
        val pristine = graph()
        val nonQueued = pristine.copy(
            steps = pristine.steps.map { it.copy(status = AgentTaskStepStatus.AWAITING_APPROVAL) },
        )

        assertNull(AgentTaskGraphPolicy.validate(nonQueued))
        expectStoreCode("TASK_INITIAL_STATE_INVALID") {
            AgentTaskGraphStore(tempFile(), sessionA).create(nonQueued)
        }
    }

    @Test
    fun createRejectsPreviouslyAttemptedQueuedStep() {
        val pristine = graph()
        val attempted = pristine.copy(
            steps = pristine.steps.map { it.copy(attemptCount = 1) },
        )

        assertNull(AgentTaskGraphPolicy.validate(attempted))
        expectStoreCode("TASK_INITIAL_STATE_INVALID") {
            AgentTaskGraphStore(tempFile(), sessionA).create(attempted)
        }
    }

    @Test
    fun createRejectsNonEmptyVerificationEvidenceOnProposal() {
        val pristine = graph()
        val evidence = AgentTaskVerificationEvidence(
            id = pristine.steps.single().id,
            source = "test-observer",
            target = pristine.steps.single().targetIdentity,
            observedAtEpochMs = now,
            digestSha256 = "a".repeat(64),
        )
        val proposalWithEvidence = pristine.copy(verificationEvidence = listOf(evidence))

        assertNull(AgentTaskGraphPolicy.validate(proposalWithEvidence))
        expectStoreCode("TASK_INITIAL_STATE_INVALID") {
            AgentTaskGraphStore(tempFile(), sessionA).create(proposalWithEvidence)
        }
    }

    @Test
    fun storeTransitionApiCannotRewriteImmutablePlanFields() {
        val file = tempFile()
        try {
            val store = AgentTaskGraphStore(file, sessionA)
            val original = graph()
            store.create(original)
            val planned = store.transitionTask(original.id, AgentTaskStatus.PLANNED, now + 1, 1)
            assertEquals(original.objective, planned.objective)
            assertEquals(original.steps, planned.steps)
            assertEquals(original.successCriteria, planned.successCriteria)
        } finally {
            file.delete()
        }
    }

    @Test
    fun duplicateTaskIdsAndUnknownTaskReadsFailClosed() {
        val file = tempFile()
        try {
            val store = AgentTaskGraphStore(file, sessionA)
            val value = graph()
            store.create(value)
            expectStoreCode("TASK_ALREADY_EXISTS") { store.create(value) }
            assertNull(store.get("nx-does-not-exist"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun taskCapacityIsBounded() {
        val file = tempFile()
        try {
            val store = AgentTaskGraphStore(file, sessionA)
            repeat(AgentTaskGraphStore.MAX_TASKS) { index ->
                store.create(graph("nx-store-" + index.toString().padStart(2, '0')))
            }
            assertEquals(AgentTaskGraphStore.MAX_TASKS, store.list().size)
            expectStoreCode("TASK_CAPACITY_EXCEEDED") {
                store.create(graph("nx-store-overflow"))
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun separateStoreInstancesSerializeConcurrentUpdatesForTheSameFile() {
        val file = tempFile()
        try {
            val ready = CountDownLatch(4)
            val start = CountDownLatch(1)
            val failures = CopyOnWriteArrayList<Throwable>()
            val workers = (0 until 4).map { index ->
                Thread {
                    ready.countDown()
                    try {
                        if (!start.await(5, TimeUnit.SECONDS)) {
                            throw IllegalStateException("Concurrent store test start timed out.")
                        }
                        AgentTaskGraphStore(file, sessionA).create(
                            graph("nx-concurrent-" + index),
                        )
                    } catch (failure: Throwable) {
                        failures += failure
                    }
                }.also { it.start() }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            workers.forEach { it.join(5_000) }
            assertTrue("All store writers must finish.", workers.none { it.isAlive })
            assertTrue("Concurrent store writes failed: $failures", failures.isEmpty())
            assertEquals(4, AgentTaskGraphStore(file, sessionA).list().size)
        } finally {
            file.delete()
        }
    }

    @Test
    fun corruptedPayloadChecksumIsRejectedRatherThanReset() {
        val file = tempFile()
        try {
            AgentTaskGraphStore(file, sessionA).create(graph())
            val envelope = JSONObject(file.readText())
            val encoded = envelope.getString("payloadBase64")
            val changed = (if (encoded[0] == 'A') "B" else "A") + encoded.substring(1)
            envelope.put("payloadBase64", changed)
            file.writeText(envelope.toString())
            expectStoreCode("STORE_CHECKSUM_MISMATCH") {
                AgentTaskGraphStore(file, sessionA).list()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun unsupportedEnvelopeVersionIsRejected() {
        val file = tempFile()
        try {
            AgentTaskGraphStore(file, sessionA).create(graph())
            val envelope = JSONObject(file.readText()).put("envelopeVersion", 999)
            file.writeText(envelope.toString())
            expectStoreCode("STORE_ENVELOPE_VERSION_UNSUPPORTED") {
                AgentTaskGraphStore(file, sessionA).get("nx-store-01")
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun sameProcessActivityRecreationPreservesPendingApprovalAndDispatchedState() {
        val file = tempFile()
        try {
            val store = AgentTaskGraphStore(file, sessionA)
            val pending = createStoredApprovalPendingGraph(store, "nx-store-pending")
            val dispatched = createStoredDispatchedGraph(store, "nx-store-dispatched")
            val recreatedActivityStore = AgentTaskGraphStore(file, sessionA)

            val recovered = recreatedActivityStore.recoverAfterProcessRestart(now + 20)
            assertEquals(2, recovered.size)
            val pendingAfterRecreation = recreatedActivityStore.get(pending.id)!!
            assertEquals(AgentTaskStatus.AWAITING_APPROVAL, pendingAfterRecreation.status)
            assertEquals(AgentTaskStepStatus.AWAITING_APPROVAL, pendingAfterRecreation.steps.single().status)
            assertEquals(0, pendingAfterRecreation.toolCallsUsed)
            assertEquals(0, pendingAfterRecreation.steps.single().attemptCount)

            val dispatchedAfterRecreation = recreatedActivityStore.get(dispatched.id)!!
            assertEquals(AgentTaskStatus.RUNNING, dispatchedAfterRecreation.status)
            assertEquals(AgentTaskStepStatus.DISPATCHED, dispatchedAfterRecreation.steps.single().status)
            assertEquals(1, dispatchedAfterRecreation.toolCallsUsed)
            assertEquals(1, dispatchedAfterRecreation.steps.single().attemptCount)
        } finally {
            file.delete()
        }
    }

    @Test
    fun newProcessReconcilesDispatchedWorkToOutcomeUnknownAndIsIdempotent() {
        val file = tempFile()
        try {
            val oldProcessStore = AgentTaskGraphStore(file, sessionA)
            val original = createStoredDispatchedGraph(oldProcessStore)
            val newProcessStore = AgentTaskGraphStore(file, sessionB)
            val recovered = newProcessStore.recoverAfterProcessRestart(now + 20).single()
            assertEquals(AgentTaskStatus.OUTCOME_UNKNOWN, recovered.status)
            assertEquals(AgentTaskStepStatus.OUTCOME_UNKNOWN, recovered.steps.single().status)
            assertEquals(1, recovered.toolCallsUsed)
            assertEquals(1, recovered.steps.single().attemptCount)
            assertEquals(recovered, newProcessStore.recoverAfterProcessRestart(now + 30).single())
        } finally {
            file.delete()
        }
    }

    @Test
    fun processRestartCancelsUnconsumedApprovalWithoutReplayingIt() {
        val file = tempFile()
        try {
            val oldProcessStore = AgentTaskGraphStore(file, sessionA)
            val pending = createStoredApprovalPendingGraph(oldProcessStore)
            assertEquals(pending, oldProcessStore.get(pending.id))
            assertEquals(AgentTaskStepStatus.AWAITING_APPROVAL, pending.steps.single().status)
            assertEquals(0, pending.toolCallsUsed)
            assertEquals(0, pending.steps.single().attemptCount)

            val newProcessStore = AgentTaskGraphStore(file, sessionB)
            val recovered = newProcessStore.recoverAfterProcessRestart(now + 10).single()

            assertEquals(AgentTaskStatus.CANCELLED, recovered.status)
            assertEquals(AgentTaskStepStatus.CANCELLED, recovered.steps.single().status)
            assertEquals(0, recovered.toolCallsUsed)
            assertEquals(0, recovered.steps.single().attemptCount)
            assertNull(AgentTaskGraphPolicy.nextStepReadyForApproval(recovered, now + 11))
            assertEquals(recovered, newProcessStore.recoverAfterProcessRestart(now + 12).single())
        } finally {
            file.delete()
        }
    }

    @Test
    fun activeTaskCannotBeDeletedButTerminalTaskCanBeDeletedIndividually() {
        val file = tempFile()
        try {
            val store = AgentTaskGraphStore(file, sessionA)
            val initial = graph()
            store.create(initial)
            expectStoreCode("ACTIVE_TASK_CANNOT_BE_DELETED") {
                store.deleteTerminalTask(initial.id, expectedRevision = 1)
            }
            val cancelled = store.transitionTask(
                initial.id, AgentTaskStatus.CANCELLED, now + 1, expectedRevision = 1,
            )
            store.deleteTerminalTask(cancelled.id, expectedRevision = 2)
            assertTrue(store.list().isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test
    fun storeRejectsReadsAndWritesBeforeProcessRestartReconciliation() {
        val file = tempFile()
        try {
            val original = graph()
            AgentTaskGraphStore(file, sessionA).create(original)
            val newProcess = AgentTaskGraphStore(file, sessionB)

            expectStoreCode("PROCESS_RESTART_RECONCILIATION_REQUIRED") {
                newProcess.get(original.id)
            }
            expectStoreCode("PROCESS_RESTART_RECONCILIATION_REQUIRED") {
                newProcess.list()
            }
            expectStoreCode("PROCESS_RESTART_RECONCILIATION_REQUIRED") {
                newProcess.create(graph("nx-store-02"))
            }

            val recovered = newProcess.recoverAfterProcessRestart(now + 10)
            assertEquals(1, recovered.size)
            assertEquals(AgentTaskStatus.CANCELLED, recovered.single().status)
            assertEquals(AgentTaskStepStatus.CANCELLED, recovered.single().steps.single().status)
            assertEquals(recovered.single(), newProcess.get(original.id))
        } finally {
            file.delete()
        }
    }

    @Test
    fun recoveryOfCorruptSnapshotDoesNotReplaceItWithAnEmptyStore() {
        val file = tempFile()
        try {
            AgentTaskGraphStore(file, sessionA).create(graph())
            val originalBytes = file.readBytes()
            file.writeText("{ definitely not valid json")
            expectStoreCode("TASK_STORE_CORRUPT") {
                AgentTaskGraphStore(file, sessionB).recoverAfterProcessRestart(now + 10)
            }
            assertEquals("{ definitely not valid json", file.readText())
            assertTrue(originalBytes.isNotEmpty())
        } finally {
            file.delete()
        }
    }
}
