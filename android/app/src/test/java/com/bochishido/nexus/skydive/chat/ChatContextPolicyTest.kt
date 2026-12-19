package com.bochishido.nexus.skydive.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatContextPolicyTest {
    @Test
    fun freshConversationContainsCurrentPromptWithoutInventedHistory() {
        val prompt = ChatContextPolicy.buildRestoredPrompt(
            transcript = emptyList(),
            currentPrompt = "မင်္ဂလာပါ",
        )

        assertTrue(prompt.contains("Understand Burmese, English, and mixed Burmese-English."))
        assertTrue(prompt.contains("Current user message:\nမင်္ဂလာပါ"))
        assertFalse(prompt.contains("Previous conversation context:"))
    }

    @Test
    fun restoredContextKeepsPreviousTurnsAndExcludesActiveTurnPlaceholders() {
        val transcript = listOf(
            SkydiveChatMessage("u1", SkydiveChatRole.USER, "Earlier question", 1L),
            SkydiveChatMessage("a1", SkydiveChatRole.ASSISTANT, "Earlier answer", 2L),
            SkydiveChatMessage("u2", SkydiveChatRole.USER, "Current question", 3L),
            SkydiveChatMessage("a2", SkydiveChatRole.ASSISTANT, "Thinking…", 4L),
        )

        val prompt = ChatContextPolicy.buildRestoredPrompt(
            transcript = transcript,
            currentPrompt = "Current question",
        )

        assertTrue(prompt.contains("User: Earlier question"))
        assertTrue(prompt.contains("NEXUS: Earlier answer"))
        assertTrue(prompt.contains("Current user message:\nCurrent question"))
        assertFalse(prompt.contains("User: Current question"))
        assertFalse(prompt.contains("Thinking…"))
    }

    @Test
    fun contextIsBoundedToNewestTwelvePreviousMessages() {
        val transcript = buildList {
            repeat(14) { index ->
                add(
                    SkydiveChatMessage(
                        id = "history-$index",
                        role = SkydiveChatRole.USER,
                        text = "history-entry-$index",
                        createdAtEpochMillis = index.toLong(),
                    ),
                )
            }
            add(SkydiveChatMessage("active-user", SkydiveChatRole.USER, "now", 20L))
            add(SkydiveChatMessage("active-assistant", SkydiveChatRole.ASSISTANT, "Thinking…", 21L))
        }

        val prompt = ChatContextPolicy.buildRestoredPrompt(transcript, "now")

        assertFalse(prompt.contains("history-entry-0"))
        assertFalse(prompt.contains("history-entry-1"))
        assertTrue(prompt.contains("history-entry-2"))
        assertTrue(prompt.contains("history-entry-13"))
    }

    @Test
    fun contextCharacterLimitIsEnforcedWithoutDroppingCurrentPrompt() {
        val transcript = listOf(
            SkydiveChatMessage("old", SkydiveChatRole.USER, "x".repeat(8_000), 1L),
            SkydiveChatMessage("active-user", SkydiveChatRole.USER, "now", 2L),
            SkydiveChatMessage("active-assistant", SkydiveChatRole.ASSISTANT, "Thinking…", 3L),
        )

        val prompt = ChatContextPolicy.buildRestoredPrompt(transcript, "current-message")

        assertTrue(prompt.contains("current-message"))
        assertTrue(prompt.length < 7_000)
        assertTrue(prompt.contains("Previous conversation context:"))
    }
}
