package com.bochishido.nexus.skydive.tts

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * User-selected, private-storage voice pack catalog.
 *
 * Model weights are never bundled in the APK or repository. Files are fetched
 * from a pinned Hugging Face revision and SHA-256 verified before activation.
 */
object NaraTtsVoiceCatalog {
    const val REPOSITORY = "amkyawdev/nara-mini-v1-voices"
    const val REVISION = "3e1f6a19bbdae43e0f1dccbe915bdd3e95d0228c"
    const val APPROX_PACK_MIB = 181
    const val MIN_STORAGE_RESERVE_BYTES = 256L * 1024L * 1024L
    const val APPROX_PACK_BYTES = 190_000_000L

    data class FileSpec(
        val name: String,
        val sha256: String,
        val maxBytes: Long,
    )

    data class Voice(
        val id: String,
        val label: String,
        val files: List<FileSpec>,
    )

    val voices = listOf(
        Voice(
            id = "shoon",
            label = "Shoon",
            files = listOf(
                FileSpec("encoder.onnx", "96d01ea2e861cfc38b0423b56f56896404a786382b2af1f4a8299464df6b06ae", 95_000_000L),
                FileSpec("decoder.onnx", "317c6248bbee3091152333e0d9976c3005bbf30e131552d4fb2585e879291814", 130_000_000L),
                FileSpec("voice.json", "e98214f5c1f9710bb4e0ae3e40e6baa3ef3a8667400c0f2bdae8980020717d1a", 5_000_000L),
            ),
        ),
        Voice(
            id = "thazin",
            label = "Thazin",
            files = listOf(
                FileSpec("encoder.onnx", "61f4e9c34624540d8e9ab8163f741b785bc2f17f7db8a98694aa87720d1fa7cd", 95_000_000L),
                FileSpec("decoder.onnx", "2fea887904a2e7098757e4a1a111b6c59ceae8f1ce76f78f8600cb0e66e58824", 130_000_000L),
                FileSpec("voice.json", "56aabb3af53b530e522155ea78edca6547f3eed35da47ff39522d18c4b3a83be", 5_000_000L),
            ),
        ),
        Voice(
            id = "ko-banyar",
            label = "Ko Banyar",
            files = listOf(
                FileSpec("encoder.onnx", "272ea5129a268995d17e7c551380fa021300d275f6d1d8c4c4b267bf389f6c77", 95_000_000L),
                FileSpec("decoder.onnx", "021077f87009fd406c0b83645c94401f03c4f69cd767a5fb8197d3ba659d250c", 130_000_000L),
                FileSpec("voice.json", "4d08270607b233aef90d819ef37ed34411c28ac68ae5015343b81e506cb6a694", 5_000_000L),
            ),
        ),
        Voice(
            id = "htet-myat",
            label = "Htet Myat",
            files = listOf(
                FileSpec("encoder.onnx", "c9ddd2726904c91a56f3dc9bb43bbf3e75a6f472a820e4e61db4e25af617b5bd", 95_000_000L),
                FileSpec("decoder.onnx", "408df3eb84f516d27a2a09d416572ca58712412148c5fd2fd403df225c727f48", 130_000_000L),
                FileSpec("voice.json", "4f9d724b894d9ad17f055361b465addf4a2b6f20c0b63ae9592a6665015c5c2f", 5_000_000L),
            ),
        ),
    )

    fun find(voiceId: String): Voice? = voices.firstOrNull { it.id == voiceId }
}

data class NaraTtsDownloadProgress(
    val voiceId: String,
    val fileName: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
)

/**
 * Streams a user-confirmed voice pack to app-private storage. A .part file is
 * never considered installed, and the active engine opens files only after
 * all three SHA-256 hashes have been verified.
 */
