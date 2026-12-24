package com.example

import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.auth.isValidEmailAddress
import com.example.ui.components.GitHubUpdateBanner
import com.example.ui.components.GitHubUpdateDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.StreamSyncTheme
import com.example.update.GitHubReleaseInfo
import com.example.update.GitHubUpdateChecker
import com.example.update.GitHubUpdateUiState
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SideloadAuthAndUpdateTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun authScreen_hidesGoogleButtonOnFireTvWithoutPlayServices() {
        var resetEmailSent: String? = null

        composeRule.setContent {
            StreamSyncTheme {
                AuthScreen(
                    onAuthSuccess = {},
                    onSkipSignIn = {},
                    isGooglePlayServicesAvailable = false,
                    onSendPasswordReset = { email ->
                        resetEmailSent = email
                        Result.success(Unit)
                    }
                )
            }
        }

        composeRule.onNodeWithTag("auth_email_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_password_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_submit_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("forgot_set_password_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("skip_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertDoesNotExist()

        // Switch to Forgot / Set Password mode and send reset link for existing Google user
        composeRule.onNodeWithTag("forgot_set_password_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("auth_email_input").performScrollTo().performTextInput("family@gmail.com")
        composeRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("family@gmail.com", resetEmailSent)
        composeRule.onNodeWithTag("auth_status_message").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun authScreen_showsGoogleButtonWhenPlayServicesAvailable() {
        var signedInEmail: String? = null
        var authSucceeded = false

        composeRule.setContent {
            StreamSyncTheme {
                AuthScreen(
                    onAuthSuccess = { authSucceeded = true },
                    onSkipSignIn = {},
                    isGooglePlayServicesAvailable = true,
                    onEmailSignIn = { email, _ ->
                        signedInEmail = email
                        Result.success(Unit)
                    }
                )
            }
        }

        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_email_input").performScrollTo().performTextInput("member@example.com")
        composeRule.onNodeWithTag("auth_password_input").performScrollTo().performTextInput("secret123")
        composeRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("member@example.com", signedInEmail)
        assertTrue(authSucceeded)
    }

    @Test
    fun emailValidation_acceptsValidAndRejectsInvalid() {
        assertTrue(isValidEmailAddress("user@gmail.com"))
        assertTrue(isValidEmailAddress("first.last+tv@example.co.uk"))
        assertFalse(isValidEmailAddress(""))
        assertFalse(isValidEmailAddress("not-an-email"))
        assertFalse(isValidEmailAddress("missing@domain"))
    }

    @Test
    fun gitHubUpdateChecker_versionComparisonHandlesCommonTags() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v50", "49.0", 49))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v50.0", "49.0", 49))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v49.1", "49.0", 49))
        assertTrue(GitHubUpdateChecker.isNewerVersion("release-50.0-firetv", "49.0", 49))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v49", "49.0", 49))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v49.0", "49.0", 49))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v48.9", "49.0", 49))
        assertFalse(GitHubUpdateChecker.isNewerVersion("invalid-tag", "49.0", 49))
    }

    @Test
    fun gitHubUpdateChecker_validatesRepoSlugsAndTrustedGitHubUrls() {
        assertTrue(GitHubUpdateChecker.isValidRepoSlug("my-user/streamsync-sideload"))
        assertFalse(GitHubUpdateChecker.isValidRepoSlug(""))
        assertFalse(GitHubUpdateChecker.isValidRepoSlug("only-owner"))
        assertFalse(GitHubUpdateChecker.isValidRepoSlug("owner/repo/extra"))

        assertTrue(GitHubUpdateChecker.isTrustedGitHubUrl("https://github.com/u/r/releases/download/v50.0/StreamSync-v50.0.apk"))
        assertTrue(GitHubUpdateChecker.isTrustedGitHubUrl("https://objects.githubusercontent.com/asset/app.apk"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("http://github.com/u/r/releases/latest"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("https://evil.example.com/fake.apk"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("javascript:alert(1)"))
    }

    @Test
    fun gitHubUpdateChecker_parsesApkAssetAndIgnoresDrafts() {
        val releaseJson = """
            {
              "tag_name": "v50.0",
              "name": "StreamSync v50.0 Fire TV",
              "body": "- Added Fire TV email login\n- Improved EPG speed",
              "html_url": "https://github.com/my-user/streamsync-sideload/releases/tag/v50.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/my-user/streamsync-sideload/releases/download/v50.0/checksums.txt",
                  "size": 128
                },
                {
                  "name": "StreamSync-v50.0.apk",
                  "browser_download_url": "https://github.com/my-user/streamsync-sideload/releases/download/v50.0/StreamSync-v50.0.apk",
                  "size": 45000000
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubUpdateChecker.parseReleaseJson(releaseJson)
        assertNotNull(parsed)
        assertEquals("v50.0", parsed?.tagName)
        assertEquals("StreamSync-v50.0.apk", parsed?.apkAssetName)
        assertEquals(
            "https://github.com/my-user/streamsync-sideload/releases/download/v50.0/StreamSync-v50.0.apk",
            parsed?.preferredDownloadUrl
        )

        val draftJson = """{"tag_name":"v51.0","html_url":"https://github.com/u/r/releases/tag/v51.0","draft":true}"""
        assertNull(GitHubUpdateChecker.parseReleaseJson(draftJson))
    }

    @Test
    fun gitHubUpdateBannerAndDialog_renderAndInvokeCallbacks() {
        val release = GitHubReleaseInfo(
            tagName = "v50.0",
            releaseName = "StreamSync v50.0",
            releaseNotes = "Fire TV support and smoother playback.",
            htmlUrl = "https://github.com/u/r/releases/tag/v50.0",
            apkAssetUrl = "https://github.com/u/r/releases/download/v50.0/StreamSync-v50.0.apk",
            apkAssetName = "StreamSync-v50.0.apk",
            apkSizeBytes = 42_000_000L
        )
        var openedRelease: GitHubReleaseInfo? = null
        var detailsOpened = false
        var dismissed = false

        composeRule.setContent {
            StreamSyncTheme {
                GitHubUpdateBanner(
                    state = GitHubUpdateUiState.UpdateAvailable(release),
                    dismissed = false,
                    onOpenDownload = { openedRelease = it },
                    onShowDetails = { detailsOpened = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("github_update_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("github_update_open_button").performClick()
        assertEquals(release, openedRelease)

        composeRule.onNodeWithTag("github_update_details_button").performClick()
        assertTrue(detailsOpened)

        composeRule.onNodeWithTag("github_update_dismiss_button").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun gitHubUpdateDialog_displaysNotesAndTriggersDownload() {
        val release = GitHubReleaseInfo(
            tagName = "v50.0",
            releaseName = "StreamSync v50.0",
            releaseNotes = "Added Fire TV hybrid login.",
            htmlUrl = "https://github.com/u/r/releases/tag/v50.0",
            apkAssetUrl = "https://github.com/u/r/releases/download/v50.0/StreamSync-v50.0.apk",
            apkAssetName = "StreamSync-v50.0.apk",
            apkSizeBytes = 42_000_000L
        )
        var downloadTriggered = false

        composeRule.setContent {
            StreamSyncTheme {
                GitHubUpdateDialog(
                    release = release,
                    onOpenDownload = { downloadTriggered = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("github_update_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Added Fire TV hybrid login.").assertIsDisplayed()
        composeRule.onNodeWithTag("github_update_dialog_open_button").performClick()
        assertTrue(downloadTriggered)
    }

    @Test
    fun mainActivity_launchesWithoutCrashing() {
        listOf<Boolean?>(false, true, null).forEach { overrideValue ->
            com.example.auth.PlayServicesAvailability.testOverride = overrideValue
            try {
                val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
                assertNotNull(controller.get())
                controller.pause().stop().destroy()
            } finally {
                com.example.auth.PlayServicesAvailability.testOverride = null
            }
        }
    }

    @Test
    fun authScreen_tvModeShowsQrImmediatelyAndTogglesRemoteForm() {
        composeRule.setContent {
            StreamSyncTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalIsTv provides true
                ) {
                    AuthScreen(
                        onAuthSuccess = {},
                        onSkipSignIn = {},
                        isGooglePlayServicesAvailable = false
                    )
                }
            }
        }

        // TV opens directly to the live Phone QR screen with NO text inputs popping up the keyboard
        composeRule.onNodeWithTag("auth_tv_qr_card").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_phone_handoff_status").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_spam_folder_tip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_email_input").assertDoesNotExist()
        composeRule.onNodeWithTag("google_sign_in_button").assertDoesNotExist()

        // Optional TV remote fallback can still be opened and closed cleanly
        composeRule.onNodeWithTag("auth_use_tv_keyboard_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_email_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_back_to_qr_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_tv_qr_card").assertIsDisplayed()
    }

    @Test
    fun authPhoneHandoffServer_enforcesTokenAndProcessesSubmissions() = kotlinx.coroutines.runBlocking {
        var lastAction: com.example.auth.AuthHandoffAction? = null
        var lastEmail: String? = null
        val server = com.example.auth.AuthPhoneHandoffServer { submission ->
            lastAction = submission.action
            lastEmail = submission.email
            com.example.auth.AuthHandoffResult(
                ok = true,
                message = "Signed in!",
                authCompleted = submission.action != com.example.auth.AuthHandoffAction.RESET_PASSWORD
            )
        }

        val session = server.start(this, explicitHostIp = "127.0.0.1").getOrThrow()
        val client = okhttp3.OkHttpClient()
        try {
            // Missing token must be rejected with 403
            val unauthResp = client.newCall(
                okhttp3.Request.Builder().url(session.displayUrl).get().build()
            ).execute()
            assertEquals(403, unauthResp.code)
            unauthResp.close()

            // Valid QR URL serves the mobile sign-in HTML page with security headers & spam folder tip
            val pageResp = client.newCall(
                okhttp3.Request.Builder().url(session.qrUrl).get().build()
            ).execute()
            assertEquals(200, pageResp.code)
            assertEquals("no-store", pageResp.header("Cache-Control"))
            assertEquals("DENY", pageResp.header("X-Frame-Options"))
            val html = pageResp.body?.string().orEmpty()
            assertTrue(html.contains("Sign In From Your Phone"))
            assertTrue(html.contains("Spam / Junk"))
            pageResp.close()

            // Valid POST reset_password succeeds without closing server
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val resetResp = client.newCall(
                okhttp3.Request.Builder()
                    .url("${session.displayUrl}/api/auth")
                    .header("X-Session-Token", session.token)
                    .post(
                        """{"action":"reset_password","email":"family@gmail.com","password":""}"""
                            .toRequestBody(mediaType)
                    )
                    .build()
            ).execute()
            assertEquals(200, resetResp.code)
            assertEquals(com.example.auth.AuthHandoffAction.RESET_PASSWORD, lastAction)
            assertEquals("family@gmail.com", lastEmail)
            resetResp.close()

            // Valid POST sign_in succeeds and triggers callback
            val signInResp = client.newCall(
                okhttp3.Request.Builder()
                    .url("${session.displayUrl}/api/auth")
                    .header("X-Session-Token", session.token)
                    .post(
                        """{"action":"sign_in","email":"member@gmail.com","password":"password123"}"""
                            .toRequestBody(mediaType)
                    )
                    .build()
            ).execute()
            assertEquals(200, signInResp.code)
            assertEquals(com.example.auth.AuthHandoffAction.SIGN_IN, lastAction)
            assertEquals("member@gmail.com", lastEmail)
            signInResp.close()
        } finally {
            server.stop()
        }
    }

    @Test
    fun gitHubApkInstaller_validatesApkHeaderAndBlocksUntrustedHost() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val validApk = java.io.File(context.cacheDir, "valid_test.apk").apply {
            writeBytes(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 0x03, 0x04, 0x14, 0x00))
        }
        val badApk = java.io.File(context.cacheDir, "bad_test.apk").apply {
            writeText("<html>not an apk</html>")
        }
        try {
            assertTrue(com.example.update.GitHubApkInstaller.isValidApkArchiveHeader(validApk))
            assertFalse(com.example.update.GitHubApkInstaller.isValidApkArchiveHeader(badApk))

            val untrustedRelease = GitHubReleaseInfo(
                tagName = "v52.0",
                releaseName = "StreamSync v52.0",
                releaseNotes = "",
                htmlUrl = "https://evil.example.com/release",
                apkAssetUrl = "https://evil.example.com/fake.apk",
                apkAssetName = "fake.apk",
                apkSizeBytes = 1024L
            )
            val result = com.example.update.GitHubApkInstaller.downloadReleaseApk(
                context = context,
                release = untrustedRelease,
                onProgress = { _, _ -> }
            )
            assertTrue(result.isFailure)
        } finally {
            validApk.delete()
            badApk.delete()
        }
    }

    @Test
    fun gitHubUpdateDialog_rendersDownloadProgressAndPermissionPrompt() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val dummyFile = java.io.File(context.cacheDir, "dummy.apk")
        val release = GitHubReleaseInfo(
            tagName = "v52.0",
            releaseName = "StreamSync v52.0",
            releaseNotes = "Direct in-app Fire TV installer.",
            htmlUrl = "https://github.com/entrybees/streamsyncapk/releases/tag/v52.0",
            apkAssetUrl = "https://github.com/entrybees/streamsyncapk/releases/download/v52.0/StreamSync-v52.0.apk",
            apkAssetName = "StreamSync-v52.0.apk",
            apkSizeBytes = 40_000_000L
        )
        var settingsOpened = false
        var installClicked = false

        composeRule.setContent {
            StreamSyncTheme {
                GitHubUpdateDialog(
                    release = release,
                    onOpenDownload = {},
                    onDismiss = {},
                    downloadState = com.example.update.ApkDownloadState.NeedsInstallPermission(release, dummyFile),
                    onOpenInstallSettings = { settingsOpened = true },
                    onInstallReadyApk = { installClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("github_update_permission_card").assertIsDisplayed()
        composeRule.onNodeWithTag("github_update_allow_unknown_apps_button").performClick()
        assertTrue(settingsOpened)
        composeRule.onNodeWithTag("github_update_install_now_button").performClick()
        assertTrue(installClicked)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
    fun authScreen_tvBrandBadgeFitsWithoutTopClippingOn540dpViewport() {
        composeRule.setContent {
            StreamSyncTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalIsTv provides true
                ) {
                    AuthScreen(
                        onAuthSuccess = {},
                        onSkipSignIn = {},
                        isGooglePlayServicesAvailable = true
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val badgeNode = composeRule.onNodeWithTag("auth_brand_badge").assertIsDisplayed()
        val bounds = badgeNode.fetchSemanticsNode().boundsInRoot
        assertTrue("Expected StreamSync logo top (${bounds.top}) to have safe top margin", bounds.top >= 16f)
        composeRule.onNodeWithTag("auth_tv_qr_card").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_use_tv_keyboard_button").assertIsDisplayed()
        composeRule.onNodeWithTag("skip_sign_in_button").assertIsDisplayed()
    }

    @Test
    fun phoneHandoffServer_supportsBlackoutIptvDiscoveryAndSave() = kotlinx.coroutines.runBlocking {
        var receivedPayload: com.example.data.remote.PhoneHandoffPayload? = null
        val server = com.example.data.remote.PhoneHandoffServer(
            onDiscoverBlackoutServices = { backendUrl ->
                Result.success(
                    listOf(
                        com.example.data.remote.BlackoutServiceInfo(
                            id = "texan_live",
                            name = "The Texan Live",
                            directServerUrl = backendUrl,
                            hasGuideFix = true
                        )
                    )
                )
            },
            onPayloadReceived = { receivedPayload = it }
        )

        val session = server.start(this, explicitHostIp = "127.0.0.1").getOrThrow()
        val client = okhttp3.OkHttpClient()
        val mediaType = "application/json; charset=utf-8".toMediaType()
        try {
            val pageResp = client.newCall(
                okhttp3.Request.Builder().url(session.qrUrl).get().build()
            ).execute()
            assertEquals(200, pageResp.code)
            val html = pageResp.body?.string().orEmpty()
            assertTrue(html.contains("Blackout IPTV"))
            assertTrue(html.contains("http://thetexan.blackoutvault.bid"))
            pageResp.close()

            val discoverResp = client.newCall(
                okhttp3.Request.Builder()
                    .url("${session.displayUrl}/api/blackout/services")
                    .header("X-Session-Token", session.token)
                    .post("""{"serverUrl":"http://thetexan.blackoutvault.bid"}""".toRequestBody(mediaType))
                    .build()
            ).execute()
            assertEquals(200, discoverResp.code)
            val discoverBody = discoverResp.body?.string().orEmpty()
            assertTrue(discoverBody.contains("texan_live"))
            assertTrue(discoverBody.contains("The Texan Live"))
            discoverResp.close()

            val saveResp = client.newCall(
                okhttp3.Request.Builder()
                    .url("${session.displayUrl}/api/iptv")
                    .header("X-Session-Token", session.token)
                    .post(
                        """{"mode":"blackout","name":"The Texan","serverUrl":"http://thetexan.blackoutvault.bid","serviceId":"texan_live","username":"demo","password":"secret"}"""
                            .toRequestBody(mediaType)
                    )
                    .build()
            ).execute()
            assertEquals(200, saveResp.code)
            saveResp.close()

            val blackoutPayload = receivedPayload as? com.example.data.remote.PhoneHandoffPayload.SaveIptvBlackout
            assertNotNull(blackoutPayload)
            assertEquals("The Texan", blackoutPayload?.name)
            assertEquals("http://thetexan.blackoutvault.bid", blackoutPayload?.serverUrl)
            assertEquals("texan_live", blackoutPayload?.serviceId)
            assertEquals("demo", blackoutPayload?.username)
            assertEquals("secret", blackoutPayload?.password)
        } finally {
            server.stop()
        }
    }
}
