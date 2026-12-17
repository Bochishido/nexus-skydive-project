package com.bochishido.nexus.skydive.asr

/*
 * Port derived from Nara SAR sar_decoder.py.
 * Copyright 2026 Nara contributors.
 * Modified for Kotlin/Android integration by the NEXUS Skydive project.
 * SPDX-License-Identifier: Apache-2.0
 */

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.LinkedHashMap
import org.json.JSONObject

/** Memory-mapped reader for the portable NARALM01 character 6-gram binary. */
internal class NaraSarLanguageModel(file: File) : Closeable {
    private val randomAccessFile = RandomAccessFile(file, "r")
    private val channel = randomAccessFile.channel
    private val mapped: ByteBuffer
    private val dataStart: Int
    private val keyWidth: Int
    private val vocab = HashMap<String, Int>()
    private val unknownId: Int
    private val blocks: List<Block>

    private data class Block(val offset: Int, val count: Int)
    data class Advance(val score: Double, val history: IntArray)

    private val lookupCache = object : LinkedHashMap<String, FloatArray>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?): Boolean =
            size > MAX_LOOKUP_CACHE
    }

    init {
        require(file.isFile && file.length() in 16..Int.MAX_VALUE.toLong()) {
            "Invalid Nara SAR language-model file size."
        }
        mapped = channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            .order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(MAGIC_BYTES)
        for (index in magic.indices) magic[index] = mapped.get(index)
        require(String(magic, Charsets.US_ASCII) == MAGIC) {
            "Invalid Nara SAR language model header."
        }
        val headerLength = mapped.getInt(8)
        require(headerLength in 2..MAX_HEADER_BYTES && 12L + headerLength < file.length()) {
            "Invalid Nara SAR language-model metadata length."
        }
        val headerBytes = ByteArray(headerLength)
        val headerView = mapped.duplicate()
        headerView.position(12)
        headerView.get(headerBytes)
        val header = JSONObject(String(headerBytes, Charsets.UTF_8))
        keyWidth = header.getInt("keyWidth")
        require(keyWidth in 1..4) { "Unsupported Nara SAR language-model key width." }
        val vocabArray = header.getJSONArray("vocab")
        require(vocabArray.length() > 0 && vocabArray.length() <= 1_000_000) {
            "Invalid Nara SAR language-model vocabulary."
        }
        for (index in 0 until vocabArray.length()) {
            val token = vocabArray.getString(index)
            vocab.putIfAbsent(token, index)
        }
        unknownId = vocab["<unk>"] ?: error("Nara SAR language model has no <unk> token.")
        require(vocab.containsKey("~~")) { "Nara SAR language model has no sentence-start token." }

        val blockArray = header.getJSONArray("blocks")
        require(blockArray.length() >= 1 && blockArray.length() <= 8) {
            "Invalid Nara SAR language-model n-gram blocks."
        }
        blocks = (0 until blockArray.length()).map { index ->
            val block = blockArray.getJSONObject(index)
            Block(
                offset = block.getLong("offset").also {
                    require(it in 0..Int.MAX_VALUE.toLong())
                }.toInt(),
                count = block.getInt("count").also { require(it >= 0) },
            )
        }
        dataStart = 12 + headerLength
        blocks.forEachIndexed { order, block ->
            val recordSize = (order + 1) * keyWidth + SCORE_BYTES
            val end = dataStart.toLong() + block.offset + block.count.toLong() * recordSize
            require(end <= file.length()) { "Nara SAR language-model block exceeds the file." }
        }
    }

    fun startHistory(): IntArray = intArrayOf(vocab.getValue("~~"))

    fun advance(history: IntArray, character: String): Advance {
        val token = if (character == " ") "▁" else character
        val index = vocab[token] ?: unknownId
        var context = history.toList()
        var backoff = 0.0
        val score: Double
        while (true) {
            val extended = context + index
            val found = lookup(extended)
            if (found != null) {
                score = backoff + found[0].toDouble()
                break
            }
            if (context.isEmpty()) {
                throw IllegalStateException("Nara SAR language model is missing a required unigram.")
            }
            val contextScore = lookup(context)
            if (contextScore != null) backoff += contextScore[1].toDouble()
            context = context.drop(1)
        }
        val nextHistory = (history.toList() + index).takeLast(MAX_HISTORY).toIntArray()
        return Advance(score, nextHistory)
    }

    private fun lookup(ids: List<Int>): FloatArray? {
        if (ids.isEmpty() || ids.size > blocks.size) return null
        val cacheKey = ids.joinToString(",")
        synchronized(lookupCache) {
            lookupCache[cacheKey]?.let { return it }
        }

        val block = blocks[ids.size - 1]
        val keyLength = ids.size * keyWidth
        val recordSize = keyLength + SCORE_BYTES
        val first = dataStart.toLong() + block.offset
        var low = 0
        var high = block.count
        while (low < high) {
            val middle = (low + high) ushr 1
            val at = first + middle.toLong() * recordSize
            var comparison = 0
            for (byteIndex in 0 until keyLength) {
                val tokenPosition = byteIndex / keyWidth
                val withinToken = byteIndex % keyWidth
                val shift = (keyWidth - 1 - withinToken) * 8
                val wanted = (ids[tokenPosition] ushr shift) and 0xff
                val actual = mapped.get((at + byteIndex).toInt()).toInt() and 0xff
                if (actual != wanted) {
                    comparison = actual.compareTo(wanted)
                    break
                }
            }
            when {
                comparison < 0 -> low = middle + 1
                comparison > 0 -> high = middle
                else -> {
                    val values = floatArrayOf(
                        mapped.getFloat((at + keyLength).toInt()),
                        mapped.getFloat((at + keyLength + 4).toInt()),
                    )
                    synchronized(lookupCache) { lookupCache[cacheKey] = values }
                    return values
                }
            }
        }
        return null
    }

    override fun close() {
        synchronized(lookupCache) { lookupCache.clear() }
        runCatching { channel.close() }
        runCatching { randomAccessFile.close() }
    }

    companion object {
        private const val MAGIC = "NARALM01"
        private const val MAGIC_BYTES = 8
        private const val SCORE_BYTES = 8
        private const val MAX_HEADER_BYTES = 4 * 1024 * 1024
        private const val MAX_HISTORY = 5
        private const val MAX_LOOKUP_CACHE = 16_384
    }
}

