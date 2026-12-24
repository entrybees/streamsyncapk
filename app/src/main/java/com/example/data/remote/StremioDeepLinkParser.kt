package com.example.data.remote

import java.net.URI
import java.net.URLDecoder

/**
 * Parses and validates incoming `stremio://` deep links and Stremio Web install links
 * so StreamSync can one-tap install Stremio add-ons directly from any mobile or TV browser.
 */
object StremioDeepLinkParser {

    private val INTERNAL_STREMIO_HOSTS = setOf(
        "detail",
        "discover",
        "board",
        "calendar",
        "library",
        "addons",
        "settings",
        "search",
        "player",
        "meta",
        "intro"
    )

    /**
     * Extracts a normalized `https://` or `http://` add-on manifest URL from a `stremio://` URI.
     * Returns null if the URI is not a `stremio://` add-on link (for example, internal Stremio
     * navigation links like `stremio:///detail/movie/tt123` or unsafe schemes).
     */
    fun extractAddonManifestUrl(rawUri: String?): String? {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("stremio://", ignoreCase = true)) return null

        var remainder = trimmed.substring("stremio://".length).trim()
        // Reject triple-slash internal routes like stremio:///detail/... unless they wrap an explicit http(s) URL
        if (remainder.startsWith("/")) {
            val withoutLeadingSlashes = remainder.trimStart('/')
            if (withoutLeadingSlashes.startsWith("https://", ignoreCase = true) ||
                withoutLeadingSlashes.startsWith("http://", ignoreCase = true)
            ) {
                remainder = withoutLeadingSlashes
            } else {
                return null
            }
        }

        if (remainder.isEmpty()) return null

        val candidate = when {
            remainder.startsWith("https://", ignoreCase = true) ||
                remainder.startsWith("http://", ignoreCase = true) -> remainder
            remainder.contains("://") -> return null // Reject embedded javascript://, file://, content://, etc.
            else -> "https://$remainder"
        }

        return validateAndNormalizeManifestCandidate(candidate)
    }

    /**
     * Extracts a normalized add-on manifest URL from any user-supplied or browser-copied link:
     * - `stremio://...`
     * - `https://web.stremio.com/#/addons?addon=<encoded-manifest-url>`
     * - `https://.../manifest.json` or `http://.../manifest.json`
     */
    fun extractFromWebOrStremioUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("stremio://", ignoreCase = true)) {
            return extractAddonManifestUrl(trimmed)
        }

        val embeddedAddonParam = extractAddonQueryParam(trimmed)
        if (!embeddedAddonParam.isNullOrBlank()) {
            return extractFromWebOrStremioUrl(embeddedAddonParam)
        }

        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.contains("://") -> return null
            else -> return null
        }

        return validateAndNormalizeManifestCandidate(withScheme)
    }

    /**
     * Returns a privacy-safe host label (e.g. `addon.example.com`) so sensitive Debrid API keys
     * embedded in manifest URL path segments are never exposed on-screen.
     */
    fun displayHost(manifestUrl: String): String {
        return runCatching {
            val uri = URI(manifestUrl)
            val host = uri.host.orEmpty()
            if (host.isBlank()) {
                manifestUrl
            } else if (uri.port > 0 && uri.port != 80 && uri.port != 443) {
                "$host:${uri.port}"
            } else {
                host
            }
        }.getOrDefault(manifestUrl)
    }

    private fun validateAndNormalizeManifestCandidate(candidate: String): String? {
        val parsed = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null

        val host = parsed.host?.trim()?.lowercase().orEmpty()
        if (host.isBlank()) return null
        if (host in INTERNAL_STREMIO_HOSTS) return null

        // Require a real domain (with dot), IP address, or localhost with explicit port
        val looksLikeValidHost = host.contains('.') ||
            (host == "localhost" && parsed.port > 0)
        if (!looksLikeValidHost) return null

        return StremioAddonClient.normalizeManifestUrl(candidate)
    }

    private fun extractAddonQueryParam(url: String): String? {
        val lower = url.lowercase()
        if (!lower.contains("addon=")) return null
        // Handle both standard query (?addon=...) and SPA hash query (#/addons?addon=...)
        val queryStart = url.indexOf('?')
        if (queryStart < 0 || queryStart >= url.lastIndex) return null
        val queryPart = url.substring(queryStart + 1)
        for (pair in queryPart.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = pair.substring(0, eq).trim().lowercase()
            if (key == "addon" || key == "manifest") {
                val rawValue = pair.substring(eq + 1).trim()
                if (rawValue.isNotEmpty()) {
                    return runCatching { URLDecoder.decode(rawValue, "UTF-8") }.getOrDefault(rawValue)
                }
            }
        }
        return null
    }
}
