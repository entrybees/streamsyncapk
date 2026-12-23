package com.example.data.repository

import android.content.Context
import com.example.data.model.AccountAutoPlayDefaults
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.model.IptvSource
import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioAddon
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchlistEntry
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
private data class LocalHouseholdSnapshot(
    val profiles: List<LocalProfileRecord> = emptyList(),
    val watchHistory: List<LocalWatchHistoryRecord> = emptyList(),
    val watchlist: List<LocalWatchlistRecord> = emptyList(),
    val iptvFavorites: List<LocalIptvFavoriteRecord> = emptyList(),
    val addons: List<LocalAddonRecord> = emptyList(),
    val iptvSources: List<LocalIptvSourceRecord> = emptyList(),
    val accountAutoPlayDefaults: LocalAccountAutoPlayDefaultsRecord? = null,
    val devices: List<LocalDeviceProfileRecord> = emptyList(),
    val seededDefaultAddons: Boolean = false,
    val seededBlackoutOriginals: Boolean = false
)

@Serializable
private data class LocalAccountAutoPlayDefaultsRecord(
    val config: AutoPlayConfig = AutoPlayConfig(),
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
private data class LocalDeviceProfileRecord(
    val deviceId: String,
    val displayName: String,
    val deviceType: String = DeviceFormFactor.PHONE.key,
    val measuredSpeedMbps: Double = 0.0,
    val speedMeasuredAtMs: Long = 0L,
    val hardwareSummary: DeviceHardwareCapabilities = DeviceHardwareCapabilities(),
    val config: AutoPlayConfig = AutoPlayConfig(),
    val lastActiveAtMs: Long = 0L,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
private data class LocalProfileRecord(
    val id: String,
    val name: String,
    val avatarColorHex: String,
    val avatarIcon: String,
    val pinHash: String = "",
    val kidsMode: Boolean = false,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
private data class LocalWatchHistoryRecord(
    val id: String,
    val profileId: String,
    val mediaId: String,
    val mediaType: String,
    val title: String,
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
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
private data class LocalWatchlistRecord(
    val id: String,
    val profileId: String,
    val mediaId: String,
    val mediaType: String,
    val title: String,
    val posterUrl: String = "",
    val releaseYear: String = "",
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
private data class LocalIptvFavoriteRecord(
    val id: String,
    val profileId: String,
    val channelKey: String,
    val sourceId: String,
    val channelName: String,
    val logoUrl: String = "",
    val streamUrl: String,
    val groupTitle: String = "",
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
private data class LocalAddonRecord(
    val id: String,
    val addonKey: String,
    val name: String,
    val manifestUrl: String,
    val description: String = "",
    val logoUrl: String = "",
    val types: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    val enabled: Boolean = true,
    val assignedProfileIds: List<String> = emptyList(),
    val catalogPlacement: String = com.example.data.model.ADDON_PLACEMENT_HOME,
    val enabledCatalogIds: List<String> = emptyList(),
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
private data class LocalIptvSourceRecord(
    val id: String,
    val name: String,
    val sourceType: String,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val epgUrl: String = "",
    val serviceId: String = "",
    val enabled: Boolean = true,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

/**
 * Local-only persistence when the user chooses "Skip sign-in".
 * Stores household profiles, add-ons, IPTV sources, watch history, watchlists, and favorites
 * on-device in JSON without making any Firebase/Firestore calls.
 */
class LocalHouseholdRepository(
    private val storageFile: File
) : HouseholdDataSource {

    constructor(context: Context) : this(
        File(context.applicationContext.filesDir, "streamsync_local_household.json")
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()
    private val stateFlow = MutableStateFlow(loadInitialSnapshot())

    private fun loadInitialSnapshot(): LocalHouseholdSnapshot {
        return runCatching {
            if (!storageFile.exists()) {
                LocalHouseholdSnapshot()
            } else {
                val raw = storageFile.readText()
                if (raw.isBlank()) LocalHouseholdSnapshot()
                else json.decodeFromString<LocalHouseholdSnapshot>(raw)
            }
        }.getOrDefault(LocalHouseholdSnapshot())
    }

    private suspend fun updateSnapshot(
        transform: (LocalHouseholdSnapshot) -> LocalHouseholdSnapshot
    ) {
        mutex.withLock {
            val updated = transform(stateFlow.value)
            withContext(Dispatchers.IO) {
                storageFile.parentFile?.mkdirs()
                storageFile.writeText(json.encodeToString(LocalHouseholdSnapshot.serializer(), updated))
            }
            stateFlow.value = updated
        }
    }

    override suspend fun ensureHouseholdInitialized(
        userId: String,
        displayName: String,
        email: String
    ): Result<Unit> = runCatching {
        updateSnapshot { current ->
            val now = System.currentTimeMillis()
            var nextAddons = current.addons
            var nextSeededDefault = current.seededDefaultAddons
            var nextSeededBlackout = current.seededBlackoutOriginals

            if (!nextSeededDefault && nextAddons.isEmpty()) {
                val cinemeta = LocalAddonRecord(
                    id = "com_linvo_cinemeta",
                    addonKey = "com.linvo.cinemeta",
                    name = "Cinemeta",
                    manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
                    description = "Official Stremio movie & series metadata and discovery catalogs.",
                    logoUrl = "https://v3-cinemeta.strem.io/logo.png",
                    types = listOf("movie", "series"),
                    resources = listOf("catalog", "meta"),
                    enabled = true,
                    assignedProfileIds = emptyList(),
                    createdAtMs = now,
                    updatedAtMs = now
                )
                nextAddons = nextAddons + cinemeta
                nextSeededDefault = true
            } else if (!nextSeededDefault) {
                nextSeededDefault = true
            }

            val hasBlackoutOriginals = nextAddons.any { addon ->
                addon.id == com.example.data.remote.BlackoutOriginalsCatalogRegistry.DEFAULT_DOC_ID ||
                    com.example.data.remote.BlackoutOriginalsCatalogRegistry.isBuiltInAddonKeyOrUrl(
                        addonKey = addon.addonKey,
                        manifestUrl = addon.manifestUrl
                    )
            }
            if (!nextSeededBlackout && !hasBlackoutOriginals) {
                val blackoutOriginals = LocalAddonRecord(
                    id = com.example.data.remote.BlackoutOriginalsCatalogRegistry.DEFAULT_DOC_ID,
                    addonKey = com.example.data.remote.BlackoutOriginalsCatalogRegistry.ADDON_KEY,
                    name = com.example.data.remote.BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
                    manifestUrl = com.example.data.remote.BlackoutOriginalsCatalogRegistry.MANIFEST_URL,
                    description = com.example.data.remote.BlackoutOriginalsCatalogRegistry.DESCRIPTION,
                    logoUrl = "",
                    types = listOf("movie", "series"),
                    resources = listOf("catalog"),
                    enabled = true,
                    assignedProfileIds = emptyList(),
                    catalogPlacement = com.example.data.model.ADDON_PLACEMENT_DISCOVER,
                    enabledCatalogIds = emptyList(),
                    createdAtMs = now,
                    updatedAtMs = now
                )
                nextAddons = nextAddons + blackoutOriginals
                nextSeededBlackout = true
            } else if (!nextSeededBlackout) {
                nextSeededBlackout = true
            }

            if (nextAddons == current.addons &&
                nextSeededDefault == current.seededDefaultAddons &&
                nextSeededBlackout == current.seededBlackoutOriginals
            ) {
                current
            } else {
                current.copy(
                    addons = nextAddons,
                    seededDefaultAddons = nextSeededDefault,
                    seededBlackoutOriginals = nextSeededBlackout
                )
            }
        }
    }

    override fun observeProfiles(userId: String): Flow<List<UserProfile>> =
        stateFlow.map { snap ->
            snap.profiles
                .sortedBy { it.createdAtMs }
                .map {
                    UserProfile(
                        id = it.id,
                        name = it.name,
                        avatarColorHex = it.avatarColorHex,
                        avatarIcon = it.avatarIcon,
                        pinHash = it.pinHash,
                        kidsMode = it.kidsMode,
                        createdAt = it.createdAtMs.toTimestamp(),
                        updatedAt = it.updatedAtMs.toTimestamp()
                    )
                }
        }

    override fun observeWatchHistory(userId: String, profileId: String): Flow<List<WatchHistoryEntry>> =
        stateFlow.map { snap ->
            snap.watchHistory
                .filter { it.profileId == profileId }
                .sortedByDescending { it.updatedAtMs }
                .map {
                    WatchHistoryEntry(
                        id = it.id,
                        mediaId = it.mediaId,
                        mediaType = it.mediaType,
                        title = it.title,
                        posterUrl = it.posterUrl,
                        backdropUrl = it.backdropUrl,
                        episodeId = it.episodeId,
                        episodeTitle = it.episodeTitle,
                        seasonNumber = it.seasonNumber,
                        episodeNumber = it.episodeNumber,
                        positionMs = it.positionMs,
                        durationMs = it.durationMs,
                        completed = it.completed,
                        watchedEpisodeIds = it.watchedEpisodeIds,
                        createdAt = it.createdAtMs.toTimestamp(),
                        updatedAt = it.updatedAtMs.toTimestamp()
                    )
                }
        }

    override fun observeWatchlist(userId: String, profileId: String): Flow<List<WatchlistEntry>> =
        stateFlow.map { snap ->
            snap.watchlist
                .filter { it.profileId == profileId }
                .sortedByDescending { it.updatedAtMs }
                .map {
                    WatchlistEntry(
                        id = it.id,
                        mediaId = it.mediaId,
                        mediaType = it.mediaType,
                        title = it.title,
                        posterUrl = it.posterUrl,
                        releaseYear = it.releaseYear,
                        createdAt = it.createdAtMs.toTimestamp(),
                        updatedAt = it.updatedAtMs.toTimestamp()
                    )
                }
        }

    override fun observeIptvFavorites(userId: String, profileId: String): Flow<List<IptvFavorite>> =
        stateFlow.map { snap ->
            snap.iptvFavorites
                .filter { it.profileId == profileId }
                .sortedBy { it.channelName.lowercase() }
                .map {
                    IptvFavorite(
                        id = it.id,
                        channelKey = it.channelKey,
                        sourceId = it.sourceId,
                        channelName = it.channelName,
                        logoUrl = it.logoUrl,
                        streamUrl = it.streamUrl,
                        groupTitle = it.groupTitle,
                        createdAt = it.createdAtMs.toTimestamp(),
                        updatedAt = it.updatedAtMs.toTimestamp()
                    )
                }
        }

    override fun observeAddons(userId: String): Flow<List<StremioAddon>> =
        stateFlow.map { snap ->
            snap.addons
                .sortedBy { it.createdAtMs }
                .map {
                    StremioAddon(
                        id = it.id,
                        addonKey = it.addonKey,
                        name = it.name,
                        manifestUrl = it.manifestUrl,
                        description = it.description,
                        logoUrl = it.logoUrl,
                        types = it.types,
                        resources = it.resources,
                        enabled = it.enabled,
                        assignedProfileIds = it.assignedProfileIds,
                        catalogPlacement = com.example.data.model.normalizeAddonPlacement(it.catalogPlacement),
                        enabledCatalogIds = it.enabledCatalogIds,
                        createdAt = it.createdAtMs.toTimestamp(),
                        updatedAt = it.updatedAtMs.toTimestamp()
                    )
                }
        }

    override fun observeIptvSources(userId: String): Flow<List<IptvSource>> =
        stateFlow.map { snap ->
            snap.iptvSources
                .sortedBy { it.createdAtMs }
                .map {
                    IptvSource(
                        id = it.id,
                        name = it.name,
                        sourceType = it.sourceType,
                        serverUrl = it.serverUrl,
                        username = it.username,
                        password = it.password,
                        m3uUrl = it.m3uUrl,
                        epgUrl = it.epgUrl,
                        serviceId = it.serviceId,
                        enabled = it.enabled,
                        createdAt = it.createdAtMs.toTimestamp(),
                        updatedAt = it.updatedAtMs.toTimestamp()
                    )
                }
        }

    override suspend fun saveProfile(
        userId: String,
        existingProfileId: String?,
        name: String,
        avatarColorHex: String,
        avatarIcon: String,
        rawPin: String,
        clearPin: Boolean,
        existingPinHash: String,
        kidsMode: Boolean
    ): Result<String> = runCatching {
        val cleanName = name.trim().take(30)
        require(cleanName.isNotEmpty()) { "Profile name is required." }
        val safeColor = avatarColorHex.trim().take(9).ifBlank { "#38BDF8" }
        val safeIcon = avatarIcon.trim().take(30).ifBlank { "movie" }
        val resolvedPinHash = when {
            clearPin -> ""
            rawPin.length == 4 && rawPin.all { it.isDigit() } -> HouseholdRepository.sha256Hex(rawPin)
            rawPin.isEmpty() -> existingPinHash
            else -> throw IllegalArgumentException("PIN must be 4 digits.")
        }
        val docId = existingProfileId?.let(HouseholdRepository::sanitizeDocId)
            ?: "prof_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        updateSnapshot { snap ->
            val existing = snap.profiles.firstOrNull { it.id == docId }
            val record = LocalProfileRecord(
                id = docId,
                name = cleanName,
                avatarColorHex = safeColor,
                avatarIcon = safeIcon,
                pinHash = resolvedPinHash,
                kidsMode = kidsMode,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
            snap.copy(
                profiles = snap.profiles.filterNot { it.id == docId } + record
            )
        }
        docId
    }

    override suspend fun deleteProfile(userId: String, profileId: String): Result<Unit> = runCatching {
        val safeId = HouseholdRepository.sanitizeDocId(profileId)
        updateSnapshot { snap ->
            snap.copy(
                profiles = snap.profiles.filterNot { it.id == safeId },
                watchHistory = snap.watchHistory.filterNot { it.profileId == safeId },
                watchlist = snap.watchlist.filterNot { it.profileId == safeId },
                iptvFavorites = snap.iptvFavorites.filterNot { it.profileId == safeId }
            )
        }
    }

    override suspend fun upsertWatchHistory(
        userId: String,
        profileId: String,
        request: PlaybackRequest,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> = runCatching {
        if (request.isLive) return@runCatching
        val safeProfileId = HouseholdRepository.sanitizeDocId(profileId)
        val safeItemId = HouseholdRepository.sanitizeDocId(request.mediaId)
        val mediaType = if (request.mediaType == "series") "series" else "movie"
        val clampedPos = positionMs.coerceAtLeast(0L)
        val clampedDur = durationMs.coerceAtLeast(0L)
        val reachedWatched = clampedDur > 0L &&
            (clampedPos.toFloat() / clampedDur.toFloat()) >= WatchHistoryEntry.WATCHED_THRESHOLD
        val safeEpId = request.episodeId.take(200)
        val now = System.currentTimeMillis()
        updateSnapshot { snap ->
            val existing = snap.watchHistory.firstOrNull {
                it.profileId == safeProfileId && it.id == safeItemId
            }
            val existingProgress = if ((existing?.durationMs ?: 0L) > 0L) {
                (existing!!.positionMs.toFloat() / existing.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val existingCompleted = existing?.completed == true ||
                (existing?.mediaType == "movie" && existingProgress >= WatchHistoryEntry.WATCHED_THRESHOLD)
            val existingWatchedEpisodes = buildList {
                existing?.watchedEpisodeIds?.forEach { add(it) }
                if (existing != null &&
                    existing.mediaType == "series" &&
                    existing.episodeId.isNotBlank() &&
                    existingProgress >= WatchHistoryEntry.WATCHED_THRESHOLD
                ) {
                    add(existing.episodeId)
                }
            }.distinct()

            val updatedCompleted = if (mediaType == "movie") existingCompleted || reachedWatched else existingCompleted
            val updatedWatchedEpisodes = if (mediaType == "series" && reachedWatched && safeEpId.isNotBlank()) {
                (existingWatchedEpisodes + safeEpId).distinct().takeLast(2000)
            } else {
                existingWatchedEpisodes.takeLast(2000)
            }

            val record = LocalWatchHistoryRecord(
                id = safeItemId,
                profileId = safeProfileId,
                mediaId = request.mediaId.take(200),
                mediaType = mediaType,
                title = request.title.ifBlank { "Untitled" }.take(200),
                posterUrl = request.posterUrl.take(1000),
                backdropUrl = request.backdropUrl.take(1000),
                episodeId = safeEpId,
                episodeTitle = request.subtitle.take(200),
                seasonNumber = request.seasonNumber.coerceIn(0, 1000).toLong(),
                episodeNumber = request.episodeNumber.coerceIn(0, 10000).toLong(),
                positionMs = clampedPos,
                durationMs = clampedDur,
                completed = updatedCompleted,
                watchedEpisodeIds = updatedWatchedEpisodes,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
            snap.copy(
                watchHistory = snap.watchHistory.filterNot {
                    it.profileId == safeProfileId && it.id == safeItemId
                } + record
            )
        }
    }

    override suspend fun toggleWatchedStatus(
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
    ): Result<Unit> = runCatching {
        val safeProfileId = HouseholdRepository.sanitizeDocId(profileId)
        val safeItemId = HouseholdRepository.sanitizeDocId(mediaId)
        val validType = if (mediaType == "series") "series" else "movie"
        val safeEpId = episodeId.take(200)
        val now = System.currentTimeMillis()
        updateSnapshot { snap ->
            val existing = snap.watchHistory.firstOrNull {
                it.profileId == safeProfileId && it.id == safeItemId
            }
            if (existing == null && !markAsWatched) return@updateSnapshot snap

            val existingProgress = if ((existing?.durationMs ?: 0L) > 0L) {
                (existing!!.positionMs.toFloat() / existing.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val currentWatchedEpisodes = buildList {
                existing?.watchedEpisodeIds?.forEach { add(it) }
                if (existing != null &&
                    existing.mediaType == "series" &&
                    existing.episodeId.isNotBlank() &&
                    existingProgress >= WatchHistoryEntry.WATCHED_THRESHOLD
                ) {
                    add(existing.episodeId)
                }
            }.distinct()

            val updatedCompleted = if (validType == "movie") markAsWatched else (existing?.completed == true)
            val updatedWatchedEpisodes = if (validType == "series" && safeEpId.isNotBlank()) {
                if (markAsWatched) {
                    (currentWatchedEpisodes + safeEpId).distinct().takeLast(2000)
                } else {
                    currentWatchedEpisodes.filterNot { it == safeEpId }
                }
            } else {
                currentWatchedEpisodes
            }

            val updatedRecord = if (existing == null) {
                LocalWatchHistoryRecord(
                    id = safeItemId,
                    profileId = safeProfileId,
                    mediaId = mediaId.take(200),
                    mediaType = validType,
                    title = title.ifBlank { "Untitled" }.take(200),
                    posterUrl = posterUrl.take(1000),
                    backdropUrl = backdropUrl.take(1000),
                    episodeId = safeEpId,
                    episodeTitle = episodeTitle.take(200),
                    seasonNumber = seasonNumber.coerceIn(0, 1000).toLong(),
                    episodeNumber = episodeNumber.coerceIn(0, 10000).toLong(),
                    positionMs = 1L,
                    durationMs = 1L,
                    completed = updatedCompleted,
                    watchedEpisodeIds = updatedWatchedEpisodes,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            } else {
                val shouldResetPos = !markAsWatched && (
                    (validType == "movie" && existingProgress >= WatchHistoryEntry.WATCHED_THRESHOLD) ||
                        (validType == "series" && existing.episodeId == safeEpId && existingProgress >= WatchHistoryEntry.WATCHED_THRESHOLD)
                    )
                existing.copy(
                    positionMs = if (shouldResetPos) 0L else existing.positionMs,
                    completed = updatedCompleted,
                    watchedEpisodeIds = updatedWatchedEpisodes,
                    updatedAtMs = now
                )
            }

            snap.copy(
                watchHistory = snap.watchHistory.filterNot {
                    it.profileId == safeProfileId && it.id == safeItemId
                } + updatedRecord
            )
        }
    }

    override suspend fun removeWatchHistory(
        userId: String,
        profileId: String,
        itemId: String
    ): Result<Unit> = runCatching {
        val safeProfileId = HouseholdRepository.sanitizeDocId(profileId)
        val safeItemId = HouseholdRepository.sanitizeDocId(itemId)
        updateSnapshot { snap ->
            snap.copy(
                watchHistory = snap.watchHistory.filterNot {
                    it.profileId == safeProfileId && it.id == safeItemId
                }
            )
        }
    }

    override suspend fun toggleWatchlist(
        userId: String,
        profileId: String,
        mediaId: String,
        mediaType: String,
        title: String,
        posterUrl: String,
        releaseYear: String,
        currentlyInList: Boolean
    ): Result<Unit> = runCatching {
        val safeProfileId = HouseholdRepository.sanitizeDocId(profileId)
        val safeItemId = HouseholdRepository.sanitizeDocId(mediaId)
        val now = System.currentTimeMillis()
        updateSnapshot { snap ->
            val filtered = snap.watchlist.filterNot {
                it.profileId == safeProfileId && it.id == safeItemId
            }
            if (currentlyInList) {
                snap.copy(watchlist = filtered)
            } else {
                val record = LocalWatchlistRecord(
                    id = safeItemId,
                    profileId = safeProfileId,
                    mediaId = mediaId.take(200),
                    mediaType = if (mediaType == "series") "series" else "movie",
                    title = title.ifBlank { "Untitled" }.take(200),
                    posterUrl = posterUrl.take(1000),
                    releaseYear = releaseYear.take(20),
                    createdAtMs = now,
                    updatedAtMs = now
                )
                snap.copy(watchlist = filtered + record)
            }
        }
    }

    override suspend fun toggleIptvFavorite(
        userId: String,
        profileId: String,
        channel: IptvChannel,
        currentlyFavorite: Boolean
    ): Result<Unit> = runCatching {
        val safeProfileId = HouseholdRepository.sanitizeDocId(profileId)
        val safeChannelId = HouseholdRepository.sanitizeDocId(channel.channelKey)
        val now = System.currentTimeMillis()
        updateSnapshot { snap ->
            val filtered = snap.iptvFavorites.filterNot {
                it.profileId == safeProfileId && it.id == safeChannelId
            }
            if (currentlyFavorite) {
                snap.copy(iptvFavorites = filtered)
            } else {
                val record = LocalIptvFavoriteRecord(
                    id = safeChannelId,
                    profileId = safeProfileId,
                    channelKey = channel.channelKey.take(200),
                    sourceId = HouseholdRepository.sanitizeDocId(channel.sourceId),
                    channelName = channel.name.ifBlank { "Channel" }.take(200),
                    logoUrl = channel.logoUrl.take(1000),
                    streamUrl = channel.streamUrl.take(2000),
                    groupTitle = channel.groupTitle.take(120),
                    createdAtMs = now,
                    updatedAtMs = now
                )
                snap.copy(iptvFavorites = filtered + record)
            }
        }
    }

    override suspend fun saveAddon(
        userId: String,
        addonKey: String,
        name: String,
        manifestUrl: String,
        description: String,
        logoUrl: String,
        types: List<String>,
        resources: List<String>,
        assignedProfileIds: List<String>,
        catalogPlacement: String,
        enabledCatalogIds: List<String>
    ): Result<Unit> = runCatching {
        val docId = HouseholdRepository.sanitizeDocId(addonKey.ifBlank { UUID.randomUUID().toString() })
        val now = System.currentTimeMillis()
        val safePlacement = com.example.data.model.normalizeAddonPlacement(catalogPlacement)
        val safeCatalogIds = enabledCatalogIds.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(50)
        updateSnapshot { snap ->
            val existing = snap.addons.firstOrNull { it.id == docId }
            val record = LocalAddonRecord(
                id = docId,
                addonKey = addonKey.ifBlank { docId }.take(200),
                name = name.ifBlank { "Add-on" }.take(100),
                manifestUrl = manifestUrl.take(1500),
                description = description.take(500),
                logoUrl = logoUrl.take(1000),
                types = types.map { it.take(40) }.take(20),
                resources = resources.map { it.take(40) }.take(20),
                enabled = true,
                assignedProfileIds = assignedProfileIds.map(HouseholdRepository::sanitizeDocId).take(20),
                catalogPlacement = safePlacement,
                enabledCatalogIds = safeCatalogIds,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
            snap.copy(
                addons = snap.addons.filterNot { it.id == docId } + record,
                seededDefaultAddons = true
            )
        }
    }

    override suspend fun updateAddonVisibility(
        userId: String,
        addonId: String,
        enabled: Boolean,
        assignedProfileIds: List<String>,
        catalogPlacement: String,
        enabledCatalogIds: List<String>
    ): Result<Unit> = runCatching {
        val safeId = HouseholdRepository.sanitizeDocId(addonId)
        val now = System.currentTimeMillis()
        val safePlacement = com.example.data.model.normalizeAddonPlacement(catalogPlacement)
        val safeCatalogIds = enabledCatalogIds.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(50)
        updateSnapshot { snap ->
            snap.copy(
                addons = snap.addons.map { addon ->
                    if (addon.id == safeId) {
                        addon.copy(
                            enabled = enabled,
                            assignedProfileIds = assignedProfileIds.map(HouseholdRepository::sanitizeDocId).take(20),
                            catalogPlacement = safePlacement,
                            enabledCatalogIds = safeCatalogIds,
                            updatedAtMs = now
                        )
                    } else {
                        addon
                    }
                }
            )
        }
    }

    override suspend fun deleteAddon(userId: String, addonId: String): Result<Unit> = runCatching {
        val safeId = HouseholdRepository.sanitizeDocId(addonId)
        updateSnapshot { snap ->
            snap.copy(
                addons = snap.addons.filterNot { it.id == safeId },
                seededDefaultAddons = true
            )
        }
    }

    override suspend fun saveIptvSource(
        userId: String,
        existingId: String?,
        name: String,
        sourceType: String,
        serverUrl: String,
        username: String,
        password: String,
        m3uUrl: String,
        epgUrl: String,
        serviceId: String
    ): Result<Unit> = runCatching {
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "Source name is required." }
        val validType = when (sourceType) {
            "m3u" -> "m3u"
            "web" -> "web"
            "blackout" -> "blackout"
            else -> "xtream"
        }
        val cleanServiceId = if (validType == "blackout") serviceId.trim().take(120) else ""
        if (validType == "blackout") {
            require(cleanServiceId.isNotEmpty()) { "Blackout service ID is required." }
        }
        val resolvedServerUrl = when (validType) {
            "web" -> com.example.data.remote.WebPortalUrlValidator.normalizeAndValidate(serverUrl).getOrThrow()
            "blackout" -> com.example.data.remote.BlackoutBackendManager.normalizeAndValidateBackendUrl(serverUrl).getOrThrow()
            else -> serverUrl.trim().take(1500)
        }
        val docId = existingId?.let(HouseholdRepository::sanitizeDocId)
            ?: "iptv_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        updateSnapshot { snap ->
            val existing = snap.iptvSources.firstOrNull { it.id == docId }
            val record = LocalIptvSourceRecord(
                id = docId,
                name = cleanName,
                sourceType = validType,
                serverUrl = resolvedServerUrl,
                username = if (validType == "web") "" else username.trim().take(200),
                password = if (validType == "web") "" else password.trim().take(200),
                m3uUrl = if (validType == "web" || validType == "blackout") "" else m3uUrl.trim().take(2000),
                epgUrl = if (validType == "web") "" else epgUrl.trim().take(2000),
                serviceId = cleanServiceId,
                enabled = existing?.enabled ?: true,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
            snap.copy(
                iptvSources = snap.iptvSources.filterNot { it.id == docId } + record
            )
        }
    }

    override suspend fun toggleIptvSource(
        userId: String,
        sourceId: String,
        enabled: Boolean
    ): Result<Unit> = runCatching {
        val safeId = HouseholdRepository.sanitizeDocId(sourceId)
        val now = System.currentTimeMillis()
        updateSnapshot { snap ->
            snap.copy(
                iptvSources = snap.iptvSources.map { src ->
                    if (src.id == safeId) src.copy(enabled = enabled, updatedAtMs = now) else src
                }
            )
        }
    }

    override suspend fun deleteIptvSource(userId: String, sourceId: String): Result<Unit> = runCatching {
        val safeId = HouseholdRepository.sanitizeDocId(sourceId)
        updateSnapshot { snap ->
            snap.copy(iptvSources = snap.iptvSources.filterNot { it.id == safeId })
        }
    }

    override fun observeAccountAutoPlayDefaults(userId: String): Flow<AccountAutoPlayDefaults?> =
        stateFlow.map { snap ->
            snap.accountAutoPlayDefaults?.let { rec ->
                AccountAutoPlayDefaults(
                    id = HouseholdRepository.ACCOUNT_DEFAULTS_DOC_ID,
                    config = rec.config.normalized(),
                    createdAt = rec.createdAtMs.toTimestamp(),
                    updatedAt = rec.updatedAtMs.toTimestamp()
                )
            }
        }

    override fun observeDevices(userId: String): Flow<List<DevicePlaybackProfile>> =
        stateFlow.map { snap ->
            snap.devices
                .sortedByDescending { it.lastActiveAtMs }
                .map { rec ->
                    DevicePlaybackProfile(
                        id = rec.deviceId,
                        deviceId = rec.deviceId,
                        displayName = rec.displayName,
                        deviceType = DeviceFormFactor.fromKey(rec.deviceType).key,
                        measuredSpeedMbps = rec.measuredSpeedMbps,
                        speedMeasuredAtMs = rec.speedMeasuredAtMs,
                        hardwareSummary = rec.hardwareSummary.normalized(),
                        config = rec.config.normalized(),
                        lastActiveAtMs = rec.lastActiveAtMs,
                        createdAt = rec.createdAtMs.toTimestamp(),
                        updatedAt = rec.updatedAtMs.toTimestamp()
                    )
                }
        }

    override suspend fun saveAccountAutoPlayDefaults(userId: String, config: AutoPlayConfig): Result<Unit> =
        runCatching {
            val now = System.currentTimeMillis()
            val clean = config.normalized()
            updateSnapshot { snap ->
                val createdAt = snap.accountAutoPlayDefaults?.createdAtMs ?: now
                snap.copy(
                    accountAutoPlayDefaults = LocalAccountAutoPlayDefaultsRecord(
                        config = clean,
                        createdAtMs = createdAt,
                        updatedAtMs = now
                    )
                )
            }
        }

    override suspend fun upsertDeviceProfile(userId: String, profile: DevicePlaybackProfile): Result<Unit> =
        runCatching {
            val safeDeviceId = HouseholdRepository.sanitizeDocId(profile.deviceId)
            val cleanName = profile.displayName.trim().ifBlank { "My Device" }.take(50)
            val cleanType = DeviceFormFactor.fromKey(profile.deviceType).key
            val now = System.currentTimeMillis()
            updateSnapshot { snap ->
                val existing = snap.devices.firstOrNull { it.deviceId == safeDeviceId }
                val rec = LocalDeviceProfileRecord(
                    deviceId = safeDeviceId,
                    displayName = cleanName,
                    deviceType = cleanType,
                    measuredSpeedMbps = profile.measuredSpeedMbps.coerceIn(0.0, 10_000.0),
                    speedMeasuredAtMs = profile.speedMeasuredAtMs.coerceAtLeast(0L),
                    hardwareSummary = profile.hardwareSummary.normalized(),
                    config = profile.config.normalized(),
                    lastActiveAtMs = profile.lastActiveAtMs.coerceAtLeast(0L),
                    createdAtMs = existing?.createdAtMs ?: now,
                    updatedAtMs = now
                )
                snap.copy(devices = snap.devices.filterNot { it.deviceId == safeDeviceId } + rec)
            }
        }

    override suspend fun renameDevice(userId: String, deviceId: String, newName: String): Result<Unit> =
        runCatching {
            val safeDeviceId = HouseholdRepository.sanitizeDocId(deviceId)
            val cleanName = newName.trim().take(50)
            require(cleanName.isNotEmpty()) { "Device name is required." }
            val now = System.currentTimeMillis()
            updateSnapshot { snap ->
                snap.copy(
                    devices = snap.devices.map { rec ->
                        if (rec.deviceId == safeDeviceId) {
                            rec.copy(displayName = cleanName, updatedAtMs = now)
                        } else {
                            rec
                        }
                    }
                )
            }
        }

    override suspend fun deleteDeviceProfile(userId: String, deviceId: String): Result<Unit> =
        runCatching {
            val safeDeviceId = HouseholdRepository.sanitizeDocId(deviceId)
            updateSnapshot { snap ->
                snap.copy(devices = snap.devices.filterNot { it.deviceId == safeDeviceId })
            }
        }

    private fun Long.toTimestamp(): Timestamp =
        Timestamp(this / 1000L, ((this % 1000L) * 1_000_000L).toInt())
}
