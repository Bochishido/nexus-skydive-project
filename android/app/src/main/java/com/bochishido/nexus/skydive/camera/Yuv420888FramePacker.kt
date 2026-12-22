package com.bochishido.nexus.skydive.camera

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Packs a CameraX YUV_420_888 frame into tightly packed NV21.
 *
 * Camera-owned ImageProxy buffers must never cross this boundary. This packer
 * works only on the bounded, owned copies held by LiveVideoFrame and preserves
 * the plane row/pixel stride semantics.
 */
object Yuv420888FramePacker {
    fun pack(frame: LiveVideoFrame): PackedYuv420Frame {
        require(!frame.isClosed) { "LIVE_VIDEO_FRAME_CLOSED" }
        require(frame.width > 0 && frame.height > 0) { "INVALID_FRAME_DIMENSIONS" }

        val left = alignUpToEven(frame.cropLeft.coerceIn(0, frame.width))
        val top = alignUpToEven(frame.cropTop.coerceIn(0, frame.height))
        val right = alignDownToEven(frame.cropRight.coerceIn(0, frame.width))
        val bottom = alignDownToEven(frame.cropBottom.coerceIn(0, frame.height))
        val width = right - left
        val height = bottom - top
        require(width > 0 && height > 0 && width % 2 == 0 && height % 2 == 0) {
            "INVALID_YUV_CROP_RECT"
        }

        validatePlane(frame.yPlane)
        validatePlane(frame.uPlane)
        validatePlane(frame.vPlane)

        val lumaSize = width.toLong() * height.toLong()
        val totalSize = lumaSize + lumaSize / 2L
        require(totalSize in 1L..LiveVideoFramePolicy.MAX_FRAME_BYTES &&
            totalSize <= Int.MAX_VALUE
        ) { "PACKED_YUV_EXCEEDS_MEMORY_BOUND" }

        val output = ByteArray(totalSize.toInt())
        try {
            var outputOffset = 0
            for (row in top until bottom) {
                for (column in left until right) {
                    output[outputOffset++] = sample(frame.yPlane, row, column)
                }
            }

            // NV21 stores interleaved VU chroma samples after the Y plane.
            for (row in (top / 2) until (bottom / 2)) {
                for (column in (left / 2) until (right / 2)) {
                    output[outputOffset++] = sample(frame.vPlane, row, column)
                    output[outputOffset++] = sample(frame.uPlane, row, column)
                }
            }
            check(outputOffset == output.size) { "PACKED_YUV_LENGTH_MISMATCH" }
            return PackedYuv420Frame(width, height, output)
        } catch (failure: Throwable) {
            output.fill(0)
            throw failure
        }
    }

    private fun validatePlane(plane: LiveVideoPlane) {
        require(plane.rowStride > 0 && plane.pixelStride > 0) { "INVALID_YUV_PLANE_STRIDE" }
        require(plane.bytes.isNotEmpty() && plane.bufferOffset >= 0) { "EMPTY_OR_INVALID_YUV_PLANE" }
    }

    private fun sample(plane: LiveVideoPlane, row: Int, column: Int): Byte {
        val absoluteIndex = row.toLong() * plane.rowStride.toLong() +
            column.toLong() * plane.pixelStride.toLong()
        val relativeIndex = absoluteIndex - plane.bufferOffset.toLong()
        require(relativeIndex >= 0L && relativeIndex < plane.bytes.size.toLong()) {
            "YUV_PLANE_INDEX_OUT_OF_BOUNDS"
        }
        return plane.bytes[relativeIndex.toInt()]
    }

    private fun alignUpToEven(value: Int): Int = if (value % 2 == 0) value else value + 1
    private fun alignDownToEven(value: Int): Int = value and -2
}

/** Owned tightly packed NV21 bytes. The caller must close this after encoding. */
class PackedYuv420Frame internal constructor(
    val width: Int,
    val height: Int,
    val nv21: ByteArray,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)

    val isClosed: Boolean
        get() = closed.get()

    override fun close() {
        if (closed.compareAndSet(false, true)) nv21.fill(0)
    }
}
