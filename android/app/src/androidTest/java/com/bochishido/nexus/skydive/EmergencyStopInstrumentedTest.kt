package com.bochishido.nexus.skydive

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.uiAutomator
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EmergencyStopInstrumentedTest {
    @Test
    fun emergencyStopRevokesPendingApprovalBeforeAnyDispatch() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val device = UiDevice.getInstance(instrumentation)

        SkydiveTestAppLauncher.launch(instrumentation.targetContext, device)
        clickVisibleText(device, "Tasks")
        waitForVisibleText(device, "Task proposals")
        // A prior test may have left this remember-saveable scroll page mid-list.
        // Normalize to the top before looking for the proposal form.
        scrollToTop(device)
        scrollUntilVisible(device, "Create local task proposal")
        clickVisibleText(device, "Create local task proposal", 15_000)
        // Capture the actual post-action state before waiting on its accessibility text.
        captureEvidence(device, instrumentation, "10-local-task-create-result.jpg")
        // Wait for each durable task transition before interacting with its next control.
        // The same sequence is covered by the passing navigation approval scenario.
        // The creation status is already below the form. Wait before scrolling so the test does not swipe past it.
        waitForVisibleTextContaining(device, "created as PROPOSED", 15_000)
        scrollUntilVisible(device, "Accept this local task")
        clickVisibleText(device, "Accept this local task", 15_000)
        waitForVisibleTextContaining(device, "accepted locally", 15_000)
        scrollUntilVisibleUpContaining(device, "accepted locally")
        scrollUntilVisibleStartingWith(device, "Request approval for:")
        clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
        // Approval status lives above the long task list; return to the top before asserting it.
        scrollToTop(device)
        waitForVisibleTextContaining(device, "One-shot approval prepared for", 15_000)
        // Reach Approvals through the fixed bottom navigation. Avoid six slow swipes
        // here: the one-shot capability intentionally expires after 30 seconds.
        clickVisibleText(device, "Chat")
        clickVisibleTextContaining(device, "SAFETY")
        waitForVisibleText(device, "Approvals")
        scrollUntilVisible(device, "WAITING FOR YOUR DECISION", attempts = 16)
        waitForVisibleText(device, "WAITING FOR YOUR DECISION")
        captureEvidence(device, instrumentation, "10-pending-approval-before-emergency-stop.jpg")

        scrollUntilVisibleUp(device, "Emergency stop")
        clickVisibleText(device, "Emergency stop")
        scrollUntilVisibleUp(device, "Emergency stop is active")
        waitForVisibleText(device, "Emergency stop is active")
        waitForVisibleText(device, "STOPPED")
        captureEvidence(device, instrumentation, "11-emergency-stop-session-disarmed.jpg")

        scrollUntilVisible(device, "No pending native task approval")
        waitForVisibleText(device, "No pending native task approval")
        check(device.findObject(By.text("WAITING FOR YOUR DECISION")) == null) {
            "Emergency stop did not revoke the pending approval from the Approvals UI."
        }
        captureEvidence(device, instrumentation, "11-emergency-stop-revoked-approval.jpg")
    }

        
