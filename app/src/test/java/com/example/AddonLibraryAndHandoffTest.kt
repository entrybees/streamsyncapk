package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.AddonDirectoryParser
import com.example.data.remote.AddonLibraryCategory
import com.example.data.remote.BuiltInAddonLibrary
import com.example.data.remote.CustomAddonDirectoryStore
import com.example.data.remote.PhoneConfigureTarget
import com.example.data.remote.PhoneHandoffPayload
import com.example.data.remote.PhoneHandoffServer
import com.example.ui.components.AddonLibraryDialog
import com.example.ui.components.LocalIsTv
import com.example.ui.components.generateQrImageBitmap
import com.example.ui.theme.StreamSyncTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AddonLibraryAndHandoffTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("streamsync_addon_directories", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `built-in starter library has valid curated Play-safe entries`() {
        val entries = BuiltInAddonLibrary.starterAddons
        assertTrue(entries.size >= 6)
        assertTrue(entries.any { it.name.contains("OpenSubtitles", ignoreCase = true) })
        assertTrue(entries.any { it.name.contains("Public Domain", ignoreCase = true) })
        assertTrue(entries.all { it.manifestUrl.startsWith("https://") })
    }

    @Test
    fun `AddonDirectoryParser parses Stremio collection and wrapped custom JSON while blocking unsafe schemes`() {
        val stremioCollectionJson = """
            [
              {
                "transportUrl": "https://opensubtitles-v3.strem.io/manifest.json",
                "manifest": {
                  "id": "org.stremio.opensubtitlesv3",
                  "name": "OpenSubtitles v3",
                  "description": "Subtitles from OpenSubtitles",
                  "types": ["movie", "series"],
                  "resources": ["subtitles"]
                }
              },
              {
                "transportUrl": "stremio://custom.example.org/manifest.json",
                "manifest": {
                  "id": "org.example.catalog",
                  "name": "Custom Catalog",
                  "description": "Curated lists",
                  "types": ["movie"],
                  "resources": ["catalog"],
                  "behaviorHints": { "configurable": true, "configurationRequired": true }
                }
              },
              {
                "transportUrl": "javascript:alert(1)",
                "manifest": { "id": "bad", "name": "Bad Addon" }
              }
            ]
        """.trimIndent()

        val parsed = AddonDirectoryParser.parseDirectoryJson(stremioCollectionJson, "Community")
        assertEquals(2, parsed.size)
        assertEquals(AddonLibraryCategory.SUBTITLES, parsed[0].category)
        assertEquals("https://custom.example.org/manifest.json", parsed[1].manifestUrl)
        assertEquals("https://custom.example.org/configure", parsed[1].configureUrl)
        assertTrue(parsed[1].requiresConfiguration)

        val wrappedJson = """
            {
              "addons": [
                {
                  "name": "Wrapped Free Cinema",
                  "url": "https://cinema.example.com/manifest.json",
                  "description": "Public domain classics",
                  "category": "free"
                }
              ]
            }
        """.trimIndent()
        val wrapped = AddonDirectoryParser.parseDirectoryJson(wrappedJson, "Custom")
        assertEquals(1, wrapped.size)
        assertEquals(AddonLibraryCategory.FREE_MEDIA, wrapped[0].category)

        assertNull(AddonDirectoryParser.validateHttpOrStremioUrl("javascript:alert(1)"))
        assertNull(AddonDirectoryParser.validateHttpOrStremioUrl("file:///etc/passwd"))
    }

    @Test
    fun `CustomAddonDirectoryStore persists adds and removes directories`() {
        val store = CustomAddonDirectoryStore(context)
        assertTrue(store.loadDirectories().isEmpty())

        val added = store.addDirectory("My List", "https://example.org/addons.json").getOrThrow()
        assertEquals(1, added.size)
        assertEquals("My List", added.first().name)

        // Fresh instance reads persisted directory
        val reloaded = CustomAddonDirectoryStore(context).loadDirectories()
        assertEquals(1, reloaded.size)
        assertEquals("https://example.org/addons.json", reloaded.first().url)

        val afterRemove = store.removeDirectory(reloaded.first().id)
        assertTrue(afterRemove.isEmpty())
    }

    @Test
    fun `PhoneHandoffServer authenticates session token and dispatches addon directory and IPTV payloads`() {
        val received = CopyOnWriteArrayList<PhoneHandoffPayload>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val server = PhoneHandoffServer(
            configureTarget = PhoneConfigureTarget(
                addonName = "TMDB Catalog",
                configureUrl = "https://tmdb.example.com/configure"
            ),
            onPayloadReceived = { received.add(it) }
        )

        val session = server.start(scope, explicitHostIp = "127.0.0.1").getOrThrow()
        val client = OkHttpClient()
        val jsonMedia = "application/json; charset=utf-8".toMediaType()

        try {
            // 1. Missing/wrong token is rejected with 403
            val unauthorized = client.newCall(
                Request.Builder().url("http://127.0.0.1:${session.port}/?token=wrong").get().build()
            ).execute()
            assertEquals(403, unauthorized.code)
            unauthorized.close()

            // 2. Valid token returns mobile HTML page with config banner
            val pageRes = client.newCall(
                Request.Builder().url(session.qrUrl).get().build()
            ).execute()
            assertEquals(200, pageRes.code)
            val html = pageRes.body?.string().orEmpty()
            pageRes.close()
            assertTrue(html.contains("StreamSync TV Setup"))
            assertTrue(html.contains("Configure TMDB Catalog"))
            assertTrue(html.contains("https://tmdb.example.com/configure"))

            // 3. POST /api/addon with stremio:// link installs normalized manifest URL
            val addonRes = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:${session.port}/api/addon?token=${session.token}")
                    .post("""{"url":"stremio://opensubtitles-v3.strem.io/manifest.json"}""".toRequestBody(jsonMedia))
                    .build()
            ).execute()
            assertEquals(200, addonRes.code)
            addonRes.close()

            // 4. POST /api/addon with unsafe scheme returns 400
            val badAddonRes = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:${session.port}/api/addon?token=${session.token}")
                    .post("""{"url":"javascript:alert(1)"}""".toRequestBody(jsonMedia))
                    .build()
            ).execute()
            assertEquals(400, badAddonRes.code)
            badAddonRes.close()

            // 5. POST /api/directory dispatches AddDirectory
            val dirRes = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:${session.port}/api/directory?token=${session.token}")
                    .post("""{"name":"My Directory","url":"https://example.org/collection.json"}""".toRequestBody(jsonMedia))
                    .build()
            ).execute()
            assertEquals(200, dirRes.code)
            dirRes.close()

            // 6. POST /api/iptv (M3U) dispatches SaveIptvM3u
            val iptvRes = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:${session.port}/api/iptv?token=${session.token}")
                    .post("""{"mode":"m3u","name":"Home TV","m3uUrl":"https://iptv.example.com/list.m3u8","epgUrl":""}""".toRequestBody(jsonMedia))
                    .build()
            ).execute()
            assertEquals(200, iptvRes.code)
            iptvRes.close()

            assertEquals(3, received.size)
            assertEquals(
                PhoneHandoffPayload.InstallAddon("https://opensubtitles-v3.strem.io/manifest.json"),
                received[0]
            )
            assertEquals(
                PhoneHandoffPayload.AddDirectory("My Directory", "https://example.org/collection.json"),
                received[1]
            )
            assertEquals(
                PhoneHandoffPayload.SaveIptvM3u("Home TV", "https://iptv.example.com/list.m3u8", ""),
                received[2]
            )
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    @Test
    fun `generateQrImageBitmap renders valid bitmap for handoff URL`() {
        val bmp = generateQrImageBitmap("http://192.168.1.50:8765/?token=abcdef1234567890", 256)
        assertNotNull(bmp)
        assertEquals(256, bmp!!.width)
        assertEquals(256, bmp.height)
    }

    @Test
    fun `AddonLibraryDialog renders starter add-ons and installs on click`() {
        var installedUrl: String? = null

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    AddonLibraryDialog(
                        installedAddons = emptyList(),
                        customDirectories = emptyList(),
                        onInstallAddon = { installedUrl = it },
                        onAddCustomDirectory = { _, _ -> Result.success(emptyList()) },
                        onRemoveCustomDirectory = {},
                        onOpenPhoneHandoff = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("addon_library_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("library_cat_subtitles")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_addon_list")
            .performScrollToNode(hasTestTag("library_addon_org_stremio_opensubtitlesv3"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_install_org_stremio_opensubtitlesv3")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("https://opensubtitles-v3.strem.io/manifest.json", installedUrl)
    }
}
