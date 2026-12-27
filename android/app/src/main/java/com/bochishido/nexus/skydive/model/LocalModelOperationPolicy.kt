package com.bochishido.nexus.skydive.model

/**
 * Single-flight admission for operations that own or replace the local LiteRT-LM runtime.
 *
 * A pending AI tool proposal holds the current Conversation even while no stream is running:
 * the user must decide, then the approved tool result is sent back to that same Conversation.
 * Replacing/closing the runtime during that interval would strand the turn.
 */
data class LocalModelOperationState(
    val importing: Boolean = false,
    val initializing: Boolean = false,
    val inferenceActive: Boolean = false,
    val chatOrApprovalActive: Boolean = false,
    val pendingToolApproval: Boolean = false,
    val cameraAnalysisActive: Boolean = false,
)

object LocalModelOperationPolicy {
    fun canStart(state: LocalModelOperationState): Boolean =
        !(
            state.importing ||
                state.initializing ||
                state.inferenceActive ||
                state.chatOrApprovalActive ||
                state.pendingToolApproval ||
                state.cameraAnalysisActive
            )
}
