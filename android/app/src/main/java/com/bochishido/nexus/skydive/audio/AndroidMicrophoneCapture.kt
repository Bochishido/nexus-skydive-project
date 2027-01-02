package com.bochishido.nexus.skydive.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import android.os.SystemClock
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/**
 * Foreground-only microphone source. Frames remain in process memory and this
 * class has no storage, network, cloud or model dependency. Its owner must
 * cancel collection when the Activity leaves the foreground.
 */
class AndroidMicrophoneCapture(private val context: Context) {
    fun frames(): Flow<AudioPcmFrame> = flow {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("Android microphone permission is not granted.")
        }

        val minimumBytes = AudioRecord.getMinBufferSize(
            AudioCapturePolicy.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val recorderBytes = AudioCapturePolicy.recorderBufferSizeBytes(minimumBytes)
            ?: throw IOException("Android returned an unsupported AudioRecord buffer size.")

        val recorder = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(AudioCapturePolicy.SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(recorderBytes)
                .build()
        } catch (failure: SecurityException) {
            throw failure
        } catch (failure: Exception) {
            throw IOException("Could not initialize Android AudioRecord.", failure)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IOException("Android AudioRecord did not initialize.")
        }

        val samples = ShortArray(AudioCapturePolicy.SAMPLES_PER_FRAME)
        val audioTimestamp = AudioTimestamp()
        // Mapper state is scoped to this AudioRecord instance because Android
        // resets the stream frame counter at the beginning of a new session.
        val timestampMapper = AudioTimestampMapper(recorderBytes)
        var framesReadFromSession = 0L
        var previousFrameStartTimestampNs: Long? = null
        var started = false
        try {
            recorder.startRecording()
            started = true
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IOException("Android AudioRecord did not enter the recording state.")
            }

            var sequence = 0L
            while (currentCoroutineContext().isActive) {
                val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                when {
                    count > 0 -> {
                        // Validate the timestamp before creating a separate PCM byte array.
                        val readCompletedAtNs = SystemClock.elapsedRealtimeNanos()
                        val timestampStatus = recorder.getTimestamp(
                            audioTimestamp,
                            AudioTimestamp.TIMEBASE_BOOTTIME,
                        )
                        val (startedAtNs, timestampProvenance) = when (timestampStatus) {
                            AudioRecord.SUCCESS -> {
                                val mapped = timestampMapper.mapFrameStartTimestampNs(
                                    anchor = AudioTimestampAnchor(
                                        framePosition = audioTimestamp.framePosition,
                                        nanoTimeNs = audioTimestamp.nanoTime,
                                    ),
                                    firstFramePosition = framesReadFromSession,
                                    sampleCount = count,
                                    readCompletedAtElapsedRealtimeNs = readCompletedAtNs,
                                ) ?: throw IOException(
                                    "AudioRecord returned a stale, regressing, or inconsistent BOOTTIME timestamp.",
                                )
                                mapped to AudioTimestampProvenance.AUDIORECORD_BOOTTIME
                            }
                            AudioRecord.ERROR_INVALID_OPERATION -> {
                                val estimated = AudioCapturePolicy.frameStartTimestampNs(
                                    readCompletedAtNs,
                                    count,
                                ) ?: throw IOException(
                                    "AudioRecord returned an invalid read-completion timestamp estimate.",
                                )
                                estimated to AudioTimestampProvenance.READ_COMPLETION_ESTIMATE
                            }
                            else -> throw IOException(
                                "AudioRecord.getTimestamp() failed with code $timestampStatus.",
                            )
                        }
                        if (previousFrameStartTimestampNs?.let { startedAtNs < it } == true) {
                            throw IOException("Audio capture timestamp regressed between delivered frames.")
                        }
                        previousFrameStartTimestampNs = startedAtNs
                        framesReadFromSession = try {
                            Math.addExact(framesReadFromSession, count.toLong())
                        } catch (failure: ArithmeticException) {
                            throw IOException("AudioRecord session frame position overflowed.", failure)
                        }

                        val bytes = ByteBuffer.allocate(count * AudioCapturePolicy.BYTES_PER_SAMPLE)
                            .order(ByteOrder.LITTLE_ENDIAN)
                            .apply {
                                for (index in 0 until count) putShort(samples[index])
                            }
                            .array()
                        try {
                            emit(
                                AudioPcmFrame(
                                    sequenceNumber = sequence++,
                                    frameStartedAtElapsedRealtimeNs = startedAtNs,
                                    sampleRateHz = AudioCapturePolicy.SAMPLE_RATE_HZ,
                                    sampleCount = count,
                                    durationMs = count.toLong() * 1_000L / AudioCapturePolicy.SAMPLE_RATE_HZ,
                                    normalizedRms = normalizedRms(samples, count),
                                    pcm16le = bytes,
                                    timestampProvenance = timestampProvenance,
                                ),
                            )
                        } finally {
                            // The collector copies PCM into its bounded chunk buffer before emit returns.
                            // Wipe this per-frame transport array on success, error, or cancellation.
                            bytes.fill(0)
                        }
                    }
                    count == 0 -> Thread.yield()
                    count == AudioRecord.ERROR_DEAD_OBJECT ->
                        throw IOException("The Android microphone device was disconnected.")
                    count == AudioRecord.ERROR_INVALID_OPERATION ->
                        throw IOException("Android rejected an AudioRecord read operation.")
                    count == AudioRecord.ERROR_BAD_VALUE ->
                        throw IOException("Android rejected the AudioRecord read buffer.")
                    else -> throw IOException("AudioRecord failed with code $count.")
                }
            }
        } finally {
            samples.fill(0)
            if (started && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { recorder.stop() }
            }
            recorder.release()
        }
    }.flowOn(Dispatchers.IO)

    private fun normalizedRms(samples: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var squared = 0.0
        for (index in 0 until count) {
            val value = samples[index].toDouble()
            squared += value * value
        }
        return (sqrt(squared / count) / 32_768.0).toFloat().coerceIn(0f, 1f)
    }
}

/** Ephemeral PCM data. Do not persist or transmit without a separately reviewed consent design. */
data class AudioPcmFrame(
    val sequenceNumber: Long,
    val frameStartedAtElapsedRealtimeNs: Long,
    val sampleRateHz: Int,
    val sampleCount: Int,
    val durationMs: Long,
    val normalizedRms: Float,
    val pcm16le: ByteArray,
    /** Clock source used for frameStartedAtElapsedRealtimeNs. */
    val timestampProvenance: AudioTimestampProvenance =
        AudioTimestampProvenance.READ_COMPLETION_ESTIMATE,
)
