package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.ui.components.LocalIsTv
import com.example.data.model.AudioFormatPreference
import com.example.data.model.AutoPlayConfig
import com.example.data.model.AutoPlayPlaybackCandidate
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.PlaybackRequest
import com.example.data.model.ResolvedStream
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioVideoEpisode
import com.example.data.model.SubtitleMode
import com.example.ui.playback.AudioTrackInspectionResult
import com.example.ui.playback.AutoPlaySubtitleResolver
import com.example.ui.playback.CandidateFallbackController
import com.example.ui.playback.ContainerAudioPolicyInspector
import com.example.ui.playback.ContainerAudioTrackDescriptor
import com.example.ui.playback.ContainerSubtitleTrackDescriptor
import com.example.ui.playback.FallbackAdvanceResult
import com.example.ui.playback.SubtitleTrackDecision
import com.example.ui.screens.MediaDetailScreen
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.MediaDetailUiModel
import com.example.ui.viewmodel.UiState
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
class Stage3PlaybackAndFallbackTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun containerAudioInspector_rejectsAllExcludedContainerAndSelectsPermittedEnglishInMultiAudio() {
        // Case 1: Stealth Russian-only container -> triggers immediate fallback
        val russianOnlyTracks = listOf(
            ContainerAudioTrackDescriptor(0, 0, "rus", "Russian 5.1", supported = true, selected = true)
        )
        val rusResult = ContainerAudioPolicyInspector.inspect(
            tracks = russianOnlyTracks,
            preferredLanguages = listOf("en"),
            excludedLanguages = listOf("ru")
        )
        assertTrue(rusResult is AudioTrackInspectionResult.AllTracksExcluded)
        assertEquals(listOf("ru"), (rusResult as AudioTrackInspectionResult.AllTracksExcluded).excludedLanguages)

