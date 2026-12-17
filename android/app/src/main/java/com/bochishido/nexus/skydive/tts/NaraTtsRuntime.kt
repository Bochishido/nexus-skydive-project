package com.bochishido.nexus.skydive.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.app.ActivityManager
import dev.amkyaw.nara.core.NaraEngine
import dev.amkyaw.nara.core.NaraRules
import com.bochishido.nexus.skydive.model.LocalInferenceResponseOutcome
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Offline Nara Mini v1 playback coordinator.
 *
 * The ONNX model synthesizes short phoneme-bounded chunks. Each finished chunk
 * is written to AudioTrack before the next is synthesized, avoiding one large
 * utterance PCM allocation. The model itself does not expose token-level
 * streaming. No microphone, network upload, or speech-service permission is
 * used by this class.
 */
class NaraTtsRuntime(
    private val context: Context,
    private val voiceStore: NaraTtsVoiceStore,
) : Closeable {
    private val nativeDispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { task ->
            Thread(task, "NEXUS-Nara-TTS").apply { isDaemon = true }
        }.asCoroutineDispatcher()

    private val operationMutex = Mutex()
    private val stopRequested = AtomicBoolean(false)

    @Volatile
    private var activeTrack: AudioTrack? = null

    private var phonemizer: dev.amkyaw.nara.core.Phonemizer? = null
    private var engine: NaraEngine? = null
    private val closeRequested = AtomicBoolean(false)

    val preparedVoiceId: String?
        get() = engine?.voiceId

    suspend fun prepare(voiceId: String) = withContext(nativeDispatcher) {
        operationMutex.withLock {
            check(!closeRequested.get()) { "Offline speech runtime is closed." }
            val directory = voiceStore.voiceDirectory(voiceId)
            check(voiceStore.verifyVoice(voiceId)) {
                "Download and verify the selected offline voice before preparing it."
            }
            validateCurrentMemory()

            if (engine?.voiceId == voiceId) return@withLock

            engine?.close()
            engine = null
            val activePhonemizer = phonemizer ?: NaraRules.load { assetName ->
                context.assets.open("nara/$assetName").use { it.readBytes() }
            }.also { phonemizer = it }

            engine = NaraEngine(
                voiceDir = directory,
                voiceId = voiceId,
                phonemizer = activePhonemizer,
                threads = DEFAULT_THREADS,
                gapMs = CHUNK_GAP_MS,
                normalizeNumbers = true,
                maxTokensPerChunk = MAX_TOKENS_PER_CHUNK,
            )
        }
    }

    /**
     * Speaks a bounded message locally. Call stop() from the UI to interrupt
     * playback immediately; synthesis then stops at its next chunk boundary.
     */
    suspend fun speak(
        text: String,
        voiceId: String,
        speed: Float = 1f,
    ) = withContext(nativeDispatcher) {
        require(text.isNotBlank()) { "There is no text to speak." }
        require(speed in MIN_SPEED..MAX_SPEED) { "Unsupported speech speed." }

        operationMutex.withLock {
            check(!closeRequested.get()) { "Offline speech runtime is closed." }
            stopRequested.set(false)
            if (engine?.voiceId != voiceId) {
                val directory = voiceStore.voiceDirectory(voiceId)
                check(voiceStore.verifyVoice(voiceId)) {
                    "Download and verify this offline voice before speaking."
                }
                validateCurrentMemory()
                engine?.close()
                engine = null
                val activePhonemizer = phonemizer ?: NaraRules.load { assetName ->
                    context.assets.open("nara/$assetName").use { it.readBytes() }
                }.also { phonemizer = it }
                engine = NaraEngine(
                    voiceDir = directory,
                    voiceId = voiceId,
                    phonemizer = activePhonemizer,
                    threads = DEFAULT_THREADS,
                    gapMs = CHUNK_GAP_MS,
                    normalizeNumbers = true,
                    maxTokensPerChunk = MAX_TOKENS_PER_CHUNK,
                )
            }

            val activeEngine = checkNotNull(engine)
            val track = createAudioTrack(activeEngine.sampleRate)
            activeTrack = track
            var writtenFrames = 0L

            try {
                check(!stopRequested.get()) { "Speech was stopped." }
                track.play()
                activeEngine.forEachAudioChunk(text, speed) { samples ->
                    if (stopRequested.get()) throw CancellationException("Speech interrupted by the user.")
                    writtenFrames += writePcmChunk(track, samples)
                    if (CHUNK_GAP_MS > 0 && !stopRequested.get()) {
                        writtenFrames += writeSilence(track, activeEngine.sampleRate, CHUNK_GAP_MS)
                    }
                }

                while (!stopRequested.get() && unsignedPlaybackHead(track) < writtenFrames) {
                    Thread.sleep(12)
                }
                if (stopRequested.get()) throw CancellationException("Speech interrupted by the user.")
            } finally {
                activeTrack = null
                releaseTrack(track)
                stopRequested.set(false)
            }
        }
    }

    /** Safe from the main thread. Releases buffered audio before returning. */
    fun stop() {
        stopRequested.set(true)
        val track = activeTrack ?: return
        runCatching {
            if (track.state == AudioTrack.STATE_INITIALIZED) {
                track.pause()
                track.flush()
                track.stop()
            }
        }
    }

    private fun validateCurrentMemory() {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: throw IllegalStateException("Android memory information is unavailable.")
        val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        val reason = NaraTtsMemoryPolicy.validate(memory.availMem, memory.lowMemory)
        check(reason == null) {
            when (reason) {
                NaraTtsMemoryPolicy.SYSTEM_LOW_MEMORY ->
                    "Android reports low memory. Close other apps before preparing offline speech."
                NaraTtsMemoryPolicy.INSUFFICIENT_HEADROOM ->
                    "At least 768 MiB of currently available RAM is required for offline speech."
                else -> "Available memory could not be measured."
            }
        }
    }

    private fun createAudioTrack(sampleRate: Int): AudioTrack {
        val minimum = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minimum > 0) { "Android AudioTrack rejected the 24 kHz mono PCM format." }

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minimum * 2, MIN_TRACK_BUFFER_BYTES))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        check(track.state == AudioTrack.STATE_INITIALIZED) {
            track.release()
            "Android could not initialize the offline speech playback track."
        }
        return track
    }

    private fun writePcmChunk(track: AudioTrack, samples: FloatArray): Long {
        val converted = ShortArray(samples.size) { index ->
            (samples[index].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
        }
        var offset = 0
        while (offset < converted.size && !stopRequested.get()) {
            val written = track.write(
                converted,
                offset,
                converted.size - offset,
                AudioTrack.WRITE_BLOCKING,
            )
            when {
                written > 0 -> offset += written
                stopRequested.get() -> break
                written == 0 -> Thread.yield()
                else -> throw IllegalStateException("AudioTrack failed with code $written.")
            }
        }
        if (stopRequested.get()) throw CancellationException("Speech interrupted by the user.")
        return offset.toLong()
    }

    private fun writeSilence(track: AudioTrack, sampleRate: Int, durationMs: Int): Long {
        val silence = ShortArray(sampleRate * durationMs / 1_000)
        var offset = 0
        while (offset < silence.size && !stopRequested.get()) {
            val written = track.write(
                silence,
                offset,
                silence.size - offset,
                AudioTrack.WRITE_BLOCKING,
            )
            when {
                written > 0 -> offset += written
                stopRequested.get() -> break
                written == 0 -> Thread.yield()
                else -> throw IllegalStateException("AudioTrack failed while writing silence ($written).")
            }
        }
        if (stopRequested.get()) throw CancellationException("Speech interrupted by the user.")
        return offset.toLong()
    }

    private fun unsignedPlaybackHead(track: AudioTrack): Long =
        Integer.toUnsignedLong(track.playbackHeadPosition)

    private fun releaseTrack(track: AudioTrack) {
        runCatching {
            if (track.state == AudioTrack.STATE_INITIALIZED) {
                track.pause()
                track.flush()
                track.stop()
            }
        }
        runCatching { track.release() }
    }

    override fun close() {
        if (!closeRequested.compareAndSet(false, true)) return
        stop()
        // Serialize native session disposal behind any in-flight synthesis.
        CoroutineScope(nativeDispatcher + SupervisorJob()).launch {
            operationMutex.withLock {
                val activeEngine = engine
                engine = null
                runCatching { activeEngine?.close() }
            }
            nativeDispatcher.close()
        }
    }

    companion object {
        const val DEFAULT_THREADS = 2
        const val MAX_TOKENS_PER_CHUNK = 48
        const val CHUNK_GAP_MS = 80
        const val MIN_TRACK_BUFFER_BYTES = 16 * 1024
        const val MIN_SPEED = 0.75f
        const val MAX_SPEED = 1.25f
    }
}


/** Keeps automatic speech opt-in and excludes empty, truncated or interrupted turns. */
object NaraTtsAutoSpeakPolicy {
    fun shouldSpeakReply(
        enabled: Boolean,
        voiceInstalled: Boolean,
        outcome: LocalInferenceResponseOutcome,
    ): Boolean = enabled && voiceInstalled && outcome == LocalInferenceResponseOutcome.COMPLETE
}
