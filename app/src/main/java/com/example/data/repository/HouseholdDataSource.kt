package com.example.data.repository

import com.example.data.model.AccountAutoPlayDefaults
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.model.IptvSource
import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioAddon
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchlistEntry
import kotlinx.coroutines.flow.Flow

interface HouseholdDataSource {
    suspend fun ensureHouseholdInitialized(
        userId: String,
        displayName: String,
        email: String
    ): Result<Unit>

    fun observeProfiles(userId: String): Flow<List<UserProfile>>
    fun observeWatchHistory(userId: String, profileId: String): Flow<List<WatchHistoryEntry>>
    fun observeWatchlist(userId: String, profileId: String): Flow<List<WatchlistEntry>>
    fun observeIptvFavorites(userId: String, profileId: String): Flow<List<IptvFavorite>>
    fun observeAddons(userId: String): Flow<List<StremioAddon>>
    fun observeIptvSources(userId: String): Flow<List<IptvSource>>

    suspend fun saveProfile(
        userId: String,
        existingProfileId: String?,
        name: String,
        avatarColorHex: String,
        avatarIcon: String,
        rawPin: String,
        clearPin: Boolean,
        existingPinHash: String,
        kidsMode: Boolean
    ): Result<String>

    suspend fun deleteProfile(userId: String, profileId: String): Result<Unit>

    suspend fun upsertWatchHistory(
        userId: String,
        profileId: String,
        request: PlaybackRequest,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit>

    suspend fun toggleWatchedStatus(
        userId: String,
        profileId: String,
        mediaId: String,
        mediaType: String,
        title: String,
        posterUrl: String,
        backdropUrl: String,
        episodeId: String,
        episodeTitle: String,
        seasonNumber: Int,
        episodeNumber: Int,
        markAsWatched: Boolean
    ): Result<Unit>

    suspend fun removeWatchHistory(userId: String, profileId: String, itemId: String): Result<Unit>

    suspend fun toggleWatchlist(
        userId: String,
        profileId: String,
        mediaId: String,
        mediaType: String,
        title: String,
        posterUrl: String,
        releaseYear: String,
        currentlyInList: Boolean
    ): Result<Unit>

    suspend fun toggleIptvFavorite(
        userId: String,
        profileId: String,
        channel: IptvChannel,
        currentlyFavorite: Boolean
    ): Result<Unit>

    suspend fun saveAddon(
        userId: String,
        addonKey: String,
        name: String,
        manifestUrl: String,
        description: String,
        logoUrl: String,
        types: List<String>,
        resources: List<String>,
        assignedProfileIds: List<String>,
        catalogPlacement: String = com.example.data.model.ADDON_PLACEMENT_HOME,
        enabledCatalogIds: List<String> = emptyList()
    ): Result<Unit>

    suspend fun updateAddonVisibility(
        userId: String,
        addonId: String,
        enabled: Boolean,
        assignedProfileIds: List<String>,
        catalogPlacement: String = com.example.data.model.ADDON_PLACEMENT_HOME,
        enabledCatalogIds: List<String> = emptyList()
    ): Result<Unit>

    suspend fun deleteAddon(userId: String, addonId: String): Result<Unit>

    suspend fun saveIptvSource(
        userId: String,
        existingId: String?,
        name: String,
        sourceType: String,
        serverUrl: String,
        username: String,
        password: String,
        m3uUrl: String,
        epgUrl: String,
        serviceId: String = ""
    ): Result<Unit>

    suspend fun toggleIptvSource(userId: String, sourceId: String, enabled: Boolean): Result<Unit>
    suspend fun deleteIptvSource(userId: String, sourceId: String): Result<Unit>

    fun observeAccountAutoPlayDefaults(userId: String): Flow<AccountAutoPlayDefaults?>
    fun observeDevices(userId: String): Flow<List<DevicePlaybackProfile>>
    suspend fun saveAccountAutoPlayDefaults(userId: String, config: AutoPlayConfig): Result<Unit>
    suspend fun upsertDeviceProfile(userId: String, profile: DevicePlaybackProfile): Result<Unit>
    suspend fun renameDevice(userId: String, deviceId: String, newName: String): Result<Unit>
    suspend fun deleteDeviceProfile(userId: String, deviceId: String): Result<Unit>
}
