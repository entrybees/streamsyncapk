package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CatalogRow
import com.example.data.model.NewEpisodeAlert
import com.example.data.model.PlaybackRequest
import com.example.data.model.ResolvedStream
import com.example.data.model.StremioAddon
import com.example.data.model.StremioCatalogDef
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioMetaPreview
import com.example.data.model.StremioSubtitleItem
import com.example.data.model.StremioVideoEpisode
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchlistEntry
import com.example.data.remote.EpisodeTracker
import com.example.data.remote.KidsContentFilter
import com.example.data.remote.StremioAddonClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MediaDetailUiModel(
    val meta: StremioMetaDetail,
    val streams: List<ResolvedStream>,
    val subtitles: List<StremioSubtitleItem>,
    val isLoadingStreams: Boolean,
    val selectedEpisodeId: String
)

sealed interface NextEpisodeResolution {
    data class Ready(val request: PlaybackRequest) : NextEpisodeResolution
    data class NeedsManualSelection(val episode: StremioVideoEpisode) : NextEpisodeResolution
    data object None : NextEpisodeResolution
}

internal data class PlannedHomeCatalog(
    val addon: StremioAddon,
    val def: StremioCatalogDef
)

internal const val MAX_HOME_CATALOG_ADDONS = 8
internal const val MAX_CATALOGS_PER_ADDON = 20
internal const val MAX_DISCOVER_CATALOGS_PER_ADDON = 35
internal const val MAX_TOTAL_HOME_ROWS = 32
internal const val MAX_TOTAL_DISCOVER_ROWS = 48
internal const val MAX_DISCOVER_ITEMS_PER_ROW = 40
internal const val INITIAL_HOME_ROW_BATCH = 6
internal const val BACKGROUND_HOME_ROW_BATCH = 4

internal fun planHomeCatalogs(
    addonDefs: List<Pair<StremioAddon, List<StremioCatalogDef>>>,
    maxAddons: Int = MAX_HOME_CATALOG_ADDONS,
    maxPerAddon: Int = MAX_CATALOGS_PER_ADDON,
    maxTotal: Int = MAX_TOTAL_HOME_ROWS
): List<PlannedHomeCatalog> {
    val planned = mutableListOf<PlannedHomeCatalog>()
    val seenKeys = mutableSetOf<String>()
    for ((addon, defs) in addonDefs.take(maxAddons)) {
        val browseDefs = defs.filter { def ->
            def.extra.none { it.isRequired } && addon.allowsCatalog(def.id)
        }
        for (def in browseDefs.take(maxPerAddon)) {
            val rowKey = "${addon.id}_${def.type}_${def.id}"
            if (seenKeys.add(rowKey)) {
                planned += PlannedHomeCatalog(addon = addon, def = def)
                if (planned.size >= maxTotal) {
                    return planned
                }
            }
        }
    }
    return planned
}

internal val DEFAULT_DISCOVER_GENRES = listOf(
    "Action",
    "Adventure",
    "Animation",
    "Anime",
    "Biography",
    "Comedy",
    "Crime",
    "Documentary",
    "Drama",
    "Family",
    "Fantasy",
    "Film Noir",
    "Game Show",
    "Historical",
    "Holiday",
    "Horror",
    "Kids",
    "Martial Arts",
    "Musical",
    "Mystery",
    "News",
    "Reality TV",
    "Romance",
    "Rom-Com",
    "Satire",
    "Sci-Fi",
    "Short",
    "Sitcom",
    "Slasher",
    "Sports",
    "Spy & Espionage",
    "Stand-Up",
    "Superhero",
    "Supernatural",
    "Talk Show",
    "Thriller",
    "True Crime",
    "War",
    "Western"
)

internal val KIDS_DISCOVER_GENRES = listOf(
    "Adventure",
    "Animation",
    "Comedy",
    "Family",
    "Fantasy",
    "Holiday",
    "Kids",
    "Musical"
)

private val YEAR_OR_NUMERIC_REGEX = Regex("""^(?:\d{4}(?:s|-\d{4})?|\d+|\d{2}s)$""", RegexOption.IGNORE_CASE)
private val NON_GENRE_OPTIONS = setOf(
    "all", "adult", "erotica", "xxx", "nsfw", "top", "popular", "trending", "featured",
    "new", "latest", "recent", "year", "years", "rating", "imdb", "netflix", "hulu",
    "disney+", "disney plus", "max", "hbo", "hbo max", "prime video", "amazon prime",
    "apple tv+", "apple tv", "paramount+", "paramount plus", "peacock", "starz", "showtime"
)

internal fun isValidGenreOption(raw: String): Boolean {
    val clean = raw.trim()
    if (clean.length < 2 || clean.length > 28) return false
    if (YEAR_OR_NUMERIC_REGEX.matches(clean)) return false
    if (clean.any { it.isDigit() }) return false
    if (NON_GENRE_OPTIONS.contains(clean.lowercase())) return false
    return true
}

internal data class GenreCatalogStrategy(
    val catalogGenres: List<String>,
    val searchFallbackTerms: List<String>
)

