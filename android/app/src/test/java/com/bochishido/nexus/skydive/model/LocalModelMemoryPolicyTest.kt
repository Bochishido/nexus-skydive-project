package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalModelMemoryPolicyTest {
    @Test
    fun admitsModelOnlyWhenOneGibibyteRuntimeHeadroomRemains() {
        val modelBytes = 512L * 1_024L * 1_024L
        val required = modelBytes + LocalModelMemoryPolicy.MIN_ENGINE_HEADROOM_BYTES

        assertNull(
            LocalModelMemoryPolicy.validate(
                modelSizeBytes = modelBytes,
                availableMemoryBytes = required,
                systemLowMemory = false,
            ),
        )
        assertEquals(
            LocalModelMemoryPolicy.INSUFFICIENT_AVAILABLE_MEMORY,
            LocalModelMemoryPolicy.validate(
                modelSizeBytes = modelBytes,
                availableMemoryBytes = required - 1L,
                systemLowMemory = false,
            ),
        )
    }

    @Test
    fun rejectsInitializationWhenAndroidReportsLowMemory() {
        assertEquals(
            LocalModelMemoryPolicy.SYSTEM_LOW_MEMORY,
            LocalModelMemoryPolicy.validate(
                modelSizeBytes = 512L * 1_024L * 1_024L,
                availableMemoryBytes = 8L * 1_024L * 1_024L * 1_024L,
                systemLowMemory = true,
            ),
        )
    }

    @Test
    fun rejectsUnavailableMemoryMeasurements() {
        assertEquals(
            LocalModelMemoryPolicy.MEMORY_UNAVAILABLE,
            LocalModelMemoryPolicy.validate(
                modelSizeBytes = 512L * 1_024L * 1_024L,
                availableMemoryBytes = -1L,
                systemLowMemory = false,
            ),
        )
    }

    @Test
    fun rejectsModelsAboveTheTargetDeviceImportCeiling() {
        assertEquals(
            LocalModelMemoryPolicy.INVALID_MODEL_SIZE,
            LocalModelMemoryPolicy.validate(
                modelSizeBytes = 3_660_000_000L,
                availableMemoryBytes = Long.MAX_VALUE,
                systemLowMemory = false,
            ),
        )
    }

    @Test
    fun rejectsInvalidModelSizesAndArithmeticOverflow() {
        assertEquals(
            LocalModelMemoryPolicy.INVALID_MODEL_SIZE,
            LocalModelMemoryPolicy.validate(0L, Long.MAX_VALUE, false),
        )
        assertEquals(
            LocalModelMemoryPolicy.INVALID_MODEL_SIZE,
            LocalModelMemoryPolicy.validate(Long.MAX_VALUE, Long.MAX_VALUE, false),
        )
    }
}
