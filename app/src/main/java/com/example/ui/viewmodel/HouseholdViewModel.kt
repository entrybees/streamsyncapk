package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.remote.StremioAddonClient
import com.example.data.repository.HouseholdDataSource
import com.example.data.repository.HouseholdRepository
import kotlinx.coroutines.flow.firstOrNull
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HouseholdViewModel(
    private val repository: HouseholdDataSource,
    private val addonClient: StremioAddonClient,
    private val currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    private val appContext: Context? = null
) : ViewModel() {

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val profilesState: StateFlow<UiState<List<UserProfile>>> =
        repository.observeProfiles(currentUserId)
            .toUiState("profiles")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val addonsState: StateFlow<UiState<List<StremioAddon>>> =
        repository.observeAddons(currentUserId)
            .toUiState("addons")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val iptvSourcesState: StateFlow<UiState<List<IptvSource>>> =
        repository.observeIptvSources(currentUserId)
            .toUiState("iptvSources")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val accountAutoPlayDefaults: StateFlow<AutoPlayConfig> =
        repository.observeAccountAutoPlayDefaults(currentUserId)
            .map { it?.config ?: AutoPlayConfig() }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w("HouseholdVM", "Error observing accountAutoPlayDefaults", firestoreError ?: error)
                emit(AutoPlayConfig())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AutoPlayConfig())

    val devicesState: StateFlow<UiState<List<DevicePlaybackProfile>>> =
        repository.observeDevices(currentUserId)
            .toUiState("devices")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeProfile: StateFlow<UserProfile?> =
        combine(profilesState, _activeProfileId) { state, selectedId ->
            if (state is UiState.Success && selectedId != null) {
                state.data.firstOrNull { it.id == selectedId }
            } else {
                null
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val watchHistoryState: StateFlow<UiState<List<WatchHistoryEntry>>> =
        _activeProfileId.flatMapLatest { profileId ->
            if (profileId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeWatchHistory(currentUserId, profileId).toUiState("watchHistory")
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val watchlistState: StateFlow<UiState<List<WatchlistEntry>>> =
        _activeProfileId.flatMapLatest { profileId ->
            if (profileId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeWatchlist(currentUserId, profileId).toUiState("watchlist")
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val iptvFavoritesState: StateFlow<UiState<List<IptvFavorite>>> =
        _activeProfileId.flatMapLatest { profileId ->
            if (profileId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeIptvFavorites(currentUserId, profileId).toUiState("iptvFavorites")
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    private val manuallyRemovedLibraryIdsByProfile = mutableMapOf<String, MutableSet<String>>()
    private val autoAddAttemptedKeys = mutableSetOf<String>()
    private val initialLibraryScanCompletedProfiles = mutableSetOf<String>()

    private fun loadManuallyRemovedLibraryIds(profileId: String): MutableSet<String> {
        return manuallyRemovedLibraryIdsByProfile.getOrPut(profileId) {
            val prefs = appContext?.getSharedPreferences(AUTO_LIBRARY_PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs?.getStringSet("removed_$profileId", emptySet()).orEmpty()
            saved.toMutableSet()
        }
    }

    private fun recordManuallyRemovedFromLibrary(profileId: String, mediaId: String) {
        val set = loadManuallyRemovedLibraryIds(profileId)
        if (set.add(mediaId)) {
            appContext?.getSharedPreferences(AUTO_LIBRARY_PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putStringSet("removed_$profileId", set.toSet())
                ?.apply()
        }
    }

    private fun clearManuallyRemovedFromLibrary(profileId: String, mediaId: String) {
        val set = loadManuallyRemovedLibraryIds(profileId)
        if (set.remove(mediaId)) {
            appContext?.getSharedPreferences(AUTO_LIBRARY_PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putStringSet("removed_$profileId", set.toSet())
                ?.apply()
        }
    }

    init {
        viewModelScope.launch {
            repository.ensureHouseholdInitialized(currentUserId, userDisplayName, userEmail)
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to initialize household."
                }
        }
        viewModelScope.launch {
            combine(_activeProfileId, watchHistoryState, watchlistState) { profileId, historySt, watchlistSt ->
                Triple(profileId, historySt, watchlistSt)
            }.collect { (profileId, historySt, watchlistSt) ->
                if (profileId.isNullOrBlank()) return@collect
                if (historySt !is UiState.Success || watchlistSt !is UiState.Success) return@collect

                val existingWatchlistIds = watchlistSt.data.map { it.mediaId }.toSet()
                val manuallyRemovedIds = loadManuallyRemovedLibraryIds(profileId)
                val isSubsequentUpdate = initialLibraryScanCompletedProfiles.contains(profileId)

                val candidates = historySt.data.filter { entry ->
                    val attemptKey = "$profileId:${entry.mediaId}"
                    !autoAddAttemptedKeys.contains(attemptKey) &&
                        shouldAutoAddSeriesToLibrary(
                            entry = entry,
                            existingWatchlistIds = existingWatchlistIds,
                            manuallyRemovedIds = manuallyRemovedIds
                        )
                }

                initialLibraryScanCompletedProfiles.add(profileId)

                for (entry in candidates) {
                    val attemptKey = "$profileId:${entry.mediaId}"
                    autoAddAttemptedKeys.add(attemptKey)
                    val res = repository.toggleWatchlist(
                        userId = currentUserId,
                        profileId = profileId,
                        mediaId = entry.mediaId,
                        mediaType = "series",
                        title = entry.title,
                        posterUrl = entry.posterUrl,
                        releaseYear = "",
                        currentlyInList = false
                    )
                    if (res.isSuccess && isSubsequentUpdate) {
                        _bannerMessage.value = "Added ${entry.title} to your Library for new episode alerts."
                    } else if (res.isFailure) {
                        autoAddAttemptedKeys.remove(attemptKey)
                    }
                }
            }
        }
    }

    fun selectProfile(profileId: String) {
        _activeProfileId.value = profileId
    }

    fun clearActiveProfile() {
        _activeProfileId.value = null
    }

    fun verifyProfilePin(profile: UserProfile, enteredPin: String): Boolean {
        if (!profile.hasPin) return true
        return HouseholdRepository.sha256Hex(enteredPin) == profile.pinHash
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun saveProfile(
        existingProfile: UserProfile?,
        name: String,
        colorHex: String,
        iconKey: String,
        rawPin: String,
        clearPin: Boolean,
        kidsMode: Boolean,
        autoSelect: Boolean = false
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveProfile(
                userId = currentUserId,
                existingProfileId = existingProfile?.id,
                name = name,
                avatarColorHex = colorHex,
                avatarIcon = iconKey,
                rawPin = rawPin,
                clearPin = clearPin,
                existingPinHash = existingProfile?.pinHash.orEmpty(),
                kidsMode = kidsMode
            )
            _isBusy.value = false
            result.onSuccess { profileId ->
                if (autoSelect) _activeProfileId.value = profileId
                _bannerMessage.value = if (existingProfile == null) "Profile created." else "Profile updated."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not save profile."
            }
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteProfile(currentUserId, profileId)
            _isBusy.value = false
            result.onSuccess {
                if (_activeProfileId.value == profileId) {
                    _activeProfileId.value = null
                }
                _bannerMessage.value = "Profile deleted."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to delete profile."
            }
        }
    }

    fun savePlaybackProgress(request: PlaybackRequest, positionMs: Long, durationMs: Long) {
        val profileId = _activeProfileId.value ?: return
        if (request.isLive || request.mediaId.isBlank()) return
        viewModelScope.launch {
            repository.upsertWatchHistory(currentUserId, profileId, request, positionMs, durationMs)
        }
    }

    fun toggleWatchedStatus(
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
    ) {
        val profileId = _activeProfileId.value ?: return
        if (mediaId.isBlank()) return
        viewModelScope.launch {
            repository.toggleWatchedStatus(
                userId = currentUserId,
                profileId = profileId,
                mediaId = mediaId,
                mediaType = mediaType,
                title = title,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                episodeId = episodeId,
                episodeTitle = episodeTitle,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                markAsWatched = markAsWatched
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update watched status."
            }
        }
    }

    fun removeFromContinueWatching(itemId: String) {
        val profileId = _activeProfileId.value ?: return
        viewModelScope.launch {
            repository.removeWatchHistory(currentUserId, profileId, itemId)
        }
    }

    fun toggleWatchlist(
        mediaId: String,
        mediaType: String,
        title: String,
        posterUrl: String,
        releaseYear: String,
        currentlyInList: Boolean
    ) {
        val profileId = _activeProfileId.value ?: return
        if (currentlyInList) {
            recordManuallyRemovedFromLibrary(profileId, mediaId)
        } else {
            clearManuallyRemovedFromLibrary(profileId, mediaId)
        }
        viewModelScope.launch {
            repository.toggleWatchlist(
                userId = currentUserId,
                profileId = profileId,
                mediaId = mediaId,
                mediaType = mediaType,
                title = title,
                posterUrl = posterUrl,
                releaseYear = releaseYear,
                currentlyInList = currentlyInList
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update Library."
            }
        }
    }

    fun toggleIptvFavorite(channel: IptvChannel, currentlyFavorite: Boolean) {
        val profileId = _activeProfileId.value ?: return
        viewModelScope.launch {
            repository.toggleIptvFavorite(
                userId = currentUserId,
                profileId = profileId,
                channel = channel,
                currentlyFavorite = currentlyFavorite
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update channel favorite."
            }
        }
    }

    fun installStremioAddon(
        rawUrl: String,
        assignedProfileIds: List<String>,
        catalogPlacement: String = com.example.data.model.ADDON_PLACEMENT_HOME
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val resolvedUrl = com.example.data.remote.StremioDeepLinkParser
                .extractFromWebOrStremioUrl(rawUrl) ?: rawUrl
            val manifestResult = addonClient.fetchManifest(resolvedUrl)
            manifestResult.onSuccess { (normalizedUrl, manifest) ->
                val saveRes = repository.saveAddon(
                    userId = currentUserId,
                    addonKey = manifest.id,
                    name = manifest.name,
                    manifestUrl = normalizedUrl,
                    description = manifest.description,
                    logoUrl = manifest.logo.orEmpty(),
                    types = manifest.types,
                    resources = manifest.extractedResourceNames(),
                    assignedProfileIds = assignedProfileIds,
                    catalogPlacement = catalogPlacement
                )
                saveRes.onSuccess {
                    _bannerMessage.value = "Installed ${manifest.name}."
                }.onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to save add-on."
                }
            }.onFailure { err ->
                _bannerMessage.value = "Could not load manifest: ${err.localizedMessage ?: "Invalid URL"}"
            }
            _isBusy.value = false
        }
    }

    fun installValidatedStremioAddon(
        normalizedManifestUrl: String,
        manifest: com.example.data.model.StremioManifestDto,
        assignedProfileIds: List<String>,
        catalogPlacement: String = com.example.data.model.ADDON_PLACEMENT_HOME
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val saveRes = repository.saveAddon(
                userId = currentUserId,
                addonKey = manifest.id,
                name = manifest.name,
                manifestUrl = normalizedManifestUrl,
                description = manifest.description,
                logoUrl = manifest.logo.orEmpty(),
                types = manifest.types,
                resources = manifest.extractedResourceNames(),
                assignedProfileIds = assignedProfileIds,
                catalogPlacement = catalogPlacement
            )
            saveRes.onSuccess {
                _bannerMessage.value = "Installed ${manifest.name}."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to save add-on."
            }
            _isBusy.value = false
        }
    }

    fun updateAddonVisibility(
        addon: StremioAddon,
        enabled: Boolean,
        assignedProfileIds: List<String>,
        catalogPlacement: String = addon.normalizedCatalogPlacement,
        enabledCatalogIds: List<String> = addon.enabledCatalogIds
    ) {
        viewModelScope.launch {
            repository.updateAddonVisibility(
                userId = currentUserId,
                addonId = addon.id,
                enabled = enabled,
                assignedProfileIds = assignedProfileIds,
                catalogPlacement = catalogPlacement,
                enabledCatalogIds = enabledCatalogIds
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not update add-on."
            }
        }
    }

    fun saveBlackoutOriginalsConfig(
        existingAddon: StremioAddon?,
        enabled: Boolean,
        assignedProfileIds: List<String>,
        catalogPlacement: String,
        enabledCatalogIds: List<String>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = if (existingAddon != null) {
                repository.updateAddonVisibility(
                    userId = currentUserId,
                    addonId = existingAddon.id,
                    enabled = enabled,
                    assignedProfileIds = assignedProfileIds,
                    catalogPlacement = catalogPlacement,
                    enabledCatalogIds = enabledCatalogIds
                )
            } else {
                val saveRes = repository.saveAddon(
                    userId = currentUserId,
                    addonKey = com.example.data.remote.BlackoutOriginalsCatalogRegistry.ADDON_KEY,
                    name = com.example.data.remote.BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
                    manifestUrl = com.example.data.remote.BlackoutOriginalsCatalogRegistry.MANIFEST_URL,
                    description = com.example.data.remote.BlackoutOriginalsCatalogRegistry.DESCRIPTION,
                    logoUrl = "",
                    types = listOf("movie", "series"),
                    resources = listOf("catalog"),
                    assignedProfileIds = assignedProfileIds,
                    catalogPlacement = catalogPlacement,
                    enabledCatalogIds = enabledCatalogIds
                )
                if (saveRes.isSuccess && !enabled) {
                    repository.updateAddonVisibility(
                        userId = currentUserId,
                        addonId = com.example.data.remote.BlackoutOriginalsCatalogRegistry.ADDON_KEY,
                        enabled = false,
                        assignedProfileIds = assignedProfileIds,
                        catalogPlacement = catalogPlacement,
                        enabledCatalogIds = enabledCatalogIds
                    )
                } else {
                    saveRes
                }
            }
            res.onSuccess {
                _bannerMessage.value = if (enabled) {
                    "Updated Blackout Originals."
                } else {
                    "Blackout Originals paused."
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not update Blackout Originals."
            }
            _isBusy.value = false
        }
    }

    fun deleteAddon(addonId: String) {
        viewModelScope.launch {
            repository.deleteAddon(currentUserId, addonId)
                .onSuccess { _bannerMessage.value = "Add-on removed." }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed to remove add-on." }
        }
    }

    fun saveIptvSource(
        existingId: String?,
        name: String,
        sourceType: String,
        serverUrl: String,
        username: String,
        password: String,
        m3uUrl: String,
        epgUrl: String,
        serviceId: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveIptvSource(
                userId = currentUserId,
                existingId = existingId,
                name = name,
                sourceType = sourceType,
                serverUrl = serverUrl,
                username = username,
                password = password,
                m3uUrl = m3uUrl,
                epgUrl = epgUrl,
                serviceId = serviceId
            ).onSuccess {
                _bannerMessage.value = if (sourceType == "blackout") {
                    "Blackout source saved."
                } else {
                    "IPTV source saved."
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to save IPTV source."
            }
            _isBusy.value = false
        }
    }

    fun toggleIptvSource(sourceId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleIptvSource(currentUserId, sourceId, enabled)
        }
    }

    fun deleteIptvSource(sourceId: String) {
        viewModelScope.launch {
            repository.deleteIptvSource(currentUserId, sourceId)
                .onSuccess { _bannerMessage.value = "IPTV source removed." }
        }
    }

    /**
     * Registers this device on first sign-in (inheriting current Account Defaults) or restores
     * its existing independent configuration on returning sign-in without overwriting user preferences.
     */
    fun registerOrRestoreDevice(
        deviceId: String,
        defaultDisplayName: String,
        formFactor: DeviceFormFactor,
        hardwareCapabilities: DeviceHardwareCapabilities,
        initialMeasuredSpeedMbps: Double = 0.0,
        cachedLocalProfile: DevicePlaybackProfile? = null,
        onSynced: (DevicePlaybackProfile) -> Unit = {}
    ) {
        viewModelScope.launch {
            val existingDevices = runCatching {
                repository.observeDevices(currentUserId).firstOrNull().orEmpty()
            }.getOrDefault(emptyList())
            val safeId = HouseholdRepository.sanitizeDocId(deviceId)
            val remoteExisting = existingDevices.firstOrNull { it.deviceId == safeId || it.id == safeId }
            val nowMs = System.currentTimeMillis()

            val targetProfile = if (remoteExisting != null) {
                remoteExisting.copy(
                    deviceId = safeId,
                    hardwareSummary = hardwareCapabilities.normalized(),
                    measuredSpeedMbps = if (remoteExisting.measuredSpeedMbps > 0.0) {
                        remoteExisting.measuredSpeedMbps
                    } else {
                        initialMeasuredSpeedMbps.coerceAtLeast(0.0)
                    },
                    speedMeasuredAtMs = if (remoteExisting.measuredSpeedMbps > 0.0) {
                        remoteExisting.speedMeasuredAtMs
                    } else if (initialMeasuredSpeedMbps > 0.0) {
                        nowMs
                    } else {
                        0L
                    },
                    lastActiveAtMs = nowMs
                )
            } else {
                val inheritedDefaults = runCatching {
                    repository.observeAccountAutoPlayDefaults(currentUserId).firstOrNull()?.config
                }.getOrNull() ?: AutoPlayConfig()
                val seededConfig = cachedLocalProfile?.config ?: inheritedDefaults
                DevicePlaybackProfile(
                    id = safeId,
                    deviceId = safeId,
                    displayName = cachedLocalProfile?.displayName?.takeIf { it.isNotBlank() }
                        ?: defaultDisplayName.ifBlank { "My Device" },
                    deviceType = formFactor.key,
                    measuredSpeedMbps = cachedLocalProfile?.measuredSpeedMbps?.takeIf { it > 0.0 }
                        ?: initialMeasuredSpeedMbps.coerceAtLeast(0.0),
                    speedMeasuredAtMs = if ((cachedLocalProfile?.measuredSpeedMbps ?: initialMeasuredSpeedMbps) > 0.0) {
                        nowMs
                    } else {
                        0L
                    },
                    hardwareSummary = hardwareCapabilities.normalized(),
                    config = seededConfig.normalized(),
                    lastActiveAtMs = nowMs
                )
            }

            repository.upsertDeviceProfile(currentUserId, targetProfile)
                .onSuccess { onSynced(targetProfile) }
                .onFailure { err ->
                    Log.w("HouseholdVM", "Failed to sync device profile $safeId", err)
                }
        }
    }

    fun saveAccountAutoPlayDefaults(config: AutoPlayConfig) {
        viewModelScope.launch {
            repository.saveAccountAutoPlayDefaults(currentUserId, config.normalized())
                .onSuccess { _bannerMessage.value = "Account defaults saved for new devices." }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to save account defaults."
                }
        }
    }

    fun updateDeviceProfile(
        profile: DevicePlaybackProfile,
        silent: Boolean = false,
        onSaved: (DevicePlaybackProfile) -> Unit = {}
    ) {
        val updated = profile.copy(
            config = profile.config.normalized(),
            hardwareSummary = profile.hardwareSummary.normalized(),
            lastActiveAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.upsertDeviceProfile(currentUserId, updated)
                .onSuccess {
                    onSaved(updated)
                    if (!silent) {
                        _bannerMessage.value = "Saved playback settings for ${updated.displayName}."
                    }
                }
                .onFailure { err ->
                    if (!silent) {
                        _bannerMessage.value = err.localizedMessage ?: "Failed to save device settings."
                    }
                }
        }
    }

    fun renameDevice(deviceId: String, newName: String) {
        val clean = newName.trim().take(50)
        if (clean.isEmpty()) {
            _bannerMessage.value = "Device name cannot be empty."
            return
        }
        viewModelScope.launch {
            repository.renameDevice(currentUserId, deviceId, clean)
                .onSuccess { _bannerMessage.value = "Renamed device to $clean." }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to rename device."
                }
        }
    }

    fun resetDeviceToAccountDefaults(
        device: DevicePlaybackProfile,
        onReset: (DevicePlaybackProfile) -> Unit = {}
    ) {
        viewModelScope.launch {
            val defaults = runCatching {
                repository.observeAccountAutoPlayDefaults(currentUserId).firstOrNull()?.config
            }.getOrNull() ?: accountAutoPlayDefaults.value
            val resetProfile = device.copy(
                config = defaults.normalized(),
                lastActiveAtMs = System.currentTimeMillis()
            )
            repository.upsertDeviceProfile(currentUserId, resetProfile)
                .onSuccess {
                    onReset(resetProfile)
                    _bannerMessage.value = "Reset ${device.displayName} to Account Defaults."
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to reset device settings."
                }
        }
    }

    fun removeRegisteredDevice(deviceId: String) {
        viewModelScope.launch {
            repository.deleteDeviceProfile(currentUserId, deviceId)
                .onSuccess { _bannerMessage.value = "Device removed." }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to remove device."
                }
        }
    }

    private fun <T> Flow<List<T>>.toUiState(label: String): Flow<UiState<List<T>>> =
        this.map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("HouseholdVM", "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
}

private const val AUTO_LIBRARY_PREFS_NAME = "streamsync_auto_library_prefs"
internal const val AUTO_LIBRARY_MIN_EPISODES = 2

internal fun countWatchedSeriesEpisodes(entry: WatchHistoryEntry): Int {
    if (!entry.mediaType.equals("series", ignoreCase = true)) return 0
    val distinctIds = LinkedHashSet<String>()
    entry.watchedEpisodeIds.forEach { id ->
        if (id.isNotBlank()) distinctIds.add(id)
    }
    val engagedCurrentEp = entry.completed ||
        entry.progressFraction >= WatchHistoryEntry.WATCHED_THRESHOLD ||
        entry.positionMs >= 120_000L
    if (entry.episodeId.isNotBlank() && engagedCurrentEp) {
        distinctIds.add(entry.episodeId)
    }
    if (distinctIds.isNotEmpty()) {
        return distinctIds.size
    }
    return when {
        entry.seasonNumber >= 2L -> AUTO_LIBRARY_MIN_EPISODES
        entry.seasonNumber == 1L && entry.episodeNumber >= AUTO_LIBRARY_MIN_EPISODES.toLong() && engagedCurrentEp ->
            entry.episodeNumber.toInt()
        else -> 0
    }
}

internal fun shouldAutoAddSeriesToLibrary(
    entry: WatchHistoryEntry,
    existingWatchlistIds: Set<String>,
    manuallyRemovedIds: Set<String>,
    minEpisodes: Int = AUTO_LIBRARY_MIN_EPISODES
): Boolean {
    if (!entry.mediaType.equals("series", ignoreCase = true)) return false
    if (entry.mediaId.isBlank() || entry.title.isBlank()) return false
    if (existingWatchlistIds.contains(entry.mediaId)) return false
    if (manuallyRemovedIds.contains(entry.mediaId)) return false
    return countWatchedSeriesEpisodes(entry) >= minEpisodes
}
