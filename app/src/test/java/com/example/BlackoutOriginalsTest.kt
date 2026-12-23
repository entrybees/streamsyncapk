package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.ADDON_PLACEMENT_BOTH
import com.example.data.model.ADDON_PLACEMENT_DISCOVER
import com.example.data.model.StremioAddon
import com.example.data.model.UserProfile
import com.example.data.remote.BlackoutOriginalsCatalogRegistry
import com.example.data.remote.BlackoutOriginalsCategory
import com.example.data.remote.BlackoutOriginalsTypeFilter
import com.example.ui.components.LocalIsTv
import com.example.ui.screens.AddonsAndSourcesScreen
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.IptvCatalogData
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.planHomeCatalogs
import kotlinx.coroutines.flow.first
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
class BlackoutOriginalsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun registry_matchesManifestGroupsAndCatalogsAndRoundTripsSelection() {
        val curatedCount = BlackoutOriginalsCatalogRegistry.ALL_GROUPS.count {
            it.category == BlackoutOriginalsCategory.CURATED
        }
        val networkCount = BlackoutOriginalsCatalogRegistry.ALL_GROUPS.count {
            it.category == BlackoutOriginalsCategory.NETWORK
        }
        assertEquals(3, curatedCount)
        assertEquals(13, networkCount)
        assertEquals(16, BlackoutOriginalsCatalogRegistry.ALL_GROUPS.size)
        assertEquals(29, BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS.size)
        assertEquals(29, BlackoutOriginalsCatalogRegistry.ALL_CATALOG_IDS.distinct().size)

        // All groups + BOTH encodes compactly as emptyList()
        val allEncoded = BlackoutOriginalsCatalogRegistry.resolveEnabledCatalogIds(
            selectedGroupIds = BlackoutOriginalsCatalogRegistry.ALL_GROUP_IDS,
            typeFilter = BlackoutOriginalsTypeFilter.BOTH
        )
        assertTrue(allEncoded.isEmpty())
        assertEquals(
            BlackoutOriginalsCatalogRegistry.ALL_GROUP_IDS,
            BlackoutOriginalsCatalogRegistry.extractSelectedGroupIds(allEncoded)
        )
        assertEquals(
            BlackoutOriginalsTypeFilter.BOTH,
            BlackoutOriginalsCatalogRegistry.extractTypeFilter(allEncoded)
        )

        // Specific subset + SERIES filter round-trips cleanly
        val subsetSeries = BlackoutOriginalsCatalogRegistry.resolveEnabledCatalogIds(
            selectedGroupIds = setOf("netflix", "hbo_max", "starz"),
            typeFilter = BlackoutOriginalsTypeFilter.SERIES
        )
        assertEquals(
            listOf("bo_net_netflix_series", "bo_net_hbo_max_series", "bo_net_starz_series"),
            subsetSeries
        )
        assertEquals(
            setOf("netflix", "hbo_max", "starz"),
            BlackoutOriginalsCatalogRegistry.extractSelectedGroupIds(subsetSeries)
        )
        assertEquals(
            BlackoutOriginalsTypeFilter.SERIES,
            BlackoutOriginalsCatalogRegistry.extractTypeFilter(subsetSeries)
        )