        // Case 2: Multi-audio container where Russian defaulted at index 0, English at index 1 -> switches to English!
        val multiTracks = listOf(
            ContainerAudioTrackDescriptor(0, 0, "rus", "Russian Dub", supported = true, selected = true),
            ContainerAudioTrackDescriptor(0, 1, "eng", "English Original", supported = true, selected = false)
        )
        val multiResult = ContainerAudioPolicyInspector.inspect(
            tracks = multiTracks,
            preferredLanguages = listOf("en"),
            excludedLanguages = listOf("ru")
        )
        assertTrue(multiResult is AudioTrackInspectionResult.SelectPreferredTrack)
        val pick = multiResult as AudioTrackInspectionResult.SelectPreferredTrack
        assertEquals(1, pick.trackIndex)
        assertEquals("en", pick.languageCode)
    }

    @Test
    fun subtitleResolver_operatesIndependentlyOfAudioLanguageAcrossAllModes() {
        val tracks = listOf(
            ContainerSubtitleTrackDescriptor(1, 0, "en", "English Full", isForced = false, selected = false),
            ContainerSubtitleTrackDescriptor(1, 1, "en", "English Forced", isForced = true, selected = false),
            ContainerSubtitleTrackDescriptor(1, 2, "es", "Spanish Full", isForced = false, selected = false)
        )

        // ALWAYS_OFF -> disabled even when Japanese audio plays
        val off = AutoPlaySubtitleResolver.resolve(
            tracks = tracks,
            config = AutoPlayConfig(
                preferredAudioLanguages = listOf("ja"),
                preferredSubtitleLanguage = "en",
                subtitleMode = SubtitleMode.ALWAYS_OFF.name
            ),
            activeAudioLanguage = "ja"
        )
        assertEquals(SubtitleTrackDecision.DisableSubtitles, off)

        // FORCED_ONLY -> selects forced English track (index 1)
        val forced = AutoPlaySubtitleResolver.resolve(
            tracks = tracks,
            config = AutoPlayConfig(
                preferredAudioLanguages = listOf("en"),
                preferredSubtitleLanguage = "en",
                subtitleMode = SubtitleMode.FORCED_ONLY.name
            ),
            activeAudioLanguage = "en"
        )
        assertEquals(SubtitleTrackDecision.SelectTrack(1, 1), forced)

        // ALWAYS_ON with Spanish subtitle language (decoupled from English audio) -> selects Spanish full (index 2)
        val alwaysOnSpanish = AutoPlaySubtitleResolver.resolve(
            tracks = tracks,
            config = AutoPlayConfig(
                preferredAudioLanguages = listOf("en"),
                preferredSubtitleLanguage = "es",
                subtitleMode = SubtitleMode.ALWAYS_ON.name,
                preferSubtitlesMatchingAudio = false
            ),
            activeAudioLanguage = "en"
        )
        assertEquals(SubtitleTrackDecision.SelectTrack(1, 2), alwaysOnSpanish)

        // preferSubtitlesMatchingAudio = true -> matches active English audio instead of Spanish subtitle default
        val matchAudio = AutoPlaySubtitleResolver.resolve(
            tracks = tracks,
            config = AutoPlayConfig(
                preferredSubtitleLanguage = "es",
                subtitleMode = SubtitleMode.ALWAYS_ON.name,
                preferSubtitlesMatchingAudio = true
            ),
            activeAudioLanguage = "en"
        )
        assertEquals(SubtitleTrackDecision.SelectTrack(1, 0), matchAudio)
    }

    @Test
    fun candidateFallbackController_advancesOnErrorAndBufferingWithStabilityGuard() {
        val candidates = listOf(
            AutoPlayPlaybackCandidate("https://cdn.example.com/1.mkv", "Torrentio", "4K DV", "18 GB"),
            AutoPlayPlaybackCandidate("https://cdn.example.com/2.mkv", "Torrentio", "4K HDR10", "14 GB"),
            AutoPlayPlaybackCandidate("https://cdn.example.com/3.mkv", "Torrentio", "1080p", "5 GB")
        )
        var controller = CandidateFallbackController(candidates = candidates, autoFallbackEnabled = true)

        // Startup sustained buffering for 12s triggers fallback
        val (s1, trigger1) = controller.onPlaybackTick(nowMs = 1_000L, deltaMs = 400L, isPlaying = false, isBuffering = true, sustainedBufferingThresholdSec = 10)
        assertFalse(trigger1)
        val (s2, trigger2) = s1.onPlaybackTick(nowMs = 11_500L, deltaMs = 400L, isPlaying = false, isBuffering = true, sustainedBufferingThresholdSec = 10)
        assertTrue(trigger2)

        // Advance to candidate 2
        val (s3, adv1) = s2.advanceOnFailure("sustained buffering")
        assertTrue(adv1 is FallbackAdvanceResult.SwitchTo)
        assertEquals("https://cdn.example.com/2.mkv", (adv1 as FallbackAdvanceResult.SwitchTo).nextCandidate.streamUrl)
        assertEquals(1, s3.currentIndex)

        // Play smoothly for 30s -> enters stability guard (threshold doubles to prevent thrashing!)
        val (stableState, _) = s3.onPlaybackTick(nowMs = 45_000L, deltaMs = 30_000L, isPlaying = true, isBuffering = false, sustainedBufferingThresholdSec = 10)
        assertTrue(stableState.isPlaybackStable)
        val (bufA, trigA) = stableState.onPlaybackTick(nowMs = 50_000L, deltaMs = 400L, isPlaying = false, isBuffering = true, sustainedBufferingThresholdSec = 10)
        assertFalse(trigA)
        val (_, trigB) = bufA.onPlaybackTick(nowMs = 62_000L, deltaMs = 400L, isPlaying = false, isBuffering = true, sustainedBufferingThresholdSec = 10)
        assertFalse("Stability guard must prevent premature fallback on brief mid-movie stall", trigB)

        // Exhaust remaining candidates -> returns Exhausted summary
        val (s4, adv2) = stableState.advanceOnFailure("playback error")
        assertTrue(adv2 is FallbackAdvanceResult.SwitchTo)
        val (_, adv3) = s4.advanceOnFailure("playback error")
        assertTrue(adv3 is FallbackAdvanceResult.Exhausted)
    }

    @Test
    fun mediaDetailScreen_smartAutoPlayLaunchesBestEligibleStreamAndAllowsManualOverride() {
        val rusStream = ResolvedStream(
            addonName = "Torrentio",
            displayName = "Torrentio RD+ 4K DV",
            detailText = "Dune.2024.2160p.DV.mkv\n🇷🇺 💾 16.0 GB ⚙️ RD+",
            playableUrl = "https://rd.example.com/rus.mkv",
            magnetUri = null,
            externalUrl = null,
            videoSizeBytes = (16.0 * 1_073_741_824.0).toLong()
        )
        val engStream = ResolvedStream(
            addonName = "Torrentio",
            displayName = "Torrentio RD+ 4K HDR10",
            detailText = "Dune.2024.2160p.HDR10.ENG.mkv\n🇬🇧 💾 14.0 GB ⚙️ RD+",
            playableUrl = "https://rd.example.com/eng.mkv",
            magnetUri = null,
            externalUrl = null,
            videoSizeBytes = (14.0 * 1_073_741_824.0).toLong()
        )
        val profile = DevicePlaybackProfile(
            id = "dev_test_tv",
            deviceId = "dev_test_tv",
            displayName = "Living Room TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 250.0,
            hardwareSummary = DeviceHardwareCapabilities(
                maxDisplayWidth = 3840,
                maxDisplayHeight = 2160,
                supportsDolbyVision = true,
                supportsHdr10 = true,
                supportsHevcHardware = true,
                supportedAudioFormats = listOf(AudioFormatPreference.EAC3.name, AudioFormatPreference.AAC.name)
            ),
            config = AutoPlayConfig(
                autoPlayEnabled = true,
                maxMovieSizeGb = 25.0,
                preferredAudioLanguages = listOf("en"),
                excludedAudioLanguages = listOf("ru")
            )
        )
        val detailModel = MediaDetailUiModel(
            meta = StremioMetaDetail(
                id = "tt15239678",
                type = "movie",
                name = "Dune: Part Two",
                runtime = "166 min"
            ),
            streams = listOf(rusStream, engStream),
            subtitles = emptyList(),
            isLoadingStreams = false,
            selectedEpisodeId = "tt15239678"
        )

        var launchedRequest: PlaybackRequest? = null
        composeRule.setContent {
            StreamSyncTheme {
                MediaDetailScreen(
                    detailState = UiState.Success(detailModel),
                    inWatchlist = false,
                    historyEntry = null,
                    onBack = {},
                    onToggleWatchlist = { _, _, _, _, _ -> },
                    onToggleWatched = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSelectEpisode = {},
                    onPlayStream = { launchedRequest = it },
                    onGoToAddons = {},
                    deviceProfile = profile
                )
            }
        }

        // Primary Play button exists and launches the English HDR10 stream (skipping excluded Russian 4K DV)
        composeRule.onNodeWithTag("detail_play_button").assertIsDisplayed().performClick()
        val req = launchedRequest
        assertNotNull(req)
        assertEquals("https://rd.example.com/eng.mkv", req!!.streamUrl)
        assertTrue(req.selectionExplanation.contains("Selected:"))
        assertEquals(1, req.fallbackCandidates.size)
    }

    @Test
    fun mediaDetailScreen_showsExplanationBannerWhenNoStreamsEligibleAndStillAllowsManualSelection() {
        val oversizedStream = ResolvedStream(
            addonName = "Torrentio",
            displayName = "Torrentio RD+ 4K Remux",
            detailText = "Film.2024.2160p.REMUX.ENG.mkv\n🇬🇧 💾 68.0 GB ⚙️ RD+",
            playableUrl = "https://rd.example.com/remux68.mkv",
            magnetUri = null,
            externalUrl = null,
            videoSizeBytes = (68.0 * 1_073_741_824.0).toLong()
        )
        val profile = DevicePlaybackProfile(
            id = "dev_bedroom_tv",
            deviceId = "dev_bedroom_tv",
            displayName = "Upstairs 32\" TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 100.0,
            hardwareSummary = DeviceHardwareCapabilities(maxDisplayWidth = 3840, maxDisplayHeight = 2160),
            config = AutoPlayConfig(autoPlayEnabled = true, maxMovieSizeGb = 15.0)
        )
        val detailModel = MediaDetailUiModel(
            meta = StremioMetaDetail(id = "tt999", type = "movie", name = "Huge Remux Film", runtime = "120 min"),
            streams = listOf(oversizedStream),
            subtitles = emptyList(),
            isLoadingStreams = false,
            selectedEpisodeId = "tt999"
        )

        var manualLaunchUrl: String? = null
        composeRule.setContent {
            StreamSyncTheme {
                MediaDetailScreen(
                    detailState = UiState.Success(detailModel),
                    inWatchlist = false,
                    historyEntry = null,
                    onBack = {},
                    onToggleWatchlist = { _, _, _, _, _ -> },
                    onToggleWatched = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSelectEpisode = {},
                    onPlayStream = { manualLaunchUrl = it.streamUrl },
                    onGoToAddons = {},
                    deviceProfile = profile
                )
            }
        }

        // Pressing Play does NOT auto-launch the oversized stream
        composeRule.onNodeWithTag("detail_play_button").performClick()
        assertEquals(null, manualLaunchUrl)

        // Scroll to the explanation banner and manual stream card on phone viewport
        composeRule.onNodeWithTag("media_detail_screen")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("autoplay_explanation_banner"))
        composeRule.onNodeWithTag("autoplay_explanation_banner").assertIsDisplayed()

        // Manual override on the stream card still works!
        composeRule.onNodeWithTag("media_detail_screen")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("play_stream_button"))
        composeRule.onAllNodesWithTag("play_stream_button")[0].performClick()
        assertEquals("https://rd.example.com/remux68.mkv", manualLaunchUrl)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
    fun tvMediaDetailScreen_autoPlayOnCentersLayoutAndTogglesAvailableStreamsPane() {
        val stream4k = ResolvedStream(
            addonName = "Torrentio",
            displayName = "Torrentio RD+ 4K DV",
            detailText = "Interstellar.2014.2160p.DV.ENG.mkv\n🇬🇧 💾 18.0 GB ⚙️ RD+",
            playableUrl = "https://rd.example.com/4k_dv.mkv",
            magnetUri = null,
            externalUrl = null,
            videoSizeBytes = (18.0 * 1_073_741_824.0).toLong()
        )
        val profile = DevicePlaybackProfile(
            id = "dev_4k_tv",
            deviceId = "dev_4k_tv",
            displayName = "Living Room 65\" TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 250.0,
            hardwareSummary = DeviceHardwareCapabilities(
                maxDisplayWidth = 3840,
                maxDisplayHeight = 2160,
                supportsDolbyVision = true,
                supportsHdr10 = true,
                supportsHevcHardware = true
            ),
            config = AutoPlayConfig(autoPlayEnabled = true, maxMovieSizeGb = 25.0)
        )
        val detailModel = MediaDetailUiModel(
            meta = StremioMetaDetail(
                id = "tt0816692",
                type = "movie",
                name = "Interstellar",
                runtime = "169 min"
            ),
            streams = listOf(stream4k),
            subtitles = emptyList(),
            isLoadingStreams = false,
            selectedEpisodeId = "tt0816692"
        )

        var manualUrl: String? = null
        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    MediaDetailScreen(
                        detailState = UiState.Success(detailModel),
                        inWatchlist = false,
                        historyEntry = null,
                        onBack = {},
                        onToggleWatchlist = { _, _, _, _, _ -> },
                        onToggleWatched = { _, _, _, _, _, _, _, _, _, _ -> },
                        onSelectEpisode = {},
                        onPlayStream = { manualUrl = it.streamUrl },
                        onGoToAddons = {},
                        deviceProfile = profile
                    )
                }
            }
        }

        // Centered layout is shown by default when AutoPlay is ON; right streams pane is hidden
        composeRule.onNodeWithTag("tv_centered_detail_layout").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_streams_pane").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_play_button").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_watchlist_button").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_toggle_watched_button").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_available_streams_button").assertIsDisplayed()

        // Clicking Available Streams reveals the manual streams pane and lets user pick manually
        composeRule.onNodeWithTag("detail_available_streams_button").performClick()
        composeRule.onNodeWithTag("tv_streams_pane").assertIsDisplayed()
        composeRule.onAllNodesWithTag("play_stream_button")[0].performClick()
        assertEquals("https://rd.example.com/4k_dv.mkv", manualUrl)

        // Clicking Hide Streams returns to the centered layout
        composeRule.onNodeWithTag("detail_available_streams_button").performClick()
        composeRule.onNodeWithTag("tv_centered_detail_layout").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_streams_pane").assertDoesNotExist()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
    fun tvMediaDetailScreen_seriesShowsBrightTopHeroZoneAndHorizontalLeftToRightEpisodeBlocks() {
        val episodes = listOf(
            StremioVideoEpisode(id = "tt13622982:1:1", title = "Dino Park", season = 1, episode = 1, released = "2022-09-08", overview = "Mater dreams of dinosaurs."),
            StremioVideoEpisode(id = "tt13622982:1:2", title = "Lights Out", season = 1, episode = 2, released = "2022-09-08", overview = "A spooky hotel stop."),
            StremioVideoEpisode(id = "tt13622982:1:3", title = "Salt Fever", season = 1, episode = 3, released = "2022-09-08", overview = "Racing across salt flats.")
        )
        val profile = DevicePlaybackProfile(
            id = "dev_4k_tv",
            deviceId = "dev_4k_tv",
            displayName = "Living Room TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 250.0,
            hardwareSummary = DeviceHardwareCapabilities(maxDisplayWidth = 3840, maxDisplayHeight = 2160),
            config = AutoPlayConfig(autoPlayEnabled = true)
        )
        val detailModel = MediaDetailUiModel(
            meta = StremioMetaDetail(
                id = "tt13622982",
                type = "series",
                name = "Cars on the Road",
                releaseInfo = "2022",
                imdbRating = "6.7",
                genres = listOf("Animation", "Adventure", "Comedy"),
                description = "Lightning McQueen and his best friend Mater head east from Radiator Springs on a cross-country road trip.",
                cast = listOf("Owen Wilson", "Larry the Cable Guy"),
                videos = episodes
            ),
            streams = emptyList(),
            subtitles = emptyList(),
            isLoadingStreams = false,
            selectedEpisodeId = "tt13622982:1:1"
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    MediaDetailScreen(
                        detailState = UiState.Success(detailModel),
                        inWatchlist = false,
                        historyEntry = null,
                        onBack = {},
                        onToggleWatchlist = { _, _, _, _, _ -> },
                        onToggleWatched = { _, _, _, _, _, _, _, _, _, _ -> },
                        onSelectEpisode = {},
                        onPlayStream = {},
                        onGoToAddons = {},
                        deviceProfile = profile
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tv_centered_detail_layout").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_streams_pane").assertDoesNotExist()
        composeRule.onNodeWithTag("tv_horizontal_episodes_row").assertIsDisplayed()

        // Title block sits cleanly lower on screen (NOT clipped at top edge!), preserving open hero art above
        val titleBounds = composeRule.onNodeWithTag("tv_centered_title_block").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected title block top (${titleBounds.top}) >= 40dp so hero artwork shines unobstructed up top",
            titleBounds.top >= 40.dp
        )

        // Episodes flow horizontally left-to-right across the bottom of the TV screen
        val ep1Bounds = composeRule.onNodeWithTag("episode_card_tt13622982:1:1").getUnclippedBoundsInRoot()
        val ep2Bounds = composeRule.onNodeWithTag("episode_card_tt13622982:1:2").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Episode 2 (${ep2Bounds.left}) to sit to the right of Episode 1 (${ep1Bounds.right})",
            ep2Bounds.left >= ep1Bounds.right
        )
        assertEquals(
            "Expected Episode 1 and Episode 2 to align horizontally in the same row",
            ep1Bounds.top.value,
            ep2Bounds.top.value,
            2f
        )
        assertTrue(
            "Expected horizontal episode blocks (${ep1Bounds.bottom}) to fit cleanly within 540dp TV viewport",
            ep1Bounds.bottom <= 540.dp
        )
    }

    @Test
    fun vodNoticeClipDetector_catchesInfringingClipsAndProtectsRealMoviesAndShortEpisodes() {
        // 1. Pre-playback metadata/URL detection skips explicit infringing notice links while keeping normal releases
        val noticeStream = ResolvedStream(
            addonName = "Torrentio",
            displayName = "Torrentio RD+ 4K",
            detailText = "Infringing file removed due to copyright",
            playableUrl = "https://torrentio.strem.fun/videos/infringing_file.mp4",
            magnetUri = null,
            externalUrl = null
        )
        val realStream = ResolvedStream(
            addonName = "Torrentio",
            displayName = "Torrentio RD+ 4K HDR10",
            detailText = "Dune.Part.Two.2024.2160p.HDR10.ENG.mkv\n🇬🇧 💾 16.0 GB ⚙️ RD+",
            playableUrl = "https://cdn.real-debrid.com/d/ABC123/Dune.Part.Two.2024.mkv",
            magnetUri = null,
            externalUrl = null,
            videoSizeBytes = (16.0 * 1_073_741_824.0).toLong()
        )
        val eval = com.example.ui.playback.SmartStreamEvaluator.evaluate(
            streams = listOf(noticeStream, realStream),
            config = AutoPlayConfig(autoPlayEnabled = true, maxMovieSizeGb = 25.0),
            hardware = DeviceHardwareCapabilities(maxDisplayWidth = 3840, maxDisplayHeight = 2160),
            isEpisode = false
        )
        assertEquals(realStream.playableUrl, eval.bestCandidate?.stream?.playableUrl)
        assertEquals(
            com.example.ui.playback.StreamSkipCategory.NOTICE_OR_TAKEDOWN,
            eval.decisionFor(noticeStream)?.skipCategory
        )

        // 2. Runtime redirected URL & Content-Disposition notice checks
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromNetworkResponse(
                resolvedUri = "https://torrentio.strem.fun/videos/infringing_file.mp4",
                responseHeaders = emptyMap<String, List<String>>()
            )
        )
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromNetworkResponse(
                resolvedUri = "https://cdn.example.com/stream/123",
                responseHeaders = mapOf("Content-Disposition" to listOf("inline; filename=\"red_screen.mp4\""))
            )
        )
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromNetworkResponse(
                resolvedUri = "https://cdn.real-debrid.com/d/XYZ/Inception.2010.2160p.mkv",
                responseHeaders = mapOf("Content-Length" to listOf("18500000000"))
            )
        )

        // 3. Duration & size mismatch checks catch short notice videos
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromDurationAndSize(
                mediaType = "movie",
                durationMs = 15_000L,
                expectedSizeBytes = 14_000_000_000L,
                actualContentBytes = 1_200_000L
            )
        )
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromDurationAndSize(
                mediaType = "series",
                durationMs = 65_000L,
                expectedSizeBytes = 2_500_000_000L,
                actualContentBytes = 3_500_000L
            )
        )

        // 4. Zero false positives on real movies, 5-minute kids episodes, 3-minute shorts, or Live TV
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromDurationAndSize(
                mediaType = "series",
                durationMs = 5 * 60 * 1_000L,
                expectedSizeBytes = 250_000_000L,
                actualContentBytes = 250_000_000L
            )
        )
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromDurationAndSize(
                mediaType = "movie",
                durationMs = 115 * 60 * 1_000L,
                expectedSizeBytes = 15_000_000_000L,
                actualContentBytes = 15_000_000_000L
            )
        )
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromDurationAndSize(
                mediaType = "tv",
                durationMs = 12_000L,
                expectedSizeBytes = null,
                actualContentBytes = null
            )
        )
    }

    @Test
    fun vodNoticeClipDetector_catchesCometElfHostedSlateV15BySizeFpsAudioAndMetadata() {
        // 1. Raw media content length captures small (< 5 MB) error-slate MP4 files while ignoring subtitle/text responses
        assertEquals(
            420_000L,
            com.example.ui.playback.VodNoticeClipDetector.parseRawVideoContentLength(
                mapOf(
                    "Content-Type" to listOf("video/mp4"),
                    "Content-Length" to listOf("420000")
                )
            )
        )
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.parseRawVideoContentLength(
                mapOf(
                    "Content-Type" to listOf("text/vtt"),
                    "Content-Length" to listOf("12000")
                )
            )
        )

        // 2. Comet / ElfHosted opaque playback URL serving a 60-second static MP4 slate (~420 KB, 1 FPS, no audio)
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                mediaType = "movie",
                durationMs = 60_000L,
                expectedSizeBytes = 8_500_000_000L,
                actualContentBytes = 420_000L,
                hasVideoTrack = true,
                audioTrackCount = 0,
                videoFrameRate = 1.0f
            )
        )

        // 3. Even if expected size was missing AND slate is 2 minutes long, tiny static MP4 (< 5 MB) is caught
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                mediaType = "series",
                durationMs = 120_000L,
                expectedSizeBytes = null,
                actualContentBytes = 680_000L,
                hasVideoTrack = true,
                audioTrackCount = 1,
                videoFrameRate = 24.0f
            )
        )

        // 4. Static FFmpeg low-FPS slate (<= 5 FPS on short clip) caught even when Content-Length is chunked/unknown
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                mediaType = "movie",
                durationMs = 95_000L,
                expectedSizeBytes = null,
                actualContentBytes = null,
                hasVideoTrack = true,
                audioTrackCount = 1,
                videoFrameRate = 1.0f
            )
        )

        // 5. Silent video slate (video track with 0 audio tracks on <= 3 min clip) caught even without Content-Length
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                mediaType = "movie",
                durationMs = 90_000L,
                expectedSizeBytes = null,
                actualContentBytes = null,
                hasVideoTrack = true,
                audioTrackCount = 0,
                videoFrameRate = 24.0f
            )
        )

        // 6. Container MediaMetadata carrying Comet slate / INFRINGING_FILE markers is caught immediately
        assertNotNull(
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                mediaType = "movie",
                durationMs = 180_000L,
                expectedSizeBytes = null,
                actualContentBytes = null,
                containerMetadataText = "Couldn't start this stream - Ref: INFRINGING_FILE slate v1.5.0"
            )
        )

        // 7. Real 5-minute animated episode (24 FPS, audio present, 85 MB) is NEVER falsely flagged
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                mediaType = "series",
                durationMs = 5 * 60_000L,
                expectedSizeBytes = 85_000_000L,
                actualContentBytes = 85_000_000L,
                hasVideoTrack = true,
                audioTrackCount = 1,
                videoFrameRate = 23.976f,
                videoBitrateBps = 2_200_000L
            )
        )

        // 8. Regression: HttpURLConnection / Media3 DefaultHttpDataSource responseHeaders always include
        //    a null key for the HTTP status line ("HTTP/1.1 206 Partial Content") — MUST NEVER throw NPE!
        val httpUrlConnHeaders: Map<String?, List<String?>?> = hashMapOf(
            null to listOf("HTTP/1.1 206 Partial Content"),
            "Content-Type" to listOf("video/x-matroska"),
            "Content-Range" to listOf("bytes 0-65535/15000000000"),
            "X-Cache" to listOf("HIT")
        )
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromNetworkResponse(
                resolvedUri = "https://cdn.real-debrid.com/d/ABC/Dune.Part.Two.2024.mkv",
                responseHeaders = httpUrlConnHeaders
            )
        )
        assertEquals(
            15_000_000_000L,
            com.example.ui.playback.VodNoticeClipDetector.parseRawVideoContentLength(
                headers = httpUrlConnHeaders,
                requestUri = "https://cdn.real-debrid.com/d/ABC/Dune.Part.Two.2024.mkv"
            )
        )

        // 9. HLS .ts segments & full-length movies with partial chunk lengths are never falsely flagged as tiny slates
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.parseRawVideoContentLength(
                headers = mapOf("Content-Type" to listOf("video/mp2t"), "Content-Length" to listOf("1800000")),
                requestUri = "https://cdn.example.com/hls/seg_001.ts"
            )
        )
        assertEquals(
            null,
            com.example.ui.playback.VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                mediaType = "movie",
                durationMs = 110 * 60_000L,
                expectedSizeBytes = 12_000_000_000L,
                actualContentBytes = 1_500_000L
            )
        )
    }
}
