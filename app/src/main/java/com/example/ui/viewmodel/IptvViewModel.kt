package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.IptvCategory
import com.example.data.model.IptvChannel
import com.example.data.model.IptvProgram
import com.example.data.model.IptvSource
import com.example.data.remote.BlackoutServiceInfo
import com.example.data.remote.BlackoutSourceStatus
import com.example.data.remote.IptvClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

data class IptvCatalogData(
    val categories: List<IptvCategory>,
    val channels: List<IptvChannel>,
    val sourceErrors: List<String> = emptyList()
)

class IptvViewModel(
    private val iptvClient: IptvClient = IptvClient()
) : ViewModel() {

    private val _iptvState = MutableStateFlow<UiState<IptvCatalogData>>(
        UiState.Success(IptvCatalogData(emptyList(), emptyList()))
    )
    val iptvState: StateFlow<UiState<IptvCatalogData>> = _iptvState.asStateFlow()

    val blackoutStatuses: StateFlow<Map<String, BlackoutSourceStatus>> =
        iptvClient.blackoutManager.sourceStatuses

    private val _selectedCategory = MutableStateFlow("ALL")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private var lastSourceSignature: String = ""
    @Volatile
    private var enabledSourcesById: Map<String, IptvSource> = emptyMap()
    private val inFlightGuideKeys = ConcurrentHashMap.newKeySet<String>()
    private val guideAttemptTimestamps = ConcurrentHashMap<String, Pair<Long, Boolean>>()
    private val guideFetchSemaphore = Semaphore(permits = MAX_CONCURRENT_GUIDE_FETCHES)
    private val pendingGuidePatches = ConcurrentHashMap<String, List<IptvProgram>>()
    private var patchFlushJob: Job? = null
    private var backgroundPrefetchJob: Job? = null

    fun syncSources(sources: List<IptvSource>, forceRefresh: Boolean = false) {
        val enabled = sources.filter { it.enabled && !it.isWebPortal }
        enabledSourcesById = enabled.associateBy { it.id }

        val sig = enabled.joinToString("|") {
            "${it.id}:${it.sourceType}:${it.serverUrl}:${it.serviceId}:${it.username}:${it.password.hashCode()}:${it.m3uUrl}:${it.epgUrl}"
        }
        if (!forceRefresh && sig == lastSourceSignature) return
        lastSourceSignature = sig

        pauseBackgroundGuidePrefetch()
        if (forceRefresh) {
            guideAttemptTimestamps.clear()
            pendingGuidePatches.clear()
        }

        if (enabled.isEmpty()) {
            _iptvState.value = UiState.Success(IptvCatalogData(emptyList(), emptyList()))
            return
        }

        viewModelScope.launch {
            _iptvState.value = UiState.Loading
            try {
                val results = coroutineScope {
                    enabled.map { src ->
                        async { src.name to iptvClient.loadSource(src) }
                    }.awaitAll()
                }
                val allCategories = mutableListOf<IptvCategory>()
                val seenCatNames = mutableSetOf<String>()
                val allChannels = mutableListOf<IptvChannel>()
                val errors = mutableListOf<String>()

                for ((name, res) in results) {
                    res.onSuccess { loaded ->
                        loaded.categories.forEach { cat ->
                            if (seenCatNames.add(cat.name)) {
                                allCategories.add(cat)
                            }
                        }
                        allChannels.addAll(loaded.channels)
                    }.onFailure { err ->
                        errors.add("$name: ${err.localizedMessage ?: "Connection failed"}")
                    }
                }

                val numberedChannels = allChannels.mapIndexed { idx, ch ->
                    if (ch.channelNumber > 0) ch else ch.copy(channelNumber = idx + 1)
                }

                val nowMs = System.currentTimeMillis()
                numberedChannels.forEach { ch ->
                    if (ch.programs.isNotEmpty()) {
                        guideAttemptTimestamps[ch.channelKey] = nowMs to true
                    }
                }

                if (numberedChannels.isEmpty() && errors.isNotEmpty()) {
                    _iptvState.value = UiState.Error(errors.joinToString("\n"))
                } else {
                    _iptvState.value = UiState.Success(
                        IptvCatalogData(
                            categories = allCategories,
                            channels = numberedChannels,
                            sourceErrors = errors
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _iptvState.value = UiState.Error(e.localizedMessage ?: "Failed to load IPTV channels.")
            }
        }
    }

    suspend fun discoverBlackoutServices(backendUrl: String): Result<List<BlackoutServiceInfo>> =
        iptvClient.blackoutManager.discoverServices(backendUrl)

    suspend fun verifyBlackoutLogin(
        backendUrl: String,
        serviceId: String,
        username: String,
        password: String
    ): Result<BlackoutServiceInfo> =
        iptvClient.blackoutManager.verifyLogin(backendUrl, serviceId, username, password)

    fun reconnectBlackoutSource(source: IptvSource, allSources: List<IptvSource>) {
        iptvClient.blackoutManager.clearSession(source.id)
        syncSources(allSources, forceRefresh = true)
    }

    fun clearBlackoutSession(sourceId: String) {
        pauseBackgroundGuidePrefetch()
        iptvClient.blackoutManager.clearSession(sourceId)
        guideAttemptTimestamps.keys.removeIf { it.startsWith("${sourceId}_") }
    }

    fun clearAllBlackoutSessions() {
        pauseBackgroundGuidePrefetch()
        iptvClient.blackoutManager.clearAllSessions()
        guideAttemptTimestamps.clear()
        pendingGuidePatches.clear()
    }

    /**
     * Loads EPG guide entries for a focused or active Blackout channel via [BlackoutGuideRepository]
     * and patches the in-memory channel list in place without disrupting scroll state.
     */
    fun ensureGuideLoadedForChannel(channel: IptvChannel, forceRefresh: Boolean = false) {
        val source = enabledSourcesById[channel.sourceId] ?: return
        if (!source.isBlackout) return
        if (!forceRefresh && !needsGuideFetch(channel)) return
        if (!inFlightGuideKeys.add(channel.channelKey)) return

        viewModelScope.launch {
            try {
                fetchAndQueueChannelGuide(source, channel, forceRefresh = forceRefresh, flushImmediately = true)
            } finally {
                inFlightGuideKeys.remove(channel.channelKey)
            }
        }
    }

    /**
     * Automatically loads EPG guides for all currently visible rows first (fast, up to 3 concurrent),
     * then gently trickles through background rows (Favorites, Recents, rest of active category)
     * with conservative throttling so it never starves live video playback or hits server rate limits.
     */
    fun prefetchGuidesForVisibleAndBackground(
        visibleChannels: List<IptvChannel>,
        backgroundChannels: List<IptvChannel>
    ) {
        backgroundPrefetchJob?.cancel()
        val seenKeys = LinkedHashSet<String>()
        val visibleQueue = buildList {
            for (ch in visibleChannels) {
                val src = enabledSourcesById[ch.sourceId] ?: continue
                if (!src.isBlackout) continue
                if (!needsGuideFetch(ch)) continue
                if (seenKeys.add(ch.channelKey)) {
                    add(src to ch)
                    if (size >= MAX_VISIBLE_PREFETCH) break
                }
            }
        }
        val backgroundQueue = buildList {
            for (ch in backgroundChannels) {
                val src = enabledSourcesById[ch.sourceId] ?: continue
                if (!src.isBlackout) continue
                if (!needsGuideFetch(ch)) continue
                if (seenKeys.add(ch.channelKey)) {
                    add(src to ch)
                    if (size >= MAX_BACKGROUND_TRICKLE) break
                }
            }
        }
        if (visibleQueue.isEmpty() && backgroundQueue.isEmpty()) return

        backgroundPrefetchJob = viewModelScope.launch {
            // Phase 1: Fill visible rows on screen promptly (throttled to MAX_CONCURRENT_GUIDE_FETCHES)
            if (visibleQueue.isNotEmpty()) {
                coroutineScope {
                    visibleQueue.map { (source, channel) ->
                        async {
                            if (!inFlightGuideKeys.add(channel.channelKey)) return@async
                            try {
                                fetchAndQueueChannelGuide(
                                    source = source,
                                    channel = channel,
                                    forceRefresh = false,
                                    flushImmediately = false
                                )
                            } finally {
                                inFlightGuideKeys.remove(channel.channelKey)
                            }
                        }
                    }.awaitAll()
                }
                flushPendingGuidePatches()
            }

            // Phase 2: Gently trickle remaining Favorites/Recents/category rows in small chunks
            if (backgroundQueue.isNotEmpty()) {
                for (chunk in backgroundQueue.chunked(BACKGROUND_CHUNK_SIZE)) {
                    delay(BACKGROUND_CHUNK_DELAY_MS)
                    coroutineScope {
                        chunk.map { (source, channel) ->
                            async {
                                if (!needsGuideFetch(channel)) return@async
                                if (!inFlightGuideKeys.add(channel.channelKey)) return@async
                                try {
                                    fetchAndQueueChannelGuide(
                                        source = source,
                                        channel = channel,
                                        forceRefresh = false,
                                        flushImmediately = false
                                    )
                                } finally {
                                    inFlightGuideKeys.remove(channel.channelKey)
                                }
                            }
                        }.awaitAll()
                    }
                    flushPendingGuidePatches()
                }
            }
        }
    }

    fun pauseBackgroundGuidePrefetch() {
        backgroundPrefetchJob?.cancel()
        backgroundPrefetchJob = null
    }

    private fun needsGuideFetch(channel: IptvChannel): Boolean {
        val nowMs = System.currentTimeMillis()
        val lastAttempt = guideAttemptTimestamps[channel.channelKey]
        if (lastAttempt != null) {
            val (attemptedAt, hadPrograms) = lastAttempt
            val ttl = if (hadPrograms) GUIDE_FRESH_TTL_MS else EMPTY_GUIDE_RETRY_TTL_MS
            if (nowMs - attemptedAt < ttl) return false
        }
        if (channel.programs.isNotEmpty()) {
            // Still fresh if we have upcoming/active schedule data beyond now
            val lastEndMs = channel.programs.maxOfOrNull { it.endTimeMs } ?: 0L
            if (lastEndMs > nowMs + 15 * 60 * 1000L) return false
        }
        return true
    }

    private suspend fun fetchAndQueueChannelGuide(
        source: IptvSource,
        channel: IptvChannel,
        forceRefresh: Boolean,
        flushImmediately: Boolean
    ) {
        val res = guideFetchSemaphore.withPermit {
            iptvClient.blackoutManager.loadChannelGuide(
                source = source,
                streamId = channel.epgChannelId,
                channelName = channel.name,
                forceRefresh = forceRefresh
            )
        }
        val nowMs = System.currentTimeMillis()
        res.onSuccess { programs ->
            guideAttemptTimestamps[channel.channelKey] = nowMs to programs.isNotEmpty()
            if (programs.isNotEmpty()) {
                pendingGuidePatches[channel.channelKey] = programs
                if (flushImmediately) {
                    flushPendingGuidePatches()
                } else {
                    scheduleBatchedGuideFlush()
                }
            }
        }.onFailure {
            guideAttemptTimestamps[channel.channelKey] = nowMs to false
        }
    }

    private fun scheduleBatchedGuideFlush() {
        if (patchFlushJob?.isActive == true) return
        patchFlushJob = viewModelScope.launch {
            delay(GUIDE_PATCH_BATCH_MS)
            flushPendingGuidePatches()
        }
    }

    private fun flushPendingGuidePatches() {
        if (pendingGuidePatches.isEmpty()) return
        val snapshot = HashMap<String, List<IptvProgram>>(pendingGuidePatches.size)
        val keys = pendingGuidePatches.keys.toList()
        for (key in keys) {
            pendingGuidePatches.remove(key)?.let { snapshot[key] = it }
        }
        if (snapshot.isEmpty()) return

        val nowMs = System.currentTimeMillis()
        _iptvState.update { state ->
            val current = (state as? UiState.Success)?.data ?: return@update state
            var changed = false
            val updatedChannels = current.channels.map { ch ->
                val programs = snapshot[ch.channelKey]
                if (programs != null) {
                    changed = true
                    val nowProg = programs.firstOrNull { it.startTimeMs <= nowMs && it.endTimeMs > nowMs }
                        ?: programs.firstOrNull()
                    val nextProg = nowProg?.let { cur ->
                        programs.firstOrNull { it.startTimeMs >= cur.endTimeMs }
                    } ?: programs.getOrNull(1)
                    ch.copy(
                        nowPlayingTitle = nowProg?.title.orEmpty(),
                        nextPlayingTitle = nextProg?.title.orEmpty(),
                        nowPlayingDescription = nowProg?.description.orEmpty(),
                        nowStartMs = nowProg?.startTimeMs ?: 0L,
                        nowEndMs = nowProg?.endTimeMs ?: 0L,
                        programs = programs
                    )
                } else {
                    ch
                }
            }
            if (!changed) state else UiState.Success(current.copy(channels = updatedChannels))
        }
    }

    fun selectCategory(categoryKey: String) {
        _selectedCategory.value = categoryKey
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    override fun onCleared() {
        super.onCleared()
        pauseBackgroundGuidePrefetch()
        patchFlushJob?.cancel()
        iptvClient.blackoutManager.clearAllSessions()
    }

    companion object {
        private const val MAX_CONCURRENT_GUIDE_FETCHES = 3
        private const val MAX_VISIBLE_PREFETCH = 22
        private const val MAX_BACKGROUND_TRICKLE = 60
        private const val BACKGROUND_CHUNK_SIZE = 2
        private const val BACKGROUND_CHUNK_DELAY_MS = 260L
        private const val GUIDE_PATCH_BATCH_MS = 180L
        private const val GUIDE_FRESH_TTL_MS = 30 * 60 * 1000L
        private const val EMPTY_GUIDE_RETRY_TTL_MS = 3 * 60 * 1000L
    }
}
