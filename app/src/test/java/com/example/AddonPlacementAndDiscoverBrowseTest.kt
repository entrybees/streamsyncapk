package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.model.ADDON_PLACEMENT_BOTH
import com.example.data.model.ADDON_PLACEMENT_DISCOVER
import com.example.data.model.ADDON_PLACEMENT_HOME
import com.example.data.model.CatalogRow
import com.example.data.model.StremioAddon
import com.example.data.model.StremioMetaPreview
import com.example.data.model.UserProfile
import com.example.data.model.normalizeAddonPlacement
import com.example.ui.components.LocalIsTv
import com.example.ui.screens.AddonsAndSourcesScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.IptvCatalogData
import com.example.ui.viewmodel.UiState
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
class AddonPlacementAndDiscoverBrowseTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun addonPlacementHelpers_normalizeAndComputeHomeDiscoverVisibility() {
        val defaultAddon = StremioAddon(id = "cinemeta", resources = listOf("catalog", "meta"))
        assertEquals(ADDON_PLACEMENT_HOME, defaultAddon.normalizedCatalogPlacement)
        assertTrue(defaultAddon.supportsCatalogResource)
        assertTrue(defaultAddon.showCatalogsOnHome)
        assertFalse(defaultAddon.showCatalogsOnDiscover)

        val discoverOnly = StremioAddon(
            id = "streaming",
            resources = listOf("catalog"),
            catalogPlacement = "DISCOVER"
        )
        assertEquals(ADDON_PLACEMENT_DISCOVER, discoverOnly.normalizedCatalogPlacement)
        assertFalse(discoverOnly.showCatalogsOnHome)
        assertTrue(discoverOnly.showCatalogsOnDiscover)

        val bothAddon = StremioAddon(
            id = "cyberflix",
            resources = listOf("catalog"),
            catalogPlacement = ADDON_PLACEMENT_BOTH
        )
        assertTrue(bothAddon.showCatalogsOnHome)
        assertTrue(bothAddon.showCatalogsOnDiscover)

