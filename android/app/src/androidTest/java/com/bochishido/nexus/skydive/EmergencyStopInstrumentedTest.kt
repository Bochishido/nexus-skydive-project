package com.bochishido.nexus.skydive

import android.Manifest
import android.app.UiAutomation
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityManager
import android.provider.Settings
import com.bochishido.nexus.skydive.accessibility.SkydiveAccessibilityService
import com.bochishido.nexus.skydive.runtime.ExecutionGate

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EmergencyStopInstrumentedTest {
    @Test
    fun emergencyStopRevokesPendingApprovalBeforeAnyDispatch() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val configurator = Configurator.getInstance()
        val originalUiAutomationFlags = configurator.getUiAutomationFlags()
        val testUiAutomationFlags = originalUiAutomationFlags or
            UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        val uiAutomation: UiAutomation
        configurator.setUiAutomationFlags(testUiAutomationFlags)
        uiAutomation = checkNotNull(instrumentation.getUiAutomation(testUiAutomationFlags)) {
            "UiAutomation could not connect with AccessibilityServices unsuppressed."
        }

        val resolver = instrumentation.targetContext.contentResolver
        var previousEnabledServices: String? = null
        var previousAccessibilityEnabled: String? = null
        var previousSettingsCaptured = false

        try {
            // UiAutomation must be configured before UiDevice is created: the
            // uiAutomator {} DSL eagerly acquires a default automation connection.
            val device = UiDevice.getInstance(instrumentation)
            val component = ComponentName(
                instrumentation.targetContext,
                SkydiveAccessibilityService::class.java,
            ).flattenToString()
            val manager = instrumentation.targetContext.getSystemService(AccessibilityManager::class.java)
            val installedServiceIds = manager.getInstalledAccessibilityServiceList().map { it.id }

            check(component in installedServiceIds) {
                "The test AccessibilityService is not installed. " +
                    "component=$component installedServices=$installedServiceIds"
            }

            previousEnabledServices = Settings.Secure.getString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
            previousAccessibilityEnabled = Settings.Secure.getString(
                resolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
            )
            previousSettingsCaptured = true

            SkydiveTestAppLauncher.launch(instrumentation.targetContext, device)

            // Secure settings are writable only under a privileged identity. Adopt
            // only WRITE_SECURE_SETTINGS for the setting changes; do not grant all
            // shell permissions to this instrumentation test.
            val mergedServices = (previousEnabledServices.orEmpty().split(':') + component)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(":")
            uiAutomation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
            try {
                val servicesWritten = Settings.Secure.putString(
                    resolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    mergedServices,
                )
                val accessibilityWritten = Settings.Secure.putString(
                    resolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    "1",
                )
                val persistedServices = Settings.Secure.getString(
                    resolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ).orEmpty().split(':').filter { it.isNotBlank() }
                val persistedAccessibilityEnabled = Settings.Secure.getString(
                    resolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                )
                check(
                    servicesWritten &&
                        accessibilityWritten &&
                        component in persistedServices &&
                        persistedAccessibilityEnabled == "1"
                ) {
                    "Accessibility settings did not persist. " +
                        "servicesWritten=$servicesWritten accessibilityWritten=$accessibilityWritten " +
                        "component=$component persistedServices=$persistedServices " +
                        "accessibilityEnabled=$persistedAccessibilityEnabled"
                }
            } finally {
                uiAutomation.dropShellPermissionIdentity()
            }

            val connected = waitUntil(30_000L) {
                manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                    .any { it.id == component } &&
                    SkydiveAccessibilityService.instance != null &&
                    ExecutionGate.snapshot().serviceConnected
            }
            if (!connected) {
                val managerServices = manager.getEnabledAccessibilityServiceList(
                    AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
                ).map { it.id }
                error(
                    "The emulator AccessibilityService did not connect. " +
                        "component=$component installedServices=$installedServiceIds " +
                        "managerServices=$managerServices " +
                        "automationFlags=$testUiAutomationFlags"
                )
            }

            ExecutionGate.updateAccessibilityEnabled(true)
            check(ExecutionGate.armSession()) {
                "ExecutionGate could not arm after the emulator AccessibilityService connected."
            }
            check(ExecutionGate.snapshot().canDispatch) {
                "The emulator device-action session did not become dispatchable."
            }

            clickVisibleText(device, "Tasks")
            waitForVisibleText(device, "Task proposals")
            // A prior test may have left this remember-saveable scroll page mid-list.
            // Normalize to the top before looking for the proposal form.
            scrollToTop(device)
            // A pending approval must come from a device-control operation, not the
            // read-only get_skydive_status tool (which correctly needs no approval).
            scrollUntilVisible(device, "Open one installed app")
            clickVisibleText(device, "Open one installed app")
            scrollUntilVisible(device, "Create local task proposal")
            val createTaskButton = device.wait(
                Until.findObject(By.text("Create local task proposal")),
                15_000,
            ) ?: error("Local task creation button was not present. | Visible text: ${uiTextSnapshot(device)}")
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
            check(createTaskButton.isEnabled) {
                "Local task creation label became disabled before the tap."
            }
            clickVisibleText(device, "Create local task proposal", 15_000)
            device.waitForIdle()
            scrollUntilVisibleContaining(device, "created as PROPOSED", attempts = 48)
            waitForVisibleTextContaining(device, "created as PROPOSED", 15_000)
            captureEvidence(device, instrumentation, "10-local-task-create-result.jpg")
            scrollUntilVisible(device, "Accept this local task")
            clickVisibleText(device, "Accept this local task", 15_000)
            check(waitUntil(15_000L) {
                device.findObject(By.textContains("accepted locally")) != null ||
                    device.findObject(By.textStartsWith("Request approval for:")) != null
            }) {
                "The Accept control was tapped but the task did not leave PROPOSED. " +
                    "currentPackage=${device.currentPackageName}"
            }
            scrollUntilVisibleStartingWith(device, "Request approval for:")
            clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
            scrollToTop(device)
            scrollUntilVisible(device, "Review pending approval")
            clickVisibleText(device, "Review pending approval", 15_000)
            waitForVisibleText(device, "Control stays yours")
            scrollUntilVisible(device, "WAITING FOR YOUR DECISION", attempts = 16)
            waitForVisibleText(device, "WAITING FOR YOUR DECISION")
            captureEvidence(device, instrumentation, "10-pending-approval-before-emergency-stop.jpg")

            scrollUntilVisibleUp(device, "Emergency stop")
            clickVisibleText(device, "Emergency stop")
            scrollUntilVisibleUp(device, "Emergency stop is active")
            waitForVisibleText(device, "Emergency stop is active")
            waitForVisibleText(device, "STOPPED")
            captureEvidence(device, instrumentation, "11-emergency-stop-session-disarmed.jpg")

            scrollUntilVisible(device, "No pending native task approval")
            waitForVisibleText(device, "No pending native task approval")
            check(device.findObject(By.text("WAITING FOR YOUR DECISION")) == null) {
                "Emergency stop did not revoke the pending approval from the Approvals UI."
            }
            captureEvidence(device, instrumentation, "11-emergency-stop-revoked-approval.jpg")
        } finally {
            ExecutionGate.emergencyStop()
            try {
                if (previousSettingsCaptured) {
                    // Restore the exact prior values, including null/unset state.
                    uiAutomation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
                    try {
                        val servicesRestored = Settings.Secure.putString(
                            resolver,
                            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                            previousEnabledServices,
                        )
                        val accessibilityRestored = Settings.Secure.putString(
                            resolver,
                            Settings.Secure.ACCESSIBILITY_ENABLED,
                            previousAccessibilityEnabled,
                        )
                        check(servicesRestored && accessibilityRestored) {
                            "Could not restore the emulator's previous accessibility settings."
                        }
                        check(
                            Settings.Secure.getString(
                                resolver,
                                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                            ) == previousEnabledServices &&
                                Settings.Secure.getString(
                                    resolver,
                                    Settings.Secure.ACCESSIBILITY_ENABLED,
                                ) == previousAccessibilityEnabled
                        ) {
                            "Restored accessibility settings do not match their previous values."
                        }
                    } finally {
                        uiAutomation.dropShellPermissionIdentity()
                    }
                }
            } finally {
                // Restore the test runner's original UiAutomation connection mode.
                configurator.setUiAutomationFlags(originalUiAutomationFlags)
                checkNotNull(instrumentation.getUiAutomation(originalUiAutomationFlags)) {
                    "UiAutomation could not restore its original flags."
                }
            }
        }
    }

        
private fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
    val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
    while (android.os.SystemClock.elapsedRealtime() < deadline) {
        if (condition()) return true
        android.os.SystemClock.sleep(100L)
    }
    return condition()
}

private fun shell(
    instrumentation: android.app.Instrumentation,
    command: String,
): String =
    instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { reader ->
            reader.readText()
        }
    }.trim()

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
private fun captureEvidence(
    device: UiDevice,
    instrumentation: android.app.Instrumentation,
    filename: String,
) {
    val directory = File(
        instrumentation.targetContext.getExternalFilesDir(null)
            ?: instrumentation.targetContext.filesDir,
        "pec-m1-5",
    )
    check(directory.exists() || directory.mkdirs())
    check(device.takeScreenshot(File(directory, filename)))
}
}


private fun clickMatchingControl(
    device: UiDevice,
    target: UiObject2,
    textSelector: BySelector,
    description: String,
) {
    val targetBounds = target.visibleBounds
    check(targetBounds.width() > 0 && targetBounds.height() > 0) {
        "Target is not visible: $description"
    }

    // Always click the real enabled control, not a text node whose own
    // accessibility click action may not invoke the Compose Button callback.
    val control = if (target.isClickable) {
        target
    } else {
        device.findObjects(By.clickable(true).hasDescendant(textSelector))
            .asSequence()
            .filter { candidate ->
                val bounds = candidate.visibleBounds
                candidate.isEnabled &&
                    bounds.width() > 0 &&
                    bounds.height() > 0 &&
                    bounds.contains(targetBounds.centerX(), targetBounds.centerY())
            }
            .minByOrNull { candidate ->
                val bounds = candidate.visibleBounds
                bounds.width().toLong() * bounds.height().toLong()
            }
    }
    check(control != null) {
        "No enabled clickable control was found for '$description'. " +
            "targetClass=${target.className}; targetClickable=${target.isClickable}; " +
            "targetEnabled=${target.isEnabled}; targetBounds=$targetBounds; " +
            "currentPackage=${device.currentPackageName}"
    }
    check(control.isEnabled) {
        "The actual control for '$description' is disabled. " +
            "controlClass=${control.className}; controlBounds=${control.visibleBounds}; " +
            "currentPackage=${device.currentPackageName}"
    }
    val controlBounds = control.visibleBounds
    check(device.click(controlBounds.centerX(), controlBounds.centerY())) {
        "Android rejected the center tap for enabled control '$description'. " +
            "controlBounds=$controlBounds"
    }
    device.waitForIdle()
}
