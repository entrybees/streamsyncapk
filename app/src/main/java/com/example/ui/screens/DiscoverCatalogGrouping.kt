package com.example.ui.screens

import com.example.data.model.CatalogRow
import com.example.data.model.StremioMetaPreview
import com.example.data.remote.BlackoutOriginalsCatalogRegistry
import com.example.data.remote.BlackoutOriginalsCategory
import com.example.data.remote.BlackoutOriginalsGroup

internal enum class DiscoverCatalogSection {
    NETWORK,
    CURATED,
    ADDON
}

internal data class DiscoverCatalogGroup(
    val id: String,
    val label: String,
    val fullLabel: String,
    val section: DiscoverCatalogSection,
    val rows: List<CatalogRow>,
    val addonName: String
) {
    val hasMovies: Boolean
        get() = rows.any { it.mediaType.equals("movie", ignoreCase = true) }

    val hasSeries: Boolean
        get() = rows.any { it.mediaType.equals("series", ignoreCase = true) }

    val mediaBadge: String?
        get() = when {
            hasMovies && hasSeries -> null
            hasSeries -> "Series"
            hasMovies -> "Movies"
            else -> null
        }
}

internal data class DiscoverQuickPickPlan(
    val visibleGroups: List<DiscoverCatalogGroup>,
    val hasOverflow: Boolean,
    val totalGroupCount: Int
)

private val DefaultQuickPickGroupIds = listOf(
    "bo_group_netflix",
    "bo_group_hbo_max",
    "bo_group_disney_plus",
    "bo_group_apple_tv_plus",
    "bo_group_prime_video",
    "bo_group_hulu"
)

private val KidsQuickPickGroupIds = listOf(
    "bo_group_netflix_kids",
    "bo_group_disney_plus"
)

private fun shortChipLabelForBlackoutGroup(group: BlackoutOriginalsGroup): String {
    return when (group.id) {
        "top20" -> "Top 20"
        "current" -> "Current"
        else -> group.label
    }
}

private fun matchBlackoutGroup(row: CatalogRow): BlackoutOriginalsGroup? {
    val keyLower = row.key.lowercase()
    val titleLower = row.title.trim().lowercase()
    val isBlackoutAddon = row.addonName.equals(BlackoutOriginalsCatalogRegistry.DISPLAY_NAME, ignoreCase = true)

    return BlackoutOriginalsCatalogRegistry.ALL_GROUPS.firstOrNull { group ->
        val movieId = group.movieCatalogId?.lowercase()
        val seriesId = group.seriesCatalogId?.lowercase()
        val matchesKey = (movieId != null && (keyLower == movieId || keyLower.endsWith("_$movieId"))) ||
            (seriesId != null && (keyLower == seriesId || keyLower.endsWith("_$seriesId")))
        if (matchesKey) return@firstOrNull true

        if (!isBlackoutAddon) return@firstOrNull false
        val movieName = group.movieCatalogName?.lowercase()
        val seriesName = group.seriesCatalogName?.lowercase()
        (movieName != null && titleLower == movieName) ||
            (seriesName != null && titleLower == seriesName)
    }
}

/**
 * Merges Blackout Originals Movie + Series catalog pairs into unified network & curated groups
 * (letting the top All / Movies / TV Shows toggle handle media type filtering) while keeping
 * custom Stremio Discover add-on catalogs intact under their own section.
 */
