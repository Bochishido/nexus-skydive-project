package com.bochishido.nexus.skydive.model

/**
 * Immutable presentation state for the locally stored model.
 *
 * Import completion, byte-integrity verification, and successful LiteRT-LM
 * initialization are separate states. In particular, an imported model is
 * never treated as engine-ready merely because its file exists.
 */
data class LocalModelUiState(
    val displayName: String? = null,
    val sizeBytes: Long = 0L,
    val integrityVerified: Boolean = false,
    val engineReady: Boolean = false,
    val copiedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val isImporting: Boolean = false,
) {
    /**
     * Live inference is admitted only when a named, non-empty model has passed
     * its integrity check, LiteRT-LM has initialized it, and import is idle.
     */
    val canStartLiveSession: Boolean
        get() = !isImporting &&
            !displayName.isNullOrBlank() &&
            sizeBytes > 0L &&
            integrityVerified &&
            engineReady

    /**
     * Returns a display-safe percentage in [0, 100].
     * Unknown/invalid totals are represented as 0 rather than NaN or infinity.
     */
    val progressPercent: Int
        get() {
            if (totalBytes <= 0L) return 0
            val boundedCopiedBytes = copiedBytes.coerceIn(0L, totalBytes)
            return ((boundedCopiedBytes.toDouble() / totalBytes.toDouble()) * 100.0)
                .toInt()
                .coerceIn(0, 100)
        }
}
