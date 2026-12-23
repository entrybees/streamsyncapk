package com.example.data.remote

import com.example.data.model.StremioAddon
import com.example.data.model.StremioCatalogDef

enum class BlackoutOriginalsCategory {
    CURATED,
    NETWORK
}

enum class BlackoutOriginalsTypeFilter(val label: String) {
    BOTH("Movies & Series"),
    MOVIES("Movies Only"),
    SERIES("Series Only")
}

data class BlackoutOriginalsGroup(
    val id: String,
    val label: String,
    val category: BlackoutOriginalsCategory,
    val movieCatalogId: String? = null,
    val movieCatalogName: String? = null,
    val seriesCatalogId: String? = null,
    val seriesCatalogName: String? = null
) {
    fun catalogDefs(): List<StremioCatalogDef> = buildList {
        if (movieCatalogId != null && movieCatalogName != null) {
            add(StremioCatalogDef(type = "movie", id = movieCatalogId, name = movieCatalogName))
        }
        if (seriesCatalogId != null && seriesCatalogName != null) {
            add(StremioCatalogDef(type = "series", id = seriesCatalogId, name = seriesCatalogName))
        }
    }

    fun catalogIds(typeFilter: BlackoutOriginalsTypeFilter): List<String> = buildList {
        val includeMovies = typeFilter == BlackoutOriginalsTypeFilter.BOTH ||
            typeFilter == BlackoutOriginalsTypeFilter.MOVIES
        val includeSeries = typeFilter == BlackoutOriginalsTypeFilter.BOTH ||
            typeFilter == BlackoutOriginalsTypeFilter.SERIES
        if (includeMovies && movieCatalogId != null) add(movieCatalogId)
        if (includeSeries && seriesCatalogId != null) add(seriesCatalogId)
    }

    val allCatalogIds: List<String>
        get() = listOfNotNull(movieCatalogId, seriesCatalogId)

    val isSeriesOnly: Boolean
        get() = movieCatalogId == null && seriesCatalogId != null
}

/**
 * Built-in registry for the private Blackout Originals catalog add-on.
 * Keeps the backend manifest URL internal so end-users simply pick networks & lists natively in-app.
 */
object BlackoutOriginalsCatalogRegistry {
    const val ADDON_KEY = "org.blackout.originals.builtin"
    const val DEFAULT_DOC_ID = "org_blackout_originals_builtin"
    const val DISPLAY_NAME = "Blackout Originals"
    const val DESCRIPTION = "US streaming originals by network & curated lists (powered by TMDB discovery)."
    const val MANIFEST_URL =
        "https://blackout-ai-originals-181964700426.us-east1.run.app/addon/shzE8CnRZAHjhueKbIakVT8gdfHva4aSIF-wlJ0kqgM/manifest.json"

    val ALL_GROUPS: List<BlackoutOriginalsGroup> = listOf(
        // Curated Collections
        BlackoutOriginalsGroup(
            id = "top20",
            label = "Top 20 Originals",
            category = BlackoutOriginalsCategory.CURATED,
            movieCatalogId = "bo_top20_movie",
            movieCatalogName = "Top 20 Original Movies",
            seriesCatalogId = "bo_top20_series",
            seriesCatalogName = "Top 20 Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "current",
            label = "Current Originals",
            category = BlackoutOriginalsCategory.CURATED,
            movieCatalogId = "bo_current_movie",
            movieCatalogName = "Current Original Movies",
            seriesCatalogId = "bo_current_series",
            seriesCatalogName = "Current Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "gems",
            label = "Hidden Gems",
            category = BlackoutOriginalsCategory.CURATED,
            movieCatalogId = "bo_gems_movie",
            movieCatalogName = "Hidden Gem Movies",
            seriesCatalogId = "bo_gems_series",
            seriesCatalogName = "Hidden Gem Series"
        ),
        // Streaming Networks
        BlackoutOriginalsGroup(
            id = "netflix",
            label = "Netflix",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_netflix_movie",
            movieCatalogName = "Netflix Original Movies",
            seriesCatalogId = "bo_net_netflix_series",
            seriesCatalogName = "Netflix Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "disney_plus",
            label = "Disney+",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_disney_plus_movie",
            movieCatalogName = "Disney+ Original Movies",
            seriesCatalogId = "bo_net_disney_plus_series",
            seriesCatalogName = "Disney+ Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "prime_video",
            label = "Prime Video",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_prime_video_movie",
            movieCatalogName = "Prime Video Original Movies",
            seriesCatalogId = "bo_net_prime_video_series",
            seriesCatalogName = "Prime Video Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "apple_tv_plus",
            label = "Apple TV+",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_apple_tv_plus_movie",
            movieCatalogName = "Apple TV+ Original Movies",
            seriesCatalogId = "bo_net_apple_tv_plus_series",
            seriesCatalogName = "Apple TV+ Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "hbo_max",
            label = "HBO Max",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_hbo_max_movie",
            movieCatalogName = "HBO Max Original Movies",
            seriesCatalogId = "bo_net_hbo_max_series",
            seriesCatalogName = "HBO Max Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "paramount_plus",
            label = "Paramount+",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_paramount_plus_movie",
            movieCatalogName = "Paramount+ Original Movies",
            seriesCatalogId = "bo_net_paramount_plus_series",
            seriesCatalogName = "Paramount+ Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "peacock",
            label = "Peacock",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_peacock_movie",
            movieCatalogName = "Peacock Original Movies",
            seriesCatalogId = "bo_net_peacock_series",
            seriesCatalogName = "Peacock Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "hulu",
            label = "Hulu",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_hulu_movie",
            movieCatalogName = "Hulu Original Movies",
            seriesCatalogId = "bo_net_hulu_series",
            seriesCatalogName = "Hulu Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "netflix_kids",
            label = "Netflix Kids",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_netflix_kids_movie",
            movieCatalogName = "Netflix Kids Original Movies",
            seriesCatalogId = "bo_net_netflix_kids_series",
            seriesCatalogName = "Netflix Kids Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "starz",
            label = "Starz",
            category = BlackoutOriginalsCategory.NETWORK,
            seriesCatalogId = "bo_net_starz_series",
            seriesCatalogName = "Starz Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "discovery_plus",
            label = "Discovery+",
            category = BlackoutOriginalsCategory.NETWORK,
            movieCatalogId = "bo_net_discovery_plus_movie",
            movieCatalogName = "Discovery+ Original Movies",
            seriesCatalogId = "bo_net_discovery_plus_series",
            seriesCatalogName = "Discovery+ Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "britbox",
            label = "BritBox",
            category = BlackoutOriginalsCategory.NETWORK,
            seriesCatalogId = "bo_net_britbox_series",
            seriesCatalogName = "BritBox Original Series"
        ),
        BlackoutOriginalsGroup(
            id = "acorn_tv",
            label = "Acorn TV",
            category = BlackoutOriginalsCategory.NETWORK,
            seriesCatalogId = "bo_net_acorn_tv_series",
            seriesCatalogName = "Acorn TV Original Series"
        )
    )

