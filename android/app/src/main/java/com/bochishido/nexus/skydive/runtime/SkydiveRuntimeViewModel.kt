package com.bochishido.nexus.skydive.runtime

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel
import com.bochishido.nexus.skydive.chat.ChatHistoryPolicy
import com.bochishido.nexus.skydive.chat.SkydiveChatMessage
import com.bochishido.nexus.skydive.model.LiteRtMultimodalRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Retains native inference and the visible chat transcript across Activity
 * recreation. The transcript is additionally persisted by MainActivity in
 * app-private storage so it survives ordinary process restarts.
 */
class SkydiveRuntimeViewModel : ViewModel() {
    @Volatile
    var runtime: LiteRtMultimodalRuntime? = null

    val chatMessages = mutableStateListOf<SkydiveChatMessage>()

    @Volatile
    private var chatContextHydrated = false

    fun restoreChatMessages(messages: List<SkydiveChatMessage>) {
        if (chatMessages.isNotEmpty()) return
        val restored = ChatHistoryPolicy.bounded(messages)
        chatMessages.addAll(restored)
        chatContextHydrated = restored.isEmpty()
    }

    /**
     * Rehydrates a freshly created LiteRT Conversation with a short, bounded
     * transcript prefix after process restart. On a retained ViewModel the
     * native Conversation already owns the history, so no duplicate prefix is
     * added to later turns.
     */
    fun promptWithRestoredContext(currentPrompt: String): String {
        if (chatContextHydrated) return currentPrompt
        val previous = chatMessages.dropLast(2).takeLast(MAX_CONTEXT_MESSAGES)
        if (previous.isEmpty()) return currentPrompt

        val context = buildString {
            previous.forEach { message ->
                val speaker = if (message.role == com.bochishido.nexus.skydive.chat.SkydiveChatRole.USER) {
                    "User"
                } else {
                    "NEXUS"
                }
                append(speaker).append(": ").append(message.text).append('\n')
            }
        }
        val boundedContext = ChatHistoryPolicy.boundedTailText(context, MAX_CONTEXT_CHARACTERS)
        return buildString {
            append("Continue this existing conversation naturally. Understand Burmese, English, and mixed Burmese-English. ")
            append("Reply in the user's language or language mix; do not translate unless requested. ")
            append("Use the previous messages only as conversation context.\n\n")
            append("Previous conversation:\n")
            append(boundedContext)
            append("\nCurrent user message:\n")
            append(currentPrompt)
        }
    }

    fun markChatContextHydrated() {
        chatContextHydrated = true
    }

    fun markChatContextNeedsRestore() {
        chatContextHydrated = false
    }

    fun appendChatMessage(message: SkydiveChatMessage) {
        val bounded = ChatHistoryPolicy.bounded(chatMessages + message)
        chatMessages.clear()
        chatMessages.addAll(bounded)
    }

    fun updateChatMessage(id: String, text: String) {
        val index = chatMessages.indexOfFirst { it.id == id }
        if (index < 0) return
        chatMessages[index] = chatMessages[index].copy(
            text = ChatHistoryPolicy.boundedText(text),
        )
        val bounded = ChatHistoryPolicy.bounded(chatMessages)
        if (bounded != chatMessages.toList()) {
            chatMessages.clear()
            chatMessages.addAll(bounded)
        }
    }

    fun clearChatMessages() {
        chatMessages.clear()
    }


    companion object {
        private const val MAX_CONTEXT_MESSAGES = 12
        private const val MAX_CONTEXT_CHARACTERS = 6_000
    }

    override fun onCleared() {
        val activeRuntime = runtime
        runtime = null

        if (activeRuntime != null) {
            val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            cleanupScope.launch {
                try {
                    activeRuntime.close()
                } finally {
                    cleanupScope.cancel()
                }
            }
        }

        super.onCleared()
    }
}
