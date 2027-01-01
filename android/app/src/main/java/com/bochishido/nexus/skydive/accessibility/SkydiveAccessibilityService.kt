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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** User-initiated screen observer with one narrowly scoped, approval-bound semantic click. No gestures, typing, or global actions. */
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

    /**
     * Dispatches one approved semantic click. Calls from the main thread execute
     * directly; callers on other threads use a bounded handoff to the service
     * looper. A timeout after the handoff begins is reported as unknown.
     */
    fun performApprovedClick(
        target: AccessibilityClickTarget,
        expectedDispatchEpoch: Long,
        timeoutMs: Long = 2_000L,
    ): String {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return performApprovedClickOnMain(target, expectedDispatchEpoch) { false }
        }
        val cancelledBeforeDispatch = AtomicBoolean(false)
        val result = AtomicReference<String?>(null)
        val completed = CountDownLatch(1)
        val posted = handler.post {
            try {
                result.set(
                    if (cancelledBeforeDispatch.get()) {
                        "ACCESSIBILITY_CLICK_NOT_EXECUTED: The bounded service handoff expired before target resolution."
                    } else {
                        performApprovedClickOnMain(target, expectedDispatchEpoch) { cancelledBeforeDispatch.get() }
                    },
                )
            } catch (_: Exception) {
                result.set("ACCESSIBILITY_CLICK_OUTCOME_UNKNOWN: The accessibility action handoff failed unexpectedly.")
            } finally {
                completed.countDown()
            }
        }
        if (!posted) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The accessibility service looper is unavailable."
        }
        if (!completed.await(timeoutMs.coerceIn(100L, 5_000L), TimeUnit.MILLISECONDS)) {
            cancelledBeforeDispatch.set(true)
            return "ACCESSIBILITY_CLICK_OUTCOME_UNKNOWN: The service did not return before the bounded timeout. Inspect the target app; no retry was attempted."
        }
        return result.get()
            ?: "ACCESSIBILITY_CLICK_OUTCOME_UNKNOWN: The accessibility service returned no trustworthy result."
    }

    private fun performApprovedClickOnMain(
        target: AccessibilityClickTarget,
        expectedDispatchEpoch: Long,
        cancelledBeforeDispatch: () -> Boolean,
    ): String {
        val gateAtEntry = ExecutionGate.snapshot()
        if (!gateAtEntry.canDispatch || gateAtEntry.dispatchEpoch != expectedDispatchEpoch) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The device-action session is disarmed or changed after approval."
        }
        AccessibilityActionPolicy.validateRequest(target)?.let { reason ->
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The target selector was rejected ($reason)."
        }
        val observation = ScreenObservationStore.latest(SystemClock.elapsedRealtime())
            ?: return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The requested screen observation is no longer available. Capture the screen again."
        val root = rootInActiveWindow
            ?: return "ACCESSIBILITY_CLICK_NOT_EXECUTED: Android did not expose the current app's accessibility tree."
        val currentPackage = root.packageName?.toString().orEmpty()
        val targetNode = try {
            if (currentPackage != target.packageName) {
                null
            } else {
                resolveNode(root, target.targetKey)
            }
        } catch (_: RuntimeException) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The current accessibility tree changed while resolving the exact target."
        } finally {
            root.recycle()
        } ?: return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The selected target is no longer present in the foreground app."

        try {
            val bounds = Rect()
            targetNode.getBoundsInScreen(bounds)
            val sensitive = targetNode.isEditable || targetNode.isPassword
            val liveLabel = if (sensitive) {
                ""
            } else {
                ScreenObservationPolicy.sanitizeLabel(
                    targetNode.text?.toString() ?: targetNode.contentDescription?.toString(),
                )
            }
            val liveTarget = AccessibilityLiveTarget(
                packageName = currentPackage,
                targetKey = target.targetKey,
                label = liveLabel,
                className = targetNode.className?.toString().orEmpty().take(80),
                bounds = ScreenBounds(bounds.left, bounds.top, bounds.right, bounds.bottom),
                isVisible = targetNode.isVisibleToUser,
                isEnabled = targetNode.isEnabled,
                isClickable = targetNode.isClickable,
                isEditable = targetNode.isEditable,
                isPassword = targetNode.isPassword,
            )
            AccessibilityActionPolicy.validateLiveTarget(
                observation = observation,
                target = target,
                currentPackageName = currentPackage,
                currentWindowGeneration = windowGeneration,
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                live = liveTarget,
            )?.let { reason ->
                return "ACCESSIBILITY_CLICK_NOT_EXECUTED: Live target validation failed ($reason). Capture a fresh screen observation."
            }

            // This second check is intentionally adjacent to the platform side effect.
            val gateBeforeAction = ExecutionGate.snapshot()
            if (!gateBeforeAction.canDispatch ||
                gateBeforeAction.dispatchEpoch != expectedDispatchEpoch
            ) {
                return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The action session changed immediately before dispatch."
            }
            if (cancelledBeforeDispatch()) {
                return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The bounded request expired before the platform click."
            }
            val accepted = targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return if (accepted) {
                "ACCESSIBILITY_CLICK_ACCEPTED_UNVERIFIED: Android accepted ACTION_CLICK for '${target.expectedLabel}' in ${target.packageName}. The resulting app state has not been independently verified; re-observe before claiming success."
            } else {
                "ACCESSIBILITY_CLICK_FAILED: Android did not accept ACTION_CLICK for the selected target. No retry was attempted."
            }
        } catch (_: RuntimeException) {
            "ACCESSIBILITY_CLICK_OUTCOME_UNKNOWN: The accessibility node changed during dispatch. Inspect the target app manually; no retry was attempted."
        } finally {
            targetNode.recycle()
        }
    }

    /**
     * Resolves only the exact accessibility-tree path captured in the approved
     * observation. It does not search by label, click an ancestor, or fall back
     * to screen coordinates.
     */
    private fun resolveNode(
        root: AccessibilityNodeInfo,
        targetKey: String,
    ): AccessibilityNodeInfo? {
        val segments = targetKey.split('.')
        if (segments.firstOrNull() != "0") return null
        var current = AccessibilityNodeInfo.obtain(root)
        for (segment in segments.drop(1)) {
            val index = segment.toIntOrNull()
            if (index == null || index !in 0 until current.childCount) {
                current.recycle()
                return null
            }
            val child = current.getChild(index)
            current.recycle()
            current = child ?: return null
        }
        return current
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
                collectVisibleNodes(child, depth + 1, "$targetKey.$index", output)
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