    val ALL_GROUP_IDS: Set<String> = ALL_GROUPS.map { it.id }.toSet()

    val POPULAR_GROUP_IDS: Set<String> = setOf(
        "top20",
        "current",
        "netflix",
        "netflix_kids",
        "hbo_max",
        "apple_tv_plus",
        "disney_plus",
        "hulu",
        "prime_video"
    )

    val KIDS_GROUP_IDS: Set<String> = setOf(
        "disney_plus",
        "netflix_kids"
    )

    val ALL_CATALOG_DEFS: List<StremioCatalogDef> = ALL_GROUPS.flatMap { it.catalogDefs() }
    val ALL_CATALOG_IDS: List<String> = ALL_CATALOG_DEFS.map { it.id }

    fun isBuiltInAddon(addon: StremioAddon): Boolean {
        return isBuiltInAddonKeyOrUrl(addon.addonKey, addon.manifestUrl)
    }

    fun isBuiltInAddonKeyOrUrl(addonKey: String?, manifestUrl: String?): Boolean {
        val key = addonKey.orEmpty()
        val url = manifestUrl.orEmpty()
        return key.equals(ADDON_KEY, ignoreCase = true) ||
            key.startsWith("org.blackout.originals", ignoreCase = true) ||
            url.contains("blackout-ai-originals", ignoreCase = true)
    }

    /**
     * Converts selected group IDs + content type filter into the persisted `enabledCatalogIds` list.
     * Returns an empty list when every single catalog is enabled (compact "All" representation).
     */
    fun resolveEnabledCatalogIds(
        selectedGroupIds: Set<String>,
        typeFilter: BlackoutOriginalsTypeFilter
    ): List<String> {
        val ids = ALL_GROUPS
            .filter { selectedGroupIds.contains(it.id) }
            .flatMap { it.catalogIds(typeFilter) }
            .distinct()
        return if (ids.size == ALL_CATALOG_IDS.size && typeFilter == BlackoutOriginalsTypeFilter.BOTH) {
            emptyList()
        } else {
            ids
        }
    }

    fun extractSelectedGroupIds(enabledCatalogIds: List<String>): Set<String> {
        if (enabledCatalogIds.isEmpty()) return ALL_GROUP_IDS
        val idSet = enabledCatalogIds.map { it.lowercase() }.toSet()
        return ALL_GROUPS
            .filter { grp -> grp.allCatalogIds.any { idSet.contains(it.lowercase()) } }
            .map { it.id }
            .toSet()
    }

    fun extractTypeFilter(enabledCatalogIds: List<String>): BlackoutOriginalsTypeFilter {
        if (enabledCatalogIds.isEmpty()) return BlackoutOriginalsTypeFilter.BOTH
        val idSet = enabledCatalogIds.map { it.lowercase() }.toSet()
        val hasMovies = ALL_GROUPS.any { it.movieCatalogId != null && idSet.contains(it.movieCatalogId.lowercase()) }
        val hasSeries = ALL_GROUPS.any { it.seriesCatalogId != null && idSet.contains(it.seriesCatalogId.lowercase()) }
        return when {
            hasMovies && !hasSeries -> BlackoutOriginalsTypeFilter.MOVIES
            !hasMovies && hasSeries -> BlackoutOriginalsTypeFilter.SERIES
            else -> BlackoutOriginalsTypeFilter.BOTH
        }
    }

    fun formatSelectionSummary(enabledCatalogIds: List<String>): String {
        if (enabledCatalogIds.isEmpty()) {
            return "All ${ALL_GROUPS.size} networks & lists (${ALL_CATALOG_IDS.size} catalogs)"
        }
        val selectedGroups = extractSelectedGroupIds(enabledCatalogIds)
        val typeFilter = extractTypeFilter(enabledCatalogIds)
        val typeSuffix = when (typeFilter) {
            BlackoutOriginalsTypeFilter.BOTH -> "Movies & Series"
            BlackoutOriginalsTypeFilter.MOVIES -> "Movies only"
            BlackoutOriginalsTypeFilter.SERIES -> "Series only"
        }
        return "${selectedGroups.size} of ${ALL_GROUPS.size} networks & lists • $typeSuffix"
    }
}
