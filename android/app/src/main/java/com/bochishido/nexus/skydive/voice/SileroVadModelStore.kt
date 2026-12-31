package com.bochishido.nexus.skydive.voice

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class SileroVadDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
)

/**
 * App-private, pinned Silero VAD model installation.
 *
 * No model asset is bundled in the APK. The model is activated only after the
 * exact expected byte length and SHA-256 have been verified.
 */
class SileroVadModelStore(
    val directory: File,
    private val usableBytesProvider: () -> Long = { directory.usableSpace },
) {
    val modelFile: File
        get() = File(directory, SileroVadModelCatalog.FILE_NAME)

    fun isInstalled(): Boolean {
        val marker = File(directory, SileroVadModelCatalog.READY_MARKER)
        return directory.isDirectory &&
            marker.isFile &&
            runCatching { marker.readText(Charsets.UTF_8).trim() }.getOrNull() ==
            SileroVadModelCatalog.REVISION &&
            modelFile.isFile &&
            SileroVadModelCatalog.hasValidFileSize(modelFile.length())
    }

    /** Full content verification before every model initialization. */
    fun verifyInstalled(): Boolean =
        isInstalled() && sha256(modelFile) == SileroVadModelCatalog.SHA256

    /** Called only after the user presses the explicit VAD-model download action. */
    suspend fun ensureDownloaded(
        onProgress: (SileroVadDownloadProgress) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        if (verifyInstalled()) return@withContext modelFile

        val readyMarker = File(directory, SileroVadModelCatalog.READY_MARKER)
        if (readyMarker.exists() && !readyMarker.delete()) {
            throw IOException("Unable to revoke the stale Silero VAD installation marker.")
        }

        val available = usableBytesProvider().coerceAtLeast(0L)
        if (available < SileroVadModelCatalog.requiredStorageBytes) {
            throw IOException("Silero VAD needs approximately 18 MB of free storage including reserve.")
        }
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Could not create private Silero VAD storage.")
        }

        val temporary = File(directory, "${SileroVadModelCatalog.FILE_NAME}.part")
        temporary.delete()
        try {
            val connection = openPinnedConnection()
            try {
                val response = connection.responseCode
                if (response !in 200..299) {
                    throw IOException("HTTP $response while downloading Silero VAD.")
                }
                val declaredLength = connection.contentLengthLong.takeIf { it > 0L }
                if (declaredLength != null && declaredLength > SileroVadModelCatalog.MAX_FILE_BYTES) {
                    throw IOException("Silero VAD model exceeds its size cap.")
                }

                val digest = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                var lastProgress = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(COPY_BUFFER_BYTES)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            copied += count
                            if (copied > SileroVadModelCatalog.MAX_FILE_BYTES) {
                                throw IOException("Silero VAD model exceeded its size cap.")
                            }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            if (copied - lastProgress >= PROGRESS_UPDATE_BYTES) {
                                lastProgress = copied
                                onProgress(SileroVadDownloadProgress(copied, declaredLength ?: SileroVadModelCatalog.FILE_BYTES))
                            }
                        }
                        output.flush()
                        output.fd.sync()
                    }
                }

                if (declaredLength != null && copied != declaredLength) {
                    throw IOException("Silero VAD model download was incomplete.")
                }
                if (!SileroVadModelCatalog.hasValidFileSize(copied)) {
                    throw IOException("Silero VAD model has an unexpected byte length.")
                }
                val actualDigest = digest.digest().toHex()
                if (actualDigest != SileroVadModelCatalog.SHA256) {
                    throw IOException("Silero VAD SHA-256 mismatch. The file was discarded.")
                }
                atomicReplace(temporary, modelFile)
                onProgress(SileroVadDownloadProgress(copied, copied))
            } finally {
                connection.disconnect()
            }

            val markerTemp = File(directory, "${SileroVadModelCatalog.READY_MARKER}.part")
            try {
                FileOutputStream(markerTemp).use { output ->
                    output.write(SileroVadModelCatalog.REVISION.toByteArray(Charsets.UTF_8))
                    output.fd.sync()
                }
                atomicReplace(markerTemp, readyMarker)
            } finally {
                markerTemp.delete()
            }

            if (!verifyInstalled()) {
                readyMarker.delete()
                throw IOException("Silero VAD model verification failed. It was not activated.")
            }
            modelFile
        } catch (failure: Exception) {
            temporary.delete()
            throw failure
        } finally {
            temporary.delete()
        }
    }

    private fun openPinnedConnection(): HttpsURLConnection {
        val uri = URI(SileroVadModelCatalog.DOWNLOAD_URL)
        require(
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.host.equals("raw.githubusercontent.com", ignoreCase = true) &&
                uri.path.contains("/${SileroVadModelCatalog.REVISION}/"),
        ) {
            "Silero VAD downloads require HTTPS from the pinned GitHub raw asset."
        }
        return (uri.toURL().openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            useCaches = false
            setRequestProperty("User-Agent", "NEXUS-Skydive-Android")
            setRequestProperty("Accept-Encoding", "identity")
        }
    }

    private fun atomicReplace(source: File, destination: File) {
        try {
            java.nio.file.Files.move(
                source.toPath(),
                destination.toPath(),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            java.nio.file.Files.move(
                source.toPath(),
                destination.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(COPY_BUFFER_BYTES).use { input ->
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") {
        String.format(Locale.ROOT, "%02x", it.toInt() and 0xff)
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val COPY_BUFFER_BYTES = 16 * 1024
        private const val PROGRESS_UPDATE_BYTES = 128 * 1024
    }
}
