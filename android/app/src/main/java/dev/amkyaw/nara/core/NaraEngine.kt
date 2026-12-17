package dev.amkyaw.nara.core

/*
 * Adapted from amkyawdev/mm-tts-app (Nara Mini v1), Apache-2.0.
 * NEXUS adds forEachAudioChunk() to emit bounded PCM chunks incrementally.
 * See NARA-MINI-LICENSE.txt and NARA-MINI-NOTICE.txt in app assets.
 */

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.max
import kotlin.math.roundToLong

/** ONNX speech engine for one Nara Mini v1 voice pack. */
class NaraEngine(
    val voiceDir: File,
    val voiceId: String,
    val phonemizer: Phonemizer,
    threads: Int = 4,
    val gapMs: Int = 200,
    val normalizeNumbers: Boolean = true,
    /** Upper bound on phoneme tokens per decoded chunk; bounds decoder memory. */
    val maxTokensPerChunk: Int = DEFAULT_MAX_TOKENS,
) : Closeable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private var encoder: OrtSession
    private var decoder: OrtSession
    private var closed = false
    private val voice: NaraVoice = NaraVoice.fromJson(
        voiceId,
        File(voiceDir, "voice.json").readText(Charsets.UTF_8),
    )
    val sampleRate: Int get() = voice.sampleRate
    private val gapSamples: Int = voice.sampleRate * gapMs / 1000

    init {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(max(1, threads))
            setInterOpNumThreads(1)
            // BASIC keeps the optimizer's transient allocations small; the graphs
            // are already exported in inference form.
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            // keeps peak RSS down on low-RAM phones (the decoder alone is ~106 MB)
            setCPUArenaAllocator(false)
        }
        try {
            val createdEncoder = env.createSession(File(voiceDir, "encoder.onnx").absolutePath, options)
            try {
                val createdDecoder = env.createSession(File(voiceDir, "decoder.onnx").absolutePath, options)
                encoder = createdEncoder
                decoder = createdDecoder
            } catch (failure: Throwable) {
                runCatching { createdEncoder.close() }
                throw failure
            }
        } finally {
            runCatching { options.close() }
        }
    }
    fun phonemes(text: String): String = phonemizer.phonemes(text, normalizeNumbers)

    /**
     * NEXUS modification: emit each bounded phoneme chunk as soon as it is
     * synthesized instead of building one full-utterance FloatArray. This is
     * chunked synthesis, not token-level streaming from the ONNX model.
     */
    fun forEachAudioChunk(
        text: String,
        speed: Float = 1f,
        onChunk: (FloatArray) -> Unit,
    ) {
        require(text.isNotBlank()) { "text must contain speech" }
        val pieces = chunkByTokens(text)
        require(pieces.isNotEmpty()) { "text must contain speech" }
        for (piece in pieces) {
            if (Thread.currentThread().isInterrupted) {
                throw InterruptedException("TTS synthesis cancelled.")
            }
            onChunk(synthesizePiece(piece, speed))
        }
    }

    /** Synthesizes [text] and returns mono PCM in [-1, 1] at [sampleRate]. */
    @Synchronized
    fun synthesize(text: String, speed: Float = 1f): FloatArray {
        require(text.isNotBlank()) { "text must contain speech" }
        val pieces = chunkByTokens(text)
        require(pieces.isNotEmpty()) { "text must contain speech" }
        var total = 0
        val rendered = ArrayList<FloatArray>(pieces.size)
        for (piece in pieces) {
            val audio = synthesizePiece(piece, speed)
            if (rendered.isNotEmpty()) {
                rendered.add(FloatArray(gapSamples))
                total += gapSamples
            }
            rendered.add(audio)
            total += audio.size
        }
        val out = FloatArray(total)
        var offset = 0
        for (chunk in rendered) {
            System.arraycopy(chunk, 0, out, offset, chunk.size)
            offset += chunk.size
        }
        for (i in out.indices) out[i] = out[i].coerceIn(-1f, 1f)
        return out
    }

    /**
     * Splits text so that no chunk exceeds [maxTokensPerChunk] phonemes. Long
     * chunks make the decoder allocate hundreds of MB at 24 kHz, which is what
     * killed the app on low-RAM phones.
     */
    fun chunkByTokens(text: String): List<String> {
        val out = ArrayList<String>()
        fun add(piece: String) {
            val trimmed = piece.trim()
            if (trimmed.isEmpty()) return
            val tokens = voice.tokenize(phonemizer.phonemes(trimmed, normalizeNumbers)).size
            if (tokens <= maxTokensPerChunk || trimmed.length <= MIN_SPLIT_CHARS) {
                out.add(trimmed)
                return
            }
            val (head, tail) = splitHalf(trimmed)
            if (head.isEmpty() || tail.isEmpty()) {
                out.add(trimmed)
                return
            }
            add(head)
            add(tail)
        }
        for (piece in splitSpeech(text)) add(piece)
        return out
    }

    private fun splitHalf(text: String): Pair<String, String> {
        val middle = text.length / 2
        val boundary = text.indexOfLast { it == ' ' || it == '။' || it == '၊' || it == '!' || it == '?' }
        val cut = when {
            boundary in 1 until text.length - 1 -> boundary + 1
            middle in 1 until text.length - 1 -> middle
            else -> -1
        }
        if (cut <= 0) return "" to ""
        return text.substring(0, cut) to text.substring(cut)
    }

    @Synchronized
    fun synthesizePiece(text: String, speed: Float = 1f): FloatArray {
        val tokens = voice.tokenize(phonemizer.phonemes(text, normalizeNumbers))
        require(tokens.isNotEmpty()) { "text produced no phonemes" }
        require(tokens.size <= NaraVoice.MAX_TOKENS) { "passage exceeds the phoneme context limit" }
        val style = voice.styleFor(tokens.size)

        val inputIds = LongArray(tokens.size + 2)
        for (i in tokens.indices) inputIds[i + 1] = tokens[i].toLong()
        val tokenTensor = OnnxTensor.createTensor(
            env, LongBuffer.wrap(inputIds), longArrayOf(1, inputIds.size.toLong()),
        )
        val styleTensor = OnnxTensor.createTensor(
            env, FloatBuffer.wrap(style), longArrayOf(1, style.size.toLong()),
        )

        try {
            val encoded = encoder.run(mapOf("tokens" to tokenTensor, "style" to styleTensor)).use { result ->
                var durations = (result.get("durations").get().value as Array<LongArray>)[0]
                if (speed != 1f && speed > 0f) {
                    durations = LongArray(durations.size) { index ->
                        max(1L, (durations[index] / speed.toDouble()).roundToLong())
                    }
                }

                val prosodyTensor = result.get("prosody").get() as OnnxTensor
                val textTensor = result.get("text").get() as OnnxTensor
                val prosodyChannels = prosodyTensor.info.shape[1].toInt()
                val prosodyFrames = prosodyTensor.info.shape[2].toInt()
                val textChannels = textTensor.info.shape[1].toInt()
                EncodedFeatures(
                    durations = durations,
                    prosodyChannels = prosodyChannels,
                    prosodyFrames = prosodyFrames,
                    textChannels = textChannels,
                    prosody = readFloats(prosodyTensor, prosodyChannels * prosodyFrames),
                    text = readFloats(textTensor, textChannels * prosodyFrames),
                )
            }

            var totalFrames = 0L
            for (duration in encoded.durations) totalFrames += duration
            require(totalFrames in 1..20_000) { "invalid predicted duration" }
            val frames = totalFrames.toInt()

            val expandedProsody = FloatArray(encoded.prosodyChannels * frames)
            val expandedText = FloatArray(encoded.textChannels * frames)
            expand(
                encoded.prosody,
                encoded.prosodyChannels,
                encoded.prosodyFrames,
                encoded.durations,
                expandedProsody,
            )
            expand(
                encoded.text,
                encoded.textChannels,
                encoded.prosodyFrames,
                encoded.durations,
                expandedText,
            )

            val prosodyInput = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(expandedProsody),
                longArrayOf(1, encoded.prosodyChannels.toLong(), frames.toLong()),
            )
            val textInput = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(expandedText),
                longArrayOf(1, encoded.textChannels.toLong(), frames.toLong()),
            )
            try {
                val audio = decoder.run(
                    mapOf("prosody" to prosodyInput, "text" to textInput, "style" to styleTensor),
                ).use { result ->
                    when (val value = (result.get(0) as OnnxTensor).value) {
                        is FloatArray -> value.copyOf()
                        is Array<*> -> (value[0] as FloatArray).copyOf()
                        else -> error("unexpected decoder output")
                    }
                }
                require(audio.size >= 2_400) { "the model produced invalid audio" }
                for (sample in audio) require(sample.isFinite()) { "the model produced invalid audio" }
                return audio
            } finally {
                textInput.close()
                prosodyInput.close()
            }
        } finally {
            styleTensor.close()
            tokenTensor.close()
        }
    }

    private data class EncodedFeatures(
        val durations: LongArray,
        val prosodyChannels: Int,
        val prosodyFrames: Int,
        val textChannels: Int,
        val prosody: FloatArray,
        val text: FloatArray,
    )

    private fun expand(src: FloatArray, channels: Int, frames: Int, durations: LongArray, dst: FloatArray) {
        var frameOut = 0
        for (f in 0 until frames) {
            val repeat = durations[f].toInt()
            for (r in 0 until repeat) {
                val dstBase = frameOut * channels
                for (c in 0 until channels) dst[dstBase + c] = src[c * frames + f]
                frameOut++
            }
        }
    }

    private fun readFloats(tensor: OnnxTensor, size: Int): FloatArray {
        val buffer = tensor.floatBuffer
        val out = FloatArray(size)
        buffer.get(out, 0, minOf(size, buffer.remaining()))
        return out
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true

        var firstFailure: Exception? = null
        try {
            encoder.close()
        } catch (failure: Exception) {
            firstFailure = failure
        }
        try {
            decoder.close()
        } catch (failure: Exception) {
            if (firstFailure == null) firstFailure = failure
        }
        firstFailure?.let { throw it }
    }

    companion object {
        const val MAX_PIECES = 200
        const val DEFAULT_MAX_TOKENS = 64
        private const val MIN_SPLIT_CHARS = 24

        fun splitSpeech(text: String, limit: Int = MAX_PIECES): List<String> {
            val units = ArrayList<String>()
            val sentences = Regex("(?<=[။!?…\\n])\\s*").split(text)
            for (sentence in sentences) {
                for (clauseRaw in Regex("(?<=၊)\\s*").split(sentence)) {
                    var clause = clauseRaw
                    while (clause.length > limit) {
                        var cut = clause.lastIndexOf(' ', limit - 1)
                        if (cut <= 0) cut = limit
                        units.add(clause.substring(0, cut))
                        clause = clause.substring(cut).trim()
                    }
                    if (clause.isNotBlank()) units.add(clause.trim())
                }
            }
            val pieces = ArrayList<String>()
            var current = ""
            for (unit in units) {
                if (current.isNotEmpty() && current.length + 1 + unit.length > limit) {
                    pieces.add(current)
                    current = unit
                } else {
                    current = if (current.isEmpty()) unit else "$current $unit"
                }
            }
            if (current.isNotEmpty()) pieces.add(current)
            return pieces
        }
    }
}
