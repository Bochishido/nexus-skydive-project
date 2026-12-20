package com.bochishido.nexus.skydive.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentActionOutcomePolicyTest {
    @Test
    fun acceptedAndroidLaunchRemainsUnverified() {
        assertEquals(
            AgentActionJournalStatus.ACCEPTED_UNVERIFIED,
            AgentActionOutcomePolicy.statusFor(
                "LAUNCH_ACCEPTED: Android accepted the request; resulting screen not inspected.",
            ),
        )
    }

    @Test
    fun acceptedObservationRequestRemainsPending() {
        assertEquals(
            AgentActionJournalStatus.ACCEPTED_PENDING_OBSERVATION,
            AgentActionOutcomePolicy.statusFor(
                "REQUEST_ARMED: Waiting for the user to switch to the target app.",
            ),
        )
    }

    @Test
    fun explicitReadAndClearResultsAreCompleted() {
        listOf(
            "OBSERVATION_READ: filtered screen text",
            "STATUS_READ: model ready",
            "CLEARED: in-memory observation removed",
        ).forEach { result ->
            assertEquals(
                "result=$result",
                AgentActionJournalStatus.COMPLETED,
                AgentActionOutcomePolicy.statusFor(result),
            )
        }
    }

    @Test
    fun explicitNoExecutionResultsAreFailed() {
        listOf("BLOCKED", "NOT_EXECUTED", "LAUNCH_FAILED", "NO_OBSERVATION").forEach { marker ->
            assertEquals(
                "marker=$marker",
                AgentActionJournalStatus.FAILED,
                AgentActionOutcomePolicy.statusFor("$marker: No side effect occurred."),
            )
        }
    }

    @Test
    fun unknownOrUnstructuredOutputNeverBecomesCompleted() {
        listOf(
            "",
            "Task completed successfully.",
            "unknown: some output",
            "LAUNCH_ACCEPTED without a delimiter",
            "COMPLETED: model says so",
            "DENIED_BY_USER: this decision must be journaled before dispatch",
        ).forEach { result ->
            assertEquals(
                "result=$result",
                AgentActionJournalStatus.OUTCOME_UNKNOWN,
                AgentActionOutcomePolicy.statusFor(result),
            )
        }
    }

    @Test
    fun completedJournalLabelRequiresExplicitConfirmation() {
        assertTrue(AgentActionJournalStatus.COMPLETED.label.contains("explicitly confirmed"))
        assertFalse(AgentActionJournalStatus.COMPLETED.label.contains("Android accepted"))
    }
}
