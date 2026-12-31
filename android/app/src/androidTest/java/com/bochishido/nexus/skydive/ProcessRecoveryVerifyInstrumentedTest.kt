package com.bochishido.nexus.skydive

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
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
        repeat(attempts) {
            val target = device.findObject(By.text(text))
            if (target != null && target.visibleBounds.height() > 0) return
            scrollContentDown(device)
        }
        val target = device.findObject(By.text(text))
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

    private fun scrollContentUp(device: UiDevice) {
        val x = device.displayWidth / 2
        device.swipe(x, (device.displayHeight * 0.35f).toInt(), x, (device.displayHeight * 0.70f).toInt(), 24)
        device.waitForIdle()
    }

    private fun scrollContentDown(device: UiDevice) {
        val x = device.displayWidth / 2
        device.swipe(x, (device.displayHeight * 0.70f).toInt(), x, (device.displayHeight * 0.35f).toInt(), 24)
        device.waitForIdle()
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
    val textBounds = target.visibleBounds
    check(textBounds.width() > 0 && textBounds.height() > 0) {
        "Target is not visible: $description"
    }
    val centerX = textBounds.centerX()
    val centerY = textBounds.centerY()
    // Compose exposes button labels as non-clickable TextView nodes. Resolve
    // the smallest clickable ancestor that contains the text node and click
    // that control instead of calling UiObject2.click() on the label.
    val clickableControl = device.findObjects(
        By.clickable(true).hasDescendant(textSelector),
    ).asSequence()
        .filter { control ->
            val bounds = control.visibleBounds
            control.isEnabled &&
                bounds.width() > 0 &&
                bounds.height() > 0 &&
                bounds.contains(centerX, centerY)
        }
        .minByOrNull { control ->
            val bounds = control.visibleBounds
            bounds.width().toLong() * bounds.height().toLong()
        }
    when {
        clickableControl != null -> clickableControl.click()
        target.isClickable && target.isEnabled -> target.click()
        else -> check(device.click(centerX, centerY)) {
            "Clickable parent and coordinate tap were unavailable: $description"
        }
    }
    device.waitForIdle()
}
