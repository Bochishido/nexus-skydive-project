package com.bochishido.nexus.skydive.model

/**
 * Pinned, evidence-based LiteRT-LM model candidates.
 *
 * Upstream metadata is not a compatibility guarantee for any handset. The
 * actual imported file is still size-checked and SHA-256 verified, while
 * current available memory is re-read immediately before native initialization.
 */
object LiteRtModelCatalog {
    const val GEMMA4_E2B_MODEL_ID = "litert-community/gemma-4-E2B-it-litert-lm"
    const val GEMMA4_E2B_FILE_NAME = "gemma-4-E2B-it.litertlm"
    const val GEMMA4_E2B_FILE_SIZE_BYTES = 2_588_147_712L
    const val GEMMA4_E2B_MIN_DEVICE_MEMORY_GB = 8
    const val GEMMA4_E2B_REVISION = "6e5c4f1e395deb959c494953478fa5cec4b8008f"
    const val GEMMA4_E2B_DOWNLOAD_URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/" +
            GEMMA4_E2B_REVISION + "/" + GEMMA4_E2B_FILE_NAME
    const val GEMMA4_E2B_MODEL_CARD_URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/" +
            GEMMA4_E2B_REVISION
    const val GEMMA4_E2B_SUPPORTS_IMAGE = true
    const val GEMMA4_E2B_SUPPORTS_AUDIO = true

    const val GEMMA3N_E2B_FILE_NAME = "gemma-3n-E2B-it-int4.litertlm"
    const val GEMMA3N_E2B_FILE_SIZE_BYTES = 3_655_827_456L

    const val GEMMA3_1B_MODEL_ID = "litert-community/Gemma3-1B-IT"
    const val GEMMA3_1B_FILE_NAME = "gemma3-1b-it-int4.litertlm"
    const val GEMMA3_1B_FILE_SIZE_BYTES = 584_417_280L
    const val GEMMA3_1B_MIN_DEVICE_MEMORY_GB = 6
    const val GEMMA3_1B_SUPPORTS_IMAGE = false
    const val GEMMA3_1B_SUPPORTS_AUDIO = false

    /**
     * Selects Gemma 4's upstream-recommended GPU vision path only when the
     * imported file matches the pinned model identity and exact byte length.
     * Merely renaming another file must never select a different backend.
     */
    fun requiresGpuVisionBackend(displayName: String?, sizeBytes: Long): Boolean =
        displayName?.equals(GEMMA4_E2B_FILE_NAME, ignoreCase = true) == true &&
            sizeBytes == GEMMA4_E2B_FILE_SIZE_BYTES

    fun isWithinCurrentImportLimit(sizeBytes: Long): Boolean =
        sizeBytes in LocalModelFilePolicy.MIN_MODEL_BYTES..LocalModelFilePolicy.MAX_MODEL_BYTES
}