internal fun resolveGenreStrategy(genre: String): GenreCatalogStrategy {
    val clean = genre.trim()
    return when (clean.lowercase()) {
        "film noir", "film-noir" -> GenreCatalogStrategy(
            catalogGenres = listOf("Film-Noir", "Film Noir"),
            searchFallbackTerms = listOf("Film Noir", "Noir")
        )
        "game show", "game-show" -> GenreCatalogStrategy(
            catalogGenres = listOf("Game-Show", "Game Show"),
            searchFallbackTerms = listOf("Game Show")
        )
        "historical", "history" -> GenreCatalogStrategy(
            catalogGenres = listOf("History", "Historical"),
            searchFallbackTerms = listOf("Historical", "History")
        )
        "holiday" -> GenreCatalogStrategy(
            catalogGenres = listOf("Holiday"),
            searchFallbackTerms = listOf("Christmas", "Holiday")
        )
        "animation" -> GenreCatalogStrategy(
            catalogGenres = listOf("Animation"),
            searchFallbackTerms = listOf("Animation")
        )
        "anime" -> GenreCatalogStrategy(
            catalogGenres = listOf("Anime"),
            searchFallbackTerms = listOf("Anime")
        )
        "kids" -> GenreCatalogStrategy(
            catalogGenres = listOf("Kids", "Family"),
            searchFallbackTerms = listOf("Kids", "Family")
        )
        "martial arts" -> GenreCatalogStrategy(
            catalogGenres = listOf("Martial Arts"),
            searchFallbackTerms = listOf("Martial Arts", "Kung Fu")
        )
        "musical", "music" -> GenreCatalogStrategy(
            catalogGenres = listOf("Musical", "Music"),
            searchFallbackTerms = listOf("Musical")
        )
        "reality tv", "reality-tv", "reality" -> GenreCatalogStrategy(
            catalogGenres = listOf("Reality-TV", "Reality TV", "Reality"),
            searchFallbackTerms = listOf("Reality")
        )
        "rom-com", "romantic comedy" -> GenreCatalogStrategy(
            catalogGenres = listOf("Rom-Com", "Romantic Comedy"),
            searchFallbackTerms = listOf("Romantic Comedy", "Romance")
        )
        "satire" -> GenreCatalogStrategy(
            catalogGenres = listOf("Satire"),
            searchFallbackTerms = listOf("Satire")
        )
        "sci-fi", "science fiction" -> GenreCatalogStrategy(
            catalogGenres = listOf("Sci-Fi", "Science Fiction"),
            searchFallbackTerms = listOf("Sci-Fi")
        )
        "sitcom" -> GenreCatalogStrategy(
            catalogGenres = listOf("Sitcom"),
            searchFallbackTerms = listOf("Sitcom")
        )
        "slasher" -> GenreCatalogStrategy(
            catalogGenres = listOf("Slasher"),
            searchFallbackTerms = listOf("Slasher", "Halloween")
        )
        "sports", "sport" -> GenreCatalogStrategy(
            catalogGenres = listOf("Sport", "Sports"),
            searchFallbackTerms = listOf("Sports")
        )
        "spy & espionage", "spy", "espionage" -> GenreCatalogStrategy(
            catalogGenres = listOf("Spy", "Espionage"),
            searchFallbackTerms = listOf("Spy", "Espionage")
        )
        "stand-up", "standup" -> GenreCatalogStrategy(
            catalogGenres = listOf("Stand-Up"),
            searchFallbackTerms = listOf("Stand-Up", "Comedy Special")
        )
        "superhero" -> GenreCatalogStrategy(
            catalogGenres = listOf("Superhero"),
            searchFallbackTerms = listOf("Superhero", "Batman", "Spider-Man")
        )
        "supernatural" -> GenreCatalogStrategy(
            catalogGenres = listOf("Supernatural"),
            searchFallbackTerms = listOf("Supernatural", "Paranormal")
        )
        "talk show", "talk-show" -> GenreCatalogStrategy(
            catalogGenres = listOf("Talk-Show", "Talk Show"),
            searchFallbackTerms = listOf("Talk Show")
        )
        "true crime" -> GenreCatalogStrategy(
            catalogGenres = listOf("True Crime"),
            searchFallbackTerms = listOf("True Crime")
        )
        else -> GenreCatalogStrategy(
            catalogGenres = listOf(clean),
            searchFallbackTerms = listOf(clean)
        )
    }
}

internal fun genreMatches(candidate: String, selectedGenre: String): Boolean {
    val normCandidate = candidate.trim().lowercase()
    val normSelected = selectedGenre.trim().lowercase()
    if (normCandidate.isBlank() || normSelected.isBlank()) return false
    if (normCandidate == normSelected) return true
    return when (normSelected) {
        "film noir" -> normCandidate.contains("noir")
        "game show" -> normCandidate.contains("game show") || normCandidate.contains("game-show")
        "historical" -> normCandidate.contains("history") || normCandidate.contains("historical")
        "holiday" -> listOf("holiday", "christmas", "xmas", "santa", "festive", "thanksgiving", "halloween", "winter")
            .any { normCandidate.contains(it) }
        "anime" -> normCandidate.contains("anime") || normCandidate.contains("animation")
        "animation" -> normCandidate.contains("animation") || normCandidate.contains("animated") || normCandidate.contains("cartoon")
        "kids" -> listOf("kids", "family", "children", "animation").any { normCandidate.contains(it) }
        "martial arts" -> listOf("martial arts", "kung fu", "karate", "action").any { normCandidate.contains(it) }
        "musical" -> normCandidate.contains("musical") || normCandidate.contains("music")
        "reality tv" -> normCandidate.contains("reality")
        "rom-com" -> normCandidate.contains("rom-com") || normCandidate.contains("romantic comedy") || normCandidate.contains("romance")
        "sci-fi", "science fiction" -> normCandidate == "sci-fi" || normCandidate == "science fiction" || normCandidate == "scifi"
        "sports", "sport" -> normCandidate.contains("sport")
        "spy & espionage" -> listOf("spy", "espionage", "agent", "thriller").any { normCandidate.contains(it) }
        "stand-up", "standup" -> listOf("stand-up", "standup", "comedy").any { normCandidate.contains(it) }
        "superhero" -> listOf("superhero", "marvel", "dc", "batman", "spider", "avengers").any { normCandidate.contains(it) }
        "supernatural" -> listOf("supernatural", "paranormal", "ghost", "horror", "fantasy").any { normCandidate.contains(it) }
        "talk show" -> normCandidate.contains("talk show") || normCandidate.contains("talk-show")
        "true crime" -> normCandidate.contains("true crime") || normCandidate.contains("crime") || normCandidate.contains("documentary")
        else -> normCandidate.contains(normSelected) || normSelected.contains(normCandidate)
    }
}

internal fun extractAvailableGenres(
    addonDefs: List<Pair<StremioAddon, List<StremioCatalogDef>>>,
    kidsMode: Boolean
): List<String> {
    if (kidsMode) return KIDS_DISCOVER_GENRES
    // Use the curated Wikipedia Film & TV genre directory as our clean baseline so years,
    // decades, and streaming-service names from third-party add-ons never pollute the picker.
    val validFromAddons = addonDefs
        .flatMap { (_, defs) -> defs }
        .filterNot { it.id.equals("year", ignoreCase = true) || it.name.equals("year", ignoreCase = true) }
        .flatMap { def ->
            def.extra
                .filter { it.name.equals("genre", ignoreCase = true) }
                .flatMap { it.options.orEmpty() }
        }
        .map { it.trim() }
        .filter { isValidGenreOption(it) }
        .filter { option ->
            // Only keep recognized canonical genres (avoid duplicate spellings like "Reality-TV" vs "Reality TV" or "Sport" vs "Sports")
            DEFAULT_DISCOVER_GENRES.none { existing ->
                existing.equals(option, ignoreCase = true) ||
                    existing.replace("-", " ").equals(option.replace("-", " "), ignoreCase = true) ||
                    resolveGenreStrategy(existing).catalogGenres.any { it.equals(option, ignoreCase = true) }
            }
        }
    return (DEFAULT_DISCOVER_GENRES + validFromAddons)
        .distinctBy { it.lowercase() }
        .sorted()
}

