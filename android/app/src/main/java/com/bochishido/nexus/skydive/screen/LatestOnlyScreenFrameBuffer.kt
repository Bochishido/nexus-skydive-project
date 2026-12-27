package com.bochishido.nexus.skydive.screen

/**
 * Capacity-one handoff between MediaProjection sampling and model inference.
 * New frames replace stale unconsumed frames; every displaced frame is wiped.
 */
class LatestOnlyScreenFrameBuffer : AutoCloseable {
    private val lock = Any()
    private var latest: ScreenFrame? = null
    private var closed = false

    val depth: Int
        get() = synchronized(lock) { if (latest == null) 0 else 1 }

    fun offer(frame: ScreenFrame): Boolean {
        val result = synchronized(lock) {
            if (closed) {
                false to null
            } else {
                true to latest.also { latest = frame }
            }
        }
        if (!result.first) {
            frame.close()
            return false
        }
        result.second?.close()
        return true
    }

    fun takeLatest(): ScreenFrame? = synchronized(lock) {
        if (closed) null else latest.also { latest = null }
    }

    override fun close() {
        val pending = synchronized(lock) {
            if (closed) return
            closed = true
            latest.also { latest = null }
        }
        pending?.close()
    }
}
