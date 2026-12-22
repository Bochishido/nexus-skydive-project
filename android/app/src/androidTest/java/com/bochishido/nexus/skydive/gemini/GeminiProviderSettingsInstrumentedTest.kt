package com.bochishido.nexus.skydive.gemini

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies that a saved credential never enables a Gemini network action by itself.
 * No Gemini request is issued by this test. It exercises the explicit provider gate,
 * the disabled connection-test control, and the persisted on/off preference.
 */
@RunWith(AndroidJUnit4::class)
class GeminiProviderSettingsInstrumentedTest {
    @Test
    fun disabledProviderKeepsConnectionActionOffAndSelectionPersists() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val credentialStore = GeminiCredentialStore(context)
        val preferences = context.getSharedPreferences(PROVIDER_PREFERENCES, Context.MODE_PRIVATE)

        try {
            credentialStore.clear()
            credentialStore.save(syntheticApiKey())
            check(preferences.edit().putBoolean(PROVIDER_ENABLED, false).commit())

            launchApp(context)
            waitForText(device, "Overview")
            openSettings(device)

            waitForText(device, "Key saved · provider off")
            val label = device.wait(Until.findObject(By.text("Use Gemini for chat")), 10_000)
                ?: error("Gemini provider toggle was not visible.")
            val toggle = findNearestCheckable(device, label)
            assertFalse("Provider must remain disabled by default.", toggle.isChecked)
            assertTestConnectionDisabled(device)
            assertFalse(preferences.getBoolean(PROVIDER_ENABLED, true))
            assertTrue(
                device.findObject(By.text("On-device LiteRT-LM remains the default. Enabling Gemini is an explicit provider switch.")) != null,
            )

            toggle.click()
            device.waitForIdle()
            waitForText(device, "Enabled · gemini-helium")
            assertTrue(preferences.getBoolean(PROVIDER_ENABLED, false))
            assertTestConnectionEnabled(device)

            // Relaunch the Activity in the same app process: the provider choice must
            // be restored from preferences, not inferred from the saved API key.
            launchApp(context)
            openSettings(device)
            waitForText(device, "Enabled · gemini-helium")
            val enabledLabel = device.wait(Until.findObject(By.text("Use Gemini for chat")), 10_000)
                ?: error("Gemini provider toggle disappeared after Activity recreation.")
            val enabledToggle = findNearestCheckable(device, enabledLabel)
            assertTrue(enabledToggle.isChecked)
            assertTestConnectionEnabled(device)

            enabledToggle.click()
            device.waitForIdle()
            waitForText(device, "Key saved · provider off")
            assertFalse(preferences.getBoolean(PROVIDER_ENABLED, true))
            assertTestConnectionDisabled(device)
        } finally {
            credentialStore.clear()
            preferences.edit().putBoolean(PROVIDER_ENABLED, false).commit()
        }
    }

    private fun openSettings(device: UiDevice) {
        val settings = device.wait(Until.findObject(By.text("Settings")), 10_000)
            ?: error("Settings destination did not appear.")
        tapVisible(device, settings)
        waitForText(device, "DEVICE SELF-TEST")
        scrollUntilVisible(device, "GEMINI CLOUD PROVIDER")
    }

    private fun findNearestCheckable(device: UiDevice, label: UiObject2): UiObject2 {
        val targetY = label.visibleBounds.centerY()
        return device.findObjects(By.checkable(true))
            .filter { it.visibleBounds.height() > 0 }
            .minByOrNull { abs(it.visibleBounds.centerY() - targetY) }
            ?: error("Gemini provider checkbox was not exposed as a checkable UI control.")
    }

    private fun assertTestConnectionDisabled(device: UiDevice) {
        val button = device.wait(Until.findObject(By.text("Test connection")), 10_000)
            ?: error("Test connection control was not visible.")
        assertFalse("A disabled provider must not offer a network test action.", button.isEnabled)
    }

    private fun assertTestConnectionEnabled(device: UiDevice) {
        val button = device.wait(Until.findObject(By.text("Test connection")), 10_000)
            ?: error("Test connection control was not visible.")
        assertTrue("Explicitly enabling Gemini should expose the user-requested test action.", button.isEnabled)
    }

    private fun launchApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: error("No launcher activity is registered for the Skydive test package.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
    }

    private fun waitForText(device: UiDevice, text: String) {
        check(device.wait(Until.hasObject(By.text(text)), 15_000)) {
            "Expected UI text did not appear: $text"
        }
    }

    private fun scrollUntilVisible(device: UiDevice, text: String) {
        val selector = By.text(text)
        if (device.findObject(selector)?.visibleBounds?.height()?.let { it > 0 } == true) return
        val x = device.displayWidth / 2
        repeat(14) {
            device.swipe(x, (device.displayHeight * 0.35f).toInt(), x, (device.displayHeight * 0.70f).toInt(), 24)
            device.waitForIdle()
        }
        repeat(24) {
            device.swipe(x, (device.displayHeight * 0.70f).toInt(), x, (device.displayHeight * 0.35f).toInt(), 24)
            device.waitForIdle()
            if (device.findObject(selector)?.visibleBounds?.height()?.let { it > 0 } == true) return
        }
        error("Gemini settings section did not become visible: $text")
    }

    private fun tapVisible(device: UiDevice, target: UiObject2) {
        val bounds = target.visibleBounds
        check(bounds.width() > 0 && bounds.height() > 0) { "Settings target is not visible." }
        check(device.click(bounds.centerX(), bounds.centerY())) { "Settings coordinate tap was rejected." }
        device.waitForIdle()
    }

    private fun syntheticApiKey(): String =
        listOf("nexus", "test", "fixture", "provider", "settings", "987654321").joinToString("-")

    companion object {
        private const val PROVIDER_PREFERENCES = "nexus_gemini_provider"
        private const val PROVIDER_ENABLED = "provider_enabled"
    }
}
