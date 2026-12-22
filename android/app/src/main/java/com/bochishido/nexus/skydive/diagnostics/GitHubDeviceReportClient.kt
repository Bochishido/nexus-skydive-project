package com.bochishido.nexus.skydive.diagnostics

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import org.json.JSONObject

/**
 * Uploads one already-reviewed, schema-validated device self-test report.
 * Writes only to a dedicated branch and fixed repository path.
 */
class GitHubDeviceReportClient(
    private val rawToken: String,
    private val connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    },
) {
    fun verifyRepositoryAccess() {
        val token = requireToken()
        val response = request(token, "GET", GitHubReportPolicy.API_ROOT)
        requireStatus(response, setOf(200))
        val repository = runCatching { JSONObject(response.body).optString("full_name") }.getOrDefault("")
        if (!repository.equals(GitHubReportPolicy.FULL_NAME, ignoreCase = true)) {
            throw GitHubDeviceReportException("GITHUB_REPORT_REPOSITORY_MISMATCH")
        }
    }

    fun uploadReport(serializedReport: String): GitHubDeviceReportUploadResult {
        val token = requireToken()
        if (!DeviceSelfTestReportSerializer.isValidSerialized(serializedReport)) {
            throw GitHubDeviceReportException("GITHUB_REPORT_INVALID_DIAGNOSTIC")
        }
        val payload = JSONObject(serializedReport).getJSONObject("payload")
        val reportId = payload.getString("reportId")
        val filePath = GitHubReportPolicy.reportFilePath(serializedReport)
        ensureReportBranch(token)

        val contentsPath = "${GitHubReportPolicy.API_ROOT}/contents/$filePath"
        val existing = request(
            token,
            "GET",
            "$contentsPath?ref=${encodeQuery(GitHubReportPolicy.REPORT_BRANCH)}",
        )
        if (existing.status == 200) {
            return alreadyPresentResult(
                responseBody = existing.body,
                serializedReport = serializedReport,
                filePath = filePath,
            )
        }
        if (existing.status != 404) requireStatus(existing, setOf(404))

        val encoded = Base64.getEncoder().encodeToString(serializedReport.toByteArray(Charsets.UTF_8))
        val requestBody = JSONObject()
            .put("message", "chore(qa): upload Android self-test $reportId")
            .put("content", encoded)
            .put("branch", GitHubReportPolicy.REPORT_BRANCH)
            .toString()
        val created = request(token, "PUT", contentsPath, requestBody)
        if (created.status == 422) {
            val raced = request(
                token,
                "GET",
                "$contentsPath?ref=${encodeQuery(GitHubReportPolicy.REPORT_BRANCH)}",
            )
            if (raced.status == 200) {
                return alreadyPresentResult(
                    responseBody = raced.body,
                    serializedReport = serializedReport,
                    filePath = filePath,
                )
            }
        }
        requireStatus(created, setOf(200, 201))
        val result = JSONObject(created.body)
        val content = result.optJSONObject("content")
        val commitSha = result.optJSONObject("commit")?.optString("sha")?.takeIf {
            it.matches(Regex("^[a-fA-F0-9]{40}$"))
        }
        val url = content?.optString("html_url")?.takeIf(::isGitHubUrl) ?: fallbackFileUrl(filePath)
        return GitHubDeviceReportUploadResult(
            repository = GitHubReportPolicy.FULL_NAME,
            branch = GitHubReportPolicy.REPORT_BRANCH,
            filePath = filePath,
            fileUrl = url,
            commitSha = commitSha,
            alreadyPresent = false,
        )
    }

    private fun alreadyPresentResult(
        responseBody: String,
        serializedReport: String,
        filePath: String,
    ): GitHubDeviceReportUploadResult {
        val existing = JSONObject(responseBody)
        if (existing.optString("encoding") != "base64") {
            throw GitHubDeviceReportException("GITHUB_REPORT_EXISTING_FILE_UNVERIFIABLE")
        }
        val encodedContent = existing.optString("content")
        if (encodedContent.isBlank()) {
            throw GitHubDeviceReportException("GITHUB_REPORT_EXISTING_FILE_UNVERIFIABLE")
        }
        val existingBytes = runCatching {
            Base64.getMimeDecoder().decode(encodedContent)
        }.getOrElse {
            throw GitHubDeviceReportException("GITHUB_REPORT_EXISTING_FILE_UNVERIFIABLE")
        }
        if (!existingBytes.contentEquals(serializedReport.toByteArray(Charsets.UTF_8))) {
            throw GitHubDeviceReportException("GITHUB_REPORT_PATH_CONFLICT")
        }
        val url = existing.optString("html_url").takeIf(::isGitHubUrl) ?: fallbackFileUrl(filePath)
        return GitHubDeviceReportUploadResult(
            repository = GitHubReportPolicy.FULL_NAME,
            branch = GitHubReportPolicy.REPORT_BRANCH,
            filePath = filePath,
            fileUrl = url,
            commitSha = null,
            alreadyPresent = true,
        )
    }

    private fun ensureReportBranch(token: String) {
        val reportRefPath = "${GitHubReportPolicy.API_ROOT}/git/ref/heads/${GitHubReportPolicy.REPORT_BRANCH}"
        val existing = request(token, "GET", reportRefPath)
        if (existing.status == 200) return
        if (existing.status != 404) requireStatus(existing, setOf(404))

        val repositoryResponse = request(token, "GET", GitHubReportPolicy.API_ROOT)
        requireStatus(repositoryResponse, setOf(200))
        val defaultBranch = runCatching {
            JSONObject(repositoryResponse.body).getString("default_branch")
        }.getOrElse { throw GitHubDeviceReportException("GITHUB_REPORT_DEFAULT_BRANCH_UNAVAILABLE") }
        if (!defaultBranch.matches(Regex("^[A-Za-z0-9._/-]{1,128}$"))) {
            throw GitHubDeviceReportException("GITHUB_REPORT_DEFAULT_BRANCH_INVALID")
        }

        val baseRefPath =
            "${GitHubReportPolicy.API_ROOT}/git/ref/heads/${encodePathSegment(defaultBranch)}"
        val baseRef = request(token, "GET", baseRefPath)
        requireStatus(baseRef, setOf(200))
        val baseSha = runCatching {
            JSONObject(baseRef.body).getJSONObject("object").getString("sha")
        }.getOrElse { throw GitHubDeviceReportException("GITHUB_REPORT_BASE_COMMIT_UNAVAILABLE") }
        if (!baseSha.matches(Regex("^[a-fA-F0-9]{40}$"))) {
            throw GitHubDeviceReportException("GITHUB_REPORT_BASE_COMMIT_INVALID")
        }

        val createBody = JSONObject()
            .put("ref", "refs/heads/${GitHubReportPolicy.REPORT_BRANCH}")
            .put("sha", baseSha)
            .toString()
        val created = request(
            token,
            "POST",
            "${GitHubReportPolicy.API_ROOT}/git/refs",
            createBody,
        )
        if (created.status in 200..201) return
        if (created.status == 422) {
            val raced = request(token, "GET", reportRefPath)
            if (raced.status == 200) return
        }
        requireStatus(created, setOf(200, 201))
    }

    private fun requireToken(): String =
        GitHubReportPolicy.normalizeFineGrainedToken(rawToken)
            ?: throw GitHubDeviceReportException("GITHUB_REPORT_TOKEN_INVALID")

    private fun request(
        token: String,
        method: String,
        path: String,
        body: String? = null,
    ): HttpResponse {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(API_ORIGIN + path)
            if (url.protocol != "https" || url.host != API_HOST) {
                throw GitHubDeviceReportException("GITHUB_REPORT_ENDPOINT_REJECTED")
            }
            connection = connectionFactory(url)
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", API_VERSION)
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { output ->
                    output.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.use(::readBounded).orEmpty()
            return HttpResponse(status, responseBody)
        } catch (failure: GitHubDeviceReportException) {
            throw failure
        } catch (_: SocketTimeoutException) {
            throw GitHubDeviceReportException("GITHUB_REPORT_TIMEOUT")
        } catch (_: IOException) {
            throw GitHubDeviceReportException("GITHUB_REPORT_NETWORK_UNAVAILABLE")
        } catch (_: Exception) {
            throw GitHubDeviceReportException("GITHUB_REPORT_REQUEST_FAILED")
        } finally {
            connection?.disconnect()
        }
    }

    private fun requireStatus(response: HttpResponse, accepted: Set<Int>) {
        if (response.status !in accepted) {
            val code = when (response.status) {
                401 -> "GITHUB_REPORT_TOKEN_REJECTED"
                403 -> "GITHUB_REPORT_PERMISSION_OR_RATE_LIMIT"
                404 -> "GITHUB_REPORT_REPOSITORY_OR_REF_NOT_FOUND"
                409 -> "GITHUB_REPORT_CONFLICT"
                422 -> "GITHUB_REPORT_REQUEST_REJECTED"
                in 500..599 -> "GITHUB_REPORT_SERVICE_UNAVAILABLE"
                else -> "GITHUB_REPORT_HTTP_${response.status}"
            }
            throw GitHubDeviceReportException(code)
        }
    }

    private fun readBounded(input: java.io.InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (output.size() + read > MAX_RESPONSE_BYTES) {
                throw GitHubDeviceReportException("GITHUB_REPORT_RESPONSE_TOO_LARGE")
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun fallbackFileUrl(path: String): String =
        "https://github.com/" + GitHubReportPolicy.FULL_NAME +
            "/blob/" + GitHubReportPolicy.REPORT_BRANCH + "/" + path

    private fun isGitHubUrl(value: String): Boolean =
        value.startsWith("https://github.com/" + GitHubReportPolicy.FULL_NAME + "/", ignoreCase = true)

    private fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun encodeQuery(value: String): String = encodePathSegment(value)

    private data class HttpResponse(val status: Int, val body: String)

    companion object {
        private const val API_HOST = "api.github.com"
        private const val API_ORIGIN = "https://api.github.com"
        private const val API_VERSION = "2022-11-28"
        private const val USER_AGENT = "NEXUS-Skydive-Device-Report/1.0"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_RESPONSE_BYTES = 64 * 1024
    }
}