internal fun groupDiscoverCatalogRows(rows: List<CatalogRow>): List<DiscoverCatalogGroup> {
    if (rows.isEmpty()) return emptyList()

    val blackoutBuckets = linkedMapOf<String, MutableList<CatalogRow>>()
    val otherRows = mutableListOf<CatalogRow>()

    rows.forEach { row ->
        val matched = matchBlackoutGroup(row)
        if (matched != null) {
            blackoutBuckets.getOrPut(matched.id) { mutableListOf() }.add(row)
        } else {
            otherRows.add(row)
        }
    }

    val networkGroups = mutableListOf<DiscoverCatalogGroup>()
    val curatedGroups = mutableListOf<DiscoverCatalogGroup>()

    BlackoutOriginalsCatalogRegistry.ALL_GROUPS.forEach { boGroup ->
        val groupRows = blackoutBuckets[boGroup.id].orEmpty()
        if (groupRows.isNotEmpty()) {
            val section = if (boGroup.category == BlackoutOriginalsCategory.CURATED) {
                DiscoverCatalogSection.CURATED
            } else {
                DiscoverCatalogSection.NETWORK
            }
            val entry = DiscoverCatalogGroup(
                id = "bo_group_${boGroup.id}",
                label = shortChipLabelForBlackoutGroup(boGroup),
                fullLabel = boGroup.label,
                section = section,
                rows = groupRows,
                addonName = BlackoutOriginalsCatalogRegistry.DISPLAY_NAME
            )
            if (section == DiscoverCatalogSection.NETWORK) {
                networkGroups += entry
            } else {
                curatedGroups += entry
            }
        }
    }

    val duplicateOtherTitles = otherRows
        .groupingBy { it.title.lowercase() }
        .eachCount()
        .filterValues { it > 1 }
        .keys

    val addonGroups = otherRows.map { row ->
        val label = if (duplicateOtherTitles.contains(row.title.lowercase()) && row.addonName.isNotBlank()) {
            "${row.title} • ${row.addonName}"
        } else {
            row.title
        }
        DiscoverCatalogGroup(
            id = row.key,
            label = label,
            fullLabel = label,
            section = DiscoverCatalogSection.ADDON,
            rows = listOf(row),
            addonName = row.addonName
        )
    }

    return networkGroups + curatedGroups + addonGroups
}

/**
 * Selects a compact, zero-clutter set of quick-pick chips for the Discover bar,
 * collapsing the full list behind the "More Networks" modal when there are more than
 * [maxQuickPicks] + 1 groups.
 */
internal fun planDiscoverQuickPicks(
    groups: List<DiscoverCatalogGroup>,
    selectedGroupId: String?,
    kidsMode: Boolean,
    maxQuickPicks: Int = 6
): DiscoverQuickPickPlan {
    if (groups.size <= maxQuickPicks + 1) {
        return DiscoverQuickPickPlan(
            visibleGroups = groups,
            hasOverflow = false,
            totalGroupCount = groups.size
        )
    }

    val byId = groups.associateBy { it.id }
    val priorityIds = if (kidsMode) KidsQuickPickGroupIds else DefaultQuickPickGroupIds

    val picked = mutableListOf<DiscoverCatalogGroup>()
    val pickedIds = mutableSetOf<String>()

    priorityIds.forEach { id ->
        val group = byId[id]
        if (group != null && picked.size < maxQuickPicks && pickedIds.add(group.id)) {
            picked += group
        }
    }

    // Fill any remaining quick-pick slots with other networks, then custom add-ons, then curated lists
    if (picked.size < maxQuickPicks) {
        val fillOrder = groups.filter { it.section == DiscoverCatalogSection.NETWORK } +
            groups.filter { it.section == DiscoverCatalogSection.ADDON } +
            groups.filter { it.section == DiscoverCatalogSection.CURATED }
        fillOrder.forEach { group ->
            if (picked.size < maxQuickPicks && pickedIds.add(group.id)) {
                picked += group
            }
        }
    }

    // If the user chose a group from the modal that isn't pinned in the quick-picks,
    // surface it right at the front of the quick-pick chips so their active filter is always visible.
    val visible = if (selectedGroupId != null && !pickedIds.contains(selectedGroupId)) {
        val selected = byId[selectedGroupId]
        if (selected != null) listOf(selected) + picked else picked
    } else {
        picked
    }

    return DiscoverQuickPickPlan(
        visibleGroups = visible,
        hasOverflow = true,
        totalGroupCount = groups.size
    )
}

/**
 * Round-robin interleaves items across multiple rows so merged Movie + Series groups
 * (or "All" browse mode) showcase a balanced mix right at the top of the grid.
 */
internal fun interleaveCatalogRowItems(rows: List<CatalogRow>): List<StremioMetaPreview> {
    if (rows.isEmpty()) return emptyList()
    if (rows.size == 1) {
        return rows.first().items.distinctBy { "${it.type}_${it.id}" }
    }
    val seen = hashSetOf<String>()
    val result = mutableListOf<StremioMetaPreview>()
    val maxLen = rows.maxOf { it.items.size }
    for (idx in 0 until maxLen) {
        for (row in rows) {
            if (idx < row.items.size) {
                val item = row.items[idx]
                if (seen.add("${item.type}_${item.id}")) {
                    result += item
                }
            }
        }
    }
    return result
}
