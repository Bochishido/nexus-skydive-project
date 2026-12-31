package com.bochishido.nexus.skydive.voice

import java.util.ArrayDeque
import java.util.LinkedHashSet

data class HandsFreeVoiceTurn(
    val id: String,
    val transcript: String,
)

enum class HandsFreeVoiceTurnOffer {
    ACCEPTED,
    DUPLICATE,
    QUEUE_FULL,
    EMPTY,
    INVALID,
}

/**
 * Bounded FIFO for recognized turns awaiting local model execution.
 *
 * One turn may be in flight outside this queue and at most [maxPending] more
 * may wait here. Recently consumed IDs remain remembered to reject duplicate
 * delivery without retaining transcript text.
 */
class HandsFreeVoiceTurnQueue(
    private val maxPending: Int = DEFAULT_MAX_PENDING,
    private val maxTranscriptCharacters: Int = DEFAULT_MAX_TRANSCRIPT_CHARACTERS,
    private val maxRememberedIds: Int = DEFAULT_MAX_REMEMBERED_IDS,
) {
    private val pending = ArrayDeque<HandsFreeVoiceTurn>()
    private val recentlySeenIds = LinkedHashSet<String>()

    init {
        require(maxPending > 0) { "VOICE_TURN_QUEUE_CAPACITY_INVALID" }
        require(maxTranscriptCharacters > 0) { "VOICE_TURN_TEXT_LIMIT_INVALID" }
        require(maxRememberedIds >= maxPending) { "VOICE_TURN_DEDUPE_LIMIT_INVALID" }
    }

    @Synchronized
    fun offer(id: String, transcript: String): HandsFreeVoiceTurnOffer {
        val cleanId = id.trim()
        val cleanTranscript = transcript.trim()
        if (cleanId.isBlank() || cleanId.length > MAX_ID_CHARACTERS) {
            return HandsFreeVoiceTurnOffer.INVALID
        }
        if (cleanTranscript.isBlank()) return HandsFreeVoiceTurnOffer.EMPTY
        if (cleanTranscript.length > maxTranscriptCharacters) {
            return HandsFreeVoiceTurnOffer.INVALID
        }
        if (recentlySeenIds.contains(cleanId)) return HandsFreeVoiceTurnOffer.DUPLICATE
        if (pending.size >= maxPending) return HandsFreeVoiceTurnOffer.QUEUE_FULL

        pending.addLast(HandsFreeVoiceTurn(cleanId, cleanTranscript))
        recentlySeenIds.add(cleanId)
        while (recentlySeenIds.size > maxRememberedIds) {
            val oldest = recentlySeenIds.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            }
        }
        return HandsFreeVoiceTurnOffer.ACCEPTED
    }

    @Synchronized
    fun poll(): HandsFreeVoiceTurn? = pending.pollFirst()

    /** Return and remove all waiting turns, preserving FIFO order. */
    @Synchronized
    fun drain(): List<HandsFreeVoiceTurn> {
        val drained = ArrayList<HandsFreeVoiceTurn>(pending.size)
        while (pending.isNotEmpty()) drained.add(pending.removeFirst())
        return drained
    }

    @Synchronized
    fun clear() {
        pending.clear()
        recentlySeenIds.clear()
    }

    @Synchronized
    fun pendingCount(): Int = pending.size

    companion object {
        const val DEFAULT_MAX_PENDING = 1
        const val DEFAULT_MAX_TRANSCRIPT_CHARACTERS = 4_000
        const val DEFAULT_MAX_REMEMBERED_IDS = 64
        private const val MAX_ID_CHARACTERS = 128
    }
}
