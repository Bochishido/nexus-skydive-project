package com.bochishido.nexus.skydive.accessibility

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
        val device = UiDevice.getInstance(instrumentation)
        val component = ComponentName(context, SkydiveAccessibilityService::class.java).flattenToString()
        val oldEnabledServices = shell(instrumentation, "settings get secure enabled_accessibility_services")
            .trim().takeUnless { it == "null" }
        val oldAccessibilityEnabled = shell(instrumentation, "settings get secure accessibility_enabled")
            .trim().takeUnless { it == "null" } ?: "0"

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
            ScreenObservationStore.clear()
            ContextCompat.registerReceiver(
                context,
                resultReceiver,
                IntentFilter(SkydiveAccessibilityService.ACTION_CLICK_RESULT),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true

            shell(instrumentation, "settings put secure enabled_accessibility_services '$component'")
            shell(instrumentation, "settings put secure accessibility_enabled 1")

            val enabledServicesAfterWrite =
                shell(instrumentation, "settings get secure enabled_accessibility_services")
            val accessibilityEnabledAfterWrite =
                shell(instrumentation, "settings get secure accessibility_enabled")
            assertTrue(
                "Android did not persist the test service in enabled_accessibility_services. " +
                    "Expected=$component actual=$enabledServicesAfterWrite",
                enabledServicesAfterWrite.split(':').any { it.trim() == component },
            )
            assertEquals("1", accessibilityEnabledAfterWrite)

            val accessibilityManager =
                context.getSystemService(AccessibilityManager::class.java)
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
            instrumentation.startActivitySync(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )

            assertTrue(
                "Android Settings did not produce a bounded screen observation.",
                waitUntil(8_000L) {
                    ScreenObservationStore.latest(SystemClock.elapsedRealtime()) != null
                },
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
                if (oldEnabledServices == null) {
                    shell(instrumentation, "settings delete secure enabled_accessibility_services")
                } else {
                    shell(instrumentation, "settings put secure enabled_accessibility_services '$oldEnabledServices'")
                }
            } finally {
                shell(instrumentation, "settings put secure accessibility_enabled $oldAccessibilityEnabled")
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
