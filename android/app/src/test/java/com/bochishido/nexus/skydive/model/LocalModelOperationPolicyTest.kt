package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelOperationPolicyTest {
    @Test
    fun idleRuntimeAllowsOneNewModelOperation() {
        assertTrue(LocalModelOperationPolicy.canStart(LocalModelOperationState()))
    }

    @Test
    fun everyConflictingOperationBlocksRuntimeReplacementOrAnotherRequest() {
        val idle = LocalModelOperationState()
        val blockers = listOf(
            idle.copy(importing = true),
            idle.copy(initializing = true),
            idle.copy(inferenceActive = true),
            idle.copy(chatOrApprovalActive = true),
            idle.copy(pendingToolApproval = true),
            idle.copy(cameraAnalysisActive = true),
        )

        blockers.forEach { state ->
            assertFalse(LocalModelOperationPolicy.canStart(state))
        }
    }

    @Test
    fun pendingToolApprovalBlocksEvenWhenTheModelStreamIsIdle() {
        assertFalse(
            LocalModelOperationPolicy.canStart(
                LocalModelOperationState(pendingToolApproval = true),
            ),
        )
    }

    @Test
    fun combinedBusyStatesRemainBlocked() {
        assertFalse(
            LocalModelOperationPolicy.canStart(
                LocalModelOperationState(
                    importing = true,
                    chatOrApprovalActive = true,
                    pendingToolApproval = true,
                ),
            ),
        )
    }
}
