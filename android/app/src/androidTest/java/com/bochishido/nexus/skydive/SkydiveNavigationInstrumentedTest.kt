package com.bochishido.nexus.skydive

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.ResultsReporter
import androidx.test.uiautomator.activeWindow
import androidx.test.uiautomator.takeScreenshot
import androidx.test.uiautomator.textAsString
import androidx.test.uiautomator.waitForStable
import androidx.test.uiautomator.saveToFile
import androidx.test.uiautomator.uiAutomator
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * First real-Android UI qualification slice for the M1.5 self-test bridge.
 *
 * It uses a clean CI emulator and the side-by-side M1.4 debug package. It does
 * not request microphone, camera, Accessibility, network, or model-download
 * permissions. Screenshots are attached to the instrumentation result bundle.
 */
@RunWith(AndroidJUnit4::class)
class SkydiveNavigationInstrumentedTest {
    @Test
    fun appLaunchesAndPrimaryDestinationsRenderWithScreenshots() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val device = UiDevice.getInstance(instrumentation)

        startApp(appPackage)
        check(waitForAppToBeVisible(appPackage, timeoutMs = 20_000))

        val reporter = ResultsReporter("NEXUS Skydive Android 15 navigation")
        val screenshotDirectory = File(
            instrumentation.targetContext.getExternalFilesDir(null) ?: instrumentation.targetContext.filesDir,
            "pec-m1-5",
        )
        check(screenshotDirectory.exists() || screenshotDirectory.mkdirs())

        fun captureEvidence(filename: String, title: String) {
            val resultFile = reporter.addNewFile(filename = filename, title = title)
            device.activeWindow().takeScreenshot().saveToFile(resultFile)
            resultFile.copyTo(File(screenshotDirectory, filename), overwrite = true)
        }

        captureEvidence(
            filename = "00-home.png",
            title = "NEXUS Skydive immediately after Android 15 emulator launch",
        )

        val destinations = listOf("Overview", "Tasks", "Activity", "Settings")
        destinations.forEachIndexed { index, destination ->
            clickVisibleText(device, destination)

            device.waitForIdle()

            captureEvidence(
                filename = "%02d-%s.png".format(index + 1, destination.lowercase()),
                title = "NEXUS Skydive $destination destination on Android 15 emulator",
            )
        }

        // Safety is a dashboard action, not a Settings control. Return to Chat before opening it.
        clickVisibleText(device, "Chat")
        device.waitForIdle()

        clickVisibleTextContaining(device, "SAFETY")
        device.waitForIdle()

        captureEvidence(
            filename = "05-approvals.png",
            title = "NEXUS Skydive Approvals destination opened from Safety",
        )

        reporter.reportToInstrumentation()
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

}
