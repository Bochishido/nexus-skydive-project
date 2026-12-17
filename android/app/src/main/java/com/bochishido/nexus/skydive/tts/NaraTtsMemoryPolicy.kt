package com.bochishido.nexus.skydive.tts

/** Conservative preflight before opening the ONNX voice sessions. */
object NaraTtsMemoryPolicy {
    const val MIN_AVAILABLE_MEMORY_BYTES = 768L * 1024L * 1024L
    const val SYSTEM_LOW_MEMORY = "SYSTEM_LOW_MEMORY"
    const val MEMORY_UNAVAILABLE = "MEMORY_UNAVAILABLE"
    const val INSUFFICIENT_HEADROOM = "INSUFFICIENT_HEADROOM"

    fun validate(availableBytes: Long, systemLowMemory: Boolean): String? {
        if (systemLowMemory) return SYSTEM_LOW_MEMORY
        if (availableBytes < 0L) return MEMORY_UNAVAILABLE
        if (availableBytes < MIN_AVAILABLE_MEMORY_BYTES) return INSUFFICIENT_HEADROOM
        return null
    }
}
