package com.example

import com.example.data.remote.StremioAddonClient
import com.example.data.remote.StremioDeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StremioDeepLinkParserTest {

    @Test
    fun extractAddonManifestUrl_handlesStandardConfiguredStremioLink() {
        val result = StremioDeepLinkParser.extractAddonManifestUrl(
            "stremio://example-addon.strem.fun/realdebrid=SECRET123/manifest.json"
        )
        assertEquals(
            "https://example-addon.strem.fun/realdebrid=SECRET123/manifest.json",
            result
        )
    }

    @Test
    fun extractAddonManifestUrl_appendsManifestJsonWhenOmitted() {
        val result = StremioDeepLinkParser.extractAddonManifestUrl(
            "stremio://v3-cinemeta.strem.io/"
        )
        assertEquals("https://v3-cinemeta.strem.io/manifest.json", result)
    }

    @Test
    fun extractAddonManifestUrl_handlesWrappedHttpsAndHttpSchemes() {
        assertEquals(
            "https://addon.example.com/cfg/manifest.json",
            StremioDeepLinkParser.extractAddonManifestUrl("stremio://https://addon.example.com/cfg/manifest.json")
        )
        assertEquals(
            "http://192.168.1.50:7000/manifest.json",
            StremioDeepLinkParser.extractAddonManifestUrl("stremio:///http://192.168.1.50:7000/manifest.json")
        )
    }

    @Test
    fun extractAddonManifestUrl_rejectsInternalRoutesAndUnsafeSchemes() {
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl("stremio:///detail/movie/tt1234567"))
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl("stremio://detail/movie/tt1234567"))
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl("stremio:///discover"))
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl("stremio://javascript://alert(1)"))
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl("stremio://file:///etc/passwd"))
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl("https://v3-cinemeta.strem.io/manifest.json"))
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl(""))
        assertNull(StremioDeepLinkParser.extractAddonManifestUrl(null))
    }

    @Test
    fun extractFromWebOrStremioUrl_extractsEmbeddedStremioWebAddonParam() {
        val webLink = "https://web.stremio.com/#/addons?addon=https%3A%2F%2Fv3-cinemeta.strem.io%2Fmanifest.json"
        assertEquals(
            "https://v3-cinemeta.strem.io/manifest.json",
            StremioDeepLinkParser.extractFromWebOrStremioUrl(webLink)
        )
    }

    @Test
    fun displayHost_redactsSensitivePathConfig() {
        val host = StremioDeepLinkParser.displayHost(
            "https://addon.example.com/realdebrid=MY_PRIVATE_API_KEY/manifest.json"
        )
        assertEquals("addon.example.com", host)

        val hostWithPort = StremioDeepLinkParser.displayHost(
            "http://192.168.1.50:7000/secret/manifest.json"
        )
        assertEquals("192.168.1.50:7000", hostWithPort)
    }

    @Test
    fun normalizeManifestUrl_handlesWrappedStremioHttpsPrefix() {
        assertEquals(
            "https://addon.example.com/manifest.json",
            StremioAddonClient.normalizeManifestUrl("stremio://https://addon.example.com/manifest.json")
        )
    }
}
