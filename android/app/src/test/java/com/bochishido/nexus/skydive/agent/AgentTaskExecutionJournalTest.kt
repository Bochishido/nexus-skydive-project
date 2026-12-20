package com.bochishido.nexus.skydive.agent

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AgentTaskExecutionJournalTest {
    private val session = "11111111-1111-4111-8111-111111111111"
    private val otherSession = "22222222-2222-4222-8222-222222222222"
    private val now = 42_000L

    private fun tempFile(): File =
        File.createTempFile("nexus-m14-journal", ".json").also { it.delete() }

    private fun dispatchedGraph(): AgentTaskGraph {
        val plan = AgentTaskStepPlan(
            id = "read-status",
            description = "Read local runtime status",
            acceptanceCriteria = "A direct runtime result is persisted",
            toolName = "get_skydive_status",
            timeoutMs = 5_000L,
        )
        val input = AgentTaskGraphInput(
            id = "nx-journal-01",
            objective = "Record a local platform result",
            successCriteria = "An exact adapter result is durable",
            steps = listOf(plan),
            budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 1, maxElapsedMs = 10_000L),
        )
        var graph = AgentTaskGraphPolicy.create(input, 1_800_000_000_000L)
        graph = AgentTaskGraphPolicy.transitionTask(
            graph, AgentTaskStatus.PLANNED, 1_800_000_000_001L, graph.checkpointRevision,
        )
        graph = AgentTaskGraphPolicy.transitionTask(
            graph, AgentTaskStatus.AWAITING_APPROVAL, 1_800_000_000_002L, graph.checkpointRevision,
        )
        graph = AgentTaskGraphPolicy.transitionStep(
            graph, "read-status", AgentTaskStepStatus.AWAITING_APPROVAL,
            1_800_000_000_003L, graph.checkpointRevision,
        )
        graph = AgentTaskGraphPolicy.transitionStep(
            graph, "read-status", AgentTaskStepStatus.APPROVED,
            1_800_000_000_004L, graph.checkpointRevision,
        )
        graph = AgentTaskGraphPolicy.transitionTask(
            graph, AgentTaskStatus.RUNNING, 1_800_000_000_005L, graph.checkpointRevision,
        )
        graph = AgentTaskGraphPolicy.transitionStep(
            graph, "read-status", AgentTaskStepStatus.DISPATCHED,
            1_800_000_000_006L, graph.checkpointRevision,
        )
        return graph
    }

    private fun expectCode(code: String, block: () -> Unit) {
        try {
            block()
            fail("Expected execution-journal failure: $code")
        } catch (failure: AgentTaskExecutionJournalException) {
            assertEquals(code, failure.code)
        }
    }

    @Test
    fun dispatchStartIsDurableBeforeAnyAdapterResultExists() {
        val file = tempFile()
        try {
            val graph = dispatchedGraph()
            val step = graph.steps.single()
            val receipt = AgentTaskExecutionJournal(file, session)
                .recordDispatchStarted(graph, step, now)

            assertEquals(AgentTaskExecutionReceiptState.DISPATCH_STARTED, receipt.state)
            assertNull(receipt.platformResult)
            assertNull(receipt.completedAtElapsedRealtimeMs)
            val reopened = AgentTaskExecutionJournal(file, otherSession).records().single()
            assertEquals(receipt, reopened)
        } finally {
            file.delete()
        }
    }

    @Test
    fun exactPlatformResultIsPersistedAndCannotBeOverwritten() {
        val file = tempFile()
        try {
            val graph = dispatchedGraph()
            val journal = AgentTaskExecutionJournal(file, session)
            val started = journal.recordDispatchStarted(graph, graph.steps.single(), now)
            val exactResult = "Android accepted the local status observation: model=ready; actionGate=disarmed."
            val final = journal.recordOutcome(
                started.receiptId,
                AgentTaskExecutionReceiptState.ACCEPTED_UNVERIFIED,
                exactResult,
                now + 5,
            )
            assertEquals(exactResult, final.platformResult)
            assertEquals(AgentTaskExecutionReceiptState.ACCEPTED_UNVERIFIED, final.state)
            assertEquals(final, AgentTaskExecutionJournal(file, otherSession).records().single())
            expectCode("RECEIPT_ALREADY_FINAL") {
                journal.recordOutcome(
                    started.receiptId,
                    AgentTaskExecutionReceiptState.OUTCOME_UNKNOWN,
                    "must not overwrite accepted result",
                    now + 6,
                )
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun dispatchStartWithoutFinalResultRemainsAnUncertainReceiptAfterRestart() {
        val file = tempFile()
        try {
            val graph = dispatchedGraph()
            val started = AgentTaskExecutionJournal(file, session)
                .recordDispatchStarted(graph, graph.steps.single(), now)
            val recovered = AgentTaskExecutionJournal(file, otherSession).records().single()
            assertEquals(started.receiptId, recovered.receiptId)
            assertEquals(AgentTaskExecutionReceiptState.DISPATCH_STARTED, recovered.state)
            assertNull(recovered.platformResult)
        } finally {
            file.delete()
        }
    }

    @Test
    fun oversizedAndMissingPlatformResultsAreRejected() {
        val file = tempFile()
        try {
            val graph = dispatchedGraph()
            val journal = AgentTaskExecutionJournal(file, session)
            val started = journal.recordDispatchStarted(graph, graph.steps.single(), now)
            expectCode("PLATFORM_RESULT_REQUIRED") {
                journal.recordOutcome(
                    started.receiptId, AgentTaskExecutionReceiptState.ACCEPTED_UNVERIFIED,
                    null, now + 1,
                )
            }
            expectCode("PLATFORM_RESULT_TOO_LARGE") {
                journal.recordOutcome(
                    started.receiptId, AgentTaskExecutionReceiptState.ACCEPTED_UNVERIFIED,
                    "x".repeat(AgentTaskExecutionJournal.MAX_RESULT_CHARS + 1), now + 1,
                )
            }
            assertEquals(AgentTaskExecutionReceiptState.DISPATCH_STARTED, journal.records().single().state)
        } finally {
            file.delete()
        }
    }

    @Test
    fun malformedReceiptSnapshotFailsClosedAndRemainsPreserved() {
        val file = tempFile()
        try {
            file.writeText("not-json")
            expectCode("EXECUTION_JOURNAL_CORRUPT") {
                AgentTaskExecutionJournal(file, session).records()
            }
            assertEquals("not-json", file.readText())
        } finally {
            file.delete()
        }
    }

    @Test
    fun duplicateDispatchStartForTheSameStepIsRejected() {
        val file = tempFile()
        try {
            val graph = dispatchedGraph()
            val journal = AgentTaskExecutionJournal(file, session)
            journal.recordDispatchStarted(graph, graph.steps.single(), now)
            expectCode("DUPLICATE_TASK_STEP_RECEIPT") {
                journal.recordDispatchStarted(graph, graph.steps.single(), now + 1)
            }
            assertEquals(1, journal.records().size)
        } finally {
            file.delete()
        }
    }
}