class NaraTtsVoiceStore(
    private val root: File,
    private val usableBytesProvider: () -> Long = { root.usableSpace },
) {
    fun voiceDirectory(voiceId: String): File {
        require(NaraTtsVoiceCatalog.find(voiceId) != null) { "Unknown Nara voice." }
        return File(root, voiceId)
    }

    fun installedVoiceIds(): List<String> =
        NaraTtsVoiceCatalog.voices.map { it.id }.filter(::verifyVoice)

    fun verifyVoice(voiceId: String): Boolean {
        val voice = NaraTtsVoiceCatalog.find(voiceId) ?: return false
        val directory = File(root, voice.id)
        return voice.files.all { spec ->
            val target = File(directory, spec.name)
            target.isFile &&
                target.length() in 1..spec.maxBytes &&
                runCatching { sha256(target) == spec.sha256 }.getOrDefault(false)
        }
    }

    /**
     * Downloads only the requested voice. The caller must obtain confirmation
     * before invoking this method because the transfer is approximately 181 MiB.
     */
    @Synchronized
    fun ensureVoice(
        voiceId: String,
        onProgress: (NaraTtsDownloadProgress) -> Unit = {},
    ): File {
        val voice = NaraTtsVoiceCatalog.find(voiceId)
            ?: throw IllegalArgumentException("Unknown Nara voice.")
        val directory = File(root, voice.id)
        check(directory.isDirectory || directory.mkdirs()) {
            "Unable to create private voice storage."
        }
        // Reusing a verified voice must not require another free-space reserve.
        if (verifyVoice(voiceId)) return directory

        val missingBytes = voice.files.sumOf { spec ->
            val target = File(directory, spec.name)
            if (target.isFile && target.length() in 1..spec.maxBytes &&
                runCatching { sha256(target) == spec.sha256 }.getOrDefault(false)
            ) 0L else spec.maxBytes
        }
        val usable = usableBytesProvider()
        val required = missingBytes + NaraTtsVoiceCatalog.MIN_STORAGE_RESERVE_BYTES
        check(usable >= required) {
            "Not enough free storage for this offline voice and the 256 MiB reserve."
        }

        for (spec in voice.files) {
            val target = File(directory, spec.name)
            if (target.isFile && target.length() in 1..spec.maxBytes &&
                runCatching { sha256(target) == spec.sha256 }.getOrDefault(false)
            ) continue

            target.delete()
            downloadFile(voice.id, spec, target, onProgress)
        }

        check(verifyVoice(voiceId)) { "Voice integrity verification failed." }
        return directory
    }

    private fun downloadFile(
        voiceId: String,
        spec: NaraTtsVoiceCatalog.FileSpec,
        target: File,
        onProgress: (NaraTtsDownloadProgress) -> Unit,
    ) {
        val temporary = File(target.parentFile, "${target.name}.part")
        temporary.delete()
        var lastFailure: IOException? = null

        repeat(MAX_ATTEMPTS) {
            try {
                val url = "${BASE_URL}/${voiceId}/${spec.name}"
                val connection = openHttpsRedirects(url)
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) throw IOException("HTTP $code while downloading ${spec.name}")
                    val declaredLength = connection.contentLengthLong
                    if (declaredLength > spec.maxBytes) throw IOException("Voice file exceeds its size cap.")

                    val digest = MessageDigest.getInstance("SHA-256")
                    var copied = 0L
                    connection.inputStream.use { input ->
                        FileOutputStream(temporary).use { output ->
                            val buffer = ByteArray(COPY_BUFFER_BYTES)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (count == 0) continue
                                copied += count.toLong()
                                if (copied > spec.maxBytes) throw IOException("Voice file exceeded its size cap.")
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                                onProgress(
                                    NaraTtsDownloadProgress(
                                        voiceId = voiceId,
                                        fileName = spec.name,
                                        downloadedBytes = copied,
                                        totalBytes = declaredLength,
                                    ),
                                )
                            }
                            output.flush()
                            output.fd.sync()
                        }
                    }

                    if (declaredLength > 0 && copied != declaredLength) {
                        throw IOException("Incomplete voice download for ${spec.name}.")
                    }
                    val actualHash = digest.digest().toHex()
                    if (actualHash != spec.sha256) {
                        throw IOException("SHA-256 mismatch for ${spec.name}.")
                    }
                    atomicReplace(temporary, target)
                    return
                } finally {
                    connection.disconnect()
                }
            } catch (failure: IOException) {
                lastFailure = failure
                temporary.delete()
            }
        }
        throw lastFailure ?: IOException("Voice download failed.")
    }

    private fun openHttpsRedirects(url: String): HttpURLConnection {
        var current = URI(url)
        repeat(MAX_REDIRECTS + 1) {
            require(current.scheme.equals("https", ignoreCase = true)) {
                "Voice downloads require HTTPS."
            }
            val connection = (current.toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "NEXUS-Skydive-Android")
                setRequestProperty("Accept-Encoding", "identity")
            }
            val status = connection.responseCode
            if (status in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) throw IOException("HTTPS redirect omitted Location.")
                current = current.resolve(location)
            } else {
                return connection
            }
        }
        throw IOException("Too many voice-download redirects.")
    }

    private fun atomicReplace(source: File, destination: File) {
        try {
            Files.move(
                source.toPath(),
                destination.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            if (source.exists()) source.delete()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xff) }

    companion object {
        private const val BASE_URL =
            "https://huggingface.co/${NaraTtsVoiceCatalog.REPOSITORY}/resolve/${NaraTtsVoiceCatalog.REVISION}/onnx"
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val MAX_REDIRECTS = 6
        private const val MAX_ATTEMPTS = 2
    }
}
