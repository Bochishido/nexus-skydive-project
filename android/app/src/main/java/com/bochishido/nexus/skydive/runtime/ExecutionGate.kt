
package com.bochishido.nexus.skydive.runtime

import java.util.concurrent.CopyOnWriteArrayList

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

    private val stateLock = Any()
    private val observers = CopyOnWriteArrayList<(ExecutionGateSnapshot) -> Unit>()

    fun snapshot(): ExecutionGateSnapshot = current

    /**
     * Delivers the current state immediately, then every later state transition.
     * The returned subscription must be closed when its owner is destroyed.
     */
    fun observe(observer: (ExecutionGateSnapshot) -> Unit): AutoCloseable {
        observers.add(observer)
        notifyOne(observer, snapshot())
        return AutoCloseable {
            observers.remove(observer)
        }
    }

    fun updateAccessibilityEnabled(enabled: Boolean) {
        mutate { state ->
            if (enabled) {
                state.copy(accessibilityEnabled = true)
            } else {
                state.copy(
                    accessibilityEnabled = false,
                    serviceConnected = false,
                    sessionArmed = false,
                    emergencyStopped = true,
                )
            }
        }
    }

    fun onServiceConnected() {
        mutate { state ->
            state.copy(
                serviceConnected = true,
                sessionArmed = false,
                emergencyStopped = true,
            )
        }
    }

    fun onServiceDisconnected() {
        mutate { state ->
            state.copy(
                serviceConnected = false,
                sessionArmed = false,
                emergencyStopped = true,
            )
        }
    }

    fun armSession(): Boolean {
        val updated = synchronized(stateLock) {
            if (!current.canArm) {
                null
            } else {
                current.copy(sessionArmed = true, emergencyStopped = false).also {
                    current = it
                }
            }
        }
        updated?.let(::publish)
        return updated != null
    }

    fun emergencyStop() {
        mutate { state ->
            state.copy(sessionArmed = false, emergencyStopped = true)
        }
    }

    internal fun resetForTests() {
        mutate { ExecutionGateSnapshot() }
    }

    private fun mutate(
        transform: (ExecutionGateSnapshot) -> ExecutionGateSnapshot,
    ) {
        val updated = synchronized(stateLock) {
            transform(current).also { current = it }
        }
        publish(updated)
    }

    private fun publish(snapshot: ExecutionGateSnapshot) {
        observers.forEach { observer -> notifyOne(observer, snapshot) }
    }

    private fun notifyOne(
        observer: (ExecutionGateSnapshot) -> Unit,
        snapshot: ExecutionGateSnapshot,
    ) {
        try {
            observer(snapshot)
        } catch (_: RuntimeException) {
            // A UI observer must never interrupt or weaken the safety gate.
        }
    }
}
