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
class ProcessRecoveryInstrumentedTest {
    @Test
    fun persistReportAndLeaveOneShotApprovalForExternalProcessRestart() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)

        // Start with fresh task/report state, then preserve it across the explicit
        // external force-stop/relaunch performed by the CI runner.
        SkydiveTestAppLauncher.launch(context, device)

        clickVisibleText(device, "Settings")
        // Settings may restore a previous scroll position after the earlier navigation suite.
        scrollToTop(device)
        scrollUntilVisible(device, "DEVICE SELF-TEST")
        clickVisibleText(device, "DEVICE SELF-TEST")
        clickVisibleText(device, "Run safe device self-test")
        waitForVisibleText(device, "Report ready", 20_000)
        val reportFile = File(context.filesDir, "diagnostics/latest-device-self-test.json")
        check(reportFile.isFile && reportFile.length() in 1L..(32L * 1024L)) {
            "The self-test report was not persisted before process restart."
        }

        clickVisibleText(device, "Tasks")
        waitForVisibleText(device, "Task proposals", 15_000)
        // Do not assume another instrumentation method left Tasks at the top.
        scrollToTop(device)
        scrollUntilVisible(device, "Create local task proposal")
        val createTaskButton = device.wait(
            Until.findObject(By.text("Create local task proposal")),
            15_000,
        ) ?: error("Local task creation button was not present. | Visible text: ${uiTextSnapshot(device)}")
        check(createTaskButton.isEnabled) {
            "Local task creation button is disabled. | Visible text: ${uiTextSnapshot(device)}"
        }
        val createTaskBounds = createTaskButton.visibleBounds
        check(createTaskBounds.width() > 0 && createTaskBounds.height() > 0) {
            "Local task creation button is not visible."
        }
        check(createTaskButton.isEnabled) { "Local task creation button became disabled before the tap." }
        captureEvidence(device, context, "15-local-task-form-before-create.jpg")
        // Use the semantic button accessibility action instead of a screen coordinate.
        createTaskButton.click()
        device.waitForIdle()
        // The transition status lives below the creation form in the scrollable Tasks page.
        // Bring it into the viewport before waiting for the Compose accessibility node.
        // The creation status sits immediately below the form. Assert it before any extra scroll.
        waitForVisibleTextContaining(device, "created as PROPOSED", 15_000)
        captureEvidence(device, context, "16-local-task-created-as-proposed.jpg")
        scrollUntilVisible(device, "Accept this local task")
        clickVisibleText(device, "Accept this local task", 15_000)
        waitForVisibleTextContaining(device, "accepted locally", 15_000)
        scrollUntilVisibleUpContaining(device, "accepted locally")
        scrollUntilVisibleStartingWith(device, "Request approval for:")
        clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
        // Approval status lives above the task list; return to the top before asserting it.
        scrollToTop(device)
        waitForVisibleTextContaining(device, "One-shot approval prepared for", 15_000)
        // Use the fixed bottom navigation to avoid spending the short approval TTL
        // on repeated full-screen swipes before the process-restart checkpoint.
        clickVisibleText(device, "Chat")
        clickVisibleTextContaining(device, "SAFETY")
        waitForVisibleText(device, "Approvals")
        scrollUntilVisible(device, "WAITING FOR YOUR DECISION", attempts = 16)
        waitForVisibleText(device, "WAITING FOR YOUR DECISION")
        captureEvidence(device, context, "12-pending-approval-before-external-process-restart.jpg")

        // The instrumentation process must end normally. The CI shell runner
        // terminates and relaunches the app between this suite and verification.
        check(reportFile.isFile && reportFile.length() > 0L)
    }

    private fun captureEvidence(device: UiDevice, context: android.content.Context, filename: String) {
        val directory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "pec-m1-5",
        )
        check(directory.exists() || directory.mkdirs())
        check(device.takeScreenshot(File(directory, filename)))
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

    // Prefer the Android accessibility action on the semantic button node.
    // A coordinate tap can land under the fixed bottom NavigationBar when only
    // a small part of a long-page button is currently visible.
    val accessibilityClick = runCatching { target.click() }.isSuccess
    if (!accessibilityClick) {
        val refreshed = target.visibleBounds
        check(refreshed.width() > 0 && refreshed.height() > 0) { "Target is not visible: $text" }
        check(device.click(refreshed.centerX(), refreshed.centerY())) {
            "Accessibility and coordinate clicks were rejected: $text"
        }
    }
    device.waitForIdle()
}
}