private fun scrollUntilVisible(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = device.findObject(By.text(text))?.visibleBounds?.height()?.let { it > 0 } == true
    if (visible()) return
    repeat(attempts) {
        scrollContentDown(device)
        if (visible()) return
    }
    error("UI text did not become visible while scrolling down: $text | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleContaining(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = device.findObject(By.textContains(text))?.visibleBounds?.height()?.let { it > 0 } == true
    if (visible()) return
    repeat(attempts) {
        scrollContentDown(device)
        if (visible()) return
    }
    error("UI text containing '$text' did not become visible while scrolling down | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleStartingWith(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = device.findObject(By.textStartsWith(text))?.visibleBounds?.height()?.let { it > 0 } == true
    if (visible()) return
    repeat(attempts) {
        scrollContentDown(device)
        if (visible()) return
    }
    error("UI text starting with '$text' did not become visible while scrolling down | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleUp(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = device.findObject(By.text(text))?.visibleBounds?.height()?.let { it > 0 } == true
    if (visible()) return
    repeat(attempts) {
        scrollContentUp(device)
        if (visible()) return
    }
    error("UI text did not become visible while scrolling up: $text | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleUpContaining(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = device.findObject(By.textContains(text))?.visibleBounds?.height()?.let { it > 0 } == true
    if (visible()) return
    repeat(attempts) {
        scrollContentUp(device)
        if (visible()) return
    }
    error("UI text containing '$text' did not become visible while scrolling up | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollToTop(device: UiDevice) {
    val x = device.displayWidth / 2
    val startY = (device.displayHeight * 0.28f).toInt()
    val endY = (device.displayHeight * 0.82f).toInt()
    repeat(6) {
        device.swipe(x, startY, x, endY, 12)
        device.waitForIdle()
    }
}

private fun scrollContentUp(device: UiDevice) {
    val x = device.displayWidth / 2
    device.swipe(x, (device.displayHeight * 0.57f).toInt(), x, (device.displayHeight * 0.70f).toInt(), 12)
    device.waitForIdle()
}

private fun scrollContentDown(device: UiDevice) {
    val x = device.displayWidth / 2
    device.swipe(x, (device.displayHeight * 0.70f).toInt(), x, (device.displayHeight * 0.57f).toInt(), 12)
    device.waitForIdle()
}

private fun waitForVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
    check(device.wait(Until.hasObject(By.text(text)), timeoutMs)) {
        "Visible UI text did not appear: $text | Visible text: ${uiTextSnapshot(device)}"
    }
}

private fun waitForVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
    check(device.wait(Until.hasObject(By.textContains(text)), timeoutMs)) {
        "Visible UI text containing '$text' did not appear | Visible text: ${uiTextSnapshot(device)}"
    }
}

private fun uiTextSnapshot(device: UiDevice): String =
    device.findObjects(By.clazz("android.widget.TextView"))
        .mapNotNull { it.text?.takeIf(String::isNotBlank) }
        .distinct()
        .take(120)
        .joinToString(" | ")
        .take(6_000)

private fun clickVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
    val target = device.wait(Until.findObject(By.text(text)), timeoutMs)
        ?: error("Visible UI text not found: $text | Visible text: ${uiTextSnapshot(device)}")
    val bounds = target.visibleBounds
    check(bounds.width() > 0 && bounds.height() > 0) { "Target is not visible: $text" }
    // Trigger the exact semantic control. Fall back to coordinates only if the
    // accessibility action itself is unavailable.
    if (runCatching { target.click() }.isFailure) {
        val refreshed = target.visibleBounds
        check(refreshed.width() > 0 && refreshed.height() > 0) { "Target is not visible: $text" }
        check(device.click(refreshed.centerX(), refreshed.centerY())) {
            "Accessibility and coordinate clicks were rejected: $text"
        }
    }
    device.waitForIdle()
}

private fun clickVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
    val target = device.wait(Until.findObject(By.textContains(text)), timeoutMs)
        ?: error("Visible UI text containing '$text' not found")
    val bounds = target.visibleBounds
    check(bounds.width() > 0 && bounds.height() > 0) { "Target is not visible: $text" }
    check(device.click(bounds.centerX(), bounds.centerY())) { "Coordinate tap was rejected: $text" }
    device.waitForIdle()
}

private fun clickVisibleTextStartingWith(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
    val target = device.wait(Until.findObject(By.textStartsWith(text)), timeoutMs)
        ?: error("Visible UI text starting with '$text' not found")
    val bounds = target.visibleBounds
    check(bounds.width() > 0 && bounds.height() > 0) { "Target is not visible: $text" }
    if (runCatching { target.click() }.isFailure) {
        val refreshed = target.visibleBounds
        check(refreshed.width() > 0 && refreshed.height() > 0) { "Target is not visible: $text" }
        check(device.click(refreshed.centerX(), refreshed.centerY())) {
            "Accessibility and coordinate clicks were rejected: $text"
        }
    }
    device.waitForIdle()
}
private fun captureEvidence(
    device: UiDevice,
    instrumentation: android.app.Instrumentation,
    filename: String,
) {
    val directory = File(
        instrumentation.targetContext.getExternalFilesDir(null)
            ?: instrumentation.targetContext.filesDir,
        "pec-m1-5",
    )
    check(directory.exists() || directory.mkdirs())
    check(device.takeScreenshot(File(directory, filename)))
}
}
