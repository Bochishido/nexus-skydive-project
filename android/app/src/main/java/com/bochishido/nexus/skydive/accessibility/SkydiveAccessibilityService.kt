
package com.bochishido.nexus.skydive.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.bochishido.nexus.skydive.runtime.ExecutionGate

/**
 * Minimal lifecycle-only service bootstrap.
 *
 * This vertical slice intentionally does not inspect AccessibilityNodeInfo,
 * capture screenshots, or dispatch gestures. It reports only connection state.
 */
class SkydiveAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        ExecutionGate.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No screen content, node tree, package name, or input value is read.
    }

    override fun onInterrupt() {
        ExecutionGate.onServiceDisconnected()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        ExecutionGate.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ExecutionGate.onServiceDisconnected()
        super.onDestroy()
    }
}
