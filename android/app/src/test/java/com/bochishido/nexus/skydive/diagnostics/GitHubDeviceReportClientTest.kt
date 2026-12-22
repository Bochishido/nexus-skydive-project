package com.bochishido.nexus.skydive.diagnostics

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubDeviceReportClientTest {
    @Test
    fun uploadCreatesDedicatedBranchAndWritesOnlyValidatedReportJson() {
        val report = validReport()
        val token = validToken()
        val responses = ArrayDeque(
            listOf(
                FakeResponse(404, """{"message":"Not Found"}"""),
                FakeResponse(200, """{"full_name":"Bochishido/nexus-skydive-project","default_branch":"main"}"""),
                FakeResponse(200, """{"object":{"sha":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}}"""),
                FakeResponse(201, """{"ref":"refs/heads/nexus-device-reports"}"""),
                FakeResponse(404, """{"message":"Not Found"}"""),
                FakeResponse(
                    201,
                    """{"content":{"html_url":"https://github.com/Bochishido/nexus-skydive-project/blob/nexus-device-reports/qa/device-self-tests/1800000000000-report-android-123.json"},"commit":{"sha":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}}""",
                ),
            ),
        )
        val connections = mutableListOf<FakeConnection>()
        val client = GitHubDeviceReportClient(token) { url ->
            FakeConnection(url, responses.removeFirst()).also(connections::add)
        }

        val result = client.uploadReport(report)

        assertEquals(GitHubReportPolicy.FULL_NAME, result.repository)
        assertEquals(GitHubReportPolicy.REPORT_BRANCH, result.branch)
        assertTrue(result.filePath.startsWith("qa/device-self-tests/"))
        assertFalse(result.alreadyPresent)
        assertEquals("https://github.com/Bochishido/nexus-skydive-project/blob/nexus-device-reports/qa/device-self-tests/1800000000000-report-android-123.json", result.fileUrl)
        assertEquals("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", result.commitSha)
        assertEquals(6, connections.size)
        assertEquals("POST", connections[3].requestMethod)
        assertEquals(
            "refs/heads/nexus-device-reports",
            JSONObject(connections[3].requestBody()).getString("ref"),
        )
        assertEquals("PUT", connections[5].requestMethod)
        val fileRequest = JSONObject(connections[5].requestBody())
        assertEquals(GitHubReportPolicy.REPORT_BRANCH, fileRequest.getString("branch"))
        assertArrayEquals(
            report.toByteArray(Charsets.UTF_8),
            Base64.getDecoder().decode(fileRequest.getString("content")),
        )
        assertTrue(connections.all { it.getRequestProperty("Authorization") == "Bearer $token" })
        assertTrue(connections.all { it.url.host == "api.github.com" && it.url.protocol == "https" })
        assertFalse(report.contains(token))
    }

    @Test
    fun anExistingReportIsNotCommittedTwice() {
        val path = GitHubReportPolicy.reportFilePath(validReport())
        val existingBody = JSONObject()
            .put("encoding", "base64")
            .put("content", Base64.getEncoder().encodeToString(validReport().toByteArray(Charsets.UTF_8)))
            .put("html_url", "https://github.com/Bochishido/nexus-skydive-project/blob/nexus-device-reports/$path")
            .toString()
        val responseQueue = ArrayDeque(
            listOf(
                FakeResponse(200, """{"ref":"refs/heads/nexus-device-reports"}"""),
                FakeResponse(
                    200,
                    existingBody,
                ),
            ),
        )
        var requests = 0
        val client = GitHubDeviceReportClient(validToken()) { url ->
            requests += 1
            FakeConnection(url, responseQueue.removeFirst())
        }

        val result = client.uploadReport(validReport())

        assertTrue(result.alreadyPresent)
        assertEquals(2, requests)
    }

    @Test
    fun conflictingExistingReportIsRejectedInsteadOfClaimedAsUploaded() {
        val responseQueue = ArrayDeque(
            listOf(
                FakeResponse(200, """{"ref":"refs/heads/nexus-device-reports"}"""),
                FakeResponse(
                    200,
                    JSONObject()
                        .put("encoding", "base64")
                        .put("content", Base64.getEncoder().encodeToString("different diagnostic".toByteArray()))
                        .put("html_url", "https://github.com/Bochishido/nexus-skydive-project/blob/nexus-device-reports/conflict.json")
                        .toString(),
                ),
            ),
        )
        val client = GitHubDeviceReportClient(validToken()) { url ->
            FakeConnection(url, responseQueue.removeFirst())
        }

        val failure = runCatching { client.uploadReport(validReport()) }.exceptionOrNull()

        assertTrue(failure is GitHubDeviceReportException)
        assertEquals("GITHUB_REPORT_PATH_CONFLICT", (failure as GitHubDeviceReportException).code)
    }

    @Test
    fun repositoryAccessRejectsRevokedTokenWithoutExposingResponseBody() {
        val client = GitHubDeviceReportClient(validToken()) { url ->
            FakeConnection(url, FakeResponse(401, """{"message":"Bad credentials"}"""))
        }

        val failure = runCatching { client.verifyRepositoryAccess() }.exceptionOrNull()

        assertTrue(failure is GitHubDeviceReportException)
        assertEquals("GITHUB_REPORT_TOKEN_REJECTED", (failure as GitHubDeviceReportException).code)
        assertFalse(failure.message.orEmpty().contains("Bad credentials"))
        assertFalse(failure.message.orEmpty().contains(validToken()))
    }

    @Test
    fun missingContentsWritePermissionIsReportedWithoutLeakingResponseBody() {
        val responses = ArrayDeque(
            listOf(
                FakeResponse(200, """{"ref":"refs/heads/nexus-device-reports"}"""),
                FakeResponse(404, """{"message":"Not Found"}"""),
                FakeResponse(403, """{"message":"Resource not accessible by integration"}"""),
            ),
        )
        val client = GitHubDeviceReportClient(validToken()) { url ->
            FakeConnection(url, responses.removeFirst())
        }

        val failure = runCatching { client.uploadReport(validReport()) }.exceptionOrNull()

        assertTrue(failure is GitHubDeviceReportException)
        assertEquals(
            "GITHUB_REPORT_PERMISSION_OR_RATE_LIMIT",
            (failure as GitHubDeviceReportException).code,
        )
        assertFalse(failure.message.orEmpty().contains("Resource not accessible"))
    }

    @Test
    fun invalidReportIsRejectedBeforeAnyNetworkRequest() {
        var requests = 0
        val client = GitHubDeviceReportClient(validToken()) { url ->
            requests += 1
            FakeConnection(url, FakeResponse(200, "{}"))
        }

        val failure = runCatching { client.uploadReport("not a diagnostic report") }.exceptionOrNull()

        assertTrue(failure is GitHubDeviceReportException)
        assertEquals("GITHUB_REPORT_INVALID_DIAGNOSTIC", (failure as GitHubDeviceReportException).code)
        assertEquals(0, requests)
    }

    @Test
    fun onlyFineGrainedGitHubTokensAreAccepted() {
        assertEquals(validToken(), GitHubReportPolicy.normalizeFineGrainedToken("  ${validToken()}  "))
        assertEquals(null, GitHubReportPolicy.normalizeFineGrainedToken("ghp_classic_personal_access_token"))
        assertEquals(null, GitHubReportPolicy.normalizeFineGrainedToken("github_pat_contains whitespace"))
    }

    private fun validReport(): String = DeviceSelfTestReportSerializer.serialize(
        DeviceSelfTestReport(
            reportId = "report-android-123",
            createdAtEpochMs = 1_800_000_000_000L,
            app = DeviceSelfTestAppInfo(
                versionName = "0.1.0-alpha.33",
                versionCode = 33,
                packageName = "com.bochishido.nexus.skydive",
                sourceCommit = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                sourceBranch = "feature/qa",
                buildType = "debug",
                supportedAbis = listOf("arm64-v8a"),
            ),
            device = DeviceSelfTestDeviceInfo(
                manufacturer = "HONOR",
                model = "ALI-AN00",
                androidApiLevel = 35,
                totalMemoryBytes = 8_000_000_000L,
                availableMemoryBytes = 1_500_000_000L,
                availableStorageBytes = 10_000_000L,
                thermalStatus = "NONE",
            ),
            capabilities = DeviceSelfTestCapabilities(
                androidKeystoreAvailable = true,
                coreConfigured = false,
                coreConnectionReady = false,
                localModelImported = false,
                localModelIntegrityVerified = false,
                localModelEngineReady = false,
                cameraPermissionGranted = false,
                microphonePermissionGranted = false,
                accessibilityEnabled = false,
                accessibilityServiceConnected = false,
            ),
            checks = listOf(
                DeviceSelfTestCheck(
                    testId = "app.identity",
                    status = DeviceSelfTestStatus.PASS,
                    summary = "App metadata is readable.",
                ),
            ),
            limitations = emptyList(),
        ),
    )

    private fun validToken(): String =
        listOf(
            "github",
            "pat",
            "abcdefghijklmnopqrstuvwxyz0123456789",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
        ).joinToString("_")

    private data class FakeResponse(val status: Int, val body: String)

    private class FakeConnection(
        url: URL,
        private val response: FakeResponse,
    ) : HttpURLConnection(url) {
        private val requestBytes = ByteArrayOutputStream()

        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = response.status
        override fun getInputStream(): InputStream =
            ByteArrayInputStream(response.body.toByteArray(Charsets.UTF_8))
        override fun getErrorStream(): InputStream =
            ByteArrayInputStream(response.body.toByteArray(Charsets.UTF_8))
        override fun getOutputStream() = requestBytes

        fun requestBody(): String = requestBytes.toString(Charsets.UTF_8.name())
    }
}
