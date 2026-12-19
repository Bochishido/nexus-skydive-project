package com.bochishido.nexus.skydive.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.bochishido.nexus.skydive.runtime.ExecutionGate

/** User-initiated one-shot screen observer. No gestures, clicks, typing, or global actions. */
class SkydiveAccessibilityService : AccessibilityService() {
    @Volatile private var windowGeneration = 0L
    @Volatile private var claimedPackageName: String? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ExecutionGate.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        windowGeneration += 1L
        val externalPackage = event.packageName?.toString()
        val claimed = ScreenObservationStore.claimForExternalWindow(
            externalPackage, packageName, SystemClock.elapsedRealtime(),
        )
        if (claimed) {
            claimedPackageName = externalPackage
            handler.postDelayed({ captureClaimedWindow() }, CAPTURE_SETTLE_DELAY_MS)
        }
    }

    private fun captureClaimedWindow() {
        val expectedPackage = claimedPackageName
        claimedPackageName = null
        val root = rootInActiveWindow
        if (root == null) {
            ScreenObservationStore.markFailure("The selected app did not expose an active accessibility window.")
            return
        }

        val capturedAt = SystemClock.elapsedRealtime()
        val actualPackage = root.packageName?.toString().orEmpty()
        if (actualPackage.isBlank() || actualPackage == packageName || actualPackage != expectedPackage) {
            root.recycle()
            ScreenObservationStore.markFailure("The active app changed before capture. No screen content was retained.")
            return
        }

        val candidates = ArrayList<ScreenNodeCandidate>(ScreenObservationPolicy.MAX_NODES)
        try {
            collectVisibleNodes(root, 0, "0", candidates)
        } finally {
            root.recycle()
        }
        val observation = ScreenObservationPolicy.create(
            actualPackage, capturedAt, windowGeneration, candidates,
        )
        candidates.clear()
        ScreenObservationStore.publish(observation)
    }

    private fun collectVisibleNodes(
        node: AccessibilityNodeInfo,
        depth: Int,
        targetKey: String,
        output: MutableList<ScreenNodeCandidate>,
    ) {
        if (depth > ScreenObservationPolicy.MAX_DEPTH || output.size >= RAW_NODE_LIMIT) return
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val editable = node.isEditable
        val password = node.isPassword
        output += ScreenNodeCandidate(
            targetKey = targetKey,
            className = node.className?.toString().orEmpty().take(80),
            depth = depth,
            bounds = ScreenBounds(bounds.left, bounds.top, bounds.right, bounds.bottom),
            // Never read editable contents, even when the control is not marked password.
            text = if (editable || password) null else node.text?.toString()?.take(400),
            contentDescription = if (editable || password) null else node.contentDescription?.toString()?.take(400),
            isPassword = password,
            isEditable = editable,
            isClickable = node.isClickable,
            isFocusable = node.isFocusable,
            isScrollable = node.isScrollable,
            isVisibleToUser = node.isVisibleToUser,
        )
        val childCount = node.childCount.coerceAtMost(RAW_NODE_LIMIT)
        for (index in 0 until childCount) {
            if (output.size >= RAW_NODE_LIMIT) return
            val child = node.getChild(index) ?: continue
            try {
                collectVisibleNodes(child, depth + 1, "$targetKey.$index", output)
            } finally {
                child.recycle()
            }
        }
    }

    override fun onInterrupt() {
        ScreenObservationStore.markFailure("Accessibility observation interrupted.")
        ExecutionGate.onServiceDisconnected()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        ScreenObservationStore.markFailure("Accessibility service disconnected; observation was discarded.")
        ExecutionGate.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (instance === this) instance = null
        ScreenObservationStore.markFailure("Accessibility service stopped; observation was discarded.")
        ExecutionGate.onServiceDisconnected()
        super.onDestroy()
    }

    companion object {
        private const val RAW_NODE_LIMIT = 140
        private const val CAPTURE_SETTLE_DELAY_MS = 250L
        @Volatile var instance: SkydiveAccessibilityService? = null
            private set
    }
}
