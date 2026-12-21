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
    fun savedReportAndSafetySessionRecoverAfterExternalProcessRestart() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)

        startApp(appPackage)
        check(waitForAppToBeVisible(appPackage, timeoutMs = 20_000))
        clickVisibleText(device, "Settings")
        scrollUntilVisible(device, "DEVICE SELF-TEST")
        clickVisibleText(device, "DEVICE SELF-TEST")
        waitForVisibleText(device, "Saved report ready", 15_000)
        clickVisibleText(device, "Review and share report")
        waitForVisibleText(device, "Review diagnostic report")
        waitForVisibleTextContaining(device, "schemaVersion")
        captureEvidence(device, context, "08-device-self-test-restored-preview.jpg")
        clickVisibleText(device, "Cancel")

        clickVisibleTextContaining(device, "SAFETY")
        waitForVisibleText(device, "Session is disarmed")
        waitForVisibleText(device, "No pending native task approval")
        captureEvidence(device, context, "11-session-disarmed-after-process-restart.jpg")
    }

    private fun captureEvidence(device: UiDevice, context: android.content.Context, filename: String) {
        val directory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "pec-m1-5",
        )
        check(directory.exists() || directory.mkdirs())
        check(device.takeScreenshot(File(directory, filename)))
    }

    private fun scrollUntilVisible(device: UiDevice, text: String, attempts: Int = 8) {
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

    private fun scrollContentDown(device: UiDevice) {
        val x = device.displayWidth / 2
        device.swipe(
            x,
            (device.displayHeight * 0.70f).toInt(),
            x,
            (device.displayHeight * 0.35f).toInt(),
            24,
        )
        device.waitForIdle()
    }

    private fun clickVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        val target = device.wait(Until.findObject(By.text(text)), timeoutMs)
            ?: error("Visible UI text not found: $text")
        target.click()
        device.waitForIdle()
    }

    private fun clickVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        val target = device.wait(Until.findObject(By.textContains(text)), timeoutMs)
            ?: error("Visible UI text containing '$text' not found")
        target.click()
        device.waitForIdle()
    }

    private fun waitForVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        check(device.wait(Until.hasObject(By.text(text)), timeoutMs)) {
            "Visible UI text did not appear: $text"
        }
    }

    private fun waitForVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        check(device.wait(Until.hasObject(By.textContains(text)), timeoutMs)) {
            "Visible UI text containing '$text' did not appear"
        }
    }
}
