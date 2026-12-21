package com.bochishido.nexus.skydive

import android.Manifest
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.uiAutomator
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class PermissionDeniedInstrumentedTest {
    @Test
    fun microphoneAndCameraDenialRemainFailClosedAndAreReportedAsBlocked() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val appPackage = context.packageName
        val device = UiDevice.getInstance(instrumentation)

        startApp(appPackage)
        check(waitForAppToBeVisible(appPackage, timeoutMs = 20_000))
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
        check(context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)

        scrollUntilVisible(device, "Listen")
        clickVisibleText(device, "Listen")
        clickSystemPermissionDeny(device)
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
        clickVisibleText(device, "Overview")
        // Wait for the destination's own content, not merely the persistent nav label.
        waitForVisibleText(device, "System overview")
        scrollUntilVisibleContaining(device, "Microphone permission denied")
        waitForVisibleTextContaining(device, "Microphone permission denied")
        waitForVisibleText(device, "MIC OFF")
        captureEvidence(device, context, "15-microphone-permission-denied.jpg")

        clickVisibleText(device, "Chat")
        clickVisibleText(device, "Camera")
        clickSystemPermissionDeny(device)
        waitForVisibleText(device, "System overview")
        scrollUntilVisibleContaining(device, "Camera permission denied")
        waitForVisibleTextContaining(device, "Camera permission denied")
        check(context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
        captureEvidence(device, context, "16-camera-permission-denied.jpg")

        clickVisibleText(device, "Settings")
        scrollUntilVisible(device, "DEVICE SELF-TEST")
        clickVisibleText(device, "DEVICE SELF-TEST")
        clickVisibleText(device, "Run safe device self-test")
        waitForVisibleText(device, "Report ready", 20_000)

        val reportFile = File(context.filesDir, "diagnostics/latest-device-self-test.json")
        check(reportFile.isFile && reportFile.length() in 1L..(32L * 1024L))
        val report = JSONObject(reportFile.readText())
        val payload = report.getJSONObject("payload")
        val capabilities = payload.getJSONObject("capabilities")
        check(!capabilities.getBoolean("cameraPermissionGranted"))
        check(!capabilities.getBoolean("microphonePermissionGranted"))
        val statuses = (0 until payload.getJSONArray("checks").length()).associate { index ->
            val item = payload.getJSONArray("checks").getJSONObject(index)
            item.getString("testId") to item.getString("status")
        }
        check(statuses["permission.camera_state"] == "BLOCKED")
        check(statuses["permission.microphone_state"] == "BLOCKED")
        captureEvidence(device, context, "17-self-test-records-denied-permissions.jpg")
    }

    private fun clickSystemPermissionDeny(device: UiDevice) {
        // Android 15 renders this label with a typographic apostrophe ("Don’t allow")
        // on the API 35 Google APIs emulator; accept either Unicode spelling.
        val denyPattern = Pattern.compile("(?i).*don['’]?t\\s+allow.*")
        val deny = device.wait(Until.findObject(By.text(denyPattern)), 15_000)
            ?: error("Android runtime permission dialog did not expose its Don't allow action.")
        deny.click()
        device.waitForIdle()
    }

        private fun scrollUntilVisible(device: UiDevice, text: String, attempts: Int = 24) {
        fun targetVisible() = device.findObject(By.text(text))?.visibleBounds?.height()?.let { it > 0 } == true
        if (targetVisible()) return
        // Settings and Overview share the root scroll container; navigation can retain
        // the prior offset. Search from a known edge instead of assuming the top.
        repeat(18) { scrollContentUp(device) }
        repeat(attempts) {
            if (targetVisible()) return
            scrollContentDown(device)
        }
        check(targetVisible()) { "UI text did not become visible after bidirectional search: $text" }
    }

    private fun scrollUntilVisibleContaining(device: UiDevice, text: String, attempts: Int = 24) {
        fun targetVisible() = device.findObject(By.textContains(text))?.visibleBounds?.height()?.let { it > 0 } == true
        if (targetVisible()) return
        repeat(18) { scrollContentUp(device) }
        repeat(attempts) {
            if (targetVisible()) return
            scrollContentDown(device)
        }
        check(targetVisible()) { "UI text containing '$text' did not become visible after bidirectional search" }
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

    private fun captureEvidence(device: UiDevice, context: android.content.Context, filename: String) {
        val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, "pec-m1-5")
        check(directory.exists() || directory.mkdirs())
        check(device.takeScreenshot(File(directory, filename)))
    }
}
