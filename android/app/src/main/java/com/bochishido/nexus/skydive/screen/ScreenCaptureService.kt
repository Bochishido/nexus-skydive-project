package com.bochishido.nexus.skydive.screen

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.view.WindowManager
import android.content.pm.ServiceInfo
import android.Manifest
import android.content.pm.PackageManager
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * User-consented Android screen capture. This service owns the one-use
 * MediaProjection token and all resources created from it.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastAcceptedFrameAtNs: Long? = null
    private var captureDensityDpi: Int = 0
    private val captureSessionLock = Any()
    private val captureReaderFence = ScreenCaptureReaderFence()
    private var nextMicrophoneStopRequestId = 0L
    private var pendingMicrophoneStopRequestId: Long? = null
    private var nextScreenShareStopRequestId = 0L
    private var pendingScreenShareStopRequestId: Long? = null
    private var microphoneStopRequestedWhileScreenStopPending = false
    @Volatile
    private var captureSessionId: Long? = null
    @Volatile
    private var stopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_MICROPHONE_ONLY -> startMicrophoneForeground()
            ACTION_STOP -> {
                // Do not drop a microphone foreground-service type before Activity
                // has applied the foreground/background stop policy and released AudioRecord.
                sendScreenShareStopRequest()
                return START_NOT_STICKY
            }
            ACTION_STOP_MICROPHONE -> {
                // A later mic Stop must override an earlier screen-stop decision to keep Listen.
                if (pendingScreenShareStopRequestId != null) {
                    microphoneStopRequestedWhileScreenStopPending = true
                }
                // Keep the microphone foreground service until AudioRecord is released.
                sendMicrophoneStopRequest()
                return START_NOT_STICKY
            }
            ACTION_START -> startCapture(intent)
            else -> stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startMicrophoneForeground() {
        if (projection != null || stopping) return
        pendingMicrophoneStopRequestId = null
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            sendCaptureStatus(false, "Microphone permission is required before live voice can continue in the background.")
            stopSelf()
            return
        }
        try {
            createNotificationChannel()
            val notification = buildMicrophoneNotification()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            // The Activity already owns the microphone state; do not emit a
            // false screen-session status while only the microphone FGS is active.
        } catch (failure: Exception) {
            sendCaptureStatus(false, "Could not keep the microphone active: ${failure.message ?: failure.javaClass.simpleName}")
            stopSelf()
        }
    }

    private fun startCapture(intent: Intent) {
        if (projection != null || stopping) return
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val microphoneRequested = intent.getBooleanExtra(EXTRA_MICROPHONE_ACTIVE, false)
        val microphoneAllowed = microphoneRequested &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf()
            return
        }

        try {
            createNotificationChannel()
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 29) {
                val serviceTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    (if (microphoneAllowed) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
                startForeground(NOTIFICATION_ID, notification, serviceTypes)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            if (microphoneAllowed) pendingMicrophoneStopRequestId = null
            // Android 14+ requires the foreground mediaProjection service to
            // exist before the one-use result token is converted into a projection.
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = manager.getMediaProjection(resultCode, resultData)
                ?: error("Android did not provide a screen-capture session.")
            projection = activeProjection
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCapture(stopProjection = false)
                    stopSelf()
                }

                override fun onCapturedContentResize(width: Int, height: Int) {
                    resizeCaptureDisplay(width, height)
                }
            }
            projectionCallback = callback
            activeProjection.registerCallback(callback, Handler(mainLooper))
            createCaptureDisplay(activeProjection)
            sendCaptureStatus(
                active = true,
                message = if (microphoneAllowed) {
                    "Screen sharing active. The microphone can continue if Listen was started."
                } else {
                    "Screen sharing active. Start Listen before sharing if you also want live voice."
                },
            )
        } catch (failure: Exception) {
            stopCapture(stopProjection = true)
            sendCaptureStatus(
                active = false,
                message = "Screen sharing could not start: ${failure.message ?: failure.javaClass.simpleName}",
            )
            stopSelf()
        }
    }

    private fun createCaptureDisplay(activeProjection: MediaProjection) {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val bounds = windowManager.currentWindowMetrics.bounds
        val sourceWidth = bounds.width()
        val sourceHeight = bounds.height()
        require(sourceWidth > 0 && sourceHeight > 0) { "Android returned invalid screen dimensions." }

        val bounded = ScreenCapturePolicy.boundedDimensions(sourceWidth, sourceHeight)
            ?: error("Could not determine bounded screen dimensions.")
        val densityDpi = resources.displayMetrics.densityDpi
        captureDensityDpi = densityDpi
        val sessionId = ScreenFrameDelivery.beginSession()
        synchronized(captureSessionLock) {
            captureSessionId = sessionId
            lastAcceptedFrameAtNs = null
        }
        captureReaderFence.beginSession(sessionId)
        val thread = HandlerThread("SkydiveScreenCapture").also { it.start() }
        captureThread = thread
        val handler = Handler(thread.looper)
        captureHandler = handler
        val reader = ImageReader.newInstance(
            bounded.width,
            bounded.height,
            PixelFormat.RGBA_8888,
            2,
        )
        check(captureReaderFence.installReader(sessionId, reader)) {
            "The screen-capture reader no longer belongs to the active session."
        }
        imageReader = reader
        reader.setOnImageAvailableListener({ source -> onImageAvailable(source, sessionId) }, handler)
        virtualDisplay = activeProjection.createVirtualDisplay(
            "NEXUS Skydive screen share",
            bounded.width,
            bounded.height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler,
        ) ?: error("Android could not create the screen-share display.")
    }

    private fun resizeCaptureDisplay(sourceWidth: Int, sourceHeight: Int) {
        if (sourceWidth <= 0 || sourceHeight <= 0) return
        val bounded = ScreenCapturePolicy.boundedDimensions(sourceWidth, sourceHeight) ?: return
        val display = virtualDisplay ?: return
        val handler = captureHandler ?: return
        val oldReader = imageReader ?: return
        val sessionId = captureSessionId ?: return
        if (!captureReaderFence.isCurrent(sessionId, oldReader)) return
        if (oldReader.width == bounded.width && oldReader.height == bounded.height) return

        val replacement = ImageReader.newInstance(
            bounded.width,
            bounded.height,
            PixelFormat.RGBA_8888,
            2,
        )
        replacement.setOnImageAvailableListener({ source -> onImageAvailable(source, sessionId) }, handler)
        if (!captureReaderFence.replaceReader(sessionId, oldReader, replacement)) {
            replacement.setOnImageAvailableListener(null, null)
            replacement.close()
            return
        }
        // Invalidate the old reader before the VirtualDisplay surface changes.
        // Callbacks already queued by the old ImageReader now fail the identity fence.
        synchronized(captureSessionLock) {
            if (captureSessionId != sessionId || stopping) {
                captureReaderFence.replaceReader(sessionId, replacement, oldReader)
                replacement.setOnImageAvailableListener(null, null)
                replacement.close()
                return
            }
            imageReader = replacement
        }
        try {
            display.resize(bounded.width, bounded.height, captureDensityDpi)
            display.setSurface(replacement.surface)
            oldReader.setOnImageAvailableListener(null, null)
            oldReader.close()
            synchronized(captureSessionLock) {
                lastAcceptedFrameAtNs = null
            }
        } catch (failure: Exception) {
            // Restore the reader field and identity under the same lock. If the session
            // has already ended or been replaced, neither reader remains eligible.
            val restored = synchronized(captureSessionLock) {
                val didRestore = captureReaderFence.replaceReader(sessionId, replacement, oldReader)
                if (didRestore) imageReader = oldReader
                didRestore
            }
            if (!restored) {
                runCatching { oldReader.setOnImageAvailableListener(null, null) }
                runCatching { oldReader.close() }
            }
            replacement.setOnImageAvailableListener(null, null)
            replacement.close()
        }
    }

    private fun onImageAvailable(reader: ImageReader, sessionId: Long) {
        var image: Image? = null
        try {
            if (!isCaptureSessionCurrent(reader, sessionId)) return
            image = reader.acquireLatestImage() ?: return
            val nowNs = SystemClock.elapsedRealtimeNanos()
            if (!tryAcceptFrame(reader, sessionId, nowNs)) return

            val frameBytes = encodeBoundedJpeg(image) ?: return
            try {
                if (!ScreenCapturePolicy.isFramePayloadAllowed(frameBytes.size)) return
                if (!isCaptureSessionCurrent(reader, sessionId)) return
                val frame = ScreenFrame(
                    sessionId = sessionId,
                    width = image.width,
                    height = image.height,
                    capturedAtNs = nowNs,
                    jpegBytes = frameBytes,
                )
                val offered = captureReaderFence.offerIfCurrent(sessionId, reader) {
                    ScreenFrameDelivery.offer(frame)
                }
                if (!offered) frame.close()
            } finally {
                frameBytes.fill(0)
            }
        } catch (_: Exception) {
            // A malformed, stale or temporarily unavailable frame is dropped.
            // The session remains active and the next bounded sample can recover.
        } finally {
            image?.close()
        }
    }

    private fun isCaptureSessionCurrent(reader: ImageReader, sessionId: Long): Boolean =
        synchronized(captureSessionLock) {
            !stopping &&
                captureSessionId == sessionId &&
                captureReaderFence.isCurrent(sessionId, reader) &&
                ScreenFrameDelivery.isActive(sessionId)
        }

    private fun tryAcceptFrame(reader: ImageReader, sessionId: Long, nowNs: Long): Boolean =
        synchronized(captureSessionLock) {
            if (stopping ||
                captureSessionId != sessionId ||
                !captureReaderFence.isCurrent(sessionId, reader) ||
                !ScreenFrameDelivery.isActive(sessionId) ||
                !ScreenCapturePolicy.shouldAcceptFrame(lastAcceptedFrameAtNs, nowNs)
            ) {
                false
            } else {
                lastAcceptedFrameAtNs = nowNs
                true
            }
        }

    private fun encodeBoundedJpeg(image: Image): ByteArray? {
        if (image.format != PixelFormat.RGBA_8888) return null
        val plane = image.planes.firstOrNull() ?: return null
        val sourceWidth = image.width
        val sourceHeight = image.height
        val target = ScreenCapturePolicy.boundedDimensions(sourceWidth, sourceHeight) ?: return null
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride < 4 || rowStride < sourceWidth * pixelStride) return null
        val source = plane.buffer
        val pixels = IntArray(target.width * target.height)
        val xScale = sourceWidth.toDouble() / target.width.toDouble()
        val yScale = sourceHeight.toDouble() / target.height.toDouble()
        try {
            for (y in 0 until target.height) {
                val sourceY = (y * yScale).toInt().coerceIn(0, sourceHeight - 1)
                for (x in 0 until target.width) {
                    val sourceX = (x * xScale).toInt().coerceIn(0, sourceWidth - 1)
                    val offset = sourceY * rowStride + sourceX * pixelStride
                    if (offset < 0 || offset + 3 >= source.limit()) return null
                    val red = source.get(offset).toInt() and 0xff
                    val green = source.get(offset + 1).toInt() and 0xff
                    val blue = source.get(offset + 2).toInt() and 0xff
                    val alpha = source.get(offset + 3).toInt() and 0xff
                    pixels[y * target.width + x] =
                        (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                }
            }
            val bitmap = Bitmap.createBitmap(pixels, target.width, target.height, Bitmap.Config.ARGB_8888)
            try {
                val output = WipingByteArrayOutputStream()
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 72, output)) {
                    output.close()
                    return null
                }
                return output.takeAndWipe()
            } finally {
                bitmap.eraseColor(0)
                bitmap.recycle()
            }
        } finally {
            pixels.fill(0)
        }
    }

    private fun buildMicrophoneNotification(): Notification {
        val stopIntent = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP_MICROPHONE)
        val stopPendingIntent = PendingIntent.getService(
            this,
            MICROPHONE_STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("NEXUS Skydive microphone is active")
            .setContentText("Live voice capture is active. Tap Stop to end it.")
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent).build(),
            )
            .build()
    }

    private class WipingByteArrayOutputStream : ByteArrayOutputStream() {
        fun takeAndWipe(): ByteArray {
            val result = toByteArray()
            buf.fill(0)
            reset()
            return result
        }

        override fun close() {
            buf.fill(0)
            reset()
            super.close()
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            SCREEN_SHARE_STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("NEXUS Skydive is sharing your screen")
            .setContentText("Screen frames are sampled locally. Tap Stop to end sharing.")
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    "Stop sharing",
                    stopPendingIntent,
                ).build(),
            )
            .build()
    }

    private fun sendScreenShareStopRequest() {
        // Bind this notification action to the projection that existed when the user tapped Stop.
        // If a new session starts before the ordered broadcast returns, ignore the stale request.
        val requestedSessionId = captureSessionId
        nextScreenShareStopRequestId =
            if (nextScreenShareStopRequestId == Long.MAX_VALUE) 1L else nextScreenShareStopRequestId + 1L
        val requestId = nextScreenShareStopRequestId
        pendingScreenShareStopRequestId = requestId

        sendOrderedBroadcast(
            Intent(ACTION_SCREEN_SHARE_STOP_REQUESTED)
                .setPackage(packageName)
                .putExtra(EXTRA_SCREEN_SHARE_STOP_REQUEST_ID, requestId),
            null,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val completedRequestId =
                        intent?.getLongExtra(EXTRA_SCREEN_SHARE_STOP_REQUEST_ID, -1L) ?: -1L
                    if (pendingScreenShareStopRequestId != completedRequestId) return
                    pendingScreenShareStopRequestId = null
                    val stopRequestedWhilePending = microphoneStopRequestedWhileScreenStopPending
                    microphoneStopRequestedWhileScreenStopPending = false
                    if (!ScreenShareStopRequestPolicy.shouldApply(
                            requestedSessionId = requestedSessionId,
                            currentSessionId = captureSessionId,
                        )
                    ) {
                        return
                    }

                    val deferServiceShutdown = ScreenShareStopReleasePolicy.shouldDeferServiceShutdown(
                        stopRequestedWhilePending = stopRequestedWhilePending,
                        microphoneStopRequestPending = pendingMicrophoneStopRequestId != null,
                        forceStopPending = getResultCode() == RESULT_STOP_MICROPHONE_PENDING,
                    )
                    val keepMicrophone = CaptureNotificationStopPolicy.shouldKeepMicrophoneAfterScreenShareStop(
                        microphoneActive = getResultCode() == RESULT_KEEP_MICROPHONE &&
                            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
                        activityStarted = true,
                        stopRequestedWhilePending = stopRequestedWhilePending,
                    )
                    stopCapture(stopProjection = true)
                    if (deferServiceShutdown) {
                        // Projection has ended, but keep a visible microphone-only
                        // foreground service until AudioRecord.release() is confirmed.
                        val notification = buildMicrophoneNotification()
                        if (Build.VERSION.SDK_INT >= 29) {
                            startForeground(
                                NOTIFICATION_ID,
                                notification,
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                            )
                        } else {
                            startForeground(NOTIFICATION_ID, notification)
                        }
                        return
                    }
                    if (keepMicrophone) {
                        val notification = buildMicrophoneNotification()
                        if (Build.VERSION.SDK_INT >= 29) {
                            startForeground(
                                NOTIFICATION_ID,
                                notification,
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                            )
                        } else {
                            startForeground(NOTIFICATION_ID, notification)
                        }
                    } else {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            },
            Handler(mainLooper),
            Activity.RESULT_OK,
            null,
            null,
        )
    }

    private fun sendMicrophoneStopRequest() {
        nextMicrophoneStopRequestId =
            if (nextMicrophoneStopRequestId == Long.MAX_VALUE) 1L else nextMicrophoneStopRequestId + 1L
        val requestId = nextMicrophoneStopRequestId
        pendingMicrophoneStopRequestId = requestId

        sendOrderedBroadcast(
            Intent(ACTION_MICROPHONE_STOP_REQUESTED)
                .setPackage(packageName)
                .putExtra(EXTRA_MICROPHONE_STOP_REQUEST_ID, requestId),
            null,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val completedRequestId =
                        intent?.getLongExtra(EXTRA_MICROPHONE_STOP_REQUEST_ID, -1L) ?: -1L
                    if (pendingMicrophoneStopRequestId != completedRequestId) return
                    pendingMicrophoneStopRequestId = null

                    if (projection == null) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        val notification = buildNotification()
                        if (Build.VERSION.SDK_INT >= 29) {
                            startForeground(
                                NOTIFICATION_ID,
                                notification,
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                            )
                        } else {
                            startForeground(NOTIFICATION_ID, notification)
                        }
                    }
                }
            },
            Handler(mainLooper),
            Activity.RESULT_OK,
            null,
            null,
        )
    }

    private fun sendCaptureStatus(
        active: Boolean,
        message: String,
        sessionId: Long? = captureSessionId,
    ) {
        val statusIntent = Intent(ACTION_STATUS_CHANGED)
            .setPackage(packageName)
            .putExtra(EXTRA_ACTIVE, active)
            .putExtra(EXTRA_STATUS, message)
        if (sessionId != null) statusIntent.putExtra(EXTRA_SESSION_ID, sessionId)
        sendBroadcast(statusIntent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Screen sharing",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Visible status while NEXUS Skydive shares the Android screen."
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun stopCapture(stopProjection: Boolean) {
        val endedSessionId = synchronized(captureSessionLock) {
            if (stopping) return
            stopping = true
            val ended = captureSessionId
            captureSessionId = null
            lastAcceptedFrameAtNs = null
            ended
        }
        if (endedSessionId != null) {
            captureReaderFence.endSession(endedSessionId)
            ScreenFrameDelivery.endSession(endedSessionId)
        } else {
            ScreenFrameDelivery.clearPending()
        }
        val activeProjection = projection
        projection = null
        val callback = projectionCallback
        projectionCallback = null
        if (activeProjection != null && callback != null) {
            runCatching { activeProjection.unregisterCallback(callback) }
        }
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null
        captureHandler = null
        captureThread?.quitSafely()
        captureThread = null
        captureDensityDpi = 0
        if (stopProjection) runCatching { activeProjection?.stop() }
        sendCaptureStatus(
            active = false,
            message = "Screen sharing stopped. Capture resources were released.",
            sessionId = endedSessionId,
        )
        synchronized(captureSessionLock) {
            stopping = false
        }
    }

    override fun onDestroy() {
        stopCapture(stopProjection = true)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.bochishido.nexus.skydive.screen.START"
        const val ACTION_MICROPHONE_ONLY = "com.bochishido.nexus.skydive.screen.MICROPHONE_ONLY"
        const val ACTION_STOP = "com.bochishido.nexus.skydive.screen.STOP"
        const val ACTION_STOP_MICROPHONE = "com.bochishido.nexus.skydive.screen.STOP_MICROPHONE"
        const val ACTION_SCREEN_SHARE_STOP_REQUESTED = "com.bochishido.nexus.skydive.screen.SCREEN_SHARE_STOP_REQUESTED"
        const val EXTRA_SCREEN_SHARE_STOP_REQUEST_ID = "screen_share_stop_request_id"
        const val RESULT_KEEP_MICROPHONE = Activity.RESULT_FIRST_USER + 1
        const val RESULT_STOP_MICROPHONE_PENDING = Activity.RESULT_FIRST_USER + 2
        const val ACTION_MICROPHONE_STOP_REQUESTED = "com.bochishido.nexus.skydive.screen.MICROPHONE_STOP_REQUESTED"
        const val EXTRA_MICROPHONE_STOP_REQUEST_ID = "microphone_stop_request_id"
        const val ACTION_STATUS_CHANGED = "com.bochishido.nexus.skydive.screen.STATUS_CHANGED"
        const val EXTRA_ACTIVE = "screen_capture_active"
        const val EXTRA_SESSION_ID = "screen_capture_session_id"
        const val EXTRA_STATUS = "screen_capture_status"
        const val EXTRA_RESULT_CODE = "screen_capture_result_code"
        const val EXTRA_RESULT_DATA = "screen_capture_result_data"
        const val EXTRA_MICROPHONE_ACTIVE = "screen_capture_microphone_active"
        private const val CHANNEL_ID = "nexus_screen_sharing"
        private const val NOTIFICATION_ID = 2401
        private const val STOP_REQUEST_CODE = 2402
        private const val MICROPHONE_STOP_REQUEST_CODE = 2403
        private const val SCREEN_SHARE_STOP_REQUEST_CODE = 2404

        fun startIntent(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            microphoneActive: Boolean,
        ): Intent =
            Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
                putExtra(EXTRA_MICROPHONE_ACTIVE, microphoneActive)
            }

        fun microphoneOnlyIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).setAction(ACTION_MICROPHONE_ONLY)

        fun stopIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).setAction(ACTION_STOP)

        fun stopMicrophoneIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).setAction(ACTION_STOP_MICROPHONE)
    }
}
