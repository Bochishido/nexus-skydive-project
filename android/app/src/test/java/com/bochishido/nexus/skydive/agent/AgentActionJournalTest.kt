package com.bochishido.nexus.skydive.agent

import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class AgentActionJournalTest {
    private fun tempFile(): File = File.createTempFile("nexus-action-journal", ".json").also {
        it.delete()
    }

    private fun id() = UUID.randomUUID().toString()

    @Test
    fun writesAndReadsOnlyBoundedActionMetadata() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            val entries = journal.append(
                actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.PROPOSED, 100,
            )
            assertEquals(1, entries.size)
            assertTrue(file.readText().contains("com.android.settings"))
            assertFalse(file.readText().contains("reason"))
            assertEquals(entries, AgentActionJournal(file).recent())
        } finally {
            file.delete()
        }
    }

    @Test
    fun dispatchStartedIsRecoveredAsUnknownAndNeverReplayed() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.PROPOSED, 100)
            journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.APPROVED, 101)
            journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.ACTION_STARTED, 102)

            val recovered = journal.recoverInterrupted(200)
            assertEquals(AgentActionJournalStatus.OUTCOME_UNKNOWN, recovered.last().status)
            assertTrue(recovered.last().summary.contains("never replayed"))
            assertEquals(recovered, AgentActionJournal(file).recent())
            assertEquals(recovered, journal.recoverInterrupted(300))
        } finally {
            file.delete()
        }
    }

    @Test
    fun expiredApprovalIsTerminalAndNeverDispatches() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.PROPOSED, 100)
            val expired = journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.EXPIRED, 30_101)

            assertEquals(AgentActionJournalStatus.EXPIRED, expired.last().status)
            assertTrue(expired.last().summary.contains("expired"))
            assertEquals(expired, journal.recoverInterrupted(40_000))
            assertThrows(IllegalArgumentException::class.java) {
                journal.append(actionId, "click_accessible_element", "com.example.app",
                    AgentActionJournalStatus.APPROVED, 30_102)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun proposalAndApprovalWithoutDispatchAreCancelledOnRestart() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "get_skydive_status", null,
                AgentActionJournalStatus.PROPOSED, 100)
            journal.append(actionId, "get_skydive_status", null,
                AgentActionJournalStatus.APPROVED, 101)

            val recovered = journal.recoverInterrupted(200)
            assertEquals(AgentActionJournalStatus.CANCELLED_AFTER_RESTART, recovered.last().status)
        } finally {
            file.delete()
        }
    }

    @Test
    fun retainedPendingApprovalIsNotCancelledOnActivityRecreation() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "get_skydive_status", null,
                AgentActionJournalStatus.PROPOSED, 100)
            val recovered = journal.recoverInterrupted(200, preservedApprovalId = actionId)
            assertEquals(AgentActionJournalStatus.PROPOSED, recovered.last().status)
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsInvalidStateTransitionsAndPackageRebinding() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.PROPOSED, 100)
            assertThrows(IllegalArgumentException::class.java) {
                journal.append(actionId, "open_installed_app", "com.android.settings",
                    AgentActionJournalStatus.ACTION_STARTED, 101)
            }
            assertThrows(IllegalArgumentException::class.java) {
                journal.append(actionId, "open_installed_app", "com.example.other",
                    AgentActionJournalStatus.APPROVED, 101)
            }
        } finally {
            file.delete()
        }
    }


    @Test
    fun acceptedLaunchIsNotRecordedAsVerifiedCompletion() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.PROPOSED, 100)
            journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.APPROVED, 101)
            journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.ACTION_STARTED, 102)
            val accepted = journal.append(actionId, "open_installed_app", "com.android.settings",
                AgentActionJournalStatus.ACCEPTED_UNVERIFIED, 103)

            assertEquals(AgentActionJournalStatus.ACCEPTED_UNVERIFIED, accepted.last().status)
            assertTrue(accepted.last().summary.contains("not verified"))
            assertEquals(accepted, AgentActionJournal(file).recent())
            val recovered = journal.recoverInterrupted(200)
            assertEquals(AgentActionJournalStatus.OUTCOME_UNKNOWN, recovered.last().status)
            assertThrows(IllegalArgumentException::class.java) {
                journal.append(actionId, "open_installed_app", "com.android.settings",
                    AgentActionJournalStatus.COMPLETED, 104)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun observationRequestIsRecordedAsPendingRatherThanCompleted() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "request_screen_observation", null,
                AgentActionJournalStatus.PROPOSED, 100)
            journal.append(actionId, "request_screen_observation", null,
                AgentActionJournalStatus.APPROVED, 101)
            journal.append(actionId, "request_screen_observation", null,
                AgentActionJournalStatus.ACTION_STARTED, 102)
            val accepted = journal.append(actionId, "request_screen_observation", null,
                AgentActionJournalStatus.ACCEPTED_PENDING_OBSERVATION, 103)

            assertEquals(AgentActionJournalStatus.ACCEPTED_PENDING_OBSERVATION, accepted.last().status)
            assertTrue(accepted.last().summary.contains("observation pending"))
            val recovered = journal.recoverInterrupted(200)
            assertEquals(AgentActionJournalStatus.CANCELLED_AFTER_RESTART, recovered.last().status)
        } finally {
            file.delete()
        }
    }

    @Test
    fun queuedAccessibilityClickBecomesUnknownAfterProcessRestart() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.PROPOSED, 100)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.APPROVED, 101)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.ACTION_STARTED, 102)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.ACTION_QUEUED_FOR_TARGET, 103)

            val recovered = journal.recoverInterrupted(200)
            assertEquals(AgentActionJournalStatus.OUTCOME_UNKNOWN, recovered.last().status)
            assertTrue(recovered.last().summary.contains("never replayed"))
            assertEquals(recovered, AgentActionJournal(file).recent())
            assertThrows(IllegalArgumentException::class.java) {
                journal.append(actionId, "click_accessible_element", "com.example.app",
                    AgentActionJournalStatus.ACTION_STARTED, 201)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun liveQueuedClickCanSurviveActivityRecreationButNotProcessRestart() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.PROPOSED, 100)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.APPROVED, 101)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.ACTION_STARTED, 102)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.ACTION_QUEUED_FOR_TARGET, 103)

            val duringActivityRecreation = journal.recoverInterrupted(
                nowEpochMs = 200,
                preservedApprovalId = actionId,
            )
            assertEquals(AgentActionJournalStatus.ACTION_QUEUED_FOR_TARGET,
                duringActivityRecreation.last().status)

            // A new process has no live AccessibilityService pending ID, so
            // the same durable queue becomes unknown and is never replayed.
            val afterProcessRestart = journal.recoverInterrupted(
                nowEpochMs = 300,
                preservedApprovalId = null,
            )
            assertEquals(AgentActionJournalStatus.OUTCOME_UNKNOWN,
                afterProcessRestart.last().status)
            assertTrue(afterProcessRestart.last().summary.contains("never replayed"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun queuedAccessibilityClickCanOnlyFinishAsUnverifiedOrSafeTerminalResult() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            val actionId = id()
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.PROPOSED, 100)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.APPROVED, 101)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.ACTION_STARTED, 102)
            journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.ACTION_QUEUED_FOR_TARGET, 103)
            val accepted = journal.append(actionId, "click_accessible_element", "com.example.app",
                AgentActionJournalStatus.ACCEPTED_UNVERIFIED, 104)

            assertEquals(AgentActionJournalStatus.ACCEPTED_UNVERIFIED, accepted.last().status)
            assertTrue(accepted.last().summary.contains("not verified"))
            assertEquals(
                AgentActionJournalStatus.OUTCOME_UNKNOWN,
                journal.recoverInterrupted(200).last().status,
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun capsJournalAtOneHundredEntries() {
        val file = tempFile()
        try {
            val journal = AgentActionJournal(file)
            repeat(AgentActionJournal.MAX_ENTRIES + 10) { index ->
                val actionId = id()
                journal.append(actionId, "get_skydive_status", null,
                    AgentActionJournalStatus.PROPOSED, index.toLong())
                journal.append(actionId, "get_skydive_status", null,
                    AgentActionJournalStatus.APPROVED, index.toLong() + 1)
                journal.append(actionId, "get_skydive_status", null,
                    AgentActionJournalStatus.ACTION_STARTED, index.toLong() + 2)
                journal.append(actionId, "get_skydive_status", null,
                    AgentActionJournalStatus.COMPLETED, index.toLong() + 3)
            }
            assertEquals(AgentActionJournal.MAX_ENTRIES, journal.recent().size)
            assertTrue(file.length() < AgentActionJournal.MAX_FILE_BYTES)
        } finally {
            file.delete()
        }
    }
}
