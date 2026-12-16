package com.bochishido.nexus.skydive.runtime

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ExecutionGateTest {
    @Before
    fun resetBeforeTest() {
        ExecutionGate.resetForTests()
    }

    @After
    fun resetAfterTest() {
        ExecutionGate.resetForTests()
    }

    @Test
    fun newProcessStartsDisarmed() {
        val state = ExecutionGate.snapshot()

        assertFalse(state.accessibilityEnabled)
        assertFalse(state.serviceConnected)
        assertFalse(state.sessionArmed)
        assertTrue(state.emergencyStopped)
        assertFalse(state.canDispatch)
    }

    @Test
    fun cannotArmBeforeAccessibilityServiceIsEnabledAndConnected() {
        assertFalse(ExecutionGate.armSession())

        ExecutionGate.updateAccessibilityEnabled(true)
        assertFalse(ExecutionGate.armSession())
    }

    @Test
    fun serviceMustBeConnectedBeforeSessionCanArm() {
        ExecutionGate.onServiceConnected()
        assertFalse(ExecutionGate.armSession())

        ExecutionGate.updateAccessibilityEnabled(true)
        assertTrue(ExecutionGate.armSession())
        assertTrue(ExecutionGate.snapshot().canDispatch)
    }

    @Test
    fun emergencyStopAlwaysDisarmsTheSession() {
        ExecutionGate.updateAccessibilityEnabled(true)
        ExecutionGate.onServiceConnected()
        assertTrue(ExecutionGate.armSession())

        ExecutionGate.emergencyStop()

        assertFalse(ExecutionGate.snapshot().sessionArmed)
        assertTrue(ExecutionGate.snapshot().emergencyStopped)
        assertFalse(ExecutionGate.snapshot().canDispatch)
    }

    @Test
    fun userCanExplicitlyRearmAfterEmergencyStop() {
        ExecutionGate.updateAccessibilityEnabled(true)
        ExecutionGate.onServiceConnected()
        assertTrue(ExecutionGate.armSession())

        ExecutionGate.emergencyStop()

        assertFalse(ExecutionGate.snapshot().canDispatch)
        assertTrue(ExecutionGate.snapshot().canArm)
        assertTrue(ExecutionGate.armSession())
        assertTrue(ExecutionGate.snapshot().canDispatch)
    }

    @Test
    fun serviceReconnectRequiresExplicitRearm() {
        ExecutionGate.updateAccessibilityEnabled(true)
        ExecutionGate.onServiceConnected()
        assertTrue(ExecutionGate.armSession())

        ExecutionGate.onServiceDisconnected()
        ExecutionGate.onServiceConnected()

        assertFalse(ExecutionGate.snapshot().canDispatch)
        assertTrue(ExecutionGate.snapshot().canArm)
        assertTrue(ExecutionGate.armSession())
        assertTrue(ExecutionGate.snapshot().canDispatch)
    }

    @Test
    fun serviceDisconnectFailsClosed() {
        ExecutionGate.updateAccessibilityEnabled(true)
        ExecutionGate.onServiceConnected()
        assertTrue(ExecutionGate.armSession())

        ExecutionGate.onServiceDisconnected()

        assertFalse(ExecutionGate.snapshot().serviceConnected)
        assertFalse(ExecutionGate.snapshot().sessionArmed)
        assertTrue(ExecutionGate.snapshot().emergencyStopped)
        assertFalse(ExecutionGate.snapshot().canDispatch)
    }

    @Test
    fun accessibilityPermissionRevocationFailsClosed() {
        ExecutionGate.updateAccessibilityEnabled(true)
        ExecutionGate.onServiceConnected()
        assertTrue(ExecutionGate.armSession())

        ExecutionGate.updateAccessibilityEnabled(false)

        val state = ExecutionGate.snapshot()
        assertFalse(state.accessibilityEnabled)
        assertFalse(state.serviceConnected)
        assertFalse(state.sessionArmed)
        assertTrue(state.emergencyStopped)
        assertFalse(state.canDispatch)
    }
}
