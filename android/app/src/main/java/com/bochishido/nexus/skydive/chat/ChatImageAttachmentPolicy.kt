package com.bochishido.nexus.skydive.chat

/** Pure validation for user-selected, one-shot local chat photo attachments. */
object ChatImageAttachmentPolicy {
    const val MAX_SOURCE_IMAGE_BYTES = 24L * 1024L * 1024L

    private val supportedMimeTypes = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

    fun isSupportedMimeType(mimeType: String?): Boolean =
        mimeType?.substringBefore(';')?.trim()?.lowercase() in supportedMimeTypes

    fun isSourceSizeAllowed(bytes: Long): Boolean =
        bytes in 1L..MAX_SOURCE_IMAGE_BYTES

    fun safeDisplayName(candidate: String?): String {
        val safe = candidate.orEmpty()
            .substringAfterLast('/')
            .filterNot { it.isISOControl() }
            .trim()
            .take(80)
        return safe.ifBlank { "Selected photo" }
    }
}
