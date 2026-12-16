package com.bochishido.nexus.skydive.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.bochishido.nexus.skydive.runtime.ExecutionGate

/**
 * Minimal lifecycle-only service bootstrap.
 *
 * This first Android slice intentionally does not inspect AccessibilityNodeInfo,
 * capture screenshots, or dispatch gestures. Those capabilities are not declared
 * in the service metadata yet. The service only reports its connection lifecycle
 * to the local safety gate.
 */
class SkydiveAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        ExecutionGate.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No screen content is read or retained in this bootstrap build.
    }

    override fun onInterrupt() {
        ExecutionGate.onServiceDisconnected()
    }

    override fun onDestroy() {
        ExecutionGate.onServiceDisconnected()
        super.onDestroy()
    }
}
