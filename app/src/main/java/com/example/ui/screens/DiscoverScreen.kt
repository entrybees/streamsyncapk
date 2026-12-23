package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.ceil
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CatalogRow
import com.example.data.model.IptvChannel
import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioMetaPreview
import com.example.data.remote.KidsContentFilter
import com.example.data.settings.LocalKaiSettings
import com.example.data.settings.PosterSizeMode
import com.example.ui.components.FocusablePosterCard
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvClickToTypeSearchBar
import com.example.ui.components.TvFilterChip
import com.example.ui.components.TvFocusableContainer
import com.example.ui.components.TvVoiceActionButton
import com.example.ui.components.VoiceStatusBanner
import com.example.ui.components.rememberVoiceInputController
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.SlateSurface
import com.example.ui.viewmodel.DEFAULT_DISCOVER_GENRES
import com.example.ui.viewmodel.IptvCatalogData
import com.example.ui.viewmodel.KIDS_DISCOVER_GENRES
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.genreMatches
import kotlinx.coroutines.delay

private enum class DiscoverFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("TV Shows"),
    LIVE("Live TV")
}

internal fun discoverGridMinCellWidthDp(isTv: Boolean, posterSize: PosterSizeMode): Int {
    return if (isTv) {
        posterSize.tvWidthDp.coerceIn(94, 128)
    } else {
        posterSize.phoneWidthDp.coerceIn(112, 148)
    }
}

internal data class TvAdaptiveGridSpec(
    val columns: Int,
    val cardWidth: Dp
)

/**
 * Computes exact TV grid column count and poster width from the visible grid viewport
 * so at least two full 2:3 poster rows (with title & year) fit cleanly on 50-inch, 65-inch,
 * and 4K TVs without bottom clipping.
 */
internal fun computeAdaptiveTvGridSpec(
    gridWidthDp: Dp,
    gridHeightDp: Dp,
    horizontalSpacingDp: Dp = 12.dp,
    verticalSpacingDp: Dp = 12.dp,
    horizontalPaddingDp: Dp = 12.dp,
    posterSize: PosterSizeMode = PosterSizeMode.STANDARD
): TvAdaptiveGridSpec {
    val topBottomAllowance = 14f
    val labelBlockDp = 42f
    val twoRowCardMaxHeight = ((gridHeightDp.value - verticalSpacingDp.value - topBottomAllowance) / 2f)
        .coerceAtLeast(116f)
    val maxPosterHeight = (twoRowCardMaxHeight - labelBlockDp).coerceAtLeast(74f)
    val maxTwoRowWidth = maxPosterHeight * (2f / 3f)
    val scaleFactor = when (posterSize) {
        PosterSizeMode.COMPACT -> 0.88f
        PosterSizeMode.STANDARD -> 0.96f
        PosterSizeMode.LARGE -> 1.06f
    }
    val upperCap = if (posterSize == PosterSizeMode.LARGE) 142f else 132f
    val desiredWidth = (maxTwoRowWidth * scaleFactor).coerceIn(60f, upperCap)
    val usableWidth = (gridWidthDp.value - horizontalPaddingDp.value).coerceAtLeast(desiredWidth)
    val spacing = horizontalSpacingDp.value
    val columns = ceil(((usableWidth + spacing) / (desiredWidth + spacing)).toDouble())
        .toInt()
        .coerceIn(4, 10)
    val actualCellWidth = ((usableWidth - (columns - 1) * spacing) / columns).coerceAtLeast(60f)
    return TvAdaptiveGridSpec(
        columns = columns,
        cardWidth = actualCellWidth.dp
    )
}

internal fun computeAdaptiveTvGridCardWidthDp(
    gridHeightDp: Dp,
    posterSize: PosterSizeMode
): Dp {
    return computeAdaptiveTvGridSpec(
        gridWidthDp = 860.dp,
        gridHeightDp = gridHeightDp,
        posterSize = posterSize
    ).cardWidth
}

private val QuickSearchTerms = listOf(
    "Sci-Fi",
    "Action",
    "Comedy",
    "Thriller",
    "Sports",
    "News"
)

