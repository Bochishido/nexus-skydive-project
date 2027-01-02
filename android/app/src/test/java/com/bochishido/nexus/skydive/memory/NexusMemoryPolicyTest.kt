package com.bochishido.nexus.skydive.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusMemoryPolicyTest {
    private fun draft(
        approved: Boolean = true,
        title: String = "Work preference",
        content: String = "Prefer concise written plans with explicit verification.",
        origin: MemoryOrigin = MemoryOrigin.USER_STATED,
        verification: MemoryVerification = MemoryVerification.USER_STATED,
        sources: List<MemorySource> = emptyList(),
    ) = MemoryDraft(
        title = title,
        content = content,
        kind = MemoryKind.CORE,
        origin = origin,
        confidence = MemoryConfidence.UNRATED,
        verification = verification,
        sources = sources,
        explicitlyApproved = approved,
    )

    private fun record(
        origin: MemoryOrigin = MemoryOrigin.USER_STATED,
        verification: MemoryVerification = MemoryVerification.USER_STATED,
        status: MemoryStatus = MemoryStatus.ACTIVE,
    ) = MemoryRecord(
        id = "memory-0001",
        title = "Work preference",
        content = "Prefer concise written plans with explicit verification.",
        kind = MemoryKind.CORE,
        origin = origin,
        confidence = MemoryConfidence.UNRATED,
        verification = verification,
        status = status,
        createdAtEpochMillis = 1_000L,
        updatedAtEpochMillis = 1_000L,
        lastAccessedAtEpochMillis = null,
        accessCount = 0,
        sources = emptyList(),
    )

    @Test
    fun requiresExplicitApprovalBeforeSaving() {
        assertEquals("MEMORY_REVIEW_REQUIRED", MemoryPolicy.validateDraft(draft(approved = false)))
        assertEquals(null, MemoryPolicy.validateDraft(draft(approved = true)))
    }

    @Test
    fun rejectsBlankAndOversizedContent() {
        assertEquals("MEMORY_TITLE_INVALID", MemoryPolicy.validateDraft(draft(title = "   ")))
        assertEquals("MEMORY_CONTENT_INVALID", MemoryPolicy.validateDraft(draft(content = " ")))
        assertEquals(
            "MEMORY_CONTENT_TOO_LONG",
            MemoryPolicy.validateDraft(draft(content = "x".repeat(MemoryPolicy.MAX_CONTENT_CHARACTERS + 1))),
        )
        assertEquals(
            "MEMORY_TITLE_TOO_LONG",
            MemoryPolicy.validateDraft(draft(title = "x".repeat(MemoryPolicy.MAX_TITLE_CHARACTERS + 1))),
        )
    }

    @Test
    fun importedAndModelExtractedContentMustBeReviewedBeforeRecall() {
        assertFalse(
            MemoryPolicy.isRecallEligible(
                record(origin = MemoryOrigin.IMPORTED, verification = MemoryVerification.UNVERIFIED),
            ),
        )
        assertFalse(
            MemoryPolicy.isRecallEligible(
                record(origin = MemoryOrigin.MODEL_EXTRACTED, verification = MemoryVerification.UNVERIFIED),
            ),
        )
        assertTrue(
            MemoryPolicy.isRecallEligible(
                record(origin = MemoryOrigin.IMPORTED, verification = MemoryVerification.USER_REVIEWED),
            ),
        )
    }

    @Test
    fun archivedAndDisputedMemoriesAreNeverRecalled() {
        assertFalse(MemoryPolicy.isRecallEligible(record(status = MemoryStatus.ARCHIVED)))
        assertFalse(MemoryPolicy.isRecallEligible(record(verification = MemoryVerification.DISPUTED)))
        assertFalse(MemoryPolicy.isRecallEligible(record(verification = MemoryVerification.UNVERIFIED)))
    }

    @Test
    fun searchPrefersTitleMatchesAndBoundsQueryTokens() {
        val score = MemoryPolicy.searchScore(
            record(),
            "work preference verification",
        )
        val contentOnly = MemoryPolicy.searchScore(
            record().copy(title = "Personal note", content = "Work preference verification"),
            "work preference verification",
        )
        assertTrue(score > contentOnly)
        assertEquals(MemoryPolicy.MAX_QUERY_TOKENS, MemoryPolicy.queryTokens((1..100).joinToString(" ") { "word$it" }).size)
    }

    @Test
    fun externalSourcesRequireCredentialFreeHttpsUrls() {
        val invalid = MemorySource(
            type = MemorySourceType.EXTERNAL_URL,
            label = "Reference",
            reference = "http://example.com/article",
        )
        val valid = MemorySource(
            type = MemorySourceType.EXTERNAL_URL,
            label = "Reference",
            reference = "https://example.com/article",
        )
        assertEquals("MEMORY_SOURCE_INVALID", MemoryPolicy.validateDraft(draft(sources = listOf(invalid))))
        assertEquals(null, MemoryPolicy.validateDraft(draft(sources = listOf(valid))))
        val credentialed = valid.copy(reference = "https://user:pass@example.com/article")
        assertEquals("MEMORY_SOURCE_INVALID", MemoryPolicy.validateDraft(draft(sources = listOf(credentialed))))
    }
}
