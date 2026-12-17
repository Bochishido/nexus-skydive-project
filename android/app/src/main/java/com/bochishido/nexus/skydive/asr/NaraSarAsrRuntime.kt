package com.bochishido.nexus.skydive.asr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local CPU-only Nara SAR runtime.
 *
 * Input is a completed, user-requested 1–10 second 16 kHz mono PCM16 WAV
 * chunk. No network, microphone, persistence or cloud dependency exists here.
 */
class NaraSarAsrRuntime(modelDirectory: File) : Closeable {
    private val environment = OrtEnvironment.getEnvironment()
    private var session: OrtSession? = null
    private var decoder: NaraSarCtcDecoder? = null
    private val closed = AtomicBoolean(false)

    init {
        val acoustic = File(modelDirectory, "acoustic.onnx")
        val metadata = File(modelDirectory, "sar.json")
        val languageModel = File(modelDirectory, "language.lm")
        require(acoustic.isFile && metadata.isFile && languageModel.isFile) {
            "NARA_SAR_MODEL_ASSETS_MISSING"
        }

        val preparedDecoder = NaraSarCtcDecoder(metadata, languageModel)
        val options = OrtSession.SessionOptions()
        var preparedSession: OrtSession? = null
        try {
            options.setIntraOpNumThreads(NaraSarAsrPolicy.CPU_THREADS)
            options.setInterOpNumThreads(1)
            preparedSession = environment.createSession(acoustic.absolutePath, options)
            require(preparedSession.inputNames.contains("audio")) {
                "NARA_SAR_MODEL_INPUT_MISMATCH"
            }
            session = preparedSession
            decoder = preparedDecoder
            preparedSession = null
        } catch (failure: Exception) {
            runCatching { preparedSession?.close() }
            preparedDecoder.close()
            throw failure
        } catch (failure: Error) {
            runCatching { preparedSession?.close() }
            preparedDecoder.close()
            throw failure
        } finally {
            options.close()
        }
    }

