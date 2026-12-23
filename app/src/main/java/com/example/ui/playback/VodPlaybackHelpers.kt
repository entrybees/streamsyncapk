package com.example.ui.playback

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

/**
 * Shared helpers for VOD HTTP networking, diagnostic playback error formatting,
 * and external video player handoff (VLC, MX Player, Nova, Kodi, Just Player).
 */
object VodPlaybackHelpers {

    const val DEFAULT_VOD_USER_AGENT: String =
        "Mozilla/5.0 (Linux; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    const val VOD_CONNECT_TIMEOUT_MS: Int = 30_000
    const val VOD_READ_TIMEOUT_MS: Int = 30_000

    /**
     * Splits Stremio `behaviorHints.proxyHeaders.request` into a User-Agent override (if provided)
     * and the remaining HTTP headers to attach to ExoPlayer's HttpDataSource.
     */
    fun extractUserAgentAndHeaders(
        requestHeaders: Map<String, String>
    ): Pair<String, Map<String, String>> {
        var userAgent = DEFAULT_VOD_USER_AGENT
        val filtered = linkedMapOf<String, String>()
        requestHeaders.forEach { (rawKey, rawValue) ->
            val key = rawKey.trim()
            val value = rawValue.trim()
            if (key.isEmpty() || value.isEmpty()) return@forEach
            if (key.equals("user-agent", ignoreCase = true)) {
                userAgent = value
            } else {
                filtered[key] = value
            }
        }
        return userAgent to filtered
    }

    /**
     * Formats an actionable, human-readable error message from a Media3 [PlaybackException],
     * surfacing HTTP status codes, timeouts, and TLS handshake errors that ExoPlayer otherwise
     * hides behind generic "Source error".
     */
    @OptIn(UnstableApi::class)
    fun formatPlaybackError(error: PlaybackException): String {
        val base = error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Unable to play this stream."
        val chain = generateSequence<Throwable>(error) { it.cause }.take(8).toList()

        val httpCodeError = chain.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (httpCodeError != null) {
            val code = httpCodeError.responseCode
            val hint = when (code) {
                401, 403 -> "Access denied or expired stream link"
                404, 410 -> "Stream link expired or not found"
                429 -> "Rate limited by host"
                502, 503, 504 -> "Stream host temporarily unavailable"
                else -> httpCodeError.responseMessage?.takeIf { it.isNotBlank() } ?: "Server error"
            }
            return "$base (HTTP $code — $hint)"
        }

        if (chain.any { it is SSLHandshakeException }) {
            val sslDetail = chain.lastOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
            return if (sslDetail != null) {
                "$base (SSL certificate error: $sslDetail)"
            } else {
                "$base (SSL certificate verification failed)"
            }
        }

        if (chain.any { it is SocketTimeoutException }) {
            return "$base (Timed out waiting for stream host)"
        }

        if (chain.any { it is UnknownHostException }) {
            return "$base (Could not reach stream host — check network/DNS)"
        }

        val deepestMessage = chain.drop(1)
            .mapNotNull { it.localizedMessage?.trim()?.takeIf { msg -> msg.isNotEmpty() } }
            .firstOrNull { !it.equals(base, ignoreCase = true) }

        return if (deepestMessage != null) {
            "$base — $deepestMessage"
        } else {
            base
        }
    }

    /**
     * Builds a standard Android `ACTION_VIEW` video intent compatible with VLC, MX Player,
     * Nova Video Player, Kodi, and Just Player, forwarding stream title and optional HTTP headers.
     */
    fun buildExternalPlayerIntent(
        streamUrl: String,
        title: String,
        requestHeaders: Map<String, String> = emptyMap()
    ): Intent {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(streamUrl), "video/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (title.isNotBlank()) {
                putExtra("title", title)
            }
            if (requestHeaders.isNotEmpty()) {
                val flatHeaders = requestHeaders.entries.flatMap { listOf(it.key, it.value) }.toTypedArray()
                putExtra("headers", flatHeaders)
            }
        }
        return Intent.createChooser(intent, "Open stream with external player").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchExternalPlayer(
        context: Context,
        streamUrl: String,
        title: String,
        requestHeaders: Map<String, String> = emptyMap()
    ): Boolean {
        if (streamUrl.isBlank()) return false
        return try {
            context.startActivity(buildExternalPlayerIntent(streamUrl, title, requestHeaders))
            true
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "No external video player (like VLC or MX Player) found on this device.",
                Toast.LENGTH_LONG
            ).show()
            false
        }
    }
}
