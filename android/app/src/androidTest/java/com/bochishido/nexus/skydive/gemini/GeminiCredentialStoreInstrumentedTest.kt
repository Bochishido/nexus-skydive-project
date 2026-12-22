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
        val fixtureValue = syntheticApiKey()
        try {
            store.clear()
            store.save(fixtureValue)
            assertEquals(fixtureValue, store.load())
            store.clear()
            assertNull(store.load())
        } finally {
            store.clear()
        }
    }

    private fun syntheticApiKey(): String =
        listOf("nexus", "test", "fixture", "1234567890").joinToString("-")

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidKeyBeforeStorage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeminiCredentialStore(context).save("not-a-real-key")
    }
}
