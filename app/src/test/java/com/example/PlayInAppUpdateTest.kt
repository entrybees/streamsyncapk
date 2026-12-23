package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ui.components.AppUpdateBanner
import com.example.ui.theme.StreamSyncTheme
import com.example.update.AppUpdateUiState
import com.example.update.PlayInAppUpdateController
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayInAppUpdateTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun mapUpdateAvailability_returnsAvailableWhenUpdateAvailableAndAllowed() {
        val state = PlayInAppUpdateController.mapUpdateAvailability(
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            installStatus = InstallStatus.UNKNOWN,
            availableVersionCode = 16,
            isFlexibleAllowed = true,
            isImmediateAllowed = true,
            userInitiated = false,
            currentVersionName = "15.0",
            currentVersionCode = 15
        )

        assertEquals(
            AppUpdateUiState.Available(
                availableVersionCode = 16,
                isFlexibleAllowed = true,
                isImmediateAllowed = true
            ),
            state
        )
    }

    @Test
    fun mapUpdateAvailability_returnsDownloadedWhenInstallStatusDownloaded() {
        val state = PlayInAppUpdateController.mapUpdateAvailability(
            updateAvailability = UpdateAvailability.UPDATE_NOT_AVAILABLE,
            installStatus = InstallStatus.DOWNLOADED,
            availableVersionCode = 16,
            isFlexibleAllowed = true,
            isImmediateAllowed = false,
            userInitiated = false,
            currentVersionName = "15.0",
            currentVersionCode = 15
        )

        assertEquals(AppUpdateUiState.Downloaded, state)
    }

    @Test
    fun mapUpdateAvailability_distinguishesSilentAndManualUpToDateChecks() {
        val silentState = PlayInAppUpdateController.mapUpdateAvailability(
            updateAvailability = UpdateAvailability.UPDATE_NOT_AVAILABLE,
            installStatus = InstallStatus.UNKNOWN,
            availableVersionCode = 15,
            isFlexibleAllowed = false,
            isImmediateAllowed = false,
            userInitiated = false,
            currentVersionName = "15.0",
            currentVersionCode = 15
        )
        assertEquals(AppUpdateUiState.Idle, silentState)

        val manualState = PlayInAppUpdateController.mapUpdateAvailability(
            updateAvailability = UpdateAvailability.UPDATE_NOT_AVAILABLE,
            installStatus = InstallStatus.UNKNOWN,
            availableVersionCode = 15,
            isFlexibleAllowed = false,
            isImmediateAllowed = false,
            userInitiated = true,
            currentVersionName = "15.0",
            currentVersionCode = 15
        )
        assertEquals(
            AppUpdateUiState.UpToDate(versionName = "15.0", versionCode = 15),
            manualState
        )
    }

    @Test
    fun mapInstallStatus_mapsDownloadingDownloadedFailedAndCanceled() {
        val downloading = PlayInAppUpdateController.mapInstallStatus(
            status = InstallStatus.DOWNLOADING,
            bytesDownloaded = 500L,
            totalBytesToDownload = 1000L,
            currentState = AppUpdateUiState.Idle
        )
        assertEquals(AppUpdateUiState.Downloading(progressPercent = 50), downloading)

        val downloaded = PlayInAppUpdateController.mapInstallStatus(
            status = InstallStatus.DOWNLOADED,
            bytesDownloaded = 1000L,
            totalBytesToDownload = 1000L,
            currentState = downloading
        )
        assertEquals(AppUpdateUiState.Downloaded, downloaded)

        val failed = PlayInAppUpdateController.mapInstallStatus(
            status = InstallStatus.FAILED,
            bytesDownloaded = 0L,
            totalBytesToDownload = 1000L,
            currentState = downloading
        )
        assertTrue(failed is AppUpdateUiState.Unavailable)

        val canceled = PlayInAppUpdateController.mapInstallStatus(
            status = InstallStatus.CANCELED,
            bytesDownloaded = 0L,
            totalBytesToDownload = 1000L,
            currentState = downloading
        )
        assertEquals(AppUpdateUiState.Idle, canceled)
    }

    @Test
    fun appUpdateBanner_availableStateTriggersUpdateAndDismissCallbacks() {
        var startClicked = false
        var dismissClicked = false

        composeRule.setContent {
            StreamSyncTheme {
                AppUpdateBanner(
                    state = AppUpdateUiState.Available(
                        availableVersionCode = 16,
                        isFlexibleAllowed = true,
                        isImmediateAllowed = true
                    ),
                    dismissed = false,
                    onStartUpdate = { startClicked = true },
                    onCompleteUpdate = {},
                    onDismiss = { dismissClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("app_update_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_now_button").assertIsDisplayed().performClick()
        assertTrue(startClicked)

        composeRule.onNodeWithTag("app_update_dismiss_button").assertIsDisplayed().performClick()
        assertTrue(dismissClicked)
    }

    @Test
    fun appUpdateBanner_downloadedStateTriggersRestartCallback() {
        var restartClicked = false

        composeRule.setContent {
            StreamSyncTheme {
                AppUpdateBanner(
                    state = AppUpdateUiState.Downloaded,
                    dismissed = false,
                    onStartUpdate = {},
                    onCompleteUpdate = { restartClicked = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("app_update_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_restart_button").assertIsDisplayed().performClick()
        assertTrue(restartClicked)
    }

    @Test
    fun appUpdateBanner_hiddenWhenDismissedOrIdleOrUpToDate() {
        composeRule.setContent {
            StreamSyncTheme {
                AppUpdateBanner(
                    state = AppUpdateUiState.Available(
                        availableVersionCode = 16,
                        isFlexibleAllowed = true,
                        isImmediateAllowed = false
                    ),
                    dismissed = true,
                    onStartUpdate = {},
                    onCompleteUpdate = {},
                    onDismiss = {}
                )
                AppUpdateBanner(
                    state = AppUpdateUiState.Idle,
                    dismissed = false,
                    onStartUpdate = {},
                    onCompleteUpdate = {},
                    onDismiss = {}
                )
                AppUpdateBanner(
                    state = AppUpdateUiState.UpToDate("15.0", 15),
                    dismissed = false,
                    onStartUpdate = {},
                    onCompleteUpdate = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("app_update_banner").assertDoesNotExist()
    }
}