    @Synchronized
    fun transcribePcm16MonoWav(wavBytes: ByteArray): String {
        check(!closed.get()) { "NARA_SAR_RUNTIME_CLOSED" }
        val activeSession = session ?: error("NARA_SAR_RUNTIME_NOT_READY")
        val activeDecoder = decoder ?: error("NARA_SAR_DECODER_NOT_READY")
        val samples = parseCanonicalWav(wavBytes)
        val normalized = NaraSarAsrPolicy.normalizePcm16(samples)
        var input: OnnxTensor? = null

        try {
            if (!normalized.any { kotlin.math.abs(it) > SILENCE_EPSILON }) return ""
            val inputBuffer = ByteBuffer.allocateDirect(normalized.size * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            inputBuffer.put(normalized)
            inputBuffer.rewind()
            input = OnnxTensor.createTensor(
                environment,
                inputBuffer,
                longArrayOf(1L, normalized.size.toLong()),
            )

            val result = activeSession.run(mapOf("audio" to input))
            try {
                val output = result[0].value as? OnnxTensor
                    ?: throw IllegalStateException("NARA_SAR_ACOUSTIC_OUTPUT_NOT_TENSOR")
                val shape = (output.info as TensorInfo).shape
                require(
                    shape.size == 3 &&
                        shape[0] == 1L &&
                        shape[1] in 1L..2_048L &&
                        shape[2] == NaraSarAsrPolicy.VOCAB_SIZE.toLong()
                ) { "NARA_SAR_ACOUSTIC_OUTPUT_SHAPE_INVALID" }

                val frames = shape[1].toInt()
                val logits: FloatBuffer = output.floatBuffer
                    ?: throw IllegalStateException("NARA_SAR_ACOUSTIC_OUTPUT_NOT_FLOAT")
                val expectedValues = frames * NaraSarAsrPolicy.VOCAB_SIZE
                require(logits.capacity() >= expectedValues) {
                    "NARA_SAR_ACOUSTIC_OUTPUT_LENGTH_INVALID"
                }
                val rows = ArrayList<List<NaraSarCandidate>>(frames)
                for (frame in 0 until frames) {
                    if (Thread.currentThread().isInterrupted) {
                        throw InterruptedException("Nara SAR transcription cancelled.")
                    }
                    rows.add(topCandidates(logits, frame * NaraSarAsrPolicy.VOCAB_SIZE))
                }
                return NaraSarSyllableConstraint.normalize(
                    activeDecoder.decode(rows) { Thread.currentThread().isInterrupted },
                ).trim()
            } finally {
                result.close()
            }
        } finally {
            runCatching { input?.close() }
            normalized.fill(0f)
            samples.fill(0)
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(this) {
            runCatching { session?.close() }
            session = null
            runCatching { decoder?.close() }
            decoder = null
        }
    }

    private fun topCandidates(buffer: FloatBuffer, offset: Int): List<NaraSarCandidate> {
        val ids = IntArray(NaraSarAsrPolicy.TOP_K) { -1 }
        val scores = FloatArray(NaraSarAsrPolicy.TOP_K) { Float.NEGATIVE_INFINITY }

        for (tokenId in 0 until NaraSarAsrPolicy.VOCAB_SIZE) {
            val value = buffer.get(offset + tokenId)
            require(value.isFinite()) { "NARA_SAR_ACOUSTIC_OUTPUT_NON_FINITE" }
            var insertion = NaraSarAsrPolicy.TOP_K
            for (position in 0 until NaraSarAsrPolicy.TOP_K) {
                if (value > scores[position] ||
                    (value == scores[position] && (ids[position] < 0 || tokenId < ids[position]))
                ) {
                    insertion = position
                    break
                }
            }
            if (insertion < NaraSarAsrPolicy.TOP_K) {
                for (position in NaraSarAsrPolicy.TOP_K - 1 downTo insertion + 1) {
                    scores[position] = scores[position - 1]
                    ids[position] = ids[position - 1]
                }
                scores[insertion] = value
                ids[insertion] = tokenId
            }
        }
        return ids.indices.map { index ->
            NaraSarCandidate(ids[index], scores[index])
        }
    }

    private fun parseCanonicalWav(wav: ByteArray): ShortArray {
        require(wav.size >= 44) { "NARA_SAR_INVALID_WAV_HEADER" }
        val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        require(ascii(wav, 0, 4) == "RIFF" && ascii(wav, 8, 4) == "WAVE") {
            "NARA_SAR_INVALID_WAV_CONTAINER"
        }
        require(buffer.getInt(4) == wav.size - 8) {
            "NARA_SAR_INVALID_WAV_RIFF_LENGTH"
        }
        require(ascii(wav, 12, 4) == "fmt " && ascii(wav, 36, 4) == "data") {
            "NARA_SAR_INVALID_WAV_LAYOUT"
        }
        require(buffer.getInt(16) == PCM_FORMAT_CHUNK_BYTES) {
            "NARA_SAR_UNSUPPORTED_WAV_FORMAT_CHUNK"
        }
        require(buffer.getShort(20).toInt() == PCM_FORMAT_CODE) {
            "NARA_SAR_UNSUPPORTED_WAV_ENCODING"
        }
        require(buffer.getShort(22).toInt() == NaraSarAsrPolicy.CHANNELS) {
            "NARA_SAR_UNSUPPORTED_WAV_CHANNELS"
        }
        require(buffer.getInt(24) == NaraSarAsrPolicy.SAMPLE_RATE_HZ) {
            "NARA_SAR_UNSUPPORTED_WAV_SAMPLE_RATE"
        }
        require(buffer.getInt(28) == EXPECTED_BYTE_RATE) {
            "NARA_SAR_UNSUPPORTED_WAV_BYTE_RATE"
        }
        require(buffer.getShort(32).toInt() == NaraSarAsrPolicy.BYTES_PER_SAMPLE) {
            "NARA_SAR_UNSUPPORTED_WAV_BLOCK_ALIGNMENT"
        }
        require(buffer.getShort(34).toInt() == BITS_PER_SAMPLE) {
            "NARA_SAR_UNSUPPORTED_WAV_BIT_DEPTH"
        }
        val dataBytes = buffer.getInt(40)
        require(dataBytes > 0 && dataBytes % NaraSarAsrPolicy.BYTES_PER_SAMPLE == 0) {
            "NARA_SAR_INVALID_WAV_DATA_LENGTH"
        }
        require(44L + dataBytes == wav.size.toLong()) {
            "NARA_SAR_INVALID_WAV_DATA_BOUNDS"
        }
        val sampleCount = dataBytes / NaraSarAsrPolicy.BYTES_PER_SAMPLE
        require(NaraSarAsrPolicy.isValidChunk(sampleCount)) {
            "NARA_SAR_AUDIO_CHUNK_OUT_OF_RANGE"
        }
        return ShortArray(sampleCount) { index ->
            buffer.getShort(44 + index * NaraSarAsrPolicy.BYTES_PER_SAMPLE)
        }
    }

    private fun ascii(bytes: ByteArray, offset: Int, length: Int): String =
        String(bytes, offset, length, Charsets.US_ASCII)

    companion object {
        private const val SILENCE_EPSILON = 1e-5f
        private const val PCM_FORMAT_CHUNK_BYTES = 16
        private const val PCM_FORMAT_CODE = 1
        private const val BITS_PER_SAMPLE = 16
        private const val EXPECTED_BYTE_RATE =
            NaraSarAsrPolicy.SAMPLE_RATE_HZ * NaraSarAsrPolicy.CHANNELS * NaraSarAsrPolicy.BYTES_PER_SAMPLE
    }
}
