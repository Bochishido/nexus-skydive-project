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

        startApp(appPackage)
        check(waitForAppToBeVisible(appPackage, timeoutMs = 20_000))
        clickVisibleText(device, "Tasks")
        scrollUntilVisible(device, "Create local task proposal")
        clickVisibleText(device, "Create local task proposal", 15_000)
        // Wait for each durable task transition before interacting with its next control.
        // The same sequence is covered by the passing navigation approval scenario.
        scrollUntilVisibleContaining(device, "created as PROPOSED")
        waitForVisibleTextContaining(device, "created as PROPOSED")
        scrollUntilVisible(device, "Accept this local task")
        clickVisibleText(device, "Accept this local task", 15_000)
        scrollUntilVisibleUpContaining(device, "accepted locally")
        waitForVisibleTextContaining(device, "accepted locally")
        scrollUntilVisibleStartingWith(device, "Request approval for:")
        clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
        scrollUntilVisibleUpContaining(device, "One-shot approval prepared for")
        waitForVisibleTextContaining(device, "One-shot approval prepared for")
        scrollUntilVisibleUp(device, "NATIVE TASK APPROVAL PENDING")
        waitForVisibleText(device, "NATIVE TASK APPROVAL PENDING")
        // This user-facing action is the visible proof that a one-shot approval exists.
        scrollUntilVisibleUp(device, "Review pending approval")
        waitForVisibleText(device, "Review pending approval")
        clickVisibleText(device, "Review pending approval")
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

        private fun scrollUntilVisible(device: UiDevice, text: String, attempts: Int = 24) {
        fun targetVisible() = device.findObject(By.text(text))?.visibleBounds?.height()?.let { it > 0 } == true
        if (targetVisible()) return
        repeat(18) { scrollContentUp(device) }
        repeat(attempts) {
            if (targetVisible()) return
            scrollContentDown(device)
        }
        check(targetVisible()) { "UI text did not become visible after bidirectional search: $text | Visible text: ${uiTextSnapshot(device)}" }
    }

    private fun scrollUntilVisibleContaining(device: UiDevice, text: String, attempts: Int = 24) {
        fun targetVisible() = device.findObject(By.textContains(text))?.visibleBounds?.height()?.let { it > 0 } == true
        if (targetVisible()) return
        repeat(18) { scrollContentUp(device) }
        repeat(attempts) {
            if (targetVisible()) return
            scrollContentDown(device)
        }
        check(targetVisible()) { "UI text containing '$text' did not become visible after bidirectional search: $text | Visible text: ${uiTextSnapshot(device)}" }
    }

    private fun scrollUntilVisibleStartingWith(device: UiDevice, text: String, attempts: Int = 24) {
        fun targetVisible() = device.findObject(By.textStartsWith(text))?.visibleBounds?.height()?.let { it > 0 } == true
        if (targetVisible()) return
        repeat(18) { scrollContentUp(device) }
        repeat(attempts) {
            if (targetVisible()) return
            scrollContentDown(device)
        }
        check(targetVisible()) { "UI text starting with '$text' did not become visible after bidirectional search: $text | Visible text: ${uiTextSnapshot(device)}" }
    }

    private fun scrollUntilVisibleUpContaining(device: UiDevice, text: String, attempts: Int = 24) {
        fun targetVisible() = device.findObject(By.textContains(text))?.visibleBounds?.height()?.let { it > 0 } == true
        if (targetVisible()) return
        repeat(18) { scrollContentDown(device) }
        repeat(attempts) {
            if (targetVisible()) return
            scrollContentUp(device)
        }
        check(targetVisible()) { "UI text containing '$text' did not become visible after reverse bidirectional search: $text | Visible text: ${uiTextSnapshot(device)}" }
    }

    private fun scrollUntilVisibleUp(device: UiDevice, text: String, attempts: Int = 24) {
        fun targetVisible() = device.findObject(By.text(text))?.visibleBounds?.height()?.let { it > 0 } == true
        if (targetVisible()) return
        repeat(18) { scrollContentDown(device) }
        repeat(attempts) {
            if (targetVisible()) return
            scrollContentUp(device)
        }
        check(targetVisible()) { "UI text did not become visible after reverse bidirectional search: $text | Visible text: ${uiTextSnapshot(device)}" }
    }

    private fun scrollContentDown(device: UiDevice) {
        val x = device.displayWidth / 2
        device.swipe(x, (device.displayHeight * 0.70f).toInt(), x, (device.displayHeight * 0.35f).toInt(), 24)
        device.waitForIdle()
    }

    private fun scrollContentUp(device: UiDevice) {
        val x = device.displayWidth / 2
        device.swipe(x, (device.displayHeight * 0.35f).toInt(), x, (device.displayHeight * 0.70f).toInt(), 24)
        device.waitForIdle()
    }

private fun uiTextSnapshot(device: UiDevice): String =
    device.findObjects(By.clazz("android.widget.TextView"))
        .mapNotNull { it.text?.toString()?.takeIf(String::isNotBlank) }
        .distinct()
        .take(120)
        .joinToString(" | ")
        .take(6_000)

private fun clickVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        val target = device.wait(Until.findObject(By.text(text)), timeoutMs)
            ?: error("Visible UI text not found: $text")
        val bounds = target.visibleBounds
    check(bounds.width() > 0 && bounds.height() > 0) { "Target is not visible: $text" }
    check(device.click(bounds.centerX(), bounds.centerY())) { "Coordinate tap was rejected: $text" }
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
    check(device.click(bounds.centerX(), bounds.centerY())) { "Coordinate tap was rejected: $text" }
        device.waitForIdle()
    }

    private fun waitForVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        check(device.wait(Until.hasObject(By.textContains(text)), timeoutMs)) {
            "Visible UI text containing '$text' did not appear"
        }
    }

    private fun waitForVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        check(device.wait(Until.hasObject(By.text(text)), timeoutMs)) {
            "Visible UI text did not appear: $text"
        }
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
