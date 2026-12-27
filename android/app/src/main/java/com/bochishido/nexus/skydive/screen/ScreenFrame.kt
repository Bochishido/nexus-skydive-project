package com.bochishido.nexus.skydive.screen

/**
 * One bounded screen sample. JPEG bytes are owned by this object and wiped on close.
 * The monotonic timestamp is comparable with Android audio frame timestamps.
 */
class ScreenFrame(
    val width: Int,
    val height: Int,
    val capturedAtNs: Long,
    jpegBytes: ByteArray,
) : AutoCloseable {
    private val payload = jpegBytes.copyOf()
    @Volatile
    private var closed = false

    val byteCount: Int
        get() = if (closed) 0 else payload.size

    fun copyJpegBytes(): ByteArray {
        check(!closed) { "Screen frame is already closed." }
        return payload.copyOf()
    }

    val isClosed: Boolean
        get() = closed

    override fun close() {
        if (closed) return
        synchronized(this) {
            if (closed) return
            payload.fill(0)
            closed = true
        }
    }
}
