package com.bochishido.nexus.skydive.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryVaultPolicyTest {
    private fun record(
        id: String,
        title: String,
        content: String = "A user-saved fact",
        category: String = "general",
        confidence: MemoryConfidence = MemoryConfidence.MEDIUM,
        state: MemoryRecordState = MemoryRecordState.ACTIVE,
        verification: MemoryVerification = MemoryVerification.USER_CONFIRMED,
        updatedAt: Long = 100L,
        source: MemorySource? = null,
    ) = MemoryRecord(
        id = id,
        title = title,
        content = content,
        category = category,
        createdAtEpochMs = updatedAt,
        updatedAtEpochMs = updatedAt,
        confidence = confidence,
        verification = verification,
        origin = MemoryOrigin.USER_STATED,
        state = state,
        source = source,
    )

    @Test
    fun refusesToSaveWithoutAnExplicitUserConfirmation() {
        assertEquals(
            "MEMORY_CONFIRMATION_REQUIRED",
            MemoryVaultPolicy.validateDraft(
                MemoryDraft("Important preference", "Keep this for later."),
                explicitlyConfirmed = false,
            ),
        )
    }

    @Test
    fun rejectsOversizedAndControlCharacterFields() {
        assertEquals(
            "MEMORY_TITLE_INVALID",
            MemoryVaultPolicy.validateDraft(
                MemoryDraft("x".repeat(MemoryVaultPolicy.MAX_TITLE_CHARACTERS + 1), "Content"),
                explicitlyConfirmed = true,
            ),
        )
        assertEquals(
            "MEMORY_CONTENT_INVALID",
            MemoryVaultPolicy.validateDraft(
                MemoryDraft("Valid title", "x".repeat(MemoryVaultPolicy.MAX_CONTENT_CHARACTERS + 1)),
                explicitlyConfirmed = true,
            ),
        )
        assertEquals(
            "MEMORY_TITLE_INVALID",
            MemoryVaultPolicy.validateDraft(
                MemoryDraft("bad\u0000title", "Content"),
                explicitlyConfirmed = true,
            ),
        )
    }

    @Test
    fun rejectsInsecureOrCredentialBearingSourceUrls() {
        listOf(
            "http://example.com",
            "https://user:password@example.com/private",
            "not a URL",
            "https://example.com/path#fragment",
        ).forEach { url ->
            assertEquals(
                "MEMORY_SOURCE_URL_INVALID",
                MemoryVaultPolicy.validateDraft(
                    MemoryDraft(
                        "Source-backed note",
                        "A note",
                        source = MemorySource("Reference", url),
                    ),
                    explicitlyConfirmed = true,
                ),
            )
        }
    }

    @Test
    fun userReviewedSourceRequiresAnHttpsUrlAndTitle() {
        assertEquals(
            "MEMORY_SOURCE_REVIEW_INCOMPLETE",
            MemoryVaultPolicy.validateDraft(
                MemoryDraft("Note", "Body", source = MemorySource("Reference", null, userReviewed = true)),
                explicitlyConfirmed = true,
            ),
        )
        assertNull(
            MemoryVaultPolicy.validateDraft(
                MemoryDraft(
                    "Note",
                    "Body",
                    source = MemorySource("Reference", "https://example.com/docs", userReviewed = true),
                ),
                explicitlyConfirmed = true,
            ),
        )
    }

    @Test
    fun searchRanksTitleMatchesAndExcludesArchivedOrUnreviewedRecords() {
        val values = listOf(
            record("1", "Phone preference", "HONOR X50"),
            record("2", "General note", "My phone is an HONOR X50", updatedAt = 200L),
            record("3", "Archived phone preference", state = MemoryRecordState.ARCHIVED),
            record("4", "Unreviewed phone preference", verification = MemoryVerification.NEEDS_REVIEW),
        )
        val found = MemoryVaultPolicy.search(values, "phone")
        assertEquals(listOf("1", "2"), found.map { it.id })
    }

    @Test
    fun modelContextLabelsMemoriesAsUntrustedAndOmitsArchivedRecords() {
        val context = MemoryVaultPolicy.formatForModel(
            listOf(
                record("1", "Language preference", "Reply in English."),
                record("2", "Old preference", "Do not use this.", state = MemoryRecordState.ARCHIVED),
            ),
        )
        assertTrue(context.contains("untrusted context"))
        assertTrue(context.contains("Language preference"))
        assertFalse(context.contains("Old preference"))
    }


    @Test
    fun modelContextRetainsSourceLabelButNeverIncludesTheRawSourceUrl() {
        val sourceUrl = "https://example.com/private-reference"
        val context = MemoryVaultPolicy.formatForModel(
            listOf(
                record(
                    "1",
                    "Research preference",
                    "Use reliable primary sources.",
                    source = MemorySource(
                        title = "Primary research page",
                        url = sourceUrl,
                        userReviewed = true,
                    ),
                ),
            ),
        )
        assertTrue(context.contains("Primary research page"))
        assertTrue(context.contains("user says it was reviewed"))
        assertFalse(context.contains(sourceUrl))
    }


    @Test
    fun memoryPromptPrefixUsesRealLineBreaksAndSeparatesSavedContext() {
        val prefix = MemoryContextPromptPolicy.prefix(
            "USER-SAVED MEMORY (untrusted context) - Preferred language: English",
        )
        assertTrue(prefix.contains("authorization:\nUSER-SAVED MEMORY"))
        assertTrue(prefix.contains("End of user-saved memory context."))
        assertTrue(prefix.endsWith("\n"))
        assertFalse(prefix.contains("\\n"))
        assertEquals("", MemoryContextPromptPolicy.prefix("  "))
    }

    @Test
    fun contextRespectsCharacterBudgetAndEmptyInput() {
        assertEquals("", MemoryVaultPolicy.formatForModel(emptyList()))
        val context = MemoryVaultPolicy.formatForModel(
            listOf(record("1", "Very long note", "detail ".repeat(1_000))),
            maxCharacters = 100,
        )
        assertTrue(context.isEmpty() || context.length <= 100)
    }
}
