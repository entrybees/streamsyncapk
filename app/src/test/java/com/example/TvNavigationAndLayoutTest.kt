package com.example

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.CatalogRow
import com.example.data.model.NewEpisodeAlert
import com.example.data.model.StremioAddon
import com.example.data.model.StremioCatalogDef
import com.example.data.model.StremioExtraDef
import com.example.data.model.StremioMetaPreview
import com.example.data.model.StremioVideoEpisode
import com.example.data.model.UserProfile
import com.example.data.model.WatchlistEntry
import com.example.data.settings.PosterSizeMode
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvCollapsibleSidebar
import com.example.ui.components.TvSidebarCollapsedWidth
import com.example.ui.components.TvSidebarNavItem
import com.example.ui.navigation.DiscoverRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.MediaDetailRoute
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProfilePickerScreen
import com.example.ui.screens.computeAdaptiveTvGridSpec
import com.example.ui.screens.computeAdaptiveTvHomePosterWidthDp
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.IptvCatalogData
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.extractAvailableGenres
import com.example.ui.viewmodel.genreMatches
import com.example.ui.viewmodel.resolveGenreStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
class TvNavigationAndLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun step1_libraryScreenDisplaysAndFiltersSavedItemsAndHomeOmitsLibraryRow() {
        val savedItems = listOf(
            WatchlistEntry(id = "w1", mediaId = "tt100", mediaType = "movie", title = "Interstellar", releaseYear = "2014"),
            WatchlistEntry(id = "w2", mediaId = "tt200", mediaType = "series", title = "Andor", releaseYear = "2022")
        )
        var openedId = ""

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        LibraryScreen(
                            activeProfile = UserProfile(id = "p1", name = "Mike"),
                            watchlistState = UiState.Success(savedItems),
                            onOpenMedia = { id, _, _, _ -> openedId = id }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("library_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("library_card_tt100").assertIsDisplayed()
        composeRule.onNodeWithTag("library_card_tt200").assertIsDisplayed()

        // Filter to Movies only
        composeRule.onNodeWithTag("library_filter_movies").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_card_tt100").assertIsDisplayed()
        composeRule.onNodeWithTag("library_card_tt200").assertDoesNotExist()

        composeRule.onNodeWithTag("library_card_tt100").performClick()
        assertEquals("tt100", openedId)
    }

    @Test
    fun step1_homeScreenNoLongerShowsMyListRow() {
        val savedItems = listOf(
            WatchlistEntry(id = "w1", mediaId = "tt100", mediaType = "movie", title = "Interstellar", releaseYear = "2014")
        )
        val catalog = listOf(
            CatalogRow(
                key = "pop",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(
                    StremioMetaPreview(id = "tt300", type = "movie", name = "Dune", releaseInfo = "2021")
                )
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        HomeScreen(
                            activeProfile = UserProfile(id = "p1", name = "Mike"),
                            watchHistoryState = UiState.Success(emptyList()),
                            watchlistState = UiState.Success(savedItems),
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

        composeRule.onNodeWithTag("my_list_card_tt100").assertDoesNotExist()
        composeRule.onNodeWithText("Popular Movies").assertIsDisplayed()
    }

    @Test
    fun step2_focusEntryNonceFocusesDiscoverSearchBarDirectly() {
        var focusNonce by mutableLongStateOf(0L)

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        DiscoverScreen(
                            searchResultsState = UiState.Success(emptyList()),
                            iptvState = UiState.Success(IptvCatalogData(emptyList(), emptyList())),
                            onSearch = {},
                            onOpenMedia = { _, _, _, _ -> },
                            onPlayLiveChannel = {},
                            focusEntryNonce = focusNonce
                        )
                    }
                }
            }
        }

        composeRule.runOnIdle { focusNonce = 1L }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("discover_search_input").assertIsFocused()
    }

