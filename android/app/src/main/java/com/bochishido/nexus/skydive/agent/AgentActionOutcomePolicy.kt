package com.bochishido.nexus.skydive.agent

/**
 * Converts an explicit, allowlisted Android tool result into a journal state.
 *
 * A submitted intent is not proof that the target UI changed. Unknown result
 * formats are intentionally classified as OUTCOME_UNKNOWN, never COMPLETED.
 */
object AgentActionOutcomePolicy {
    fun statusFor(result: String): AgentActionJournalStatus {
        val marker = result.substringBefore(':', missingDelimiterValue = "").trim()
        return when (marker) {
            "LAUNCH_ACCEPTED" -> AgentActionJournalStatus.ACCEPTED_UNVERIFIED
            "ACCESSIBILITY_CLICK_ACCEPTED_UNVERIFIED" -> AgentActionJournalStatus.ACCEPTED_UNVERIFIED
            "REQUEST_ARMED" -> AgentActionJournalStatus.ACCEPTED_PENDING_OBSERVATION
            "OBSERVATION_READ",
            "STATUS_READ",
            "CLEARED" -> AgentActionJournalStatus.COMPLETED
            "BLOCKED",
            "NOT_EXECUTED",
            "LAUNCH_FAILED",
            "ACCESSIBILITY_CLICK_FAILED",
            "ACCESSIBILITY_CLICK_NOT_EXECUTED" -> AgentActionJournalStatus.FAILED,
            "NO_OBSERVATION" -> AgentActionJournalStatus.FAILED
            else -> AgentActionJournalStatus.OUTCOME_UNKNOWN
        }
    }
}
