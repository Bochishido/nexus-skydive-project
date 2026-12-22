package com.bochishido.nexus.skydive.camera

/**
 * Conservative, deterministic bounds for the first live-video analyzer.
 *
 * The camera is asked for VGA-class frames and CameraX keeps only the latest
 * frame while the analyzer is busy. A device may return a larger supported
 * resolution, so every copied frame is checked again before allocation.
 */
object LiveVideoFramePolicy {
    const val TARGET_WIDTH = 640
    const val TARGET_HEIGHT = 480
    const val MAX_DIMENSION = 1_280
    const val MAX_FRAME_BYTES = 2L * 1024L * 1024L
    const val DEFAULT_SAMPLE_INTERVAL_NS = 1_000_000_000L

    fun shouldSample(
        timestampNs: Long,
        lastAcceptedTimestampNs: Long?,
        minimumIntervalNs: Long = DEFAULT_SAMPLE_INTERVAL_NS,
    ): Boolean {
        if (timestampNs < 0L || minimumIntervalNs <= 0L) return false
        if (lastAcceptedTimestampNs == null) return true
        if (lastAcceptedTimestampNs < 0L || timestampNs <= lastAcceptedTimestampNs) return false
        return timestampNs - lastAcceptedTimestampNs >= minimumIntervalNs
    }

    /**
     * Checks dimensions and all three YUV plane sizes without summing values
     * in a way that could overflow a Long.
     */
    fun isFrameWithinBounds(
        width: Int,
        height: Int,
        planeByteCounts: List<Long>,
    ): Boolean {
        if (width !in 1..MAX_DIMENSION || height !in 1..MAX_DIMENSION) return false
        if (planeByteCounts.size != 3) return false

        var total = 0L
        for (count in planeByteCounts) {
            if (count <= 0L || count > MAX_FRAME_BYTES - total) return false
            total += count
        }
        return total <= MAX_FRAME_BYTES
    }
}
