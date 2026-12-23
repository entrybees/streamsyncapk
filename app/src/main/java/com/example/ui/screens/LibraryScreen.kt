package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.VideoLibrary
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.NewEpisodeAlert
import com.example.data.model.UserProfile
import com.example.data.model.WatchlistEntry
import com.example.data.settings.LocalKaiSettings
import com.example.ui.components.FocusablePosterCard
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvFilterChip
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("TV Shows"),
    NEW_EPISODES("New Episodes")
}

@Composable
fun LibraryScreen(
    activeProfile: UserProfile,
    watchlistState: UiState<List<WatchlistEntry>>,
    watchedMovieIds: Set<String> = emptySet(),
    newEpisodeAlerts: List<NewEpisodeAlert> = emptyList(),
    onOpenMedia: (mediaId: String, mediaType: String, title: String, posterUrl: String) -> Unit,
    onOpenNewEpisode: ((NewEpisodeAlert) -> Unit)? = null,
    focusEntryNonce: Long = 0L,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val kaiSettings = LocalKaiSettings.current
    val colors = MaterialTheme.colorScheme
    val horizontalPad = if (isTv) 24.dp else 20.dp
    var selectedFilter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }

    val allItems = (watchlistState as? UiState.Success)?.data.orEmpty()
    val newEpisodeByMediaId = remember(newEpisodeAlerts) {
        newEpisodeAlerts.associateBy { it.mediaId }
    }
    val seriesWithNewEpisodes = remember(allItems, newEpisodeByMediaId) {
        allItems.filter {
            it.mediaType.equals("series", ignoreCase = true) && newEpisodeByMediaId.containsKey(it.mediaId)
        }
    }
    val filteredItems = remember(allItems, selectedFilter, seriesWithNewEpisodes) {
        when (selectedFilter) {
            LibraryFilter.ALL -> allItems
            LibraryFilter.MOVIES -> allItems.filter { it.mediaType.equals("movie", ignoreCase = true) }
            LibraryFilter.SERIES -> allItems.filter { it.mediaType.equals("series", ignoreCase = true) }
            LibraryFilter.NEW_EPISODES -> seriesWithNewEpisodes
        }
    }

    val firstCardFocusRequester = remember { FocusRequester() }
    val firstFilterFocusRequester = remember { FocusRequester() }
    val restoredCardFocusRequester = remember { FocusRequester() }
    var lastHandledFocusNonce by rememberSaveable { mutableLongStateOf(0L) }
    var lastOpenedItemKey by rememberSaveable { mutableStateOf<String?>(null) }
    var shouldRestoreFocusOnEntry by remember { mutableStateOf(lastOpenedItemKey != null) }

    LaunchedEffect(focusEntryNonce, filteredItems.isEmpty()) {
        if (focusEntryNonce > 0L && focusEntryNonce != lastHandledFocusNonce) {
            lastHandledFocusNonce = focusEntryNonce
            lastOpenedItemKey = null
            shouldRestoreFocusOnEntry = false
            withFrameNanos { }
            if (filteredItems.isNotEmpty()) {
                runCatching { firstCardFocusRequester.requestFocus() }
            } else {
                runCatching { firstFilterFocusRequester.requestFocus() }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = if (isTv) 16.dp else 12.dp)
            .testTag("library_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.my_list),
                    style = if (isTv) {
                        MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                    },
                    color = colors.onBackground
                )
                Text(
                    text = "${allItems.size} saved for ${activeProfile.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isTv) 10.dp else 12.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            lazyRowItemsIndexed(LibraryFilter.entries) { idx, filter ->
                val count = when (filter) {
                    LibraryFilter.ALL -> allItems.size
                    LibraryFilter.MOVIES -> allItems.count { it.mediaType.equals("movie", ignoreCase = true) }
                    LibraryFilter.SERIES -> allItems.count { it.mediaType.equals("series", ignoreCase = true) }
                    LibraryFilter.NEW_EPISODES -> seriesWithNewEpisodes.size
                }
                TvFilterChip(
                    label = "${filter.label} ($count)",
                    selected = selectedFilter == filter,
                    leadingIcon = if (filter == LibraryFilter.NEW_EPISODES) Icons.Default.NotificationsActive else null,
                    onClick = {
                        selectedFilter = filter
                        lastOpenedItemKey = null
                        shouldRestoreFocusOnEntry = false
                    },
                    modifier = Modifier
                        .then(if (idx == 0) Modifier.focusRequester(firstFilterFocusRequester) else Modifier)
                        .testTag("library_filter_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isTv) 10.dp else 14.dp))

        when (watchlistState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = horizontalPad),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = watchlistState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.error
                    )
                }
            }
            is UiState.Success -> {
                if (filteredItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = horizontalPad),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VideoLibrary,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = when {
                                        selectedFilter == LibraryFilter.NEW_EPISODES -> "No new episodes right now"
                                        allItems.isEmpty() -> "Your Library is empty"
                                        else -> "No ${selectedFilter.label.lowercase()} in your Library"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (selectedFilter == LibraryFilter.NEW_EPISODES) {
                                        "When a TV series in your Library releases a new episode, it will appear here automatically."
                                    } else {
                                        "Open any movie or show and select + Library to save it here for ${activeProfile.name}."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    val libraryGridState = rememberLazyGridState()
                    val restoreTargetKey = if (shouldRestoreFocusOnEntry) lastOpenedItemKey else null
                    var restoredCardHasFocus by remember(restoreTargetKey) { mutableStateOf(false) }

                    LaunchedEffect(shouldRestoreFocusOnEntry, restoreTargetKey, filteredItems.size) {
                        if (!shouldRestoreFocusOnEntry) return@LaunchedEffect
                        val target = restoreTargetKey ?: return@LaunchedEffect
                        val gridIndex = filteredItems.indexOfFirst { it.id == target }
                        if (gridIndex >= 0) {
                            val isVisible = libraryGridState.layoutInfo.visibleItemsInfo.any { it.index == gridIndex }
                            if (!isVisible) {
                                libraryGridState.scrollToItem(gridIndex)
                            }
                            repeat(6) { attempt ->
                                withFrameNanos { }
                                if (!restoredCardHasFocus) {
                                    runCatching { restoredCardFocusRequester.requestFocus() }
                                }
                                if (restoredCardHasFocus) return@repeat
                                if (attempt >= 2) delay(40)
                            }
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
                        val tvSpec = if (isTv) {
                            computeAdaptiveTvGridSpec(
                                gridWidthDp = maxWidth,
                                gridHeightDp = maxHeight,
                                horizontalSpacingDp = 12.dp,
                                verticalSpacingDp = 12.dp,
                                horizontalPaddingDp = horizontalPad * 2,
                                posterSize = kaiSettings.posterSize
                            )
                        } else {
                            null
                        }
                        val activeCardWidth = tvSpec?.cardWidth ?: kaiSettings.posterSize.phoneWidthDp.dp
                        LazyVerticalGrid(
                            state = libraryGridState,
                            columns = if (tvSpec != null) {
                                GridCells.Fixed(tvSpec.columns)
                            } else {
                                GridCells.Adaptive(minSize = activeCardWidth)
                            },
                            contentPadding = PaddingValues(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = 4.dp,
                                bottom = 28.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 14.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 18.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("library_grid")
                        ) {
                            itemsIndexed(filteredItems, key = { _, item -> item.id }) { index, saved ->
                                val alert = newEpisodeByMediaId[saved.mediaId]
                                val cardSubtitle = if (alert != null) {
                                    val seasonNum = alert.nextEpisode.season
                                    val epNum = alert.nextEpisode.episode
                                    val epLabel = if (seasonNum != null && epNum != null) {
                                        "S$seasonNum E$epNum"
                                    } else {
                                        "New Episode"
                                    }
                                    if (alert.newEpisodeCount > 1) {
                                        "NEW • $epLabel (+${alert.newEpisodeCount - 1})"
                                    } else {
                                        "NEW • $epLabel"
                                    }
                                } else {
                                    saved.releaseYear.ifBlank { saved.mediaType.uppercase() }
                                }
                                val restoreMod = if (restoreTargetKey == saved.id) {
                                    Modifier
                                        .focusRequester(restoredCardFocusRequester)
                                        .onFocusChanged { if (it.isFocused) restoredCardHasFocus = true }
                                } else {
                                    Modifier
                                }
                                FocusablePosterCard(
                                    title = saved.title,
                                    posterUrl = saved.posterUrl,
                                    subtitle = cardSubtitle,
                                    isWatched = watchedMovieIds.contains(saved.mediaId),
                                    cardWidth = activeCardWidth,
                                    onClick = {
                                        lastOpenedItemKey = saved.id
                                        if (alert != null && onOpenNewEpisode != null) {
                                            onOpenNewEpisode(alert)
                                        } else {
                                            onOpenMedia(saved.mediaId, saved.mediaType, saved.title, saved.posterUrl)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (index == 0) Modifier.focusRequester(firstCardFocusRequester) else Modifier)
                                        .then(restoreMod)
                                        .testTag("library_card_${saved.mediaId}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
