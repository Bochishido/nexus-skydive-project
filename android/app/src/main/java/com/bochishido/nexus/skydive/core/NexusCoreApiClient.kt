package com.bochishido.nexus.skydive.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import android.util.Base64
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONObject

data class CoreConnectionConfig(
    val baseUrl: String,
    val accessToken: String,
) {
    override fun toString(): String =
        "CoreConnectionConfig(baseUrl=$baseUrl, accessToken=[REDACTED])"
}

data class CoreConnectionStatus(
    val status: String,
    val service: String,
    val provider: String,
    val model: String,
    val authenticated: Boolean,
    val planExecutionEnabled: Boolean,
)

data class CoreAudioTranscriptionResult(
    val requestId: String,
    val transcript: String,
    val model: String,
    val durationMs: Long,
    val latencyMs: Long?,
)

data class CorePlanStep(
    val title: String,
    val action: String,
    val acceptanceCriteria: String,
    val risk: String,
)

data class CorePlanResult(
    val requestId: String,
    val title: String,
    val summary: String,
    val steps: List<CorePlanStep>,
    val verification: List<String>,
    val unknowns: List<String>,
    val usageTotalTokens: Long?,
    val latencyMs: Long?,
    val executed: Boolean,
) {
    fun toDisplayText(): String = buildString {
        appendLine(title)
        appendLine()
        appendLine(summary)
        steps.forEachIndexed { index, step ->
            appendLine()
            appendLine("${index + 1}. ${step.title}")
            appendLine(step.action)
            appendLine("Acceptance: ${step.acceptanceCriteria}")
            appendLine("Risk: ${step.risk}")
        }
        if (verification.isNotEmpty()) {
            appendLine()
            appendLine("Verification")
            verification.forEach { appendLine("• $it") }
        }
        if (unknowns.isNotEmpty()) {
            appendLine()
            appendLine("Unknowns")
            unknowns.forEach { appendLine("• $it") }
        }
        appendLine()
        appendLine("Proposal only. No task steps were executed.")
    }
}

class CoreApiException(
    val code: String,
    message: String,
    val httpStatus: Int? = null,
) : IOException(message)

/**
 * Small synchronous HTTPS client. Call only from Dispatchers.IO. Redirects are
 * disabled so a bearer token can never be forwarded to another origin.
 */
