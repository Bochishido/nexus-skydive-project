package com.bochishido.nexus.skydive.runtime

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel
import com.bochishido.nexus.skydive.chat.ChatContextPolicy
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
        chatContextHydrated = false
    }

    /**
     * Rehydrates a fresh native Conversation after process restart. Prompt
     * construction is delegated to a pure, independently tested chat policy.
     * A retained native Conversation already owns its context and receives
     * only the current prompt.
     */
    fun promptWithRestoredContext(currentPrompt: String): String {
        if (chatContextHydrated) return currentPrompt
        return ChatContextPolicy.buildRestoredPrompt(
            transcript = chatMessages.toList(),
            currentPrompt = currentPrompt,
        )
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
