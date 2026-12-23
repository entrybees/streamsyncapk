package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.auth.isValidEmailAddress
import com.example.ui.components.GitHubUpdateBanner
import com.example.ui.components.GitHubUpdateDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.StreamSyncTheme
import com.example.update.GitHubReleaseInfo
import com.example.update.GitHubUpdateChecker
import com.example.update.GitHubUpdateUiState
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
}
