package com.bochishido.nexus.skydive.gemini

import org.json.JSONObject

/** Parses one Server-Sent Events data payload from Gemini streamGenerateContent. */
object GeminiSseParser {
    fun extractText(data: String): String {
        val payload = data.trim()
        if (payload.isEmpty() || payload == "[DONE]") return ""
        val root = try {
            JSONObject(payload)
        } catch (_: Exception) {
            throw IllegalArgumentException("GEMINI_STREAM_MALFORMED")
        }

        if (root.has("error")) {
            throw IllegalArgumentException("GEMINI_STREAM_ERROR")
        }
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val candidate = candidates.optJSONObject(0) ?: return ""
        val content = candidate.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        return buildString {
            for (index in 0 until parts.length()) {
                val part = parts.optJSONObject(index) ?: continue
                val text = part.optString("text", "")
                if (text.isNotEmpty()) append(text)
            }
        }
    }
}