        // Series-only network with MOVIES filter resolves to empty
        val starzMoviesOnly = BlackoutOriginalsCatalogRegistry.resolveEnabledCatalogIds(
            selectedGroupIds = setOf("starz"),
            typeFilter = BlackoutOriginalsTypeFilter.MOVIES
        )
        assertTrue(starzMoviesOnly.isEmpty())
    }

    @Test
    fun isBuiltInAddon_recognizesBuiltInKeyManifestIdAndPrivateUrl() {
        val builtIn = StremioAddon(
            id = "bo1",
            addonKey = BlackoutOriginalsCatalogRegistry.ADDON_KEY,
            manifestUrl = BlackoutOriginalsCatalogRegistry.MANIFEST_URL
        )
        val legacyPasted = StremioAddon(
            id = "bo2",
            addonKey = "org.blackout.originals.cfg_afa373b2",
            manifestUrl = "https://blackout-ai-originals-181964700426.us-east1.run.app/addon/abc/manifest.json"
        )
        val cinemeta = StremioAddon(
            id = "cm",
            addonKey = "com.linvo.cinemeta",
            manifestUrl = "https://v3-cinemeta.strem.io/manifest.json"
        )

        assertTrue(builtIn.isBuiltInBlackoutOriginals)
        assertTrue(legacyPasted.isBuiltInBlackoutOriginals)
        assertFalse(cinemeta.isBuiltInBlackoutOriginals)
    }

    @Test
    fun planHomeCatalogs_filtersByEnabledCatalogIdsAndSupportsAll29InDiscover() {
        val filteredAddon = StremioAddon(
            id = "bo_filtered",
            addonKey = BlackoutOriginalsCatalogRegistry.ADDON_KEY,
            name = BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
            manifestUrl = BlackoutOriginalsCatalogRegistry.MANIFEST_URL,
            resources = listOf("catalog"),
            enabled = true,
            catalogPlacement = ADDON_PLACEMENT_DISCOVER,
            enabledCatalogIds = listOf("bo_net_netflix_series", "bo_net_apple_tv_plus_movie")
        )

        val plannedFiltered = planHomeCatalogs(
            addonDefs = listOf(filteredAddon to BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS),
            maxAddons = 8,
            maxPerAddon = 35,
            maxTotal = 48
        )
        assertEquals(
            listOf("bo_net_netflix_series", "bo_net_apple_tv_plus_movie"),
            plannedFiltered.map { it.def.id }
        )

        val allEnabledAddon = filteredAddon.copy(id = "bo_all", enabledCatalogIds = emptyList())
        val plannedAll = planHomeCatalogs(
            addonDefs = listOf(allEnabledAddon to BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS),
            maxAddons = 8,
            maxPerAddon = 35,
            maxTotal = 48
        )
        assertEquals(29, plannedAll.size)
    }

    @Test
    fun addonsScreen_builtInCardHidesPrivateUrlAndPickerSavesSelection() {
        val profile = UserProfile(id = "p1", name = "Living Room")
        val existingBuiltIn = StremioAddon(
            id = "bo_doc",
            addonKey = BlackoutOriginalsCatalogRegistry.ADDON_KEY,
            name = BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
            manifestUrl = BlackoutOriginalsCatalogRegistry.MANIFEST_URL,
            resources = listOf("catalog"),
            enabled = true,
            assignedProfileIds = listOf("p1"),
            catalogPlacement = ADDON_PLACEMENT_DISCOVER,
            enabledCatalogIds = listOf("bo_net_netflix_movie", "bo_net_netflix_series")
        )

        var savedEnabled: Boolean? = null
        var savedPlacement: String? = null
        var savedCatalogIds: List<String>? = null

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    AddonsAndSourcesScreen(
                        activeProfile = profile,
                        allProfiles = listOf(profile),
                        addonsState = UiState.Success(listOf(existingBuiltIn)),
                        iptvSourcesState = UiState.Success(emptyList()),
                        isBusy = false,
                        onInstallAddon = { _, _, _ -> },
                        onUpdateAddonVisibility = { _, _, _, _ -> },
                        onDeleteAddon = {},
                        onSaveIptvSource = { _, _, _, _, _, _, _, _, _ -> },
                        onToggleIptvSource = { _, _ -> },
                        onDeleteIptvSource = {},
                        onOpenWebPortal = { _, _ -> },
                        onRefreshAll = {},
                        onSwitchProfile = {},
                        onSignOut = {},
                        onConfigureBlackoutOriginals = { _, enabled, _, placement, catalogIds ->
                            savedEnabled = enabled
                            savedPlacement = placement
                            savedCatalogIds = catalogIds
                        },
                        isLocalMode = false
                    )
                }
            }
        }

        // Built-in card renders, never shows raw Cloud Run URL, and no duplicate generic card exists
        composeRule.onNodeWithTag("blackout_originals_card").assertIsDisplayed()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("run.app", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("shzE8Cn", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("blackout-ai-originals", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size
        )

        // Open picker dialog
        composeRule.onNodeWithTag("blackout_originals_configure_button").performClick()
        composeRule.onNodeWithTag("blackout_originals_dialog").assertIsDisplayed()

        // Clear all, select only series-only Starz + Movies Only -> Save button must be disabled
        composeRule.onNodeWithTag("bo_preset_clear").performClick()
        composeRule.onNodeWithTag("bo_type_movies").performClick()
        composeRule.onNodeWithTag("bo_group_starz").performScrollTo().performClick()
        composeRule.onNodeWithTag("bo_save_button").assertIsNotEnabled()

        // Switch to Series Only and add Netflix + Both placement -> Save button enabled & persists exact IDs
        composeRule.onNodeWithTag("bo_type_series").performScrollTo().performClick()
        composeRule.onNodeWithTag("bo_group_netflix").performScrollTo().performClick()
        composeRule.onNodeWithTag("bo_dialog_placement_both").performScrollTo().performClick()
        composeRule.onNodeWithTag("bo_save_button").assertIsEnabled().performClick()

        assertEquals(true, savedEnabled)
        assertEquals(ADDON_PLACEMENT_BOTH, savedPlacement)
        assertEquals(
            listOf("bo_net_netflix_series", "bo_net_starz_series"),
            savedCatalogIds
        )
    }

    @Test
    fun kidsMode_recognizesNetflixKidsCatalogsAndIncludesInPopularPreset() {
        assertTrue(
            BlackoutOriginalsCatalogRegistry.POPULAR_GROUP_IDS.contains("netflix_kids")
        )

        val movieDef = BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS.first {
            it.id == "bo_net_netflix_kids_movie"
        }
        val seriesDef = BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS.first {
            it.id == "bo_net_netflix_kids_series"
        }
        val unnamedMovieDef = movieDef.copy(name = null)

        assertTrue(com.example.data.remote.KidsContentFilter.isKidsFriendlyCatalog(movieDef))
        assertTrue(com.example.data.remote.KidsContentFilter.isExplicitKidsCatalog(movieDef))
        assertTrue(com.example.data.remote.KidsContentFilter.isDedicatedKidsCatalog(movieDef))

        assertTrue(com.example.data.remote.KidsContentFilter.isKidsFriendlyCatalog(seriesDef))
        assertTrue(com.example.data.remote.KidsContentFilter.isExplicitKidsCatalog(seriesDef))
        assertTrue(com.example.data.remote.KidsContentFilter.isDedicatedKidsCatalog(seriesDef))

        // Underscore-delimited catalog ID must match even when manifest omits display name
        assertTrue(com.example.data.remote.KidsContentFilter.isExplicitKidsCatalog(unnamedMovieDef))
        assertTrue(com.example.data.remote.KidsContentFilter.isDedicatedKidsCatalog(unnamedMovieDef))
    }

    @Test
    fun kidsMode_allowsSafeNetflixKidsItemsWhileBlockingMatureContent() {
        val safeItems = listOf(
            com.example.data.model.StremioMetaPreview(
                id = "tt9165438",
                type = "series",
                name = "Gabby's Dollhouse",
                genres = listOf("Kids", "Comedy", "Animation", "Sci-Fi & Fantasy")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt10687202",
                type = "series",
                name = "Go, Dog. Go!",
                genres = listOf("Animation", "Kids")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt14413964",
                type = "movie",
                name = "Steps",
                genres = listOf("Animation", "Family", "Comedy", "Adventure", "Fantasy")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt1004",
                type = "movie",
                name = "Leo",
                genres = listOf("Animation")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt8610082",
                type = "series",
                name = "Monsters at Work",
                genres = listOf("Family", "Comedy", "Animation")
            )
        )

        safeItems.forEach { item ->
            assertTrue(
                "Expected safe Kids/Family title '${item.name}' to pass",
                com.example.data.remote.KidsContentFilter.isKidFriendlyMedia(
                    item = item,
                    fromExplicitFamilyCatalog = true,
                    fromDedicatedKidsCatalog = true
                )
            )
        }

        val blockedItems = listOf(
            com.example.data.model.StremioMetaPreview(
                id = "tt4786824",
                type = "series",
                name = "The Crown",
                genres = listOf("Drama")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt2085059",
                type = "series",
                name = "Black Mirror",
                genres = listOf("Sci-Fi & Fantasy", "Drama", "Mystery")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt3322312",
                type = "series",
                name = "Daredevil",
                genres = listOf("Crime", "Drama", "Action & Adventure")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt8740790",
                type = "series",
                name = "Bridgerton",
                genres = listOf("Drama")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt5180504",
                type = "series",
                name = "The Witcher",
                genres = listOf("Sci-Fi & Fantasy", "Action & Adventure")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt0367279",
                type = "series",
                name = "Arrested Development",
                genres = listOf("Comedy")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt15791630",
                type = "series",
                name = "The Kardashians",
                genres = listOf("Reality")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt2001",
                type = "series",
                name = "Mature Cartoon",
                genres = listOf("Animation", "Comedy"),
                certification = "TV-MA"
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt2003",
                type = "movie",
                name = "Scary Night",
                genres = listOf("Horror", "Animation")
            ),
            com.example.data.model.StremioMetaPreview(
                id = "tt4574334",
                type = "series",
                name = "Stranger Things",
                genres = listOf("Action & Adventure", "Mystery", "Sci-Fi & Fantasy")
            )
        )

        blockedItems.forEach { item ->
            assertFalse(
                "Expected adult/mislabeled title '${item.name}' to stay blocked even in dedicated Kids catalog",
                com.example.data.remote.KidsContentFilter.isKidFriendlyMedia(
                    item = item,
                    fromExplicitFamilyCatalog = true,
                    fromDedicatedKidsCatalog = true
                )
            )
        }
    }

    @Test
    fun legacyBlackoutOriginalsAddon_resolvesBaseUrlToCanonicalEndpoint() {
        val legacyAddon = StremioAddon(
            id = "bo_legacy",
            addonKey = "org.blackout.originals.cfg_old",
            name = "Blackout Originals",
            manifestUrl = "https://blackout-ai-originals-181964700426.us-east1.run.app/addon/nezvLa_LyiGoGw-dzRU83DSJYTJOLvpdfZJ4CIw3VUc/manifest.json"
        )
        val expectedBase = BlackoutOriginalsCatalogRegistry.MANIFEST_URL
            .removeSuffix("manifest.json")
            .trimEnd('/')

        assertTrue(legacyAddon.isBuiltInBlackoutOriginals)
        assertEquals(expectedBase, legacyAddon.baseUrl)
    }

    @Test
    fun defaultSeeding_enablesBlackoutOriginalsInDiscoverWithAll29CatalogsAndRespectsDisable() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = com.example.data.repository.LocalHouseholdRepository(context)
        kotlinx.coroutines.runBlocking {
            repo.ensureHouseholdInitialized("local_user", "Test Household", "")
            val addons = repo.observeAddons("local_user").first()
            val blackout = addons.firstOrNull { it.isBuiltInBlackoutOriginals }
            assertTrue("Blackout Originals should be seeded by default", blackout != null)
            assertTrue("Blackout Originals should be enabled by default", blackout!!.enabled)
            assertEquals(ADDON_PLACEMENT_DISCOVER, blackout.normalizedCatalogPlacement)
            assertTrue("All 16 networks & lists (29 catalogs) should be enabled via empty list", blackout.enabledCatalogIds.isEmpty())
            assertEquals(
                "All 16 networks & lists (29 catalogs)",
                BlackoutOriginalsCatalogRegistry.formatSelectionSummary(blackout.enabledCatalogIds)
            )

            // User disables Blackout Originals -> re-running init must preserve disabled state
            repo.updateAddonVisibility(
                userId = "local_user",
                addonId = blackout.id,
                enabled = false,
                assignedProfileIds = blackout.assignedProfileIds,
                catalogPlacement = blackout.normalizedCatalogPlacement,
                enabledCatalogIds = blackout.enabledCatalogIds
            )
            repo.ensureHouseholdInitialized("local_user", "Test Household", "")
            val updated = repo.observeAddons("local_user").first()
                .first { it.isBuiltInBlackoutOriginals }
            assertFalse("Re-initialization must not re-enable user-paused Blackout Originals", updated.enabled)
        }
    }

    @Test
    fun googleTvAddonsScreen_isCompactAndInteractiveWithTvControls() {
        val profile = UserProfile(id = "p1", name = "Living Room")
        val blackout = StremioAddon(
            id = "bo_doc",
            addonKey = BlackoutOriginalsCatalogRegistry.ADDON_KEY,
            name = BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
            manifestUrl = BlackoutOriginalsCatalogRegistry.MANIFEST_URL,
            resources = listOf("catalog"),
            enabled = true,
            assignedProfileIds = emptyList(),
            catalogPlacement = ADDON_PLACEMENT_DISCOVER,
            enabledCatalogIds = emptyList()
        )
        val cinemeta = StremioAddon(
            id = "cinemeta",
            addonKey = "com.linvo.cinemeta",
            name = "Cinemeta",
            description = "Official catalog for movies and series",
            manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
            resources = listOf("catalog", "meta"),
            enabled = true,
            assignedProfileIds = emptyList(),
            catalogPlacement = com.example.data.model.ADDON_PLACEMENT_HOME
        )

        var blackoutToggledTo: Boolean? = null
        var cinemetaPlacementUpdatedTo: String? = null

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    AddonsAndSourcesScreen(
                        activeProfile = profile,
                        allProfiles = listOf(profile),
                        addonsState = UiState.Success(listOf(blackout, cinemeta)),
                        iptvSourcesState = UiState.Success(emptyList()),
                        isBusy = false,
                        onInstallAddon = { _, _, _ -> },
                        onUpdateAddonVisibility = { addon, _, _, placement ->
                            if (addon.id == "cinemeta") cinemetaPlacementUpdatedTo = placement
                        },
                        onDeleteAddon = {},
                        onSaveIptvSource = { _, _, _, _, _, _, _, _, _ -> },
                        onToggleIptvSource = { _, _ -> },
                        onDeleteIptvSource = {},
                        onOpenWebPortal = { _, _ -> },
                        onRefreshAll = {},
                        onSwitchProfile = {},
                        onSignOut = {},
                        onConfigureBlackoutOriginals = { _, enabled, _, _, _ ->
                            blackoutToggledTo = enabled
                        },
                        isLocalMode = false
                    )
                }
            }
        }

        val density = composeRule.density
        val blackoutBounds = composeRule.onNodeWithTag("blackout_originals_card")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val cinemetaBounds = composeRule.onNodeWithTag("addon_card_cinemeta")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot

        val blackoutHeightDp = with(density) { blackoutBounds.height.toDp().value }
        val cinemetaHeightDp = with(density) { cinemetaBounds.height.toDp().value }

        assertTrue(
            "Expected compact TV Blackout Originals card (< 145dp), was ${blackoutHeightDp}dp",
            blackoutHeightDp < 145f
        )
        assertTrue(
            "Expected compact TV AddonCard (< 130dp), was ${cinemetaHeightDp}dp",
            cinemetaHeightDp < 130f
        )

        // Verify TvCompactTogglePill and compact TvFilterChip interactions
        composeRule.onNodeWithTag("blackout_originals_toggle").performClick()
        assertEquals(false, blackoutToggledTo)

        composeRule.onNodeWithTag("addon_placement_cinemeta_discover").performClick()
        assertEquals(ADDON_PLACEMENT_DISCOVER, cinemetaPlacementUpdatedTo)
    }
}
