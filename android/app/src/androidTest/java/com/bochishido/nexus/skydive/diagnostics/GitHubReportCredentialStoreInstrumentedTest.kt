package com.bochishido.nexus.skydive.diagnostics

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Uses a synthetic fixture only. No GitHub network request is made. */
@RunWith(AndroidJUnit4::class)
class GitHubReportCredentialStoreInstrumentedTest {
    @Test
    fun fineGrainedTokenIsEncryptedByAndroidKeystoreAndForgotten() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = GitHubReportCredentialStore(context)
        val preferences = context.getSharedPreferences(
            "nexus_github_report_secure_settings",
            Context.MODE_PRIVATE,
        )
        val token = listOf(
            "github",
            "pat",
            "abcdefghijklmnopqrstuvwxyz0123456789",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
        ).joinToString("_")

        try {
            store.clear()
            store.save(token)

            val encrypted = preferences.getString("encrypted_report_token_v1", null)
            assertNotNull(encrypted)
            assertFalse("The raw token must never be stored in preferences.", encrypted!!.contains(token))
            assertEquals(token, store.load())

            store.clear()
            assertNull(store.load())
            assertNull(preferences.getString("encrypted_report_token_v1", null))
        } finally {
            store.clear()
        }
    }
}
