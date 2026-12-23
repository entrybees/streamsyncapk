package com.example

import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.StremioAddonClient
import com.example.ui.playback.VodPlaybackHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLHandshakeException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VodTlsAndPlaybackHelpersTest {

    @Test
    fun bundledModernPublicRoots_includesDigiCertG5AndModernCdnRoots() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val factory = CertificateFactory.getInstance("X.509")
        val certs = context.resources.openRawResource(R.raw.modern_public_roots).use { stream ->
            factory.generateCertificates(stream).filterIsInstance<X509Certificate>()
        }

        assertEquals(16, certs.size)
        val subjects = certs.map { it.subjectX500Principal.name }

        assertTrue(
            "Expected DigiCert TLS RSA4096 Root G5 in bundled CA roots: $subjects",
            subjects.any { it.contains("DigiCert TLS RSA4096 Root G5") }
        )
        assertTrue(
            "Expected DigiCert TLS ECC P384 Root G5 in bundled CA roots: $subjects",
            subjects.any { it.contains("DigiCert TLS ECC P384 Root G5") }
        )
        assertTrue(
            "Expected ISRG Root X1 in bundled CA roots: $subjects",
            subjects.any { it.contains("ISRG Root X1") }
        )
        assertTrue(
            "Expected GTS Root R1 in bundled CA roots: $subjects",
            subjects.any { it.contains("GTS Root R1") }
        )
        assertTrue(
            "Expected GTS Root R4 in bundled CA roots: $subjects",
            subjects.any { it.contains("GTS Root R4") }
        )
    }

    @Test
    fun parseStreamResponse_extractsBehaviorHintsProxyRequestHeaders() {
        val json = """
            {
              "streams": [
                {
                  "name": "Torrentio RD+",
                  "title": "Movie 2160p HDR",
                  "url": "https://download.real-debrid.com/d/ABC123/movie.mkv",
                  "behaviorHints": {
                    "videoSize": 8589934592,
                    "filename": "Movie.2026.2160p.mkv",
                    "proxyHeaders": {
                      "request": {
                        "User-Agent": "CustomAddon/2.0",
                        "Referer": "https://proxy.example.org/",
                        "Origin": "https://proxy.example.org"
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = StremioAddonClient.parseStreamResponse(json, "Torrentio", "tt1234567")
        assertEquals(1, parsed.size)
        val stream = parsed.first()
        assertEquals("CustomAddon/2.0", stream.requestHeaders["User-Agent"])
        assertEquals("https://proxy.example.org/", stream.requestHeaders["Referer"])
        assertEquals("https://proxy.example.org", stream.requestHeaders["Origin"])

        val (ua, headers) = VodPlaybackHelpers.extractUserAgentAndHeaders(stream.requestHeaders)
        assertEquals("CustomAddon/2.0", ua)
        assertEquals(mapOf("Referer" to "https://proxy.example.org/", "Origin" to "https://proxy.example.org"), headers)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun formatPlaybackError_surfacesHttpCodesSslAndTimeoutCauses() {
        val dataSpec = DataSpec.Builder()
            .setUri("https://download.real-debrid.com/d/ABC/video.mkv")
            .build()

        val http403 = PlaybackException(
            "Source error",
            HttpDataSource.InvalidResponseCodeException(
                403,
                "Forbidden",
                null,
                emptyMap(),
                dataSpec,
                ByteArray(0)
            ),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        val formatted403 = VodPlaybackHelpers.formatPlaybackError(http403)
        assertTrue(formatted403.contains("HTTP 403"))

        val sslError = PlaybackException(
            "Source error",
            SSLHandshakeException("Trust anchor for certification path not found."),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        )
        val formattedSsl = VodPlaybackHelpers.formatPlaybackError(sslError)
        assertTrue(formattedSsl.contains("SSL certificate error"))
        assertTrue(formattedSsl.contains("Trust anchor"))

        val timeoutError = PlaybackException(
            "Source error",
            SocketTimeoutException("Read timed out"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        )
        val formattedTimeout = VodPlaybackHelpers.formatPlaybackError(timeoutError)
        assertTrue(formattedTimeout.contains("Timed out"))
    }

    @Test
    fun buildExternalPlayerIntent_wrapsVideoViewIntentWithTitleAndHeaders() {
        val chooser = VodPlaybackHelpers.buildExternalPlayerIntent(
            streamUrl = "https://download.real-debrid.com/d/ABC/movie.mkv",
            title = "Sample Movie",
            requestHeaders = mapOf("Referer" to "https://example.org/")
        )
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val target = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(target)
        assertEquals(Intent.ACTION_VIEW, target!!.action)
        assertEquals("video/*", target.type)
        assertEquals("https://download.real-debrid.com/d/ABC/movie.mkv", target.dataString)
        assertEquals("Sample Movie", target.getStringExtra("title"))
        val headers = target.getStringArrayExtra("headers")
        assertNotNull(headers)
        assertEquals(listOf("Referer", "https://example.org/"), headers!!.toList())
    }
}
