package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LocalModelUiStateTest {
    @Test
    fun importedAndIntegrityVerifiedModelIsNotAutomaticallyEngineReady() {
        val state = LocalModelUiState(
            displayName = "gemma-3n-e2b-it.litertlm",
            sizeBytes = 3_660_000_000L,
            integrityVerified = true,
            engineReady = false,
        )

        assertFalse(state.canStartLiveSession)
    }

    @Test
    fun anEngineCannotBeUsedWhenTheModelIntegrityCheckFailed() {
        val state = LocalModelUiState(
            displayName = "model.litertlm",
            sizeBytes = 2_000L,
            integrityVerified = false,
            engineReady = true,
        )

        assertFalse(state.canStartLiveSession)
    }

    @Test
    fun importProgressIsBoundedAndHandlesUnknownSizes() {
        assertEquals(
            0,
            LocalModelUiState(copiedBytes = 500L, totalBytes = 0L).progressPercent,
        )
        assertEquals(
            0,
            LocalModelUiState(copiedBytes = -10L, totalBytes = 100L).progressPercent,
        )
        assertEquals(
            50,
            LocalModelUiState(copiedBytes = 50L, totalBytes = 100L).progressPercent,
        )
        assertEquals(
            100,
            LocalModelUiState(copiedBytes = 150L, totalBytes = 100L).progressPercent,
        )
    }

    @Test
    fun anImportingModelCannotStartLiveSession() {
        val state = LocalModelUiState(
            displayName = "model.litertlm",
            sizeBytes = 2_000L,
            integrityVerified = true,
            engineReady = true,
            isImporting = true,
        )

        assertFalse(state.canStartLiveSession)
    }
}