        val streamOnly = StremioAddon(
            id = "torrentio",
            resources = listOf("stream"),
            catalogPlacement = ADDON_PLACEMENT_DISCOVER
        )
        assertFalse(streamOnly.supportsCatalogResource)
        assertEquals(ADDON_PLACEMENT_HOME, normalizeAddonPlacement("unexpected"))
        assertEquals(ADDON_PLACEMENT_HOME, normalizeAddonPlacement(null))
    }

    @Test
    fun addonsScreen_showsPlacementChipsOnlyForCatalogAddonsAndPersistsSelection() {
        val profile = UserProfile(id = "p1", name = "Living Room")
        val catalogAddon = StremioAddon(
            id = "streaming_cat",
            addonKey = "com.example.streaming",
            name = "Streaming Catalogs",
            manifestUrl = "https://catalog.example.com/manifest.json",
            resources = listOf("catalog"),
            enabled = true,
            assignedProfileIds = listOf("p1"),
            catalogPlacement = ADDON_PLACEMENT_HOME
        )
        val streamAddon = StremioAddon(
            id = "torrentio",
            addonKey = "com.stremio.torrentio",
            name = "Torrentio",
            manifestUrl = "https://torrentio.example.com/manifest.json",
            resources = listOf("stream"),
            enabled = true
        )

        var updatedAddonId: String? = null
        var updatedEnabled: Boolean? = null
        var updatedProfiles: List<String>? = null
        var updatedPlacement: String? = null

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    AddonsAndSourcesScreen(
                        activeProfile = profile,
                        allProfiles = listOf(profile),
                        addonsState = UiState.Success(listOf(catalogAddon, streamAddon)),
                        iptvSourcesState = UiState.Success(emptyList()),
                        isBusy = false,
                        onInstallAddon = { _, _, _ -> },
                        onUpdateAddonVisibility = { addon, enabled, profiles, placement ->
                            updatedAddonId = addon.id
                            updatedEnabled = enabled
                            updatedProfiles = profiles
                            updatedPlacement = placement
                        },
                        onDeleteAddon = {},
                        onSaveIptvSource = { _, _, _, _, _, _, _, _, _ -> },
                        onToggleIptvSource = { _, _ -> },
                        onDeleteIptvSource = {},
                        onOpenWebPortal = { _, _ -> },
                        onRefreshAll = {},
                        onSwitchProfile = {},
                        onSignOut = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("addon_placement_streaming_cat_home").assertIsDisplayed()
        composeRule.onNodeWithTag("addon_placement_streaming_cat_discover").assertIsDisplayed()
        composeRule.onNodeWithTag("addon_placement_streaming_cat_both").assertIsDisplayed()

        // Stream-only add-on should NOT display catalog placement chips
        composeRule.onNodeWithTag("addon_placement_torrentio_discover").assertDoesNotExist()

        // Selecting Discover updates placement while preserving enabled & profile scope
        composeRule.onNodeWithTag("addon_placement_streaming_cat_discover").performClick()
        assertEquals("streaming_cat", updatedAddonId)
        assertEquals(true, updatedEnabled)
        assertEquals(listOf("p1"), updatedProfiles)
        assertEquals(ADDON_PLACEMENT_DISCOVER, updatedPlacement)
    }

    @Test
    fun discoverScreen_displaysDiscoverAddonsInGridAndFiltersByCatalogChipAndMediaType() {
        val netflixRow = CatalogRow(
            key = "streaming_movie_netflix",
            title = "Netflix Movies",
            addonName = "Streaming Catalogs",
            mediaType = "movie",
            items = listOf(
                StremioMetaPreview(id = "tt_nf_1", type = "movie", name = "Glass Onion"),
                StremioMetaPreview(id = "tt_nf_2", type = "movie", name = "Extraction")
            )
        )
        val hboRow = CatalogRow(
            key = "streaming_series_hbo",
            title = "HBO Series",
            addonName = "Streaming Catalogs",
            mediaType = "series",
            items = listOf(
                StremioMetaPreview(id = "tt_hbo_1", type = "series", name = "The Last of Us")
            )
        )

        var openedMediaId: String? = null

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    DiscoverScreen(
                        searchResultsState = UiState.Success(emptyList()),
                        iptvState = UiState.Success(
                            IptvCatalogData(categories = emptyList(), channels = emptyList())
                        ),
                        discoverCatalogsState = UiState.Success(listOf(netflixRow, hboRow)),
                        onSearch = {},
                        onDiscover = { _, _ -> },
                        onOpenMedia = { id, _, _, _ -> openedMediaId = id },
                        onPlayLiveChannel = {}
                    )
                }
            }
        }

        // Catalog chips + full poster grid appear immediately without needing a search query
        composeRule.onNodeWithTag("discover_search_starter").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_catalog_chips_row").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_catalog_chip_all").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_catalog_chip_streaming_movie_netflix").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_catalog_chip_streaming_series_hbo").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_nf_1").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_hbo_1").assertIsDisplayed()

        // Selecting a single Discover catalog filters the grid to that catalog's titles
        composeRule.onNodeWithTag("discover_catalog_chip_streaming_series_hbo").performClick()
        composeRule.onNodeWithTag("discover_poster_tt_hbo_1").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_nf_1").assertDoesNotExist()

        // Switching back to All Catalogs and filtering by Movies shows only movies
        composeRule.onNodeWithTag("discover_catalog_chip_all").performClick()
        composeRule.onNodeWithTag("discover_filter_movies").performClick()
        composeRule.onNodeWithTag("discover_poster_tt_nf_1").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_hbo_1").assertDoesNotExist()

        // Clicking a poster opens Media Detail
        composeRule.onNodeWithTag("discover_poster_tt_nf_1").performClick()
        assertEquals("tt_nf_1", openedMediaId)
    }

    @Test
    fun discoverScreen_mergesBlackoutMoviesAndSeriesIntoHybridQuickPickBarAndModal() {
        val all29Rows = com.example.data.remote.BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS.map { def ->
            CatalogRow(
                key = "org_blackout_originals_builtin_${def.type}_${def.id}",
                title = def.name ?: def.id,
                addonName = com.example.data.remote.BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
                mediaType = def.type,
                items = listOf(
                    StremioMetaPreview(
                        id = "tt_${def.id}",
                        type = def.type,
                        name = "${def.name ?: def.id} Title"
                    )
                )
            )
        }

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    DiscoverScreen(
                        searchResultsState = UiState.Success(emptyList()),
                        iptvState = UiState.Success(
                            IptvCatalogData(categories = emptyList(), channels = emptyList())
                        ),
                        discoverCatalogsState = UiState.Success(all29Rows),
                        onSearch = {},
                        onDiscover = { _, _ -> },
                        onOpenMedia = { _, _, _, _ -> },
                        onPlayLiveChannel = {}
                    )
                }
            }
        }

        // Hybrid bar shows All, More Networks (16), and pinned quick-pick networks right up front
        composeRule.onNodeWithTag("discover_catalog_chip_all").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_more_networks_button").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_catalog_chip_bo_group_netflix").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_catalog_chip_bo_group_hbo_max").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_catalog_chip_bo_group_disney_plus").assertIsDisplayed()

        // Overflow networks like Peacock are tucked inside the modal rather than bloating the bar
        composeRule.onNodeWithTag("discover_catalog_chip_bo_group_peacock").assertDoesNotExist()

        // Clicking merged Netflix chip shows BOTH Netflix Movies and Netflix Series under All
        composeRule.onNodeWithTag("discover_catalog_chip_bo_group_netflix").performClick()
        composeRule.onNodeWithTag("discover_poster_tt_bo_net_netflix_movie").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_bo_net_netflix_series").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_bo_net_hbo_max_movie").assertDoesNotExist()

        // Switching top toggle to Movies filters the merged Netflix group to movies only
        composeRule.onNodeWithTag("discover_filter_movies").performClick()
        composeRule.onNodeWithTag("discover_poster_tt_bo_net_netflix_movie").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_bo_net_netflix_series").assertDoesNotExist()

        // Open More Networks modal and select series-only Starz while Movies filter was active
        // -> should auto-reset filter so Starz series appears cleanly and Starz chip pins to the bar
        composeRule.onNodeWithTag("discover_more_networks_button").performClick()
        composeRule.onNodeWithTag("discover_catalog_picker_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_catalog_modal_bo_group_starz").performClick()

        composeRule.onNodeWithTag("discover_catalog_picker_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_catalog_chip_bo_group_starz").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_poster_tt_bo_net_starz_series").assertIsDisplayed()
    }
}
