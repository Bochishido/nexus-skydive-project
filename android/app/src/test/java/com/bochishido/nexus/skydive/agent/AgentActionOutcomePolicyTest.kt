package com.bochishido.nexus.skydive.agent

import org.junit.Assert.assertEquals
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
    fun userDenialRemainsDenied() {
        assertEquals(
            AgentActionJournalStatus.DENIED,
            AgentActionOutcomePolicy.statusFor("DENIED_BY_USER: Rejected."),
        )
    }

    @Test
    fun unknownOrUnstructuredOutputNeverBecomesCompleted() {
        listOf(
            "",
            "Task completed successfully.",
            "unknown: some output",
            "LAUNCH_ACCEPTED without a delimiter",
            "COMPLETED: model says so",
        ).forEach { result ->
            assertEquals(
                "result=$result",
                AgentActionJournalStatus.OUTCOME_UNKNOWN,
                AgentActionOutcomePolicy.statusFor(result),
            )
        }
    }
}
