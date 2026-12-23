package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AutoPlayConfig
import com.example.data.model.AutoPlayPlaybackCandidate
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.PlaybackRequest
import com.example.data.model.ResolvedStream
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioSubtitleItem
import com.example.data.model.StremioVideoEpisode
import com.example.data.remote.EpisodeTracker
import com.example.diagnostics.CrashDiagnosticsStore
import com.example.ui.components.LocalIsTv
import com.example.ui.screens.MediaDetailScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.VodPlayerHudOverlay
import com.example.ui.screens.VodTechnicalBadges
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.MediaDetailUiModel
import com.example.ui.viewmodel.NextEpisodeResolution
import com.example.ui.viewmodel.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
class VodPlaybackCrashRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun vodHudOverlay_doesNotCrashAtZeroOrTinyWidthsWithFocusedScrubber() {
        val request = PlaybackRequest(
            mediaId = "tt1234567",
            mediaType = "movie",
            title = "Dune: Part Two",
            streamUrl = "https://example.com/dune.mkv",
            isLive = false
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val playFocus = remember { FocusRequester() }
                    val seekFocus = remember { FocusRequester() }
                    Box(modifier = Modifier.size(width = 0.dp, height = 0.dp)) {
                        VodPlayerHudOverlay(
                            request = request,
                            isPlaying = true,
                            currentPositionMs = 0L,
                            bufferedPositionMs = 0L,
                            durationMs = 0L,
                            isScrubbing = false,
                            scrubPositionMs = 0f,
                            isSeekbarFocused = true,
                            technicalBadges = VodTechnicalBadges(resolutionBadge = "4K"),
                            nextEpisode = null,
                            isResolvingNext = false,
                            playPauseFocusRequester = playFocus,
                            seekbarFocusRequester = seekFocus,
                            onBack = {},
                            onStartOver = {},
                            onTogglePlayPause = {},
                            onPlayNext = {},
                            onOpenSettings = {},
                            onToggleInfo = {},
                            onScrubChange = {},
                            onScrubFinish = {},
                            onSeekbarFocusChanged = {},
                            onInteraction = {}
                        )
                    }
                    Box(modifier = Modifier.size(width = 2.dp, height = 40.dp)) {
                        VodPlayerHudOverlay(
                            request = request,
                            isPlaying = false,
                            currentPositionMs = 15_000L,
                            bufferedPositionMs = 30_000L,
                            durationMs = 120_000L,
                            isScrubbing = false,
                            scrubPositionMs = 0f,
                            isSeekbarFocused = true,
                            technicalBadges = VodTechnicalBadges(),
                            nextEpisode = null,
                            isResolvingNext = false,
                            playPauseFocusRequester = playFocus,
                            seekbarFocusRequester = seekFocus,
                            onBack = {},
                            onStartOver = {},
                            onTogglePlayPause = {},
                            onPlayNext = {},
                            onOpenSettings = {},
                            onToggleInfo = {},
                            onScrubChange = {},
                            onScrubFinish = {},
                            onSeekbarFocusChanged = {},
                            onInteraction = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun episodeTracker_deduplicatesDuplicateEpisodeIds() {
        val raw = listOf(
            StremioVideoEpisode(id = "tt999:1:1", title = "Pilot", season = 1, episode = 1),
            StremioVideoEpisode(id = "tt999:1:1", title = "Pilot (dup)", season = 1, episode = 1),
            StremioVideoEpisode(id = "tt999:1:2", title = "Second", season = 1, episode = 2)
        )
        val filtered = EpisodeTracker.filterPlayableEpisodes(raw)
        assertEquals(2, filtered.size)
        assertEquals(listOf("tt999:1:1", "tt999:1:2"), filtered.map { it.id })
    }

    @Test
    fun mediaDetailTvLayout_rendersMovieAndSeriesAndLaunchesVodStream() {
        var launchedRequest: PlaybackRequest? = null
        val movieMeta = StremioMetaDetail(
            id = "tt5555555",
            type = "movie",
            name = "Interstellar",
            releaseInfo = "2014",
            runtime = "169 min"
        )
        val stream = ResolvedStream(
            addonName = "Torrentio",
            displayName = "Torrentio RD+ 4K",
            detailText = "Interstellar.2014.2160p.WEB-DL.ENG.mkv",
            playableUrl = "https://cdn.example.com/interstellar.mkv",
            magnetUri = null,
            externalUrl = null
        )
        val deviceProfile = DevicePlaybackProfile(
            id = "tv-test-1",
            deviceId = "tv-test-1",
            displayName = "Google TV",
            deviceType = DeviceFormFactor.TV.key,
            measuredSpeedMbps = 100.0,
            hardwareSummary = DeviceHardwareCapabilities(
                maxDisplayWidth = 3840,
                maxDisplayHeight = 2160
            ),
            config = AutoPlayConfig(autoPlayEnabled = true)
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    MediaDetailScreen(
                        detailState = UiState.Success(
                            MediaDetailUiModel(
                                meta = movieMeta,
                                streams = listOf(stream),
                                subtitles = emptyList(),
                                isLoadingStreams = false,
                                selectedEpisodeId = ""
                            )
                        ),
                        inWatchlist = false,
                        historyEntry = null,
                        onBack = {},
                        onToggleWatchlist = { _, _, _, _, _ -> },
                        onToggleWatched = { _, _, _, _, _, _, _, _, _, _ -> },
                        onSelectEpisode = {},
                        onPlayStream = { launchedRequest = it },
                        onGoToAddons = {},
                        deviceProfile = deviceProfile
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_play_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertNotNull(launchedRequest)
        assertEquals("tt5555555", launchedRequest?.mediaId)
        assertEquals("https://cdn.example.com/interstellar.mkv", launchedRequest?.streamUrl)
    }

    @Test
    fun playerScreen_composesVodMovieWithBlankSubtitleAndFallbacksWithoutCrashing() {
        val request = PlaybackRequest(
            mediaId = "tt7777777",
            mediaType = "movie",
            title = "Blade Runner 2049",
            streamUrl = "https://cdn.example.com/br2049.mkv",
            isLive = false,
            subtitleTracks = listOf(
                StremioSubtitleItem(id = "sub1", url = "", lang = "eng"),
                StremioSubtitleItem(id = "sub2", url = "   ", lang = "spa"),
                StremioSubtitleItem(id = "sub3", url = "https://cdn.example.com/en.srt", lang = "eng")
            ),
            fallbackCandidates = listOf(
                AutoPlayPlaybackCandidate(
                    streamUrl = "https://cdn.example.com/br2049.mkv",
                    addonName = "Torrentio",
                    displayName = "4K HDR 18 GB",
                    detailText = "HEVC 5.1",
                    selectionSummary = "Selected: 4K HDR",
                    requestHeaders = mapOf("User-Agent" to "StreamSync-Test")
                ),
                AutoPlayPlaybackCandidate(
                    streamUrl = "https://cdn.example.com/br2049-backup.mkv",
                    addonName = "Torrentio",
                    displayName = "1080p 8 GB",
                    detailText = "H264 5.1",
                    selectionSummary = "Backup 1080p"
                )
            ),
            selectionExplanation = "Selected: 4K HDR",
            autoFallbackEnabled = true,
            requestHeaders = mapOf("User-Agent" to "StreamSync-Test")
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    PlayerScreen(
                        request = request,
                        autoPlayNextEnabled = true,
                        onToggleAutoPlayNext = {},
                        resolveNextEpisode = { NextEpisodeResolution.None },
                        onPlayNextEpisode = {},
                        onOpenNextEpisodeDetails = {},
                        onSaveProgress = { _, _ -> },
                        onBack = {},
                        autoPlayConfig = AutoPlayConfig(autoPlayEnabled = true, autoFallbackEnabled = true)
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_screen").assertIsDisplayed()
    }

    @Test
    fun crashDiagnosticsStore_recordsReadsAndClearsCrashReports() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        CrashDiagnosticsStore.clear(context)
        assertNull(CrashDiagnosticsStore.readLastCrash(context))

        val root = IllegalArgumentException("Cannot coerce value to an empty range")
        val outer = RuntimeException("VOD playback failed", root)
        CrashDiagnosticsStore.recordCrash(context, "main", outer)

        val report = CrashDiagnosticsStore.readLastCrash(context)
        assertNotNull(report)
        assertEquals("main", report!!.threadName)
        assertTrue(report.exceptionSummary.contains("RuntimeException"))
        assertTrue(report.exceptionSummary.contains("IllegalArgumentException"))
        assertTrue(report.stackTracePreview.contains("VodPlaybackCrashRegressionTest"))

        CrashDiagnosticsStore.clear(context)
        assertNull(CrashDiagnosticsStore.readLastCrash(context))
    }

    @Test
    fun artworkFallbackChain_preservesPriorityOrderTrimsAndDeduplicates() {
        val chain = com.example.ui.components.buildArtworkFallbackChain(
            "  https://episodes.metahub.space/tt1234567/1/5/w780.jpg  ",
            "",
            "   ",
            "https://images.metahub.space/background/medium/tt1234567/img",
            "https://images.metahub.space/poster/medium/tt1234567/img",
            "https://images.metahub.space/poster/medium/tt1234567/img",
            null
        )
        assertEquals(
            listOf(
                "https://episodes.metahub.space/tt1234567/1/5/w780.jpg",
                "https://images.metahub.space/background/medium/tt1234567/img",
                "https://images.metahub.space/poster/medium/tt1234567/img"
            ),
            chain
        )
    }
}
