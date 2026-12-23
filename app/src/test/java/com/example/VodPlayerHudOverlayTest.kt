package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioVideoEpisode
import com.example.ui.components.LocalIsTv
import com.example.ui.screens.VodNerdStats
import com.example.ui.screens.VodPlayerHudOverlay
import com.example.ui.screens.VodPlayerInfoPanel
import com.example.ui.screens.VodTechnicalBadges
import com.example.ui.screens.deriveVodTechnicalBadges
import com.example.ui.screens.formatAudioStatsLine
import com.example.ui.screens.formatBitrate
import com.example.ui.screens.formatBufferAhead
import com.example.ui.screens.formatDecoderLabel
import com.example.ui.screens.formatDroppedFramesLine
import com.example.ui.screens.formatFileSizeBytes
import com.example.ui.screens.formatNetworkSpeedMbps
import com.example.ui.screens.formatResolutionAndFps
import com.example.ui.screens.formatVodRemainingTime
import com.example.ui.screens.formatVodSubtitleLine
import com.example.ui.screens.parseContentLengthFromHeaders
import com.example.ui.screens.parseFileSizeBytesFromText
import com.example.ui.screens.resolveEffectiveVideoBitrate
import com.example.ui.theme.StreamSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
class VodPlayerHudOverlayTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun seriesHud_displaysMetadataBadgesScrubberAndAllHuluStyleActions() {
        val request = PlaybackRequest(
            mediaId = "tt1001",
            mediaType = "series",
            title = "The Voice",
            subtitle = "Live Top 6",
            streamUrl = "https://example.com/ep16.mkv",
            episodeId = "tt1001:30:16",
            seasonNumber = 30,
            episodeNumber = 16
        )
        val nextEp = StremioVideoEpisode(
            id = "tt1001:30:17",
            title = "Live Finale",
            season = 30,
            episode = 17
        )
        val badges = VodTechnicalBadges(
            resolutionBadge = "4K",
            hdrBadge = "DV",
            audioBadge = "5.1"
        )

