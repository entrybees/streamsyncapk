package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.data.model.IptvChannel
import com.example.ui.components.LocalIsTv
import com.example.ui.screens.LiveTvPlayerHudOverlay
import com.example.ui.screens.LiveTvZapBanner
import com.example.ui.screens.VodTechnicalBadges
import com.example.ui.screens.deriveLiveChannelBadges
import com.example.ui.screens.formatLiveProgramRemaining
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
class LiveTvPlayerHudOverlayTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleChannel(
        key: String,
        name: String,
        groupTitle: String,
        channelNumber: Int = 0,
        nowPlayingTitle: String = "",
        nowStartMs: Long = 0L,
        nowEndMs: Long = 0L,
        nextPlayingTitle: String = ""
    ) = IptvChannel(
        channelKey = key,
        sourceId = "src1",
        sourceName = "Test IPTV",
        name = name,
        groupTitle = groupTitle,
        streamUrl = "https://example.com/live/$key.m3u8",
        logoUrl = "",
        channelNumber = channelNumber,
        nowPlayingTitle = nowPlayingTitle,
        nowStartMs = nowStartMs,
        nowEndMs = nowEndMs,
        nextPlayingTitle = nextPlayingTitle
    )

    @Test
    fun helpers_deriveBadgesAndFormatRemainingTime() {
        val channel4k = sampleChannel(
            key = "ch1",
            name = "Sports Network 4K 60FPS",
            groupTitle = "Sports"
        )
        assertEquals(listOf("4K", "60FPS"), deriveLiveChannelBadges(channel4k))

        val media3Badges = VodTechnicalBadges(
            resolutionBadge = "HD",
            audioBadge = "5.1"
        )
        assertEquals(listOf("HD", "5.1"), deriveLiveChannelBadges(channel4k, media3Badges))

        val now = 1_700_000_000_000L
        assertEquals("- 25m", formatLiveProgramRemaining(now, now + 25 * 60_000L))
        assertEquals("- 1h 15m", formatLiveProgramRemaining(now, now + 75 * 60_000L))
        assertEquals("LIVE", formatLiveProgramRemaining(now, now - 1_000L))
    }

    @Test
    fun liveTvHudOverlay_tvMode_displaysMetadataAndInvokesAllActions() {
        val nowMs = 1_700_000_000_000L
        val channel = sampleChannel(
            key = "espn_hd",
            name = "ESPN HD",
            groupTitle = "Sports",
            channelNumber = 42,
            nowPlayingTitle = "SportsCenter Live",
            nowStartMs = nowMs - 20 * 60_000L,
            nowEndMs = nowMs + 40 * 60_000L,
            nextPlayingTitle = "NBA Countdown"
        )

        var playPauseClicks = 0
        var prevClicks = 0
        var nextClicks = 0
        var guideClicks = 0
        var lastChClicks = 0
        var multiViewClicks = 0
        var favClicks = 0
        var tracksClicks = 0
        var aspectClicks = 0

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    LiveTvPlayerHudOverlay(
                        channel = channel,
                        fallbackTitle = channel.name,
                        fallbackSubtitle = channel.groupTitle,
                        nowMs = nowMs,
                        isPlaying = true,
                        isFavorite = false,
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                        hasPreviousChannel = true,
                        canZapChannels = true,
                        showGuideAction = true,
                        showMultiViewAction = true,
                        showFavoriteAction = true,
                        showTracksAction = true,
                        playPauseFocusRequester = FocusRequester(),
                        onBack = {},
                        onTogglePlayPause = { playPauseClicks++ },
                        onPrevChannel = { prevClicks++ },
                        onNextChannel = { nextClicks++ },
                        onOpenGuide = { guideClicks++ },
                        onLastChannel = { lastChClicks++ },
                        onOpenMultiView = { multiViewClicks++ },
                        onToggleFavorite = { favClicks++ },
                        onOpenTracks = { tracksClicks++ },
                        onCycleAspectRatio = { aspectClicks++ }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("live_hud_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("live_hud_title").assertIsDisplayed()
        composeRule.onNodeWithText("ESPN HD").assertIsDisplayed()
        composeRule.onNodeWithText("SportsCenter Live").assertIsDisplayed()
        composeRule.onNodeWithText("LIVE").assertIsDisplayed()
        composeRule.onNodeWithText("CH 42").assertIsDisplayed()
        composeRule.onNodeWithText("HD").assertIsDisplayed()
        composeRule.onNodeWithTag("player_live_epg_bar").assertIsDisplayed()
        composeRule.onNodeWithText("- 40m").assertIsDisplayed()
        composeRule.onNodeWithText("Next: NBA Countdown").assertIsDisplayed()

        composeRule.onNodeWithTag("player_play_pause_button").performClick()
        composeRule.onNodeWithTag("player_channel_down_button").performClick()
        composeRule.onNodeWithTag("player_channel_up_button").performClick()
        composeRule.onNodeWithTag("player_live_guide_button").performClick()
        composeRule.onNodeWithTag("player_last_channel_button").performClick()
        composeRule.onNodeWithTag("player_live_multiview_button").performClick()
        composeRule.onNodeWithTag("player_live_fav_button").performClick()
        composeRule.onNodeWithTag("player_tracks_button").performClick()
        composeRule.onNodeWithTag("player_aspect_ratio_button").performClick()

        assertEquals(1, playPauseClicks)
        assertEquals(1, prevClicks)
        assertEquals(1, nextClicks)
        assertEquals(1, guideClicks)
        assertEquals(1, lastChClicks)
        assertEquals(1, multiViewClicks)
        assertEquals(1, favClicks)
        assertEquals(1, tracksClicks)
        assertEquals(1, aspectClicks)
    }

    @Test
    fun liveTvHudOverlay_mobileMode_showsBackButtonAndPausedBadge() {
        val nowMs = 1_700_000_000_000L
        val channel = sampleChannel(
            key = "hbo_1",
            name = "HBO East",
            groupTitle = "Movies",
            channelNumber = 101,
            nowPlayingTitle = "Late Night Movie",
            nowStartMs = nowMs - 10 * 60_000L,
            nowEndMs = nowMs + 50 * 60_000L
        )
        var backPressed = false

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides false) {
                    LiveTvPlayerHudOverlay(
                        channel = channel,
                        fallbackTitle = channel.name,
                        fallbackSubtitle = channel.groupTitle,
                        nowMs = nowMs,
                        isPlaying = false,
                        isFavorite = true,
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                        hasPreviousChannel = false,
                        canZapChannels = false,
                        showGuideAction = true,
                        showMultiViewAction = false,
                        showFavoriteAction = true,
                        playPauseFocusRequester = FocusRequester(),
                        onBack = { backPressed = true },
                        onTogglePlayPause = {},
                        onPrevChannel = null,
                        onNextChannel = null,
                        onOpenGuide = {},
                        onLastChannel = null,
                        onOpenMultiView = null,
                        onToggleFavorite = {},
                        onCycleAspectRatio = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("PAUSED").assertIsDisplayed()
        composeRule.onNodeWithTag("player_back_button").assertIsDisplayed().performClick()
        assertTrue(backPressed)
    }

    @Test
    fun liveTvZapBanner_rendersChannelBadgeAndProgram() {
        val nowMs = 1_700_000_000_000L
        val channel = sampleChannel(
            key = "nbc",
            name = "NBC 4K",
            groupTitle = "Broadcast",
            channelNumber = 4,
            nowPlayingTitle = "Evening News",
            nowStartMs = nowMs - 15 * 60_000L,
            nowEndMs = nowMs + 15 * 60_000L,
            nextPlayingTitle = "Prime Time"
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    LiveTvZapBanner(channel = channel, nowMs = nowMs)
                }
            }
        }

        composeRule.onNodeWithTag("player_live_zap_banner").assertIsDisplayed()
        composeRule.onNodeWithText("CH 4").assertIsDisplayed()
        composeRule.onNodeWithText("NBC 4K").assertIsDisplayed()
        composeRule.onNodeWithText("Evening News").assertIsDisplayed()
        composeRule.onNodeWithText("Next: Prime Time").assertIsDisplayed()
    }
}
