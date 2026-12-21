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
        resetSkydiveAppData(device, appPackage)
        startApp(appPackage)
        check(waitForAppToBeVisible(appPackage, timeoutMs = 20_000))

        clickVisibleText(device, "Settings")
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
        scrollContentDown(device)
        scrollUntilVisible(device, "Create local task proposal")
        clickVisibleText(device, "Create local task proposal", 15_000)
        scrollUntilVisibleContaining(device, "created as PROPOSED")
        waitForVisibleTextContaining(device, "created as PROPOSED")
        scrollUntilVisible(device, "Accept this local task")
        clickVisibleText(device, "Accept this local task", 15_000)
        scrollUntilVisibleUpContaining(device, "accepted locally")
        waitForVisibleTextContaining(device, "accepted locally")
        scrollUntilVisibleStartingWith(device, "Request approval for:")
        clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
        scrollUntilVisibleContaining(device, "One-shot approval prepared for")
        waitForVisibleTextContaining(device, "One-shot approval prepared for")
        scrollUntilVisibleUp(device, "NATIVE TASK APPROVAL PENDING")
        waitForVisibleText(device, "NATIVE TASK APPROVAL PENDING")
        scrollUntilVisibleUp(device, "Review pending approval")
        waitForVisibleText(device, "Review pending approval")
        clickVisibleText(device, "Review pending approval")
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

    private fun scrollUntilVisibleContaining(device: UiDevice, text: String, attempts: Int = 12) {
        repeat(attempts) {
            val target = device.findObject(By.textContains(text))
            if (target != null && target.visibleBounds.height() > 0) return
            scrollContentDown(device)
        }
        val target = device.findObject(By.textContains(text))
        check(target != null && target.visibleBounds.height() > 0) {
            "UI text containing '$text' did not become visible after scrolling: $text"
        }
    }

    private fun scrollUntilVisibleStartingWith(device: UiDevice, text: String, attempts: Int = 12) {
        repeat(attempts) {
            val target = device.findObject(By.textStartsWith(text))
            if (target != null && target.visibleBounds.height() > 0) return
            scrollContentDown(device)
        }
        val target = device.findObject(By.textStartsWith(text))
        check(target != null && target.visibleBounds.height() > 0) {
            "UI text did not become visible after scrolling: $text"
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

    private fun scrollUntilVisibleUpContaining(device: UiDevice, text: String, attempts: Int = 12) {
        repeat(attempts) {
            val target = device.findObject(By.textContains(text))
            if (target != null && target.visibleBounds.height() > 0) return
            scrollContentUp(device)
        }
        val target = device.findObject(By.textContains(text))
        check(target != null && target.visibleBounds.height() > 0) {
            "UI text containing '$text' did not become visible after scrolling upward: $text"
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
        target.click()
        device.waitForIdle()
    }

    private fun clickVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        val target = device.wait(Until.findObject(By.textContains(text)), timeoutMs)
            ?: error("Visible UI text containing '$text' not found: $text")
        target.click()
        device.waitForIdle()
    }

    private fun clickVisibleTextStartingWith(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
        val target = device.wait(Until.findObject(By.textStartsWith(text)), timeoutMs)
            ?: error("Visible UI text starting with '$text' not found: $text")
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
            "Visible UI text containing '$text' did not appear: $text"
        }
    }
}
