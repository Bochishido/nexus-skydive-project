package com.bochishido.nexus.skydive.voice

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
 * Stateful one-window-at-a-time Silero VAD v6.3 runtime.
 *
 * The model consumes the previous 64 samples plus the next 512 samples, and
 * carries its [2, 1, 128] recurrent state between calls. All inference uses the
 * existing ONNX Runtime CPU dependency; no new runtime or provider is added.
 */
class SileroVadRuntime(modelFile: File) : Closeable {
    private val environment = OrtEnvironment.getEnvironment()
    private val closed = AtomicBoolean(false)
    private val session: OrtSession
    private val sessionOptions: OrtSession.SessionOptions
    private val sampleRateTensor: OnnxTensor
    private val state = FloatArray(STATE_ELEMENTS)
    private val context = FloatArray(SileroVadTensorPolicy.CONTEXT_SAMPLES)

    init {
        require(
            modelFile.isFile &&
                SileroVadModelCatalog.hasValidFileSize(modelFile.length()),
        ) { "SILERO_VAD_MODEL_FILE_INVALID" }

        val options = OrtSession.SessionOptions()
        options.setIntraOpNumThreads(1)
        options.setInterOpNumThreads(1)
        var prepared: OrtSession? = null
        var rateTensor: OnnxTensor? = null
        try {
            val createdSession = environment.createSession(modelFile.absolutePath, options)
            prepared = createdSession
            val expectedInputs = setOf("input", "state", "sr")
            val expectedOutputs = setOf("output", "stateN")
            require(createdSession.inputNames == expectedInputs) {
                "SILERO_VAD_INPUT_CONTRACT_MISMATCH"
            }
            require(createdSession.outputNames == expectedOutputs) {
                "SILERO_VAD_OUTPUT_CONTRACT_MISMATCH"
            }
            validateShape(createdSession.inputInfo["input"]?.info as? TensorInfo, longArrayOf(1L, INPUT_SAMPLES.toLong()), "input")
            validateShape(createdSession.inputInfo["state"]?.info as? TensorInfo, longArrayOf(2L, 1L, 128L), "state")
            validateShape(createdSession.outputInfo["output"]?.info as? TensorInfo, longArrayOf(1L, 1L), "output")
            validateShape(createdSession.outputInfo["stateN"]?.info as? TensorInfo, longArrayOf(2L, 1L, 128L), "stateN")
            val createdRateTensor = OnnxTensor.createTensor(environment, SAMPLE_RATE_HZ.toLong())
            rateTensor = createdRateTensor
            session = createdSession
            sessionOptions = options
            sampleRateTensor = createdRateTensor
            prepared = null
            rateTensor = null
        } catch (failure: Exception) {
            runCatching { rateTensor?.close() }
            runCatching { prepared?.close() }
            runCatching { options.close() }
            throw failure
        } catch (failure: Error) {
            runCatching { rateTensor?.close() }
            runCatching { prepared?.close() }
            runCatching { options.close() }
            throw failure
        }
    }

