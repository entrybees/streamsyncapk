package com.example.data.remote

import java.net.URI

/**
 * Validates and normalizes user-entered Web Portal URLs for in-app WebView playback.
 * Strictly restricts allowed schemes to http:// and https:// to block dangerous URI schemes
 * such as javascript:, file:, content:, data:, or intent:.
 */
object WebPortalUrlValidator {

    fun normalizeAndValidate(raw: String): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Web portal URL is required."))
        }
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) {
            return Result.failure(IllegalArgumentException("Web portal URL cannot contain spaces."))
        }

        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.contains("://") -> {
                return Result.failure(IllegalArgumentException("Only http:// and https:// URLs are supported."))
            }
            else -> {
                val firstDelimiter = trimmed.indexOfAny(charArrayOf('/', '?', '#'))
                    .let { if (it == -1) trimmed.length else it }
                val authorityPart = trimmed.substring(0, firstDelimiter)
                val colonIdx = authorityPart.indexOf(':')
                if (colonIdx != -1) {
                    val beforeColon = authorityPart.substring(0, colonIdx)
                    val afterColon = authorityPart.substring(colonIdx + 1)
                    val looksLikeHostPort =
                        (beforeColon.contains('.') || beforeColon.equals("localhost", ignoreCase = true)) &&
                            afterColon.isNotEmpty() &&
                            afterColon.all { it.isDigit() }
                    if (!looksLikeHostPort) {
                        return Result.failure(
                            IllegalArgumentException("Only http:// and https:// URLs are supported.")
                        )
                    }
                }
                "https://$trimmed"
            }
        }

        val uri = runCatching { URI(candidate) }.getOrElse {
            return Result.failure(IllegalArgumentException("Please enter a valid web portal URL."))
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return Result.failure(IllegalArgumentException("Only http:// and https:// URLs are supported."))
        }
        val host = uri.host
        if (host.isNullOrBlank() || (!host.contains('.') && !host.equals("localhost", ignoreCase = true))) {
            return Result.failure(
                IllegalArgumentException("Please enter a valid web address (e.g. https://portal.example.com).")
            )
        }
        return Result.success(candidate.take(1500))
    }

    fun isSafeWebNavigationUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase()
        return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }

    fun extractDisplayHost(url: String): String {
        val uri = runCatching { URI(url.trim()) }.getOrNull()
        return uri?.host?.takeIf { it.isNotBlank() } ?: url
    }
}
