package com.bochishido.nexus.skydive.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.Closeable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground Activity-bound CameraX video analysis.
 *
 * This is a real continuous ImageAnalysis stream, not repeated ImageCapture
 * calls. CameraX uses KEEP_ONLY_LATEST, analysis is throttled by the camera
 * sensor timestamp, every ImageProxy is closed in finally, copied YUV is
 * bounded, and the handoff retains at most one newest frame.
 *
 * This first slice does not start a foreground service or claim background
 * camera access. The owner must start it from a visible, permission-granted
 * UI state and close it on Stop, permission revocation or lifecycle teardown.
 */
class CameraXLiveAnalysisSession(
    context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val frameBuffer: LatestOnlyLiveVideoFrameBuffer,
    private val previewView: PreviewView? = null,
    private val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    private val minimumSampleIntervalNs: Long = LiveVideoFramePolicy.DEFAULT_SAMPLE_INTERVAL_NS,
    private val onReady: () -> Unit,
    private val onFrameAvailable: () -> Unit,
    private val onFailure: (String) -> Unit,
) : Closeable {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val analysisExecutor: ExecutorService =
        Executors.newSingleThreadExecutor { task ->
            Thread(task, "NEXUS-Live-Camera-Analysis").apply { isDaemon = true }
        }
    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)

    @Volatile private var provider: ProcessCameraProvider? = null
    @Volatile private var analysisUseCase: ImageAnalysis? = null
    @Volatile private var previewUseCase: Preview? = null
    @Volatile private var lastAcceptedTimestampNs: Long? = null
    @Volatile private var nextSequenceNumber = 0L

    private var sampledFrames = 0L
    private var intervalDrops = 0L
    private var malformedDrops = 0L
    private var oversizedDrops = 0L

    data class Stats(
        val sampledFrames: Long,
        val intervalDrops: Long,
        val malformedDrops: Long,
        val oversizedDrops: Long,
        val bufferedReplacements: Long,
        val pendingFrames: Int,
    )

    @Synchronized
    fun stats(): Stats = Stats(
        sampledFrames = sampledFrames,
        intervalDrops = intervalDrops,
        malformedDrops = malformedDrops,
        oversizedDrops = oversizedDrops,
        bufferedReplacements = frameBuffer.replacedFrames,
        pendingFrames = frameBuffer.depth,
    )

    fun start() {
        if (closed.get() || !started.compareAndSet(false, true)) return

        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            started.set(false)
            mainExecutor.execute {
                if (!closed.get()) onFailure("Camera permission is not granted. Live video remains stopped.")
            }
            return
        }

        if (lensFacing != CameraSelector.LENS_FACING_BACK &&
            lensFacing != CameraSelector.LENS_FACING_FRONT
        ) {
            started.set(false)
            mainExecutor.execute {
                if (!closed.get()) onFailure("Unsupported camera lens selection.")
            }
            return
        }

        val providerFuture = try {
            ProcessCameraProvider.getInstance(appContext)
        } catch (_: Exception) {
            mainExecutor.execute {
                if (!closed.get()) onFailure("CameraX could not access the camera provider.")
            }
            return
        }

        providerFuture.addListener({
            if (closed.get()) return@addListener

            var resolvedProvider: ProcessCameraProvider? = null
            var preview: Preview? = null
            var analysis: ImageAnalysis? = null
            try {
                val cameraProvider = providerFuture.get()
                resolvedProvider = cameraProvider

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            android.util.Size(
                                LiveVideoFramePolicy.TARGET_WIDTH,
                                LiveVideoFramePolicy.TARGET_HEIGHT,
                            ),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                        ),
                    )
                    .build()

                val configuredAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    // KEEP_ONLY_LATEST has its own single pending-image behavior;
                    // setImageQueueDepth only applies to BLOCK_PRODUCER.
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis = configuredAnalysis
                configuredAnalysis.setAnalyzer(analysisExecutor, ::analyze)

                val configuredPreview = previewView?.let { view ->
                    Preview.Builder()
                        .build()
                        .also { it.setSurfaceProvider(view.surfaceProvider) }
                }
                preview = configuredPreview

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()
                val useCases = mutableListOf<UseCase>()
                configuredPreview?.let { useCases.add(it) }
                useCases.add(configuredAnalysis)

                if (closed.get()) {
                    configuredAnalysis.clearAnalyzer()
                    analysisExecutor.shutdown()
                    return@addListener
                }

                cameraProvider.bindToLifecycle(lifecycleOwner, selector, *useCases.toTypedArray())

                if (closed.get()) {
                    cameraProvider.unbind(*useCases.toTypedArray())
                    configuredAnalysis.clearAnalyzer()
                    analysisExecutor.shutdown()
                    return@addListener
                }

                provider = cameraProvider
                previewUseCase = configuredPreview
                analysisUseCase = configuredAnalysis
                onReady()
            } catch (_: Exception) {
                runCatching { analysis?.clearAnalyzer() }
                val cleanupProvider = resolvedProvider
                if (cleanupProvider != null) {
                    val cleanupUseCases = listOfNotNull(preview, analysis).toTypedArray()
                    if (cleanupUseCases.isNotEmpty()) {
                        runCatching { cleanupProvider.unbind(*cleanupUseCases) }
                    }
                }
                analysisExecutor.shutdown()
                if (!closed.get()) {
                    mainExecutor.execute {
                        if (!closed.get()) onFailure("CameraX could not start live video analysis. Camera remains stopped.")
                    }
                }
            }
        }, mainExecutor)
    }

    private fun analyze(image: ImageProxy) {
        try {
            if (closed.get()) return
            if (image.format != ImageFormat.YUV_420_888 || image.planes.size != 3) {
                incrementMalformedDrops()
                return
            }

            val timestamp = image.imageInfo.timestamp
            val previous = lastAcceptedTimestampNs
            if (!LiveVideoFramePolicy.shouldSample(timestamp, previous, minimumSampleIntervalNs)) {
                incrementIntervalDrops()
                return
            }

            val planes = image.planes
            val byteCounts = planes.map { it.buffer.remaining().toLong() }
            if (!LiveVideoFramePolicy.isFrameWithinBounds(image.width, image.height, byteCounts)) {
                incrementOversizedDrops()
                return
            }

            var copiedY: LiveVideoPlane? = null
            var copiedU: LiveVideoPlane? = null
            var copiedV: LiveVideoPlane? = null
            val frame = try {
                copiedY = copyPlane(planes[0])
                copiedU = copyPlane(planes[1])
                copiedV = copyPlane(planes[2])
                LiveVideoFrame(
                sequenceNumber = nextSequenceNumber++,
                timestampNs = timestamp,
                width = image.width,
                height = image.height,
                rotationDegrees = image.imageInfo.rotationDegrees,
                cropLeft = image.cropRect.left,
                cropTop = image.cropRect.top,
                cropRight = image.cropRect.right,
                cropBottom = image.cropRect.bottom,
                    yPlane = checkNotNull(copiedY),
                    uPlane = checkNotNull(copiedU),
                    vPlane = checkNotNull(copiedV),
                )
            } catch (failure: Exception) {
                copiedY?.bytes?.fill(0)
                copiedU?.bytes?.fill(0)
                copiedV?.bytes?.fill(0)
                throw failure
            } catch (failure: OutOfMemoryError) {
                copiedY?.bytes?.fill(0)
                copiedU?.bytes?.fill(0)
                copiedV?.bytes?.fill(0)
                incrementOversizedDrops()
                return
            }

            // Ownership has moved into LiveVideoFrame; advance the sample clock only after a valid copy.
            lastAcceptedTimestampNs = timestamp
            synchronized(this) { sampledFrames += 1L }
            val offered = frameBuffer.offer(frame)
            if (offered != LatestOnlyLiveVideoFrameBuffer.OfferResult.REJECTED_CLOSED) {
                try {
                    onFrameAvailable()
                } catch (_: Exception) {
                    // A notification callback must not kill CameraX's analyzer thread.
                }
            }
        } catch (_: Exception) {
            incrementMalformedDrops()
        } finally {
            image.close()
        }
    }

    private fun copyPlane(plane: ImageProxy.PlaneProxy): LiveVideoPlane {
        val source = plane.buffer.duplicate()
        val bytes = ByteArray(source.remaining())
        source.get(bytes)
        return LiveVideoPlane(
            bytes = bytes,
            rowStride = plane.rowStride,
            pixelStride = plane.pixelStride,
            bufferOffset = source.position() - bytes.size,
        )
    }

    @Synchronized
    private fun incrementIntervalDrops() {
        intervalDrops += 1L
    }

    @Synchronized
    private fun incrementMalformedDrops() {
        malformedDrops += 1L
    }

    @Synchronized
    private fun incrementOversizedDrops() {
        oversizedDrops += 1L
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val activeProvider = provider
        val activeAnalysis = analysisUseCase
        val activePreview = previewUseCase
        provider = null
        analysisUseCase = null
        previewUseCase = null

        activeAnalysis?.clearAnalyzer()
        if (activeProvider != null) {
            val useCases = listOfNotNull(activePreview, activeAnalysis).toTypedArray()
            if (useCases.isNotEmpty()) runCatching { activeProvider.unbind(*useCases) }
        }
        analysisExecutor.shutdown()
        frameBuffer.close()
    }
}
