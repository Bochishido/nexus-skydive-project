package com.bochishido.nexus.skydive.voice

import java.util.LinkedHashMap

data class HandsFreeVoiceTranscriptAssembly(
    val turnId: String,
    val transcript: String,
    val isComplete: Boolean,
)

/**
 * Joins Nara's bounded audio decodes into one user speech turn.
 *
 * A VAD utterance can exceed Nara's ten-second input limit, so each audio
 * segment is decoded separately. The local-model queue must not see the text
 * until the VAD reports the true end of the utterance and all queued segments
 * have completed. Pending counts and text storage are bounded.
 */
class HandsFreeVoiceTranscriptAssembler(
    private val maxActiveTurns: Int = DEFAULT_MAX_ACTIVE_TURNS,
    private val maxPendingSegmentsPerTurn: Int = DEFAULT_MAX_PENDING_SEGMENTS_PER_TURN,
    private val maxTranscriptCharacters: Int = DEFAULT_MAX_TRANSCRIPT_CHARACTERS,
) {
    private class TurnState(maxCharacters: Int) {
        var pendingSegments = 0
        var ended = false
        var failed = false
        var textLength = 0
        val text = CharArray(maxCharacters)

        fun append(value: String, maxCharacters: Int) {
            val clean = value.trim()
            if (clean.isEmpty()) {
                failed = true
                return
            }
            val separatorLength = if (textLength == 0) 0 else 1
            val available = maxCharacters - textLength - separatorLength
            if (available <= 0) {
                failed = true
                return
            }
            if (separatorLength == 1) {
                text[textLength++] = '\n'
            }
            val count = minOf(clean.length, available)
            for (index in 0 until count) {
                text[textLength + index] = clean[index]
            }
            textLength += count
            if (count != clean.length) failed = true
        }

        fun transcript(): String = String(text, 0, textLength)

        fun clear() {
            text.fill('\u0000')
            textLength = 0
            pendingSegments = 0
            ended = true
            failed = true
        }
    }

    private val turns = LinkedHashMap<String, TurnState>()

    init {
        require(maxActiveTurns > 0) { "VOICE_ASSEMBLER_ACTIVE_TURN_LIMIT_INVALID" }
        require(maxPendingSegmentsPerTurn > 0) { "VOICE_ASSEMBLER_SEGMENT_LIMIT_INVALID" }
        require(maxTranscriptCharacters > 0) { "VOICE_ASSEMBLER_TEXT_LIMIT_INVALID" }
    }

    @Synchronized
    fun registerSegment(turnId: String): Boolean {
        val id = turnId.trim()
        if (id.isBlank() || id.length > MAX_TURN_ID_CHARACTERS) return false
        val state = turns[id] ?: run {
            if (turns.size >= maxActiveTurns) return false
            TurnState(maxTranscriptCharacters).also { turns[id] = it }
        }
        if (state.ended || state.pendingSegments >= maxPendingSegmentsPerTurn) {
            state.failed = true
            return false
        }
        state.pendingSegments += 1
        return true
    }

    /** Completes one previously registered segment and returns a finished turn when ready. */
    @Synchronized
    fun completeSegment(turnId: String, transcript: String): HandsFreeVoiceTranscriptAssembly? {
        val state = turns[turnId] ?: return null
        if (state.pendingSegments <= 0) return null
        state.pendingSegments -= 1
        state.append(transcript, maxTranscriptCharacters)
        return finishIfReady(turnId, state)
    }

    /** Marks one registered segment as failed; later chunks are not promoted to a partial command. */
    @Synchronized
    fun failSegment(turnId: String): HandsFreeVoiceTranscriptAssembly? {
        val state = turns[turnId] ?: return null
        if (state.pendingSegments <= 0) return null
        state.pendingSegments -= 1
        state.failed = true
        return finishIfReady(turnId, state)
    }

    /** Called when VAD observes the real end of speech, not at a ten-second rollover. */
    @Synchronized
    fun endTurn(turnId: String): HandsFreeVoiceTranscriptAssembly? {
        val state = turns[turnId] ?: return null
        state.ended = true
        return finishIfReady(turnId, state)
    }

    /** An unexpected capture stop returns partial text as incomplete, never as an auto-sendable command. */
    @Synchronized
    fun abortTurn(turnId: String): HandsFreeVoiceTranscriptAssembly? {
        val state = turns[turnId] ?: return null
        state.ended = true
        state.failed = true
        return finishIfReady(turnId, state)
    }

    @Synchronized
    fun clear() {
        turns.values.forEach(TurnState::clear)
        turns.clear()
    }

    @Synchronized
    fun activeTurnCount(): Int = turns.size

    private fun finishIfReady(
        turnId: String,
        state: TurnState,
    ): HandsFreeVoiceTranscriptAssembly? {
        if (!state.ended || state.pendingSegments != 0) return null
        turns.remove(turnId)
        val transcript = state.transcript()
        val result = HandsFreeVoiceTranscriptAssembly(
            turnId = turnId,
            transcript = transcript,
            isComplete = !state.failed && transcript.isNotBlank(),
        )
        state.clear()
        return result
    }

    companion object {
        const val DEFAULT_MAX_ACTIVE_TURNS = 2
        const val DEFAULT_MAX_PENDING_SEGMENTS_PER_TURN = 2
        const val DEFAULT_MAX_TRANSCRIPT_CHARACTERS = 4_000
        private const val MAX_TURN_ID_CHARACTERS = 128
    }
}