class NexusCoreApiClient(
    private val config: CoreConnectionConfig,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 45_000,
) {
    fun testConnection(): CoreConnectionStatus {
        val json = request(
            method = "GET",
            path = "/api/connection",
            body = null,
            timeoutMs = readTimeoutMs,
        )
        return CoreConnectionStatus(
            status = json.optString("status", "UNKNOWN"),
            service = json.optString("service", "NEXUS Core"),
            provider = json.optString("provider", ""),
            model = json.optString("model", ""),
            authenticated = json.optBoolean("authenticated", false),
            planExecutionEnabled = json.optBoolean("planExecutionEnabled", false),
        )
    }

    /**
     * Reads the Worker-side audio gate. The returned flag is an administrator
     * attestation/configuration check, not an independent Cloudflare billing
     * account or usage verification.
     */
    fun isAudioTranscriptionEnabled(): Boolean {
        val json = request(
            method = "GET",
            path = "/api/health",
            body = null,
            timeoutMs = readTimeoutMs,
        )
        return json.optBoolean("audioTranscriptionEnabled", false)
    }

    fun createPlan(
        objective: String,
        taskType: String = "general",
        successCriteria: String = "",
        context: String = "",
    ): CorePlanResult {
        if (objective.trim().length !in 8..4_000) {
            throw CoreApiException("INVALID_OBJECTIVE", "Describe the task using 8 to 4,000 characters.")
        }
        if (taskType !in ALLOWED_TASK_TYPES) {
            throw CoreApiException("INVALID_TASK_TYPE", "The selected task category is not supported.")
        }
        if (successCriteria.length > 1_000 || context.length > 2_000) {
            throw CoreApiException("INPUT_TOO_LARGE", "The success criteria or context is too long.")
        }

        val requestBody = JSONObject()
            .put("objective", objective.trim())
            .put("taskType", taskType)
            .put("successCriteria", successCriteria.trim())
            .put("context", context.trim())
        val json = request(
            method = "POST",
            path = "/api/plan",
            body = requestBody,
            timeoutMs = readTimeoutMs,
        )
        if (!json.optBoolean("ok", false)) {
            throw CoreApiException("INVALID_PLAN_RESPONSE", "NEXUS Core returned an invalid plan response.")
        }

        val executedField = json.opt("executed") as? Boolean
            ?: throw CoreApiException("INVALID_PLAN_RESPONSE", "NEXUS Core did not explicitly confirm proposal-only execution status.")
        if (executedField) {
            throw CoreApiException("UNEXPECTED_EXECUTION_FLAG", "NEXUS Core unexpectedly marked a proposal as executed. The response was rejected.")
        }
        val requestId = json.optString("requestId").takeIf { it.isNotBlank() }
            ?: throw CoreApiException("INVALID_PLAN_RESPONSE", "NEXUS Core did not return a request identifier.")
        val plan = json.optJSONObject("plan")
            ?: throw CoreApiException("INVALID_PLAN_RESPONSE", "NEXUS Core did not return a structured plan.")
        val title = plan.optString("title").trim()
        val summary = plan.optString("summary").trim()
        if (title.isBlank() || summary.isBlank()) {
            throw CoreApiException("INVALID_PLAN_RESPONSE", "NEXUS Core returned an incomplete plan header.")
        }
        val rawSteps = plan.optJSONArray("steps") ?: JSONArray()
        val steps = buildList {
            for (index in 0 until rawSteps.length()) {
                val step = rawSteps.optJSONObject(index) ?: continue
                add(
                    CorePlanStep(
                        title = step.optString("title", ""),
                        action = step.optString("action", ""),
                        acceptanceCriteria = step.optString("acceptance_criteria", ""),
                        risk = step.optString("risk", ""),
                    ),
                )
            }
        }
        if (steps.size !in 3..6 || steps.any {
                it.title.isBlank() || it.action.isBlank() ||
                    it.acceptanceCriteria.isBlank() || it.risk.isBlank()
            }
        ) {
            throw CoreApiException("INVALID_PLAN_RESPONSE", "NEXUS Core returned a plan that failed local validation.")
        }

        val usage = json.optJSONObject("usage")
        return CorePlanResult(
            requestId = requestId,
            title = title,
            summary = summary,
            steps = steps,
            verification = plan.readStringArray("verification"),
            unknowns = plan.readStringArray("unknowns"),
            usageTotalTokens = if (usage?.has("totalTokens") == true && !usage.isNull("totalTokens")) {
                usage.optLong("totalTokens")
            } else {
                null
            },
            latencyMs = if (json.has("latencyMs")) json.optLong("latencyMs") else null,
            executed = executedField,
        )
    }

    /**
     * Sends one bounded WAV chunk to the authenticated Core transcription route.
     * The payload is encoded in memory only; this client never writes audio to disk.
     */
    fun transcribeAudioChunk(wavPcm16Mono: ByteArray, durationMs: Long): CoreAudioTranscriptionResult {
        if (wavPcm16Mono.size !in (MIN_AUDIO_WAV_BYTES..MAX_AUDIO_WAV_BYTES) ||
            durationMs !in MIN_AUDIO_DURATION_MS..MAX_AUDIO_DURATION_MS
        ) {
            throw CoreApiException(
                "INVALID_AUDIO_CHUNK",
                "Audio chunks must be 1–10 seconds of 16 kHz mono PCM16 WAV.",
            )
        }
        if (!isCanonicalAudioWav(wavPcm16Mono, durationMs)) {
            throw CoreApiException("INVALID_AUDIO_WAV", "The audio chunk is not a valid 16 kHz mono PCM16 WAV.")
        }

        val body = JSONObject()
            .put("audioBase64", Base64.encodeToString(wavPcm16Mono, Base64.NO_WRAP))
            .put("durationMs", durationMs)
        val json = request(
            method = "POST",
            path = "/api/audio/transcribe",
            body = body,
            timeoutMs = AUDIO_REQUEST_TIMEOUT_MS,
            maxRequestBytes = MAX_AUDIO_REQUEST_BYTES,
        )
        if (!json.optBoolean("ok", false)) {
            val error = json.optJSONObject("error")
            val code = error?.optString("code")?.takeIf { it.isNotBlank() } ?: "INVALID_AUDIO_RESPONSE"
            val message = error?.optString("message")?.takeIf { it.isNotBlank() }
                ?: "NEXUS Core did not return a valid transcription."
            throw CoreApiException(code, message)
        }

        val requestId = json.optString("requestId").takeIf { it.isNotBlank() }
            ?: throw CoreApiException("INVALID_AUDIO_RESPONSE", "Core did not return a transcription request ID.")
        val transcript = json.optString("transcript").trim()
        if (transcript.isBlank() || transcript.length > MAX_TRANSCRIPT_CHARS) {
            throw CoreApiException("INVALID_AUDIO_RESPONSE", "Core returned an empty or oversized transcription.")
        }
        val responseDuration = json.optLong("durationMs", -1L)
        if (responseDuration != durationMs) {
            throw CoreApiException("INVALID_AUDIO_RESPONSE", "Core returned mismatched audio duration metadata.")
        }
        val model = json.optString("model").takeIf { it.isNotBlank() }
            ?: throw CoreApiException("INVALID_AUDIO_RESPONSE", "Core did not identify its transcription model.")
        return CoreAudioTranscriptionResult(
            requestId = requestId,
            transcript = transcript,
            model = model,
            durationMs = responseDuration,
            latencyMs = if (json.has("latencyMs")) json.optLong("latencyMs") else null,
        )
    }

    private fun isCanonicalAudioWav(wav: ByteArray, durationMs: Long): Boolean {
        if (wav.size < WAV_HEADER_BYTES) return false
        fun ascii(offset: Int, value: String): Boolean {
            if (offset + value.length > wav.size) return false
            return value.indices.all { wav[offset + it].toInt().toChar() == value[it] }
        }
        fun uint16(offset: Int): Int =
            (wav[offset].toInt() and 0xff) or ((wav[offset + 1].toInt() and 0xff) shl 8)
        fun uint32(offset: Int): Long =
            (wav[offset].toLong() and 0xff) or
                ((wav[offset + 1].toLong() and 0xff) shl 8) or
                ((wav[offset + 2].toLong() and 0xff) shl 16) or
                ((wav[offset + 3].toLong() and 0xff) shl 24)

        val dataBytes = uint32(40)
        return ascii(0, "RIFF") &&
            uint32(4) == wav.size.toLong() - 8L &&
            ascii(8, "WAVE") &&
            ascii(12, "fmt ") &&
            uint32(16) == 16L &&
            uint16(20) == 1 &&
            uint16(22) == 1 &&
            uint32(24) == 16_000L &&
            uint32(28) == 32_000L &&
            uint16(32) == 2 &&
            uint16(34) == 16 &&
            ascii(36, "data") &&
            dataBytes == wav.size.toLong() - WAV_HEADER_BYTES &&
            dataBytes in MIN_AUDIO_DATA_BYTES..MAX_AUDIO_DATA_BYTES &&
            dataBytes % 2L == 0L &&
            dataBytes / 32L == durationMs
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject?,
        timeoutMs: Int,
        maxRequestBytes: Int = MAX_REQUEST_BYTES,
    ): JSONObject {
        val endpoint = CoreEndpointPolicy.resolveEndpoint(config.baseUrl, path)
            ?: throw CoreApiException("INVALID_CORE_ENDPOINT", "The NEXUS Core Worker URL is invalid.")
        if (!CoreEndpointPolicy.isValidAccessToken(config.accessToken)) {
            throw CoreApiException("INVALID_CORE_TOKEN", "The saved NEXUS Core access token is invalid.")
        }

        val connection = try {
            URL(endpoint).openConnection() as? HttpsURLConnection
                ?: throw CoreApiException("HTTPS_REQUIRED", "NEXUS Core connections must use HTTPS.")
        } catch (error: CoreApiException) {
            throw error
        } catch (_: Exception) {
            throw CoreApiException("CONNECTION_FAILED", "Could not create a secure connection to NEXUS Core.")
        }

        try {
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = timeoutMs
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.doInput = true
            connection.setRequestProperty("Authorization", "Bearer ${config.accessToken}")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-store")

            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val payload = body.toString().toByteArray(Charsets.UTF_8)
                if (payload.size > maxRequestBytes) {
                    throw CoreApiException("REQUEST_TOO_LARGE", "The request exceeds the NEXUS Core size limit.")
                }
                connection.outputStream.use { output -> output.write(payload) }
            }

            val status = connection.responseCode
            if (status in 300..399) {
                throw CoreApiException("REDIRECT_BLOCKED", "NEXUS Core redirected the request. Redirects are blocked for credential safety.", status)
            }

            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.use { readBoundedUtf8(it, MAX_RESPONSE_BYTES) }.orEmpty()
            val response = try {
                JSONObject(responseText)
            } catch (_: Exception) {
                throw CoreApiException("INVALID_CORE_RESPONSE", "NEXUS Core returned an invalid response.", status)
            }

            if (status !in 200..299) {
                val errorObject = response.optJSONObject("error")
                val code = errorObject?.optString("code")
                    ?.takeIf { it.isNotBlank() }
                    ?: response.optString("status").takeIf { it.isNotBlank() }
                    ?: response.optString("error").takeIf { it.isNotBlank() }
                    ?: "CORE_HTTP_$status"
                val message = errorObject?.optString("message")
                    ?.takeIf { it.isNotBlank() }
                    ?: defaultErrorMessage(code, status)
                throw CoreApiException(code, message.take(MAX_ERROR_CHARS), status)
            }
            return response
        } catch (error: CoreApiException) {
            throw error
        } catch (_: java.net.SocketTimeoutException) {
            throw CoreApiException("CORE_TIMEOUT", "NEXUS Core did not respond before the request timed out.")
        } catch (_: IOException) {
            throw CoreApiException("CORE_NETWORK_ERROR", "Could not reach NEXUS Core. Check the connection and Worker URL.")
        } catch (_: Exception) {
            throw CoreApiException("CORE_REQUEST_FAILED", "The NEXUS Core request failed.")
        } finally {
            connection.disconnect()
        }
    }

    private fun defaultErrorMessage(code: String, status: Int): String = when (code) {
        "AUTH_REQUIRED" -> "The NEXUS Core token was rejected."
        "AI_BINDING_MISSING" -> "The Core Worker is reachable, but its Workers AI binding is not configured."
        "AI_DAILY_ADMISSION_LIMIT" -> "NEXUS has reached its configured daily free-inference request cap."
        "AI_CONCURRENCY_LIMIT" -> "NEXUS is handling its maximum number of simultaneous inference requests."
        "EMERGENCY_STOP_ACTIVE" -> "NEXUS Core emergency stop is active."
        "TASK_TOKEN_BUDGET_EXCEEDED", "GLOBAL_TOKEN_BUDGET_EXCEEDED" ->
            "The NEXUS inference token budget has been reached."
        else -> "NEXUS Core rejected the request (HTTP $status)."
    }

    private fun readBoundedUtf8(input: java.io.InputStream, maxBytes: Int): String {
        val output = ByteArrayOutputStream(minOf(maxBytes, 8_192))
        val buffer = ByteArray(DEFAULT_BUFFER_BYTES)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            total += count
            if (total > maxBytes) {
                throw CoreApiException("RESPONSE_TOO_LARGE", "NEXUS Core returned a response above the allowed size.")
            }
            output.write(buffer, 0, count)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun JSONObject.readStringArray(name: String): List<String> {
        val values = optJSONArray(name) ?: return emptyList()
        return buildList {
            for (index in 0 until values.length()) {
                val value = values.optString(index).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    companion object {
        private const val MAX_REQUEST_BYTES = 16 * 1024
        private const val MAX_AUDIO_REQUEST_BYTES = 460_000
        private const val MAX_AUDIO_WAV_BYTES = 320_044
        private const val MIN_AUDIO_WAV_BYTES = 32_044
        private const val MIN_AUDIO_DATA_BYTES = 32_000L
        private const val MAX_AUDIO_DATA_BYTES = 320_000L
        private const val MIN_AUDIO_DURATION_MS = 1_000L
        private const val MAX_AUDIO_DURATION_MS = 10_000L
        private const val AUDIO_REQUEST_TIMEOUT_MS = 90_000
        private const val MAX_TRANSCRIPT_CHARS = 8_000
        private const val WAV_HEADER_BYTES = 44
        private const val MAX_RESPONSE_BYTES = 512 * 1024
        private const val MAX_ERROR_CHARS = 240
        private const val DEFAULT_BUFFER_BYTES = 8 * 1024
        private val ALLOWED_TASK_TYPES = setOf("research", "engineering", "science", "general")
    }
}
