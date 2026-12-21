package com.bochishido.nexus.skydive

import androidx.test.uiautomator.UiDevice

/**
 * Each independent UI scenario starts from a known app-private state.
 *
 * The process-recovery verifier intentionally does not call this helper: it
 * must inspect the report and revoked approval left by the prepare scenario.
 */
internal fun resetSkydiveAppData(device: UiDevice, appPackage: String) {
    require(appPackage.matches(Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$"))) {
        "Unexpected test package identity."
    }
    val result = device.executeShellCommand("pm clear $appPackage").trim()
    check(result == "Success") {
        "Unable to reset app data before an isolated UI scenario: $result"
    }
    device.waitForIdle()
}
