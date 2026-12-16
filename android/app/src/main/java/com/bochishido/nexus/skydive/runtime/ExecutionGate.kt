package com.bochishido.nexus.skydive.runtime

/**
 * Process-local safety gate for the Android device-control session.
 *
 * A newly created process starts disarmed. The gate is not an authorization
 * policy by itself; every future action dispatcher must check canDispatch and
 * also validate task scope, approval, observation freshness, and target identity.
 */
data class ExecutionGateSnapshot(
    val accessibilityEnabled: Boolean = false,
    val serviceConnected: Boolean = false,
    val sessionArmed: Boolean = false,
    val emergencyStopped: Boolean = true,
) {
    // Re-arming is possible only through an explicit user action after both
    // system permission and the live service connection have been confirmed.
    val canArm: Boolean
        get() = accessibilityEnabled && serviceConnected

    val canDispatch: Boolean
        get() = accessibilityEnabled &&
            serviceConnected &&
            sessionArmed &&
            !emergencyStopped
}

object ExecutionGate {
    @Volatile
    private var current = ExecutionGateSnapshot()

    @Synchronized
    fun snapshot(): ExecutionGateSnapshot = current

    @Synchronized
    fun updateAccessibilityEnabled(enabled: Boolean) {
        current = if (enabled) {
            current.copy(accessibilityEnabled = true)
        } else {
            current.copy(
                accessibilityEnabled = false,
                serviceConnected = false,
                sessionArmed = false,
                emergencyStopped = true,
            )
        }
    }

    @Synchronized
    fun onServiceConnected() {
        current = current.copy(
            serviceConnected = true,
            sessionArmed = false,
            emergencyStopped = true,
        )
    }

    @Synchronized
    fun onServiceDisconnected() {
        current = current.copy(
            serviceConnected = false,
            sessionArmed = false,
            emergencyStopped = true,
        )
    }

    @Synchronized
    fun armSession(): Boolean {
        if (!current.canArm) return false
        current = current.copy(sessionArmed = true, emergencyStopped = false)
        return true
    }

    @Synchronized
    fun emergencyStop() {
        current = current.copy(sessionArmed = false, emergencyStopped = true)
    }

    @Synchronized
    internal fun resetForTests() {
        current = ExecutionGateSnapshot()
    }
}
