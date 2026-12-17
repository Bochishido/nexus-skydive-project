package com.bochishido.nexus.skydive.tts

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NaraTtsVoiceStoreTest {
    @Test
    fun anEmptyPrivateDirectoryDoesNotClaimAnyVoiceIsInstalled() {
        val root = Files.createTempDirectory("nexus-nara-voices").toFile()
        val store = NaraTtsVoiceStore(root)

        assertFalse(store.verifyVoice("shoon"))
        assertTrue(store.installedVoiceIds().isEmpty())

        root.deleteRecursively()
    }

    @Test
    fun voicePathsCannotEscapeThePrivateVoiceDirectory() {
        val root = Files.createTempDirectory("nexus-nara-paths").toFile()
        val store = NaraTtsVoiceStore(root)

        assertThrows(IllegalArgumentException::class.java) {
            store.voiceDirectory("../shoon")
        }
        assertFalse(store.verifyVoice("../shoon"))

        root.deleteRecursively()
    }

    @Test
    fun installedVoiceListOnlyContainsCatalogEntries() {
        val root = Files.createTempDirectory("nexus-nara-installed").toFile()
        val store = NaraTtsVoiceStore(root)

        assertTrue(store.installedVoiceIds().all { NaraTtsVoiceCatalog.find(it) != null })

        root.deleteRecursively()
    }
}
