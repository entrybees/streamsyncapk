package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogRow
import com.example.data.model.IptvChannel
import com.example.data.model.StremioMetaPreview
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.settings.PosterSizeMode
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.FocusablePosterCard
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvCollapsibleSidebar
import com.example.ui.components.TvSidebarNavItem
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.categoryIdForChannel
import com.example.ui.screens.computeTvHeroHeightDp
import com.example.ui.screens.discoverGridMinCellWidthDp
import com.example.ui.screens.resolveChannelScrollIndex
import com.example.ui.screens.resolveLiveTvResumeCategory
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.IptvCatalogData
import com.example.ui.viewmodel.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
class DiscoverAndLiveTvResumeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun discoverGridMinCellWidthDp_keepsTvPostersCompactAcrossModes() {
        assertEquals(94, discoverGridMinCellWidthDp(isTv = true, posterSize = PosterSizeMode.COMPACT))
        assertEquals(108, discoverGridMinCellWidthDp(isTv = true, posterSize = PosterSizeMode.STANDARD))
        assertEquals(128, discoverGridMinCellWidthDp(isTv = true, posterSize = PosterSizeMode.LARGE))
        assertTrue(discoverGridMinCellWidthDp(isTv = true, posterSize = PosterSizeMode.LARGE) <= 128)
    }

    @Test
    fun discoverScreen_tvPosterAndTitleFitCompletelyWithinTvHeight() {
        val sampleResults = listOf(
            StremioMetaPreview(
                id = "tt0790603",
                type = "series",
                name = "Aliens in America",
                releaseInfo = "2007-2008",
                imdbRating = "7.0"
            ),
            StremioMetaPreview(
                id = "tt0892782",
                type = "movie",
                name = "Monsters vs. Aliens",
                releaseInfo = "2009",
                imdbRating = "6.4"
            ),
            StremioMetaPreview(
                id = "tt1545724",
                type = "series",
                name = "Alien Surf Girls",
                releaseInfo = "2012",
                imdbRating = "6.8"
            ),
            StremioMetaPreview(
                id = "tt0373474",
                type = "series",
                name = "Alienated",
                releaseInfo = "2003-2004",
                imdbRating = "7.2"
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 880.dp, height = 540.dp)) {
                        DiscoverScreen(
                            searchResultsState = UiState.Success(sampleResults),
                            iptvState = UiState.Success(IptvCatalogData(emptyList(), emptyList())),
                            onSearch = {},
                            onOpenMedia = { _, _, _, _ -> },
                            onPlayLiveChannel = {}
                        )
                    }
                }
            }
        }

        // Click search bar to open TV typing dialog, enter "alien", and submit
        composeRule.onNodeWithTag("discover_search_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("alien")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        composeRule.waitForIdle()

        val firstCardBounds = composeRule.onNodeWithTag("discover_poster_tt0790603").getUnclippedBoundsInRoot()
        val cardHeight = firstCardBounds.bottom - firstCardBounds.top
        assertTrue("Expected TV poster card height ($cardHeight) to be compact (<= 260dp)", cardHeight <= 260.dp)
        assertTrue(
            "Expected first TV search poster+title bottom (${firstCardBounds.bottom}) to fit completely inside 540dp TV viewport",
            firstCardBounds.bottom <= 540.dp
        )
    }

    @Test
    fun resolveLiveTvResumeCategory_selectsLastWatchedChannelGroupInsteadOfFirstGroup() {
        val espn = IptvChannel(
            channelKey = "src1::espn",
            sourceId = "src1",
            sourceName = "Main IPTV",
            name = "ESPN",
            logoUrl = "",
            groupTitle = "Sports",
            streamUrl = "https://example.com/espn.m3u8"
        )
        val validCategories = setOf("FAVORITES", "RECENT", "Entertainment", "News", "Sports")

        // Cold start / returning when selectedCategory is "ALL" -> jumps straight to Sports
        assertEquals(
            "Sports",
            resolveLiveTvResumeCategory(
                lastChannel = espn,
                currentSelectedCategory = "ALL",
                validCategoryIds = validCategories,
                isMultiPlaylist = false,
                isFavorite = false,
                isRecent = true,
                fallbackCategoryId = "Entertainment"
            )
        )

        // Returning when previous category was Entertainment -> jumps to Sports where ESPN lives
        assertEquals(
            "Sports",
            resolveLiveTvResumeCategory(
                lastChannel = espn,
                currentSelectedCategory = "Entertainment",
                validCategoryIds = validCategories,
                isMultiPlaylist = false,
                isFavorite = false,
                isRecent = true,
                fallbackCategoryId = "Entertainment"
            )
        )

        // Multi-playlist category resolution uses SOURCE::<sourceId>::<groupTitle>
        val multiKey = categoryIdForChannel(espn, isMultiPlaylist = true)
        assertEquals(
            multiKey,
            resolveLiveTvResumeCategory(
                lastChannel = espn,
                currentSelectedCategory = "SOURCE::src1::Entertainment",
                validCategoryIds = setOf("FAVORITES", "RECENT", "SOURCE::src1::Entertainment", multiKey),
                isMultiPlaylist = true,
                isFavorite = false,
                isRecent = true,
                fallbackCategoryId = "SOURCE::src1::Entertainment"
            )
        )

        // Keeps FAVORITES if user was watching from Favorites and the channel is a favorite
        assertEquals(
            "FAVORITES",
            resolveLiveTvResumeCategory(
                lastChannel = espn,
                currentSelectedCategory = "FAVORITES",
                validCategoryIds = validCategories,
                isMultiPlaylist = false,
                isFavorite = true,
                isRecent = true,
                fallbackCategoryId = "Entertainment"
            )
        )
    }

    @Test
    fun resolveChannelScrollIndex_scrollsToLastWatchedChannelOrZeroWhenSwitchingGroups() {
        val channels = listOf(
            IptvChannel(channelKey = "ch1", sourceId = "s1", sourceName = "IPTV", name = "ESPN 1", logoUrl = "", groupTitle = "Sports", streamUrl = "https://example.com/1"),
            IptvChannel(channelKey = "ch2", sourceId = "s1", sourceName = "IPTV", name = "ESPN 2", logoUrl = "", groupTitle = "Sports", streamUrl = "https://example.com/2"),
            IptvChannel(channelKey = "ch3", sourceId = "s1", sourceName = "IPTV", name = "FS1", logoUrl = "", groupTitle = "Sports", streamUrl = "https://example.com/3"),
            IptvChannel(channelKey = "ch4", sourceId = "s1", sourceName = "IPTV", name = "NFL Network", logoUrl = "", groupTitle = "Sports", streamUrl = "https://example.com/4")
        )

        assertEquals(3, resolveChannelScrollIndex(channels, "ch4"))
        assertEquals(0, resolveChannelScrollIndex(channels, "other_group_channel"))
        assertEquals(0, resolveChannelScrollIndex(channels, null))
    }

    @Test
    fun continueWatchingCard_matchesFocusablePosterCardProportions() {
        val sampleEntry = WatchHistoryEntry(
            id = "p1_tt1234567",
            mediaId = "tt1234567",
            mediaType = "series",
            title = "Severance",
            episodeId = "tt1234567:1:3",
            episodeTitle = "In Perpetuity",
            seasonNumber = 1,
            episodeNumber = 3,
            positionMs = 1_200_000L,
            durationMs = 2_800_000L
        )
        val posterWidth = 108.dp

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Row {
                        ContinueWatchingCard(
                            entry = sampleEntry,
                            cardWidth = posterWidth,
                            onClick = {},
                            onRemove = {}
                        )
                        FocusablePosterCard(
                            title = "Severance",
                            posterUrl = null,
                            subtitle = "2022",
                            cardWidth = posterWidth,
                            onClick = {},
                            modifier = Modifier.testTag("reference_poster_card")
                        )
                    }
                }
            }
        }

        val cwBounds = composeRule.onNodeWithTag("continue_watching_card_tt1234567").getUnclippedBoundsInRoot()
        val posterBounds = composeRule.onNodeWithTag("reference_poster_card").getUnclippedBoundsInRoot()

        val cwWidth = cwBounds.right - cwBounds.left
        val cwHeight = cwBounds.bottom - cwBounds.top
        val posterCardWidth = posterBounds.right - posterBounds.left
        val posterCardHeight = posterBounds.bottom - posterBounds.top

        assertEquals(posterCardWidth.value, cwWidth.value, 1f)
        assertEquals(posterCardHeight.value, cwHeight.value, 2f)
    }

    @Test
    fun tvCollapsibleSidebar_pinsProfileAtTopAndCentersNavIconsVertically() {
        val profile = UserProfile(id = "p1", name = "Mike")
        val items = listOf(
            TvSidebarNavItem("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, true, "nav_home") {},
            TvSidebarNavItem("search", "Search", Icons.Filled.Search, Icons.Outlined.Search, false, "nav_discover") {},
            TvSidebarNavItem("live", "Live TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, false, "nav_live_tv") {},
            TvSidebarNavItem("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, false, "nav_settings") {}
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        TvCollapsibleSidebar(
                            profile = profile,
                            items = items,
                            onSwitchProfile = {}
                        )
                    }
                }
            }
        }

        val sidebarBounds = composeRule.onNodeWithTag("tv_collapsible_sidebar").getUnclippedBoundsInRoot()
        val profileBounds = composeRule.onNodeWithTag("rail_switch_profile").getUnclippedBoundsInRoot()
        val navGroupBounds = composeRule.onNodeWithTag("tv_sidebar_nav_icons").getUnclippedBoundsInRoot()

        val sidebarMidY = ((sidebarBounds.top + sidebarBounds.bottom) / 2f).value
        val navMidY = ((navGroupBounds.top + navGroupBounds.bottom) / 2f).value

        assertEquals(72f, (sidebarBounds.right - sidebarBounds.left).value, 1f)
        assertTrue("Profile avatar should stay near the top corner (top=${profileBounds.top})", profileBounds.top <= 28.dp)
        assertEquals("Nav icons should be centered vertically in the TV rail", sidebarMidY, navMidY, 2f)
    }

    @Test
    fun tvHeroBanner_scalesProportionallyAndAnchorsTopRightBackdropWithoutTopClip() {
        assertEquals(189f, computeTvHeroHeightDp(540.dp).value, 1f)
        assertEquals(252f, computeTvHeroHeightDp(720.dp).value, 1f)
        assertEquals(264f, computeTvHeroHeightDp(780.dp).value, 1f)

        val heroItem = StremioMetaPreview(
            id = "tt9999999",
            type = "movie",
            name = "Blade Runner 2049",
            releaseInfo = "2017",
            imdbRating = "8.0",
            description = "Young Blade Runner K's discovery of a long-buried secret leads him to track down former Blade Runner Rick Deckard."
        )
        val catalog = listOf(
            CatalogRow(
                key = "popular",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(heroItem)
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        HomeScreen(
                            activeProfile = UserProfile(id = "p1", name = "Mike"),
                            watchHistoryState = UiState.Success(emptyList()),
                            watchlistState = UiState.Success(emptyList()),
                            iptvFavoritesState = UiState.Success(emptyList()),
                            catalogsState = UiState.Success(catalog),
                            newEpisodeAlerts = emptyList(),
                            onOpenMedia = { _, _, _, _, _ -> },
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

        val bannerBounds = composeRule.onNodeWithTag("hero_spotlight_banner").getUnclippedBoundsInRoot()
        val backdropBounds = composeRule.onNodeWithTag("hero_backdrop_image").getUnclippedBoundsInRoot()
        val bannerWidth = (bannerBounds.right - bannerBounds.left).value
        val bannerHeight = (bannerBounds.bottom - bannerBounds.top).value
        val backdropWidth = (backdropBounds.right - backdropBounds.left).value

        assertTrue("Hero banner top should not be clipped above 0dp", bannerBounds.top >= 0.dp)
        assertEquals(189f, bannerHeight, 2f)
        assertEquals(0.64f, backdropWidth / bannerWidth, 0.02f)
        assertEquals(bannerBounds.right.value, backdropBounds.right.value, 1f)
    }
}
