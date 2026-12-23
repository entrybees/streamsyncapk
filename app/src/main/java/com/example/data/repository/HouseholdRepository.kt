package com.example.data.repository

import android.content.Context
import com.example.R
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

class HouseholdRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : HouseholdDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireVerifiedOwner(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")
        check(uid == expectedUserId) { "Signed-in account changed; refusing cross-user access." }
        return uid
    }

    override suspend fun ensureHouseholdInitialized(
        userId: String,
        displayName: String,
        email: String
    ): Result<Unit> = try {
        val uid = requireVerifiedOwner(userId)
        val userRef = db.collection("users").document(uid)
        val snapshot = userRef.get().await()
        val safeName = displayName.trim().ifBlank { "My Household" }.take(80)
        val safeEmail = email.trim().take(150)

        if (!snapshot.exists()) {
            userRef.set(
                mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            userRef.update(
                mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Seed default built-in add-ons (Cinemeta on Home + Blackout Originals on Discover with all 29 catalogs)
        val addonsSnapshot = userRef.collection("addons").get().await()
        if (addonsSnapshot.isEmpty) {
            userRef.collection("addons").document("com_linvo_cinemeta").set(
                mapOf(
                    "addonKey" to "com.linvo.cinemeta",
                    "name" to "Cinemeta",
                    "manifestUrl" to "https://v3-cinemeta.strem.io/manifest.json",
                    "description" to "Official Stremio movie & series metadata and discovery catalogs.",
                    "logoUrl" to "https://v3-cinemeta.strem.io/logo.png",
                    "types" to listOf("movie", "series"),
                    "resources" to listOf("catalog", "meta"),
                    "enabled" to true,
                    "assignedProfileIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val hasBlackoutOriginals = addonsSnapshot.documents.any { doc ->
            doc.id == com.example.data.remote.BlackoutOriginalsCatalogRegistry.DEFAULT_DOC_ID ||
                com.example.data.remote.BlackoutOriginalsCatalogRegistry.isBuiltInAddonKeyOrUrl(
                    addonKey = doc.getString("addonKey"),
                    manifestUrl = doc.getString("manifestUrl")
                )
        }
        if (!hasBlackoutOriginals) {
            userRef.collection("addons")
                .document(com.example.data.remote.BlackoutOriginalsCatalogRegistry.DEFAULT_DOC_ID)
                .set(
                    mapOf(
                        "addonKey" to com.example.data.remote.BlackoutOriginalsCatalogRegistry.ADDON_KEY,
                        "name" to com.example.data.remote.BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
                        "manifestUrl" to com.example.data.remote.BlackoutOriginalsCatalogRegistry.MANIFEST_URL,
                        "description" to com.example.data.remote.BlackoutOriginalsCatalogRegistry.DESCRIPTION,
                        "logoUrl" to "",
                        "types" to listOf("movie", "series"),
                        "resources" to listOf("catalog"),
                        "enabled" to true,
                        "assignedProfileIds" to emptyList<String>(),
                        "catalogPlacement" to com.example.data.model.ADDON_PLACEMENT_DISCOVER,
                        "enabledCatalogIds" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }

        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId")
        Result.failure(e)
    }

    override fun observeProfiles(userId: String): Flow<List<UserProfile>> =
        observeUserCollection(userId, "users/$userId/profiles") {
            db.collection("users").document(userId).collection("profiles")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
        }

    override fun observeWatchHistory(userId: String, profileId: String): Flow<List<WatchHistoryEntry>> =
        observeUserCollection(userId, "users/$userId/profiles/$profileId/watchHistory") {
            db.collection("users").document(userId)
                .collection("profiles").document(profileId)
                .collection("watchHistory")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        WatchHistoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
        }

    override fun observeWatchlist(userId: String, profileId: String): Flow<List<WatchlistEntry>> =
        observeUserCollection(userId, "users/$userId/profiles/$profileId/watchlist") {
            db.collection("users").document(userId)
                .collection("profiles").document(profileId)
                .collection("watchlist")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        WatchlistEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
        }

    override fun observeIptvFavorites(userId: String, profileId: String): Flow<List<IptvFavorite>> =
        observeUserCollection(userId, "users/$userId/profiles/$profileId/iptvFavorites") {
            db.collection("users").document(userId)
                .collection("profiles").document(profileId)
                .collection("iptvFavorites")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        IptvFavorite::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.channelName.lowercase() }
                }
        }

    override fun observeAddons(userId: String): Flow<List<StremioAddon>> =
        observeUserCollection(userId, "users/$userId/addons") {
            db.collection("users").document(userId).collection("addons")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        StremioAddon::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
        }

    override fun observeIptvSources(userId: String): Flow<List<IptvSource>> =
        observeUserCollection(userId, "users/$userId/iptvSources") {
            db.collection("users").document(userId).collection("iptvSources")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        IptvSource::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
        }

    private fun <T> observeUserCollection(
        userId: String,
        path: String,
        source: () -> Flow<List<T>>
    ): Flow<List<T>> = flow {
        requireVerifiedOwner(userId)
        emitAll(
            source().catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
        )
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
    ): Result<String> {
        val cleanName = name.trim().take(30)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Profile name is required."))
        val safeColor = avatarColorHex.trim().take(9).ifBlank { "#38BDF8" }
        val safeIcon = avatarIcon.trim().take(30).ifBlank { "movie" }
        val resolvedPinHash = when {
            clearPin -> ""
            rawPin.length == 4 && rawPin.all { it.isDigit() } -> sha256Hex(rawPin)
            rawPin.isEmpty() -> existingPinHash
            else -> return Result.failure(IllegalArgumentException("PIN must be 4 digits."))
        }

        val docId = existingProfileId?.let(::sanitizeDocId) ?: "prof_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$userId/profiles/$docId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid).collection("profiles").document(docId)
            if (existingProfileId == null) {
                docRef.set(
                    mapOf(
                        "name" to cleanName,
                        "avatarColorHex" to safeColor,
                        "avatarIcon" to safeIcon,
                        "pinHash" to resolvedPinHash,
                        "kidsMode" to kidsMode,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "avatarColorHex" to safeColor,
                        "avatarIcon" to safeIcon,
                        "pinHash" to resolvedPinHash,
                        "kidsMode" to kidsMode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteProfile(userId: String, profileId: String): Result<Unit> {
        val safeId = sanitizeDocId(profileId)
        val path = "users/$userId/profiles/$safeId"
        return try {
            val uid = requireVerifiedOwner(userId)
            db.collection("users").document(uid).collection("profiles").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertWatchHistory(
        userId: String,
        profileId: String,
        request: PlaybackRequest,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> {
        if (request.isLive) return Result.success(Unit)
        val safeProfileId = sanitizeDocId(profileId)
        val safeItemId = sanitizeDocId(request.mediaId)
        val path = "users/$userId/profiles/$safeProfileId/watchHistory/$safeItemId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(safeProfileId)
                .collection("watchHistory").document(safeItemId)
            val existingSnap = docRef.get().await()
            val mediaType = if (request.mediaType == "series") "series" else "movie"
            val clampedPos = positionMs.coerceAtLeast(0L)
            val clampedDur = durationMs.coerceAtLeast(0L)
            val reachedWatched = clampedDur > 0L &&
                (clampedPos.toFloat() / clampedDur.toFloat()) >= WatchHistoryEntry.WATCHED_THRESHOLD

            val existingEntry = if (existingSnap.exists()) {
                existingSnap.toObject(WatchHistoryEntry::class.java)
            } else {
                null
            }
            val existingCompleted = existingEntry?.completed == true ||
                (existingEntry?.mediaType == "movie" && (existingEntry.progressFraction >= WatchHistoryEntry.WATCHED_THRESHOLD))
            val existingWatchedEpisodes = buildList {
                existingEntry?.watchedEpisodeIds?.forEach { add(it) }
                if (existingEntry != null &&
                    existingEntry.mediaType == "series" &&
                    existingEntry.episodeId.isNotBlank() &&
                    existingEntry.progressFraction >= WatchHistoryEntry.WATCHED_THRESHOLD
                ) {
                    add(existingEntry.episodeId)
                }
            }.distinct()

            val updatedCompleted = if (mediaType == "movie") {
                existingCompleted || reachedWatched
            } else {
                existingCompleted
            }
            val safeEpId = request.episodeId.take(200)
            val updatedWatchedEpisodes = if (mediaType == "series" && reachedWatched && safeEpId.isNotBlank()) {
                (existingWatchedEpisodes + safeEpId).distinct().takeLast(2000)
            } else {
                existingWatchedEpisodes.takeLast(2000)
            }

            if (!existingSnap.exists()) {
                docRef.set(
                    mapOf(
                        "mediaId" to request.mediaId.take(200),
                        "mediaType" to mediaType,
                        "title" to request.title.ifBlank { "Untitled" }.take(200),
                        "posterUrl" to request.posterUrl.take(1000),
                        "backdropUrl" to request.backdropUrl.take(1000),
                        "episodeId" to safeEpId,
                        "episodeTitle" to request.subtitle.take(200),
                        "seasonNumber" to request.seasonNumber.coerceIn(0, 1000),
                        "episodeNumber" to request.episodeNumber.coerceIn(0, 10000),
                        "positionMs" to clampedPos,
                        "durationMs" to clampedDur,
                        "completed" to updatedCompleted,
                        "watchedEpisodeIds" to updatedWatchedEpisodes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "mediaType" to mediaType,
                        "title" to request.title.ifBlank { "Untitled" }.take(200),
                        "posterUrl" to request.posterUrl.take(1000),
                        "backdropUrl" to request.backdropUrl.take(1000),
                        "episodeId" to safeEpId,
                        "episodeTitle" to request.subtitle.take(200),
                        "seasonNumber" to request.seasonNumber.coerceIn(0, 1000),
                        "episodeNumber" to request.episodeNumber.coerceIn(0, 10000),
                        "positionMs" to clampedPos,
                        "durationMs" to clampedDur,
                        "completed" to updatedCompleted,
                        "watchedEpisodeIds" to updatedWatchedEpisodes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        val safeProfileId = sanitizeDocId(profileId)
        val safeItemId = sanitizeDocId(mediaId)
        val path = "users/$userId/profiles/$safeProfileId/watchHistory/$safeItemId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(safeProfileId)
                .collection("watchHistory").document(safeItemId)
            val existingSnap = docRef.get().await()
            val validType = if (mediaType == "series") "series" else "movie"
            val safeEpId = episodeId.take(200)

            val existingEntry = if (existingSnap.exists()) {
                existingSnap.toObject(WatchHistoryEntry::class.java)
            } else {
                null
            }
            val currentWatchedEpisodes = buildList {
                existingEntry?.watchedEpisodeIds?.forEach { add(it) }
                if (existingEntry != null &&
                    existingEntry.mediaType == "series" &&
                    existingEntry.episodeId.isNotBlank() &&
                    existingEntry.progressFraction >= WatchHistoryEntry.WATCHED_THRESHOLD
                ) {
                    add(existingEntry.episodeId)
                }
            }.distinct()

            val updatedCompleted = if (validType == "movie") markAsWatched else (existingEntry?.completed == true)
            val updatedWatchedEpisodes = if (validType == "series" && safeEpId.isNotBlank()) {
                if (markAsWatched) {
                    (currentWatchedEpisodes + safeEpId).distinct().takeLast(2000)
                } else {
                    currentWatchedEpisodes.filterNot { it == safeEpId }
                }
            } else {
                currentWatchedEpisodes
            }

            if (!existingSnap.exists()) {
                if (!markAsWatched) return Result.success(Unit)
                docRef.set(
                    mapOf(
                        "mediaId" to mediaId.take(200),
                        "mediaType" to validType,
                        "title" to title.ifBlank { "Untitled" }.take(200),
                        "posterUrl" to posterUrl.take(1000),
                        "backdropUrl" to backdropUrl.take(1000),
                        "episodeId" to safeEpId,
                        "episodeTitle" to episodeTitle.take(200),
                        "seasonNumber" to seasonNumber.coerceIn(0, 1000),
                        "episodeNumber" to episodeNumber.coerceIn(0, 10000),
                        "positionMs" to 1L,
                        "durationMs" to 1L,
                        "completed" to updatedCompleted,
                        "watchedEpisodeIds" to updatedWatchedEpisodes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "completed" to updatedCompleted,
                    "watchedEpisodeIds" to updatedWatchedEpisodes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!markAsWatched) {
                    val resetMovie = validType == "movie" && (existingEntry?.progressFraction ?: 0f) >= WatchHistoryEntry.WATCHED_THRESHOLD
                    val resetEpisode = validType == "series" &&
                        existingEntry?.episodeId == safeEpId &&
                        (existingEntry.progressFraction >= WatchHistoryEntry.WATCHED_THRESHOLD)
                    if (resetMovie || resetEpisode) {
                        updates["positionMs"] = 0L
                    }
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun removeWatchHistory(userId: String, profileId: String, itemId: String): Result<Unit> {
        val safeProfileId = sanitizeDocId(profileId)
        val safeItemId = sanitizeDocId(itemId)
        val path = "users/$userId/profiles/$safeProfileId/watchHistory/$safeItemId"
        return try {
            val uid = requireVerifiedOwner(userId)
            db.collection("users").document(uid)
                .collection("profiles").document(safeProfileId)
                .collection("watchHistory").document(safeItemId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        val safeProfileId = sanitizeDocId(profileId)
        val safeItemId = sanitizeDocId(mediaId)
        val path = "users/$userId/profiles/$safeProfileId/watchlist/$safeItemId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(safeProfileId)
                .collection("watchlist").document(safeItemId)
            if (currentlyInList) {
                docRef.delete().await()
            } else {
                val validType = if (mediaType == "series") "series" else "movie"
                docRef.set(
                    mapOf(
                        "mediaId" to mediaId.take(200),
                        "mediaType" to validType,
                        "title" to title.ifBlank { "Untitled" }.take(200),
                        "posterUrl" to posterUrl.take(1000),
                        "releaseYear" to releaseYear.take(20),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleIptvFavorite(
        userId: String,
        profileId: String,
        channel: IptvChannel,
        currentlyFavorite: Boolean
    ): Result<Unit> {
        val safeProfileId = sanitizeDocId(profileId)
        val safeChannelId = sanitizeDocId(channel.channelKey)
        val path = "users/$userId/profiles/$safeProfileId/iptvFavorites/$safeChannelId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(safeProfileId)
                .collection("iptvFavorites").document(safeChannelId)
            if (currentlyFavorite) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "channelKey" to channel.channelKey.take(200),
                        "sourceId" to sanitizeDocId(channel.sourceId),
                        "channelName" to channel.name.ifBlank { "Channel" }.take(200),
                        "logoUrl" to channel.logoUrl.take(1000),
                        "streamUrl" to channel.streamUrl.take(2000),
                        "groupTitle" to channel.groupTitle.take(120),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        val docId = sanitizeDocId(addonKey.ifBlank { UUID.randomUUID().toString() })
        val path = "users/$userId/addons/$docId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid).collection("addons").document(docId)
            val existing = docRef.get().await()
            val safeTypes = types.map { it.take(40) }.take(20)
            val safeResources = resources.map { it.take(40) }.take(20)
            val safeProfiles = assignedProfileIds.map(::sanitizeDocId).take(20)
            val safePlacement = com.example.data.model.normalizeAddonPlacement(catalogPlacement)
            val safeCatalogIds = enabledCatalogIds.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(50)
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "addonKey" to addonKey.ifBlank { docId }.take(200),
                        "name" to name.ifBlank { "Add-on" }.take(100),
                        "manifestUrl" to manifestUrl.take(1500),
                        "description" to description.take(500),
                        "logoUrl" to logoUrl.take(1000),
                        "types" to safeTypes,
                        "resources" to safeResources,
                        "enabled" to true,
                        "assignedProfileIds" to safeProfiles,
                        "catalogPlacement" to safePlacement,
                        "enabledCatalogIds" to safeCatalogIds,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to name.ifBlank { "Add-on" }.take(100),
                        "manifestUrl" to manifestUrl.take(1500),
                        "description" to description.take(500),
                        "logoUrl" to logoUrl.take(1000),
                        "types" to safeTypes,
                        "resources" to safeResources,
                        "enabled" to true,
                        "assignedProfileIds" to safeProfiles,
                        "catalogPlacement" to safePlacement,
                        "enabledCatalogIds" to safeCatalogIds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateAddonVisibility(
        userId: String,
        addonId: String,
        enabled: Boolean,
        assignedProfileIds: List<String>,
        catalogPlacement: String,
        enabledCatalogIds: List<String>
    ): Result<Unit> {
        val safeId = sanitizeDocId(addonId)
        val path = "users/$userId/addons/$safeId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val safeCatalogIds = enabledCatalogIds.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(50)
            db.collection("users").document(uid).collection("addons").document(safeId)
                .update(
                    mapOf(
                        "enabled" to enabled,
                        "assignedProfileIds" to assignedProfileIds.map(::sanitizeDocId).take(20),
                        "catalogPlacement" to com.example.data.model.normalizeAddonPlacement(catalogPlacement),
                        "enabledCatalogIds" to safeCatalogIds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteAddon(userId: String, addonId: String): Result<Unit> {
        val safeId = sanitizeDocId(addonId)
        val path = "users/$userId/addons/$safeId"
        return try {
            val uid = requireVerifiedOwner(userId)
            db.collection("users").document(uid).collection("addons").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        val cleanName = name.trim().take(80)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Source name is required."))
        val validType = when (sourceType) {
            "m3u" -> "m3u"
            "web" -> "web"
            "blackout" -> "blackout"
            else -> "xtream"
        }
        val cleanServiceId = if (validType == "blackout") serviceId.trim().take(120) else ""
        if (validType == "blackout" && cleanServiceId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Blackout service ID is required."))
        }
        val resolvedServerUrl = when (validType) {
            "web" -> com.example.data.remote.WebPortalUrlValidator.normalizeAndValidate(serverUrl)
                .getOrElse { return Result.failure(it) }
            "blackout" -> com.example.data.remote.BlackoutBackendManager.normalizeAndValidateBackendUrl(serverUrl)
                .getOrElse { return Result.failure(it) }
            else -> serverUrl.trim().take(1500)
        }
        val docId = existingId?.let(::sanitizeDocId) ?: "iptv_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$userId/iptvSources/$docId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid).collection("iptvSources").document(docId)
            if (existingId == null) {
                docRef.set(
                    mapOf(
                        "name" to cleanName,
                        "sourceType" to validType,
                        "serverUrl" to resolvedServerUrl,
                        "username" to if (validType == "web") "" else username.trim().take(200),
                        "password" to if (validType == "web") "" else password.trim().take(200),
                        "m3uUrl" to if (validType == "web" || validType == "blackout") "" else m3uUrl.trim().take(2000),
                        "epgUrl" to if (validType == "web") "" else epgUrl.trim().take(2000),
                        "serviceId" to cleanServiceId,
                        "enabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "sourceType" to validType,
                        "serverUrl" to resolvedServerUrl,
                        "username" to if (validType == "web") "" else username.trim().take(200),
                        "password" to if (validType == "web") "" else password.trim().take(200),
                        "m3uUrl" to if (validType == "web" || validType == "blackout") "" else m3uUrl.trim().take(2000),
                        "epgUrl" to if (validType == "web") "" else epgUrl.trim().take(2000),
                        "serviceId" to cleanServiceId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleIptvSource(userId: String, sourceId: String, enabled: Boolean): Result<Unit> {
        val safeId = sanitizeDocId(sourceId)
        val path = "users/$userId/iptvSources/$safeId"
        return try {
            val uid = requireVerifiedOwner(userId)
            db.collection("users").document(uid).collection("iptvSources").document(safeId)
                .update(
                    mapOf(
                        "enabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteIptvSource(userId: String, sourceId: String): Result<Unit> {
        val safeId = sanitizeDocId(sourceId)
        val path = "users/$userId/iptvSources/$safeId"
        return try {
            val uid = requireVerifiedOwner(userId)
            db.collection("users").document(uid).collection("iptvSources").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override fun observeAccountAutoPlayDefaults(userId: String): Flow<AccountAutoPlayDefaults?> = flow {
        requireVerifiedOwner(userId)
        val path = "users/$userId/settings/accountDefaults"
        emitAll(
            db.collection("users").document(userId)
                .collection("settings").document(ACCOUNT_DEFAULTS_DOC_ID)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else parseAccountDefaultsSnapshot(snap)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override fun observeDevices(userId: String): Flow<List<DevicePlaybackProfile>> =
        observeUserCollection(userId, "users/$userId/devices") {
            db.collection("users").document(userId).collection("devices")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull(::parseDeviceSnapshot)
                        .sortedByDescending { it.lastActiveAtMs }
                }
        }

    override suspend fun saveAccountAutoPlayDefaults(userId: String, config: AutoPlayConfig): Result<Unit> {
        val path = "users/$userId/settings/$ACCOUNT_DEFAULTS_DOC_ID"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid)
                .collection("settings").document(ACCOUNT_DEFAULTS_DOC_ID)
            val existing = docRef.get().await()
            val configMap = config.normalized().toFirestoreMap()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "config" to configMap,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "config" to configMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertDeviceProfile(userId: String, profile: DevicePlaybackProfile): Result<Unit> {
        val safeDeviceId = sanitizeDocId(profile.deviceId)
        val cleanName = profile.displayName.trim().ifBlank { "My Device" }.take(50)
        val cleanType = DeviceFormFactor.fromKey(profile.deviceType).key
        val cleanSpeed = profile.measuredSpeedMbps.coerceIn(0.0, 10_000.0)
        val cleanSpeedAt = profile.speedMeasuredAtMs.coerceAtLeast(0L)
        val cleanLastActive = profile.lastActiveAtMs.coerceAtLeast(0L)
        val hardwareMap = profile.hardwareSummary.normalized().toFirestoreMap()
        val configMap = profile.config.normalized().toFirestoreMap()
        val path = "users/$userId/devices/$safeDeviceId"
        return try {
            val uid = requireVerifiedOwner(userId)
            val docRef = db.collection("users").document(uid)
                .collection("devices").document(safeDeviceId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "deviceId" to safeDeviceId,
                        "displayName" to cleanName,
                        "deviceType" to cleanType,
                        "measuredSpeedMbps" to cleanSpeed,
                        "speedMeasuredAtMs" to cleanSpeedAt,
                        "hardwareSummary" to hardwareMap,
                        "config" to configMap,
                        "lastActiveAtMs" to cleanLastActive,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "deviceType" to cleanType,
                        "measuredSpeedMbps" to cleanSpeed,
                        "speedMeasuredAtMs" to cleanSpeedAt,
                        "hardwareSummary" to hardwareMap,
                        "config" to configMap,
                        "lastActiveAtMs" to cleanLastActive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun renameDevice(userId: String, deviceId: String, newName: String): Result<Unit> {
        val safeDeviceId = sanitizeDocId(deviceId)
        val cleanName = newName.trim().take(50)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Device name is required."))
        val path = "users/$userId/devices/$safeDeviceId"
        return try {
            val uid = requireVerifiedOwner(userId)
            db.collection("users").document(uid)
                .collection("devices").document(safeDeviceId)
                .update(
                    mapOf(
                        "displayName" to cleanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDeviceProfile(userId: String, deviceId: String): Result<Unit> {
        val safeDeviceId = sanitizeDocId(deviceId)
        val path = "users/$userId/devices/$safeDeviceId"
        return try {
            val uid = requireVerifiedOwner(userId)
            db.collection("users").document(uid)
                .collection("devices").document(safeDeviceId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseAccountDefaultsSnapshot(snap: DocumentSnapshot): AccountAutoPlayDefaults {
        val data = snap.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
        val configMap = data["config"] as? Map<String, Any?>
        return AccountAutoPlayDefaults(
            id = snap.id,
            config = AutoPlayConfig.fromFirestoreMap(configMap),
            createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseDeviceSnapshot(snap: DocumentSnapshot): DevicePlaybackProfile? {
        val data = snap.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        val devId = (data["deviceId"] as? String)?.takeIf { it.isNotBlank() } ?: snap.id
        return DevicePlaybackProfile(
            id = snap.id,
            deviceId = devId,
            displayName = (data["displayName"] as? String)?.ifBlank { "My Device" } ?: "My Device",
            deviceType = DeviceFormFactor.fromKey(data["deviceType"] as? String).key,
            measuredSpeedMbps = (data["measuredSpeedMbps"] as? Number)?.toDouble() ?: 0.0,
            speedMeasuredAtMs = (data["speedMeasuredAtMs"] as? Number)?.toLong() ?: 0L,
            hardwareSummary = DeviceHardwareCapabilities.fromFirestoreMap(
                data["hardwareSummary"] as? Map<String, Any?>
            ),
            config = AutoPlayConfig.fromFirestoreMap(data["config"] as? Map<String, Any?>),
            lastActiveAtMs = (data["lastActiveAtMs"] as? Number)?.toLong() ?: 0L,
            createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    companion object {
        const val ACCOUNT_DEFAULTS_DOC_ID = "accountDefaults"
        fun sanitizeDocId(raw: String): String {
            val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
            return cleaned.ifBlank { "item_${raw.hashCode().toUInt()}" }.take(120)
        }

        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
