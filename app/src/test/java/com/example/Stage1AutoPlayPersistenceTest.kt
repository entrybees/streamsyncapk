package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AudioFormatPreference
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.RemuxPolicy
import com.example.data.model.ResolutionCap
import com.example.data.model.StremioStreamResponseDto
import com.example.data.model.SubtitleMode
import com.example.data.model.UnknownLanguagePolicy
import com.example.data.model.VideoFormatPreference
import com.example.data.repository.LocalHouseholdRepository
import com.example.data.settings.DeviceIdentityStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage1AutoPlayPersistenceTest {

    @Test
    fun deviceIdentityStore_persistsStableDeviceIdAcrossRestartsAndLocalCache() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store1 = DeviceIdentityStore(context)
        val firstId = store1.getOrCreateDeviceId()

        assertTrue("Device ID should start with dev_", firstId.startsWith("dev_"))
        assertEquals(20, firstId.length)

        // Simulate clearing app user preferences (sign-out) — dedicated identity store stays intact
        context.getSharedPreferences("streamsync_local_household", Context.MODE_PRIVATE)
            .edit().clear().commit()

        val store2 = DeviceIdentityStore(context)
        val secondId = store2.getOrCreateDeviceId()
        assertEquals("Device ID must remain stable after sign-out/restart", firstId, secondId)

        val profile = DevicePlaybackProfile(
            id = firstId,
            deviceId = firstId,
            displayName = "Living Room 65\" TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 148.5,
            speedMeasuredAtMs = 1_700_000_000_000L,
            hardwareSummary = DeviceHardwareCapabilities(
                maxDisplayWidth = 3840,
                maxDisplayHeight = 2160,
                supportsDolbyVision = true,
                supportedDolbyVisionProfiles = listOf(5, 8),
                supportsHdr10 = true,
                supportsHevcHardware = true,
                supportedAudioFormats = listOf(
                    AudioFormatPreference.DOLBY_ATMOS.name,
                    AudioFormatPreference.EAC3.name,
                    AudioFormatPreference.AAC.name
                ),
                supportsAudioPassthrough = true
            ),
            config = AutoPlayConfig(
                autoPlayEnabled = true,
                maxMovieSizeGb = 35.0,
                maxEpisodeSizeGb = 10.0,
                remuxPolicy = RemuxPolicy.PRIORITIZE_WHEN_SUITABLE.name,
                excludedAudioLanguages = listOf("ru"),
                subtitleMode = SubtitleMode.FORCED_ONLY.name
            ),
            lastActiveAtMs = 1_700_000_000_000L
        )
        store2.saveCachedDeviceProfile("user_alice", profile)
        val restored = store2.loadCachedDeviceProfile("user_alice", firstId)
        assertNotNull(restored)
        assertEquals("Living Room 65\" TV", restored?.displayName)
        assertEquals(35.0, restored?.config?.maxMovieSizeGb ?: 0.0, 0.001)
        assertEquals(listOf("ru"), restored?.config?.excludedAudioLanguages)
        assertTrue(restored?.hardwareSummary?.supportsDolbyVision == true)
        assertEquals(listOf(5, 8), restored?.hardwareSummary?.supportedDolbyVisionProfiles)
    }

    @Test
    fun autoPlayConfigAndHardware_firestoreMapRoundTripPreservesAllFields() {
        val originalConfig = AutoPlayConfig(
            autoPlayEnabled = true,
            autoFallbackEnabled = false,
            maxResolution = ResolutionCap.FHD_1080P.name,
            videoFormatPriority = listOf(
                VideoFormatPreference.HDR10.name,
                VideoFormatPreference.SDR.name,
                VideoFormatPreference.DOLBY_VISION.name
            ),
            maxMovieSizeGb = 12.5,
            maxEpisodeSizeGb = 3.5,
            remuxPolicy = RemuxPolicy.EXCLUDE.name,
            networkBandwidthCapMbps = 45.0,
            networkSafetyMarginPercent = 30,
            bitrateHeadroomMultiplier = 1.5,
            sustainedBufferingFallbackSec = 15,
            audioFormatPriority = listOf(
                AudioFormatPreference.EAC3.name,
                AudioFormatPreference.AAC.name
            ),
            preferredAudioLanguages = listOf("en", "es"),
            excludedAudioLanguages = listOf("ru", "fr"),
            unknownAudioLanguagePolicy = UnknownLanguagePolicy.SKIP.name,
            preferredSubtitleLanguage = "en",
            subtitleMode = SubtitleMode.ALWAYS_ON.name,
            preferSubtitlesMatchingAudio = true
        )

        val map = originalConfig.toFirestoreMap()
        val parsed = AutoPlayConfig.fromFirestoreMap(map)
        assertEquals(originalConfig.normalized(), parsed)

        val hw = DeviceHardwareCapabilities(
            maxDisplayWidth = 3840,
            maxDisplayHeight = 2160,
            supportsDolbyVision = true,
            supportedDolbyVisionProfiles = listOf(5, 7, 8),
            supportsHdr10 = true,
            supportsHdr10Plus = true,
            supportsHlg = true,
            supportsHevcHardware = true,
            supportsAv1Hardware = true,
            supportsVp9Hardware = true,
            supportedAudioFormats = listOf(
                AudioFormatPreference.DOLBY_ATMOS.name,
                AudioFormatPreference.DOLBY_TRUEHD.name,
                AudioFormatPreference.AAC.name
            ),
            supportsAudioPassthrough = true,
            probedAtMs = 123456L
        )
        val parsedHw = DeviceHardwareCapabilities.fromFirestoreMap(hw.toFirestoreMap())
        assertEquals(hw.normalized(), parsedHw)
    }

    @Test
    fun stremioBehaviorHints_moshiParsesVideoSizeFilenameAndBingeGroup() {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(StremioStreamResponseDto::class.java)
        val payload = """
            {
              "streams": [
                {
                  "name": "Torrentio\n4k DV",
                  "title": "Dune.Part.Two.2024.2160p.DV.Atmos.mkv\n👤 320 💾 18.4 GB ⚙️ RD+",
                  "url": "https://cdn.example.com/dune.mkv",
                  "behaviorHints": {
                    "videoSize": 19756849562,
                    "filename": "Dune.Part.Two.2024.2160p.DV.Atmos.mkv",
                    "bingeGroup": "torrentio|2160p|DV"
                  }
                }
              ]
            }
        """.trimIndent()

        val response = adapter.fromJson(payload)
        assertNotNull(response)
        val item = response!!.streams.first()
        assertEquals(19756849562L, item.behaviorHints?.videoSize)
        assertEquals("Dune.Part.Two.2024.2160p.DV.Atmos.mkv", item.behaviorHints?.filename)
        assertEquals("torrentio|2160p|DV", item.behaviorHints?.bingeGroup)
    }

    @Test
    fun multiDeviceIsolation_accountDefaultsAndSharedLibraryWorkIndependently() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = LocalHouseholdRepository(context)
        val userId = "local_user"
        repo.ensureHouseholdInitialized(userId, "Tester", "tester@example.com")

        // 1. Set Account Defaults
        val defaults = AutoPlayConfig(
            maxMovieSizeGb = 20.0,
            maxEpisodeSizeGb = 6.0,
            excludedAudioLanguages = listOf("ru")
        )
        repo.saveAccountAutoPlayDefaults(userId, defaults)
        val storedDefaults = repo.observeAccountAutoPlayDefaults(userId).first()
        assertNotNull(storedDefaults)
        assertEquals(20.0, storedDefaults!!.config.maxMovieSizeGb, 0.001)

        // 2. Register two independent TVs under the same household account
        val upstairsTv = DevicePlaybackProfile(
            id = "dev_upstairs_32tv",
            deviceId = "dev_upstairs_32tv",
            displayName = "Upstairs 32\" TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 35.0,
            config = defaults.copy(
                maxResolution = ResolutionCap.FHD_1080P.name,
                maxMovieSizeGb = 8.0,
                maxEpisodeSizeGb = 2.5,
                remuxPolicy = RemuxPolicy.EXCLUDE.name
            )
        )
        val downstairsTv = DevicePlaybackProfile(
            id = "dev_downstairs_65tv",
            deviceId = "dev_downstairs_65tv",
            displayName = "Downstairs 65\" TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 220.0,
            config = defaults.copy(
                maxResolution = ResolutionCap.UHD_4K.name,
                maxMovieSizeGb = 65.0,
                maxEpisodeSizeGb = 15.0,
                remuxPolicy = RemuxPolicy.PRIORITIZE_WHEN_SUITABLE.name
            )
        )
        repo.upsertDeviceProfile(userId, upstairsTv)
        repo.upsertDeviceProfile(userId, downstairsTv)

        val devices = repo.observeDevices(userId).first()
        assertEquals(2, devices.size)

        val fetchedUpstairs = devices.first { it.deviceId == "dev_upstairs_32tv" }
        val fetchedDownstairs = devices.first { it.deviceId == "dev_downstairs_65tv" }

        assertEquals(8.0, fetchedUpstairs.config.maxMovieSizeGb, 0.001)
        assertEquals(65.0, fetchedDownstairs.config.maxMovieSizeGb, 0.001)
        assertNotEquals(fetchedUpstairs.config.remuxPolicy, fetchedDownstairs.config.remuxPolicy)

        // 3. Updating Account Defaults must NOT overwrite existing configured devices
        val updatedDefaults = defaults.copy(maxMovieSizeGb = 15.0, maxEpisodeSizeGb = 4.0)
        repo.saveAccountAutoPlayDefaults(userId, updatedDefaults)

        val devicesAfterDefaultsUpdate = repo.observeDevices(userId).first()
        assertEquals(
            8.0,
            devicesAfterDefaultsUpdate.first { it.deviceId == "dev_upstairs_32tv" }.config.maxMovieSizeGb,
            0.001
        )
        assertEquals(
            65.0,
            devicesAfterDefaultsUpdate.first { it.deviceId == "dev_downstairs_65tv" }.config.maxMovieSizeGb,
            0.001
        )

        // 4. Rename device preserves deviceId and settings
        repo.renameDevice(userId, "dev_upstairs_32tv", "Bedroom TV")
        val renamed = repo.observeDevices(userId).first().first { it.deviceId == "dev_upstairs_32tv" }
        assertEquals("Bedroom TV", renamed.displayName)
        assertEquals("dev_upstairs_32tv", renamed.deviceId)
        assertEquals(8.0, renamed.config.maxMovieSizeGb, 0.001)

        // 5. Shared household Library remains intact and independent of per-device configs
        val profileId = repo.saveProfile(
            userId = userId,
            existingProfileId = null,
            name = "Primary",
            avatarColorHex = "#38BDF8",
            avatarIcon = "movie",
            rawPin = "",
            clearPin = false,
            existingPinHash = "",
            kidsMode = false
        ).getOrThrow()
        repo.toggleWatchlist(
            userId = userId,
            profileId = profileId,
            mediaId = "tt15239678",
            mediaType = "movie",
            title = "Dune: Part Two",
            posterUrl = "",
            releaseYear = "2024",
            currentlyInList = false
        )
        val library = repo.observeWatchlist(userId, profileId).first()
        assertTrue(library.any { it.mediaId == "tt15239678" })
        assertFalse(repo.observeDevices(userId).first().isEmpty())
    }
}
