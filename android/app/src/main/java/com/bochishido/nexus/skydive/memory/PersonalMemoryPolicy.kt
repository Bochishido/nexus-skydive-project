package com.bochishido.nexus.skydive.memory

enum class PersonalMemoryCategory {
    FACT,
    PREFERENCE,
    GOAL,
    PROJECT,
}

enum class PersonalMemoryOrigin {
    USER_ENTERED,
}

data class PersonalMemoryRecord(
    val id: String,
    val category: PersonalMemoryCategory,
    val content: String,
    val origin: PersonalMemoryOrigin,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val lastConfirmedAtEpochMs: Long,
    /** 1000 = 100%; confidence is deliberately fixed because these are user-entered records. */
    val confidencePermille: Int,
)

object PersonalMemoryPolicy {
    const val MAX_MEMORIES = 300
    const val MAX_CONTENT_CHARACTERS = 2_000
    const val UNDO_WINDOW_MS = 10 * 60 * 1_000L
    const val MAX_CONTEXT_RECORDS = 5
    const val MAX_CONTEXT_CHARACTERS = 3_000
    const val MAX_DRAFT_CHARACTERS = MAX_CONTENT_CHARACTERS + 1

    fun boundedDraft(raw: String): String = boundedText(raw, MAX_DRAFT_CHARACTERS)

    fun boundedText(raw: String, maxCharacters: Int): String {
        require(maxCharacters > 0)
        if (raw.length <= maxCharacters) return raw
        var end = maxCharacters
        if (end > 0 && Character.isHighSurrogate(raw[end - 1]) &&
            end < raw.length && Character.isLowSurrogate(raw[end])
        ) {
            end -= 1
        }
        return raw.substring(0, end)
    }

    fun normalizeContent(raw: String): String? {
        val normalized = raw.trim()
        if (normalized.isEmpty() || normalized.length > MAX_CONTENT_CHARACTERS) return null
        var index = 0
        while (index < normalized.length) {
            val current = normalized[index]
            when {
                Character.isHighSurrogate(current) -> {
                    if (index + 1 >= normalized.length ||
                        !Character.isLowSurrogate(normalized[index + 1])
                    ) return null
                    index += 2
                }
                Character.isLowSurrogate(current) -> return null
                else -> index += 1
            }
        }
        return normalized
    }

    fun isUndoAvailable(deletedAtEpochMs: Long, nowEpochMs: Long): Boolean =
        deletedAtEpochMs >= 0L &&
            nowEpochMs >= deletedAtEpochMs &&
            nowEpochMs - deletedAtEpochMs < UNDO_WINDOW_MS
}
