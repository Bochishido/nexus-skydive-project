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

    fun restoreChatMessages(messages: List<SkydiveChatMessage>) {
        chatMessages.clear()
        chatMessages.addAll(ChatHistoryPolicy.bounded(messages))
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
            text = text.take(ChatHistoryPolicy.MAX_MESSAGE_CHARACTERS),
        )
        val bounded = ChatHistoryPolicy.bounded(chatMessages)
        if (bounded.size != chatMessages.size) {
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