internal data class NaraSarCandidate(val tokenId: Int, val score: Float)

/** Exact release decoder settings: CTC prefix beam 16, top-k 10, alpha .6, beta 0. */
internal class NaraSarCtcDecoder(metadataFile: File, languageModelFile: File) : Closeable {
    private val metadata = JSONObject(metadataFile.readText(Charsets.UTF_8))
    private val idToCharacter = HashMap<Int, String>()
    private val languageModel = NaraSarLanguageModel(languageModelFile)
    private val constraint = NaraSarSyllableConstraint()

    private data class Beam(
        var blank: Double = NEGATIVE_INFINITY,
        var nonBlank: Double = NEGATIVE_INFINITY,
        var languageScore: Double = 0.0,
        var history: IntArray,
        var syllableStates: Set<NaraSarSyllableState>,
    )

    init {
        require(metadata.getString("checkpoint") == "run3-step_6000")
        require(metadata.getInt("sampleRate") == 16_000)
        require(metadata.getInt("blankId") == 0)
        require(metadata.getInt("vocabSize") == NaraSarAsrPolicy.VOCAB_SIZE)
        require(metadata.getInt("beam") == NaraSarAsrPolicy.BEAM_WIDTH)
        require(metadata.getInt("topk") == NaraSarAsrPolicy.TOP_K)
        require(kotlin.math.abs(metadata.getDouble("alpha") - LANGUAGE_MODEL_WEIGHT) < 1e-9)
        require(metadata.getDouble("beta") == 0.0)
        val mapping = metadata.getJSONObject("id2char")
        val keys = mapping.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            idToCharacter[key.toInt()] = mapping.getString(key)
        }
        require(!idToCharacter.containsKey(0))
        require(idToCharacter.size == NaraSarAsrPolicy.VOCAB_SIZE - 4) {
            "Nara SAR character map does not match its pinned vocabulary."
        }
    }

    fun decode(
        rows: List<List<NaraSarCandidate>>,
        isCancelled: () -> Boolean = { false },
    ): String {
        require(rows.isNotEmpty()) { "NARA_SAR_EMPTY_ACOUSTIC_OUTPUT" }
        var beams = linkedMapOf(
            "" to Beam(
                // CTC starts with the empty prefix emitted by a blank path:
                // P(blank | empty prefix) = 1, P(non-blank) = 0.
                // Leaving both at -infinity discards the first acoustic frame.
                blank = 0.0,
                history = languageModel.startHistory(),
                syllableStates = constraint.startState(),
            ),
        )

        for (row in rows) {
            if (isCancelled()) throw InterruptedException("Nara SAR transcription cancelled.")
            require(row.size == NaraSarAsrPolicy.TOP_K) { "NARA_SAR_INVALID_TOP_K_ROW" }
            val shift = row.first().score.toDouble()
            val following = LinkedHashMap<String, Beam>()

            fun beamFor(
                prefix: String,
                history: IntArray,
                languageScore: Double,
                states: Set<NaraSarSyllableState>,
            ): Beam = following.getOrPut(prefix) {
                Beam(
                    history = history,
                    languageScore = languageScore,
                    syllableStates = states,
                )
            }

            for ((prefix, beam) in beams) {
                val total = logSum(beam.blank, beam.nonBlank)
                val lastCharacter = prefix.lastOrNull()
                for (candidate in row) {
                    val logProbability = candidate.score.toDouble() - shift
                    if (candidate.tokenId == NaraSarAsrPolicy.BLANK_ID) {
                        val target = beamFor(
                            prefix,
                            beam.history,
                            beam.languageScore,
                            beam.syllableStates,
                        )
                        target.blank = logSum(target.blank, total + logProbability)
                        continue
                    }

                    val character = idToCharacter[candidate.tokenId] ?: continue
                    if (character.isEmpty()) continue
                    val nextPrefix = prefix + character
                    val isCtcRepeat = character.last() == lastCharacter

                    // CTC can repeat the same token without appending a new
                    // character. That path must not be blocked by the
                    // language/syllable constraints used for real extensions.
                    if (isCtcRepeat) {
                        val repeated = beamFor(
                            prefix,
                            beam.history,
                            beam.languageScore,
                            beam.syllableStates,
                        )
                        repeated.nonBlank = logSum(
                            repeated.nonBlank,
                            beam.nonBlank + logProbability,
                        )
                        if (beam.blank == NEGATIVE_INFINITY) continue
                    }

                    val nextStates = constraint.step(beam.syllableStates, character) ?: continue
                    val advanced = languageModel.advance(beam.history, character)
                    if (isCtcRepeat) {
                        val extended = beamFor(
                            nextPrefix,
                            advanced.history,
                            beam.languageScore + advanced.score,
                            nextStates,
                        )
                        extended.nonBlank = logSum(
                            extended.nonBlank,
                            beam.blank + logProbability,
                        )
                    } else {
                        val extended = beamFor(
                            nextPrefix,
                            advanced.history,
                            beam.languageScore + advanced.score,
                            nextStates,
                        )
                        extended.nonBlank = logSum(
                            extended.nonBlank,
                            total + logProbability,
                        )
                    }
                }
            }
            if (following.isEmpty()) {
                throw IllegalStateException("Nara SAR final decoder has no legal beam.")
            }
            beams = following.entries
                .sortedByDescending { (_, beam) ->
                    logSum(beam.blank, beam.nonBlank) + LANGUAGE_MODEL_WEIGHT * beam.languageScore
                }
                .take(NaraSarAsrPolicy.BEAM_WIDTH)
                .associateTo(LinkedHashMap()) { it.key to it.value }
        }

        val legal = beams.filterValues { constraint.canFinish(it.syllableStates) }
        val candidates = if (legal.isNotEmpty()) legal else beams
        return candidates.maxByOrNull { (_, beam) ->
            logSum(beam.blank, beam.nonBlank) + LANGUAGE_MODEL_WEIGHT * beam.languageScore
        }?.key.orEmpty()
    }

    override fun close() {
        languageModel.close()
    }

    companion object {
        private const val LANGUAGE_MODEL_WEIGHT = 0.6
        private const val NEGATIVE_INFINITY = Double.NEGATIVE_INFINITY

        private fun logSum(first: Double, second: Double): Double {
            if (first == NEGATIVE_INFINITY) return second
            if (second == NEGATIVE_INFINITY) return first
            val high = maxOf(first, second)
            return high + kotlin.math.ln(kotlin.math.exp(first - high) + kotlin.math.exp(second - high))
        }
    }
}
