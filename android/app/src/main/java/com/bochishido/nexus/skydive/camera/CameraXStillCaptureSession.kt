package com.bochishido.nexus.skydive.camera

import android.content.Context
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns one foreground Activity-bound CameraX preview and one still-image use case.
 * Runtime permission and explicit start/stop remain the Activity's responsibility.
 * It never records video, writes to shared storage, or uploads an image.
 */
class CameraXStillCaptureSession(
    context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView,
    private val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    private val onReady: () -> Unit,
    private val onFailure: (String) -> Unit,
) : AutoCloseable {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val closed = AtomicBoolean(false)

    @Volatile private var provider: ProcessCameraProvider? = null
    @Volatile private var previewUseCase: Preview? = null
    @Volatile private var imageCaptureUseCase: ImageCapture? = null

    fun start() {
        if (closed.get()) return
        val providerFuture = try {
            ProcessCameraProvider.getInstance(appContext)
        } catch (_: Exception) {
            onFailure("CameraX could not access the Android camera provider.")
            return
        }

        providerFuture.addListener({
            if (closed.get()) return@addListener
            var cleanupProvider: ProcessCameraProvider? = null
            var cleanupPreview: Preview? = null
            var cleanupCapture: ImageCapture? = null
            try {
                val resolvedProvider = providerFuture.get()
                cleanupProvider = resolvedProvider

                val preview = Preview.Builder()
                    .build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                cleanupPreview = preview

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setJpegQuality(JPEG_QUALITY)
                    .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                    .build()
                cleanupCapture = capture

                require(lensFacing == CameraSelector.LENS_FACING_BACK ||
                    lensFacing == CameraSelector.LENS_FACING_FRONT
                ) { "UNSUPPORTED_CAMERA_FACING" }
                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()
                resolvedProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    capture,
                )

                if (closed.get()) {
                    resolvedProvider.unbind(preview, capture)
                    return@addListener
                }

                provider = resolvedProvider
                previewUseCase = preview
                imageCaptureUseCase = capture
                onReady()
            } catch (_: Exception) {
                val activeProvider = cleanupProvider
                val activePreview = cleanupPreview
                val activeCapture = cleanupCapture
                if (activeProvider != null && activePreview != null && activeCapture != null) {
                    runCatching { activeProvider.unbind(activePreview, activeCapture) }
                }
                if (!closed.get()) {
                    val facing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) "front" else "back"
                    onFailure("The $facing camera could not be opened. Check camera availability and permission.")
                }
            }
        }, mainExecutor)
    }

    /** Capture exactly one JPEG to a caller-supplied app-private cache file. */
    fun captureStill(
        targetFile: File,
        onSaved: (File) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (closed.get()) {
            onError("Camera preview is stopped.")
            return
        }
        if (targetFile.parentFile?.isDirectory != true) {
            onError("The temporary camera image directory is unavailable.")
            return
        }
        val capture = imageCaptureUseCase
        if (capture == null) {
            onError("Camera is not ready for a still capture.")
            return
        }

        try {
            capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
            val output = ImageCapture.OutputFileOptions.Builder(targetFile).build()
            capture.takePicture(output, mainExecutor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (closed.get()) {
                        targetFile.delete()
                        onError("Camera preview stopped before the image was accepted.")
                    } else {
                        onSaved(targetFile)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    targetFile.delete()
                    onError("Camera image capture failed (${exception.imageCaptureError}).")
                }
            })
        } catch (_: Exception) {
            targetFile.delete()
            onError("Camera could not start the still-image capture.")
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val activeProvider = provider
        val activePreview = previewUseCase
        val activeCapture = imageCaptureUseCase
        provider = null
        previewUseCase = null
        imageCaptureUseCase = null
        if (activeProvider != null && activePreview != null && activeCapture != null) {
            runCatching { activeProvider.unbind(activePreview, activeCapture) }
        }
    }

    companion object {
        private const val JPEG_QUALITY = 82
    }
}
