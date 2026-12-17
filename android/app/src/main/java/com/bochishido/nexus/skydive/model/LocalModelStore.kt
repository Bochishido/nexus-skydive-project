package com.bochishido.nexus.skydive.model

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties

/** Opens a user-selected content URI without requiring the store to depend on Android UI APIs. */
fun interface ModelInputProvider {
    fun open(sourceUri: String): InputStream?
}

data class StoredModel(
    val file: File,
    val sha256: String,
    val sizeBytes: Long,
    val displayName: String,
)

enum class ModelImportError {
    INVALID_SOURCE_URI,
    INVALID_FILE_NAME,
    INVALID_FILE_SIZE,
    INSUFFICIENT_STORAGE,
    SOURCE_UNAVAILABLE,
    SOURCE_READ_FAILED,
    SIZE_MISMATCH,
    STORAGE_WRITE_FAILED,
    CANCELLED,
}

data class ModelImportResult(
    val model: StoredModel? = null,
    val error: ModelImportError? = null,
) {
    val isSuccess: Boolean
        get() = model != null && error == null

    companion object {
        fun success(model: StoredModel) = ModelImportResult(model = model)
        fun failure(error: ModelImportError) = ModelImportResult(error = error)
    }
}

/**
 * Streams a user-selected LiteRT-LM model into app-private storage.
 *
 * Model bytes are never accumulated in memory. A completed content-addressed
 * model file is written before the small active.properties pointer is atomically
 * replaced. Therefore, an interrupted copy or failed pointer commit cannot
 * switch away from the previously active model.
 *
 * A successful import verifies a declared byte length when available, enforces
 * the actual streamed size bounds for unknown-length sources, and records SHA-256.
 * LiteRT-LM model parsing,
 * backend initialization and hardware compatibility are intentionally separate
 * checks performed by the runtime adapter after import.
 */