    /** Returns the model's probability that this 32 ms window contains speech. */
    @Synchronized
    fun speechProbability(window: ShortArray): Float {
        check(!closed.get()) { "SILERO_VAD_RUNTIME_CLOSED" }
        val inputValues = SileroVadTensorPolicy.buildInput(context, window)
        val inputBuffer = ByteBuffer.allocateDirect(INPUT_SAMPLES * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        inputBuffer.put(inputValues)
        inputBuffer.rewind()

        val stateBuffer = ByteBuffer.allocateDirect(STATE_ELEMENTS * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        stateBuffer.put(state)
        stateBuffer.rewind()

        var inputTensor: OnnxTensor? = null
        var stateTensor: OnnxTensor? = null
        try {
            val createdInputTensor = OnnxTensor.createTensor(
                environment,
                inputBuffer,
                longArrayOf(1L, INPUT_SAMPLES.toLong()),
            )
            inputTensor = createdInputTensor
            val createdStateTensor = OnnxTensor.createTensor(
                environment,
                stateBuffer,
                longArrayOf(2L, 1L, 128L),
            )
            stateTensor = createdStateTensor

            val outputs = session.run(
                mapOf(
                    "input" to createdInputTensor,
                    "state" to createdStateTensor,
                    "sr" to sampleRateTensor,
                ),
                linkedSetOf("output", "stateN"),
            )
            try {
                val probabilityTensor = outputs[0] as? OnnxTensor
                    ?: throw IllegalStateException("SILERO_VAD_PROBABILITY_OUTPUT_INVALID")
                val stateOutput = outputs[1] as? OnnxTensor
                    ?: throw IllegalStateException("SILERO_VAD_STATE_OUTPUT_INVALID")
                val probabilityShape = (probabilityTensor.info as TensorInfo).shape
                val nextStateShape = (stateOutput.info as TensorInfo).shape
                require(probabilityShape.contentEquals(longArrayOf(1L, 1L))) {
                    "SILERO_VAD_PROBABILITY_SHAPE_INVALID"
                }
                require(nextStateShape.contentEquals(longArrayOf(2L, 1L, 128L))) {
                    "SILERO_VAD_STATE_SHAPE_INVALID"
                }
                val probability = probabilityTensor.floatBuffer
                    ?.get(0)
                    ?: throw IllegalStateException("SILERO_VAD_PROBABILITY_OUTPUT_NOT_FLOAT")
                SileroVadTensorPolicy.validateProbability(probability)

                val stateValues: FloatBuffer = stateOutput.floatBuffer
                    ?: throw IllegalStateException("SILERO_VAD_STATE_OUTPUT_NOT_FLOAT")
                require(stateValues.capacity() >= STATE_ELEMENTS) {
                    "SILERO_VAD_STATE_OUTPUT_LENGTH_INVALID"
                }
                for (index in state.indices) state[index] = stateValues.get(index)
                SileroVadTensorPolicy.updateContext(context, window)
                return probability
            } finally {
                outputs.close()
            }
        } finally {
            runCatching { inputTensor?.close() }
            runCatching { stateTensor?.close() }
            inputValues.fill(0f)
            zeroBuffer(inputBuffer)
            zeroBuffer(stateBuffer)
        }
    }

    /** Reset recurrent state and left context at the start of a new mic session. */
    @Synchronized
    fun reset() {
        check(!closed.get()) { "SILERO_VAD_RUNTIME_CLOSED" }
        state.fill(0f)
        context.fill(0f)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(this) {
            state.fill(0f)
            context.fill(0f)
            runCatching { sampleRateTensor.close() }
            runCatching { session.close() }
            runCatching { sessionOptions.close() }
        }
    }

    private fun validateShape(info: TensorInfo?, expected: LongArray, name: String) {
        require(info != null && info.shape.contentEquals(expected)) {
            "SILERO_VAD_${name.uppercase()}_SHAPE_MISMATCH"
        }
    }

    private fun zeroBuffer(buffer: FloatBuffer) {
        buffer.clear()
        while (buffer.hasRemaining()) buffer.put(0f)
    }

    companion object {
        private const val SAMPLE_RATE_HZ = 16_000
        private const val INPUT_SAMPLES = SileroVadTensorPolicy.INPUT_SAMPLES
        private const val STATE_ELEMENTS = 2 * 1 * 128
    }
}

/** Deterministic preprocessing and output validation for the pinned VAD tensor contract. */
object SileroVadTensorPolicy {
    const val CONTEXT_SAMPLES = 64
    const val WINDOW_SAMPLES = 512
    const val INPUT_SAMPLES = CONTEXT_SAMPLES + WINDOW_SAMPLES

    fun buildInput(context: FloatArray, window: ShortArray): FloatArray {
        require(context.size == CONTEXT_SAMPLES) { "SILERO_VAD_CONTEXT_SIZE_INVALID" }
        require(window.size == WINDOW_SAMPLES) { "SILERO_VAD_WINDOW_SIZE_INVALID" }
        val values = FloatArray(INPUT_SAMPLES)
        context.copyInto(values, 0)
        for (index in window.indices) {
            values[CONTEXT_SAMPLES + index] = window[index].toFloat() / 32_768f
        }
        return values
    }

    fun updateContext(context: FloatArray, window: ShortArray) {
        require(context.size == CONTEXT_SAMPLES) { "SILERO_VAD_CONTEXT_SIZE_INVALID" }
        require(window.size == WINDOW_SAMPLES) { "SILERO_VAD_WINDOW_SIZE_INVALID" }
        val first = window.size - CONTEXT_SAMPLES
        for (index in context.indices) {
            context[index] = window[first + index].toFloat() / 32_768f
        }
    }

    fun validateProbability(value: Float): Float {
        require(value.isFinite() && value in 0f..1f) { "SILERO_VAD_PROBABILITY_INVALID" }
        return value
    }
}
