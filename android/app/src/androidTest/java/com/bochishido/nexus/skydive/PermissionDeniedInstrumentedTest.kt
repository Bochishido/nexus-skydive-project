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

        SkydiveTestAppLauncher.launch(context, device)
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
        check(context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)

        scrollToTop(device)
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
        waitForVisibleText(device, "Microphone idle")
        captureEvidence(device, context, "15-microphone-permission-denied.jpg")

        clickVisibleText(device, "Chat")
        // Reset the app scroll before opening the system-owned permission sheet.
        scrollToTop(device)
        clickVisibleText(device, "Camera")
        clickSystemPermissionDeny(device)
        waitForVisibleText(device, "System overview")
        scrollUntilVisibleContaining(device, "Camera permission denied")
        waitForVisibleTextContaining(device, "Camera permission denied")
        check(context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
        captureEvidence(device, context, "16-camera-permission-denied.jpg")

        clickVisibleText(device, "Settings")
        // Settings may restore a scroll offset left by previous instrumentation screens.
        // Always begin from the top before searching for the self-test section.
        scrollToTop(device)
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
        val denySelector = By.text(Pattern.compile("(?i).*don['’]?t\\s+allow.*"))
        val deny = device.wait(Until.findObject(denySelector), 15_000)
            ?: error("Android runtime permission dialog did not expose its Don't allow action.")
        deny.click()
        device.waitForIdle()

        // Do not assume UiObject2.click() dismissed the system-owned sheet. A
        // following assertion must not race the still-visible permission dialog.
        val dismissed = device.wait(Until.gone(denySelector), 5_000) == true
        check(dismissed) {
            "Android permission denial action was tapped but the dialog remained visible. " +
                "Visible text: ${uiTextSnapshot(device)}"
        }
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
private fun captureEvidence(device: UiDevice, context: android.content.Context, filename: String) {
    val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, "pec-m1-5")
    check(directory.exists() || directory.mkdirs())
    check(device.takeScreenshot(File(directory, filename)))
}
}
