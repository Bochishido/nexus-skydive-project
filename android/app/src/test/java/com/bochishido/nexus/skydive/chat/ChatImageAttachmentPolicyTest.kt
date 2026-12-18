package com.bochishido.nexus.skydive.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatImageAttachmentPolicyTest {
    @Test
    fun allowsOnlyRasterImageTypesSupportedByTheLocalDecoder() {
        assertTrue(ChatImageAttachmentPolicy.isSupportedMimeType("image/jpeg"))
        assertTrue(ChatImageAttachmentPolicy.isSupportedMimeType("image/jpg"))
        assertTrue(ChatImageAttachmentPolicy.isSupportedMimeType("image/png"))
        assertTrue(ChatImageAttachmentPolicy.isSupportedMimeType("image/webp"))
        assertTrue(ChatImageAttachmentPolicy.isSupportedMimeType(" IMAGE/PNG "))
        assertFalse(ChatImageAttachmentPolicy.isSupportedMimeType("image/heic"))
        assertFalse(ChatImageAttachmentPolicy.isSupportedMimeType("image/gif"))
        assertFalse(ChatImageAttachmentPolicy.isSupportedMimeType("application/pdf"))
        assertFalse(ChatImageAttachmentPolicy.isSupportedMimeType(null))
    }

    @Test
    fun enforcesNonEmptyTwentyFourMiBSourceBound() {
        assertFalse(ChatImageAttachmentPolicy.isSourceSizeAllowed(0L))
        assertTrue(ChatImageAttachmentPolicy.isSourceSizeAllowed(1L))
        assertTrue(ChatImageAttachmentPolicy.isSourceSizeAllowed(ChatImageAttachmentPolicy.MAX_SOURCE_IMAGE_BYTES))
        assertFalse(ChatImageAttachmentPolicy.isSourceSizeAllowed(ChatImageAttachmentPolicy.MAX_SOURCE_IMAGE_BYTES + 1L))
    }

    @Test
    fun displayNamesAreBoundedAndDoNotRetainPathOrControlCharacters() {
        assertEquals("photo.png", ChatImageAttachmentPolicy.safeDisplayName("/private/pictures/photo.png"))
        assertEquals("Selected photo", ChatImageAttachmentPolicy.safeDisplayName("  "))
        assertEquals("safe.jpg", ChatImageAttachmentPolicy.safeDisplayName("safe\u0000.jpg"))
        assertEquals(80, ChatImageAttachmentPolicy.safeDisplayName("a".repeat(120)).length)
    }
}
