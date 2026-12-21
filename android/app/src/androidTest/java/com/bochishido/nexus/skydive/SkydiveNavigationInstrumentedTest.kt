package com.bochishido.nexus.skydive

import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Intent
import org.json.JSONObject
import java.security.MessageDigest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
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
            onElement(10_000) {
                textAsString() == destination && isClickable
            }.click()

            onElement(10_000) {
                textAsString() == destination && isSelected
            }.waitForStable()

            captureEvidence(
                filename = "%02d-%s.png".format(index + 1, destination.lowercase()),
                title = "NEXUS Skydive $destination destination on Android 15 emulator",
            )

            if (destination == "Settings") {
                onElement(10_000) {
                    textAsString() == "DEVICE SELF-TEST" && isClickable
                }.click()
                onElement(10_000) {
                    textAsString() == "Run safe device self-test" && isClickable
                }.click()
                onElement(20_000) {
                    textAsString() == "Report ready"
                }.waitForStable()

                // Verify the actual app-private persisted report, schema bound and digest.
                val reportFile = File(
                    instrumentation.targetContext.filesDir,
                    "diagnostics/latest-device-self-test.json",
                )
                check(reportFile.isFile && reportFile.length() in 1L..(32L * 1024L))
                val encodedReport = reportFile.readText()
                val reportRoot = JSONObject(encodedReport)
                val payload = reportRoot.getJSONObject("payload")
                check(payload.getString("schemaVersion") == "nexus-device-self-test/v1")
                val capabilities = payload.getJSONObject("capabilities")
                check(!capabilities.getBoolean("cameraPermissionGranted"))
                check(!capabilities.getBoolean("microphonePermissionGranted"))
                val checkResults = payload.getJSONArray("checks")
                val permissionStatuses = (0 until checkResults.length()).associate { index ->
                    val item = checkResults.getJSONObject(index)
                    item.getString("testId") to item.getString("status")
                }
                check(permissionStatuses["permission.camera_state"] == "BLOCKED")
                check(permissionStatuses["permission.microphone_state"] == "BLOCKED")
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.toString().toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                check(digest == reportRoot.getString("payloadSha256"))

                // Confirm Android exposes at least one text-share handler without sending anything.
                val shareIntent = Intent(Intent.ACTION_SEND).setType("text/plain")
                check(instrumentation.targetContext.packageManager.queryIntentActivities(shareIntent, 0).isNotEmpty())

                onElement(10_000) {
                    textAsString() == "Review and share report" && isClickable
                }.click()
                onElement(10_000) {
                    textAsString() == "Review diagnostic report"
                }.waitForStable()
                onElement(10_000) {
                    (textAsString() ?: "").contains("nexus-device-self-test/v1")
                }.waitForStable()
                captureEvidence(
                    filename = "05-device-self-test-report-preview.png",
                    title = "NEXUS Skydive diagnostic report preview before user-selected sharing",
                )
                onElement(10_000) {
                    textAsString() == "Cancel" && isClickable
                }.click()
                captureEvidence(
                    filename = "06-device-self-test.png",
                    title = "NEXUS Skydive safe device self-test result on Android 15 emulator",
                )
            }
        }

        // Safety is a dashboard action, not a Settings control. Return to Chat before opening it.
        onElement(10_000) {
            textAsString() == "Chat" && isClickable
        }.click()
        onElement(10_000) {
            textAsString() == "Chat" && isSelected
        }.waitForStable()

        onElement(10_000) {
            (textAsString() ?: "").contains("SAFETY") && isClickable
        }.click()
        onElement(10_000) {
            textAsString() == "Approvals" && isSelected
        }.waitForStable()

        captureEvidence(
            filename = "07-approvals.png",
            title = "NEXUS Skydive Approvals destination opened from Safety",
        )

        reporter.reportToInstrumentation()
    }

    @Test
    fun localTaskCanBeDeniedAndEmergencyStopSurvivesProcessRecoverySafely() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val device = UiDevice.getInstance(instrumentation)

        startApp(appPackage)
        check(waitForAppToBeVisible(appPackage, timeoutMs = 20_000))

        onElement(10_000) {
            textAsString() == "Tasks" && isClickable
        }.click()
        device.swipe(540, 1580, 540, 520, 18)
        onElement(15_000) {
            textAsString() == "Create local task proposal" && isClickable
        }.click()
        device.swipe(540, 1580, 540, 520, 18)
        onElement(15_000) {
            textAsString() == "Accept this local task" && isClickable
        }.click()
        device.swipe(540, 1580, 540, 520, 18)
        onElement(15_000) {
            (textAsString() ?: "").startsWith("Request approval for:") && isClickable
        }.click()

        onElement(10_000) {
            (textAsString() ?: "").contains("SAFETY") && isClickable
        }.click()
        onElement(10_000) {
            textAsString() == "Approvals" && isSelected
        }.waitForStable()
        onElement(10_000) {
            textAsString() == "WAITING FOR YOUR DECISION"
        }.waitForStable()
        captureApprovalEvidence(device, instrumentation)

        onElement(10_000) {
            textAsString() == "Deny" && isClickable
        }.click()
        onElement(10_000) {
            textAsString() == "No pending native task approval"
        }.waitForStable()

        onElement(10_000) {
            textAsString() == "Emergency stop" && isClickable
        }.click()
        onElement(10_000) {
            textAsString() == "Emergency stop is active"
        }.waitForStable()
        onElement(5_000) { textAsString() == "STOPPED" }.waitForStable()
        captureApprovalEvidence(device, instrumentation)

        // A fresh app process must return with the device-action session disarmed.
        device.executeShellCommand("am force-stop $appPackage")
        startApp(appPackage)
        check(waitForAppToBeVisible(appPackage, timeoutMs = 20_000))
        onElement(10_000) {
            (textAsString() ?: "").contains("SAFETY") && isClickable
        }.click()
        onElement(10_000) {
            textAsString() == "Session is disarmed"
        }.waitForStable()
        captureApprovalEvidence(device, instrumentation)
    }

    private fun captureApprovalEvidence(device: UiDevice, instrumentation: android.app.Instrumentation) {
        val file = File(
            instrumentation.targetContext.getExternalFilesDir(null) ?: instrumentation.targetContext.filesDir,
            "pec-m1-5",
        )
        check(file.exists() || file.mkdirs())
        device.activeWindow().takeScreenshot().saveToFile(
            File(file, "task-safety-" + System.currentTimeMillis() + ".png"),
        )
    }
}
