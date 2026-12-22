package com.bochishido.nexus.skydive.diagnostics

import org.json.JSONObject

object GitHubReportPolicy {
    const val OWNER = "Bochishido"
    const val REPOSITORY = "nexus-skydive-project"
    const val FULL_NAME = "$OWNER/$REPOSITORY"
    const val REPORT_BRANCH = "nexus-device-reports"
    const val REPORT_DIRECTORY = "qa/device-self-tests"
    const val API_ROOT = "/repos/$OWNER/$REPOSITORY"
    const val MAX_TOKEN_CHARACTERS = 512

    fun normalizeFineGrainedToken(value: String): String? {
        val candidate = value.trim()
        if (candidate.length !in 40..MAX_TOKEN_CHARACTERS) return null
        if (!candidate.startsWith("github_pat_")) return null
        if (candidate.any { it.isWhitespace() || it.isISOControl() }) return null
        val suffix = candidate.removePrefix("github_pat_")
        if (!suffix.matches(Regex("^[A-Za-z0-9_]+$"))) return null
        return candidate
    }

    fun reportFilePath(serializedReport: String): String {
        require(DeviceSelfTestReportSerializer.isValidSerialized(serializedReport)) {
            "GITHUB_REPORT_INVALID_DIAGNOSTIC"
        }
        val payload = JSONObject(serializedReport).getJSONObject("payload")
        val reportId = payload.getString("reportId")
        val createdAt = payload.getLong("createdAtEpochMs")
        require(reportId.matches(Regex("^[A-Za-z0-9-]{1,64}$")) && createdAt > 0L) {
            "GITHUB_REPORT_INVALID_IDENTITY"
        }
        return "$REPORT_DIRECTORY/$createdAt-$reportId.json"
    }
}

class GitHubDeviceReportException(val code: String) : Exception(code)

data class GitHubDeviceReportUploadResult(
    val repository: String,
    val branch: String,
    val filePath: String,
    val fileUrl: String,
    val commitSha: String?,
    val alreadyPresent: Boolean,
)
