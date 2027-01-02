package com.bochishido.nexus.skydive.memory

/**
 * Bounds and deterministic rules for the user-managed personal memory vault.
 *
 * Memories are created only by an explicit user action. Model output is never
 * admitted as a memory source.
 */
object PersonalMemoryPolicy {
    const val MAX_MEMORIES = 300
    const val MAX_CONTENT_CHARACTERS = 2_000
    const val UNDO_WINDOW_MS = 10 * 60 * 1_000L

    // Initial implementation placeholder; the regression tests define the contract.
    fun normalizeContent(raw: String): String? =
        raw.takeIf { it.length <= MAX_CONTENT_CHARACTERS }

    // Initial implementation placeholder; the regression tests define the contract.
    fun isUndoAvailable(deletedAtEpochMs: Long, nowEpochMs: Long): Boolean = false
}
