package com.bochishido.nexus.skydive.screen

/**
 * One bounded screen sample. JPEG bytes are owned by this object and wiped on close.
 * The monotonic timestamp is comparable with Android audio frame timestamps.
 */
class ScreenFrame(
    val sessionId: Long,
    val width: Int,
    val height: Int,
    val capturedAtNs: Long,
    jpegBytes: ByteArray,
) : AutoCloseable {
    init {
        require(sessionId > 0L) { "Screen frame session ID must be positive." }
        require(width > 0 && height > 0) { "Screen frame dimensions must be positive." }
        require(capturedAtNs >= 0L) { "Screen frame timestamp must be monotonic and non-negative." }
        require(ScreenCapturePolicy.isFramePayloadAllowed(jpegBytes.size)) {
            "Screen frame payload is empty or exceeds the configured bound."
        }
    }

    private val payload = jpegBytes.copyOf()
    @Volatile
    private var closed = false

    val byteCount: Int
        get() = if (closed) 0 else payload.size

    fun copyJpegBytes(): ByteArray = synchronized(this) {
        check(!closed) { "Screen frame is already closed." }
        payload.copyOf()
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
