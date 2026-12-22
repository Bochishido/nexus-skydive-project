package com.bochishido.nexus.skydive.model

import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.Role

/**
 * Result classification for a streamed local inference turn.
 *
 * Only model-authored text is displayed. User/tool messages and non-text
 * media contents are ignored. The retained display string is bounded so a
 * malformed or unexpectedly verbose model cannot grow the UI state forever.
 */
enum class LocalInferenceResponseOutcome {
    COMPLETE,
    EMPTY_RESPONSE,
    DISPLAY_TRUNCATED,
    INTERRUPTED,
}

class LocalInferenceResponseAccumulator(
    private val maxDisplayCharacters: Int = DEFAULT_MAX_DISPLAY_CHARACTERS,
) {
    private val output = StringBuilder()

    var wasDisplayTruncated: Boolean = false
        private set

    val text: String
        get() = output.toString()

    init {
        require(maxDisplayCharacters > 0) { "The display character limit must be positive." }
    }

    fun accept(message: Message) {
        if (message.role != Role.MODEL) return
        acceptModelTextParts(
            isModelMessage = true,
            textParts = message.contents.contents
                .filterIsInstance<Content.Text>()
                .map { it.text },
        )
    }

    /**
     * Pure response seam used by JVM unit tests; it does not instantiate
     * LiteRT-LM's Android/native Message classes in the Java 17 test process.
     */
    fun acceptModelTextParts(isModelMessage: Boolean, textParts: Iterable<String>) {
        if (!isModelMessage || wasDisplayTruncated) return
        textParts.forEach(::appendBounded)
    }

    fun outcomeAfterNormalCompletion(): LocalInferenceResponseOutcome =
        when {
            wasDisplayTruncated -> LocalInferenceResponseOutcome.DISPLAY_TRUNCATED
            text.isBlank() -> LocalInferenceResponseOutcome.EMPTY_RESPONSE
            else -> LocalInferenceResponseOutcome.COMPLETE
        }

    fun outcomeAfterStream(completedNormally: Boolean): LocalInferenceResponseOutcome =
        if (completedNormally) {
            outcomeAfterNormalCompletion()
        } else {
            LocalInferenceResponseOutcome.INTERRUPTED
        }

    private fun appendBounded(chunk: String) {
        if (chunk.isEmpty()) return
        val remaining = maxDisplayCharacters - output.length
        if (remaining <= 0) {
            wasDisplayTruncated = true
            return
        }
        if (chunk.length <= remaining) {
            output.append(chunk)
            return
        }

        // Do not split a UTF-16 surrogate pair at the display boundary.
        var endIndex = remaining
        if (
            endIndex > 0 &&
            Character.isHighSurrogate(chunk[endIndex - 1]) &&
            endIndex < chunk.length &&
            Character.isLowSurrogate(chunk[endIndex])
        ) {
            endIndex -= 1
        }
        output.append(chunk, 0, endIndex)
        wasDisplayTruncated = true
    }

    companion object {
        const val DEFAULT_MAX_DISPLAY_CHARACTERS = 16_384
    }
}
