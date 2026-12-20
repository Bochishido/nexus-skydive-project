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
    @Volatile private var claimedObservation: ScreenObservationClaim? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ExecutionGate.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val generation = ++windowGeneration
        val claim = ScreenObservationStore.claimForExternalWindow(
            event.packageName?.toString(),
            packageName,
            SystemClock.elapsedRealtime(),
            generation,
        ) ?: return
        claimedObservation = claim
        handler.postDelayed({ captureClaimedWindow(claim) }, CAPTURE_SETTLE_DELAY_MS)
    }

    private fun captureClaimedWindow(claim: ScreenObservationClaim) {
        // A newer request/claim may already have superseded this delayed callback.
        if (claimedObservation != claim) return
        claimedObservation = null

        val captureStartedAt = SystemClock.elapsedRealtime()
        if (!ScreenObservationStore.isClaimActive(claim, captureStartedAt)) return
        if (windowGeneration != claim.windowGeneration) {
            ScreenObservationStore.markFailure(
                "The selected app changed before capture. No screen content was retained.",
                claim,
            )
            return
        }

        val root = rootInActiveWindow
        if (root == null) {
            ScreenObservationStore.markFailure(
                "The selected app did not expose an active accessibility window.",
                claim,
            )
            return
        }

        val capturedAt = SystemClock.elapsedRealtime()
        val actualPackage = root.packageName?.toString().orEmpty()
        if (actualPackage.isBlank() || actualPackage == packageName ||
            actualPackage != claim.packageName || windowGeneration != claim.windowGeneration
        ) {
            root.recycle()
            ScreenObservationStore.markFailure(
                "The active app changed before capture. No screen content was retained.",
                claim,
            )
            return
        }

        val candidates = ArrayList<ScreenNodeCandidate>(ScreenObservationPolicy.MAX_NODES)
        try {
            collectVisibleNodes(root, 0, "0", candidates)
        } catch (_: RuntimeException) {
            candidates.clear()
            ScreenObservationStore.markFailure(
                "The selected screen changed during capture. Try again.",
                claim,
            )
            return
        } finally {
            root.recycle()
        }

        if (windowGeneration != claim.windowGeneration ||
            !ScreenObservationStore.isClaimActive(claim, SystemClock.elapsedRealtime())
        ) {
            candidates.clear()
            ScreenObservationStore.markFailure(
                "The selected app changed during capture. No screen content was retained.",
                claim,
            )
            return
        }

        val observation = ScreenObservationPolicy.create(
            actualPackage,
            capturedAt,
            claim.windowGeneration,
            candidates,
        )
        candidates.clear()
        // Clear/new-request races are rejected by the claim check inside publish().
        ScreenObservationStore.publish(claim, observation, SystemClock.elapsedRealtime())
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
                collectVisibleNodes(child, depth + 1, "$"+"{targetKey}.$"+"{index}", output)
            } finally {
                child.recycle()
            }
        }
    }

    override fun onInterrupt() {
        claimedObservation = null
        ScreenObservationStore.markFailure("Accessibility observation interrupted.")
        ExecutionGate.onServiceDisconnected()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        claimedObservation = null
        ScreenObservationStore.markFailure("Accessibility service disconnected; observation was discarded.")
        ExecutionGate.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        claimedObservation = null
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
