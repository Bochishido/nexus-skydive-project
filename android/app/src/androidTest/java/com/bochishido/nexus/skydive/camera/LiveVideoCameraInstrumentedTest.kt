package com.bochishido.nexus.skydive.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bochishido.nexus.skydive.MainActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiveVideoCameraInstrumentedTest {
    @Test
    fun visibleCameraSessionProducesOneBoundedFrameAndWipesItOnStop() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val packageName = context.packageName
        val hadCameraPermission =
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        if (!hadCameraPermission) {
            executeShell(instrumentation, "pm grant $packageName ${Manifest.permission.CAMERA}")
        }
        check(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            "Android 15 emulator did not grant the test-only camera permission."
        }

        val frameBuffer = LatestOnlyLiveVideoFrameBuffer()
        val ready = CountDownLatch(1)
        val frameAvailable = CountDownLatch(1)
        val failure = AtomicReference<String?>(null)
        var activity: MainActivity? = null
        var session: CameraXLiveAnalysisSession? = null
        var ownedFrame: LiveVideoFrame? = null

        try {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            activity = instrumentation.startActivitySync(launchIntent) as MainActivity

            val liveSession = CameraXLiveAnalysisSession(
                context = activity!!,
                lifecycleOwner = activity!!,
                frameBuffer = frameBuffer,
                previewView = null,
                onReady = { ready.countDown() },
                onFrameAvailable = { frameAvailable.countDown() },
                onFailure = { message ->
                    failure.set(message)
                    ready.countDown()
                    frameAvailable.countDown()
                },
            )
            session = liveSession
            instrumentation.runOnMainSync { liveSession.start() }

            check(ready.await(20, TimeUnit.SECONDS)) {
                "CameraX did not become ready within the emulator test bound. ${failure.get().orEmpty()}"
            }
            failure.get()?.let { error("CameraX startup failed: $it") }

            check(frameAvailable.await(25, TimeUnit.SECONDS)) {
                "CameraX ImageAnalysis did not deliver a frame within the emulator test bound. ${failure.get().orEmpty()}"
            }

            val stats = liveSession.stats()
            check(stats.sampledFrames >= 1L) { "No sampled CameraX frames were recorded." }
            check(stats.pendingFrames in 0..1) { "Live-video pending frame depth exceeded its one-frame bound." }

            val frame = frameBuffer.takeLatest()
                ?: error("The frame callback fired but no owned frame was available.")
            ownedFrame = frame

            check(!frame.isClosed)
            check(frame.sequenceNumber >= 0L)
            check(frame.timestampNs >= 0L)
            check(frame.rotationDegrees in setOf(0, 90, 180, 270))
            check(frame.width in 1..LiveVideoFramePolicy.MAX_DIMENSION)
            check(frame.height in 1..LiveVideoFramePolicy.MAX_DIMENSION)
            check(frame.cropLeft >= 0 && frame.cropTop >= 0)
            check(frame.cropRight > frame.cropLeft && frame.cropRight <= frame.width)
            check(frame.cropBottom > frame.cropTop && frame.cropBottom <= frame.height)
            check(frame.yPlane.rowStride > 0 && frame.yPlane.pixelStride > 0)
            check(frame.uPlane.rowStride > 0 && frame.uPlane.pixelStride > 0)
            check(frame.vPlane.rowStride > 0 && frame.vPlane.pixelStride > 0)
            check(frame.estimatedByteCount in 1L..LiveVideoFramePolicy.MAX_FRAME_BYTES)

            val jpegBytes = Yuv420888JpegEncoder().encode(frame)
            check(jpegBytes.isNotEmpty() && jpegBytes.size <= Yuv420888JpegEncoder.MAX_OUTPUT_BYTES) {
                "CameraX frame did not encode to a bounded model-ready JPEG."
            }
            jpegBytes.fill(0)
            check(jpegBytes.all { it == 0.toByte() }) { "Caller-owned JPEG bytes were not wipeable after model submission." }

            val yBytes = frame.yPlane.bytes
            val uBytes = frame.uPlane.bytes
            val vBytes = frame.vPlane.bytes
            frame.close()

            check(frame.isClosed)
            check(yBytes.all { it == 0.toByte() }) { "Y plane was not wiped on frame close." }
            check(uBytes.all { it == 0.toByte() }) { "U plane was not wiped on frame close." }
            check(vBytes.all { it == 0.toByte() }) { "V plane was not wiped on frame close." }
        } finally {
            instrumentation.runOnMainSync {
                session?.close()
                activity?.finish()
            }
            instrumentation.waitForIdleSync()
            ownedFrame?.takeIf { !it.isClosed }?.close()
            if (!hadCameraPermission) {
                executeShell(instrumentation, "pm revoke $packageName ${Manifest.permission.CAMERA}")
            }
        }

        check(frameBuffer.depth == 0) { "Stopping the live session left a pending frame." }
        val permissionRestored =
            (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) ==
                hadCameraPermission
        check(permissionRestored) {
            "Camera permission was not restored to its original state after instrumentation."
        }
    }

    private fun executeShell(
        instrumentation: android.app.Instrumentation,
        command: String,
    ): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }
}
