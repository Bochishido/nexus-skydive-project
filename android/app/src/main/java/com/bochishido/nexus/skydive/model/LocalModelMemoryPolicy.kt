package com.bochishido.nexus.skydive.model

/**
 * Conservative preflight guard before opening a native LiteRT-LM engine.
 *
 * Model file size is not a precise predictor of peak resident memory: runtimes
 * can memory-map weights, allocate backend caches, and hold temporary tensors.
 * This policy therefore applies a fixed free-RAM reserve, while keeping the
 * final OOM/runtime behavior explicitly unverified until measured per device.
 */
object LocalModelMemoryPolicy {
    const val MIN_ENGINE_HEADROOM_BYTES = 1_073_741_824L // 1 GiB
    const val INVALID_MODEL_SIZE = "INVALID_MODEL_SIZE"
    const val SYSTEM_LOW_MEMORY = "SYSTEM_LOW_MEMORY"
    const val MEMORY_UNAVAILABLE = "MEMORY_UNAVAILABLE"
    const val INSUFFICIENT_AVAILABLE_MEMORY = "INSUFFICIENT_AVAILABLE_MEMORY"

    /**
     * Returns null only if the current Android memory snapshot clears the
     * conservative preflight. This is a guardrail, not a claim that a model
     * will fit or meet latency/thermal targets after initialization.
     */
    fun validate(
        modelSizeBytes: Long,
        availableMemoryBytes: Long,
        systemLowMemory: Boolean,
    ): String? {
        if (modelSizeBytes !in LocalModelFilePolicy.MIN_MODEL_BYTES..LocalModelFilePolicy.MAX_MODEL_BYTES) {
            return INVALID_MODEL_SIZE
        }
        if (systemLowMemory) return SYSTEM_LOW_MEMORY
        if (availableMemoryBytes < 0L) return MEMORY_UNAVAILABLE
        if (modelSizeBytes > Long.MAX_VALUE - MIN_ENGINE_HEADROOM_BYTES) {
            return INVALID_MODEL_SIZE
        }

        val requiredBytes = modelSizeBytes + MIN_ENGINE_HEADROOM_BYTES
        if (availableMemoryBytes < requiredBytes) return INSUFFICIENT_AVAILABLE_MEMORY
        return null
    }
}