        var startedOver = false
        var toggledPlay = false
        var playedNext = false
        var openedSettings = false
        var toggledInfo = false
        lateinit var seekbarRequester: FocusRequester

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val playPauseRequester = remember { FocusRequester() }
                    seekbarRequester = remember { FocusRequester() }
                    var seekbarFocused by remember { mutableStateOf(false) }

                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        VodPlayerHudOverlay(
                            request = request,
                            isPlaying = true,
                            currentPositionMs = 936_000L, // 15:36
                            bufferedPositionMs = 1_200_000L,
                            durationMs = 2_520_000L, // 42:00 -> -26:24 remaining
                            isScrubbing = false,
                            scrubPositionMs = 0f,
                            isSeekbarFocused = seekbarFocused,
                            technicalBadges = badges,
                            nextEpisode = nextEp,
                            isResolvingNext = false,
                            playPauseFocusRequester = playPauseRequester,
                            seekbarFocusRequester = seekbarRequester,
                            onBack = {},
                            onStartOver = { startedOver = true },
                            onTogglePlayPause = { toggledPlay = true },
                            onPlayNext = { playedNext = true },
                            onOpenSettings = { openedSettings = true },
                            onToggleInfo = { toggledInfo = true },
                            onScrubChange = {},
                            onScrubFinish = {},
                            onSeekbarFocusChanged = { seekbarFocused = it },
                            onInteraction = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("The Voice").assertIsDisplayed()
        composeRule.onNodeWithText("S30 E16 - Live Top 6").assertIsDisplayed()
        composeRule.onNodeWithText("4K").assertIsDisplayed()
        composeRule.onNodeWithText("DV").assertIsDisplayed()
        composeRule.onNodeWithText("5.1").assertIsDisplayed()
        composeRule.onNodeWithText("15:36").assertIsDisplayed()
        composeRule.onNodeWithText("- 26:24").assertIsDisplayed()

        // Verify all 5 circular action buttons and callbacks
        composeRule.onNodeWithTag("player_start_over_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_skip_next_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_settings_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_info_button").assertIsDisplayed().performClick()

        assertTrue(startedOver)
        assertTrue(toggledPlay)
        assertTrue(playedNext)
        assertTrue(openedSettings)
        assertTrue(toggledInfo)

        // Focus moves cleanly onto the timeline scrubber bar
        composeRule.runOnIdle { seekbarRequester.requestFocus() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_seekbar").assertIsDisplayed().assertIsFocused()
    }

    @Test
    fun movieHud_omitsPlayNextAndInfoPanelDisplaysDetails() {
        val movieRequest = PlaybackRequest(
            mediaId = "tt1392170",
            mediaType = "movie",
            title = "The Hunger Games",
            subtitle = "PG-13",
            streamUrl = "https://example.com/hg.mkv",
            selectionExplanation = "Auto-selected 1080p HDR 5.1"
        )
        var infoClosed = false

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val playPauseRequester = remember { FocusRequester() }
                    val seekbarRequester = remember { FocusRequester() }
                    val closeRequester = remember { FocusRequester() }

                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        VodPlayerHudOverlay(
                            request = movieRequest,
                            isPlaying = true,
                            currentPositionMs = 34_000L,
                            bufferedPositionMs = 120_000L,
                            durationMs = 8_551_000L,
                            isScrubbing = false,
                            scrubPositionMs = 0f,
                            isSeekbarFocused = false,
                            technicalBadges = VodTechnicalBadges("HD", null, "5.1"),
                            nextEpisode = null,
                            isResolvingNext = false,
                            playPauseFocusRequester = playPauseRequester,
                            seekbarFocusRequester = seekbarRequester,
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

                        VodPlayerInfoPanel(
                            visible = true,
                            request = movieRequest,
                            technicalBadges = VodTechnicalBadges("HD", null, "5.1", "HEVC", "EAC3 5.1"),
                            currentPositionMs = 34_000L,
                            durationMs = 8_551_000L,
                            activeSourceLabel = "Torrentio • 1080p BluRay",
                            nextEpisode = null,
                            closeFocusRequester = closeRequester,
                            onPlayNext = {},
                            onClose = { infoClosed = true }
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_start_over_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_skip_next_button").assertDoesNotExist()
        composeRule.onNodeWithTag("player_info_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("player_info_close_button").performClick()
        assertTrue(infoClosed)
    }

    @Test
    fun badgeAndTimestampFormattingHelpers_produceCleanHuluStyleLabels() {
        val badges = deriveVodTechnicalBadges(
            videoHeightPx = 2160,
            videoMimeType = "video/hevc",
            videoCodecs = "hvc1.2.4",
            isHdr = true,
            isDolbyVision = false,
            audioChannelCount = 6,
            audioCodecLabel = "Dolby Digital Plus",
            fallbackText = ""
        )
        assertEquals(listOf("4K", "HDR", "5.1"), badges.asBadgeList())
        assertEquals("HEVC", badges.videoCodecLabel)
        assertEquals("- 02:21:57", formatVodRemainingTime(34_000L, 8_551_000L))
        assertEquals(
            "S2 E5 - The Watchers",
            formatVodSubtitleLine(
                PlaybackRequest(
                    mediaId = "tt1",
                    mediaType = "series",
                    title = "Show",
                    subtitle = "The Watchers",
                    streamUrl = "https://example.com/a.mkv",
                    seasonNumber = 2,
                    episodeNumber = 5
                )
            )
        )
    }

    @Test
    fun nerdStatsHelpers_parseHeadersAndFormatBitrateResolutionBufferCorrectly() {
        assertEquals(
            14_829_348_123L,
            parseContentLengthFromHeaders(
                mapOf(
                    "Content-Range" to listOf("bytes 0-1048575/14829348123"),
                    "Content-Length" to listOf("1048576")
                )
            )
        )
        assertEquals(null, parseContentLengthFromHeaders(mapOf("Content-Length" to listOf("12000"))))
        assertEquals(18_400_000_000L, parseFileSizeBytesFromText("4K REMUX 18.4 GB HDR10"))

        val (exactBps, exactEst) = resolveEffectiveVideoBitrate(
            formatBitrateBps = 22_500_000L,
            totalContentBytes = 10_000_000_000L,
            durationMs = 7_200_000L,
            audioBitrateBps = 768_000L
        )
        assertEquals(22_500_000L, exactBps)
        assertEquals(false, exactEst)

        // Progressive MKV without track bitrate tag falls back to exact file-size average bitrate
        val (avgBps, avgEst) = resolveEffectiveVideoBitrate(
            formatBitrateBps = 0L,
            totalContentBytes = 9_000_000_000L,
            durationMs = 3_600_000L, // 1 hour -> 20 Mbps total - 1 Mbps audio = 19 Mbps
            audioBitrateBps = 1_000_000L
        )
        assertEquals(19_000_000L, avgBps)
        assertEquals(true, avgEst)

        assertEquals("22.50 Mbps", formatBitrate(22_500_000L, estimated = false))
        assertEquals("~19.00 Mbps avg", formatBitrate(19_000_000L, estimated = true))
        assertEquals("768 kbps", formatBitrate(768_000L))
        assertEquals("3840 × 2160 @ 23.98 fps", formatResolutionAndFps(3840, 2160, 23.976f))
        assertEquals("1920 × 1080 @ 24 fps", formatResolutionAndFps(1920, 1080, 24.0f))
        assertEquals("+28.4 s", formatBufferAhead(28_400L))
        assertEquals("+1m 15s", formatBufferAhead(75_000L))
        assertEquals("142 Mbps", formatNetworkSpeedMbps(142.3))
        assertEquals("48.5 Mbps", formatNetworkSpeedMbps(48.5))
        assertEquals("16.00 GB", formatFileSizeBytes(16L * 1024L * 1024L * 1024L))
        assertEquals("HW • c2.qti.hevc", formatDecoderLabel("c2.qti.hevc.decoder"))
        assertEquals("SW • c2.android.hevc", formatDecoderLabel("c2.android.hevc.decoder"))
        assertEquals("0 / 1200 (0.0%)", formatDroppedFramesLine(0, 1200))
        assertEquals(
            "EAC3 • 5.1 • 48 kHz • 768 kbps",
            formatAudioStatsLine(
                VodNerdStats(
                    audioCodecDetail = "EAC3",
                    audioChannelCount = 6,
                    audioSampleRateHz = 48_000,
                    audioBitrateBps = 768_000L
                )
            )
        )
    }

    @Test
    fun infoPanel_displaysStatsForNerdsTelemetryFields() {
        val movieRequest = PlaybackRequest(
            mediaId = "tt2002",
            mediaType = "movie",
            title = "Dune: Part Two",
            subtitle = "2024",
            streamUrl = "https://example.com/dune2.mkv"
        )
        val nerdStats = VodNerdStats(
            videoBitrateBps = 24_800_000L,
            videoBitrateIsEstimated = false,
            audioBitrateBps = 768_000L,
            resolutionWidth = 3840,
            resolutionHeight = 2160,
            frameRateFps = 23.976f,
            videoCodecDetail = "HEVC (H.265) • Dolby Vision",
            videoDecoderName = "c2.qti.hevc.decoder",
            audioCodecDetail = "Dolby Digital+",
            audioSampleRateHz = 48_000,
            audioChannelCount = 6,
            bufferAheadMs = 24_500L,
            droppedFrames = 0,
            renderedFrames = 4_800,
            networkSpeedMbps = 185.0,
            fileSizeBytes = 18L * 1024L * 1024L * 1024L,
            playbackSpeed = 1.0f
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val closeRequester = remember { FocusRequester() }
                    VodPlayerInfoPanel(
                        visible = true,
                        request = movieRequest,
                        technicalBadges = VodTechnicalBadges("4K", "DV", "5.1", "HEVC", "EAC3"),
                        currentPositionMs = 120_000L,
                        durationMs = 9_960_000L,
                        activeSourceLabel = "Torrentio • 4K DV REMUX",
                        nextEpisode = null,
                        closeFocusRequester = closeRequester,
                        onPlayNext = {},
                        onClose = {},
                        nerdStats = nerdStats
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_nerd_stats_section").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_video_bitrate").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_resolution").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_video_codec").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_audio").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_buffer").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_dropped_frames").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_network_speed").assertIsDisplayed()
        composeRule.onNodeWithTag("nerd_stat_file_size").assertIsDisplayed()
        composeRule.onNodeWithText("24.80 Mbps").assertIsDisplayed()
        composeRule.onNodeWithText("3840 × 2160 @ 23.98 fps").assertIsDisplayed()
        composeRule.onNodeWithText("+24.5 s").assertIsDisplayed()
    }
}
