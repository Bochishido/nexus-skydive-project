package com.bochishido.nexus.skydive.core

import java.net.URI
import java.util.Locale

/**
 * Validates the user-supplied NEXUS Core Worker origin before any credential is
 * attached to a request. Native clients are HTTPS-only and use an origin, not
 * an arbitrary path or redirectable URL.
 */
object CoreEndpointPolicy {
    const val MIN_TOKEN_LENGTH = 24
    const val MAX_TOKEN_LENGTH = 512
    const val MAX_BASE_URL_LENGTH = 255

    fun normalizeBaseUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty() || value.length > MAX_BASE_URL_LENGTH) return null
        if (value.any { it.isWhitespace() || it.isISOControl() }) return null

        val uri = try {
            URI(value)
        } catch (_: Exception) {
            return null
        }

        if (!uri.isAbsolute || !uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        if (uri.port != -1 && uri.port != 443) return null
        if (uri.rawPath.orEmpty().isNotEmpty() && uri.rawPath != "/") return null

        return "https://${host.lowercase(Locale.ROOT)}"
    }

    fun isValidAccessToken(raw: String): Boolean {
        if (raw.length !in MIN_TOKEN_LENGTH..MAX_TOKEN_LENGTH) return false
        if (raw.startsWith("Bearer ", ignoreCase = true)) return false
        return raw.none { it.isWhitespace() || it.isISOControl() }
    }

    fun resolveEndpoint(baseUrl: String, path: String): String? {
        val normalized = normalizeBaseUrl(baseUrl) ?: return null
        if (!path.startsWith("/") || path.startsWith("//") || path.contains("..") ||
            path.contains('?') || path.contains('#') || path.any { it.isISOControl() }
        ) {
            return null
        }
        return normalized + path
    }
}
