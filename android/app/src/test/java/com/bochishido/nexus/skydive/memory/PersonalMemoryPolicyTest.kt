package com.bochishido.nexus.skydive.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalMemoryPolicyTest {
    @Test
    fun normalizesWhitespaceAndRejectsBlankMemory() {
        assertEquals("Remember this", PersonalMemoryPolicy.normalizeContent("  Remember this  "))
        assertNull(PersonalMemoryPolicy.normalizeContent(" \t\n "))
    }

    @Test
    fun rejectsContentAboveTheConfiguredBound() {
        assertNull(
            PersonalMemoryPolicy.normalizeContent(
                "x".repeat(PersonalMemoryPolicy.MAX_CONTENT_CHARACTERS + 1),
            ),
        )
    }

    @Test
    fun preservesBurmeseAndUnicodeWithoutSplittingSurrogatePairs() {
        val source = "မြန်မာစာ — hello 😀"
        assertEquals(source, PersonalMemoryPolicy.normalizeContent(source))
        val truncatedAtPair = "a".repeat(PersonalMemoryPolicy.MAX_CONTENT_CHARACTERS - 1) + "😀"
        assertNull(PersonalMemoryPolicy.normalizeContent(truncatedAtPair))
    }

    @Test
    fun undoIsAvailableOnlyBeforeTheTenMinuteExpiry() {
        val deletedAt = 1_800_000_000_000L
        assertTrue(PersonalMemoryPolicy.isUndoAvailable(deletedAt, deletedAt))
        assertTrue(
            PersonalMemoryPolicy.isUndoAvailable(
                deletedAt,
                deletedAt + PersonalMemoryPolicy.UNDO_WINDOW_MS - 1,
            ),
        )
        assertFalse(
            PersonalMemoryPolicy.isUndoAvailable(
                deletedAt,
                deletedAt + PersonalMemoryPolicy.UNDO_WINDOW_MS,
            ),
        )
        assertFalse(PersonalMemoryPolicy.isUndoAvailable(deletedAt, deletedAt - 1))
        assertFalse(PersonalMemoryPolicy.isUndoAvailable(-1, deletedAt))
    }
}
