package com.bochishido.nexus.skydive

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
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
        // Enabled state is checked on the actual Compose Button below, not its label TextView.
        val createTaskBounds = createTaskButton.visibleBounds
        check(createTaskBounds.width() > 0 && createTaskBounds.height() > 0) {
            "Local task creation button is not visible."
        }
        val createParent = device.findObjects(
            By.clickable(true).hasDescendant(By.text("Create local task proposal")),
        ).filter { it.visibleBounds.contains(createTaskBounds.centerX(), createTaskBounds.centerY()) }
            .minByOrNull { it.visibleBounds.width().toLong() * it.visibleBounds.height().toLong() }
        check(createParent != null && createParent.isEnabled) {
            "The actual local-task submit button is not enabled. " +
                "labelEnabled=${createTaskButton.isEnabled}; " +
                "parentEnabled=${createParent?.isEnabled}; " +
                "Visible text=${uiTextSnapshot(device)}"
        }
        check(createTaskButton.isEnabled) { "Local task creation button became disabled before the tap." }
        captureEvidence(device, context, "15-local-task-form-before-create.jpg")
        // Preserve the accessibility hierarchy with the form screenshot so a disabled
        // parent or duplicate label is distinguishable from a failed coordinate tap.
        val formEvidenceDirectory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "pec-m1-5",
        )
        check(formEvidenceDirectory.exists() || formEvidenceDirectory.mkdirs())
        device.dumpWindowHierarchy(File(formEvidenceDirectory, "15-local-task-form-before-create.xml"))
        clickVisibleText(device, "Create local task proposal", 15_000)
        device.waitForIdle()
        // The transition status lives below the creation form in the scrollable Tasks page.
        // Bring it into the viewport before waiting for the Compose accessibility node.
        // The creation status sits immediately below the form. Assert it before any extra scroll.
        waitForVisibleTextContaining(device, "created as PROPOSED", 15_000)
        captureEvidence(device, context, "16-local-task-created-as-proposed.jpg")
        scrollUntilVisible(device, "Accept this local task")
        clickVisibleText(device, "Accept this local task", 15_000)
        // Acceptance is confirmed by the next actionable state, not a transient status sentence.
        // This remains stable if the status text is off-screen or replaced by a later operation.
        scrollUntilVisibleStartingWith(device, "Request approval for:")
        clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
        // The pending-approval card is the durable UI signal and opens the canonical Safety page.
        scrollToTop(device)
        scrollUntilVisible(device, "Review pending approval")
        clickVisibleText(device, "Review pending approval", 15_000)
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
    repeat(8) { scrollPageContainer(device, Direction.UP, 0.65f) }
}

private fun scrollContentUp(device: UiDevice) {
    scrollPageContainer(device, Direction.UP)
}

private fun scrollPageContainer(
    device: UiDevice,
    direction: Direction,
    percent: Float = 0.55f,
) {
    val container = device.findObjects(By.scrollable(true))
        .filter { candidate ->
            val bounds = candidate.visibleBounds
            bounds.width() >= device.displayWidth / 2 &&
                bounds.height() >= device.displayHeight / 3
        }
        .maxByOrNull { candidate ->
            val bounds = candidate.visibleBounds
            bounds.width().toLong() * bounds.height().toLong()
        }
    if (container != null && container.scroll(direction, percent)) {
        device.waitForIdle()
        return
    }
    val x = device.displayWidth / 2
    val startY = if (direction == Direction.DOWN) device.displayHeight * 0.72f else device.displayHeight * 0.36f
    val endY = if (direction == Direction.DOWN) device.displayHeight * 0.36f else device.displayHeight * 0.72f
    device.swipe(x, startY.toInt(), x, endY.toInt(), 36)
    device.waitForIdle()
}

private fun scrollContentDown(device: UiDevice) {
    scrollPageContainer(device, Direction.DOWN)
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

    val selector = By.text(text)
    val target = device.wait(Until.findObject(selector), timeoutMs)
        ?: error("Visible UI text not found: $text | Visible text: ${uiTextSnapshot(device)}")
    clickMatchingControl(device, target, selector, text)
}

private fun clickVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {

    val selector = By.textContains(text)
    val target = device.wait(Until.findObject(selector), timeoutMs)
        ?: error("Visible UI text containing '$text' not found | Visible text: ${uiTextSnapshot(device)}")
    clickMatchingControl(device, target, selector, text)
}

private fun clickVisibleTextStartingWith(device: UiDevice, text: String, timeoutMs: Long = 10_000) {

    val selector = By.textStartsWith(text)
    val target = device.wait(Until.findObject(selector), timeoutMs)
        ?: error("Visible UI text starting with '$text' not found | Visible text: ${uiTextSnapshot(device)}")
    clickMatchingControl(device, target, selector, text)
}
}


private fun clickMatchingControl(
    device: UiDevice,
    target: UiObject2,
    textSelector: BySelector,
    description: String,
) {

    val bounds = target.visibleBounds
    check(bounds.width() > 0 && bounds.height() > 0) {
        "Target is not visible: $description"
    }
    val centerX = bounds.centerX()
    val centerY = bounds.centerY()
    if (target.isClickable && target.isEnabled) {
        target.click()
        device.waitForIdle()
        return
    }

    // Compose labels are often non-clickable TextViews. Find their actual
    // clickable ancestor, including disabled controls, and never treat a
    // screen tap on a disabled button as a successful action.
    val ancestor = device.findObjects(
        By.clickable(true).hasDescendant(textSelector),
    ).asSequence()
        .filter { control ->
            val parentBounds = control.visibleBounds
            parentBounds.width() > 0 &&
                parentBounds.height() > 0 &&
                parentBounds.contains(centerX, centerY)
        }
        .minByOrNull { control ->
            val parentBounds = control.visibleBounds
            parentBounds.width().toLong() * parentBounds.height().toLong()
        }
    check(ancestor != null) {
        "No clickable parent contains '$description'. targetClass=${target.className}; " +
            "targetEnabled=${target.isEnabled}; targetBounds=$bounds; " +
            "Visible text=${clickDiagnosticUiTextSnapshot(device)}"
    }
    check(ancestor.isEnabled) {
        "The actual control for '$description' is disabled. " +
            "controlClass=${ancestor.className}; controlBounds=${ancestor.visibleBounds}; " +
            "targetBounds=$bounds; Visible text=${clickDiagnosticUiTextSnapshot(device)}"
    }
    check(device.click(centerX, centerY)) {
        "Android rejected the coordinate tap for enabled control '$description'."
    }
    device.waitForIdle()

}


private fun clickDiagnosticUiTextSnapshot(device: UiDevice): String =
    device.findObjects(By.clazz("android.widget.TextView"))
        .mapNotNull { node -> node.text?.toString()?.takeIf { it.isNotBlank() } }
        .distinct()
        .take(120)
        .joinToString(" | ")
        .take(6_000)

