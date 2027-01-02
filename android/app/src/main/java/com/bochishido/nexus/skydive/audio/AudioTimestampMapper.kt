package com.bochishido.nexus.skydive.audio

/** One AudioRecord frame-position anchor expressed in the BOOTTIME clock domain. */
internal data class AudioTimestampAnchor(
    val framePosition: Long,
    val nanoTimeNs: Long,
)

/**
 * Maps a block's first AudioRecord frame position to the shared elapsed-realtime clock.
 *
 * The initial implementation is intentionally incomplete so the new tests can
 * demonstrate the missing mapping behavior before the implementation is added.
 */
internal class AudioTimestampMapper {
    fun mapFrameStartTimestampNs(
        anchor: AudioTimestampAnchor,
        firstFramePosition: Long,
        sampleCount: Int,
        readCompletedAtElapsedRealtimeNs: Long,
    ): Long? = null

    fun reset() = Unit
}
