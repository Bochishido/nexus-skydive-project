package com.bochishido.nexus.skydive.chat

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHistoryPolicyTest {
    @Test
    fun codecPreservesBurmeseEnglishAndNewlines() {
        val expected = listOf(
            SkydiveChatMessage("user-1", SkydiveChatRole.USER, "မင်္ဂလာပါ — hello Nexus!", 1L),
            SkydiveChatMessage("assistant-1", SkydiveChatRole.ASSISTANT, "ဟုတ်ကဲ့။\nHow can I help?", 2L),
        )

        val decoded = ChatHistoryCodec.decode(ChatHistoryCodec.encode(expected))

        assertEquals(expected, decoded)
    }

    @Test
    fun historyIsBoundedByMessageCountAndTotalCharacters() {
        val messages = (0 until 100).map { index ->
            SkydiveChatMessage(
                id = "message-$index",
                role = if (index % 2 == 0) SkydiveChatRole.USER else SkydiveChatRole.ASSISTANT,
                text = "x".repeat(1_000),
                createdAtEpochMillis = index.toLong(),
            )
        }

        val bounded = ChatHistoryPolicy.bounded(messages)

        assertTrue(bounded.size <= ChatHistoryPolicy.MAX_MESSAGES)
        assertTrue(bounded.sumOf { it.text.length } <= ChatHistoryPolicy.MAX_TOTAL_CHARACTERS)
        assertEquals("message-99", bounded.last().id)
    }

    @Test
    fun oversizedMessageIsTruncatedWithoutBreakingUnicode() {
        val message = SkydiveChatMessage(
            id = "long",
            role = SkydiveChatRole.ASSISTANT,
            text = "မြန်မာ".repeat(4_000),
            createdAtEpochMillis = 1L,
        )

        val result = ChatHistoryPolicy.bounded(listOf(message)).single()

        assertTrue(result.text.length <= ChatHistoryPolicy.MAX_MESSAGE_CHARACTERS)
        assertTrue(result.text.isNotEmpty())
    }

    @Test
    fun boundedTextNeverSplitsASurrogatePair() {
        val result = ChatHistoryPolicy.boundedText("abc😀z", 4)
        assertEquals("abc", result)
        assertTrue(result.none { Character.isSurrogate(it) })
    }

    @Test
    fun contextTailKeepsNewestCharactersAndDoesNotSplitSurrogates() {
        assertEquals("def", ChatHistoryPolicy.boundedTailText("abcdef", 3))
        assertEquals("bc", ChatHistoryPolicy.boundedTailText("a😀bc", 3))
    }

    @Test
    fun storeWritesAndReadsAtomically() {
        val directory = Files.createTempDirectory("nexus-chat-test").toFile()
        val file = File(directory, "history/chat.v1")
        val store = SkydiveChatHistoryStore(file)
        val expected = listOf(
            SkydiveChatMessage("u", SkydiveChatRole.USER, "Can you explain this?", 10L),
            SkydiveChatMessage("a", SkydiveChatRole.ASSISTANT, "Certainly.", 11L),
        )

        store.write(expected)

        assertEquals(expected, store.read())
        assertTrue(file.isFile)
        directory.deleteRecursively()
    }

    @Test
    fun streamingAutoFollowOnlyWhenLatestMessageIsVisible() {
        assertTrue(ChatHistoryPolicy.shouldAutoFollowStreamingMessage(lastVisibleItemIndex = 8, latestMessageIndex = 8))
        assertTrue(ChatHistoryPolicy.shouldAutoFollowStreamingMessage(lastVisibleItemIndex = 9, latestMessageIndex = 8))
        assertFalse(ChatHistoryPolicy.shouldAutoFollowStreamingMessage(lastVisibleItemIndex = 7, latestMessageIndex = 8))
        assertFalse(ChatHistoryPolicy.shouldAutoFollowStreamingMessage(lastVisibleItemIndex = -1, latestMessageIndex = 8))
        assertFalse(ChatHistoryPolicy.shouldAutoFollowStreamingMessage(lastVisibleItemIndex = 0, latestMessageIndex = -1))
    }

    @Test
    fun invalidHeaderDoesNotRestoreUntrustedRecords() {
        assertTrue(ChatHistoryCodec.decode("unexpected\nattacker\tUSER\t1\tYQ").isEmpty())
    }
}
