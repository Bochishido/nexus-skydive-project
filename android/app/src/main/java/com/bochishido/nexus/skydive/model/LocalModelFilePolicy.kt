package com.bochishido.nexus.skydive.model

/**
 * Metadata validation for a user-selected local LiteRT-LM model bundle.
 *
 * A file extension is only an import filter, not a cryptographic signature or
 * model compatibility proof. LiteRT-LM initialization remains the authoritative
 * parser/compatibility check after import.
 */
object LocalModelFilePolicy {
    const val MIN_MODEL_BYTES = 1_024L
    /** Hard import ceiling for the target handset; this is not an inference-memory guarantee. */
    const val MAX_MODEL_BYTES = 3_000_000_000L
    const val MIN_FREE_HEADROOM_BYTES = 256L * 1_024L * 1_024L
    /** Sentinel used when a content provider does not disclose the file length. */
    const val UNKNOWN_SIZE_BYTES = -1L

    const val INVALID_FILE_NAME = "INVALID_FILE_NAME"
    const val INVALID_FILE_SIZE = "INVALID_FILE_SIZE"
    const val INSUFFICIENT_STORAGE = "INSUFFICIENT_STORAGE"

    /**
     * Returns null when metadata is admissible, otherwise a stable error code.
     * The caller must re-check available storage while copying because free
     * space can change after this preflight check.
     */
    fun validate(
        displayName: String?,
        fileBytes: Long,
        usableBytes: Long,
    ): String? {
        val name = displayName?.trim().orEmpty()
        if (
            name.isEmpty() ||
            name.length > 255 ||
            '/' in name ||
            '\\' in name ||
            !name.endsWith(".litertlm", ignoreCase = true)
        ) {
            return INVALID_FILE_NAME
        }

        if (fileBytes == UNKNOWN_SIZE_BYTES) {
            // Unknown-length streams are bounded while copying. Require enough
            // space for the smallest admissible model and the normal free-space
            // reserve before opening the source; re-check each chunk while streaming.
            val minimumRequiredBytes = MIN_MODEL_BYTES + MIN_FREE_HEADROOM_BYTES
            if (usableBytes < minimumRequiredBytes) return INSUFFICIENT_STORAGE
            return null
        }

        if (fileBytes < MIN_MODEL_BYTES || fileBytes > MAX_MODEL_BYTES) {
            return INVALID_FILE_SIZE
        }

        if (usableBytes < 0L || fileBytes > Long.MAX_VALUE - MIN_FREE_HEADROOM_BYTES) {
            return INSUFFICIENT_STORAGE
        }

        val requiredBytes = fileBytes + MIN_FREE_HEADROOM_BYTES
        if (usableBytes < requiredBytes) return INSUFFICIENT_STORAGE

        return null
    }
}
