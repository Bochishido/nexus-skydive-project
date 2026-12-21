package com.bochishido.nexus.skydive.gemini

import org.json.JSONObject

data class GeminiSseResult(
    val text: String = "",
    val interactionCompleted: Boolean = false,
)

class GeminiStreamException(val code: String) : Exception(code)

/** Parses the documented event stream used by the Gemini Interactions API. */
object GeminiSseParser {
    fun parse(data: String, eventNameHint: String = ""): GeminiSseResult {
        val payload = data.trim()
        if (payload.isEmpty() || payload == "[DONE]") return GeminiSseResult()
        val root = try {
            JSONObject(payload)
        } catch (_: Exception) {
            throw GeminiStreamException(GeminiProviderPolicy.STREAM_MALFORMED)
        }

        if (root.has("error")) {
            throw GeminiStreamException(GeminiProviderPolicy.INTERACTION_FAILED)
        }

        val eventType = root.optString("event_type")
            .ifBlank { root.optString("type") }
            .ifBlank { eventNameHint }

        return when (eventType) {
            "step.delta" -> {
                val delta = root.optJSONObject("delta")
                val deltaType = delta?.optString("type").orEmpty()
                if (deltaType != "text") {
                    GeminiSseResult()
                } else {
                    GeminiSseResult(text = delta?.optString("text").orEmpty())
                }
            }
            "interaction.completed" -> {
                val interaction = root.optJSONObject("interaction")
                val status = interaction?.optString("status")
                    ?.ifBlank { root.optString("status") }
                    .orEmpty()
                when (status) {
                    "completed" -> GeminiSseResult(interactionCompleted = true)
                    "incomplete" -> throw GeminiStreamException(GeminiProviderPolicy.STREAM_LIMIT_EXCEEDED)
                    else -> throw GeminiStreamException(GeminiProviderPolicy.INTERACTION_FAILED)
                }
            }
            "interaction.failed", "error" ->
                throw GeminiStreamException(GeminiProviderPolicy.INTERACTION_FAILED)
            else -> GeminiSseResult()
        }
    }

    /** Small compatibility helper for parser-focused tests. */
    fun extractText(data: String): String = parse(data).text
}
