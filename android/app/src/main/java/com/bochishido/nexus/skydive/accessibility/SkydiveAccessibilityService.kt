package com.bochishido.nexus.skydive.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.bochishido.nexus.skydive.runtime.ExecutionGate

/** User-initiated one-shot screen observer. No gestures, clicks, typing, or global actions. */
class SkydiveAccessibilityService : AccessibilityService() {
    @Volatile private var windowGeneration = 0L
    @Volatile private var contentRevision = 0L
    @Volatile private var activePackageName: String? = null
    @Volatile private var claimedObservation: ScreenObservationClaim? = null
    private var pendingCaptureRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ExecutionGate.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val observedEvent = event ?: return
        when (observedEvent.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindowChanged(
                observedEvent.packageName?.toString(),
            )
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_CLICKED -> onWindowContentChanged(
                observedEvent.packageName?.toString(),
            )
        }
    }

    private fun onWindowChanged(observedPackageName: String?) {
        windowGeneration = if (windowGeneration == Long.MAX_VALUE) 1L else windowGeneration + 1L
        contentRevision = 0L
        val currentImePackage = currentInputMethodPackageName()
        val candidate = observedPackageName?.trim().orEmpty()
        val isInputMethodWindow = candidate.isNotBlank() && candidate == currentImePackage
        val interruptedClaim = claimedObservation

        // A keyboard is a separate accessibility window. Never let its window
        // consume the user's one-shot request or become the observed app. If it
        // interrupts a selected app's debounce, restore that same request with
        // its original expiry so the next eligible app can claim it.
        activePackageName = candidate.takeIf {
            it.isNotBlank() && !isInputMethodWindow
        }
        pendingCaptureRunnable?.let(handler::removeCallbacks)
        pendingCaptureRunnable = null
        claimedObservation = null
        if (isInputMethodWindow && interruptedClaim != null) {
            ScreenObservationStore.releaseClaimForExcludedWindow(
                interruptedClaim,
                SystemClock.elapsedRealtime(),
            )
        }
        // A window transition invalidates prior model context. The IME-specific
        // release above happens first, so only that still-pending request survives.
        ScreenObservationStore.invalidateForWindowChange()

        if (activePackageName == null) return

        val claim = ScreenObservationStore.claimForExternalWindow(
            candidate,
            packageName,
            SystemClock.elapsedRealtime(),
            windowGeneration,
            contentRevision,
            excludedPackageNames = setOfNotNull(currentImePackage),
        ) ?: return
        claimedObservation = claim
        scheduleClaimedCapture(claim)
    }

    /** Reads the system-selected IME package without relying on installed-IME enumeration. */
    private fun currentInputMethodPackageName(): String? {
        val selectedInputMethodId = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD,
        ) ?: return null
        return ComponentName.unflattenFromString(selectedInputMethodId)
            ?.packageName
            ?.takeIf { it.isNotBlank() }
    }

    private fun onWindowContentChanged(observedPackageName: String?) {
        val candidate = observedPackageName?.trim().orEmpty()
        if (candidate.isBlank() || candidate != activePackageName) return
        if (contentRevision < Long.MAX_VALUE) contentRevision += 1L
        val now = SystemClock.elapsedRealtime()
        val pendingClaim = claimedObservation
        if (
            pendingClaim != null &&
            pendingClaim.packageName == candidate &&
            pendingClaim.windowGeneration == windowGeneration
        ) {
            val refreshed = ScreenObservationStore.refreshPendingClaim(
                pendingClaim,
                contentRevision,
                now,
            )
            if (refreshed != null) {
                claimedObservation = refreshed
                scheduleClaimedCapture(refreshed)
                return
            }
            claimedObservation = null
            pendingCaptureRunnable?.let(handler::removeCallbacks)
            pendingCaptureRunnable = null
        }

        // Once the delayed capture has begun or a snapshot has been published,
        // any content event makes that version ineligible for model context.
        ScreenObservationStore.invalidateForContentChange(candidate, windowGeneration)
    }

    private fun scheduleClaimedCapture(claim: ScreenObservationClaim) {
        pendingCaptureRunnable?.let(handler::removeCallbacks)
        val task = Runnable {
            if (claimedObservation != claim) return@Runnable
            pendingCaptureRunnable = null
            captureClaimedWindow(claim)
        }
        pendingCaptureRunnable = task
        handler.postDelayed(task, CAPTURE_SETTLE_DELAY_MS)
    }

    private fun captureClaimedWindow(claim: ScreenObservationClaim) {
        // A newer request/claim may already have superseded this delayed callback.
        if (claimedObservation != claim) return
        claimedObservation = null

        val captureStartedAt = SystemClock.elapsedRealtime()
        if (!ScreenObservationStore.isClaimActive(claim, captureStartedAt)) return
        if (
            windowGeneration != claim.windowGeneration ||
            contentRevision != claim.contentRevision
        ) {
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

        if (
            windowGeneration != claim.windowGeneration ||
            contentRevision != claim.contentRevision ||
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
            claim.contentRevision,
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
        pendingCaptureRunnable?.let(handler::removeCallbacks)
        pendingCaptureRunnable = null
        claimedObservation = null
        ScreenObservationStore.markFailure("Accessibility observation interrupted.")
        ExecutionGate.onServiceDisconnected()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        pendingCaptureRunnable?.let(handler::removeCallbacks)
        pendingCaptureRunnable = null
        claimedObservation = null
        ScreenObservationStore.markFailure("Accessibility service disconnected; observation was discarded.")
        ExecutionGate.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        pendingCaptureRunnable = null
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
