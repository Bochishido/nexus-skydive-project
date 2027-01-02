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
import java.util.UUID

/** User-initiated screen observer with one narrowly scoped, approval-bound semantic click. No gestures, typing, or global actions. */
class SkydiveAccessibilityService : AccessibilityService() {
    @Volatile private var windowGeneration = 0L
    @Volatile private var claimedObservation: ScreenObservationClaim? = null
    private data class PendingApprovedClick(
        val approvalId: String,
        val target: AccessibilityClickTarget,
        val expectedDispatchEpoch: Long,
        val expiresAtElapsedRealtimeMs: Long,
        var readyForDispatch: Boolean = false,
    )
    @Volatile private var pendingApprovedClick: PendingApprovedClick? = null
    private var pendingClickScheduledGeneration: Long? = null
    private var gateSubscription: AutoCloseable? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ExecutionGate.onServiceConnected()
        gateSubscription?.close()
        gateSubscription = ExecutionGate.observe { snapshot ->
            val pending = pendingApprovedClick ?: return@observe
            if (!snapshot.canDispatch || snapshot.dispatchEpoch != pending.expectedDispatchEpoch) {
                handler.post {
                    finishPendingApprovedClick(
                        pending,
                        "ACCESSIBILITY_CLICK_NOT_EXECUTED: The device-action session was disarmed or changed before the target app became active.",
                    )
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val generation = ++windowGeneration
        val eventPackage = event.packageName?.toString().orEmpty()
        val pending = pendingApprovedClick
        if (pending != null) {
            when {
                SystemClock.elapsedRealtime() >= pending.expiresAtElapsedRealtimeMs ->
                    finishPendingApprovedClick(
                        pending,
                        "ACCESSIBILITY_CLICK_NOT_EXECUTED: The approved click expired before the target app became active.",
                    )
                !ExecutionGate.snapshot().canDispatch ||
                    ExecutionGate.snapshot().dispatchEpoch != pending.expectedDispatchEpoch ->
                    finishPendingApprovedClick(
                        pending,
                        "ACCESSIBILITY_CLICK_NOT_EXECUTED: The device-action session is no longer authorized.",
                    )
                pending.readyForDispatch &&
                    eventPackage == pending.target.packageName &&
                    pendingClickScheduledGeneration != generation -> {
                    pendingClickScheduledGeneration = generation
                    handler.postDelayed(
                        { tryDispatchPendingApprovedClick(pending, generation) },
                        CAPTURE_SETTLE_DELAY_MS,
                    )
                }
            }
        }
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
     * Registers one user-approved, exact semantic click. If the target app is
     * not foreground yet, the service waits for that exact package to become
     * active, then re-resolves the same node before one ACTION_CLICK attempt.
     * No general background interaction or retry loop is provided.
     */
    fun queueApprovedClick(
        target: AccessibilityClickTarget,
        expectedDispatchEpoch: Long,
        expiresAtElapsedRealtimeMs: Long,
        approvalId: String,
    ): String {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The request must be queued from the foreground approval flow."
        }
        val now = SystemClock.elapsedRealtime()
        if (expiresAtElapsedRealtimeMs <= now) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The one-shot approval expired before the request was queued."
        }
        if (runCatching { UUID.fromString(approvalId) }.isFailure) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The approval identifier is invalid."
        }
        val gate = ExecutionGate.snapshot()
        if (!gate.canDispatch || gate.dispatchEpoch != expectedDispatchEpoch) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The device-action session is disarmed or changed after approval."
        }
        AccessibilityActionPolicy.validateRequest(target)?.let { reason ->
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The target selector was rejected ($reason)."
        }
        val observation = ScreenObservationStore.latest(now)
            ?: return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The requested screen observation is no longer available. Capture the screen again."
        AccessibilityActionPolicy.validateSnapshotTarget(observation, target, now)?.let { reason ->
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: The snapshot-bound target failed validation ($reason)."
        }
        if (pendingApprovedClick != null) {
            return "ACCESSIBILITY_CLICK_NOT_EXECUTED: Another approved click is already waiting for a target app."
        }

        val pending = PendingApprovedClick(
            approvalId = approvalId,
            target = target,
            expectedDispatchEpoch = expectedDispatchEpoch,
            expiresAtElapsedRealtimeMs = expiresAtElapsedRealtimeMs,
        )
        pendingApprovedClick = pending
        pendingClickScheduledGeneration = null

        // Dispatch is deliberately deferred until the approval owner records
        // the queued state and calls activateQueuedClick().