    @Test
    fun step2_focusEntryNonceFocusesHomeFirstCard() {
        var homeNonce by mutableLongStateOf(0L)
        val catalog = listOf(
            CatalogRow(
                key = "pop",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(
                    StremioMetaPreview(id = "tt300", type = "movie", name = "Dune", releaseInfo = "2021")
                )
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
                            onGoToLiveTv = {},
                            focusEntryNonce = homeNonce
                        )
                    }
                }
            }
        }

        composeRule.runOnIdle { homeNonce = 1L }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("catalog_card_tt300").assertIsFocused()
    }

    @Test
    fun step2_focusEntryNonceFocusesLibraryFirstCard() {
        var libNonce by mutableLongStateOf(0L)
        val savedItems = listOf(
            WatchlistEntry(id = "w1", mediaId = "tt100", mediaType = "movie", title = "Interstellar", releaseYear = "2014")
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        LibraryScreen(
                            activeProfile = UserProfile(id = "p1", name = "Mike"),
                            watchlistState = UiState.Success(savedItems),
                            onOpenMedia = { _, _, _, _ -> },
                            focusEntryNonce = libNonce
                        )
                    }
                }
            }
        }

        composeRule.runOnIdle { libNonce = 1L }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_card_tt100").assertIsFocused()
    }

    @Test
    fun step3_tvHeroBannerRendersWatchNowDetailsAndPosterOnlyCards() {
        val openedIds = mutableListOf<String>()
        val catalog = listOf(
            CatalogRow(
                key = "pop",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(
                    StremioMetaPreview(
                        id = "tt300",
                        type = "movie",
                        name = "The Odyssey",
                        releaseInfo = "2026",
                        imdbRating = "8.4",
                        genres = listOf("Action", "Adventure"),
                        description = "After the Trojan War, Odysseus faces a dangerous voyage back to Ithaca."
                    ),
                    StremioMetaPreview(
                        id = "tt301",
                        type = "movie",
                        name = "Guarding Stars",
                        releaseInfo = "2025",
                        imdbRating = "7.6"
                    )
                )
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 960.dp, height = 600.dp)) {
                        HomeScreen(
                            activeProfile = UserProfile(id = "p1", name = "Mike"),
                            watchHistoryState = UiState.Success(emptyList()),
                            watchlistState = UiState.Success(emptyList()),
                            iptvFavoritesState = UiState.Success(emptyList()),
                            catalogsState = UiState.Success(catalog),
                            newEpisodeAlerts = emptyList(),
                            onOpenMedia = { id, _, _, _, _ -> openedIds += id },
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

        composeRule.onNodeWithTag("hero_spotlight_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_featured_pill").assertIsDisplayed()
        composeRule.onNodeWithText("FEATURED").assertIsDisplayed()
        composeRule.onNodeWithText("The Odyssey").assertIsDisplayed()
        composeRule.onNodeWithText("After the Trojan War, Odysseus faces a dangerous voyage back to Ithaca.").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_watch_now_button").assertDoesNotExist()
        composeRule.onNodeWithTag("hero_details_button").assertDoesNotExist()
        composeRule.onNodeWithTag("hero_prev_slide_button").assertDoesNotExist()
        composeRule.onNodeWithTag("hero_next_slide_button").assertDoesNotExist()
        composeRule.onNodeWithTag("hero_pagination_dots").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_mylist_button").assertDoesNotExist()

        // TV Home poster cards omit bottom text labels so rows stay clean above the bottom fold
        composeRule.onNodeWithTag("catalog_card_tt301").assertIsDisplayed()
        composeRule.onNodeWithText("Guarding Stars").assertDoesNotExist()
        composeRule.onNodeWithText("2025").assertDoesNotExist()

        composeRule.onNodeWithTag("catalog_card_tt300").performClick()
        composeRule.onNodeWithTag("catalog_card_tt301").performClick()
        assertEquals(listOf("tt300", "tt301"), openedIds)
    }

    @Test
    fun step4_discoverGridShowsTwoFullRowsOnCompact50InchTvAndScalesFor65InchTv() {
        val compactSpec = computeAdaptiveTvGridSpec(
            gridWidthDp = 696.dp,
            gridHeightDp = 310.dp,
            posterSize = PosterSizeMode.STANDARD
        )
        val standard65Spec = computeAdaptiveTvGridSpec(
            gridWidthDp = 856.dp,
            gridHeightDp = 415.dp,
            posterSize = PosterSizeMode.STANDARD
        )
        val large4kSpec = computeAdaptiveTvGridSpec(
            gridWidthDp = 1176.dp,
            gridHeightDp = 590.dp,
            posterSize = PosterSizeMode.STANDARD
        )

        assertTrue("65-inch TV card (${standard65Spec.cardWidth}) should scale larger than compact 50-inch (${compactSpec.cardWidth})", standard65Spec.cardWidth > compactSpec.cardWidth)
        assertTrue("4K TV card (${large4kSpec.cardWidth}) should scale larger than 65-inch (${standard65Spec.cardWidth})", large4kSpec.cardWidth > standard65Spec.cardWidth)

        val twentyMovies = (1..20).map { idx ->
            StremioMetaPreview(
                id = "tt500$idx",
                type = "movie",
                name = "Movie $idx",
                releaseInfo = "2024",
                imdbRating = "8.0"
            )
        }

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    // Simulate compact 50-inch TV viewport beside left nav rail
                    Box(modifier = Modifier.size(width = 744.dp, height = 430.dp)) {
                        DiscoverScreen(
                            searchResultsState = UiState.Success(twentyMovies),
                            iptvState = UiState.Success(IptvCatalogData(emptyList(), emptyList())),
                            onSearch = {},
                            onOpenMedia = { _, _, _, _ -> },
                            onPlayLiveChannel = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("discover_search_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("movie")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        composeRule.waitForIdle()

        val firstRowCard = composeRule.onNodeWithTag("discover_poster_tt5001").getUnclippedBoundsInRoot()
        // Find the first card that sits on row 2 (top strictly below row 1's bottom)
        val row2Bounds = (2..20)
            .map { idx -> composeRule.onNodeWithTag("discover_poster_tt500$idx").getUnclippedBoundsInRoot() }
            .firstOrNull { it.top >= firstRowCard.bottom }

        assertTrue("Expected a second row of movie cards to be laid out in Discover on a compact 50-inch TV", row2Bounds != null)
        assertTrue(
            "Expected second row bottom (${row2Bounds!!.bottom}) to fit completely inside 430dp TV viewport without clipping",
            row2Bounds.bottom <= 430.dp
        )
    }

    @Test
    fun step4_homeScreenPostersScaleProportionallyAcrossTvViewports() {
        val width50 = computeAdaptiveTvHomePosterWidthDp(rowsHeightDp = 290.dp, posterSize = PosterSizeMode.STANDARD)
        val width65 = computeAdaptiveTvHomePosterWidthDp(rowsHeightDp = 351.dp, posterSize = PosterSizeMode.STANDARD)
        val width4k = computeAdaptiveTvHomePosterWidthDp(rowsHeightDp = 468.dp, posterSize = PosterSizeMode.STANDARD)

        assertTrue("65-inch Home poster ($width65) should scale up from compact 50-inch ($width50)", width65 > width50)
        assertTrue("4K Home poster ($width4k) should scale up from 65-inch ($width65)", width4k > width65)
        assertEquals(84.1f, width65.value, 1.5f)

        val compact65 = computeAdaptiveTvHomePosterWidthDp(rowsHeightDp = 351.dp, posterSize = PosterSizeMode.COMPACT)
        val large65 = computeAdaptiveTvHomePosterWidthDp(rowsHeightDp = 351.dp, posterSize = PosterSizeMode.LARGE)
        assertTrue("Compact ($compact65) should be smaller than Standard ($width65)", compact65 < width65)
        assertEquals(99.3f, large65.value, 1.5f)
        assertTrue("Large ($large65) should be larger than Standard ($width65)", large65 > width65)

        val catalog = listOf(
            CatalogRow(
                key = "pop",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(
                    StremioMetaPreview(id = "tt701", type = "movie", name = "Interstellar", releaseInfo = "2014", imdbRating = "8.7")
                )
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 744.dp, height = 450.dp)) {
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

        val cardBounds = composeRule.onNodeWithTag("catalog_card_tt701").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected first Home catalog card bottom (${cardBounds.bottom}) to fit completely inside 450dp TV viewport",
            cardBounds.bottom <= 450.dp
        )
    }

    @Test
    fun discoverSearch_doesNotAutoOpenKeyboardOnNavEntryAndOpensOnlyOnClick() {
        var focusNonce by mutableLongStateOf(0L)

        composeRule.setContent {
            StreamSyncTheme {
                // Even if LocalIsTv is false (e.g. non-Leanback box / wide screen), side-rail click-to-type must NOT open keyboard on entry
                CompositionLocalProvider(LocalIsTv provides false) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        DiscoverScreen(
                            searchResultsState = UiState.Success(emptyList()),
                            iptvState = UiState.Success(IptvCatalogData(emptyList(), emptyList())),
                            useClickToTypeSearch = true,
                            onSearch = {},
                            onOpenMedia = { _, _, _, _ -> },
                            onPlayLiveChannel = {},
                            focusEntryNonce = focusNonce
                        )
                    }
                }
            }
        }

        composeRule.runOnIdle { focusNonce = 1L }
        composeRule.waitForIdle()

        // Search bar is focused so user can glide right to Voice mic, and keyboard dialog is NOT open
        composeRule.onNodeWithTag("discover_search_input").assertIsFocused()
        composeRule.onNodeWithTag("discover_voice_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_search_dialog_input").assertDoesNotExist()

        // Explicitly clicking the search bar opens the typing dialog & keyboard
        composeRule.onNodeWithTag("discover_search_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tv_search_dialog_input").assertIsDisplayed()
    }

    @Test
    fun discoverScreen_genreFilterOpensPickerAndBrowsesByGenre() {
        var lastQuery = "UNSET"
        var lastGenre: String? = "UNSET"
        val sciFiResults = listOf(
            StremioMetaPreview(
                id = "tt9001",
                type = "movie",
                name = "Dune: Part Two",
                releaseInfo = "2024",
                imdbRating = "8.6",
                genres = listOf("Sci-Fi", "Adventure")
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        DiscoverScreen(
                            searchResultsState = UiState.Success(sciFiResults),
                            iptvState = UiState.Success(IptvCatalogData(emptyList(), emptyList())),
                            onSearch = {},
                            onDiscover = { q, g ->
                                lastQuery = q
                                lastGenre = g
                            },
                            onOpenMedia = { _, _, _, _ -> },
                            onPlayLiveChannel = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("discover_filter_movies").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_filter_series").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_filter_live").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_filter_genre").assertIsDisplayed()

        // Open Genre picker and select Animation
        composeRule.onNodeWithTag("discover_filter_genre").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_genre_dialog").assertIsDisplayed()

        composeRule.onNodeWithTag("discover_genre_option_animation").performClick()
        composeRule.waitForIdle()

        assertEquals("", lastQuery)
        assertEquals("Animation", lastGenre)
        composeRule.onNodeWithTag("discover_genre_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("Genre: Animation").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt9001").assertIsDisplayed()

        // Clear Genre restores clean starter view
        composeRule.onNodeWithTag("discover_clear_genre").performClick()
        composeRule.waitForIdle()
        assertEquals("", lastQuery)
        assertEquals(null, lastGenre)
        composeRule.onNodeWithTag("discover_search_starter").assertIsDisplayed()
    }

    @Test
    fun discoverGenres_removeYearsAndIncludeWikipediaFilmAndTvGenres() {
        val cinemetaAddon = StremioAddon(id = "cinemeta", name = "Cinemeta")
        val cinemetaDefs = listOf(
            StremioCatalogDef(
                type = "movie",
                id = "top",
                extra = listOf(
                    StremioExtraDef(
                        name = "genre",
                        options = listOf("Action", "Animation", "Comedy", "Drama", "Horror", "Sport", "Reality-TV", "2026", "2025", "1990s", "Netflix")
                    )
                )
            ),
            StremioCatalogDef(
                type = "movie",
                id = "year",
                name = "Year",
                extra = listOf(
                    StremioExtraDef(
                        name = "genre",
                        options = listOf("2026", "2025", "2024", "2023", "2022", "2021", "2020")
                    )
                )
            )
        )

        val merged = extractAvailableGenres(listOf(cinemetaAddon to cinemetaDefs), kidsMode = false)
        assertTrue("Years must never appear in genres", merged.none { it.any(Char::isDigit) })
        assertTrue("Streaming service names must not appear as genres", merged.none { it.equals("Netflix", ignoreCase = true) })
        assertTrue(merged.contains("Holiday"))
        assertTrue(merged.contains("Animation"))
        assertTrue(merged.contains("Anime"))
        assertTrue(merged.contains("Film Noir"))
        assertTrue(merged.contains("Game Show"))
        assertTrue(merged.contains("Martial Arts"))
        assertTrue(merged.contains("Reality TV"))
        assertTrue(merged.contains("Rom-Com"))
        assertTrue(merged.contains("Sitcom"))
        assertTrue(merged.contains("Spy & Espionage"))
        assertTrue(merged.contains("Superhero"))
        assertTrue(merged.contains("True Crime"))

        val holidayStrategy = resolveGenreStrategy("Holiday")
        assertTrue(holidayStrategy.searchFallbackTerms.contains("Christmas"))
        assertTrue(genreMatches("Christmas Classics", "Holiday"))
        assertTrue(genreMatches("Animated", "Animation"))
    }

    @Test
    fun libraryScreen_newEpisodesFilterShowsCountAndOnlySeriesWithNewEpisodes() {
        val savedItems = listOf(
            WatchlistEntry(id = "w1", mediaId = "tt100", mediaType = "movie", title = "Interstellar", releaseYear = "2014"),
            WatchlistEntry(id = "w2", mediaId = "tt200", mediaType = "series", title = "Severance", releaseYear = "2022"),
            WatchlistEntry(id = "w3", mediaId = "tt300", mediaType = "series", title = "Andor", releaseYear = "2022"),
            WatchlistEntry(id = "w4", mediaId = "tt400", mediaType = "series", title = "The Bear", releaseYear = "2022")
        )
        val alerts = listOf(
            NewEpisodeAlert(
                mediaId = "tt200",
                seriesTitle = "Severance",
                posterUrl = "",
                backdropUrl = "",
                nextEpisode = StremioVideoEpisode(id = "tt200:2:5", title = "Trojan's Horse", season = 2, episode = 5),
                newEpisodeCount = 1
            ),
            NewEpisodeAlert(
                mediaId = "tt400",
                seriesTitle = "The Bear",
                posterUrl = "",
                backdropUrl = "",
                nextEpisode = StremioVideoEpisode(id = "tt400:3:2", title = "Next", season = 3, episode = 2),
                newEpisodeCount = 2
            ),
            // Alert for a show NOT saved in Library should NOT inflate Library's New Episodes count
            NewEpisodeAlert(
                mediaId = "tt999",
                seriesTitle = "Unlisted Show",
                posterUrl = "",
                backdropUrl = "",
                nextEpisode = StremioVideoEpisode(id = "tt999:1:4", title = "Ep 4", season = 1, episode = 4),
                newEpisodeCount = 1
            )
        )
        var openedEpisodeId = ""

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        LibraryScreen(
                            activeProfile = UserProfile(id = "p1", name = "Mike"),
                            watchlistState = UiState.Success(savedItems),
                            newEpisodeAlerts = alerts,
                            onOpenMedia = { _, _, _, _ -> },
                            onOpenNewEpisode = { alert -> openedEpisodeId = alert.nextEpisode.id }
                        )
                    }
                }
            }
        }

        // New Episodes button shows exact count (2 saved series with new episodes)
        composeRule.onNodeWithTag("library_filter_new_episodes").assertIsDisplayed()
        composeRule.onNodeWithText("New Episodes (2)").assertIsDisplayed()

        // Clicking New Episodes filters to ONLY Severance and The Bear (hiding movie Interstellar and series Andor)
        composeRule.onNodeWithTag("library_filter_new_episodes").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_card_tt200").assertIsDisplayed()
        composeRule.onNodeWithTag("library_card_tt400").assertIsDisplayed()
        composeRule.onNodeWithTag("library_card_tt100").assertDoesNotExist()
        composeRule.onNodeWithTag("library_card_tt300").assertDoesNotExist()

        // Clicking a new-episode series opens straight to the new episode
        composeRule.onNodeWithTag("library_card_tt200").performClick()
        assertEquals("tt200:2:5", openedEpisodeId)
    }

    @Test
    fun discoverToMediaDetail_backReturnsToDiscoverWithSearchResultsIntact() {
        val duneResults = listOf(
            StremioMetaPreview(
                id = "tt9001",
                type = "movie",
                name = "Dune: Part Two",
                releaseInfo = "2024",
                imdbRating = "8.6"
            )
        )
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null
        var goToDiscover: (() -> Unit)? = null

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentDest = backStackEntry?.destination
                    backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

                    val navigateTop: (Any) -> Unit = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                    goToDiscover = { navigateTop(DiscoverRoute) }

                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        NavHost(navController = navController, startDestination = HomeRoute) {
                            composable<HomeRoute> {
                                Text("Home Marker", modifier = Modifier.testTag("home_marker"))
                            }
                            composable<DiscoverRoute> {
                                BackHandler(enabled = currentDest?.hasRoute<DiscoverRoute>() == true) {
                                    navigateTop(HomeRoute)
                                }
                                DiscoverScreen(
                                    searchResultsState = UiState.Success(duneResults),
                                    iptvState = UiState.Success(IptvCatalogData(emptyList(), emptyList())),
                                    onSearch = {},
                                    onOpenMedia = { id, type, title, poster ->
                                        navController.navigate(MediaDetailRoute(id, type, title, poster))
                                    },
                                    onPlayLiveChannel = {}
                                )
                            }
                            composable<MediaDetailRoute> {
                                BackHandler {
                                    navController.popBackStack()
                                }
                                Text("Detail Marker", modifier = Modifier.testTag("detail_marker"))
                            }
                        }
                    }
                }
            }
        }

        // Navigate from Home -> Discover
        composeRule.runOnIdle { goToDiscover?.invoke() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_screen").assertIsDisplayed()

        // Search "dune" and open the result
        composeRule.onNodeWithTag("discover_search_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("dune")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("discover_poster_tt9001").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_marker").assertIsDisplayed()

        // Press Back on MediaDetail -> MUST return to Discover with search results still visible (NOT Home!)
        composeRule.runOnIdle { backDispatcher?.onBackPressed() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("discover_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt9001").assertIsDisplayed()
        composeRule.onNodeWithTag("home_marker").assertDoesNotExist()

        // Press Back again from Discover -> now returns cleanly to Home
        composeRule.runOnIdle { backDispatcher?.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_marker").assertIsDisplayed()
    }

    @Test
    fun discoverToMediaDetail_backRestoresFocusDirectlyOntoClickedCardNotSidebar() {
        val carsResults = listOf(
            StremioMetaPreview(id = "tt9001", type = "movie", name = "Cars", releaseInfo = "2006", imdbRating = "7.2"),
            StremioMetaPreview(id = "tt9002", type = "series", name = "Cars on the Road", releaseInfo = "2022", imdbRating = "6.7"),
            StremioMetaPreview(id = "tt9003", type = "movie", name = "Cars 3", releaseInfo = "2017", imdbRating = "6.7")
        )
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null
        var contentFocusNonce by mutableLongStateOf(0L)

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentDest = backStackEntry?.destination
                    backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

                    val navigateTop: (Any) -> Unit = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }

                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = TvSidebarCollapsedWidth)
                        ) {
                            NavHost(navController = navController, startDestination = HomeRoute) {
                                composable<HomeRoute> {
                                    Text("Home Marker", modifier = Modifier.testTag("home_marker"))
                                }
                                composable<DiscoverRoute>(
                                    popEnterTransition = { EnterTransition.None }
                                ) {
                                    BackHandler(enabled = currentDest?.hasRoute<DiscoverRoute>() == true) {
                                        navigateTop(HomeRoute)
                                    }
                                    DiscoverScreen(
                                        searchResultsState = UiState.Success(carsResults),
                                        iptvState = UiState.Success(IptvCatalogData(emptyList(), emptyList())),
                                        onSearch = {},
                                        onOpenMedia = { id, type, title, poster ->
                                            navController.navigate(MediaDetailRoute(id, type, title, poster))
                                        },
                                        onPlayLiveChannel = {},
                                        focusEntryNonce = contentFocusNonce
                                    )
                                }
                                composable<MediaDetailRoute>(
                                    popExitTransition = { ExitTransition.None }
                                ) {
                                    BackHandler { navController.popBackStack() }
                                    Text("Detail Marker", modifier = Modifier.testTag("detail_marker"))
                                }
                            }
                        }

                        TvCollapsibleSidebar(
                            profile = UserProfile(id = "p1", name = "Mike"),
                            items = listOf(
                                TvSidebarNavItem(HomeRoute, "Home", Icons.Filled.Home, Icons.Outlined.Home, currentDest?.hasRoute<HomeRoute>() == true, "nav_home") {
                                    navigateTop(HomeRoute)
                                    contentFocusNonce += 1L
                                },
                                TvSidebarNavItem(DiscoverRoute, "Discover", Icons.Filled.Search, Icons.Outlined.Search, currentDest?.hasRoute<DiscoverRoute>() == true, "nav_discover") {
                                    navigateTop(DiscoverRoute)
                                    contentFocusNonce += 1L
                                }
                            ),
                            onSwitchProfile = {},
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .zIndex(10f)
                        )
                    }
                }
            }
        }

        // Open Discover from sidebar, search "cars", and open the 2nd card (tt9002)
        composeRule.onNodeWithTag("nav_discover").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_search_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("cars")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("discover_poster_tt9002").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_marker").assertIsDisplayed()

        // Press Back -> focus MUST return directly onto discover_poster_tt9002, NOT onto the sidebar nav icon
        composeRule.runOnIdle { backDispatcher?.onBackPressed() }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("discover_poster_tt9002").assertIsDisplayed().assertIsFocused()
        composeRule.onNodeWithTag("nav_discover").assertIsNotFocused()
    }

    @Test
    fun tvProfilePicker_matchesMinimalistLayoutFocusesFirstProfileAndOmitsSelectBadge() {
        val profiles = listOf(
            UserProfile(id = "p1", name = "Mike", avatarColorHex = "#22D3EE", avatarIcon = "movie", kidsMode = false),
            UserProfile(id = "p2", name = "Oliver", avatarColorHex = "#38BDF8", avatarIcon = "kids", kidsMode = true),
            UserProfile(id = "p3", name = "Candice", avatarColorHex = "#C084FC", avatarIcon = "sports", kidsMode = false)
        )
        var selectedProfile: UserProfile? = null
        var signedOut = false

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        ProfilePickerScreen(
                            profilesState = UiState.Success(profiles),
                            onProfileSelected = { selectedProfile = it },
                            onVerifyPin = { _, _ -> true },
                            onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                            onDeleteProfile = {},
                            onSignOut = { signedOut = true }
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(150)
        composeRule.waitForIdle()

        // First profile receives initial D-pad focus automatically; SELECT badge is completely removed
        composeRule.onNodeWithTag("profile_picker_brand_mark").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_picker_sign_out_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_picker_title").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_tile_Mike").assertIsDisplayed().assertIsFocused()
        composeRule.onNodeWithTag("profile_tile_Oliver").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_kids_badge_Oliver", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("profile_tile_Candice").assertIsDisplayed()
        composeRule.onNodeWithTag("add_profile_button").assertIsDisplayed()
        composeRule.onNodeWithTag("manage_profiles_button").assertIsDisplayed()
        composeRule.onNodeWithText("SELECT").assertDoesNotExist()

        // Horizontal alignment across all 4 circular tiles in a single row inside 540dp TV viewport
        val mikeBounds = composeRule.onNodeWithTag("profile_tile_Mike").getUnclippedBoundsInRoot()
        val oliverBounds = composeRule.onNodeWithTag("profile_tile_Oliver").getUnclippedBoundsInRoot()
        val manageBounds = composeRule.onNodeWithTag("manage_profiles_button").getUnclippedBoundsInRoot()
        assertTrue("Expected Oliver to sit to the right of Mike", oliverBounds.left >= mikeBounds.right)
        assertEquals("Expected Mike and Oliver aligned horizontally", mikeBounds.top.value, oliverBounds.top.value, 2f)
        assertTrue("Expected Manage Profiles button (${manageBounds.bottom}) to fit inside 540dp TV screen", manageBounds.bottom <= 540.dp)

        // Callbacks preserved
        composeRule.onNodeWithTag("profile_tile_Mike").performClick()
        assertEquals("p1", selectedProfile?.id)
        composeRule.onNodeWithTag("profile_picker_sign_out_button").performClick()
        assertTrue(signedOut)
    }

    @Test
    fun tvProfilePicker_fiveProfilesFitSingleRowWithoutCutoffAndSevenProfilesScrollHorizontally() {
        val fiveProfiles = listOf(
            UserProfile(id = "p1", name = "Mike", avatarColorHex = "#22D3EE", avatarIcon = "movie"),
            UserProfile(id = "p2", name = "Oliver", avatarColorHex = "#38BDF8", avatarIcon = "kids", kidsMode = true),
            UserProfile(id = "p3", name = "Candice", avatarColorHex = "#C084FC", avatarIcon = "sports"),
            UserProfile(id = "p4", name = "Alex", avatarColorHex = "#34D399", avatarIcon = "gaming"),
            UserProfile(id = "p5", name = "Guest", avatarColorHex = "#FBBF24", avatarIcon = "tv")
        )
        var activeProfiles by mutableStateOf(fiveProfiles)

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        ProfilePickerScreen(
                            profilesState = UiState.Success(activeProfiles),
                            onProfileSelected = {},
                            onVerifyPin = { _, _ -> true },
                            onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                            onDeleteProfile = {},
                            onSignOut = {}
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(150)
        composeRule.waitForIdle()

        // All 5 profiles + Add Profile + Manage Profiles fit cleanly on a single row inside 960x540 TV
        val firstBounds = composeRule.onNodeWithTag("profile_tile_Mike").assertIsDisplayed().getUnclippedBoundsInRoot()
        val fifthBounds = composeRule.onNodeWithTag("profile_tile_Guest").assertIsDisplayed().getUnclippedBoundsInRoot()
        val addBounds = composeRule.onNodeWithTag("add_profile_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val manageBounds = composeRule.onNodeWithTag("manage_profiles_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertEquals("Expected all 5 profiles on one horizontal row", firstBounds.top.value, fifthBounds.top.value, 2f)
        assertEquals("Expected Add Profile on the exact same row (no wrapping)", firstBounds.top.value, addBounds.top.value, 2f)
        assertTrue("Expected Add Profile right edge inside 960dp TV width", addBounds.right <= 960.dp)
        assertTrue("Expected Manage Profiles button completely visible inside 540dp TV height", manageBounds.bottom <= 540.dp)

        // Expand to 7 profiles (8 tiles total) -> carousel stays single row and scrolls smoothly right to Add Profile
        composeRule.runOnIdle {
            activeProfiles = fiveProfiles + listOf(
                UserProfile(id = "p6", name = "Sam", avatarColorHex = "#F472B6", avatarIcon = "star"),
                UserProfile(id = "p7", name = "Jordan", avatarColorHex = "#60A5FA", avatarIcon = "music")
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_picker_scroll_right_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_picker_row").performScrollToIndex(7)
        composeRule.waitForIdle()

        val scrolledAddBounds = composeRule.onNodeWithTag("add_profile_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val scrolledManageBounds = composeRule.onNodeWithTag("manage_profiles_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Expected scrolled Add Profile inside 540dp height", scrolledAddBounds.bottom <= 540.dp)
        assertTrue("Expected Manage Profiles still inside 540dp height", scrolledManageBounds.bottom <= 540.dp)
        composeRule.onNodeWithTag("profile_picker_scroll_left_hint").assertIsDisplayed()
    }

    @Test
    fun homeToMediaDetail_backRestoresFocusDirectlyOntoClickedCardNotSidebar() {
        val catalog = listOf(
            CatalogRow(
                key = "pop_movies",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(
                    StremioMetaPreview(id = "tt8001", type = "movie", name = "The Odyssey", releaseInfo = "2026", imdbRating = "8.4"),
                    StremioMetaPreview(id = "tt8002", type = "movie", name = "Dune: Messiah", releaseInfo = "2026", imdbRating = "8.7"),
                    StremioMetaPreview(id = "tt8003", type = "movie", name = "Interstellar", releaseInfo = "2014", imdbRating = "8.7")
                )
            )
        )
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null
        var contentFocusNonce by mutableLongStateOf(0L)

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentDest = backStackEntry?.destination
                    backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

                    val navigateTop: (Any) -> Unit = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }

                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = TvSidebarCollapsedWidth)
                        ) {
                            NavHost(navController = navController, startDestination = HomeRoute) {
                                composable<HomeRoute>(
                                    popEnterTransition = { EnterTransition.None }
                                ) {
                                    HomeScreen(
                                        activeProfile = UserProfile(id = "p1", name = "Mike"),
                                        watchHistoryState = UiState.Success(emptyList()),
                                        watchlistState = UiState.Success(emptyList()),
                                        iptvFavoritesState = UiState.Success(emptyList()),
                                        catalogsState = UiState.Success(catalog),
                                        newEpisodeAlerts = emptyList(),
                                        onOpenMedia = { id, type, title, poster, _ ->
                                            navController.navigate(MediaDetailRoute(id, type, title, poster))
                                        },
                                        onToggleWatchlist = { _, _, _, _, _, _ -> },
                                        onRemoveWatchHistory = {},
                                        onPlayLiveChannel = {},
                                        onRefreshCatalogs = {},
                                        onGoToLiveTv = {},
                                        focusEntryNonce = contentFocusNonce
                                    )
                                }
                                composable<MediaDetailRoute>(
                                    popExitTransition = { ExitTransition.None }
                                ) {
                                    BackHandler { navController.popBackStack() }
                                    Text("Detail Marker", modifier = Modifier.testTag("detail_marker"))
                                }
                            }
                        }

                        TvCollapsibleSidebar(
                            profile = UserProfile(id = "p1", name = "Mike"),
                            items = listOf(
                                TvSidebarNavItem(HomeRoute, "Home", Icons.Filled.Home, Icons.Outlined.Home, currentDest?.hasRoute<HomeRoute>() == true, "nav_home") {
                                    navigateTop(HomeRoute)
                                    contentFocusNonce += 1L
                                },
                                TvSidebarNavItem(DiscoverRoute, "Discover", Icons.Filled.Search, Icons.Outlined.Search, currentDest?.hasRoute<DiscoverRoute>() == true, "nav_discover") {
                                    navigateTop(DiscoverRoute)
                                    contentFocusNonce += 1L
                                }
                            ),
                            onSwitchProfile = {},
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .zIndex(10f)
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("catalog_card_tt8002").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_marker").assertIsDisplayed()

        // Press Back -> focus MUST return directly onto catalog_card_tt8002, NOT onto the sidebar nav icon
        composeRule.runOnIdle { backDispatcher?.onBackPressed() }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("catalog_card_tt8002").assertIsDisplayed().assertIsFocused()
        composeRule.onNodeWithTag("nav_home").assertIsNotFocused()
    }

    @Test
    fun libraryToMediaDetail_backRestoresFocusDirectlyOntoClickedCardNotSidebar() {
        val savedItems = listOf(
            WatchlistEntry(id = "w1", mediaId = "tt9101", mediaType = "movie", title = "Interstellar", releaseYear = "2014"),
            WatchlistEntry(id = "w2", mediaId = "tt9102", mediaType = "series", title = "Andor", releaseYear = "2022"),
            WatchlistEntry(id = "w3", mediaId = "tt9103", mediaType = "movie", title = "Arrival", releaseYear = "2016")
        )
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null
        var contentFocusNonce by mutableLongStateOf(0L)

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentDest = backStackEntry?.destination
                    backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

                    val navigateTop: (Any) -> Unit = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }

                    Box(modifier = Modifier.size(width = 960.dp, height = 540.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = TvSidebarCollapsedWidth)
                        ) {
                            NavHost(navController = navController, startDestination = HomeRoute) {
                                composable<HomeRoute> {
                                    Text("Home Marker", modifier = Modifier.testTag("home_marker"))
                                }
                                composable<LibraryRoute>(
                                    popEnterTransition = { EnterTransition.None }
                                ) {
                                    BackHandler(enabled = currentDest?.hasRoute<LibraryRoute>() == true) {
                                        navigateTop(HomeRoute)
                                    }
                                    LibraryScreen(
                                        activeProfile = UserProfile(id = "p1", name = "Mike"),
                                        watchlistState = UiState.Success(savedItems),
                                        onOpenMedia = { id, type, title, poster ->
                                            navController.navigate(MediaDetailRoute(id, type, title, poster))
                                        },
                                        focusEntryNonce = contentFocusNonce
                                    )
                                }
                                composable<MediaDetailRoute>(
                                    popExitTransition = { ExitTransition.None }
                                ) {
                                    BackHandler { navController.popBackStack() }
                                    Text("Detail Marker", modifier = Modifier.testTag("detail_marker"))
                                }
                            }
                        }

                        TvCollapsibleSidebar(
                            profile = UserProfile(id = "p1", name = "Mike"),
                            items = listOf(
                                TvSidebarNavItem(HomeRoute, "Home", Icons.Filled.Home, Icons.Outlined.Home, currentDest?.hasRoute<HomeRoute>() == true, "nav_home") {
                                    navigateTop(HomeRoute)
                                    contentFocusNonce += 1L
                                },
                                TvSidebarNavItem(LibraryRoute, "Library", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, currentDest?.hasRoute<LibraryRoute>() == true, "nav_library") {
                                    navigateTop(LibraryRoute)
                                    contentFocusNonce += 1L
                                }
                            ),
                            onSwitchProfile = {},
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .zIndex(10f)
                        )
                    }
                }
            }
        }

        // Open Library from sidebar, click the 2nd saved card (tt9102)
        composeRule.onNodeWithTag("nav_library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_card_tt9102").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_marker").assertIsDisplayed()

        // Press Back -> focus MUST return directly onto library_card_tt9102, NOT onto the sidebar nav icon
        composeRule.runOnIdle { backDispatcher?.onBackPressed() }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_card_tt9102").assertIsDisplayed().assertIsFocused()
        composeRule.onNodeWithTag("nav_library").assertIsNotFocused()
    }
}
