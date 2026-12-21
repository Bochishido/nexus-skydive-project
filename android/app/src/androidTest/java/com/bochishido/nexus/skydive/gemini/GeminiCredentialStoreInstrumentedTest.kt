package com.bochishido.nexus.skydive.gemini

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GeminiCredentialStoreInstrumentedTest {
    @Test
    fun encryptsRestoresAndForgetsSyntheticApiKey() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = GeminiCredentialStore(context)
        val syntheticKey = "nexusSyntheticGeminiKey_1234567890abcdef"
        try {
            store.clear()
            store.save(syntheticKey)
            assertEquals(syntheticKey, store.load())
            store.clear()
            assertNull(store.load())
        } finally {
            store.clear()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidKeyBeforeStorage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeminiCredentialStore(context).save("not-a-real-key")
    }
}
