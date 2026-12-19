package com.bochishido.nexus.skydive.chat

/**
 * Reconstructs a bounded prompt prefix when a fresh native LiteRT Conversation
 * is created after process restart.
 *
 * The transcript supplied by the chat coordinator ends with exactly two
 * non-empty entries for the active turn: the user's message and the visible
 * assistant "Thinking…" placeholder. Those entries are deliberately excluded
 * from restored history; currentPrompt is appended exactly once.
 */
object ChatContextPolicy {
    const val MAX_CONTEXT_MESSAGES = 12
    const val MAX_CONTEXT_CHARACTERS = 6_000
    const val ACTIVE_TURN_TRANSCRIPT_ITEMS = 2

    fun buildRestoredPrompt(
        transcript: List<SkydiveChatMessage>,
        currentPrompt: String,
    ): String {
        val previousMessages = transcript
            .dropLast(ACTIVE_TURN_TRANSCRIPT_ITEMS)
            .takeLast(MAX_CONTEXT_MESSAGES)

        val context = buildString {
            previousMessages.forEach { message ->
                val speaker = when (message.role) {
                    SkydiveChatRole.USER -> "User"
                    SkydiveChatRole.ASSISTANT -> "NEXUS"
                }
                append(speaker).append(": ").append(message.text).append('\n')
            }
        }
        val boundedContext = ChatHistoryPolicy.boundedTailText(
            context,
            MAX_CONTEXT_CHARACTERS,
        )

        return buildString {
            append("You are NEXUS, a helpful conversational Android assistant. ")
            append("Understand Burmese, English, and mixed Burmese-English. ")
            append("Reply naturally in the user's language or language mix; do not translate unless requested. ")
            append("Be honest about your capabilities, and do not claim a device action was performed unless it was verified.\n\n")
            if (boundedContext.isNotBlank()) {
                append("Previous conversation context:\n")
                append(boundedContext)
                append("\n")
            }
            append("Current user message:\n")
            append(currentPrompt)
        }
    }
}
