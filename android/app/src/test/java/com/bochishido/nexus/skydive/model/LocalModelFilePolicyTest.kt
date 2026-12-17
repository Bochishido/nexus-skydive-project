package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalModelFilePolicyTest {
    @Test
    fun acceptsAReasonableLiteRtLmFileWithStorageHeadroom() {
        val fileBytes = 2_900_000_000L

        assertNull(
            LocalModelFilePolicy.validate(
                displayName = "gemma-3n-e2b-it.litertlm",
                fileBytes = fileBytes,
                usableBytes = fileBytes + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES,
            ),
        )
    }

    @Test
    fun rejectsThePreviouslyAcceptedThreePointSixSixGigabyteModel() {
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_SIZE,
            LocalModelFilePolicy.validate(
                "gemma-3n-e2b-it.litertlm",
                3_660_000_000L,
                Long.MAX_VALUE,
            ),
        )
    }

    @Test
    fun rejectsUnsupportedOrMissingFileNames() {
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_NAME,
            LocalModelFilePolicy.validate("model.bin", 2_000L, 1_000_000L),
        )
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_NAME,
            LocalModelFilePolicy.validate(null, 2_000L, 1_000_000L),
        )
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_NAME,
            LocalModelFilePolicy.validate("   ", 2_000L, 1_000_000L),
        )
    }

    @Test
    fun rejectsEmptyTruncatedOrOversizedModels() {
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_SIZE,
            LocalModelFilePolicy.validate("model.litertlm", 0L, 1_000_000L),
        )
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_SIZE,
            LocalModelFilePolicy.validate("model.litertlm", 128L, 1_000_000L),
        )
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_SIZE,
            LocalModelFilePolicy.validate(
                "model.litertlm",
                LocalModelFilePolicy.MAX_MODEL_BYTES + 1L,
                Long.MAX_VALUE,
            ),
        )
    }

    @Test
    fun acceptsUnknownSizeWhenMinimumHeadroomIsAvailable() {
        assertNull(
            LocalModelFilePolicy.validate(
                "model.litertlm",
                LocalModelFilePolicy.UNKNOWN_SIZE_BYTES,
                LocalModelFilePolicy.MIN_MODEL_BYTES + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES,
            ),
        )
        assertEquals(
            LocalModelFilePolicy.INSUFFICIENT_STORAGE,
            LocalModelFilePolicy.validate(
                "model.litertlm",
                LocalModelFilePolicy.UNKNOWN_SIZE_BYTES,
                LocalModelFilePolicy.MIN_MODEL_BYTES + LocalModelFilePolicy.MIN_FREE_HEADROOM_BYTES - 1L,
            ),
        )
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_SIZE,
            LocalModelFilePolicy.validate("model.litertlm", -2L, Long.MAX_VALUE),
        )
    }

    @Test
    fun rejectsKnownLengthWhenStorageDoesNotIncludeHeadroom() {
        assertEquals(
            LocalModelFilePolicy.INSUFFICIENT_STORAGE,
            LocalModelFilePolicy.validate(
                "model.litertlm",
                4_000_000L,
                4_000_000L,
            ),
        )
    }

    @Test
    fun rejectsLongOverflowInsteadOfAcceptingInsufficientStorage() {
        assertEquals(
            LocalModelFilePolicy.INVALID_FILE_SIZE,
            LocalModelFilePolicy.validate(
                "model.litertlm",
                Long.MAX_VALUE - 10L,
                Long.MAX_VALUE,
            ),
        )
    }
}
