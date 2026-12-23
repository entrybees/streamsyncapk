package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AudioFormatPreference
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.RemuxPolicy
import com.example.data.model.SubtitleMode
import com.example.data.model.UserProfile
import com.example.data.model.VideoFormatPreference
import com.example.data.settings.KaiSettings
import com.example.data.settings.KaiSettingsStore
import com.example.ui.components.LocalIsTv
import com.example.ui.playback.SpeedTestResult
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.StreamSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage4SettingsAndDeviceManagementTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleDevices(): Pair<DevicePlaybackProfile, DevicePlaybackProfile> {
        val livingRoom = DevicePlaybackProfile(
            id = "dev_living_room",
            deviceId = "dev_living_room",
            displayName = "Living Room 65\" TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 220.0,
            lastActiveAtMs = 2_000L,
            hardwareSummary = DeviceHardwareCapabilities(
                maxDisplayWidth = 3840,
                maxDisplayHeight = 2160,
                supportsDolbyVision = true,
                supportsHdr10 = true,
                supportsHevcHardware = true,
                supportedAudioFormats = listOf(
                    AudioFormatPreference.DOLBY_ATMOS.name,
                    AudioFormatPreference.EAC3.name,
                    AudioFormatPreference.AAC.name
                )
            ),
            config = AutoPlayConfig(
                autoPlayEnabled = true,
                maxMovieSizeGb = 25.0,
                maxEpisodeSizeGb = 8.0,
                preferredAudioLanguages = listOf("en"),
                excludedAudioLanguages = emptyList(),
                remuxPolicy = RemuxPolicy.ALLOW_WITHIN_LIMITS.name,
                subtitleMode = SubtitleMode.FORCED_ONLY.name
            )
        )
        val upstairs = DevicePlaybackProfile(
            id = "dev_upstairs",
            deviceId = "dev_upstairs",
            displayName = "Upstairs 32\" TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 42.0,
            lastActiveAtMs = 1_000L,
            hardwareSummary = DeviceHardwareCapabilities(
                maxDisplayWidth = 1920,
                maxDisplayHeight = 1080,
                supportsDolbyVision = false,
                supportsHdr10 = false,
                supportsHevcHardware = true,
                supportedAudioFormats = listOf(AudioFormatPreference.AAC.name)
            ),
            config = AutoPlayConfig(
                autoPlayEnabled = true,
                maxMovieSizeGb = 8.0,
                maxEpisodeSizeGb = 2.0,
                preferredAudioLanguages = listOf("en"),
                excludedAudioLanguages = listOf("ru"),
                remuxPolicy = RemuxPolicy.EXCLUDE.name,
                subtitleMode = SubtitleMode.ALWAYS_ON.name
            )
        )
        return livingRoom to upstairs
    }

    @Test
    fun smartAutoPlayPanel_isolatesEditsPerDeviceAndSupportsAccountDefaults() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settingsStore = KaiSettingsStore(context)
        val (initialLiving, initialUpstairs) = sampleDevices()

        var devicesState by mutableStateOf(listOf(initialLiving, initialUpstairs))
        var defaultsState by mutableStateOf(AutoPlayConfig(autoPlayEnabled = true, maxMovieSizeGb = 20.0))
        var speedTestClicked = false
        var lastSavedDefaults: AutoPlayConfig? = null
        val updatedDeviceIds = mutableListOf<String>()

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides false) {
                    val active = devicesState.first { it.deviceId == "dev_living_room" }
                    SettingsScreen(
                        activeProfile = UserProfile(id = "p1", name = "Household"),
                        settings = KaiSettings(),
                        settingsStore = settingsStore,
                        isLocalMode = true,
                        onOpenSources = {},
                        onSwitchProfile = {},
                        onSignOut = {},
                        registeredDevices = devicesState,
                        currentDeviceId = "dev_living_room",
                        activeDeviceProfile = active,
                        accountAutoPlayDefaults = defaultsState,
                        linkSpeedHintMbps = 180.0,
                        onUpdateDeviceProfile = { updated ->
                            updatedDeviceIds += updated.deviceId
                            devicesState = devicesState.map {
                                if (it.deviceId == updated.deviceId) updated else it
                            }
                        },
                        onSaveAccountAutoPlayDefaults = { cfg ->
                            lastSavedDefaults = cfg
                            defaultsState = cfg
                        },
                        lastSpeedTestResult = SpeedTestResult(
                            measuredMbps = 220.4,
                            sustainableMbps = 165.3,
                            latencyMs = 19L,
                            sourceLabel = "CDN Probe"
                        ),
                        onRunSpeedTest = { speedTestClicked = true }
                    )
                }
            }
        }

        // Persistent Editing Scope Banner explicitly names This Device
        composeRule.onNodeWithTag("autoplay_editing_scope_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Editing: Living Room 65\" TV (This Device)").assertIsDisplayed()

        // 1. Toggle AutoPlay off, run speed test, adjust limits, exclude Russian, change Remux & Subtitle mode
        composeRule.onNodeWithTag("autoplay_master_toggle").performScrollTo().performClick()
        assertFalse(devicesState.first { it.deviceId == "dev_living_room" }.config.autoPlayEnabled)
        assertTrue(
            "Upstairs TV must remain unaffected by Living Room edits",
            devicesState.first { it.deviceId == "dev_upstairs" }.config.autoPlayEnabled
        )

        composeRule.onNodeWithTag("autoplay_run_speed_test_button").performScrollTo().performClick()
        assertTrue(speedTestClicked)

        composeRule.onNodeWithTag("movie_size_increase").performScrollTo().performClick()
        assertEquals(26.0, devicesState.first { it.deviceId == "dev_living_room" }.config.maxMovieSizeGb, 0.01)
        assertEquals(8.0, devicesState.first { it.deviceId == "dev_upstairs" }.config.maxMovieSizeGb, 0.01)

        composeRule.onNodeWithTag("episode_size_preset_30").performScrollTo().performClick()
        assertEquals(3.0, devicesState.first { it.deviceId == "dev_living_room" }.config.maxEpisodeSizeGb, 0.01)

        composeRule.onNodeWithTag("excluded_lang_ru").performScrollTo().performClick()
        assertTrue("ru" in devicesState.first { it.deviceId == "dev_living_room" }.config.excludedAudioLanguages)

        composeRule.onNodeWithTag("subtitle_mode_always_off").performScrollTo().performClick()
        assertEquals(
            SubtitleMode.ALWAYS_OFF.name,
            devicesState.first { it.deviceId == "dev_living_room" }.config.subtitleMode
        )

        composeRule.onNodeWithTag("remux_policy_exclude").performScrollTo().performClick()
        assertEquals(
            RemuxPolicy.EXCLUDE.name,
            devicesState.first { it.deviceId == "dev_living_room" }.config.remuxPolicy
        )

        // Expand advanced controls and adjust safety margin
        composeRule.onNodeWithTag("autoplay_advanced_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("safety_margin_35").performScrollTo().performClick()
        assertEquals(35, devicesState.first { it.deviceId == "dev_living_room" }.config.networkSafetyMarginPercent)

        // 2. Switch editing target to Upstairs 32" TV and verify edits ONLY touch Upstairs
        composeRule.onNodeWithTag("scope_chip_dev_upstairs").performScrollTo().performClick()
        composeRule.onNodeWithTag("autoplay_editing_scope_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Editing: Upstairs 32\" TV (Remote Device)").assertIsDisplayed()
        composeRule.onNodeWithTag("movie_size_preset_150").performScrollTo().performClick()
        assertEquals(15.0, devicesState.first { it.deviceId == "dev_upstairs" }.config.maxMovieSizeGb, 0.01)
        assertEquals(
            "Living Room movie limit must remain 26.0 GB",
            26.0,
            devicesState.first { it.deviceId == "dev_living_room" }.config.maxMovieSizeGb,
            0.01
        )

        // 3. Switch editing target to Account Defaults and verify edits route to onSaveAccountAutoPlayDefaults
        composeRule.onNodeWithTag("scope_chip_account_defaults").performScrollTo().performClick()
        composeRule.onNodeWithTag("autoplay_editing_scope_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Editing: Account Defaults (New Devices Only)").assertIsDisplayed()
        val countBeforeDefaultsEdit = updatedDeviceIds.size
        composeRule.onNodeWithTag("autoplay_master_toggle").performScrollTo().performClick()
        assertNotNull(lastSavedDefaults)
        assertFalse(lastSavedDefaults!!.autoPlayEnabled)
        assertEquals(
            "Editing Account Defaults must NOT mutate existing device profiles",
            countBeforeDefaultsEdit,
            updatedDeviceIds.size
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
    fun tvDeviceManagement_displaysCapabilitiesAndSupportsRenameResetRemoveAndJumpToEdit() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settingsStore = KaiSettingsStore(context)
        val (livingRoom, upstairs) = sampleDevices()

        var devicesState by mutableStateOf(listOf(livingRoom, upstairs))
        var renamedPair: Pair<String, String>? = null
        var resetDeviceId: String? = null
        var removedDeviceId: String? = null

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    SettingsScreen(
                        activeProfile = UserProfile(id = "p1", name = "Household"),
                        settings = KaiSettings(),
                        settingsStore = settingsStore,
                        isLocalMode = false,
                        onOpenSources = {},
                        onSwitchProfile = {},
                        onSignOut = {},
                        registeredDevices = devicesState,
                        currentDeviceId = "dev_living_room",
                        activeDeviceProfile = devicesState.first { it.deviceId == "dev_living_room" },
                        accountAutoPlayDefaults = AutoPlayConfig(),
                        onUpdateDeviceProfile = { updated ->
                            devicesState = devicesState.map {
                                if (it.deviceId == updated.deviceId) updated else it
                            }
                        },
                        onRenameDevice = { id, name ->
                            renamedPair = id to name
                            devicesState = devicesState.map {
                                if (it.deviceId == id) it.copy(displayName = name) else it
                            }
                        },
                        onResetDeviceToDefaults = { dev -> resetDeviceId = dev.deviceId },
                        onRemoveDevice = { id ->
                            removedDeviceId = id
                            devicesState = devicesState.filterNot { it.deviceId == id }
                        }
                    )
                }
            }
        }

        // Video format priority reorder on TV layout works via Up button (HDR10 moves from index 2 -> 1)
        composeRule.onNodeWithTag("video_priority_up_hdr10").performScrollTo().performClick()
        val livingOrder = devicesState.first { it.deviceId == "dev_living_room" }.config.videoFormatPriority
        assertEquals(VideoFormatPreference.HDR10.name, livingOrder[1])
        assertEquals(VideoFormatPreference.HDR10_PLUS.name, livingOrder[2])

        // Switch to Devices category in left TV rail
        composeRule.onNodeWithTag("settings_cat_devices").performClick()
        composeRule.onNodeWithTag("device_management_section").assertIsDisplayed()
        composeRule.onNodeWithTag("device_card_dev_living_room").assertIsDisplayed()
        composeRule.onNodeWithTag("device_card_dev_upstairs").assertIsDisplayed()
        composeRule.onNodeWithText("This Device").assertIsDisplayed()
        composeRule.onNodeWithText("Dolby Vision").assertIsDisplayed()

        // Reset This Device to Account Defaults
        composeRule.onNodeWithTag("device_reset_to_defaults_button").performScrollTo().performClick()
        assertEquals("dev_living_room", resetDeviceId)

        // Rename Living Room TV while preserving deviceId
        composeRule.onNodeWithTag("rename_device_dev_living_room").performScrollTo().performClick()
        composeRule.onNodeWithTag("rename_device_input").performScrollTo().performTextReplacement("Basement OLED TV")
        composeRule.onNodeWithTag("rename_device_confirm_button").performScrollTo().performClick()
        assertEquals("dev_living_room" to "Basement OLED TV", renamedPair)
        assertEquals("Basement OLED TV", devicesState.first { it.deviceId == "dev_living_room" }.displayName)

        // Click Edit AutoPlay Settings on Upstairs TV -> jumps straight to Smart AutoPlay targeted at Upstairs
        composeRule.onNodeWithTag("edit_device_settings_dev_upstairs").performScrollTo().performClick()
        composeRule.onNodeWithTag("autoplay_editing_scope_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Editing: Upstairs 32\" TV (Remote Device)").assertIsDisplayed()

        // Return to Devices and remove remote device (This Device has no remove button)
        composeRule.onNodeWithTag("settings_cat_devices").performClick()
        composeRule.onNodeWithTag("remove_device_dev_upstairs").performScrollTo().performClick()
        assertEquals("dev_upstairs", removedDeviceId)
    }
}
