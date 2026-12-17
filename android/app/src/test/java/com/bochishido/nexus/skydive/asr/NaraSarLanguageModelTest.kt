package com.bochishido.nexus.skydive.asr

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NaraSarLanguageModelTest {
    @Test
    fun readsPinnedFormatAndAppliesBigramAndBackoffScores() {
        val file = File.createTempFile("nara-sar-lm-", ".bin")
        try {
            writeTinyModel(file)
            NaraSarLanguageModel(file).use { model ->
                val start = model.startHistory()
                assertArrayEquals(intArrayOf(1), start)

                val bigram = model.advance(start, "a")
                assertEquals(-0.125, bigram.score, 0.00001)
                assertArrayEquals(intArrayOf(1, 2), bigram.history)

                val backoff = model.advance(start, "unknown-token")
                assertEquals(-4.9, backoff.score, 0.0001)
                assertArrayEquals(intArrayOf(1, 0), backoff.history)
            }
        } finally {
            file.delete()
        }
    }

    private fun writeTinyModel(file: File) {
        val header = """
            {
              "keyWidth": 1,
              "vocab": ["<unk>", "<s>", "a", "▁"],
              "blocks": [
                {"offset": 0, "count": 4},
                {"offset": 36, "count": 1}
              ]
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val data = ByteArrayOutputStream()
        listOf(
            0 to (-5.0f to 0.0f),
            1 to (-4.0f to 0.1f),
            2 to (-3.0f to 0.0f),
            3 to (-3.5f to 0.0f),
        ).forEach { (tokenId, scores) ->
            data.write(tokenId)
            writeScores(data, scores.first, scores.second)
        }

        data.write(1)
        data.write(2)
        writeScores(data, -0.125f, 0.0f)

        RandomAccessFile(file, "rw").use { output ->
            output.setLength(0L)
            output.write("NARALM01".toByteArray(Charsets.US_ASCII))
            val length = ByteBuffer.allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(header.size)
                .array()
            output.write(length)
            output.write(header)
            output.write(data.toByteArray())
            output.fd.sync()
        }
    }

    private fun writeScores(output: ByteArrayOutputStream, logProbability: Float, backoff: Float) {
        val bytes = ByteBuffer.allocate(8)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(logProbability)
            .putFloat(backoff)
            .array()
        output.write(bytes)
    }
}
