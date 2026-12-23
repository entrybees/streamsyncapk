package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CatalogRow
import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.model.NewEpisodeAlert
import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioMetaPreview
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchlistEntry
import com.example.data.remote.KidsContentFilter
import com.example.data.settings.HeroSourceFilter
import com.example.data.settings.LiveChannelPreviewStore
import com.example.data.settings.LocalKaiSettings
import com.example.data.settings.PosterSizeMode
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.FocusablePosterCard
import com.example.ui.components.LocalIsTv
import com.example.ui.components.NewEpisodeAlertCard
import com.example.ui.components.PinnedLiveChannelCard
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFocusCircleButton
import com.example.ui.components.computeTvLiveChannelCardWidthDp
import com.example.ui.components.noIndicationClickable
import com.example.ui.components.resolveContinueWatchingBadgeInfo
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HomeFeaturedPillText
import com.example.ui.theme.HomeFrostedButtonText
import com.example.ui.theme.HomeMetadataText
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ProfilePickerCyanGlow
import com.example.ui.theme.ProfilePickerFocusRing
import com.example.ui.theme.ProfilePickerKidsAmberText
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    activeProfile: UserProfile,
    watchHistoryState: UiState<List<WatchHistoryEntry>>,
    watchlistState: UiState<List<WatchlistEntry>>,
    iptvFavoritesState: UiState<List<IptvFavorite>>,
    catalogsState: UiState<List<CatalogRow>>,
    newEpisodeAlerts: List<NewEpisodeAlert>,
    continueWatchingUpNext: Map<String, NewEpisodeAlert> = emptyMap(),
    onOpenMedia: (mediaId: String, mediaType: String, title: String, posterUrl: String, episodeId: String) -> Unit,
    onToggleWatchlist: (mediaId: String, mediaType: String, title: String, posterUrl: String, year: String, inList: Boolean) -> Unit,
    onRemoveWatchHistory: (String) -> Unit,
    onPlayLiveChannel: (PlaybackRequest) -> Unit,
    onRefreshCatalogs: () -> Unit,
    onGoToLiveTv: () -> Unit,
    liveChannels: List<IptvChannel> = emptyList(),
    focusEntryNonce: Long = 0L,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    val kaiSettings = LocalKaiSettings.current
    val colors = MaterialTheme.colorScheme
    val horizontalPad = if (isTv) 24.dp else 20.dp
    val phonePosterWidth = kaiSettings.posterSize.phoneWidthDp.dp

    LaunchedEffect(Unit) {
        LiveChannelPreviewStore.ensureLoaded(context)
    }
    val liveChannelSnapshots by LiveChannelPreviewStore.snapshots.collectAsStateWithLifecycle()
    val liveChannelsByKey = remember(liveChannels) {
        liveChannels.associateBy { it.channelKey }
    }
    val liveChannelsByUrl = remember(liveChannels) {
        liveChannels.filter { it.streamUrl.isNotBlank() }.associateBy { it.streamUrl }
    }

    val historyItems = (watchHistoryState as? UiState.Success)?.data.orEmpty()
    val watchlistItems = (watchlistState as? UiState.Success)?.data.orEmpty()
    val rawFavoriteChannels = (iptvFavoritesState as? UiState.Success)?.data.orEmpty()
    val favoriteChannels = remember(rawFavoriteChannels, activeProfile.kidsMode) {
        if (activeProfile.kidsMode) {
            rawFavoriteChannels.filter { KidsContentFilter.isKidFriendlyFavorite(it) }
        } else {
            rawFavoriteChannels
        }
    }
    val catalogRows = (catalogsState as? UiState.Success)?.data.orEmpty()

    val heroPool = remember(catalogRows, kaiSettings.heroSourceFilter) {
        val candidates = catalogRows.flatMap { row ->
            row.items.filter { item ->
                when (kaiSettings.heroSourceFilter) {
                    HeroSourceFilter.ALL -> true
                    HeroSourceFilter.MOVIES -> item.type.equals("movie", ignoreCase = true)
                    HeroSourceFilter.SERIES -> item.type.equals("series", ignoreCase = true)
                }
            }
        }
        candidates.distinctBy { "${it.type}:${it.id}" }.take(8)
    }

    var heroIndex by remember(heroPool) { mutableIntStateOf(0) }
    var focusedPreviewItem by remember { mutableStateOf<StremioMetaPreview?>(null) }
    var suppressNextAutoFocusPreview by remember { mutableStateOf(false) }
    var isHeroFocused by remember { mutableStateOf(false) }

    val activeHeroItem: StremioMetaPreview? = if (kaiSettings.focusPreviewOnHome && focusedPreviewItem != null) {
        focusedPreviewItem
    } else {
        heroPool.getOrNull(heroIndex.coerceIn(0, (heroPool.size - 1).coerceAtLeast(0)))
            ?: catalogRows.firstOrNull()?.items?.firstOrNull()
    }

    val watchlistIds = watchlistItems.map { it.mediaId }.toSet()
    val watchedMovieIds = historyItems.filter { it.isMovieWatched }.map { it.mediaId }.toSet()
    val newEpisodeByMediaId = remember(newEpisodeAlerts) {
        newEpisodeAlerts.associateBy { it.mediaId }
    }
    val continueWatchingUpNextByMediaId = remember(newEpisodeByMediaId, continueWatchingUpNext) {
        newEpisodeByMediaId + continueWatchingUpNext
    }

    val entryFocusRequester = remember { FocusRequester() }
    val restoredItemFocusRequester = remember { FocusRequester() }
    var lastHandledFocusNonce by rememberSaveable { mutableLongStateOf(0L) }
    var lastOpenedItemKey by rememberSaveable { mutableStateOf<String?>(null) }
    var shouldRestoreFocusOnEntry by remember { mutableStateOf(lastOpenedItemKey != null) }
    val restoreTargetKey = if (shouldRestoreFocusOnEntry) lastOpenedItemKey else null
    var restoredItemHasFocus by remember(restoreTargetKey) { mutableStateOf(false) }
    val verticalListState = rememberLazyListState()
    var hasUserScrolledHome by rememberSaveable(activeProfile.id) { mutableStateOf(false) }
    var isProgrammaticTopSnap by remember { mutableStateOf(false) }

    LaunchedEffect(verticalListState) {
        snapshotFlow { verticalListState.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling && !isProgrammaticTopSnap &&
                    (verticalListState.firstVisibleItemIndex > 0 || verticalListState.firstVisibleItemScrollOffset > 40)
                ) {
                    hasUserScrolledHome = true
                } else if (!scrolling &&
                    verticalListState.firstVisibleItemIndex == 0 &&
                    verticalListState.firstVisibleItemScrollOffset == 0
                ) {
                    hasUserScrolledHome = false
                }
            }
    }

    val isAtTopOfHome by remember {
        derivedStateOf {
            verticalListState.firstVisibleItemIndex == 0 &&
                verticalListState.firstVisibleItemScrollOffset < 80
        }
    }

    // Pause hero auto-rotation automatically while user focuses hero controls or scrolls down.
    val shouldAutoRotateHero = kaiSettings.heroAutoRotate &&
        heroPool.size > 1 &&
        focusedPreviewItem == null &&
        !isHeroFocused &&
        isAtTopOfHome

    LaunchedEffect(heroPool, shouldAutoRotateHero) {
        if (shouldAutoRotateHero) {
            while (true) {
                delay(9_000L)
                heroIndex = (heroIndex + 1) % heroPool.size
            }
        }
    }

    val firstSectionKey = remember(
        newEpisodeAlerts.isNotEmpty(),
        historyItems.isNotEmpty(),
        favoriteChannels.isNotEmpty(),
        catalogRows.firstOrNull()?.items?.isNotEmpty() == true
    ) {
        when {
            newEpisodeAlerts.isNotEmpty() -> "new_ep"
            historyItems.isNotEmpty() -> "cw"
            favoriteChannels.isNotEmpty() -> "live"
            catalogRows.firstOrNull()?.items?.isNotEmpty() == true -> "catalog"
            else -> null
        }
    }

    // Keep Home anchored at row #1 whenever higher-priority top sections (e.g., New Episodes,
    // Continue Watching, Pinned Live) finish loading asynchronously above already-rendered rows,
    // so they never get pushed up out of sight underneath the pinned TV Hero Banner.
    val hasHeroItemInColumn = !isTv && kaiSettings.showHeroBanner && activeHeroItem != null
    var prevHasHeroInColumn by remember(activeProfile.id) { mutableStateOf(hasHeroItemInColumn) }
    var prevHasNewEpisodes by remember(activeProfile.id) { mutableStateOf(newEpisodeAlerts.isNotEmpty()) }
    var prevHasHistory by remember(activeProfile.id) { mutableStateOf(historyItems.isNotEmpty()) }
    var prevHasFavorites by remember(activeProfile.id) { mutableStateOf(favoriteChannels.isNotEmpty()) }
    var prevFirstSectionKey by remember(activeProfile.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(
        activeProfile.id,
        hasHeroItemInColumn,
        newEpisodeAlerts.isNotEmpty(),
        historyItems.isNotEmpty(),
        favoriteChannels.isNotEmpty(),
        firstSectionKey,
        shouldRestoreFocusOnEntry
    ) {
        fun sectionPriority(key: String?): Int = when (key) {
            "new_ep" -> 0
            "cw" -> 1
            "live" -> 2
            "catalog" -> 3
            else -> 99
        }
        val hasNewEp = newEpisodeAlerts.isNotEmpty()
        val hasHistory = historyItems.isNotEmpty()
        val hasFavs = favoriteChannels.isNotEmpty()

        val insertedAboveTop =
            (hasHeroItemInColumn && !prevHasHeroInColumn) ||
            (hasNewEp && !prevHasNewEpisodes) ||
            (hasHistory && !prevHasHistory && !hasNewEp) ||
            (hasFavs && !prevHasFavorites && !hasNewEp && !hasHistory) ||
            (firstSectionKey != null && prevFirstSectionKey != null &&
                sectionPriority(firstSectionKey) < sectionPriority(prevFirstSectionKey))

        prevHasHeroInColumn = hasHeroItemInColumn
        prevHasNewEpisodes = hasNewEp
        prevHasHistory = hasHistory
        prevHasFavorites = hasFavs
        prevFirstSectionKey = firstSectionKey

        if (insertedAboveTop && !shouldRestoreFocusOnEntry && !hasUserScrolledHome) {
            isProgrammaticTopSnap = true
            try {
                verticalListState.scrollToItem(0, 0)
            } finally {
                isProgrammaticTopSnap = false
            }
        }
    }

    LaunchedEffect(focusEntryNonce, firstSectionKey) {
        if (focusEntryNonce > 0L && focusEntryNonce != lastHandledFocusNonce && firstSectionKey != null) {
            lastHandledFocusNonce = focusEntryNonce
            lastOpenedItemKey = null
            shouldRestoreFocusOnEntry = false
            hasUserScrolledHome = false
            // Keep Featured Hero rotating on initial Home entry instead of immediately hijacking it with card #0
            suppressNextAutoFocusPreview = true
            focusedPreviewItem = null
            isProgrammaticTopSnap = true
            try {
                verticalListState.scrollToItem(0, 0)
            } finally {
                isProgrammaticTopSnap = false
            }
            withFrameNanos { }
            runCatching { entryFocusRequester.requestFocus() }
        }
    }

    // When returning from Media Detail via Back, scroll directly to the section/card the user opened
    // and reclaim D-pad focus so focus never jumps to the left navigation rail.
    LaunchedEffect(
        shouldRestoreFocusOnEntry,
        restoreTargetKey,
        activeHeroItem?.id,
        newEpisodeAlerts.size,
        historyItems.size,
        favoriteChannels.size,
        catalogRows.size
    ) {
        if (!shouldRestoreFocusOnEntry) return@LaunchedEffect
        val target = restoreTargetKey ?: return@LaunchedEffect

        val hasHeroInColumn = !isTv && kaiSettings.showHeroBanner && activeHeroItem != null
        var verticalIndex: Int? = null
        var targetExists = false

        when {
            target == "hero_watch_now" || target == "hero_details" -> {
                if (kaiSettings.showHeroBanner && activeHeroItem != null) {
                    targetExists = true
                    if (hasHeroInColumn) verticalIndex = 0
                }
            }
            target.startsWith("new_ep_") -> {
                if (newEpisodeAlerts.any { "new_ep_${it.mediaId}" == target }) {
                    targetExists = true
                    verticalIndex = if (hasHeroInColumn) 1 else 0
                }
            }
            target.startsWith("cw_") -> {
                if (historyItems.any { "cw_${it.id}" == target }) {
                    targetExists = true
                    var idx = if (hasHeroInColumn) 1 else 0
                    if (newEpisodeAlerts.isNotEmpty()) idx += 1
                    verticalIndex = idx
                }
            }
            target.startsWith("live_") -> {
                if (favoriteChannels.any { "live_${it.id}" == target }) {
                    targetExists = true
                    var idx = if (hasHeroInColumn) 1 else 0
                    if (newEpisodeAlerts.isNotEmpty()) idx += 1
                    if (historyItems.isNotEmpty()) idx += 1
                    verticalIndex = idx
                }
            }
            target.startsWith("catalog_") -> {
                val matchedRowIndex = catalogRows.indexOfFirst { row ->
                    row.items.any { "catalog_${row.key}_${it.id}" == target }
                }
                if (matchedRowIndex >= 0) {
                    targetExists = true
                    var idx = if (hasHeroInColumn) 1 else 0
                    if (newEpisodeAlerts.isNotEmpty()) idx += 1
                    if (historyItems.isNotEmpty()) idx += 1
                    if (favoriteChannels.isNotEmpty()) idx += 1
                    verticalIndex = idx + matchedRowIndex
                }
            }
        }

        if (targetExists) {
            if (verticalIndex != null) {
                val isSectionVisible = verticalListState.layoutInfo.visibleItemsInfo.any { it.index == verticalIndex }
                if (!isSectionVisible) {
                    verticalListState.scrollToItem(verticalIndex)
                }
            }
            repeat(6) { attempt ->
                withFrameNanos { }
                if (!restoredItemHasFocus) {
                    runCatching { restoredItemFocusRequester.requestFocus() }
                }
                if (restoredItemHasFocus) return@repeat
                if (attempt >= 2) delay(40)
            }
            if (!restoredItemHasFocus) {
                delay(100)
                runCatching { restoredItemFocusRequester.requestFocus() }
            }
            shouldRestoreFocusOnEntry = false
            lastOpenedItemKey = null
        } else if (
            firstSectionKey != null &&
            watchHistoryState !is UiState.Loading &&
            catalogsState !is UiState.Loading
        ) {
            // Card no longer exists in its original row (e.g., watched a New Episode card);
            // reclaim focus on the first available Home item instead of letting focus drift to the rail.
            withFrameNanos { }
            runCatching { entryFocusRequester.requestFocus() }
            shouldRestoreFocusOnEntry = false
            lastOpenedItemKey = null
        }
    }

    val buildHomeRowsContent: (Dp) -> (LazyListScope.() -> Unit) = { rowPosterWidth ->
        {
        if (newEpisodeAlerts.isNotEmpty()) {
            item(key = "new_episodes_section") {
                val rowListState = rememberLazyListState()
                LaunchedEffect(restoreTargetKey, newEpisodeAlerts.size) {
                    val target = restoreTargetKey ?: return@LaunchedEffect
                    val idx = newEpisodeAlerts.indexOfFirst { "new_ep_${it.mediaId}" == target }
                    if (idx >= 0 && rowListState.layoutInfo.visibleItemsInfo.none { it.index == idx }) {
                        rowListState.scrollToItem(idx)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(if (isTv) 3.dp else 8.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.new_episodes_ready),
                        subtitle = if (isTv) null else stringResource(R.string.new_episodes_subtitle),
                        horizontalPadding = horizontalPad
                    )
                    LazyRow(
                        state = rowListState,
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = if (isTv) 5.dp else 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 16.dp)
                    ) {
                        items(newEpisodeAlerts.size, key = { "new_ep_${newEpisodeAlerts[it].mediaId}" }) { idx ->
                            val alert = newEpisodeAlerts[idx]
                            val itemKey = "new_ep_${alert.mediaId}"
                            val restoreMod = if (restoreTargetKey == itemKey) {
                                Modifier
                                    .focusRequester(restoredItemFocusRequester)
                                    .onFocusChanged { if (it.isFocused) restoredItemHasFocus = true }
                            } else {
                                Modifier
                            }
                            NewEpisodeAlertCard(
                                alert = alert,
                                onClick = {
                                    lastOpenedItemKey = itemKey
                                    onOpenMedia(
                                        alert.mediaId,
                                        "series",
                                        alert.seriesTitle,
                                        alert.posterUrl,
                                        alert.nextEpisode.id
                                    )
                                },
                                modifier = Modifier
                                    .then(
                                        if (firstSectionKey == "new_ep" && idx == 0) {
                                            Modifier.focusRequester(entryFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .then(restoreMod)
                            )
                        }
                    }
                }
            }
        }

        if (historyItems.isNotEmpty()) {
            item(key = "continue_watching_section") {
                val rowListState = rememberLazyListState()
                LaunchedEffect(restoreTargetKey, historyItems.size) {
                    val target = restoreTargetKey ?: return@LaunchedEffect
                    val idx = historyItems.indexOfFirst { "cw_${it.id}" == target }
                    if (idx >= 0 && rowListState.layoutInfo.visibleItemsInfo.none { it.index == idx }) {
                        rowListState.scrollToItem(idx)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(if (isTv) 3.dp else 8.dp)) {
                    SectionHeader(
                        title = "${stringResource(R.string.continue_watching)} — ${activeProfile.name}",
                        subtitle = if (isTv) null else "Private progress synced to your profile",
                        horizontalPadding = horizontalPad
                    )
                    LazyRow(
                        state = rowListState,
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = if (isTv) 9.dp else 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 13.dp else 16.dp)
                    ) {
                        items(historyItems.size, key = { historyItems[it].id }) { idx ->
                            val entry = historyItems[idx]
                            val hasNewLibraryEp = newEpisodeByMediaId.containsKey(entry.mediaId)
                            val upNextAlert = continueWatchingUpNextByMediaId[entry.mediaId]
                            val cwBadge = remember(entry, upNextAlert) {
                                resolveContinueWatchingBadgeInfo(entry, upNextAlert)
                            }
                            val itemKey = "cw_${entry.id}"
                            val restoreMod = if (restoreTargetKey == itemKey) {
                                Modifier
                                    .focusRequester(restoredItemFocusRequester)
                                    .onFocusChanged { if (it.isFocused) restoredItemHasFocus = true }
                            } else {
                                Modifier
                            }
                            ContinueWatchingCard(
                                entry = entry,
                                hasNewEpisode = hasNewLibraryEp,
                                nextEpisodeAlert = upNextAlert,
                                cardWidth = rowPosterWidth,
                                showTextLabels = !isTv,
                                minimalObsidianFocus = isTv,
                                onFocused = {
                                    if (suppressNextAutoFocusPreview) {
                                        suppressNextAutoFocusPreview = false
                                    } else if (kaiSettings.focusPreviewOnHome) {
                                        focusedPreviewItem = StremioMetaPreview(
                                            id = entry.mediaId,
                                            type = entry.mediaType,
                                            name = entry.title,
                                            poster = entry.posterUrl,
                                            background = entry.backdropUrl,
                                            description = cwBadge.subtitleText.takeIf { it.isNotBlank() }
                                        )
                                    }
                                },
                                onClick = {
                                    lastOpenedItemKey = itemKey
                                    onOpenMedia(
                                        entry.mediaId,
                                        entry.mediaType,
                                        entry.title,
                                        entry.posterUrl,
                                        cwBadge.targetEpisodeId
                                    )
                                },
                                onRemove = { onRemoveWatchHistory(entry.id) },
                                modifier = Modifier
                                    .then(
                                        if (firstSectionKey == "cw" && idx == 0) {
                                            Modifier.focusRequester(entryFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .then(restoreMod)
                            )
                        }
                    }
                }
            }
        }

        if (favoriteChannels.isNotEmpty()) {
            item(key = "favorite_live_channels") {
                val rowListState = rememberLazyListState()
                LaunchedEffect(restoreTargetKey, favoriteChannels.size) {
                    val target = restoreTargetKey ?: return@LaunchedEffect
                    val idx = favoriteChannels.indexOfFirst { "live_${it.id}" == target }
                    if (idx >= 0 && rowListState.layoutInfo.visibleItemsInfo.none { it.index == idx }) {
                        rowListState.scrollToItem(idx)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(if (isTv) 3.dp else 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Pinned Live Channels",
                                    style = if (isTv) {
                                        MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        MaterialTheme.typography.titleLarge
                                    },
                                    color = if (isTv) Color.White else MaterialTheme.colorScheme.onBackground
                                )
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = CinemaCyan,
                                    modifier = Modifier
                                        .size(if (isTv) 14.dp else 16.dp)
                                        .rotate(35f)
                                )
                            }
                            if (!isTv) {
                                Text(
                                    text = "Quick-tune IPTV favorites for ${activeProfile.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                        TvActionPill(
                            text = "All Channels",
                            onClick = onGoToLiveTv
                        )
                    }
                    val liveCardWidth = if (isTv) {
                        computeTvLiveChannelCardWidthDp(rowPosterWidth)
                    } else {
                        204.dp
                    }
                    LazyRow(
                        state = rowListState,
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = if (isTv) 8.dp else 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 14.dp)
                    ) {
                        items(favoriteChannels.size, key = { favoriteChannels[it].id }) { idx ->
                            val fav = favoriteChannels[idx]
                            val matchedLiveChannel = liveChannelsByKey[fav.channelKey]
                                ?: fav.streamUrl.takeIf { it.isNotBlank() }?.let { liveChannelsByUrl[it] }
                            val snapshot = LiveChannelPreviewStore.resolveSnapshot(
                                snapshots = liveChannelSnapshots,
                                channelKey = fav.channelKey,
                                streamUrl = fav.streamUrl
                            )
                            val itemKey = "live_${fav.id}"
                            val restoreMod = if (restoreTargetKey == itemKey) {
                                Modifier
                                    .focusRequester(restoredItemFocusRequester)
                                    .onFocusChanged { if (it.isFocused) restoredItemHasFocus = true }
                            } else {
                                Modifier
                            }
                            PinnedLiveChannelCard(
                                favorite = fav,
                                liveChannel = matchedLiveChannel,
                                snapshot = snapshot,
                                cardWidth = liveCardWidth,
                                onClick = {
                                    lastOpenedItemKey = itemKey
                                    onPlayLiveChannel(
                                        PlaybackRequest(
                                            mediaId = fav.channelKey,
                                            mediaType = "tv",
                                            title = fav.channelName,
                                            subtitle = fav.groupTitle,
                                            posterUrl = fav.logoUrl,
                                            streamUrl = fav.streamUrl,
                                            isLive = true
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .then(
                                        if (firstSectionKey == "live" && idx == 0) {
                                            Modifier.focusRequester(entryFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .then(restoreMod)
                            )
                        }
                    }
                }
            }
        }

        when (catalogsState) {
            is UiState.Loading -> {
                item(key = "catalogs_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = colors.primary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (activeProfile.kidsMode) {
                                    "Loading kid-friendly movies & shows..."
                                } else {
                                    "Loading Stremio catalogs..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            is UiState.Error -> {
                item(key = "catalogs_error") {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = catalogsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.error
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            TvActionPill(
                                text = "Retry Catalogs",
                                icon = Icons.Default.Refresh,
                                primary = true,
                                onClick = onRefreshCatalogs
                            )
                        }
                    }
                }
            }
            is UiState.Success -> {
                if (catalogRows.isEmpty()) {
                    item(key = "catalogs_empty") {
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = if (activeProfile.kidsMode) {
                                        "No kid-friendly catalogs found for ${activeProfile.name}"
                                    } else {
                                        "No catalog add-ons enabled for ${activeProfile.name}"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (activeProfile.kidsMode) {
                                        "Kids Mode only displays family-friendly and animated titles. Make sure Cinemeta or a family catalog add-on is enabled in Sources."
                                    } else {
                                        "Head to Add-ons & IPTV to enable Cinemeta or install your own Stremio add-on URL."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(catalogRows.size, key = { catalogRows[it].key }) { rowIndex ->
                        val row = catalogRows[rowIndex]
                        val rowListState = rememberLazyListState()
                        LaunchedEffect(restoreTargetKey, row.items.size) {
                            val target = restoreTargetKey ?: return@LaunchedEffect
                            val idx = row.items.indexOfFirst { "catalog_${row.key}_${it.id}" == target }
                            if (idx >= 0 && rowListState.layoutInfo.visibleItemsInfo.none { it.index == idx }) {
                                rowListState.scrollToItem(idx)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(if (isTv) 2.dp else 8.dp)) {
                            SectionHeader(
                                title = row.title,
                                subtitle = if (isTv) null else row.addonName,
                                horizontalPadding = horizontalPad
                            )
                            LazyRow(
                                state = rowListState,
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = if (isTv) 9.dp else 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isTv) 13.dp else 16.dp)
                            ) {
                                items(row.items.size, key = { "${row.key}_${row.items[it].id}_$it" }) { itemIndex ->
                                    val item = row.items[itemIndex]
                                    val itemKey = "catalog_${row.key}_${item.id}"
                                    val restoreMod = if (restoreTargetKey == itemKey) {
                                        Modifier
                                            .focusRequester(restoredItemFocusRequester)
                                            .onFocusChanged { if (it.isFocused) restoredItemHasFocus = true }
                                    } else {
                                        Modifier
                                    }
                                    FocusablePosterCard(
                                        title = item.name,
                                        posterUrl = item.poster,
                                        subtitle = item.releaseInfo,
                                        rating = item.imdbRating,
                                        isWatched = watchedMovieIds.contains(item.id),
                                        cardWidth = rowPosterWidth,
                                        showTextLabels = !isTv,
                                        minimalObsidianFocus = isTv,
                                        onFocused = {
                                            if (suppressNextAutoFocusPreview) {
                                                suppressNextAutoFocusPreview = false
                                            } else if (kaiSettings.focusPreviewOnHome) {
                                                focusedPreviewItem = item
                                            }
                                        },
                                        onClick = {
                                            lastOpenedItemKey = itemKey
                                            onOpenMedia(item.id, item.type, item.name, item.poster.orEmpty(), "")
                                        },
                                        modifier = Modifier
                                            .then(
                                                if (firstSectionKey == "catalog" && rowIndex == 0 && itemIndex == 0) {
                                                    Modifier.focusRequester(entryFocusRequester)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .then(restoreMod)
                                            .testTag("catalog_card_${item.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    val heroWatchNowRestoreMod = if (restoreTargetKey == "hero_watch_now") {
        Modifier
            .focusRequester(restoredItemFocusRequester)
            .onFocusChanged { if (it.isFocused) restoredItemHasFocus = true }
    } else {
        Modifier
    }
    val heroDetailsRestoreMod = if (restoreTargetKey == "hero_details") {
        Modifier
            .focusRequester(restoredItemFocusRequester)
            .onFocusChanged { if (it.isFocused) restoredItemHasFocus = true }
    } else {
        Modifier
    }

    // On Google TV: unified deep-obsidian canvas with pinned hero stage and clean poster rows gliding beneath.
    if (isTv) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(HomeObsidianCanvas)
                .testTag("home_screen")
        ) {
            val tvHeroHeight = computeTvHeroHeightDp(maxHeight)
            val rowsViewportHeight = if (kaiSettings.showHeroBanner && activeHeroItem != null) {
                (maxHeight - tvHeroHeight).coerceAtLeast(180.dp)
            } else {
                maxHeight
            }
            val tvPosterWidth = computeAdaptiveTvHomePosterWidthDp(
                rowsHeightDp = rowsViewportHeight,
                posterSize = kaiSettings.posterSize
            )
            Column(modifier = Modifier.fillMaxSize()) {
                if (kaiSettings.showHeroBanner && activeHeroItem != null) {
                    val inMyList = watchlistIds.contains(activeHeroItem.id)
                    val isPreviewMode = kaiSettings.focusPreviewOnHome && focusedPreviewItem != null
                    HeroSpotlightBanner(
                        item = activeHeroItem,
                        inWatchlist = inMyList,
                        isWatched = kaiSettings.showWatchedBadges && watchedMovieIds.contains(activeHeroItem.id),
                        isKidsMode = activeProfile.kidsMode,
                        isFocusPreview = isPreviewMode,
                        totalSlides = heroPool.size,
                        currentSlideIndex = heroIndex,
                        tvHeroHeight = tvHeroHeight,
                        animateBackdropMotion = isAtTopOfHome,
                        onHeroFocusChanged = { isHeroFocused = it },
                        watchNowModifier = heroWatchNowRestoreMod,
                        detailsModifier = heroDetailsRestoreMod,
                        onPrevSlide = {
                            focusedPreviewItem = null
                            if (heroPool.isNotEmpty()) {
                                heroIndex = (heroIndex - 1 + heroPool.size) % heroPool.size
                            }
                        },
                        onNextSlide = {
                            focusedPreviewItem = null
                            if (heroPool.isNotEmpty()) {
                                heroIndex = (heroIndex + 1) % heroPool.size
                            }
                        },
                        onWatchNow = {
                            lastOpenedItemKey = "hero_watch_now"
                            onOpenMedia(
                                activeHeroItem.id,
                                activeHeroItem.type,
                                activeHeroItem.name,
                                activeHeroItem.poster.orEmpty(),
                                ""
                            )
                        },
                        onPlayDetails = {
                            lastOpenedItemKey = "hero_details"
                            onOpenMedia(
                                activeHeroItem.id,
                                activeHeroItem.type,
                                activeHeroItem.name,
                                activeHeroItem.poster.orEmpty(),
                                ""
                            )
                        },
                        onToggleMyList = {
                            onToggleWatchlist(
                                activeHeroItem.id,
                                activeHeroItem.type,
                                activeHeroItem.name,
                                activeHeroItem.poster.orEmpty(),
                                activeHeroItem.releaseInfo.orEmpty(),
                                inMyList
                            )
                        }
                    )
                }

                LazyColumn(
                    state = verticalListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        top = if (kaiSettings.showHeroBanner) 2.dp else 18.dp,
                        bottom = 28.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    content = buildHomeRowsContent(tvPosterWidth)
                )
            }
        }
    } else {
        // Phone / Portrait Tablet: full vertical scroll including hero banner
        LazyColumn(
            state = verticalListState,
            modifier = modifier
                .fillMaxSize()
                .testTag("home_screen"),
            contentPadding = PaddingValues(
                top = if (kaiSettings.showHeroBanner) 0.dp else 14.dp,
                bottom = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (kaiSettings.showHeroBanner && activeHeroItem != null) {
                item(key = "hero_banner") {
                    val inMyList = watchlistIds.contains(activeHeroItem.id)
                    val isPreviewMode = kaiSettings.focusPreviewOnHome && focusedPreviewItem != null
                    HeroSpotlightBanner(
                        item = activeHeroItem,
                        inWatchlist = inMyList,
                        isWatched = kaiSettings.showWatchedBadges && watchedMovieIds.contains(activeHeroItem.id),
                        isKidsMode = activeProfile.kidsMode,
                        isFocusPreview = isPreviewMode,
                        totalSlides = heroPool.size,
                        currentSlideIndex = heroIndex,
                        animateBackdropMotion = isAtTopOfHome && !isHeroFocused,
                        onHeroFocusChanged = { isHeroFocused = it },
                        watchNowModifier = heroWatchNowRestoreMod,
                        detailsModifier = heroDetailsRestoreMod,
                        onPrevSlide = {
                            focusedPreviewItem = null
                            if (heroPool.isNotEmpty()) {
                                heroIndex = (heroIndex - 1 + heroPool.size) % heroPool.size
                            }
                        },
                        onNextSlide = {
                            focusedPreviewItem = null
                            if (heroPool.isNotEmpty()) {
                                heroIndex = (heroIndex + 1) % heroPool.size
                            }
                        },
                        onWatchNow = {
                            lastOpenedItemKey = "hero_watch_now"
                            onOpenMedia(
                                activeHeroItem.id,
                                activeHeroItem.type,
                                activeHeroItem.name,
                                activeHeroItem.poster.orEmpty(),
                                ""
                            )
                        },
                        onPlayDetails = {
                            lastOpenedItemKey = "hero_details"
                            onOpenMedia(
                                activeHeroItem.id,
                                activeHeroItem.type,
                                activeHeroItem.name,
                                activeHeroItem.poster.orEmpty(),
                                ""
                            )
                        },
                        onToggleMyList = {
                            onToggleWatchlist(
                                activeHeroItem.id,
                                activeHeroItem.type,
                                activeHeroItem.name,
                                activeHeroItem.poster.orEmpty(),
                                activeHeroItem.releaseInfo.orEmpty(),
                                inMyList
                            )
                        }
                    )
                }
            }
            buildHomeRowsContent(phonePosterWidth)()
        }
    }
}

internal fun computeTvHeroHeightDp(viewportHeightDp: Dp): Dp {
    return (viewportHeightDp * 0.35f).coerceIn(160.dp, 264.dp)
}

/**
 * Scales Home row poster width proportionally to the TV viewport height beneath the Hero banner.
 * Standard targets the sleek ~84–91.dp size (the previous Compact preset), Large matches the
 * previous Standard (~99–107.dp), and Compact offers an even denser (~72–78.dp) option.
 */
internal fun computeAdaptiveTvHomePosterWidthDp(
    rowsHeightDp: Dp,
    posterSize: PosterSizeMode
): Dp {
    val basePosterHeightDp = (104f + (rowsHeightDp.value - 240f) * 0.20f).coerceIn(96f, 136f)
    val baseWidthDp = basePosterHeightDp * (2f / 3f)
    val scaleFactor = when (posterSize) {
        PosterSizeMode.COMPACT -> 0.86f
        PosterSizeMode.STANDARD -> 1.0f
        PosterSizeMode.LARGE -> 1.18f
    }
    return (baseWidthDp * scaleFactor).coerceIn(64f, 112f).dp
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroSpotlightBanner(
    item: StremioMetaPreview,
    inWatchlist: Boolean,
    isWatched: Boolean,
    isKidsMode: Boolean,
    isFocusPreview: Boolean,
    totalSlides: Int,
    currentSlideIndex: Int,
    tvHeroHeight: Dp = 340.dp,
    animateBackdropMotion: Boolean = true,
    onHeroFocusChanged: (Boolean) -> Unit = {},
    watchNowModifier: Modifier = Modifier,
    detailsModifier: Modifier = Modifier,
    onPrevSlide: () -> Unit,
    onNextSlide: () -> Unit,
    onWatchNow: () -> Unit = {},
    onPlayDetails: () -> Unit,
    onToggleMyList: () -> Unit
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    val horizontalPad = if (isTv) 24.dp else 20.dp
    val bannerHeight = if (isTv) tvHeroHeight else 318.dp
    val heroCanvasColor = if (isTv) HomeObsidianCanvas else colors.background

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(bannerHeight)
            .background(heroCanvasColor)
            .testTag("hero_spotlight_banner")
    ) {
        val heroImageModel = item.background?.takeIf { it.isNotBlank() } ?: item.poster
        // Ultra-lightweight GPU-only Ken Burns zoom + pan (read inside graphicsLayer draw phase -> zero recompositions)
        val kenBurnsProgress = remember(heroImageModel) { Animatable(0f) }
        LaunchedEffect(heroImageModel, animateBackdropMotion) {
            if (animateBackdropMotion && !heroImageModel.isNullOrBlank()) {
                kenBurnsProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 8_000, easing = LinearEasing)
                )
            }
        }
        if (isTv) {
            // Anchor widescreen backdrop top-right at 64% width and dissolve smoothly into #080C12.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(0.64f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .testTag("hero_backdrop_image")
            ) {
                Crossfade(
                    targetState = heroImageModel,
                    animationSpec = tween(durationMillis = 520),
                    label = "kaiHeroBackdrop"
                ) { heroImage ->
                    if (!heroImage.isNullOrBlank()) {
                        AsyncImage(
                            model = heroImage,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = kenBurnsProgress.value
                                    val s = 1.0f + (0.11f * p)
                                    scaleX = s
                                    scaleY = s
                                    translationX = -24f * p
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.surfaceVariant)
                        )
                    }
                }
                // Subtle cinematic ambient top-right cyan rim glow
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            if (size.width > 0f && size.height > 0f) {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            ProfilePickerCyanGlow.copy(alpha = 0.08f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width, 0f),
                                        radius = (size.maxDimension * 0.85f).coerceAtLeast(1f)
                                    )
                                )
                            }
                        }
                )
                // Horizontal left-to-right dissolve (#080C12 100% -> transparent)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to HomeObsidianCanvas,
                                    0.28f to HomeObsidianCanvas.copy(alpha = 0.78f),
                                    0.62f to Color.Transparent,
                                    1f to Color.Transparent
                                )
                            )
                        )
                )
                // Vertical bottom-to-top dissolve (#080C12 100% -> transparent)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.46f to Color.Transparent,
                                    0.80f to HomeObsidianCanvas.copy(alpha = 0.74f),
                                    1f to HomeObsidianCanvas
                                )
                            )
                        )
                )
            }

            val compactTvHero = bannerHeight < 215.dp
            val titleSizeSp = if (compactTvHero) 26.sp else 31.sp
            val topPad = if (compactTvHero) 8.dp else 14.dp
            val bottomPad = if (compactTvHero) 10.dp else 14.dp
            val metaGap = if (compactTvHero) 4.dp else 6.dp
            val ctaGap = if (compactTvHero) 8.dp else 12.dp
            val synopsisMaxLines = if (bannerHeight < 175.dp) 1 else 2

            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .widthIn(max = (maxWidth * 0.62f).coerceIn(360.dp, 540.dp))
                    .padding(
                        start = horizontalPad,
                        end = horizontalPad,
                        top = topPad,
                        bottom = bottomPad
                    )
            ) {
                AnimatedContent(
                    targetState = item,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(260)) +
                            slideInVertically(animationSpec = tween(260)) { it / 6 })
                            .togetherWith(fadeOut(animationSpec = tween(180)))
                    },
                    label = "tvHeroContentGlide"
                ) { displayItem ->
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("hero_inline_metadata_row")
                        ) {
                            Surface(
                                color = ProfilePickerCyanGlow.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, ProfilePickerCyanGlow.copy(alpha = 0.34f)),
                                modifier = Modifier.testTag("hero_featured_pill")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isFocusPreview) R.string.home_preview_badge else R.string.home_featured_badge
                                    ),
                                    fontSize = if (compactTvHero) 10.sp else 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp,
                                    color = HomeFeaturedPillText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            if (isKidsMode) {
                                Surface(
                                    color = BroadcastAmber.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(0.75.dp, ProfilePickerKidsAmberText.copy(alpha = 0.32f)),
                                    modifier = Modifier.testTag("home_kids_mode_badge")
                                ) {
                                    Text(
                                        text = "KIDS",
                                        fontSize = if (compactTvHero) 10.sp else 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        color = ProfilePickerKidsAmberText,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            val inlineMetadata = remember(displayItem.releaseInfo, displayItem.imdbRating, displayItem.genres) {
                                buildHeroMetadataAnnotatedString(
                                    releaseInfo = displayItem.releaseInfo,
                                    imdbRating = displayItem.imdbRating,
                                    genres = displayItem.genres
                                )
                            }
                            if (inlineMetadata.isNotEmpty()) {
                                Text(
                                    text = inlineMetadata,
                                    fontSize = if (compactTvHero) 12.5.sp else 13.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(metaGap))

                        Text(
                            text = displayItem.name,
                            fontSize = titleSizeSp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-0.5).sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (!displayItem.description.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(if (compactTvHero) 3.dp else 5.dp))
                            Text(
                                text = displayItem.description,
                                fontSize = if (compactTvHero) 12.5.sp else 13.sp,
                                lineHeight = if (compactTvHero) 16.sp else 18.sp,
                                color = MutedSlate,
                                maxLines = synopsisMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 460.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ctaGap))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.onFocusChanged { onHeroFocusChanged(it.hasFocus) }
                ) {
                    HeroWatchNowButton(
                        text = stringResource(R.string.home_watch_now),
                        onClick = onWatchNow,
                        modifier = watchNowModifier.testTag("hero_watch_now_button")
                    )
                    HeroDetailsButton(
                        text = stringResource(R.string.home_details),
                        onClick = onPlayDetails,
                        modifier = detailsModifier.testTag("hero_details_button")
                    )
                    if (totalSlides > 1) {
                        TvFocusCircleButton(
                            icon = Icons.Default.ChevronLeft,
                            contentDescription = "Previous spotlight",
                            size = 34.dp,
                            iconSize = 18.dp,
                            defaultContainerColor = Color.White.copy(alpha = 0.10f),
                            onClick = onPrevSlide,
                            modifier = Modifier.testTag("hero_prev_slide_button")
                        )
                        TvFocusCircleButton(
                            icon = Icons.Default.ChevronRight,
                            contentDescription = "Next spotlight",
                            size = 34.dp,
                            iconSize = 18.dp,
                            defaultContainerColor = Color.White.copy(alpha = 0.10f),
                            onClick = onNextSlide,
                            modifier = Modifier.testTag("hero_next_slide_button")
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("hero_backdrop_image")
            ) {
                Crossfade(
                    targetState = heroImageModel,
                    animationSpec = tween(durationMillis = 420),
                    label = "kaiHeroBackdrop"
                ) { heroImage ->
                    if (!heroImage.isNullOrBlank()) {
                        AsyncImage(
                            model = heroImage,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.surfaceVariant)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    colors.background.copy(alpha = 0.16f),
                                    colors.background.copy(alpha = 0.50f),
                                    colors.background
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    colors.background.copy(alpha = 0.8f),
                                    colors.background.copy(alpha = 0.3f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            Column(
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxHeight()
                    .widthIn(max = 540.dp)
                    .padding(
                        start = horizontalPad,
                        end = horizontalPad,
                        top = 18.dp,
                        bottom = 22.dp
                    )
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isKidsMode) {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(5.dp),
                            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.65f)),
                            modifier = Modifier.testTag("home_kids_mode_badge")
                        ) {
                            Text(
                                text = stringResource(R.string.kids_mode_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = EmeraldSuccess,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Surface(
                        color = colors.primary.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(5.dp),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (isFocusPreview) "PREVIEW • ${item.type.uppercase()}" else "FEATURED ${item.type.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (!item.releaseInfo.isNullOrBlank()) {
                        Surface(
                            color = colors.background.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = item.releaseInfo,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (!item.imdbRating.isNullOrBlank()) {
                        Surface(
                            color = colors.background.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(5.dp),
                            border = BorderStroke(0.5.dp, BroadcastAmber.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "IMDb ★ ${item.imdbRating}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = BroadcastAmber,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (isWatched) {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Watched",
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.watched_badge).uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldSuccess
                                )
                            }
                        }
                    }
                    item.genres.take(2).forEach { genre ->
                        Surface(
                            color = Color.White.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = genre,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!item.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvActionPill(
                        text = "View & Stream",
                        icon = Icons.Default.PlayArrow,
                        primary = true,
                        onClick = onPlayDetails,
                        modifier = Modifier.testTag("hero_details_button")
                    )
                    TvActionPill(
                        text = stringResource(if (inWatchlist) R.string.in_library else R.string.add_to_library),
                        icon = if (inWatchlist) Icons.Default.Check else null,
                        primary = false,
                        onClick = onToggleMyList,
                        modifier = Modifier.testTag("hero_mylist_button")
                    )
                    if (totalSlides > 1 && !isFocusPreview) {
                        TvFocusCircleButton(
                            icon = Icons.Default.ChevronLeft,
                            contentDescription = "Previous spotlight",
                            size = 36.dp,
                            iconSize = 18.dp,
                            defaultContainerColor = colors.surfaceVariant.copy(alpha = 0.72f),
                            onClick = onPrevSlide
                        )
                        TvFocusCircleButton(
                            icon = Icons.Default.ChevronRight,
                            contentDescription = "Next spotlight",
                            size = 36.dp,
                            iconSize = 18.dp,
                            defaultContainerColor = colors.surfaceVariant.copy(alpha = 0.72f),
                            onClick = onNextSlide
                        )
                    }
                }
            }
        }

        if (totalSlides > 1 && !isFocusPreview) {
            Surface(
                color = Color.Black.copy(alpha = 0.36f),
                shape = CircleShape,
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = horizontalPad, vertical = if (isTv) 12.dp else 22.dp)
                    .testTag("hero_pagination_dots")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(totalSlides) { idx ->
                        val active = idx == currentSlideIndex
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 6.dp,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            label = "heroDotWidth"
                        )
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (active) CinemaCyan else Color.White.copy(alpha = 0.30f)
                                )
                        )
                    }
                }
            }
        }
    }
}

private fun buildHeroMetadataAnnotatedString(
    releaseInfo: String?,
    imdbRating: String?,
    genres: List<String>
) = buildAnnotatedString {
    var hasSegment = false
    val cleanRelease = releaseInfo?.trim().orEmpty()
    if (cleanRelease.isNotEmpty()) {
        withStyle(SpanStyle(color = HomeMetadataText)) {
            append(cleanRelease)
        }
        hasSegment = true
    }
    val cleanRating = imdbRating?.trim().orEmpty()
    if (cleanRating.isNotEmpty()) {
        if (hasSegment) {
            withStyle(SpanStyle(color = MutedSlate)) {
                append("  •  ")
            }
        }
        withStyle(SpanStyle(color = ProfilePickerKidsAmberText, fontWeight = FontWeight.SemiBold)) {
            append("★ $cleanRating")
        }
        hasSegment = true
    }
    val cleanGenres = genres.map { it.trim() }.filter { it.isNotEmpty() }.take(2)
    if (cleanGenres.isNotEmpty()) {
        if (hasSegment) {
            withStyle(SpanStyle(color = MutedSlate)) {
                append("  •  ")
            }
        }
        withStyle(SpanStyle(color = HomeMetadataText)) {
            append(cleanGenres.joinToString(" · "))
        }
    }
}

@Composable
private fun HeroWatchNowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.97f
            focused -> 1.06f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "heroWatchNowScale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "heroWatchNowGlow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .scale(scale)
            .drawBehind {
                if (glowAlpha > 0.01f && size.maxDimension > 0f) {
                    val spread = 10.dp.toPx()
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ProfilePickerCyanGlow.copy(alpha = 0.45f * glowAlpha),
                                ProfilePickerCyanGlow.copy(alpha = 0.16f * glowAlpha),
                                Color.Transparent
                            ),
                            center = center,
                            radius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                        ),
                        topLeft = Offset(-spread, -spread),
                        size = androidx.compose.ui.geometry.Size(
                            width = size.width + spread * 2f,
                            height = size.height + spread * 2f
                        ),
                        cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx())
                    )
                }
            }
            .clip(CircleShape)
            .background(Color.White)
            .then(
                if (focused) {
                    Modifier.border(2.dp, ProfilePickerFocusRing, CircleShape)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = HomeObsidianCanvas,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HomeObsidianCanvas,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HeroDetailsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.97f
            focused -> 1.06f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "heroDetailsScale"
    )
    val fillColor by animateColorAsState(
        targetValue = Color.White.copy(alpha = if (focused) 0.16f else 0.07f),
        animationSpec = tween(durationMillis = 180),
        label = "heroDetailsFill"
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) ProfilePickerFocusRing else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(durationMillis = 180),
        label = "heroDetailsBorder"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "heroDetailsGlow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .scale(scale)
            .drawBehind {
                if (glowAlpha > 0.01f && size.maxDimension > 0f) {
                    val spread = 10.dp.toPx()
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ProfilePickerCyanGlow.copy(alpha = 0.36f * glowAlpha),
                                ProfilePickerCyanGlow.copy(alpha = 0.12f * glowAlpha),
                                Color.Transparent
                            ),
                            center = center,
                            radius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                        ),
                        topLeft = Offset(-spread, -spread),
                        size = androidx.compose.ui.geometry.Size(
                            width = size.width + spread * 2f,
                            height = size.height + spread * 2f
                        ),
                        cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx())
                    )
                }
            }
            .clip(CircleShape)
            .background(fillColor)
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = borderColor,
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (focused) Color.White else HomeFrostedButtonText,
            maxLines = 1
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String? = null,
    horizontalPadding: Dp = 20.dp
) {
    val isTv = LocalIsTv.current
    Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
        Text(
            text = title,
            style = if (isTv) {
                MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                MaterialTheme.typography.titleLarge
            },
            color = if (isTv) Color.White else MaterialTheme.colorScheme.onBackground
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