class CatalogViewModel(
    private val addonClient: StremioAddonClient = StremioAddonClient()
) : ViewModel() {

    private val _homeCatalogs = MutableStateFlow<UiState<List<CatalogRow>>>(UiState.Loading)
    val homeCatalogs: StateFlow<UiState<List<CatalogRow>>> = _homeCatalogs.asStateFlow()

    private val _discoverCatalogs = MutableStateFlow<UiState<List<CatalogRow>>>(UiState.Success(emptyList()))
    val discoverCatalogs: StateFlow<UiState<List<CatalogRow>>> = _discoverCatalogs.asStateFlow()

    private val _searchResults = MutableStateFlow<UiState<List<StremioMetaPreview>>>(UiState.Success(emptyList()))
    val searchResults: StateFlow<UiState<List<StremioMetaPreview>>> = _searchResults.asStateFlow()

    private val _detailState = MutableStateFlow<UiState<MediaDetailUiModel>>(UiState.Loading)
    val detailState: StateFlow<UiState<MediaDetailUiModel>> = _detailState.asStateFlow()

    private val _newEpisodeAlerts = MutableStateFlow<List<NewEpisodeAlert>>(emptyList())
    val newEpisodeAlerts: StateFlow<List<NewEpisodeAlert>> = _newEpisodeAlerts.asStateFlow()

    private val _continueWatchingUpNext = MutableStateFlow<Map<String, NewEpisodeAlert>>(emptyMap())
    val continueWatchingUpNext: StateFlow<Map<String, NewEpisodeAlert>> = _continueWatchingUpNext.asStateFlow()

    private val _availableGenres = MutableStateFlow<List<String>>(DEFAULT_DISCOVER_GENRES)
    val availableGenres: StateFlow<List<String>> = _availableGenres.asStateFlow()

    private var lastCatalogSignature: String = ""
    private var lastDiscoverCatalogSignature: String = ""
    private var lastNewEpisodeSignature: String = ""
    private var homeCatalogsJob: Job? = null
    private var discoverCatalogsJob: Job? = null
    private var searchJob: Job? = null
    private var detailLoadJob: Job? = null
    private var lastResolvedNextEpisode: Triple<String, List<ResolvedStream>, List<StremioSubtitleItem>>? = null

    fun resetForProfileSwitch() {
        homeCatalogsJob?.cancel()
        discoverCatalogsJob?.cancel()
        searchJob?.cancel()
        detailLoadJob?.cancel()
        _discoverCatalogs.value = UiState.Success(emptyList())
        _searchResults.value = UiState.Success(emptyList())
        _newEpisodeAlerts.value = emptyList()
        _continueWatchingUpNext.value = emptyMap()
        lastDiscoverCatalogSignature = ""
        lastNewEpisodeSignature = ""
        lastResolvedNextEpisode = null
    }

    fun loadHomeCatalogs(
        addons: List<StremioAddon>,
        kidsMode: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        val catalogAddons = addons.filter {
            it.enabled && it.supportsCatalogResource && it.showCatalogsOnHome
        }
        val sig = "kids=$kidsMode|" + catalogAddons.joinToString("|") {
            "${it.id}:${it.manifestUrl}:${it.normalizedCatalogPlacement}:${it.enabledCatalogIds.joinToString(",")}"
        }
        if (!forceRefresh && sig == lastCatalogSignature && _homeCatalogs.value is UiState.Success) {
            return
        }
        lastCatalogSignature = sig

        homeCatalogsJob?.cancel()
        if (catalogAddons.isEmpty()) {
            _homeCatalogs.value = UiState.Success(emptyList())
            if (kidsMode) {
                _availableGenres.value = KIDS_DISCOVER_GENRES
            }
            return
        }

        homeCatalogsJob = viewModelScope.launch {
            _homeCatalogs.value = UiState.Loading
            try {
                val addonDefs = coroutineScope {
                    catalogAddons.take(MAX_HOME_CATALOG_ADDONS).map { addon ->
                        async {
                            val defs = if (addon.isBuiltInBlackoutOriginals) {
                                com.example.data.remote.BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS
                            } else {
                                addonClient.fetchCatalogDefinitions(addon.manifestUrl)
                            }
                            addon to defs
                        }
                    }.awaitAll()
                }
                _availableGenres.value = extractAvailableGenres(addonDefs, kidsMode)

                if (kidsMode) {
                    val rows = coroutineScope {
                        addonDefs.flatMap { (addon, defs) ->
                            val browseDefs = defs.filter { def ->
                                def.extra.none { it.isRequired } && addon.allowsCatalog(def.id)
                            }
                            buildKidsCatalogJobs(addon, browseDefs, maxItemsPerRow = 20)
                        }.awaitAll().filterNotNull().distinctBy { it.key }.take(MAX_TOTAL_HOME_ROWS)
                    }
                    _homeCatalogs.value = UiState.Success(rows)
                    return@launch
                }

                val planned = planHomeCatalogs(addonDefs)
                if (planned.isEmpty()) {
                    _homeCatalogs.value = UiState.Success(emptyList())
                    return@launch
                }

                val accumulated = mutableListOf<CatalogRow>()
                val seenKeys = mutableSetOf<String>()

                suspend fun fetchBatch(batch: List<PlannedHomeCatalog>): List<CatalogRow> {
                    return coroutineScope {
                        batch.map { entry ->
                            async {
                                val items = addonClient.fetchCatalog(
                                    addon = entry.addon,
                                    type = entry.def.type,
                                    catalogId = entry.def.id
                                ).getOrDefault(emptyList())
                                if (items.isEmpty()) null
                                else CatalogRow(
                                    key = "${entry.addon.id}_${entry.def.type}_${entry.def.id}",
                                    title = buildRowTitle(entry.def.name ?: entry.def.id, entry.def.type),
                                    addonName = entry.addon.name,
                                    mediaType = entry.def.type,
                                    items = items.take(20)
                                )
                            }
                        }.awaitAll().filterNotNull()
                    }
                }

                // Stage 1: Paint Home immediately with the first 6 rows
                val initialRows = fetchBatch(planned.take(INITIAL_HOME_ROW_BATCH))
                initialRows.forEach { row ->
                    if (seenKeys.add(row.key)) accumulated += row
                }
                val remainingChunks = planned.drop(INITIAL_HOME_ROW_BATCH).chunked(BACKGROUND_HOME_ROW_BATCH)
                if (accumulated.isNotEmpty() || remainingChunks.isEmpty()) {
                    _homeCatalogs.value = UiState.Success(accumulated.toList())
                }

                // Stage 2: Stream remaining configured catalogs in small bounded chunks (4 at a time)
                for (chunk in remainingChunks) {
                    val moreRows = fetchBatch(chunk)
                    var addedAny = false
                    moreRows.forEach { row ->
                        if (seenKeys.add(row.key)) {
                            accumulated += row
                            addedAny = true
                        }
                    }
                    if (addedAny || _homeCatalogs.value !is UiState.Success) {
                        _homeCatalogs.value = UiState.Success(accumulated.toList())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _homeCatalogs.value = UiState.Error(e.localizedMessage ?: "Failed to load catalogs.")
            }
        }
    }

    fun loadDiscoverCatalogs(
        addons: List<StremioAddon>,
        kidsMode: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        val discoverAddons = addons.filter {
            it.enabled && it.supportsCatalogResource && it.showCatalogsOnDiscover
        }
        val sig = "discover|kids=$kidsMode|" + discoverAddons.joinToString("|") {
            "${it.id}:${it.manifestUrl}:${it.normalizedCatalogPlacement}:${it.enabledCatalogIds.joinToString(",")}"
        }
        if (!forceRefresh && sig == lastDiscoverCatalogSignature && _discoverCatalogs.value is UiState.Success) {
            return
        }
        lastDiscoverCatalogSignature = sig

        discoverCatalogsJob?.cancel()
        if (discoverAddons.isEmpty()) {
            _discoverCatalogs.value = UiState.Success(emptyList())
            return
        }

        discoverCatalogsJob = viewModelScope.launch {
            _discoverCatalogs.value = UiState.Loading
            try {
                val addonDefs = coroutineScope {
                    discoverAddons.take(MAX_HOME_CATALOG_ADDONS).map { addon ->
                        async {
                            val defs = if (addon.isBuiltInBlackoutOriginals) {
                                com.example.data.remote.BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS
                            } else {
                                addonClient.fetchCatalogDefinitions(addon.manifestUrl)
                            }
                            addon to defs
                        }
                    }.awaitAll()
                }
                if (kidsMode) {
                    _availableGenres.value = KIDS_DISCOVER_GENRES
                } else {
                    val discoveredGenres = extractAvailableGenres(addonDefs, kidsMode = false)
                    _availableGenres.value = (_availableGenres.value + discoveredGenres)
                        .distinctBy { it.lowercase() }
                        .sorted()
                }

                if (kidsMode) {
                    val rows = coroutineScope {
                        addonDefs.flatMap { (addon, defs) ->
                            val browseDefs = defs.filter { def ->
                                def.extra.none { it.isRequired } && addon.allowsCatalog(def.id)
                            }
                            buildKidsCatalogJobs(
                                addon = addon,
                                browseDefs = browseDefs,
                                maxItemsPerRow = MAX_DISCOVER_ITEMS_PER_ROW
                            )
                        }.awaitAll().filterNotNull().distinctBy { it.key }.take(MAX_TOTAL_DISCOVER_ROWS)
                    }
                    _discoverCatalogs.value = UiState.Success(rows)
                    return@launch
                }

                val planned = planHomeCatalogs(
                    addonDefs = addonDefs,
                    maxAddons = MAX_HOME_CATALOG_ADDONS,
                    maxPerAddon = MAX_DISCOVER_CATALOGS_PER_ADDON,
                    maxTotal = MAX_TOTAL_DISCOVER_ROWS
                )
                if (planned.isEmpty()) {
                    _discoverCatalogs.value = UiState.Success(emptyList())
                    return@launch
                }

                val accumulated = mutableListOf<CatalogRow>()
                val seenKeys = mutableSetOf<String>()

                suspend fun fetchBatch(batch: List<PlannedHomeCatalog>): List<CatalogRow> {
                    return coroutineScope {
                        batch.map { entry ->
                            async {
                                val items = addonClient.fetchCatalog(
                                    addon = entry.addon,
                                    type = entry.def.type,
                                    catalogId = entry.def.id
                                ).getOrDefault(emptyList())
                                if (items.isEmpty()) null
                                else CatalogRow(
                                    key = "${entry.addon.id}_${entry.def.type}_${entry.def.id}",
                                    title = buildRowTitle(entry.def.name ?: entry.def.id, entry.def.type),
                                    addonName = entry.addon.name,
                                    mediaType = entry.def.type,
                                    items = items.take(MAX_DISCOVER_ITEMS_PER_ROW)
                                )
                            }
                        }.awaitAll().filterNotNull()
                    }
                }

                val initialRows = fetchBatch(planned.take(INITIAL_HOME_ROW_BATCH))
                initialRows.forEach { row ->
                    if (seenKeys.add(row.key)) accumulated += row
                }
                val remainingChunks = planned.drop(INITIAL_HOME_ROW_BATCH).chunked(BACKGROUND_HOME_ROW_BATCH)
                if (accumulated.isNotEmpty() || remainingChunks.isEmpty()) {
                    _discoverCatalogs.value = UiState.Success(accumulated.toList())
                }

                for (chunk in remainingChunks) {
                    val moreRows = fetchBatch(chunk)
                    var addedAny = false
                    moreRows.forEach { row ->
                        if (seenKeys.add(row.key)) {
                            accumulated += row
                            addedAny = true
                        }
                    }
                    if (addedAny || _discoverCatalogs.value !is UiState.Success) {
                        _discoverCatalogs.value = UiState.Success(accumulated.toList())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _discoverCatalogs.value = UiState.Error(e.localizedMessage ?: "Failed to load Discover catalogs.")
            }
        }
    }

    private fun kotlinx.coroutines.CoroutineScope.buildKidsCatalogJobs(
        addon: StremioAddon,
        browseDefs: List<StremioCatalogDef>,
        maxItemsPerRow: Int = 20
    ): List<kotlinx.coroutines.Deferred<CatalogRow?>> {
        val jobs = mutableListOf<kotlinx.coroutines.Deferred<CatalogRow?>>()
        val safeDefs = browseDefs.filter { KidsContentFilter.isKidsFriendlyCatalog(it) }

        // 1. Any explicit Kids/Family catalog defined by the add-on (prioritizing dedicated Kids catalogs first)
        val explicitKidsDefs = safeDefs
            .filter { KidsContentFilter.isExplicitKidsCatalog(it) }
            .sortedByDescending { KidsContentFilter.isDedicatedKidsCatalog(it) }
            .take(12)
        explicitKidsDefs.forEach { def ->
            val isDedicatedKids = KidsContentFilter.isDedicatedKidsCatalog(def)
            jobs.add(
                async {
                    val rawItems = addonClient.fetchCatalog(addon, def.type, def.id)
                        .getOrDefault(emptyList())
                    val filtered = rawItems.filter {
                        KidsContentFilter.isKidFriendlyMedia(
                            item = it,
                            fromExplicitFamilyCatalog = true,
                            fromDedicatedKidsCatalog = isDedicatedKids
                        )
                    }
                    if (filtered.isEmpty()) null
                    else CatalogRow(
                        key = "kids_${addon.id}_${def.type}_${def.id}",
                        title = buildRowTitle(def.name ?: def.id, def.type),
                        addonName = addon.name,
                        mediaType = def.type,
                        items = filtered.take(maxItemsPerRow)
                    )
                }
            )
        }

        // 2. Genre-capable browse catalogs (e.g., Cinemeta top Movies & top Series -> Family + Animation)
        val remainingDefs = safeDefs.filterNot { explicitKidsDefs.contains(it) }
        val genreDefsByType = remainingDefs
            .filter { def -> def.extra.any { it.name.equals("genre", ignoreCase = true) } }
            .groupBy { it.type }

        genreDefsByType.forEach { (_, typeDefs) ->
            val primaryDef = typeDefs.firstOrNull() ?: return@forEach
            val genreExtra = primaryDef.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }
            val kidsGenres = KidsContentFilter.preferredKidsGenres(genreExtra?.options)
            kidsGenres.forEach { genre ->
                val isFamilyGenre = KidsContentFilter.isFamilyOrKidsGenre(genre)
                jobs.add(
                    async {
                        val rawItems = addonClient.fetchCatalog(
                            addon = addon,
                            type = primaryDef.type,
                            catalogId = primaryDef.id,
                            genre = genre
                        ).getOrDefault(emptyList())
                        val filtered = rawItems.filter {
                            KidsContentFilter.isKidFriendlyMedia(it, fromExplicitFamilyCatalog = isFamilyGenre)
                        }
                        if (filtered.isEmpty()) null
                        else CatalogRow(
                            key = "kids_${addon.id}_${primaryDef.type}_${primaryDef.id}_${genre.lowercase()}",
                            title = buildKidsGenreRowTitle(genre, primaryDef.type),
                            addonName = addon.name,
                            mediaType = primaryDef.type,
                            items = filtered.take(maxItemsPerRow)
                        )
                    }
                )
            }

            // Also pull Family picks from a secondary ranked catalog (e.g. Cinemeta Featured/IMDb Rating)
            val secondaryDef = typeDefs.getOrNull(1)
            if (secondaryDef != null) {
                val secGenreExtra = secondaryDef.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }
                val primaryKidsGenre = KidsContentFilter.preferredKidsGenres(secGenreExtra?.options).firstOrNull()
                if (primaryKidsGenre != null) {
                    val isFamilyGenre = KidsContentFilter.isFamilyOrKidsGenre(primaryKidsGenre)
                    jobs.add(
                        async {
                            val rawItems = addonClient.fetchCatalog(
                                addon = addon,
                                type = secondaryDef.type,
                                catalogId = secondaryDef.id,
                                genre = primaryKidsGenre
                            ).getOrDefault(emptyList())
                            val filtered = rawItems.filter {
                                KidsContentFilter.isKidFriendlyMedia(it, fromExplicitFamilyCatalog = isFamilyGenre)
                            }
                            if (filtered.isEmpty()) null
                            else CatalogRow(
                                key = "kids_${addon.id}_${secondaryDef.type}_${secondaryDef.id}_${primaryKidsGenre.lowercase()}",
                                title = "Top Rated ${buildKidsGenreRowTitle(primaryKidsGenre, secondaryDef.type)}",
                                addonName = addon.name,
                                mediaType = secondaryDef.type,
                                items = filtered.take(maxItemsPerRow)
                            )
                        }
                    )
                }
            }
        }

        // 3. Fallback for custom add-ons without genre extras: fetch and strictly filter items
        if (jobs.isEmpty()) {
            remainingDefs.take(3).forEach { def ->
                jobs.add(
                    async {
                        val rawItems = addonClient.fetchCatalog(addon, def.type, def.id)
                            .getOrDefault(emptyList())
                        val filtered = rawItems.filter {
                            KidsContentFilter.isKidFriendlyMedia(it, fromExplicitFamilyCatalog = false)
                        }
                        if (filtered.isEmpty()) null
                        else CatalogRow(
                            key = "kids_${addon.id}_${def.type}_${def.id}",
                            title = "Kids ${buildRowTitle(def.name ?: def.id, def.type)}",
                            addonName = addon.name,
                            mediaType = def.type,
                            items = filtered.take(maxItemsPerRow)
                        )
                    }
                )
            }
        }

        return jobs
    }

    fun checkNewEpisodes(
        addons: List<StremioAddon>,
        watchHistory: List<WatchHistoryEntry>,
        watchlist: List<WatchlistEntry>,
        forceRefresh: Boolean = false
    ) {
        val metaAddons = addons.filter {
            it.enabled && (it.resources.isEmpty() || it.resources.contains("meta"))
        }
        val watchedSeries = watchHistory.filter { it.mediaType == "series" }.take(25)
        val librarySeries = watchlist.filter { it.mediaType == "series" }.take(30)

        val sig = buildString {
            append(metaAddons.joinToString(",") { it.id })
            append("|H:")
            append(watchedSeries.joinToString(",") {
                "${it.mediaId}:${it.seasonNumber}:${it.episodeNumber}:${it.completed}:${it.progressFraction >= 0.85f}:${it.watchedEpisodeIds.size}"
            })
            append("|W:")
            append(librarySeries.joinToString(",") { it.mediaId })
        }

        if (!forceRefresh && sig == lastNewEpisodeSignature) return
        lastNewEpisodeSignature = sig

        if (metaAddons.isEmpty() || (watchedSeries.isEmpty() && librarySeries.isEmpty())) {
            _newEpisodeAlerts.value = emptyList()
            _continueWatchingUpNext.value = emptyMap()
            return
        }

        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val historyByMediaId = watchedSeries.associateBy { it.mediaId }
                val allSeriesIds = (librarySeries.map { it.mediaId } + watchedSeries.map { it.mediaId }).distinct()

                val metaByMediaId = coroutineScope {
                    allSeriesIds.map { mediaId ->
                        async {
                            mediaId to addonClient.fetchMeta(metaAddons, "series", mediaId).getOrNull()
                        }
                    }.awaitAll().mapNotNull { (id, meta) -> meta?.let { id to it } }.toMap()
                }

                // 1. "New Episodes Ready": strictly genuine new releases in the latest season of Library shows
                val libraryAlerts = librarySeries
                    .mapNotNull { entry ->
                        val meta = metaByMediaId[entry.mediaId] ?: return@mapNotNull null
                        EpisodeTracker.detectLibraryNewEpisode(
                            entry = entry,
                            meta = meta,
                            history = historyByMediaId[entry.mediaId],
                            nowEpochMs = now
                        )
                    }
                    .distinctBy { it.mediaId }
                    .sortedByDescending { EpisodeTracker.parseReleaseEpochMs(it.nextEpisode.released) ?: 0L }

                // 2. Continue Watching "Up Next": resolves the next episode for any watched series (including mid-season binges)
                val upNextMap = watchedSeries
                    .mapNotNull { entry ->
                        val meta = metaByMediaId[entry.mediaId] ?: return@mapNotNull null
                        val alert = EpisodeTracker.detectNewEpisodeForHistory(entry, meta, now)
                            ?: return@mapNotNull null
                        entry.mediaId to alert
                    }
                    .toMap()

                _newEpisodeAlerts.value = libraryAlerts
                _continueWatchingUpNext.value = upNextMap
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep previous alerts on transient network issues
            }
        }
    }

    suspend fun resolveNextEpisodePlayback(
        addons: List<StremioAddon>,
        currentRequest: PlaybackRequest,
        deviceProfile: com.example.data.model.DevicePlaybackProfile? = null,
        linkSpeedHintMbps: Double = 0.0
    ): NextEpisodeResolution {
        if (currentRequest.isLive || currentRequest.mediaType != "series") {
            return NextEpisodeResolution.None
        }

        val rawEpisodes = if (currentRequest.seriesEpisodes.isNotEmpty()) {
            currentRequest.seriesEpisodes
        } else {
            addonClient.fetchMeta(addons, "series", currentRequest.mediaId)
                .getOrNull()?.videos.orEmpty()
        }
        val episodes = EpisodeTracker.filterPlayableEpisodes(rawEpisodes)

        val nextEp = EpisodeTracker.findNextEpisode(
            videos = episodes,
            currentEpisodeId = currentRequest.episodeId,
            currentSeason = currentRequest.seasonNumber,
            currentEpisode = currentRequest.episodeNumber
        ) ?: return NextEpisodeResolution.None

        val (streams, subs) = coroutineScope {
            val streamsDeferred = async { addonClient.fetchStreams(addons, "series", nextEp.id) }
            val subsDeferred = async { addonClient.fetchSubtitles(addons, "series", nextEp.id) }
            streamsDeferred.await() to subsDeferred.await()
        }
        lastResolvedNextEpisode = Triple(nextEp.id, streams, subs)

        if (deviceProfile != null && deviceProfile.config.autoPlayEnabled) {
            val evaluation = runCatching {
                com.example.ui.playback.SmartStreamEvaluator.evaluate(
                    streams = streams,
                    config = deviceProfile.config,
                    hardware = deviceProfile.hardwareSummary,
                    isEpisode = true,
                    durationMinutes = currentRequest.durationHintMinutes,
                    measuredSpeedMbps = deviceProfile.measuredSpeedMbps,
                    linkSpeedHintMbps = linkSpeedHintMbps
                )
            }.getOrNull()
            val best = evaluation?.bestCandidate
            val bestUrl = best?.stream?.playableUrl
            return if (best != null && !bestUrl.isNullOrBlank()) {
                NextEpisodeResolution.Ready(
                    PlaybackRequest(
                        mediaId = currentRequest.mediaId,
                        mediaType = "series",
                        title = currentRequest.title,
                        subtitle = nextEp.title?.takeIf { it.isNotBlank() }
                            ?: "S${nextEp.season ?: 1} E${nextEp.episode ?: 1}",
                        posterUrl = currentRequest.posterUrl,
                        backdropUrl = currentRequest.backdropUrl,
                        streamUrl = bestUrl,
                        isLive = false,
                        episodeId = nextEp.id,
                        seasonNumber = nextEp.season ?: 0,
                        episodeNumber = nextEp.episode ?: 0,
                        resumePositionMs = 0L,
                        subtitleTracks = subs,
                        seriesEpisodes = episodes,
                        preferredAddonName = best.stream.addonName,
                        fallbackCandidates = evaluation.toFallbackCandidates(),
                        selectionExplanation = best.reasonSummary,
                        autoFallbackEnabled = deviceProfile.config.autoFallbackEnabled,
                        durationHintMinutes = currentRequest.durationHintMinutes,
                        requestHeaders = best.stream.requestHeaders
                    )
                )
            } else {
                NextEpisodeResolution.NeedsManualSelection(nextEp)
            }
        }

        val chosenStream = streams.firstOrNull {
            it.canPlayBuiltIn && currentRequest.preferredAddonName.isNotBlank() &&
                it.addonName.equals(currentRequest.preferredAddonName, ignoreCase = true)
        } ?: streams.firstOrNull { it.canPlayBuiltIn }

        return if (chosenStream?.playableUrl != null) {
            NextEpisodeResolution.Ready(
                PlaybackRequest(
                    mediaId = currentRequest.mediaId,
                    mediaType = "series",
                    title = currentRequest.title,
                    subtitle = nextEp.title?.takeIf { it.isNotBlank() }
                        ?: "S${nextEp.season ?: 1} E${nextEp.episode ?: 1}",
                    posterUrl = currentRequest.posterUrl,
                    backdropUrl = currentRequest.backdropUrl,
                    streamUrl = chosenStream.playableUrl,
                    isLive = false,
                    episodeId = nextEp.id,
                    seasonNumber = nextEp.season ?: 0,
                    episodeNumber = nextEp.episode ?: 0,
                    resumePositionMs = 0L,
                    subtitleTracks = subs,
                    seriesEpisodes = episodes,
                    preferredAddonName = chosenStream.addonName,
                    durationHintMinutes = currentRequest.durationHintMinutes,
                    requestHeaders = chosenStream.requestHeaders
                )
            )
        } else {
            NextEpisodeResolution.NeedsManualSelection(nextEp)
        }
    }

    fun search(
        query: String,
        addons: List<StremioAddon>,
        kidsMode: Boolean = false,
        genre: String? = null
    ) {
        val trimmed = query.trim()
        val trimmedGenre = genre?.trim()?.takeIf { it.isNotBlank() }
        searchJob?.cancel()
        if (trimmed.isBlank() && trimmedGenre == null) {
            _searchResults.value = UiState.Success(emptyList())
            return
        }
        val catalogAddons = addons.filter {
            it.enabled && (it.resources.isEmpty() || it.resources.contains("catalog"))
        }.sortedByDescending { addon ->
            if (addon.addonKey.contains("cinemeta", ignoreCase = true) ||
                addon.baseUrl.contains("cinemeta", ignoreCase = true)
            ) 1 else 0
        }
        if (catalogAddons.isEmpty()) {
            _searchResults.value = UiState.Success(emptyList())
            return
        }

        searchJob = viewModelScope.launch {
            _searchResults.value = UiState.Loading
            try {
                val allMatches = coroutineScope {
                    val searchableSeriesCatalogs = mutableListOf<Pair<StremioAddon, StremioCatalogDef>>()
                    val primary = catalogAddons.take(4).flatMap { addon ->
                        val defs = (if (addon.isBuiltInBlackoutOriginals) {
                            com.example.data.remote.BlackoutOriginalsCatalogRegistry.ALL_CATALOG_DEFS
                                .filter { addon.allowsCatalog(it.id) }
                        } else {
                            addonClient.fetchCatalogDefinitions(addon.manifestUrl)
                        }).filter { !kidsMode || KidsContentFilter.isKidsFriendlyCatalog(it) }
                        if (trimmed.isBlank() && trimmedGenre != null) {
                            val strategy = resolveGenreStrategy(trimmedGenre)
                            // 1. Prefer catalog defs that explicitly advertise one of this genre's canonical aliases (skipping Year catalogs)
                            val directGenreDefs = defs.mapNotNull { def ->
                                if (def.id.equals("year", ignoreCase = true) || def.name.equals("year", ignoreCase = true)) {
                                    return@mapNotNull null
                                }
                                val genreExtra = def.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }
                                    ?: return@mapNotNull null
                                val options = genreExtra.options
                                val matchedOption = when {
                                    options.isNullOrEmpty() -> strategy.catalogGenres.firstOrNull()
                                    else -> strategy.catalogGenres.firstNotNullOfOrNull { target ->
                                        options.firstOrNull { it.equals(target, ignoreCase = true) }
                                    }
                                }
                                matchedOption?.let { def to it }
                            }
                            val balancedDirect = directGenreDefs
                                .groupBy { it.first.type }
                                .values
                                .flatMap { it.take(1) }
                                .ifEmpty { directGenreDefs.take(2) }
                                .take(4)

                            if (balancedDirect.isNotEmpty()) {
                                balancedDirect.map { (def, matchedGenre) ->
                                    async {
                                        addonClient.fetchCatalog(
                                            addon = addon,
                                            type = def.type,
                                            catalogId = def.id,
                                            genre = matchedGenre
                                        ).getOrDefault(emptyList())
                                    }
                                }
                            } else {
                                // 2. Seasonal / themed genre fallback (e.g. Holiday, Anime, Superhero, Stand-Up, True Crime)
                                val searchable = defs.filter { it.supportsSearch() }.ifEmpty {
                                    defs.take(2)
                                }
                                val balancedSearchable = searchable
                                    .groupBy { it.type }
                                    .values
                                    .flatMap { it.take(1) }
                                    .ifEmpty { searchable.take(2) }
                                    .take(2)
                                strategy.searchFallbackTerms.take(2).flatMap { term ->
                                    balancedSearchable.map { def ->
                                        async {
                                            addonClient.fetchCatalog(
                                                addon = addon,
                                                type = def.type,
                                                catalogId = def.id,
                                                searchQuery = term
                                            ).getOrDefault(emptyList())
                                        }
                                    }
                                }
                            }
                        } else {
                            val searchable = defs.filter { it.supportsSearch() }.ifEmpty {
                                defs.take(2)
                            }
                            val balancedSearchable = searchable
                                .groupBy { it.type }
                                .values
                                .flatMap { it.take(1) }
                                .ifEmpty { searchable.take(2) }
                                .take(4)
                            balancedSearchable
                                .filter { it.type.equals("series", ignoreCase = true) }
                                .forEach { searchableSeriesCatalogs.add(addon to it) }
                            balancedSearchable.map { def ->
                                async {
                                    addonClient.fetchCatalog(
                                        addon = addon,
                                        type = def.type,
                                        catalogId = def.id,
                                        searchQuery = trimmed
                                    ).getOrDefault(emptyList())
                                }
                            }
                        }
                    }.awaitAll().flatten()

                    // If user typed a spaced compound title (e.g. "Mob Land") and no matching series
                    // came back, also check compact form ("MobLand") on searchable series catalogs.
                    val compactQuery = trimmed.replace(Regex("\\s+"), "")
                    val hasMatchingSeries = primary.any { item ->
                        item.type.equals("series", ignoreCase = true) &&
                            item.name.replace(Regex("\\s+"), "").contains(compactQuery, ignoreCase = true)
                    }
                    val extraCompactMatches = if (
                        trimmed.contains(" ") &&
                        compactQuery.length >= 4 &&
                        !hasMatchingSeries &&
                        searchableSeriesCatalogs.isNotEmpty()
                    ) {
                        searchableSeriesCatalogs.take(2).map { (addon, def) ->
                            async {
                                addonClient.fetchCatalog(
                                    addon = addon,
                                    type = def.type,
                                    catalogId = def.id,
                                    searchQuery = compactQuery
                                ).getOrDefault(emptyList())
                            }
                        }.awaitAll().flatten()
                    } else {
                        emptyList()
                    }

                    (extraCompactMatches + primary).distinctBy { "${it.type}:${it.id}" }
                }

                val genreFiltered = if (trimmed.isNotBlank() && trimmedGenre != null) {
                    val withGenreMeta = allMatches.filter { item ->
                        item.genres.any { genreMatches(it, trimmedGenre) } ||
                            genreMatches(item.name, trimmedGenre) ||
                            (!item.description.isNullOrBlank() && genreMatches(item.description, trimmedGenre))
                    }
                    // If search results include genre tags, filter strictly; if an add-on omitted genre tags on search stubs, keep matching titles
                    if (withGenreMeta.isNotEmpty() || allMatches.any { it.genres.isNotEmpty() }) {
                        withGenreMeta
                    } else {
                        allMatches
                    }
                } else {
                    allMatches
                }

                val filteredMatches = if (kidsMode) {
                    KidsContentFilter.filterKidsSearchResults(
                        candidates = genreFiltered,
                        maxEnrichCount = 20
                    ) { type, id ->
                        addonClient.fetchMeta(addons, type, id).getOrNull()
                    }
                } else {
                    genreFiltered
                }
                _searchResults.value = UiState.Success(filteredMatches)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _searchResults.value = UiState.Error(e.localizedMessage ?: "Search failed.")
            }
        }
    }

    fun hasLoadedMediaDetail(type: String, mediaId: String): Boolean {
        val current = (_detailState.value as? UiState.Success)?.data ?: return false
        return current.meta.id == mediaId && current.meta.type.equals(type, ignoreCase = true)
    }

    fun syncDetailSelectedEpisode(
        addons: List<StremioAddon>,
        type: String,
        mediaId: String,
        episodeId: String
    ) {
        if (episodeId.isBlank()) return
        val current = (_detailState.value as? UiState.Success)?.data ?: return
        if (current.meta.id != mediaId || !current.meta.type.equals(type, ignoreCase = true)) return
        if (current.selectedEpisodeId == episodeId) return

        val cached = lastResolvedNextEpisode
        if (cached != null && cached.first == episodeId) {
            detailLoadJob?.cancel()
            _detailState.value = UiState.Success(
                current.copy(
                    selectedEpisodeId = episodeId,
                    streams = cached.second,
                    subtitles = cached.third,
                    isLoadingStreams = false
                )
            )
            return
        }
        selectEpisodeAndLoadStreams(addons, type, episodeId)
    }

    fun loadMediaDetail(
        addons: List<StremioAddon>,
        type: String,
        mediaId: String,
        fallbackTitle: String,
        fallbackPoster: String,
        initialEpisodeId: String = ""
    ) {
        detailLoadJob?.cancel()
        detailLoadJob = viewModelScope.launch {
            _detailState.value = UiState.Loading
            try {
                val metaResult = addonClient.fetchMeta(addons, type, mediaId)
                val rawMeta = metaResult.getOrNull() ?: StremioMetaDetail(
                    id = mediaId,
                    type = type,
                    name = fallbackTitle.ifBlank { mediaId },
                    poster = fallbackPoster.takeIf { it.isNotBlank() }
                )
                val meta = if (rawMeta.videos.isNotEmpty()) {
                    rawMeta.copy(videos = EpisodeTracker.filterPlayableEpisodes(rawMeta.videos))
                } else {
                    rawMeta
                }

                val defaultVideoId = when {
                    initialEpisodeId.isNotBlank() &&
                        (meta.videos.isEmpty() || meta.videos.any { it.id == initialEpisodeId }) -> initialEpisodeId
                    meta.videos.isNotEmpty() -> meta.videos.first().id
                    else -> mediaId
                }

                _detailState.value = UiState.Success(
                    MediaDetailUiModel(
                        meta = meta,
                        streams = emptyList(),
                        subtitles = emptyList(),
                        isLoadingStreams = true,
                        selectedEpisodeId = defaultVideoId
                    )
                )

                fetchStreamsAndSubtitles(addons, type, defaultVideoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _detailState.value = UiState.Error(e.localizedMessage ?: "Failed to load media details.")
            }
        }
    }

    fun selectEpisodeAndLoadStreams(addons: List<StremioAddon>, type: String, videoId: String) {
        val current = (_detailState.value as? UiState.Success)?.data ?: return
        detailLoadJob?.cancel()
        _detailState.value = UiState.Success(
            current.copy(
                selectedEpisodeId = videoId,
                streams = emptyList(),
                subtitles = emptyList(),
                isLoadingStreams = true
            )
        )
        detailLoadJob = viewModelScope.launch {
            fetchStreamsAndSubtitles(addons, type, videoId)
        }
    }

    private suspend fun fetchStreamsAndSubtitles(
        addons: List<StremioAddon>,
        type: String,
        videoId: String
    ) {
        coroutineScope {
            val streamsDeferred = async { addonClient.fetchStreams(addons, type, videoId) }
            val subsDeferred = async { addonClient.fetchSubtitles(addons, type, videoId) }
            val streams = streamsDeferred.await()
            val subs = subsDeferred.await()
            val current = (_detailState.value as? UiState.Success)?.data
            if (current != null && current.selectedEpisodeId == videoId) {
                _detailState.value = UiState.Success(
                    current.copy(
                        streams = streams,
                        subtitles = subs,
                        isLoadingStreams = false
                    )
                )
            }
        }
    }

    private fun buildKidsGenreRowTitle(genre: String, type: String): String {
        val label = when (genre.trim().lowercase()) {
            "animation", "animated" -> "Animated"
            else -> genre.trim().replaceFirstChar { it.uppercase() }
        }
        val typeLabel = if (type == "series") "Shows" else "Movies"
        return "$label $typeLabel"
    }

    private fun buildRowTitle(rawName: String, type: String): String {
        val clean = rawName.replaceFirstChar { it.uppercase() }
        val typeLabel = if (type == "series") "Series" else "Movies"
        return if (clean.contains(typeLabel, ignoreCase = true) ||
            clean.contains("Show", ignoreCase = true)
        ) {
            clean
        } else {
            "$clean $typeLabel"
        }
    }
}