private val KidsQuickSearchTerms = listOf(
    "Disney",
    "Pixar",
    "Animation",
    "Adventure",
    "Family",
    "Cartoon"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    searchResultsState: UiState<List<StremioMetaPreview>>,
    iptvState: UiState<IptvCatalogData>,
    discoverCatalogsState: UiState<List<CatalogRow>> = UiState.Success(emptyList()),
    watchedMovieIds: Set<String> = emptySet(),
    kidsMode: Boolean = false,
    availableGenres: List<String> = if (kidsMode) KIDS_DISCOVER_GENRES else DEFAULT_DISCOVER_GENRES,
    useClickToTypeSearch: Boolean = LocalIsTv.current,
    onSearch: (String) -> Unit,
    onDiscover: ((query: String, genre: String?) -> Unit)? = null,
    onOpenMedia: (mediaId: String, mediaType: String, title: String, posterUrl: String) -> Unit,
    onPlayLiveChannel: (PlaybackRequest) -> Unit,
    focusEntryNonce: Long = 0L,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val useClickToType = isTv || useClickToTypeSearch
    val kaiSettings = LocalKaiSettings.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val horizontalPad = if (isTv) 28.dp else 20.dp
    val gridMinCellWidth = discoverGridMinCellWidthDp(isTv, kaiSettings.posterSize).dp
    val searchFocusRequester = remember { FocusRequester() }
    val restoredCardFocusRequester = remember { FocusRequester() }
    var lastHandledFocusNonce by rememberSaveable { mutableLongStateOf(0L) }
    var lastOpenedItemKey by rememberSaveable { mutableStateOf<String?>(null) }
    var shouldRestoreFocusOnEntry by remember { mutableStateOf(lastOpenedItemKey != null) }

    LaunchedEffect(focusEntryNonce) {
        if (focusEntryNonce > 0L && focusEntryNonce != lastHandledFocusNonce) {
            lastHandledFocusNonce = focusEntryNonce
            lastOpenedItemKey = null
            shouldRestoreFocusOnEntry = false
            keyboardController?.hide()
            withFrameNanos { }
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(DiscoverFilter.ALL) }
    var selectedGenre by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var showGenrePicker by remember { mutableStateOf(false) }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var lastScrollCriteria by rememberSaveable { mutableStateOf("") }

    val triggerDiscover: (String, String?) -> Unit = { nextQuery, nextGenre ->
        if (onDiscover != null) {
            onDiscover(nextQuery, nextGenre)
        } else {
            onSearch(nextQuery.ifBlank { nextGenre.orEmpty() })
        }
    }

    val isSearchOrGenreActive = query.isNotBlank() || !selectedGenre.isNullOrBlank()
    val discoverRows = (discoverCatalogsState as? UiState.Success)?.data.orEmpty()
    val catalogGroups = remember(discoverRows) { groupDiscoverCatalogRows(discoverRows) }
    val hasDiscoverCatalogs = discoverCatalogsState is UiState.Loading || discoverRows.isNotEmpty()
    val effectiveGroup = remember(catalogGroups, selectedGroupId) {
        if (selectedGroupId != null) catalogGroups.firstOrNull { it.id == selectedGroupId } else null
    }
    val effectiveGroupId = effectiveGroup?.id
    val quickPickPlan = remember(catalogGroups, effectiveGroupId, kidsMode) {
        planDiscoverQuickPicks(
            groups = catalogGroups,
            selectedGroupId = effectiveGroupId,
            kidsMode = kidsMode
        )
    }

    val selectCatalogGroup: (DiscoverCatalogGroup?) -> Unit = { group ->
        selectedGroupId = group?.id
        if (group != null) {
            // Prevent landing on an empty grid if the picked network only has Movies or Series
            if (filter == DiscoverFilter.MOVIES && !group.hasMovies && group.hasSeries) {
                filter = DiscoverFilter.ALL
            } else if (filter == DiscoverFilter.SERIES && !group.hasSeries && group.hasMovies) {
                filter = DiscoverFilter.ALL
            } else if (filter == DiscoverFilter.LIVE) {
                filter = DiscoverFilter.ALL
            }
        }
    }

    val mediaResults = if (isSearchOrGenreActive) {
        (searchResultsState as? UiState.Success)?.data.orEmpty()
            .filter { item ->
                when (filter) {
                    DiscoverFilter.ALL -> true
                    DiscoverFilter.MOVIES -> item.type == "movie"
                    DiscoverFilter.SERIES -> item.type == "series"
                    DiscoverFilter.LIVE -> false
                }
            }
    } else if (hasDiscoverCatalogs) {
        val activeRows = effectiveGroup?.rows ?: discoverRows
        interleaveCatalogRowItems(activeRows)
            .filter { item ->
                when (filter) {
                    DiscoverFilter.ALL -> true
                    DiscoverFilter.MOVIES -> item.type == "movie"
                    DiscoverFilter.SERIES -> item.type == "series"
                    DiscoverFilter.LIVE -> false
                }
            }
    } else {
        emptyList()
    }

    val allChannels = (iptvState as? UiState.Success)?.data?.channels.orEmpty()
    val matchingChannels = if (!isSearchOrGenreActive) {
        if (hasDiscoverCatalogs && filter == DiscoverFilter.LIVE) {
            allChannels
                .filter { !kidsMode || KidsContentFilter.isKidFriendlyChannel(it) }
                .take(48)
        } else {
            emptyList()
        }
    } else if (filter != DiscoverFilter.ALL && filter != DiscoverFilter.LIVE) {
        emptyList()
    } else {
        allChannels.filter { ch ->
            val matchesQuery = query.isBlank() ||
                ch.name.contains(query, ignoreCase = true) ||
                ch.groupTitle.contains(query, ignoreCase = true)
            val matchesGenre = selectedGenre.isNullOrBlank() ||
                genreMatches(ch.groupTitle, selectedGenre!!) ||
                genreMatches(ch.name, selectedGenre!!)
            (!kidsMode || KidsContentFilter.isKidFriendlyChannel(ch)) && matchesQuery && matchesGenre
        }.take(24)
    }

    val voiceController = rememberVoiceInputController(
        promptText = stringResource(R.string.voice_search_prompt_discover),
        onPartialResult = { partial ->
            query = partial
        },
        onFinalResult = { spoken ->
            query = spoken
            triggerDiscover(spoken, selectedGenre)
        }
    )

    val genreOptions = remember(availableGenres, kidsMode) {
        val base = if (kidsMode) KIDS_DISCOVER_GENRES else availableGenres
        base.ifEmpty { if (kidsMode) KIDS_DISCOVER_GENRES else DEFAULT_DISCOVER_GENRES }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad, vertical = if (isTv) 8.dp else 16.dp)
            .testTag("discover_screen")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Discover",
                style = if (isTv) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge
            )
            if (kidsMode) {
                Surface(
                    color = EmeraldSuccess.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("discover_kids_mode_badge")
                ) {
                    Text(
                        text = stringResource(R.string.kids_mode_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = EmeraldSuccess,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (isTv) {
                Text(
                    text = if (kidsMode) {
                        "Kid-friendly search • OK on Search to type, right for Voice"
                    } else {
                        "OK on Search to type, right for Voice • Back returns Home"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(if (isTv) 6.dp else 10.dp))

        // Click-to-Type Search bar + standalone focusable Voice Mic button.
        // Focusing Search NEVER pops up the keyboard until you click/press OK—gliding right to Voice is instant.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvClickToTypeSearchBar(
                value = query,
                onValueChange = {
                    query = it
                    triggerDiscover(it, selectedGenre)
                },
                placeholder = "Search movies, series, or live channels...",
                tvPlaceholder = "Search movies, series, or live channels...",
                onSubmitSearch = {
                    triggerDiscover(query, selectedGenre)
                    if (!useClickToType) {
                        focusManager.clearFocus()
                    }
                },
                testTag = "discover_search_input",
                clearButtonTestTag = "discover_clear_search_button",
                useClickToType = useClickToType,
                dismissEditingNonce = focusEntryNonce,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(searchFocusRequester)
            )

            TvVoiceActionButton(
                controller = voiceController,
                showLabel = isTv,
                testTag = "discover_voice_search_button"
            )

            if (useClickToType && query.isNotEmpty()) {
                TvActionPill(
                    text = "Clear",
                    icon = Icons.Default.Close,
                    onClick = {
                        query = ""
                        triggerDiscover("", selectedGenre)
                    },
                    modifier = Modifier
                        .height(46.dp)
                        .testTag("discover_clear_search_button")
                )
            }
        }

        VoiceStatusBanner(
            controller = voiceController,
            listeningHint = stringResource(R.string.voice_search_prompt_discover)
        )

        Spacer(modifier = Modifier.height(if (isTv) 6.dp else 12.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 8.dp else 10.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(DiscoverFilter.entries) { option ->
                TvFilterChip(
                    label = option.label,
                    selected = filter == option,
                    compact = isTv,
                    onClick = { filter = option },
                    modifier = Modifier.testTag("discover_filter_${option.name.lowercase()}")
                )
            }
            item(key = "discover_filter_genre") {
                TvFilterChip(
                    label = if (selectedGenre != null) "Genre: $selectedGenre" else "Genre",
                    selected = selectedGenre != null,
                    leadingIcon = Icons.Default.Category,
                    compact = isTv,
                    onClick = { showGenrePicker = true },
                    modifier = Modifier.testTag("discover_filter_genre")
                )
            }
            if (selectedGenre != null) {
                item(key = "discover_clear_genre") {
                    TvFilterChip(
                        label = "Clear Genre",
                        selected = false,
                        leadingIcon = Icons.Default.Close,
                        compact = isTv,
                        onClick = {
                            selectedGenre = null
                            triggerDiscover(query, null)
                        },
                        modifier = Modifier.testTag("discover_clear_genre")
                    )
                }
            }
        }

        if (!isSearchOrGenreActive && catalogGroups.isNotEmpty()) {
            Spacer(modifier = Modifier.height(if (isTv) 6.dp else 8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 7.dp else 8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.testTag("discover_catalog_chips_row")
            ) {
                item(key = "discover_catalog_all") {
                    TvFilterChip(
                        label = if (quickPickPlan.hasOverflow) "All" else "All Catalogs",
                        selected = effectiveGroupId == null,
                        compact = isTv,
                        onClick = { selectCatalogGroup(null) },
                        modifier = Modifier.testTag("discover_catalog_chip_all")
                    )
                }
                if (quickPickPlan.hasOverflow) {
                    item(key = "discover_more_networks") {
                        TvFilterChip(
                            label = "More Networks (${quickPickPlan.totalGroupCount})",
                            selected = false,
                            leadingIcon = Icons.Default.GridView,
                            compact = isTv,
                            onClick = { showCatalogPicker = true },
                            modifier = Modifier.testTag("discover_more_networks_button")
                        )
                    }
                }
                items(quickPickPlan.visibleGroups, key = { "discover_cat_${it.id}" }) { group ->
                    TvFilterChip(
                        label = group.label,
                        selected = effectiveGroupId == group.id,
                        compact = isTv,
                        onClick = { selectCatalogGroup(group) },
                        modifier = Modifier.testTag("discover_catalog_chip_${group.id}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(if (isTv) 6.dp else 14.dp))

        if (!isSearchOrGenreActive && !hasDiscoverCatalogs) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                item(key = "search_starter_card") {
                    Surface(
                        color = SlateSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discover_search_starter")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = CinemaCyan.copy(alpha = 0.18f),
                                    shape = CircleShape,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = CinemaCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Search Your Catalogs & Live TV",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (kidsMode) {
                                            "Type a title, use Voice Search, or pick a quick topic to find kid-friendly movies, shows, and channels."
                                        } else {
                                            "Type any movie, TV series, or live channel name above, or tap a quick search below."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            val quickTerms = if (kidsMode) KidsQuickSearchTerms else QuickSearchTerms
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                quickTerms.forEach { term ->
                                    TvActionPill(
                                        text = term,
                                        icon = Icons.Default.Search,
                                        onClick = {
                                            query = term
                                            triggerDiscover(term, selectedGenre)
                                        },
                                        modifier = Modifier.testTag(
                                            "quick_search_${term.lowercase().replace(' ', '_')}"
                                        )
                                    )
                                }
                            }
                            if (!kidsMode) {
                                Text(
                                    text = "Tip: In Add-ons & Sources, set any catalog add-on to Discover or Both to browse its full poster grid here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val resultsGridState = rememberLazyGridState()
            val scrollCriteriaKey = "${filter.name}|$query|${selectedGenre.orEmpty()}|${effectiveGroupId.orEmpty()}"
            LaunchedEffect(scrollCriteriaKey) {
                if (lastScrollCriteria.isNotEmpty() && lastScrollCriteria != scrollCriteriaKey) {
                    lastOpenedItemKey = null
                    resultsGridState.scrollToItem(0, 0)
                }
                lastScrollCriteria = scrollCriteriaKey
            }

            // When returning from Media Detail via Back, scroll to and focus the exact card the user opened.
            // Guarded by non-saveable `shouldRestoreFocusOnEntry` so clicking a card does NOT consume
            // `lastOpenedItemKey` before Discover leaves composition.
            val restoreTargetKey = if (shouldRestoreFocusOnEntry) lastOpenedItemKey else null
            var restoredCardHasFocus by remember(restoreTargetKey) { mutableStateOf(false) }
            val hasLoadingItem = if (isSearchOrGenreActive) {
                searchResultsState is UiState.Loading && matchingChannels.isEmpty()
            } else {
                discoverCatalogsState is UiState.Loading && mediaResults.isEmpty() && matchingChannels.isEmpty()
            }
            LaunchedEffect(shouldRestoreFocusOnEntry, restoreTargetKey, matchingChannels.size, mediaResults.size) {
                if (!shouldRestoreFocusOnEntry) return@LaunchedEffect
                val target = restoreTargetKey ?: return@LaunchedEffect
                val gridIndex = when {
                    target.startsWith("live_") -> {
                        val idx = matchingChannels.indexOfFirst { "live_${it.channelKey}" == target }
                        if (idx >= 0) (if (hasLoadingItem) 1 else 0) + idx else -1
                    }
                    target.startsWith("vod_") -> {
                        val idx = mediaResults.indexOfFirst { "vod_${it.type}_${it.id}" == target }
                        if (idx >= 0) (if (hasLoadingItem) 1 else 0) + matchingChannels.size + idx else -1
                    }
                    else -> -1
                }
                if (gridIndex >= 0) {
                    val isVisible = resultsGridState.layoutInfo.visibleItemsInfo.any { it.index == gridIndex }
                    if (!isVisible) {
                        resultsGridState.scrollToItem(gridIndex)
                    }
                    // Retry across a few frames so focus lands squarely on the card even after NavHost transitions
                    repeat(6) { attempt ->
                        withFrameNanos { }
                        if (!restoredCardHasFocus) {
                            runCatching { restoredCardFocusRequester.requestFocus() }
                        }
                        if (restoredCardHasFocus) return@repeat
                        if (attempt >= 2) delay(40)
                    }
                    // Confirm once more after short transition settle window in case the exiting detail screen yielded focus to the sidebar
                    if (!restoredCardHasFocus) {
                        delay(100)
                        runCatching { restoredCardFocusRequester.requestFocus() }
                    }
                    shouldRestoreFocusOnEntry = false
                    lastOpenedItemKey = null
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val tvGridSpacing = 12.dp
                val tvSpec = if (isTv) {
                    computeAdaptiveTvGridSpec(
                        gridWidthDp = maxWidth,
                        gridHeightDp = maxHeight,
                        horizontalSpacingDp = tvGridSpacing,
                        verticalSpacingDp = tvGridSpacing,
                        horizontalPaddingDp = 12.dp,
                        posterSize = kaiSettings.posterSize
                    )
                } else {
                    null
                }
                val activeCardWidth = tvSpec?.cardWidth ?: gridMinCellWidth
                val liveCardHeight = if (isTv) {
                    (activeCardWidth * 1.5f + 36.dp).coerceIn(132.dp, 190.dp)
                } else {
                    190.dp
                }

                LazyVerticalGrid(
                    state = resultsGridState,
                    columns = if (tvSpec != null) GridCells.Fixed(tvSpec.columns) else GridCells.Adaptive(minSize = gridMinCellWidth),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) tvGridSpacing else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) tvGridSpacing else 16.dp),
                    contentPadding = PaddingValues(
                        start = if (isTv) 6.dp else 0.dp,
                        end = if (isTv) 6.dp else 0.dp,
                        top = 6.dp,
                        bottom = 28.dp
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("discover_results_grid")
                ) {
                    if (hasLoadingItem) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "search_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = CinemaCyan)
                            }
                        }
                    }

                    items(matchingChannels, key = { "live_${it.channelKey}" }) { ch ->
                        val itemKey = "live_${ch.channelKey}"
                        val restoreMod = if (restoreTargetKey == itemKey) {
                            Modifier
                                .focusRequester(restoredCardFocusRequester)
                                .onFocusChanged { if (it.isFocused) restoredCardHasFocus = true }
                        } else {
                            Modifier
                        }
                        LiveChannelMiniCard(
                            channel = ch,
                            cardHeight = liveCardHeight,
                            modifier = restoreMod,
                            onClick = {
                                lastOpenedItemKey = itemKey
                                onPlayLiveChannel(
                                    PlaybackRequest(
                                        mediaId = ch.channelKey,
                                        mediaType = "tv",
                                        title = ch.name,
                                        subtitle = ch.nowPlayingTitle.ifBlank { ch.groupTitle },
                                        posterUrl = ch.logoUrl,
                                        streamUrl = ch.streamUrl,
                                        isLive = true
                                    )
                                )
                            }
                        )
                    }
                    items(mediaResults, key = { "vod_${it.type}_${it.id}" }) { item ->
                        val itemKey = "vod_${item.type}_${item.id}"
                        val restoreMod = if (restoreTargetKey == itemKey) {
                            Modifier
                                .focusRequester(restoredCardFocusRequester)
                                .onFocusChanged { if (it.isFocused) restoredCardHasFocus = true }
                        } else {
                            Modifier
                        }
                        FocusablePosterCard(
                            title = item.name,
                            posterUrl = item.poster,
                            subtitle = item.releaseInfo ?: item.type.uppercase(),
                            rating = item.imdbRating,
                            isWatched = watchedMovieIds.contains(item.id),
                            onClick = {
                                lastOpenedItemKey = itemKey
                                onOpenMedia(item.id, item.type, item.name, item.poster.orEmpty())
                            },
                            cardWidth = activeCardWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(restoreMod)
                                .testTag("discover_poster_${item.id}")
                        )
                    }
                }
            }
        }
    }

    if (showGenrePicker) {
        DiscoverGenrePickerDialog(
            genres = genreOptions,
            selectedGenre = selectedGenre,
            onSelectGenre = { chosen ->
                selectedGenre = chosen
                showGenrePicker = false
                triggerDiscover(query, chosen)
            },
            onDismiss = { showGenrePicker = false }
        )
    }

    if (showCatalogPicker) {
        DiscoverCatalogPickerDialog(
            groups = catalogGroups,
            selectedGroupId = effectiveGroupId,
            onSelectGroup = { chosen ->
                selectCatalogGroup(chosen)
                showCatalogPicker = false
            },
            onDismiss = { showCatalogPicker = false }
        )
    }
}

@Composable
private fun DiscoverGenrePickerDialog(
    genres: List<String>,
    selectedGenre: String?,
    onSelectGenre: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val initialFocusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        BackHandler(onBack = onDismiss)

        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { initialFocusRequester.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 32.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.65f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .heightIn(max = 460.dp)
                    .testTag("discover_genre_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Category,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Choose a Genre",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                        TvActionPill(
                            text = "Close",
                            icon = Icons.Default.Close,
                            onClick = onDismiss,
                            modifier = Modifier.testTag("discover_genre_dialog_close")
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 132.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        item(key = "genre_all") {
                            TvFilterChip(
                                label = "All Genres",
                                selected = selectedGenre == null,
                                onClick = { onSelectGenre(null) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (selectedGenre == null) {
                                            Modifier.focusRequester(initialFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag("discover_genre_option_all")
                            )
                        }
                        items(genres, key = { "genre_$it" }) { genre ->
                            val isSelected = selectedGenre.equals(genre, ignoreCase = true)
                            TvFilterChip(
                                label = genre,
                                selected = isSelected,
                                onClick = { onSelectGenre(genre) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isSelected) {
                                            Modifier.focusRequester(initialFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag(
                                        "discover_genre_option_${genre.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverCatalogPickerDialog(
    groups: List<DiscoverCatalogGroup>,
    selectedGroupId: String?,
    onSelectGroup: (DiscoverCatalogGroup?) -> Unit,
    onDismiss: () -> Unit
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    val initialFocusRequester = remember { FocusRequester() }
    val networkGroups = remember(groups) {
        groups.filter { it.section == DiscoverCatalogSection.NETWORK }
    }
    val curatedGroups = remember(groups) {
        groups.filter { it.section == DiscoverCatalogSection.CURATED }
    }
    val addonGroups = remember(groups) {
        groups.filter { it.section == DiscoverCatalogSection.ADDON }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        BackHandler(onBack = onDismiss)

        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { initialFocusRequester.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.74f))
                .padding(horizontal = if (isTv) 32.dp else 18.dp, vertical = if (isTv) 20.dp else 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.65f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 740.dp)
                    .heightIn(max = if (isTv) 470.dp else 560.dp)
                    .testTag("discover_catalog_picker_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(if (isTv) 18.dp else 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Networks & Catalogs",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = "Use the Movies / TV Shows bar above to filter any network",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TvActionPill(
                            text = "Close",
                            icon = Icons.Default.Close,
                            compact = isTv,
                            onClick = onDismiss,
                            modifier = Modifier.testTag("discover_catalog_picker_close")
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (isTv) 150.dp else 136.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        item(
                            key = "catalog_modal_all",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            TvFilterChip(
                                label = "All Networks & Catalogs",
                                selected = selectedGroupId == null,
                                leadingIcon = Icons.Default.GridView,
                                compact = isTv,
                                onClick = { onSelectGroup(null) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (selectedGroupId == null) {
                                            Modifier.focusRequester(initialFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag("discover_catalog_modal_all")
                            )
                        }

                        if (networkGroups.isNotEmpty()) {
                            item(
                                key = "section_networks",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                DiscoverPickerSectionHeading(
                                    title = "Streaming Networks",
                                    icon = Icons.Default.Tv
                                )
                            }
                            items(networkGroups, key = { "modal_${it.id}" }) { group ->
                                val isSelected = selectedGroupId == group.id
                                val chipLabel = if (group.mediaBadge != null) {
                                    "${group.fullLabel} (${group.mediaBadge})"
                                } else {
                                    group.fullLabel
                                }
                                TvFilterChip(
                                    label = chipLabel,
                                    selected = isSelected,
                                    compact = isTv,
                                    onClick = { onSelectGroup(group) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isSelected) {
                                                Modifier.focusRequester(initialFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .testTag("discover_catalog_modal_${group.id}")
                                )
                            }
                        }

                        if (curatedGroups.isNotEmpty()) {
                            item(
                                key = "section_curated",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                DiscoverPickerSectionHeading(
                                    title = "Curated Lists",
                                    icon = Icons.Default.AutoAwesome
                                )
                            }
                            items(curatedGroups, key = { "modal_${it.id}" }) { group ->
                                val isSelected = selectedGroupId == group.id
                                TvFilterChip(
                                    label = group.fullLabel,
                                    selected = isSelected,
                                    compact = isTv,
                                    onClick = { onSelectGroup(group) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isSelected) {
                                                Modifier.focusRequester(initialFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .testTag("discover_catalog_modal_${group.id}")
                                )
                            }
                        }

                        if (addonGroups.isNotEmpty()) {
                            item(
                                key = "section_addons",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                DiscoverPickerSectionHeading(
                                    title = "Other Add-on Catalogs",
                                    icon = Icons.Default.Extension
                                )
                            }
                            items(addonGroups, key = { "modal_${it.id}" }) { group ->
                                val isSelected = selectedGroupId == group.id
                                TvFilterChip(
                                    label = group.fullLabel,
                                    selected = isSelected,
                                    compact = isTv,
                                    onClick = { onSelectGroup(group) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isSelected) {
                                                Modifier.focusRequester(initialFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .testTag("discover_catalog_modal_${group.id}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverPickerSectionHeading(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CinemaCyan,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = CinemaCyan
        )
    }
}

@Composable
private fun LiveChannelMiniCard(
    channel: IptvChannel,
    cardHeight: Dp = 172.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    TvFocusableContainer(
        onClick = onClick,
        defaultBorderColor = BroadcastAmber.copy(alpha = 0.45f),
        focusedBorderColor = CinemaCyan,
        focusedScale = 1.05f,
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
    ) { isFocused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = BroadcastAmber.copy(alpha = 0.2f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "LIVE TV",
                    style = MaterialTheme.typography.labelSmall,
                    color = BroadcastAmber,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isTv) 68.dp else 80.dp),
                contentAlignment = Alignment.Center
            ) {
                if (channel.logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = BroadcastAmber,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Column {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isFocused) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = channel.groupTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
