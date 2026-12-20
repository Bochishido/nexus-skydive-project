package com.bochishido.nexus.skydive.runtime

import org.junit.After
import org.junit.Assert.assertEquals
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
    fun emergencyStopAdvancesDispatchEpochAndRearmDoesNotRestoreIt() {
        ExecutionGate.updateAccessibilityEnabled(true)
        ExecutionGate.onServiceConnected()
        assertTrue(ExecutionGate.armSession())
        val approvalEpoch = ExecutionGate.snapshot().dispatchEpoch

        ExecutionGate.emergencyStop()

        val stoppedEpoch = ExecutionGate.snapshot().dispatchEpoch
        assertTrue(stoppedEpoch > approvalEpoch)
        assertTrue(ExecutionGate.snapshot().canArm)
        assertTrue(ExecutionGate.armSession())
        assertEquals(stoppedEpoch, ExecutionGate.snapshot().dispatchEpoch)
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
    fun observersReceiveGateUpdatesAndCanUnsubscribe() {
        val observed = mutableListOf<ExecutionGateSnapshot>()
        val subscription = ExecutionGate.observe { observed.add(it) }

        try {
            assertEquals(1, observed.size)
            assertFalse(observed.first().canDispatch)

            ExecutionGate.updateAccessibilityEnabled(true)
            ExecutionGate.onServiceConnected()

            assertTrue(observed.last().canArm)
            val countAfterUpdates = observed.size

            subscription.close()
            ExecutionGate.emergencyStop()

            assertEquals(countAfterUpdates, observed.size)
        } finally {
            subscription.close()
        }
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
