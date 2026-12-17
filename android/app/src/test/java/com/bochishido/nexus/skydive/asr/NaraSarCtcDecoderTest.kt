package com.bochishido.nexus.skydive.asr

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class NaraSarCtcDecoderTest {
    @Test
    fun collapsesAdjacentCtcRepeatsAndPreservesRepeatsSeparatedByBlank() {
        val directory = kotlin.io.path.createTempDirectory("nara-sar-ctc-").toFile()
        try {
            val metadata = File(directory, "sar.json")
            val languageModel = File(directory, "language.lm")
            writeMetadata(metadata)
            writeLanguageModel(languageModel)

            NaraSarCtcDecoder(metadata, languageModel).use { decoder ->
                // The same non-blank symbol on adjacent frames is one CTC
                // symbol, not two repeated Burmese/English characters.
                assertEquals(
                    "a",
                    decoder.decode(listOf(acousticRow(1), acousticRow(1))),
                )

                // A blank frame separates two identical labels, so both
                // characters must survive prefix decoding.
                assertEquals(
                    "aa",
                    decoder.decode(listOf(acousticRow(1), acousticRow(0), acousticRow(1))),
                )
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun acousticRow(preferredTokenId: Int): List<NaraSarCandidate> {
        val ids = if (preferredTokenId == 0) {
            listOf(0, 1) + (2..9)
        } else {
            listOf(1, 0) + (2..9)
        }
        return ids.map { tokenId ->
            val score = when {
                tokenId == preferredTokenId -> 0f
                tokenId == 0 || tokenId == 1 -> -30f
                else -> -100f
            }
            NaraSarCandidate(tokenId, score)
        }
    }

    private fun writeMetadata(file: File) {
        val mapping = JSONObject()
        for (tokenId in 1 until NaraSarAsrPolicy.VOCAB_SIZE - 4 + 1) {
            mapping.put(tokenId.toString(), if (tokenId == 1) "a" else "")
        }
        val metadata = JSONObject()
            .put("checkpoint", "run3-step_6000")
            .put("sampleRate", 16_000)
            .put("blankId", 0)
            .put("vocabSize", NaraSarAsrPolicy.VOCAB_SIZE)
            .put("beam", NaraSarAsrPolicy.BEAM_WIDTH)
            .put("topk", NaraSarAsrPolicy.TOP_K)
            .put("alpha", 0.6)
            .put("beta", 0.0)
            .put("id2char", mapping)
        file.writeText(metadata.toString(), Charsets.UTF_8)
    }

    private fun writeLanguageModel(file: File) {
        val header = JSONObject()
            .put("keyWidth", 1)
            .put(
                "vocab",
                JSONArray()
                    .put("<unk>")
                    .put("~~")
                    .put("a")
                    .put("▁"),
            )
            .put(
                "blocks",
                JSONArray().put(
                    JSONObject()
                        .put("offset", 0)
                        .put("count", 4),
                ),
            )
            .toString()
            .toByteArray(Charsets.UTF_8)

        val records = ByteArrayOutputStream()
        val logProbabilities = floatArrayOf(-5f, -5f, -0.001f, -5f)
        for (tokenId in logProbabilities.indices) {
            records.write(tokenId)
            records.write(
                ByteBuffer.allocate(8)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .putFloat(logProbabilities[tokenId])
                    .putFloat(0f)
                    .array(),
            )
        }

        RandomAccessFile(file, "rw").use { output ->
            output.setLength(0L)
            output.write("NARALM01".toByteArray(Charsets.US_ASCII))
            output.write(
                ByteBuffer.allocate(4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .putInt(header.size)
                    .array(),
            )
            output.write(header)
            output.write(records.toByteArray())
            output.fd.sync()
        }
    }
}
