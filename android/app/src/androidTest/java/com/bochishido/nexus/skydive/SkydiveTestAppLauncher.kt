package com.bochishido.nexus.skydive

import android.content.Context
import android.content.Intent
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

/**
 * Launch the target Activity directly instead of depending on Pixel Launcher task visibility.
 *
 * The prior UiAutomatorTestScope.waitForAppToBeVisible helper timed out even while
 * ActivityTaskManager logged MainActivity as displayed. Waiting for Skydive's actual
 * Compose navigation node gives the tests a product-level readiness condition.
 */
internal object SkydiveTestAppLauncher {
    fun launch(
        context: Context,
        device: UiDevice,
        timeoutMs: Long = 20_000,
    ) {
        val packageName = context.packageName
        val intent = Intent().apply {
            setClassName(packageName, "com.bochishido.nexus.skydive.MainActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        context.startActivity(intent)

        val appRootVisible = device.wait(Until.hasObject(By.pkg(packageName)), timeoutMs)
        val navigationReady = device.wait(Until.hasObject(By.text("Overview")), timeoutMs)
        check(appRootVisible && navigationReady) {
            val visibleTexts = device.findObjects(By.clazz("android.widget.TextView"))
                .mapNotNull { it.text?.takeIf(String::isNotBlank) }
                .distinct()
                .take(100)
                .joinToString(" | ")
                .take(4_000)
            "Skydive MainActivity did not expose its Compose navigation within ${timeoutMs}ms. " +
                "appRootVisible=$appRootVisible, currentPackage=${device.currentPackageName}, " +
                "visibleTexts=$visibleTexts"
        }
    }
}