class LocalModelStore(
    private val modelDirectory: File,
    private val inputProvider: ModelInputProvider,
    private val usableBytesProvider: () -> Long,
) {
    private val activeMetadataFile: File
        get() = File(modelDirectory, ACTIVE_METADATA_FILE)

    @Synchronized
    fun importModel(
        sourceUri: String,
        displayName: String?,
        declaredSizeBytes: Long,
        onProgress: ((copiedBytes: Long, totalBytes: Long) -> Unit)? = null,
    ): ModelImportResult {
        if (sourceUri.isBlank()) {
            return ModelImportResult.failure(ModelImportError.INVALID_SOURCE_URI)
        }

        if (!modelDirectory.exists() && !modelDirectory.mkdirs()) {
            return ModelImportResult.failure(ModelImportError.STORAGE_WRITE_FAILED)
        }
        if (!modelDirectory.isDirectory) {
            return ModelImportResult.failure(ModelImportError.STORAGE_WRITE_FAILED)
        }

        // Imports are serialized per store instance. Remove only abandoned
        // temporary files; active content-addressed model files are preserved.
        cleanupAbandonedTemporaryFiles()

        val initialUsableBytes = try {
            usableBytesProvider()
        } catch (_: Exception) {
            return ModelImportResult.failure(ModelImportError.STORAGE_WRITE_FAILED)
        }

        when (
            LocalModelFilePolicy.validate(
                displayName = displayName,
                fileBytes = declaredSizeBytes,
                usableBytes = initialUsableBytes,
            )
        ) {
            LocalModelFilePolicy.INVALID_FILE_NAME ->
                return ModelImportResult.failure(ModelImportError.INVALID_FILE_NAME)
            LocalModelFilePolicy.INVALID_FILE_SIZE ->
                return ModelImportResult.failure(ModelImportError.INVALID_FILE_SIZE)
            LocalModelFilePolicy.INSUFFICIENT_STORAGE ->
                return ModelImportResult.failure(ModelImportError.INSUFFICIENT_STORAGE)
            null -> Unit
        }

        val hasDeclaredSize = declaredSizeBytes != LocalModelFilePolicy.UNKNOWN_SIZE_BYTES
        var lastStorageCheckBytes = 0L
        val safeDisplayName = displayName!!.trim()
        val previousActiveModel = currentModel()
        var temporaryModelFile: File? = null
        var temporaryMetadataFile: File? = null
        var committedModelFile: File? = null

        try {
            val source = try {
                inputProvider.open(sourceUri)
            } catch (_: IOException) {
                return ModelImportResult.failure(ModelImportError.SOURCE_READ_FAILED)
            } catch (_: SecurityException) {
                return ModelImportResult.failure(ModelImportError.SOURCE_UNAVAILABLE)
            } ?: return ModelImportResult.failure(ModelImportError.SOURCE_UNAVAILABLE)

            temporaryModelFile = File.createTempFile(
                MODEL_TEMP_PREFIX,
                MODEL_TEMP_SUFFIX,
                modelDirectory,
            )

            val digest = MessageDigest.getInstance(SHA_256)
            var copiedBytes = 0L

            try {
                source.use { input ->
                    FileOutputStream(temporaryModelFile).use { output ->
                        val buffer = ByteArray(COPY_BUFFER_BYTES)
                        while (true) {
                            if (Thread.currentThread().isInterrupted) {
                                throw ImportFailure(ModelImportError.CANCELLED)
                            }
                            val read = try {
                                input.read(buffer)
                            } catch (_: IOException) {
                                throw ImportFailure(
                                    if (Thread.currentThread().isInterrupted) {
                                        ModelImportError.CANCELLED
                                    } else {
                                        ModelImportError.SOURCE_READ_FAILED
                                    },
                                )
                            }

                            if (Thread.currentThread().isInterrupted) {
                                throw ImportFailure(ModelImportError.CANCELLED)
                            }
                            if (read < 0) break
                            if (read == 0) continue

                            val bytesRead = read.toLong()
                            if (hasDeclaredSize && copiedBytes > declaredSizeBytes - bytesRead) {
                                throw ImportFailure(ModelImportError.SIZE_MISMATCH)
                            }
                            if (copiedBytes > LocalModelFilePolicy.MAX_MODEL_BYTES - bytesRead) {
                                throw ImportFailure(ModelImportError.INVALID_FILE_SIZE)
                            }

                            // Recheck on a bounded byte interval rather than once per
                            // copy buffer. The initial preflight already established the
                            // declared-size reserve; periodic checks catch storage changes
                            // while avoiding thousands of StorageManager calls on large files.
                            if (
                                ModelImportStoragePolicy.shouldRecheckStorage(
                                    copiedBytes = copiedBytes,
                                    lastCheckedBytes = lastStorageCheckBytes,
                                    hasDeclaredSize = hasDeclaredSize,
                                )
                            ) {
                                // For known lengths, reserve the remaining declared file
                                // bytes plus headroom. For unknown lengths, reserve this
                                // chunk plus headroom and fail cleanly if the source grows.
                                val bytesNeededBeforeNextWrite =
                                    if (hasDeclaredSize) declaredSizeBytes - copiedBytes else bytesRead
                                val availableNow = try {
                                    usableBytesProvider()
                                } catch (_: Exception) {
                                    throw ImportFailure(ModelImportError.STORAGE_WRITE_FAILED)
                                }
                                val requiredNow =
                                    bytesNeededBeforeNextWrite + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES
                                if (availableNow < requiredNow) {
                                    throw ImportFailure(ModelImportError.INSUFFICIENT_STORAGE)
                                }
                                lastStorageCheckBytes = copiedBytes
                            }

                            try {
                                output.write(buffer, 0, read)
                            } catch (_: IOException) {
                                throw ImportFailure(ModelImportError.STORAGE_WRITE_FAILED)
                            }

                            digest.update(buffer, 0, read)
                            copiedBytes += bytesRead
                            try {
                                onProgress?.invoke(
                                    copiedBytes,
                                    if (hasDeclaredSize) declaredSizeBytes else LocalModelFilePolicy.UNKNOWN_SIZE_BYTES,
                                )
                            } catch (_: RuntimeException) {
                                // Observers cannot invalidate an otherwise safe copy.
                            }
                        }

                        try {
                            output.fd.sync()
                        } catch (_: IOException) {
                            throw ImportFailure(ModelImportError.STORAGE_WRITE_FAILED)
                        }
                    }
                }
            } catch (failure: ImportFailure) {
                return ModelImportResult.failure(failure.error)
            } catch (_: IOException) {
                return ModelImportResult.failure(ModelImportError.SOURCE_READ_FAILED)
            }

            if (hasDeclaredSize && copiedBytes != declaredSizeBytes) {
                return ModelImportResult.failure(ModelImportError.SIZE_MISMATCH)
            }
            if (copiedBytes < LocalModelFilePolicy.MIN_MODEL_BYTES ||
                copiedBytes > LocalModelFilePolicy.MAX_MODEL_BYTES
            ) {
                return ModelImportResult.failure(ModelImportError.INVALID_FILE_SIZE)
            }

            val sha256 = digest.digest().toHex()
            val finalModelFile = File(modelDirectory, "$sha256$MODEL_FILE_SUFFIX")

            try {
                atomicMove(
                    source = temporaryModelFile,
                    destination = finalModelFile,
                    replaceExisting = true,
                )
            } catch (_: Exception) {
                return ModelImportResult.failure(ModelImportError.STORAGE_WRITE_FAILED)
            }
            temporaryModelFile = null
            committedModelFile = finalModelFile

            val metadata = Properties().apply {
                setProperty(METADATA_FORMAT_KEY, METADATA_FORMAT_VERSION)
                setProperty(METADATA_SHA256_KEY, sha256)
                setProperty(METADATA_SIZE_KEY, copiedBytes.toString())
                setProperty(METADATA_DISPLAY_NAME_KEY, safeDisplayName)
            }

            temporaryMetadataFile = File.createTempFile(
                METADATA_TEMP_PREFIX,
                MODEL_TEMP_SUFFIX,
                modelDirectory,
            )
            try {
                FileOutputStream(temporaryMetadataFile).use { output ->
                    metadata.store(output, "NEXUS Skydive active local model")
                    output.fd.sync()
                }
                atomicMove(
                    source = temporaryMetadataFile,
                    destination = activeMetadataFile,
                    replaceExisting = true,
                )
            } catch (_: Exception) {
                return ModelImportResult.failure(ModelImportError.STORAGE_WRITE_FAILED)
            }
            temporaryMetadataFile = null

            return ModelImportResult.success(
                StoredModel(
                    file = finalModelFile,
                    sha256 = sha256,
                    sizeBytes = copiedBytes,
                    displayName = safeDisplayName,
                ),
            )
        } catch (_: IOException) {
            return ModelImportResult.failure(ModelImportError.STORAGE_WRITE_FAILED)
        } catch (_: Exception) {
            return ModelImportResult.failure(ModelImportError.STORAGE_WRITE_FAILED)
        } finally {
            temporaryModelFile?.delete()
            temporaryMetadataFile?.delete()
            committedModelFile?.let { newFile ->
                val priorFile = previousActiveModel?.file
                if (newFile.exists() && priorFile?.absoluteFile != newFile.absoluteFile &&
                    !activeMetadataPointsTo(newFile)
                ) {
                    newFile.delete()
                }
            }
        }
    }

    /**
     * Returns metadata only when the active pointer is structurally valid and
     * its app-private model file exists with the declared byte length.
     * Full model parser compatibility is checked by LiteRT-LM at initialization.
     */
    @Synchronized
    fun currentModel(): StoredModel? {
        if (!activeMetadataFile.isFile) return null

        val properties = Properties()
        try {
            FileInputStream(activeMetadataFile).use(properties::load)
        } catch (_: IOException) {
            return null
        }

        if (properties.getProperty(METADATA_FORMAT_KEY) != METADATA_FORMAT_VERSION) return null

        val sha256 = properties.getProperty(METADATA_SHA256_KEY).orEmpty()
        if (!SHA_256_PATTERN.matches(sha256)) return null

        val sizeBytes = properties.getProperty(METADATA_SIZE_KEY)?.toLongOrNull() ?: return null
        if (sizeBytes < LocalModelFilePolicy.MIN_MODEL_BYTES ||
            sizeBytes > LocalModelFilePolicy.MAX_MODEL_BYTES
        ) {
            return null
        }

        val displayName = properties.getProperty(METADATA_DISPLAY_NAME_KEY).orEmpty()
        if (LocalModelFilePolicy.validate(displayName, sizeBytes, Long.MAX_VALUE) != null) {
            return null
        }

        val modelFile = File(modelDirectory, "$sha256$MODEL_FILE_SUFFIX")
        if (!modelFile.isFile || modelFile.length() != sizeBytes) return null

        return StoredModel(
            file = modelFile,
            sha256 = sha256,
            sizeBytes = sizeBytes,
            displayName = displayName,
        )
    }

    /**
     * Re-hashes the active model from disk immediately before it is passed to
     * the inference engine. File name and stored metadata alone are not proof
     * that a model has not been modified after import.
     */
    @Synchronized
    fun verifyModelIntegrity(): Boolean {
        val model = currentModel() ?: return false
        if (!model.file.isFile || model.file.length() != model.sizeBytes) return false

        return try {
            val digest = MessageDigest.getInstance(SHA_256)
            var totalBytes = 0L
            FileInputStream(model.file).use { input ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    totalBytes += read.toLong()
                    if (totalBytes > model.sizeBytes) return false
                    digest.update(buffer, 0, read)
                }
            }
            totalBytes == model.sizeBytes && digest.digest().toHex() == model.sha256
        } catch (_: Exception) {
            false
        }
    }

    private fun cleanupAbandonedTemporaryFiles() {
        val files = modelDirectory.listFiles() ?: return
        files.forEach { file ->
            val isTemporary = file.name.startsWith(MODEL_TEMP_PREFIX) ||
                file.name.startsWith(METADATA_TEMP_PREFIX)
            if (file.isFile && isTemporary && file.name.endsWith(MODEL_TEMP_SUFFIX)) {
                file.delete()
            }
        }
    }

    private fun activeMetadataPointsTo(file: File): Boolean =
        currentModel()?.file?.absoluteFile == file.absoluteFile

    private fun atomicMove(source: File, destination: File, replaceExisting: Boolean) {
        val options = if (replaceExisting) {
            arrayOf(
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } else {
            arrayOf(StandardCopyOption.ATOMIC_MOVE)
        }
        try {
            Files.move(source.toPath(), destination.toPath(), *options)
        } catch (unsupported: AtomicMoveNotSupportedException) {
            // Do not silently degrade the active-pointer commit to a non-atomic write.
            throw IOException("ATOMIC_MOVE_UNSUPPORTED", unsupported)
        }
    }

    private class ImportFailure(val error: ModelImportError) : IOException(error.name)

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    companion object {
        private const val ACTIVE_METADATA_FILE = "active.properties"
        private const val MODEL_FILE_SUFFIX = ".litertlm"
        private const val MODEL_TEMP_PREFIX = ".nexus-model-"
        private const val METADATA_TEMP_PREFIX = ".nexus-active-"
        private const val MODEL_TEMP_SUFFIX = ".part"
        private const val COPY_BUFFER_BYTES = 512 * 1024
        private const val SHA_256 = "SHA-256"
        private val SHA_256_PATTERN = Regex("[a-f0-9]{64}")

        private const val METADATA_FORMAT_KEY = "formatVersion"
        private const val METADATA_FORMAT_VERSION = "1"
        private const val METADATA_SHA256_KEY = "sha256"
        private const val METADATA_SIZE_KEY = "sizeBytes"
        private const val METADATA_DISPLAY_NAME_KEY = "displayName"
    }
}
