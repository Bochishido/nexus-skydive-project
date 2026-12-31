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
        scrollReportPreviewUntilVisible(device, "DEVICE")
        waitForVisibleText(device, "DEVICE")
        captureEvidence(device, context, "13-device-self-test-report-restored-after-process-restart.jpg")
        scrollReportPreviewUntilVisible(device, "CAPABILITIES")
        waitForVisibleText(device, "CAPABILITIES")
        scrollReportPreviewUntilVisible(device, "CHECK RESULTS")
        waitForVisibleText(device, "CHECK RESULTS")
        scrollReportPreviewUntilVisible(device, "LIMITATIONS")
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
        check(target != null && target.visibleBounds.height() > 0) {
            "UI text did not become visible after scrolling: $text"
        }
    }

    /**
     * Scroll the diagnostic preview itself. A full-screen swipe starts below
     * this AlertDialog's scroll viewport on common API 35 emulator sizes and
     * silently scrolls the page behind the dialog instead.
     */
    private fun scrollReportPreviewUntilVisible(device: UiDevice, text: String, attempts: Int = 12) {
        repeat(attempts) {
            val target = device.findObject(By.text(text))
            if (target != null && target.visibleBounds.height() > 0) return
            val title = device.findObject(By.text("Review diagnostic report"))
                ?: error("Diagnostic report title disappeared before '$text' became visible.")
            val cancel = device.findObject(By.text("Cancel"))
                ?: error("Diagnostic report controls disappeared before '$text' became visible.")
            val titleBounds = title.visibleBounds
            val cancelBounds = cancel.visibleBounds
            val height = device.displayHeight
            val topMargin = (height * 0.035f).toInt().coerceAtLeast(24)
            val bottomMargin = (height * 0.08f).toInt().coerceAtLeast(48)
            val swipeEndY = titleBounds.bottom + topMargin
            val swipeStartY = cancelBounds.top - bottomMargin
            check(swipeStartY > swipeEndY + 120) {
                "Could not determine the report preview scroll viewport for '$text'. " +
                    "Title=$titleBounds Cancel=$cancelBounds"
            }
            check(device.swipe(
                device.displayWidth / 2,
                swipeStartY,
                device.displayWidth / 2,
                swipeEndY,
                24,
            )) { "The diagnostic report preview rejected the scroll gesture for '$text'." }
            device.waitForIdle()
        }
        val target = device.findObject(By.text(text))
        check(target != null && target.visibleBounds.height() > 0) {
            "UI text did not become visible inside the diagnostic report preview: $text"
        }
    }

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
