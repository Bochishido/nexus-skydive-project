package com.bochishido.nexus.skydive.chat

import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64

enum class SkydiveChatRole {
    USER,
    ASSISTANT,
}

/** A bounded, display-safe transcript item. */
data class SkydiveChatMessage(
    val id: String,
    val role: SkydiveChatRole,
    val text: String,
    val createdAtEpochMillis: Long,
)

/**
 * Keeps local chat history small and deterministic. The native LiteRT-LM
 * Conversation is still the source of model context; this policy bounds only
 * the transcript retained by the Android UI and private history file.
 */
object ChatHistoryPolicy {
    const val MAX_MESSAGES = 80
    const val MAX_MESSAGE_CHARACTERS = 16_384
    const val MAX_TOTAL_CHARACTERS = 64_000

    fun boundedText(text: String, maxCharacters: Int = MAX_MESSAGE_CHARACTERS): String {
        require(maxCharacters > 0)
        if (text.length <= maxCharacters) return text
        var endIndex = maxCharacters
        if (
            endIndex > 0 &&
            Character.isHighSurrogate(text[endIndex - 1]) &&
            endIndex < text.length &&
            Character.isLowSurrogate(text[endIndex])
        ) {
            endIndex -= 1
        }
        return text.substring(0, endIndex)
    }

    fun boundedTailText(text: String, maxCharacters: Int): String {
        require(maxCharacters > 0)
        if (text.length <= maxCharacters) return text
        var startIndex = text.length - maxCharacters
        if (
            startIndex > 0 &&
            Character.isLowSurrogate(text[startIndex]) &&
            Character.isHighSurrogate(text[startIndex - 1])
        ) {
            startIndex += 1
        }
        return text.substring(startIndex)
    }

    fun shouldAutoFollowStreamingMessage(lastVisibleItemIndex: Int, latestMessageIndex: Int): Boolean =
        latestMessageIndex >= 0 && lastVisibleItemIndex >= latestMessageIndex

    fun bounded(messages: List<SkydiveChatMessage>): List<SkydiveChatMessage> {
        val result = messages
            .asSequence()
            .filter { it.id.isNotBlank() && it.text.isNotBlank() }
            .map { it.copy(text = boundedText(it.text)) }
            .toList()
            .takeLast(MAX_MESSAGES)
            .toMutableList()

        var totalCharacters = result.sumOf { it.text.length }
        while (result.size > 1 && totalCharacters > MAX_TOTAL_CHARACTERS) {
            totalCharacters -= result.removeAt(0).text.length
        }
        return result
    }
}

/**
 * App-private transcript storage. Records use URL-safe Base64 fields so
 * Burmese, English, newlines and delimiter characters round-trip without a
 * third-party serialization dependency. Writes replace the previous file
 * atomically where the filesystem supports it.
 */
class SkydiveChatHistoryStore(private val file: File) {
    fun read(): List<SkydiveChatMessage> {
        if (!file.isFile) return emptyList()
        return runCatching { ChatHistoryCodec.decode(file.readText(Charsets.UTF_8)) }
            .getOrDefault(emptyList())
    }

    fun write(messages: List<SkydiveChatMessage>) {
        val parent = file.absoluteFile.parentFile
        check(parent != null && (parent.isDirectory || parent.mkdirs())) {
            "Unable to create the private chat-history directory."
        }

        val temporary = File(parent, "${file.name}.tmp")
        val payload = ChatHistoryCodec.encode(messages)
        FileOutputStream(temporary).use { stream ->
            stream.write(payload.toByteArray(Charsets.UTF_8))
            stream.flush()
            stream.fd.sync()
        }

        try {
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }
}

internal object ChatHistoryCodec {
    private const val HEADER = "NEXUS_CHAT_V1"
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun encode(messages: List<SkydiveChatMessage>): String = buildString {
        append(HEADER).append('\n')
        ChatHistoryPolicy.bounded(messages).forEach { message ->
            append(encodeField(message.id)).append('\t')
            append(message.role.name).append('\t')
            append(message.createdAtEpochMillis).append('\t')
            append(encodeField(message.text)).append('\n')
        }
    }

    fun decode(value: String): List<SkydiveChatMessage> {
        val lines = value.lineSequence().iterator()
        if (!lines.hasNext() || lines.next() != HEADER) return emptyList()

        val restored = mutableListOf<SkydiveChatMessage>()
        while (lines.hasNext()) {
            val fields = lines.next().split('\t', limit = 4)
            if (fields.size != 4) continue
            val message = runCatching {
                SkydiveChatMessage(
                    id = decodeField(fields[0]),
                    role = SkydiveChatRole.valueOf(fields[1]),
                    text = decodeField(fields[3]),
                    createdAtEpochMillis = fields[2].toLong(),
                )
            }.getOrNull() ?: continue
            restored += message
        }
        return ChatHistoryPolicy.bounded(restored)
    }

    private fun encodeField(value: String): String =
        encoder.encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decodeField(value: String): String =
        String(decoder.decode(value), Charsets.UTF_8)
}