        val expiryDelay = (expiresAtElapsedRealtimeMs - now).coerceAtLeast(1L)
        handler.postDelayed({
            if (pendingApprovedClick === pending &&
                SystemClock.elapsedRealtime() >= pending.expiresAtElapsedRealtimeMs
            ) {
                finishPendingApprovedClick(
                    pending,
                    "ACCESSIBILITY_CLICK_NOT_EXECUTED: The target app did not become active before the approval expired.",
                )
            }
        }, expiryDelay)

        return "ACCESSIBILITY_CLICK_QUEUED: The click is bound to ${target.packageName} / '${target.expectedLabel}'. Switch to that app within 30 seconds; NEXUS will re-resolve the exact control before one click attempt."
    }

    /**
     * Marks a queued click as ready only after the approval/journal owner has
     * durably recorded ACTION_QUEUED_FOR_TARGET. This closes the race where an
     * app switch could otherwise finish before the queued state is persisted.
     */
    /**
     * Returns the identity of an in-memory queued click for Activity recreation.
     * This is only a process-local preservation signal; after process death the
     * AccessibilityService instance is absent and the durable journal reconciles
     * the queued action to OUTCOME_UNKNOWN without replay.
     */
    fun pendingApprovedClickId(): String? = pendingApprovedClick?.approvalId

    fun activateQueuedClick(approvalId: String): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) return false
        val pending = pendingApprovedClick ?: return false
        if (pending.approvalId != approvalId || pending.readyForDispatch) return false
        if (SystemClock.elapsedRealtime() >= pending.expiresAtElapsedRealtimeMs) {
            finishPendingApprovedClick(
                pending,
                "ACCESSIBILITY_CLICK_NOT_EXECUTED: The approved click expired before it was activated.",
            )
            return false
        }
        val gate = ExecutionGate.snapshot()
        if (!gate.canDispatch || gate.dispatchEpoch != pending.expectedDispatchEpoch) {
            finishPendingApprovedClick(
                pending,
                "ACCESSIBILITY_CLICK_NOT_EXECUTED: The device-action session changed before the queued click was activated.",
            )
            return false
        }
        pending.readyForDispatch = true
        val root = rootInActiveWindow
        if (root != null) {
            val activePackage = try {
                root.packageName?.toString().orEmpty()
            } finally {
                root.recycle()
            }
            if (activePackage == pending.target.packageName &&
                pendingClickScheduledGeneration != windowGeneration
            ) {
                val generation = windowGeneration
                pendingClickScheduledGeneration = generation
                handler.postDelayed(
                    { tryDispatchPendingApprovedClick(pending, generation) },
                    CAPTURE_SETTLE_DELAY_MS,
                )
            }
        }
        return true
    }

    /**
     * Attempts dispatch only for the window generation that triggered this
     * callback. A changed window leaves the request waiting for the next target
     * app transition, without attempting a side effect.
     */
    private fun tryDispatchPendingApprovedClick(
        pending: PendingApprovedClick,
        expectedWindowGeneration: Long,
    ): String? {
        if (pendingApprovedClick !== pending || !pending.readyForDispatch) return null
        val now = SystemClock.elapsedRealtime()
        if (now >= pending.expiresAtElapsedRealtimeMs) {
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: The approved click expired before dispatch."
            finishPendingApprovedClick(pending, result)
            return result
        }
        val gateAtEntry = ExecutionGate.snapshot()
        if (!gateAtEntry.canDispatch ||
            gateAtEntry.dispatchEpoch != pending.expectedDispatchEpoch
        ) {
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: The device-action session changed before the target app became active."
            finishPendingApprovedClick(pending, result)
            return result
        }
        if (windowGeneration != expectedWindowGeneration) {
            pendingClickScheduledGeneration = null
            return null
        }

        val originalObservation = ScreenObservationStore.latest(now)
        if (originalObservation == null) {
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: The source screen observation expired before dispatch."
            finishPendingApprovedClick(pending, result)
            return result
        }
        val root = rootInActiveWindow
        if (root == null) {
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: Android did not expose the target app's active accessibility tree."
            finishPendingApprovedClick(pending, result)
            return result
        }
        val activePackage = try {
            root.packageName?.toString().orEmpty()
        } catch (_: RuntimeException) {
            root.recycle()
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: Android's active accessibility window changed during package validation."
            finishPendingApprovedClick(pending, result)
            return result
        }
        if (activePackage != pending.target.packageName) {
            root.recycle()
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: The active window did not belong to the approved target package."
            finishPendingApprovedClick(pending, result)
            return result
        }

        // Re-read the entire bounded visible tree, not just the selected node.
        // This rejects a page that changed while the same button remained at the
        // same location and label.
        val liveCandidates = ArrayList<ScreenNodeCandidate>(ScreenObservationPolicy.MAX_NODES)
        try {
            collectVisibleNodes(root, 0, "0", liveCandidates)
        } catch (_: RuntimeException) {
            liveCandidates.clear()
            root.recycle()
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: The foreground screen changed while its visible tree was being revalidated."
            finishPendingApprovedClick(pending, result)
            return result
        }
        val liveObservation = ScreenObservationPolicy.create(
            packageName = activePackage,
            capturedAtElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            windowGeneration = expectedWindowGeneration,
            candidates = liveCandidates,
        )
        liveCandidates.clear()
        if (!ScreenObservationPolicy.hasSameVisibleLayout(originalObservation, liveObservation)) {
            root.recycle()
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: The visible screen no longer matches the approved observation. Capture a fresh screen and request a new approval."
            finishPendingApprovedClick(pending, result)
            return result
        }

        val targetNode = try {
            resolveNode(root, pending.target.targetKey)
        } catch (_: RuntimeException) {
            null
        } finally {
            root.recycle()
        } ?: run {
            val result = "ACCESSIBILITY_CLICK_NOT_EXECUTED: The exact approved control is no longer present. No fallback target was used."
            finishPendingApprovedClick(pending, result)
            return result
        }

        val result = try {
            val bounds = Rect()
            targetNode.getBoundsInScreen(bounds)
            val editable = targetNode.isEditable
            val password = targetNode.isPassword
            val liveLabel = if (editable || password) {
                ""
            } else {
                semanticActionLabel(targetNode).orEmpty()
            }
            val liveTarget = AccessibilityLiveTarget(
                packageName = activePackage,
                targetKey = pending.target.targetKey,
                label = liveLabel,
                className = targetNode.className?.toString().orEmpty().take(80),
                bounds = ScreenBounds(bounds.left, bounds.top, bounds.right, bounds.bottom),
                isVisible = targetNode.isVisibleToUser,
                isEnabled = targetNode.isEnabled,
                isClickable = targetNode.isClickable,
                isEditable = editable,
                isPassword = password,
                isCheckable = targetNode.isCheckable,
                isChecked = targetNode.isChecked,
                isLongClickable = targetNode.isLongClickable,
            )
            val validation = AccessibilityActionPolicy.validateLiveTarget(
                observation = originalObservation,
                target = pending.target,
                currentPackageName = activePackage,
                currentWindowGeneration = expectedWindowGeneration,
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                live = liveTarget,
                requireSameWindowGeneration = false,
            )
            if (validation != null) {
                "ACCESSIBILITY_CLICK_NOT_EXECUTED: Live target validation failed ($validation). No fallback or retry was attempted."
            } else {
                val gateImmediatelyBeforeAction = ExecutionGate.snapshot()
                if (!gateImmediatelyBeforeAction.canDispatch ||
                    gateImmediatelyBeforeAction.dispatchEpoch != pending.expectedDispatchEpoch ||
                    windowGeneration != expectedWindowGeneration ||
                    SystemClock.elapsedRealtime() >= pending.expiresAtElapsedRealtimeMs
                ) {
                    "ACCESSIBILITY_CLICK_NOT_EXECUTED: The approved window, session or deadline changed immediately before dispatch."
                } else if (targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    "ACCESSIBILITY_CLICK_ACCEPTED_UNVERIFIED: Android accepted ACTION_CLICK for '${pending.target.expectedLabel}' in ${pending.target.packageName}. Re-observe the app to verify the resulting state."
                } else {
                    "ACCESSIBILITY_CLICK_FAILED: Android did not accept ACTION_CLICK for the selected target. No retry was attempted."
                }
            }
        } catch (_: RuntimeException) {
            "ACCESSIBILITY_CLICK_OUTCOME_UNKNOWN: The accessibility node changed during dispatch. Inspect the target app manually; no retry was attempted."
        } finally {
            targetNode.recycle()
        }
        finishPendingApprovedClick(pending, result)
        return result
    }

    private fun finishPendingApprovedClick(
        pending: PendingApprovedClick,
        result: String,
    ) {
        if (pendingApprovedClick !== pending) return
        pendingApprovedClick = null
        pendingClickScheduledGeneration = null
        sendBroadcast(
            Intent(ACTION_CLICK_RESULT)
                .setPackage(packageName)
                .putExtra(EXTRA_CLICK_APPROVAL_ID, pending.approvalId)
                .putExtra(EXTRA_CLICK_RESULT_TEXT, result),
        )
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

    /**
     * Derives a clickable node's accessible label without guessing. A direct
     * text/content-description wins. Otherwise only one unique label from
     * visible, non-editable, non-password, non-clickable descendants is used.
     */
    private fun semanticActionLabel(node: AccessibilityNodeInfo): String? {
        if (node.isEditable || node.isPassword) return null
        val own = ScreenObservationPolicy.sanitizeVisibleLabel(
            node.text?.toString(),
            node.contentDescription?.toString(),
        )
        if (own.isNotBlank()) return own
        if (!node.isClickable) return null

        val labels = LinkedHashSet<String>()
        collectDescendantActionLabels(node, depth = 1, output = labels)
        return ScreenObservationPolicy.selectActionLabel(
            text = null,
            contentDescription = null,
            descendantLabels = labels,
        ).ifBlank { null }
    }

    private fun collectDescendantActionLabels(
        node: AccessibilityNodeInfo,
        depth: Int,
        output: MutableSet<String>,
    ) {
        if (depth > ACTION_LABEL_MAX_DEPTH || output.size > 1 ||
            !node.isVisibleToUser || node.isEditable || node.isPassword ||
            node.isClickable || node.isCheckable || node.isLongClickable
        ) return
        ScreenObservationPolicy.sanitizeVisibleLabel(
            node.text?.toString(),
            node.contentDescription?.toString(),
        ).takeIf { it.isNotBlank() }?.let(output::add)
        if (output.size > 1) return

        val childCount = node.childCount.coerceAtMost(ACTION_LABEL_MAX_CHILDREN)
        for (index in 0 until childCount) {
            if (output.size > 1) return
            val child = node.getChild(index) ?: continue
            try {
                collectDescendantActionLabels(child, depth + 1, output)
            } finally {
                child.recycle()
            }
        }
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
            // Never read editable contents. A clickable container can use one
            // unique visible child label when Android exposes no own label.
            text = if (editable || password) null else semanticActionLabel(node),
            contentDescription = null,
            isPassword = password,
            isEditable = editable,
            isClickable = node.isClickable,
            isFocusable = node.isFocusable,
            isScrollable = node.isScrollable,
            isVisibleToUser = node.isVisibleToUser,
            isCheckable = node.isCheckable,
            isChecked = node.isChecked,
            isLongClickable = node.isLongClickable,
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
        pendingApprovedClick?.let {
            finishPendingApprovedClick(
                it,
                "ACCESSIBILITY_CLICK_NOT_EXECUTED: Accessibility observation was interrupted before dispatch.",
            )
        }
        ScreenObservationStore.markFailure("Accessibility observation interrupted.")
        ExecutionGate.onServiceDisconnected()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        claimedObservation = null
        pendingApprovedClick?.let {
            finishPendingApprovedClick(
                it,
                "ACCESSIBILITY_CLICK_NOT_EXECUTED: The accessibility service disconnected before dispatch.",
            )
        }
        gateSubscription?.close()
        gateSubscription = null
        ScreenObservationStore.markFailure("Accessibility service disconnected; observation was discarded.")
        ExecutionGate.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        pendingApprovedClick?.let {
            finishPendingApprovedClick(
                it,
                "ACCESSIBILITY_CLICK_NOT_EXECUTED: The accessibility service stopped before dispatch.",
            )
        }
        handler.removeCallbacksAndMessages(null)
        gateSubscription?.close()
        gateSubscription = null
        claimedObservation = null
        if (instance === this) instance = null
        ScreenObservationStore.markFailure("Accessibility service stopped; observation was discarded.")
        ExecutionGate.onServiceDisconnected()
        super.onDestroy()
    }

    companion object {
        const val ACTION_CLICK_RESULT = "com.bochishido.nexus.skydive.accessibility.CLICK_RESULT"
        const val EXTRA_CLICK_APPROVAL_ID = "accessibility_click_approval_id"
        const val EXTRA_CLICK_RESULT_TEXT = "accessibility_click_result"
        private const val RAW_NODE_LIMIT = 140
        private const val ACTION_LABEL_MAX_DEPTH = 3
        private const val ACTION_LABEL_MAX_CHILDREN = 16
        private const val CAPTURE_SETTLE_DELAY_MS = 250L
        @Volatile var instance: SkydiveAccessibilityService? = null
            private set
    }
}
