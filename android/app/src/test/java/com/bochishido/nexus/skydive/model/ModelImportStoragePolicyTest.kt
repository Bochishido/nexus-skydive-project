package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelImportStoragePolicyTest {
    @Test
    fun knownSizeImportsRecheckEverySixteenMiB() {
        val interval = ModelImportStoragePolicy.KNOWN_SIZE_RECHECK_INTERVAL_BYTES
        assertFalse(ModelImportStoragePolicy.shouldRecheckStorage(0L, 0L, true))
        assertFalse(ModelImportStoragePolicy.shouldRecheckStorage(interval - 1L, 0L, true))
        assertTrue(ModelImportStoragePolicy.shouldRecheckStorage(interval, 0L, true))
        assertFalse(ModelImportStoragePolicy.shouldRecheckStorage(interval * 2L - 1L, interval, true))
        assertTrue(ModelImportStoragePolicy.shouldRecheckStorage(interval * 2L, interval, true))
    }

    @Test
    fun unknownSizeStreamsUseTheTighterEightMiBInterval() {
        val interval = ModelImportStoragePolicy.UNKNOWN_SIZE_RECHECK_INTERVAL_BYTES
        assertFalse(ModelImportStoragePolicy.shouldRecheckStorage(interval - 1L, 0L, false))
        assertTrue(ModelImportStoragePolicy.shouldRecheckStorage(interval, 0L, false))
    }

    @Test
    fun invalidOrRegressingCountersRequestAStorageRecheck() {
        assertTrue(ModelImportStoragePolicy.shouldRecheckStorage(-1L, 0L, true))
        assertTrue(ModelImportStoragePolicy.shouldRecheckStorage(5L, -1L, true))
        assertTrue(ModelImportStoragePolicy.shouldRecheckStorage(4L, 5L, true))
    }
}
