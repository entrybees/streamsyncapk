package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.data.model.CatalogRow
import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.model.IptvProgram
import com.example.data.model.NewEpisodeAlert
import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioMetaPreview
import com.example.data.model.StremioVideoEpisode
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchlistEntry
import com.example.data.remote.EpisodeTracker
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvCollapsibleSidebar
import com.example.ui.components.TvSidebarNavItem
import com.example.ui.components.formatRemainingDuration
import com.example.ui.components.resolveContinueWatchingBadgeInfo
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveTvPlayerHudOverlay
import com.example.ui.screens.resolveRecentLiveChannels
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.shouldAutoAddSeriesToLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
class HomeAndLivePolishTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleChannel(
        key: String,
        name: String,
        groupTitle: String,
        channelNumber: Int = 0,
        nowPlayingTitle: String = "",
        nowStartMs: Long = 0L,
        nowEndMs: Long = 0L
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
        programs = if (nowPlayingTitle.isNotBlank() && nowEndMs > nowStartMs) {
            listOf(IptvProgram(title = nowPlayingTitle, startTimeMs = nowStartMs, endTimeMs = nowEndMs))
        } else {
            emptyList()
        }
    )

    @Test
    fun continueWatchingBadgeInfo_formatsTimeRemainingAndUpNextAutoAdvance() {
        assertEquals("24m left", formatRemainingDuration(24 * 60_000L))
        assertEquals("1h 12m left", formatRemainingDuration(72 * 60_000L))
        assertEquals("1h left", formatRemainingDuration(60 * 60_000L))
        assertEquals("", formatRemainingDuration(0L))

        val inProgressMovie = WatchHistoryEntry(
            id = "h_movie",
            mediaId = "tt01",
            mediaType = "movie",
            title = "Dune: Part Two",
            positionMs = 60 * 60_000L,
            durationMs = 150 * 60_000L
        )
        val movieInfo = resolveContinueWatchingBadgeInfo(inProgressMovie)
        assertEquals("1h 30m left", movieInfo.pillText)
        assertFalse(movieInfo.isUpNext)

        val nextAlert = NewEpisodeAlert(
            mediaId = "tt02",
            seriesTitle = "Severance",
            posterUrl = "",
            backdropUrl = "",
            nextEpisode = StremioVideoEpisode(
                id = "tt02:2:4",
                title = "Woe's Hollow",
                season = 2,
                episode = 4
            ),
            newEpisodeCount = 1,
            releasedDateLabel = "Feb 7"
        )

        val midEpisode = WatchHistoryEntry(
            id = "h_series_mid",
            mediaId = "tt02",
            mediaType = "series",
            title = "Severance",
            episodeId = "tt02:2:3",
            seasonNumber = 2,
            episodeNumber = 3,
            positionMs = 20 * 60_000L,
            durationMs = 50 * 60_000L
        )
        val midInfo = resolveContinueWatchingBadgeInfo(midEpisode, nextAlert)
        assertFalse(midInfo.isUpNext)
        assertEquals("S2 E3 • 30m left", midInfo.pillText)
        assertEquals("tt02:2:3", midInfo.targetEpisodeId)

        val finishedEpisode = midEpisode.copy(
            positionMs = 46 * 60_000L,
            completed = true
        )
        val upNextInfo = resolveContinueWatchingBadgeInfo(finishedEpisode, nextAlert)
        assertTrue(upNextInfo.isUpNext)
        assertEquals("S2 E4 • Up Next", upNextInfo.pillText)
        assertEquals("tt02:2:4", upNextInfo.targetEpisodeId)
    }

    @Test
    fun tvHomeScreen_showsUpNextContinueWatchingAndHeroDots() {
        val nowMs = System.currentTimeMillis()
        val finishedSeries = WatchHistoryEntry(
            id = "cw_sev",
            mediaId = "tt_sev",
            mediaType = "series",
            title = "Severance",
            episodeId = "tt_sev:2:3",
            seasonNumber = 2,
            episodeNumber = 3,
            positionMs = 48 * 60_000L,
            durationMs = 50 * 60_000L,
            completed = true
        )
        val alert = NewEpisodeAlert(
            mediaId = "tt_sev",
            seriesTitle = "Severance",
            posterUrl = "",
            backdropUrl = "",
            nextEpisode = StremioVideoEpisode(
                id = "tt_sev:2:4",
                title = "Woe's Hollow",
                season = 2,
                episode = 4
            ),
            newEpisodeCount = 1,
            releasedDateLabel = "Today"
        )
        val espn = sampleChannel(
            key = "espn_live",
            name = "ESPN HD",
            groupTitle = "Sports",
            channelNumber = 24,
            nowPlayingTitle = "Lakers vs Celtics",
            nowStartMs = nowMs - 15 * 60_000L,
            nowEndMs = nowMs + 45 * 60_000L
        )
        val catalogs = listOf(
            CatalogRow(
                key = "popular",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(
                    StremioMetaPreview(id = "tt1", type = "movie", name = "Dune: Part Two", releaseInfo = "2024"),
                    StremioMetaPreview(id = "tt2", type = "movie", name = "Arrival", releaseInfo = "2016")
                )
            )
        )

        var openedEpisodeId = ""

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        HomeScreen(
                            activeProfile = UserProfile(id = "p1", name = "Alex"),
                            watchHistoryState = UiState.Success(listOf(finishedSeries)),
                            watchlistState = UiState.Success(emptyList()),
                            iptvFavoritesState = UiState.Success(emptyList()),
                            catalogsState = UiState.Success(catalogs),
                            newEpisodeAlerts = listOf(alert),
                            liveChannels = listOf(espn),
                            onOpenMedia = { _, _, _, _, epId -> openedEpisodeId = epId },
                            onToggleWatchlist = { _, _, _, _, _, _ -> },
                            onRemoveWatchHistory = {},
                            onPlayLiveChannel = {},
                            onRefreshCatalogs = {},
                            onGoToLiveTv = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("hero_pagination_dots").assertIsDisplayed()
        composeRule.onNodeWithText("Dune: Part Two").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_next_slide_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Arrival").assertIsDisplayed()

        // Slimmed-down New Episodes Ready card stays compact (~60dp tall on TV)
        val newEpBounds = composeRule.onNodeWithTag("new_episode_card_tt_sev").getUnclippedBoundsInRoot()
        val newEpHeight = (newEpBounds.bottom - newEpBounds.top).value
        assertTrue("Expected slim New Episode card height <= 68dp, was $newEpHeight", newEpHeight <= 68f)

        composeRule.onNodeWithTag("continue_watching_card_tt_sev").performScrollTo()
        composeRule.onNodeWithTag("cw_status_pill_tt_sev", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("S2 E4 • Up Next", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("continue_watching_card_tt_sev").performClick()
        assertEquals("tt_sev:2:4", openedEpisodeId)
    }

    @Test
    fun detectLibraryNewEpisode_ignoresOldBacklogSeasonsAndKeepsLatestUntilNextAirsOrWatched() {
        val libEntry = WatchlistEntry(
            id = "wl_show",
            mediaId = "tt_show",
            mediaType = "series",
            title = "The Bear"
        )

        // 1. Completed 4-season show from 2024: bingeing S1 E4 must NOT trigger New Episodes Ready,
        //    while Continue Watching Up Next STILL advances to S1 E5.
        val completedShowMeta = StremioMetaDetail(
            id = "tt_show",
            type = "series",
            name = "The Bear",
            videos = listOf(
                StremioVideoEpisode(id = "tt_show:1:4", title = "Dogs", season = 1, episode = 4, released = "2022-06-23T00:00:00Z"),
                StremioVideoEpisode(id = "tt_show:1:5", title = "Sheridan", season = 1, episode = 5, released = "2022-06-23T00:00:00Z"),
                StremioVideoEpisode(id = "tt_show:4:10", title = "Finale", season = 4, episode = 10, released = "2024-06-27T00:00:00Z")
            )
        )
        val midSeasonHistory = WatchHistoryEntry(
            id = "h_show",
            mediaId = "tt_show",
            mediaType = "series",
            title = "The Bear",
            episodeId = "tt_show:1:4",
            seasonNumber = 1,
            episodeNumber = 4,
            positionMs = 30 * 60_000L,
            durationMs = 31 * 60_000L,
            completed = true,
            watchedEpisodeIds = listOf("tt_show:1:1", "tt_show:1:2", "tt_show:1:3", "tt_show:1:4")
        )
        val nowDec2026 = EpisodeTracker.parseReleaseEpochMs("2026-12-17T12:00:00Z")!!
        assertEquals(null, EpisodeTracker.detectLibraryNewEpisode(libEntry, completedShowMeta, midSeasonHistory, nowDec2026))
        val cwUpNext = EpisodeTracker.detectNewEpisodeForHistory(midSeasonHistory, completedShowMeta, nowDec2026)
        assertEquals("tt_show:1:5", cwUpNext?.nextEpisode?.id)

        // 2. Actively airing Season 4: S4 E5 aired 18 days ago and S4 E6 is scheduled in 3 days ->
        //    S4 E5 MUST stay pinned in New Episodes Ready until S4 E6 drops!
        val airingMeta = StremioMetaDetail(
            id = "tt_show",
            type = "series",
            name = "The Bear",
            videos = listOf(
                StremioVideoEpisode(id = "tt_show:4:4", title = "Ep 4", season = 4, episode = 4, released = "2026-11-20T00:00:00Z"),
                StremioVideoEpisode(id = "tt_show:4:5", title = "Ep 5", season = 4, episode = 5, released = "2026-11-29T00:00:00Z"),
                StremioVideoEpisode(id = "tt_show:4:6", title = "Ep 6", season = 4, episode = 6, released = "2026-12-20T00:00:00Z")
            )
        )
        val alertBeforeE6 = EpisodeTracker.detectLibraryNewEpisode(libEntry, airingMeta, history = null, nowEpochMs = nowDec2026)
        assertEquals("tt_show:4:5", alertBeforeE6?.nextEpisode?.id)

        // Once user watches S4 E5, it clears immediately
        val watchedE5 = midSeasonHistory.copy(
            episodeId = "tt_show:4:5",
            seasonNumber = 4,
            episodeNumber = 5,
            watchedEpisodeIds = listOf("tt_show:4:5")
        )
        assertEquals(null, EpisodeTracker.detectLibraryNewEpisode(libEntry, airingMeta, watchedE5, nowDec2026))

        // Once S4 E6 drops (Dec 21), S4 E6 replaces S4 E5 automatically!
        val dec21 = EpisodeTracker.parseReleaseEpochMs("2026-12-21T12:00:00Z")!!
        val alertAfterE6 = EpisodeTracker.detectLibraryNewEpisode(libEntry, airingMeta, watchedE5, dec21)
        assertEquals("tt_show:4:6", alertAfterE6?.nextEpisode?.id)

        // 3. Same-day 3-episode season drop starts at E1 with count = 3
        val seasonDropMeta = StremioMetaDetail(
            id = "tt_show",
            type = "series",
            name = "The Bear",
            videos = listOf(
                StremioVideoEpisode(id = "tt_show:5:1", title = "Premiere", season = 5, episode = 1, released = "2026-12-15T00:00:00Z"),
                StremioVideoEpisode(id = "tt_show:5:2", title = "Part 2", season = 5, episode = 2, released = "2026-12-15T00:00:00Z"),
                StremioVideoEpisode(id = "tt_show:5:3", title = "Part 3", season = 5, episode = 3, released = "2026-12-15T00:00:00Z")
            )
        )
        val dropAlert = EpisodeTracker.detectLibraryNewEpisode(libEntry, seasonDropMeta, history = null, nowEpochMs = nowDec2026)
        assertEquals("tt_show:5:1", dropAlert?.nextEpisode?.id)
        assertEquals(3, dropAlert?.newEpisodeCount)
    }

    @Test
    fun shouldAutoAddSeriesToLibrary_triggersAtTwoEpisodesAndRespectsManualRemoval() {
        val oneEpisode = WatchHistoryEntry(
            id = "h1",
            mediaId = "tt_silo",
            mediaType = "series",
            title = "Silo",
            episodeId = "tt_silo:1:1",
            seasonNumber = 1,
            episodeNumber = 1,
            positionMs = 48 * 60_000L,
            durationMs = 50 * 60_000L,
            completed = true,
            watchedEpisodeIds = listOf("tt_silo:1:1")
        )
        assertFalse(shouldAutoAddSeriesToLibrary(oneEpisode, emptySet(), emptySet()))

        // Watching >= 2 minutes of episode 2 after finishing episode 1 triggers auto-add
        val secondEpisodeStarted = oneEpisode.copy(
            episodeId = "tt_silo:1:2",
            episodeNumber = 2,
            positionMs = 5 * 60_000L,
            completed = false
        )
        assertTrue(shouldAutoAddSeriesToLibrary(secondEpisodeStarted, emptySet(), emptySet()))

        // Already in Library -> do not re-add
        assertFalse(shouldAutoAddSeriesToLibrary(secondEpisodeStarted, setOf("tt_silo"), emptySet()))

        // Manually removed by user -> respect opt-out and never re-add behind their back
        assertFalse(shouldAutoAddSeriesToLibrary(secondEpisodeStarted, emptySet(), setOf("tt_silo")))

        // Movies are never auto-added to Library
        val movieEntry = secondEpisodeStarted.copy(mediaType = "movie", mediaId = "tt_movie", title = "Dune")
        assertFalse(shouldAutoAddSeriesToLibrary(movieEntry, emptySet(), emptySet()))
    }

    @Test
    fun liveTvHudOverlay_showsRecentChannelsStripAndSwitchesOnSelect() {
        val nowMs = 1_700_000_000_000L
        val current = sampleChannel("espn", "ESPN HD", "Sports", 24, "NBA Live", nowMs - 10_000L, nowMs + 50_000L)
        val prev = sampleChannel("tnt", "TNT HD", "Sports", 32, "Inside the NBA", nowMs - 10_000L, nowMs + 50_000L)
        val older = sampleChannel("hbo", "HBO East", "Movies", 101, "Feature Film", nowMs - 10_000L, nowMs + 50_000L)

        val resolved = resolveRecentLiveChannels(
            recentChannelKeys = listOf("espn", "older_missing", "hbo", "tnt"),
            allChannels = listOf(current, prev, older),
            currentChannelKey = "espn",
            previousChannelKey = "tnt"
        )
        assertEquals(listOf("tnt", "hbo"), resolved.map { it.channelKey })

        var selectedChannel: IptvChannel? = null
        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    LiveTvPlayerHudOverlay(
                        channel = current,
                        fallbackTitle = current.name,
                        fallbackSubtitle = current.groupTitle,
                        nowMs = nowMs,
                        isPlaying = true,
                        isFavorite = false,
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                        hasPreviousChannel = true,
                        canZapChannels = true,
                        showGuideAction = true,
                        showMultiViewAction = true,
                        showFavoriteAction = true,
                        playPauseFocusRequester = FocusRequester(),
                        onBack = {},
                        onTogglePlayPause = {},
                        onPrevChannel = {},
                        onNextChannel = {},
                        onOpenGuide = {},
                        onLastChannel = {},
                        onOpenMultiView = {},
                        onToggleFavorite = {},
                        onCycleAspectRatio = {},
                        recentChannels = resolved,
                        onSelectRecentChannel = { selectedChannel = it }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("live_hud_recent_channels_strip").assertIsDisplayed()
        composeRule.onNodeWithText("RECENT CHANNELS").assertIsDisplayed()
        composeRule.onNodeWithText("LAST CH").assertIsDisplayed()
        composeRule.onNodeWithTag("live_hud_recent_channel_tnt").assertIsDisplayed().performClick()
        assertEquals("tnt", selectedChannel?.channelKey)

        composeRule.onNodeWithTag("live_hud_recent_channel_hbo").assertIsDisplayed().performClick()
        assertEquals("hbo", selectedChannel?.channelKey)
    }

    @Test
    fun tvCollapsibleSidebar_initialFocusLandsOnHomeInsteadOfProfileIcon() {
        var initialFocusHandled = false
        val items = listOf(
            TvSidebarNavItem(
                route = "home",
                label = "Home",
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                selected = true,
                testTag = "nav_home",
                onClick = {}
            ),
            TvSidebarNavItem(
                route = "discover",
                label = "Discover",
                selectedIcon = Icons.Filled.Search,
                unselectedIcon = Icons.Outlined.Search,
                selected = false,
                testTag = "nav_discover",
                onClick = {}
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    TvCollapsibleSidebar(
                        profile = UserProfile(id = "p1", name = "Mike"),
                        items = items,
                        onSwitchProfile = {},
                        requestInitialSelectedFocus = true,
                        onInitialSelectedFocusHandled = { initialFocusHandled = true }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertTrue(initialFocusHandled)
        composeRule.onNodeWithTag("nav_home").assertIsFocused()
        composeRule.onNodeWithTag("rail_switch_profile").assertIsNotFocused()
    }
}
