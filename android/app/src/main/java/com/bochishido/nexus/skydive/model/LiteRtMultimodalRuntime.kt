package com.bochishido.nexus.skydive.model

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Owns one local LiteRT-LM engine and one conversation.
 *
 * Initialization, inference and shutdown share one mutex. This prevents a
 * model replacement, activity teardown or reinitialization from closing an
 * Engine/Conversation while a streamed request is still using it.
 *
 * The caller must run [initialize] off the main thread. No network client or
 * cloud fallback exists in this class. CPU is the conservative default;
 * backend changes require device benchmarks.
 */
class LiteRtMultimodalRuntime(
    private val modelFile: File,
    private val cacheDirectory: File,
) {
    private val requestMutex = Mutex()
    @Volatile private var engine: Engine? = null
    @Volatile private var conversation: Conversation? = null

    val isReady: Boolean
        get() = engine != null && conversation != null

    suspend fun initialize() = withContext(Dispatchers.IO) {
        requestMutex.withLock {
            check(modelFile.isFile) { "Local model file is missing." }
            check(modelFile.extension.equals("litertlm", ignoreCase = true)) {
                "Selected file is not a LiteRT-LM model."
            }
            check(cacheDirectory.exists() || cacheDirectory.mkdirs()) {
                "Unable to create the private model cache directory."
            }

            closeResources()
            val candidate = Engine(
                EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU(),
                    visionBackend = Backend.CPU(),
                    audioBackend = Backend.CPU(),
                    cacheDir = cacheDirectory.absolutePath,
                ),
            )
            try {
                candidate.initialize()
                val nextConversation = candidate.createConversation()
                engine = candidate
                conversation = nextConversation
            } catch (failure: Throwable) {
                candidate.close()
                throw failure
            }
        }
    }

    /**
     * Streams a text-only diagnostic request through the same local
     * Engine/Conversation used by multimodal requests.
     */
    fun streamText(prompt: String): Flow<Message> =
        streamRequest(prompt, imageFile = null, audioFile = null, requireMediaInput = false)

    /**
     * Streams a request containing at least one local image or audio input.
     * The prompt is always included as task context.
     */
    fun streamMultimodal(
        prompt: String,
        imageFile: File? = null,
        audioFile: File? = null,
    ): Flow<Message> = streamRequest(
        prompt = prompt,
        imageFile = imageFile,
        audioFile = audioFile,
        requireMediaInput = true,
    )

    private fun streamRequest(
        prompt: String,
        imageFile: File?,
        audioFile: File?,
        requireMediaInput: Boolean,
    ): Flow<Message> = flow {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
        if (requireMediaInput) {
            require(imageFile != null || audioFile != null) {
                "At least one image or audio input is required."
            }
        }
        imageFile?.let { require(it.isFile) { "Image input is unavailable." } }
        audioFile?.let { require(it.isFile) { "Audio input is unavailable." } }

        requestMutex.withLock {
            val activeConversation = checkNotNull(conversation) {
                "Local multimodal model is not initialized."
            }
            val parts = buildList<Content> {
                imageFile?.let { add(Content.ImageFile(it.absolutePath)) }
                audioFile?.let { add(Content.AudioFile(it.absolutePath)) }
                add(Content.Text(prompt))
            }
            activeConversation.sendMessageAsync(Contents.of(*parts.toTypedArray())).collect { message ->
                emit(message)
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Waits for any in-flight streamed request to finish or be cancelled
     * before releasing native resources. Call from a coroutine, never the UI
     * thread.
     */
    suspend fun close() = withContext(Dispatchers.IO) {
        requestMutex.withLock {
            closeResources()
        }
    }

    @Synchronized
    private fun closeResources() {
        val activeConversation = conversation
        conversation = null
        val activeEngine = engine
        engine = null
        try {
            activeConversation?.close()
        } finally {
            activeEngine?.close()
        }
    }
}
