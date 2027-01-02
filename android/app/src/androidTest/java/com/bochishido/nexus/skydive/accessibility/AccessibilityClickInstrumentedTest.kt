package com.bochishido.nexus.skydive.accessibility

import android.Manifest
import android.app.UiAutomation
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.bochishido.nexus.skydive.runtime.ExecutionGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Disposable Android 15 emulator integration test for the first semantic
 * AccessibilityService action. It temporarily enables the service in the
 * emulator, switches into Android Settings, and verifies one allowlisted
 * navigation click. All secure accessibility settings are restored.
 *
 * This test is not a physical-device qualification and must never run on a
 * personal handset.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityClickInstrumentedTest {
    @Test
    fun approvedSemanticClickRunsOnlyAfterExactSettingsWindowIsForeground() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val configurator = Configurator.getInstance()
        val originalUiAutomationFlags = configurator.getUiAutomationFlags()
        val testUiAutomationFlags = originalUiAutomationFlags or
            UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        configurator.setUiAutomationFlags(testUiAutomationFlags)
        val uiAutomation = checkNotNull(instrumentation.getUiAutomation(testUiAutomationFlags)) {
            "UiAutomation could not connect with AccessibilityServices unsuppressed."
        }
        val resolver = context.contentResolver
        val component = ComponentName(context, SkydiveAccessibilityService::class.java).flattenToString()
        var oldEnabledServices: String? = null
        var oldAccessibilityEnabled: String? = null
        var previousSettingsCaptured = false

        val resultLatch = CountDownLatch(1)
        val clickResult = AtomicReference<String?>(null)
        val approvalId = UUID.randomUUID().toString()
        val resultReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != SkydiveAccessibilityService.ACTION_CLICK_RESULT) return
                if (intent.getStringExtra(SkydiveAccessibilityService.EXTRA_CLICK_APPROVAL_ID) != approvalId) return
                clickResult.set(
                    intent.getStringExtra(SkydiveAccessibilityService.EXTRA_CLICK_RESULT_TEXT),
                )
                resultLatch.countDown()
            }
        }
        var receiverRegistered = false

        try {
            // Configure UiAutomation before UiDevice is created so its connection
            // does not suppress the test AccessibilityService.
            val device = UiDevice.getInstance(instrumentation)
            val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)
            val installedServiceIds = accessibilityManager.getInstalledAccessibilityServiceList().map { it.id }
            assertTrue(
                "The test AccessibilityService is not installed. " +
                    "component=$component installedServices=$installedServiceIds",
                component in installedServiceIds,
            )
            oldEnabledServices = Settings.Secure.getString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
            oldAccessibilityEnabled = Settings.Secure.getString(
                resolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
            )
            previousSettingsCaptured = true

            ScreenObservationStore.clear()
            ContextCompat.registerReceiver(
                context,
                resultReceiver,
                IntentFilter(SkydiveAccessibilityService.ACTION_CLICK_RESULT),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true

            // Preserve other enabled services and grant only the one secure-setting
            // permission needed by this disposable emulator integration test.
            val mergedServices = (oldEnabledServices.orEmpty().split(':') + component)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(":")
            var enabledServicesAfterWrite = ""
            var accessibilityEnabledAfterWrite = ""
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
                enabledServicesAfterWrite = Settings.Secure.getString(
                    resolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ).orEmpty()
                accessibilityEnabledAfterWrite = Settings.Secure.getString(
                    resolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                ).orEmpty()
                assertTrue(
                    "Android did not persist the test service in enabled_accessibility_services. " +
                        "servicesWritten=$servicesWritten accessibilityWritten=$accessibilityWritten " +
                        "Expected=$component actual=$enabledServicesAfterWrite",
                    servicesWritten &&
                        accessibilityWritten &&
                        enabledServicesAfterWrite.split(':').any { it.trim() == component } &&
                        accessibilityEnabledAfterWrite == "1",
                )
            } finally {
                uiAutomation.dropShellPermissionIdentity()
            }
            assertTrue(
                "Android did not persist the test service in enabled_accessibility_services. " +
                    "Expected=$component actual=$enabledServicesAfterWrite",
                enabledServicesAfterWrite.split(':').any { it.trim() == component },
            )
            assertEquals("1", accessibilityEnabledAfterWrite)

            fun managerListsService(): Boolean =
                accessibilityManager.getEnabledAccessibilityServiceList(
                    AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
                ).any { it.id == component }

            val connected = waitUntil(30_000L) {
                managerListsService() &&
                    SkydiveAccessibilityService.instance != null &&
                    ExecutionGate.snapshot().serviceConnected
            }
            if (!connected) {
                val enabledByManager = accessibilityManager.getEnabledAccessibilityServiceList(
                    AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
                ).map { it.id }
                val accessibilityDump = shell(instrumentation, "dumpsys accessibility")
                    .lineSequence()
                    .filter {
                        it.contains("SkydiveAccessibilityService", ignoreCase = true) ||
                            it.contains("EnabledServices", ignoreCase = true) ||
                            it.contains("BoundServices", ignoreCase = true)
                    }
                    .take(20)
                    .joinToString(" | ")
                throw AssertionError(
                    "AccessibilityService did not connect. component=$component " +
                        "secureEnabled=$accessibilityEnabledAfterWrite " +
                        "secureServices=$enabledServicesAfterWrite " +
                        "managerServices=$enabledByManager dump=$accessibilityDump",
                )
            }

            ExecutionGate.updateAccessibilityEnabled(true)
            assertTrue("ExecutionGate did not arm for the enabled test service.", ExecutionGate.armSession())

            assertTrue(
                "The test could not request a one-shot external screen observation.",
                ScreenObservationStore.requestOneShot(SystemClock.elapsedRealtime()),
            )
            // Settings is a separate system package. Launch it through the
            // emulator shell instead of Instrumentation.startActivitySync(), which
            // rejects activities that resolve outside the target application.
            val settingsLaunch = shell(instrumentation, "am start -W -a android.settings.SETTINGS")
            assertTrue(
                "Android Settings launch failed: $settingsLaunch",
                settingsLaunch.contains("Status: ok") ||
                    settingsLaunch.contains("Starting: Intent") ||
                    settingsLaunch.contains("Warning: Activity not started"),
            )
            val settingsForeground = device.wait(
                Until.hasObject(By.pkg("com.android.settings")),
                12_000L,
            ) == true
            assertTrue(
                "Android Settings did not become foreground. " +
                    "currentPackage=${device.currentPackageName}; launch=$settingsLaunch; " +
                    "serviceConnected=${SkydiveAccessibilityService.instance != null}",
                settingsForeground,
            )
            val observationReady = waitUntil(8_000L) {
                ScreenObservationStore.latest(SystemClock.elapsedRealtime()) != null
            }
            val enabledServices = context
                .getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .map { it.id }
            assertTrue(
                "Android Settings did not produce a bounded screen observation. " +
                    "currentPackage=${device.currentPackageName}; " +
                    "storeStatus=${ScreenObservationStore.status(SystemClock.elapsedRealtime())}; " +
                    "serviceConnected=${SkydiveAccessibilityService.instance != null}; " +
                    "enabledServices=$enabledServices",
                observationReady,
            )
            val observation = ScreenObservationStore.latest(SystemClock.elapsedRealtime())
            assertNotNull(observation)
            val selected = observation!!.nodes.firstOrNull { node ->
                node.isClickable &&
                    !node.isSensitive &&
                    node.bounds != null &&
                    AccessibilityActionPolicy.isAllowedNavigationLabel(node.label) &&
                    node.label.equals("Display", ignoreCase = true)
            }
            assertNotNull(
                "Android Settings did not expose a visible semantic Display click target. " +
                    "Observed labels: ${observation.nodes.joinToString { it.label }}",
                selected,
            )

            val node = selected!!
            val target = AccessibilityClickTarget(
                observationId = observation.observationId,
                packageName = observation.packageName,
                targetKey = node.targetKey,
                expectedLabel = node.label,
                expectedClassName = node.className,
            )
            val queued = AtomicReference<String?>(null)
            val activated = AtomicReference<Boolean>(false)
            instrumentation.runOnMainSync {
                val service = SkydiveAccessibilityService.instance
                assertNotNull("AccessibilityService disconnected before the click was queued.", service)
                val epoch = ExecutionGate.snapshot().dispatchEpoch
                queued.set(
                    service!!.queueApprovedClick(
                        target = target,
                        expectedDispatchEpoch = epoch,
                        expiresAtElapsedRealtimeMs = SystemClock.elapsedRealtime() + 30_000L,
                        approvalId = approvalId,
                    ),
                )
                if (queued.get()?.startsWith("ACCESSIBILITY_CLICK_QUEUED") == true) {
                    activated.set(service.activateQueuedClick(approvalId))
                }
            }
            assertTrue("The approved click was not queued: ${queued.get()}", queued.get()?.startsWith("ACCESSIBILITY_CLICK_QUEUED") == true)
            assertTrue("The queued click could not be activated.", activated.get())

            assertTrue(
                "The service did not return an outcome for the queued semantic click.",
                resultLatch.await(8, TimeUnit.SECONDS),
            )
            assertTrue(
                "Android did not accept the exact semantic click: ${clickResult.get()}",
                clickResult.get()?.startsWith("ACCESSIBILITY_CLICK_ACCEPTED_UNVERIFIED") == true,
            )

            assertTrue(
                "The Display settings screen did not appear after the accepted click.",
                device.wait(Until.hasObject(By.text("Screen timeout")), 6_000L),
            )
        } finally {
            ExecutionGate.emergencyStop()
            ScreenObservationStore.clear()
            if (receiverRegistered) {
                runCatching { context.unregisterReceiver(resultReceiver) }
            }
            try {
                if (previousSettingsCaptured) {
                    uiAutomation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
                    try {
                        val servicesRestored = Settings.Secure.putString(
                            resolver,
                            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                            oldEnabledServices,
                        )
                        val accessibilityRestored = Settings.Secure.putString(
                            resolver,
                            Settings.Secure.ACCESSIBILITY_ENABLED,
                            oldAccessibilityEnabled,
                        )
                        assertTrue(
                            "Could not restore the emulator's previous accessibility settings.",
                            servicesRestored && accessibilityRestored,
                        )
                        assertEquals(
                            oldEnabledServices,
                            Settings.Secure.getString(
                                resolver,
                                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                            ),
                        )
                        assertEquals(
                            oldAccessibilityEnabled,
                            Settings.Secure.getString(
                                resolver,
                                Settings.Secure.ACCESSIBILITY_ENABLED,
                            ),
                        )
                    } finally {
                        uiAutomation.dropShellPermissionIdentity()
                    }
                }
            } finally {
                configurator.setUiAutomationFlags(originalUiAutomationFlags)
                checkNotNull(instrumentation.getUiAutomation(originalUiAutomationFlags)) {
                    "UiAutomation could not restore its original flags."
                }
            }
        }
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return true
            SystemClock.sleep(100L)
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
}
