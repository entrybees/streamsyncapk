package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class HouseholdUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val name: String = "",
    val avatarColorHex: String = "#38BDF8",
    val avatarIcon: String = "movie",
    val pinHash: String = "",
    val kidsMode: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasPin: Boolean get() = pinHash.length == 64
}

@Keep
@IgnoreExtraProperties
data class WatchHistoryEntry(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val mediaType: String = "movie",
    val title: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val episodeId: String = "",
    val episodeTitle: String = "",
    val seasonNumber: Long = 0L,
    val episodeNumber: Long = 0L,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    val watchedEpisodeIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val isMovieWatched: Boolean
        get() = mediaType == "movie" && (completed || progressFraction >= WATCHED_THRESHOLD)

    fun isEpisodeWatched(targetEpisodeId: String): Boolean {
        if (targetEpisodeId.isBlank()) return false
        if (watchedEpisodeIds.contains(targetEpisodeId)) return true
        return episodeId == targetEpisodeId && (completed || progressFraction >= WATCHED_THRESHOLD)
    }

    companion object {
        const val WATCHED_THRESHOLD = 0.85f
    }
}

@Keep
@IgnoreExtraProperties
data class WatchlistEntry(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val mediaType: String = "movie",
    val title: String = "",
    val posterUrl: String = "",
    val releaseYear: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IptvFavorite(
    @DocumentId val id: String = "",
    val channelKey: String = "",
    val sourceId: String = "",
    val channelName: String = "",
    val logoUrl: String = "",
    val streamUrl: String = "",
    val groupTitle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

const val ADDON_PLACEMENT_HOME = "home"
const val ADDON_PLACEMENT_DISCOVER = "discover"
const val ADDON_PLACEMENT_BOTH = "both"

fun normalizeAddonPlacement(raw: String?): String = when (raw?.trim()?.lowercase()) {
    ADDON_PLACEMENT_DISCOVER -> ADDON_PLACEMENT_DISCOVER
    ADDON_PLACEMENT_BOTH -> ADDON_PLACEMENT_BOTH
    else -> ADDON_PLACEMENT_HOME
}

@Keep
@IgnoreExtraProperties
data class StremioAddon(
    @DocumentId val id: String = "",
    val addonKey: String = "",
    val name: String = "",
    val manifestUrl: String = "",
    val description: String = "",
    val logoUrl: String = "",
    val types: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    val enabled: Boolean = true,
    val assignedProfileIds: List<String> = emptyList(),
    val catalogPlacement: String = ADDON_PLACEMENT_HOME,
    val enabledCatalogIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isVisibleForProfile(profileId: String): Boolean {
        return enabled && (assignedProfileIds.isEmpty() || assignedProfileIds.contains(profileId))
    }

    fun allowsCatalog(catalogId: String): Boolean {
        return enabledCatalogIds.isEmpty() ||
            enabledCatalogIds.any { it.equals(catalogId, ignoreCase = true) }
    }

    val isBuiltInBlackoutOriginals: Boolean
        get() = com.example.data.remote.BlackoutOriginalsCatalogRegistry.isBuiltInAddon(this)

    val normalizedCatalogPlacement: String
        get() = normalizeAddonPlacement(catalogPlacement)

    val supportsCatalogResource: Boolean
        get() = resources.isEmpty() || resources.contains("catalog")

    val showCatalogsOnHome: Boolean
        get() = normalizedCatalogPlacement != ADDON_PLACEMENT_DISCOVER

    val showCatalogsOnDiscover: Boolean
        get() = normalizedCatalogPlacement == ADDON_PLACEMENT_DISCOVER ||
            normalizedCatalogPlacement == ADDON_PLACEMENT_BOTH

    val baseUrl: String
        get() {
            val effectiveManifest = if (isBuiltInBlackoutOriginals) {
                com.example.data.remote.BlackoutOriginalsCatalogRegistry.MANIFEST_URL
            } else {
                manifestUrl
            }
            return effectiveManifest.trim().removeSuffix("manifest.json").trimEnd('/')
        }
}

@Keep
@IgnoreExtraProperties
data class IptvSource(
    @DocumentId val id: String = "",
    val name: String = "",
    val sourceType: String = "xtream",
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val epgUrl: String = "",
    val serviceId: String = "",
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isWebPortal: Boolean
        get() = sourceType == "web"

    val isBlackout: Boolean
        get() = sourceType == "blackout"
}
