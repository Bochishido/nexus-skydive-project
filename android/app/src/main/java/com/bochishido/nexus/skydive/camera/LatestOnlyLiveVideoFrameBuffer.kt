package com.bochishido.nexus.skydive.camera

/**
 * A thread-safe, one-frame handoff between CameraX's analyzer thread and
 * the model scheduler. Offering a newer frame wipes and replaces the stale
 * frame; the buffer can never accumulate an unbounded video backlog.
 *
 * A frame returned by takeLatest() transfers ownership to the caller. The
 * caller must close it after conversion or inference.
 */
class LatestOnlyLiveVideoFrameBuffer : AutoCloseable {
    enum class OfferResult {
        ACCEPTED,
        REPLACED_OLDER,
        REJECTED_CLOSED,
    }

    private val lock = Any()
    private var latest: LiveVideoFrame? = null
    private var closed = false
    private var replacementCount = 0L

    val depth: Int
        get() = synchronized(lock) { if (latest == null) 0 else 1 }

    val replacedFrames: Long
        get() = synchronized(lock) { replacementCount }

    fun offer(frame: LiveVideoFrame): OfferResult = synchronized(lock) {
        if (closed) {
            frame.close()
            return@synchronized OfferResult.REJECTED_CLOSED
        }

        val previous = latest
        latest = frame
        if (previous == null) {
            OfferResult.ACCEPTED
        } else {
            previous.close()
            replacementCount += 1L
            OfferResult.REPLACED_OLDER
        }
    }

    /** Returns the newest frame and transfers its close() responsibility to the caller. */
    fun takeLatest(): LiveVideoFrame? = synchronized(lock) {
        if (closed) return@synchronized null
        latest.also { latest = null }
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
