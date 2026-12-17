package com.bochishido.nexus.skydive.asr

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class NaraSarDownloadProgress(
    val asset: String,
    val downloadedBytes: Long,
    val assetBytes: Long?,
    val completedBytes: Long,
    val totalBytes: Long,
)

/**
 * App-private, immutable-revision Nara SAR asset installation.
 *
 * Only the INT8 acoustic graph, matching character/decoder metadata and
 * portable bilingual language model are downloaded. Model files are never
 * bundled in the APK. Partial files cannot be treated as installed.
 */
class NaraSarModelStore(
    val directory: File,
    private val usableBytesProvider: () -> Long = { directory.usableSpace },
) {
    fun isInstalled(): Boolean {
        if (!directory.isDirectory) return false
        val marker = File(directory, READY_MARKER)
        if (!marker.isFile || marker.readText(Charsets.UTF_8).trim() != NaraSarModelCatalog.REVISION) {
            return false
        }
        return NaraSarModelCatalog.assets.all { asset ->
            val file = File(directory, asset.fileName)
            file.isFile && file.length() in 1..asset.maximumBytes
        }
    }

    /** Full content verification immediately before opening the native runtime. */
    fun verifyInstalled(): Boolean {
        if (!isInstalled()) return false
        return NaraSarModelCatalog.assets.all { asset ->
            val file = File(directory, asset.fileName)
            file.length() <= asset.maximumBytes && sha256(file) == asset.sha256
        }
    }

    /**
     * Downloads the exact pinned INT8 release. The caller must invoke this only
     * after the user presses the explicit model-download action.
     */
    suspend fun ensureDownloaded(
        onProgress: (NaraSarDownloadProgress) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        if (verifyInstalled()) return@withContext directory
        // A ready marker is valid only while every immutable asset hash matches.
        // Revoke it before repair attempts so low storage, cancellation, or a
        // failed replacement cannot leave a partial model advertised as ready.
        val readyMarker = File(directory, READY_MARKER)
        if (readyMarker.exists() && !readyMarker.delete()) {
            throw IOException("Unable to revoke the stale Nara SAR installation marker.")
        }
        val required = NaraSarModelCatalog.requiredStorageBytes
        val available = usableBytesProvider().coerceAtLeast(0L)
        if (available < required) {
            throw IOException(
                "Nara SAR needs about ${NaraSarModelCatalog.displayRequiredStorage()} of free storage, " +
                    "including a safety reserve. Available: ${formatBytes(available)}.",
            )
        }
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Could not create private Nara SAR storage.")
        }

        var completed = 0L
        for (asset in NaraSarModelCatalog.assets) {
            coroutineContext.ensureActive()
            val target = File(directory, asset.fileName)
            if (target.isFile && target.length() in 1..asset.maximumBytes &&
                sha256(target) == asset.sha256
            ) {
                completed += target.length()
                continue
            }
            target.delete()
            val downloaded = downloadAsset(asset, target, completed, onProgress)
            completed += downloaded
        }

        // Re-hash the full set before publishing the ready marker.
        if (!verifyFilesWithoutMarker()) {
            File(directory, READY_MARKER).delete()
            throw IOException("Nara SAR asset verification failed. The model was not activated.")
        }
        val markerTemp = File(directory, "$READY_MARKER.part")
        try {
            FileOutputStream(markerTemp).use { output ->
                output.write(NaraSarModelCatalog.REVISION.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            atomicReplace(markerTemp, File(directory, READY_MARKER))
        } finally {
            markerTemp.delete()
        }
        directory
    }

    private suspend fun downloadAsset(
        asset: NaraSarModelCatalog.Asset,
        target: File,
        completedBefore: Long,
        onProgress: (NaraSarDownloadProgress) -> Unit,
    ): Long {
        val temporary = File(directory, "${asset.fileName}.part")
        temporary.delete()
        try {
            val connection = openHttpsRedirects(asset.url)
            try {
                val response = connection.responseCode
                if (response !in 200..299) throw IOException("HTTP $response downloading ${asset.fileName}.")
                val declaredLength = connection.contentLengthLong.takeIf { it > 0L }
                if (declaredLength != null && declaredLength > asset.maximumBytes) {
                    throw IOException("Nara SAR asset exceeds its size cap: ${asset.fileName}.")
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
                            if (copied > asset.maximumBytes) {
                                throw IOException("Nara SAR asset exceeded its size cap: ${asset.fileName}.")
                            }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            if (copied - lastProgress >= PROGRESS_UPDATE_BYTES) {
                                lastProgress = copied
                                onProgress(
                                    NaraSarDownloadProgress(
                                        asset = asset.fileName,
                                        downloadedBytes = copied,
                                        assetBytes = declaredLength,
                                        completedBytes = completedBefore + copied,
                                        totalBytes = NaraSarModelCatalog.maximumDownloadBytes,
                                    ),
                                )
                            }
                        }
                        output.flush()
                        output.fd.sync()
                    }
                }
                if (declaredLength != null && copied != declaredLength) {
                    throw IOException("Incomplete Nara SAR asset: ${asset.fileName}.")
                }
                val actual = digest.digest().toHex()
                if (actual != asset.sha256) {
                    throw IOException("SHA-256 mismatch for ${asset.fileName}; the file was discarded.")
                }
                atomicReplace(temporary, target)
                onProgress(
                    NaraSarDownloadProgress(
                        asset = asset.fileName,
                        downloadedBytes = copied,
                        assetBytes = declaredLength ?: copied,
                        completedBytes = completedBefore + copied,
                        totalBytes = NaraSarModelCatalog.maximumDownloadBytes,
                    ),
                )
                return copied
            } finally {
                connection.disconnect()
            }
        } catch (failure: Exception) {
            temporary.delete()
            throw failure
        } finally {
            temporary.delete()
        }
    }

    private fun verifyFilesWithoutMarker(): Boolean =
        NaraSarModelCatalog.assets.all { asset ->
            val file = File(directory, asset.fileName)
            file.isFile && file.length() in 1..asset.maximumBytes && sha256(file) == asset.sha256
        }

    private fun openHttpsRedirects(startUrl: String): HttpURLConnection {
        var current = URI(startUrl)
        repeat(MAX_REDIRECTS + 1) { attempt ->
            requireAllowedUri(current)
            val connection = (current.toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "NEXUS-Skydive-Android")
                setRequestProperty("Accept-Encoding", "identity")
            }
            val response = try {
                connection.responseCode
            } catch (failure: Exception) {
                connection.disconnect()
                throw IOException("Could not reach the Nara SAR model host.", failure)
            }
            if (response in 200..299) return connection
            if (response in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || attempt == MAX_REDIRECTS) {
                    throw IOException("Invalid or excessive redirect while downloading Nara SAR.")
                }
                current = current.resolve(location)
                requireAllowedUri(current)
            } else {
                connection.disconnect()
                throw IOException("Nara SAR download server returned HTTP $response.")
            }
        }
        throw IOException("Too many redirects downloading Nara SAR.")
    }

    private fun requireAllowedUri(uri: URI) {
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val allowed = host == "huggingface.co" ||
            host.endsWith(".huggingface.co") ||
            host.endsWith(".hf.co")
        require(uri.scheme.equals("https", ignoreCase = true) && allowed) {
            "Nara SAR downloads require HTTPS from the Hugging Face asset hosts."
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

    private fun ByteArray.toHex(): String = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun formatBytes(bytes: Long): String =
        String.format(Locale.US, "%.2f GB", bytes.toDouble() / 1_000_000_000.0)

    companion object {
        private const val READY_MARKER = ".nara-sar-ready"
        private const val COPY_BUFFER_BYTES = 512 * 1024
        private const val PROGRESS_UPDATE_BYTES = 4L * 1024L * 1024L
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 45_000
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

object NaraSarModelCatalog {
    const val REVISION = "d3c838894d9be4f4e8195a7abccaf00ebeb407ef"
    private const val BASE_URL = "https://huggingface.co/YeeNyunn/nara-sar/resolve/$REVISION"

    data class Asset(
        val fileName: String,
        val remotePath: String,
        val maximumBytes: Long,
        val sha256: String,
    ) {
        val url: String get() = "$BASE_URL/$remotePath"
    }

    val assets = listOf(
        Asset(
            fileName = "acoustic.onnx",
            remotePath = "onnx/acoustic.onnx",
            maximumBytes = 480_000_000L,
            sha256 = "f16c6e4bc3274699004bef99af18bb4be08add6ec7d8b0a036fa48210cdab058",
        ),
        Asset(
            fileName = "language.lm",
            remotePath = "language.lm",
            maximumBytes = 120_000_000L,
            sha256 = "a3d35159009285b32973acbfea40ebc1dd03df71032b83119217f255d4ce3558",
        ),
        Asset(
            fileName = "sar.json",
            remotePath = "sar.json",
            maximumBytes = 2_000_000L,
            sha256 = "2ccd3f72f3db378ec2a2749d99ed8e28e532a356d8ed0ab634c2962f75852571",
        ),
    )

    val maximumDownloadBytes: Long get() = assets.sumOf { it.maximumBytes }
    const val STORAGE_SAFETY_RESERVE_BYTES = 384L * 1024L * 1024L
    val requiredStorageBytes: Long get() = maximumDownloadBytes + STORAGE_SAFETY_RESERVE_BYTES

    fun displayRequiredStorage(): String =
        String.format(Locale.US, "%.2f GB", requiredStorageBytes.toDouble() / 1_000_000_000.0)
}
