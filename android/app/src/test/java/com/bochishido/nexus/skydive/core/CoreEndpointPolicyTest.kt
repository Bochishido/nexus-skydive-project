package com.bochishido.nexus.skydive.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreEndpointPolicyTest {
    @Test
    fun normalizesOnlyAnHttpsWorkerOrigin() {
        assertEquals(
            "https://nexus-core.example.workers.dev",
            CoreEndpointPolicy.normalizeBaseUrl(" HTTPS://NEXUS-CORE.EXAMPLE.WORKERS.DEV/ "),
        )
        assertEquals(
            "https://nexus.example",
            CoreEndpointPolicy.normalizeBaseUrl("https://nexus.example:443"),
        )
    }

    @Test
    fun rejectsCleartextCredentialsPathsQueriesAndUntrustedPorts() {
        listOf(
            "http://nexus.example",
            "ftp://nexus.example",
            "https://user:password@nexus.example",
            "https://nexus.example/private/path",
            "https://nexus.example?token=secret",
            "https://nexus.example#fragment",
            "https://nexus.example:8443",
            "https://",
            "not-a-url",
        ).forEach { candidate ->
            assertNull(candidate, CoreEndpointPolicy.normalizeBaseUrl(candidate))
        }
    }

    @Test
    fun validatesBearerTokensWithoutAcceptingHeadersOrWhitespace() {
        assertTrue(CoreEndpointPolicy.isValidAccessToken("nexus-test-token-0123456789abcdef"))
        assertFalse(CoreEndpointPolicy.isValidAccessToken("too-short"))
        assertFalse(CoreEndpointPolicy.isValidAccessToken("Bearer nexus-test-token-0123456789abcdef"))
        assertFalse(CoreEndpointPolicy.isValidAccessToken("nexus token with spaces 0123456789"))
        assertFalse(CoreEndpointPolicy.isValidAccessToken("nexus-token-\n-0123456789abcdef"))
    }

    @Test
    fun endpointResolutionRejectsPathTraversalAndExternalUrlForms() {
        assertEquals(
            "https://nexus.example/api/connection",
            CoreEndpointPolicy.resolveEndpoint("https://nexus.example", "/api/connection"),
        )
        listOf(
            "//evil.example/path",
            "/api/../admin",
            "/api/connection?token=secret",
            "https://evil.example",
        ).forEach { path ->
            assertNull(CoreEndpointPolicy.resolveEndpoint("https://nexus.example", path))
        }
    }
}
