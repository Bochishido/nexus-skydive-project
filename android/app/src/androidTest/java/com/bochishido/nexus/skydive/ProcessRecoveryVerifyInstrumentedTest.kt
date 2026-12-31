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
class ProcessRecoveryVerifyInstrumentedTest {
    @Test
    fun restoredReportIsReadableAndPreRestartApprovalIsRevoked() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)

        SkydiveTestAppLauncher.launch(context, device)

        clickVisibleText(device, "Settings")
        scrollUntilVisible(device, "DEVICE SELF-TEST")
        clickVisibleText(device, "DEVICE SELF-TEST")
        waitForVisibleText(device, "Saved report ready", 20_000)
        val reportFile = File(context.filesDir, "diagnostics/latest-device-self-test.json")
        check(reportFile.isFile && reportFile.length() in 1L..(32L * 1024L))
        scrollUntilVisible(device, "Review and share report")
        clickVisibleText(device, "Review and share report")
        waitForVisibleText(device, "Review diagnostic report")
        waitForVisibleText(device, "APP & BUILD")
        // The report preview is scrollable; require the DEVICE section to enter the viewport.
        scrollUntilVisible(device, "DEVICE")
        waitForVisibleText(device, "DEVICE")
        captureEvidence(device, context, "13-device-self-test-report-restored-after-process-restart.jpg")
        scrollUntilVisible(device, "CAPABILITIES")
        waitForVisibleText(device, "CAPABILITIES")
        scrollUntilVisible(device, "CHECK RESULTS")
        waitForVisibleText(device, "CHECK RESULTS")
        scrollUntilVisible(device, "LIMITATIONS")
        waitForVisibleText(device, "LIMITATIONS")
        check(device.findObject(By.textContains("schemaVersion")) == null) {
            "The restored diagnostic preview must show structured sections, not raw JSON."
        }
        clickVisibleText(device, "Cancel")

        clickVisibleTextContaining(device, "SAFETY")
        scrollUntilVisibleUp(device, "Emergency stop is active")
        waitForVisibleText(device, "Emergency stop is active")
        waitForVisibleText(device, "STOPPED")
        scrollUntilVisible(device, "No pending native task approval")
        waitForVisibleText(device, "No pending native task approval")
        check(device.findObject(By.text("WAITING FOR YOUR DECISION")) == null) {
            "A pre-restart task approval survived into the new process."
        }
        captureEvidence(device, context, "14-no-pending-approval-after-process-restart.jpg")
    }

    private fun captureEvidence(device: UiDevice, context: android.content.Context, filename: String) {
        val directory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "pec-m1-5",
        )
        check(directory.exists() || directory.mkdirs())
        check(device.takeScreenshot(File(directory, filename)))
    }

    private fun scrollUntilVisible(device: UiDevice, text: String, attempts: Int = 12) {

    val selector = By.text(text)
    repeat(attempts) {
        val target = device.findObject(selector)
        if (target != null && target.visibleBounds.height() > 0) return
        val container = device.findObjects(By.scrollable(true).hasDescendant(selector))
            .filter { it.visibleBounds.width() > 0 && it.visibleBounds.height() > 0 }
            .minByOrNull { it.visibleBounds.width().toLong() * it.visibleBounds.height().toLong() }
        if (container != null && container.scroll(Direction.DOWN, 0.55f)) {
            device.waitForIdle()
        } else {
            scrollContentDown(device)
        }
    }
    val target = device.findObject(selector)
    val visible = target != null && target.visibleBounds.height() > 0
    if (!visible) captureScrollFailureEvidence(device, text)
    check(visible) {
        "UI text did not become visible after scrolling: $text | " +
            "Display=${device.displayWidth}x${device.displayHeight} | " +
            "Visible text=${uiTextSnapshot(device)}"
    }

}


    private fun captureScrollFailureEvidence(device: UiDevice, section: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, "pec-m1-5")
        runCatching {
            if (!directory.exists()) directory.mkdirs()
            val label = section.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
            device.takeScreenshot(File(directory, "debug-report-scroll-$label.jpg"))
            device.dumpWindowHierarchy(File(directory, "debug-report-scroll-$label.xml"))
        }
    }

    private fun uiTextSnapshot(device: UiDevice): String =
        device.findObjects(By.clazz("android.widget.TextView"))
            .mapNotNull { it.text?.takeIf(String::isNotBlank) }
            .distinct()
            .take(80)
            .joinToString(" | ")
            .take(4_000)

    private fun scrollUntilVisibleUp(device: UiDevice, text: String, attempts: Int = 12) {
        repeat(attempts) {
            val target = device.findObject(By.text(text))
            if (target != null && target.visibleBounds.height() > 0) return
            scrollContentUp(device)
        }
        val target = device.findObject(By.text(text))
        check(target != null && target.visibleBounds.height() > 0) {
            "UI text did not become visible after scrolling upward: $text"
        }
    }

    private fun scrollScrollableContainer(device: UiDevice, direction: Direction) {
    val container = device.findObjects(By.scrollable(true))
        .filter { it.visibleBounds.width() >= device.displayWidth / 2 && it.visibleBounds.height() >= device.displayHeight / 3 }
        .minByOrNull { it.visibleBounds.width().toLong() * it.visibleBounds.height().toLong() }
    if (container != null && container.scroll(direction, 0.55f)) {
        device.waitForIdle()
    } else {
        val x = device.displayWidth / 2
        val startY = if (direction == Direction.DOWN) device.displayHeight * 0.72f else device.displayHeight * 0.36f
        val endY = if (direction == Direction.DOWN) device.displayHeight * 0.36f else device.displayHeight * 0.72f
        device.swipe(x, startY.toInt(), x, endY.toInt(), 36)
        device.waitForIdle()
    }
}

private fun scrollContentUp(device: UiDevice) {
    scrollScrollableContainer(device, Direction.UP)
}

    private fun scrollContentDown(device: UiDevice) {
    scrollScrollableContainer(device, Direction.DOWN)
}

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

    private fun waitForVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        check(device.wait(Until.hasObject(By.text(text)), timeoutMs)) {
            "Visible UI text did not appear: $text"
        }
    }

    private fun waitForVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        check(device.wait(Until.hasObject(By.textContains(text)), timeoutMs)) {
            "Visible UI text containing '$text' did not appear: $text"
        }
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

