package com.bochishido.nexus.skydive.screen

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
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
    @Volatile
    private var stopping = false
    @Volatile
    private var microphoneActive = false
    @Volatile
    private var microphoneOnlyMode = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_MICROPHONE_ONLY -> startMicrophoneForeground()
            ACTION_STOP -> {
                stopCapture(stopProjection = true)
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ACTION_STOP_PROJECTION_KEEP_MICROPHONE -> {
                stopProjectionKeepMicrophone()
                return START_NOT_STICKY
            }
            ACTION_STOP_MICROPHONE_KEEP_PROJECTION -> {
                stopMicrophoneKeepProjection()
                return START_NOT_STICKY
            }
            ACTION_START -> startCapture(intent)
            else -> stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startMicrophoneForeground() {
        if (projection != null || stopping || microphoneActive) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            sendCaptureStatus(
                false,
                "Microphone permission is required before live voice can continue in the background.",
                microphoneActive = false,
                microphoneWasActive = true,
            )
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
            microphoneActive = true
            microphoneOnlyMode = true
            sendCaptureStatus(
                active = false,
                message = "Hands-free microphone session is active. The persistent notification can stop it.",
                microphoneActive = true,
                microphoneWasActive = true,
            )
        } catch (failure: Exception) {
            microphoneActive = false
            microphoneOnlyMode = false
            sendCaptureStatus(
                false,
                "Could not keep the microphone active: ${failure.message ?: failure.javaClass.simpleName}",
                microphoneActive = false,
                microphoneWasActive = true,
            )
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
            if (microphoneActive) {
                sendCaptureStatus(
                    active = false,
                    message = "Screen sharing was not started. The microphone session is still active.",
                    microphoneActive = true,
                    microphoneWasActive = true,
                )
            } else {
                stopSelf()
            }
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
            microphoneActive = microphoneAllowed
            microphoneOnlyMode = false

            // Android 14+ requires the foreground mediaProjection service to
            // exist before the one-use result token is converted into a projection.
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = manager.getMediaProjection(resultCode, resultData)
                ?: error("Android did not provide a screen-capture session.")
            projection = activeProjection
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (microphoneActive) {
                        stopProjectionKeepMicrophone(stopProjection = false)
                    } else {
                        stopCapture(stopProjection = false)
                        stopSelf()
                    }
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
                microphoneActive = microphoneAllowed,
                microphoneWasActive = microphoneAllowed,
            )
        } catch (failure: Exception) {
            if (microphoneAllowed) {
                stopProjectionKeepMicrophone(stopProjection = true)
            } else {
                stopCapture(stopProjection = true)
                stopSelf()
            }
            sendCaptureStatus(
                active = false,
                message = "Screen sharing could not start: ${failure.message ?: failure.javaClass.simpleName}",
                microphoneActive = microphoneActive,
                microphoneWasActive = microphoneAllowed,
            )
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
        imageReader = reader
        reader.setOnImageAvailableListener(::onImageAvailable, handler)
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
        val oldReader = imageReader
        if (oldReader != null && oldReader.width == bounded.width && oldReader.height == bounded.height) return

        val replacement = ImageReader.newInstance(
            bounded.width,
            bounded.height,
            PixelFormat.RGBA_8888,
            2,
        )
        replacement.setOnImageAvailableListener(::onImageAvailable, handler)
        try {
            display.resize(bounded.width, bounded.height, captureDensityDpi)
            display.setSurface(replacement.surface)
            imageReader = replacement
            oldReader?.setOnImageAvailableListener(null, null)
            oldReader?.close()
            lastAcceptedFrameAtNs = null
        } catch (failure: Exception) {
            replacement.setOnImageAvailableListener(null, null)
            replacement.close()
        }
    }

    private fun onImageAvailable(reader: ImageReader) {
        var image: Image? = null
        try {
            image = reader.acquireLatestImage() ?: return
            val nowNs = SystemClock.elapsedRealtimeNanos()
            if (!ScreenCapturePolicy.shouldAcceptFrame(lastAcceptedFrameAtNs, nowNs)) return
            lastAcceptedFrameAtNs = nowNs
            val frameBytes = encodeBoundedJpeg(image) ?: return
            if (!ScreenCapturePolicy.isFramePayloadAllowed(frameBytes.size)) {
                frameBytes.fill(0)
                return
            }
            val frame = ScreenFrame(
                width = image.width,
                height = image.height,
                capturedAtNs = nowNs,
                jpegBytes = frameBytes,
            )
            frameBytes.fill(0)
            ScreenFrameDelivery.offer(frame)
        } catch (_: Exception) {
            // A malformed or temporarily unavailable frame is dropped. The
            // session remains active and the next bounded sample can recover.
        } finally {
            image?.close()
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
        val stopIntent = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            STOP_REQUEST_CODE,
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
        fun pendingIntent(action: String, requestCode: Int): PendingIntent {
            val intent = Intent(this, ScreenCaptureService::class.java).setAction(action)
            return PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val stopAllPendingIntent = pendingIntent(ACTION_STOP, STOP_REQUEST_CODE)
        val stopProjectionPendingIntent =
            pendingIntent(ACTION_STOP_PROJECTION_KEEP_MICROPHONE, STOP_PROJECTION_REQUEST_CODE)
        val stopMicrophonePendingIntent =
            pendingIntent(ACTION_STOP_MICROPHONE_KEEP_PROJECTION, STOP_MICROPHONE_REQUEST_CODE)
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("NEXUS Skydive is sharing your screen")
            .setContentText(
                if (microphoneActive) {
                    "Screen and microphone are active. Stop either capture separately or stop all."
                } else {
                    "Screen frames are sampled locally. Tap Stop sharing to end projection."
                },
            )
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    if (microphoneActive) "Stop all" else "Stop sharing",
                    stopAllPendingIntent,
                ).build(),
            )
            .apply {
                if (microphoneActive) {
                    addAction(
                        Notification.Action.Builder(
                            android.R.drawable.ic_media_pause,
                            "Stop sharing",
                            stopProjectionPendingIntent,
                        ).build(),
                    )
                    addAction(
                        Notification.Action.Builder(
                            android.R.drawable.ic_media_pause,
                            "Stop mic",
                            stopMicrophonePendingIntent,
                        ).build(),
                    )
                }
            }
            .build()
    }

    private fun sendCaptureStatus(
        active: Boolean,
        message: String,
        microphoneActive: Boolean = this.microphoneActive,
        microphoneWasActive: Boolean = false,
    ) {
        sendBroadcast(
            Intent(ACTION_STATUS_CHANGED)
                .setPackage(packageName)
                .putExtra(EXTRA_ACTIVE, active)
                .putExtra(EXTRA_STATUS, message)
                .putExtra(EXTRA_MICROPHONE_ACTIVE, microphoneActive)
                .putExtra(EXTRA_MICROPHONE_WAS_ACTIVE, microphoneWasActive),
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Screen sharing and live voice",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Visible status while NEXUS Skydive records the microphone or shares the Android screen."
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun stopMicrophoneKeepProjection() {
        if (stopping) return
        if (projection == null) {
            stopCapture(stopProjection = true)
            stopSelf()
            return
        }
        stopping = true
        val wasMicrophoneActive = microphoneActive
        microphoneActive = false
        microphoneOnlyMode = false
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
            sendCaptureStatus(
                active = true,
                message = "Screen sharing active. The microphone has stopped.",
                microphoneActive = false,
                microphoneWasActive = wasMicrophoneActive,
            )
        } catch (failure: Exception) {
            releaseProjectionResources(stopProjection = true)
            sendCaptureStatus(
                active = false,
                message = "The microphone stopped and screen sharing could not remain active.",
                microphoneActive = false,
                microphoneWasActive = wasMicrophoneActive,
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } finally {
            stopping = false
        }
    }

    private fun stopProjectionKeepMicrophone(stopProjection: Boolean = true) {
        if (stopping || projection == null) return
        stopping = true
        val wasMicrophoneActive = microphoneActive
        releaseProjectionResources(stopProjection)
        microphoneActive = wasMicrophoneActive &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        microphoneOnlyMode = microphoneActive
        if (microphoneActive) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(
                        NOTIFICATION_ID,
                        buildMicrophoneNotification(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                    )
                } else {
                    startForeground(NOTIFICATION_ID, buildMicrophoneNotification())
                }
            } catch (failure: Exception) {
                microphoneActive = false
                microphoneOnlyMode = false
                sendCaptureStatus(
                    active = false,
                    message = "Screen sharing stopped, but the microphone foreground session could not continue.",
                    microphoneActive = false,
                    microphoneWasActive = wasMicrophoneActive,
                )
                stopping = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }
            sendCaptureStatus(
                active = false,
                message = "Screen sharing stopped. The hands-free microphone session continues.",
                microphoneActive = true,
                microphoneWasActive = true,
            )
        } else {
            sendCaptureStatus(
                active = false,
                message = "Screen sharing stopped. Capture resources were released.",
                microphoneActive = false,
                microphoneWasActive = wasMicrophoneActive,
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        stopping = false
    }

    private fun releaseProjectionResources(stopProjection: Boolean) {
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
        ScreenFrameDelivery.clearPending()
        lastAcceptedFrameAtNs = null
        captureDensityDpi = 0
        if (stopProjection) runCatching { activeProjection?.stop() }
    }

    private fun stopCapture(stopProjection: Boolean) {
        if (stopping) return
        stopping = true
        val wasMicrophoneActive = microphoneActive
        releaseProjectionResources(stopProjection)
        microphoneActive = false
        microphoneOnlyMode = false
        sendCaptureStatus(
            active = false,
            message = "Screen sharing and microphone capture stopped. Resources were released.",
            microphoneActive = false,
            microphoneWasActive = wasMicrophoneActive,
        )
        stopping = false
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
        const val ACTION_STOP_PROJECTION_KEEP_MICROPHONE =
            "com.bochishido.nexus.skydive.screen.STOP_PROJECTION_KEEP_MICROPHONE"
        const val ACTION_STOP_MICROPHONE_KEEP_PROJECTION =
            "com.bochishido.nexus.skydive.screen.STOP_MICROPHONE_KEEP_PROJECTION"
        const val ACTION_STATUS_CHANGED = "com.bochishido.nexus.skydive.screen.STATUS_CHANGED"
        const val EXTRA_ACTIVE = "screen_capture_active"
        const val EXTRA_STATUS = "screen_capture_status"
        const val EXTRA_MICROPHONE_ACTIVE = "screen_capture_microphone_active"
        const val EXTRA_MICROPHONE_WAS_ACTIVE = "screen_capture_microphone_was_active"
        const val EXTRA_RESULT_CODE = "screen_capture_result_code"
        const val EXTRA_RESULT_DATA = "screen_capture_result_data"
        private const val CHANNEL_ID = "nexus_screen_sharing"
        private const val NOTIFICATION_ID = 2401
        private const val STOP_REQUEST_CODE = 2402
        private const val STOP_PROJECTION_REQUEST_CODE = 2403
        private const val STOP_MICROPHONE_REQUEST_CODE = 2404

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

        fun stopProjectionKeepMicrophoneIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java)
                .setAction(ACTION_STOP_PROJECTION_KEEP_MICROPHONE)

        fun stopMicrophoneKeepProjectionIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java)
                .setAction(ACTION_STOP_MICROPHONE_KEEP_PROJECTION)
    }
}
