package com.bochishido.nexus.skydive.camera

import java.util.concurrent.atomic.AtomicBoolean

/**
 * An owned, short-lived copy of one CameraX YUV_420_888 frame.
 *
 * The camera's ImageProxy is closed immediately after this object is created.
 * Consumers own this copied frame and MUST close it after encoding/inference.
 * Closing zeroes all plane bytes so stale media does not remain in the buffer.
 *
 * Camera sensor timestamps are deliberately not labelled as elapsed-realtime:
 * they must be calibrated before they can be fused with AudioRecord timestamps.
 */
class LiveVideoFrame internal constructor(
    val sequenceNumber: Long,
    val timestampNs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val cropLeft: Int,
    val cropTop: Int,
    val cropRight: Int,
    val cropBottom: Int,
    val yPlane: LiveVideoPlane,
    val uPlane: LiveVideoPlane,
    val vPlane: LiveVideoPlane,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)

    val estimatedByteCount: Long
        get() = yPlane.bytes.size.toLong() + uPlane.bytes.size + vPlane.bytes.size

    val isClosed: Boolean
        get() = closed.get()

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        yPlane.bytes.fill(0)
        uPlane.bytes.fill(0)
        vPlane.bytes.fill(0)
    }
}

/** Plane bytes preserve CameraX row/pixel strides; consumers must not assume packed NV21. */
data class LiveVideoPlane(
    val bytes: ByteArray,
    val rowStride: Int,
    val pixelStride: Int,
    /** Original ByteBuffer position from which [bytes] were copied. */
    val bufferOffset: Int = 0,
)
