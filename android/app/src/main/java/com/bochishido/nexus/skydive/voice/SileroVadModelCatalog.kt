package com.bochishido.nexus.skydive.voice

/**
 * Immutable upstream identity for the CPU-only 16 kHz Silero VAD ONNX model.
 *
 * The model is downloaded only after an explicit user action. The URL is pinned
 * to the exact upstream Git commit; the SHA-256 is independently published by
 * a mirror which identifies the same upstream commit and unmodified asset.
 */
object SileroVadModelCatalog {
    const val UPSTREAM_REPOSITORY = "snakers4/silero-vad"
    const val REVISION = "63d4a2a7bfce8cd9bb39ed8fa0afcb5236d73e01"
    const val FILE_NAME = "silero_vad_16k_op15.onnx"
    const val FILE_BYTES = 1_250_932L
    const val MAX_FILE_BYTES = 1_400_000L
    const val SHA256 = "59892301a48e373121ff29ef512598b4e5ff7ebba1a461e05d490fb3c21b354b"
    const val DOWNLOAD_URL =
        "https://raw.githubusercontent.com/snakers4/silero-vad/$REVISION/src/silero_vad/data/$FILE_NAME"
    const val READY_MARKER = ".silero-vad-ready"
    const val STORAGE_RESERVE_BYTES = 16L * 1024L * 1024L

    val requiredStorageBytes: Long
        get() = FILE_BYTES + STORAGE_RESERVE_BYTES

    fun hasValidDigest(value: String): Boolean =
        value.matches(Regex("^[a-f0-9]{64}$"))

    fun hasValidFileSize(value: Long): Boolean =
        value == FILE_BYTES && value in 1L..MAX_FILE_BYTES
}
