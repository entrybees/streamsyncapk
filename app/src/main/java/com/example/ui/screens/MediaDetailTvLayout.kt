package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ResolvedStream
import com.example.data.model.StremioVideoEpisode
import com.example.data.model.WatchHistoryEntry
import com.example.data.remote.EpisodeTracker
import com.example.data.settings.LocalKaiSettings
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFilterChip
import com.example.ui.components.noIndicationClickable
import com.example.ui.playback.StreamDecision
import com.example.ui.playback.StreamEvaluationResult
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.viewmodel.MediaDetailUiModel

/**
 * Stremio-Kai inspired split-view Media Detail layout for Google TV & wide landscape screens:
 * - Full-bleed atmospheric backdrop melting into Pure OLED Black / Kai Glass
 * - Left pane (45%): Title Logo/Name, ratings, genres, Cast/Director, synopsis, actions, Seasons & Episodes
 * - Right pane (55%): Dedicated scrollable Available Streams column with quality/HDR badges & whole-card D-pad focus
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MediaDetailTvSplitLayout(
    model: MediaDetailUiModel,
    seasons: List<Int>,
    selectedSeason: Int,
    onSelectSeason: (Int) -> Unit,
    visibleEpisodes: List<StremioVideoEpisode>,
    selectedEpisode: StremioVideoEpisode?,
    inWatchlist: Boolean,
    historyEntry: WatchHistoryEntry?,
    playButtonLabel: String = "Play",
    autoPlayEnabled: Boolean = false,
    showManualStreams: Boolean = !autoPlayEnabled,
    onToggleManualStreams: () -> Unit = {},
    isPendingAutoPlay: Boolean = false,
    streamEvaluation: StreamEvaluationResult? = null,
    displayStreams: List<ResolvedStream> = model.streams,
    autoPlayBannerMessage: String? = null,
    onPrimaryPlay: () -> Unit = {},
    onToggleWatchlist: () -> Unit,
    onToggleWatched: (StremioVideoEpisode?, Boolean) -> Unit,
    onSelectEpisode: (String) -> Unit,
    onPlayBuiltInStream: (ResolvedStream) -> Unit,
    onOpenExternalStream: (String) -> Unit,
    onGoToAddons: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val kaiSettings = LocalKaiSettings.current
    val meta = model.meta
    val primaryPlayFocusRequester = remember { FocusRequester() }
    val firstStreamFocusRequester = remember { FocusRequester() }
    val leftPaneListState = rememberLazyListState()
    val streamsListState = rememberLazyListState()

    BackHandler(enabled = autoPlayEnabled && showManualStreams) {
        onToggleManualStreams()
    }

    LaunchedEffect(meta.id) {
        leftPaneListState.scrollToItem(0, 0)
    }

    LaunchedEffect(meta.id, selectedEpisode?.id) {
        streamsListState.scrollToItem(0, 0)
    }

    val isCurrentTargetWatched = if (meta.type == "series" && selectedEpisode != null) {
        historyEntry?.isEpisodeWatched(selectedEpisode.id) == true
    } else {
        historyEntry?.isMovieWatched == true
    }

    val orderedStreams = remember(displayStreams, streamEvaluation, kaiSettings.preferHighestQualityBadge) {
        if (streamEvaluation != null) {
            displayStreams
        } else if (!kaiSettings.preferHighestQualityBadge) {
            displayStreams
        } else {
            displayStreams.sortedByDescending { streamQualityRank(it) }
        }
    }

    // Move D-pad focus smoothly onto Play (centered AutoPlay view) or onto the first stream when manual streams are open
    LaunchedEffect(meta.id, model.isLoadingStreams, orderedStreams.isNotEmpty(), autoPlayEnabled, showManualStreams) {
        if (showManualStreams && !model.isLoadingStreams && orderedStreams.isNotEmpty()) {
            if (autoPlayEnabled || meta.type == "movie") {
                try {
                    firstStreamFocusRequester.requestFocus()
                } catch (_: Exception) {
                }
            }
        } else if (autoPlayEnabled && !showManualStreams) {
            try {
                primaryPlayFocusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    val isCenteredShowcase = autoPlayEnabled && !showManualStreams

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("media_detail_screen")
    ) {
        // Full-bleed atmospheric backdrop — kept vivid and unobstructed at the top in centered AutoPlay mode
        val backdrop = meta.background?.takeIf { it.isNotBlank() } ?: meta.poster
        if (!backdrop.isNullOrBlank()) {
            AsyncImage(
                model = backdrop,
                contentDescription = meta.name,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            )
        }

        if (isCenteredShowcase) {
            // Bright cinematic hero scrim: keeps upper 40% vivid and clear, then smoothly darkens
            // below so centered metadata, buttons, and horizontal episode blocks stay razor sharp.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.08f),
                            0.24f to Color.Black.copy(alpha = 0.14f),
                            0.46f to colors.background.copy(alpha = 0.58f),
                            0.70f to colors.background.copy(alpha = 0.88f),
                            1.0f to colors.background.copy(alpha = 0.97f)
                        )
                    )
            )
            // Subtle side edge feathering for widescreen polish without darkening the center hero
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to colors.background.copy(alpha = 0.42f),
                            0.18f to Color.Transparent,
                            0.82f to Color.Transparent,
                            1.0f to colors.background.copy(alpha = 0.32f)
                        )
                    )
            )
        } else {
            // Split-pane vignette: slightly softer so hero artwork still breathes behind the split cards
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                colors.background.copy(alpha = 0.86f),
                                colors.background.copy(alpha = 0.62f),
                                colors.background.copy(alpha = 0.78f)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                colors.background.copy(alpha = 0.18f),
                                colors.background.copy(alpha = 0.56f),
                                colors.background.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
        }

        if (isCenteredShowcase) {
            val hasSeriesEpisodes = (meta.type.equals("series", ignoreCase = true) || visibleEpisodes.isNotEmpty()) &&
                (seasons.isNotEmpty() || visibleEpisodes.isNotEmpty())
            val titleShadow = Shadow(
                color = Color.Black.copy(alpha = 0.85f),
                offset = Offset(0f, 2f),
                blurRadius = 10f
            )

            // CENTERED AUTOPLAY SHOWCASE:
            // Uses a non-scrolling framed Column anchored toward the bottom so:
            // 1) The bright hero backdrop shines unobstructed across the top of the TV.
            // 2) Focusing Play or any Episode block NEVER scrolls the title/logo off the top edge.
            // 3) Episodes scroll horizontally left-to-right as Stremio-style thumbnail blocks.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 36.dp,
                        end = 36.dp,
                        top = 18.dp,
                        bottom = if (hasSeriesEpisodes) 18.dp else 36.dp
                    )
                    .testTag("tv_centered_detail_layout")
            ) {
                // Open top Hero Artwork breathing room
                Spacer(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = if (hasSeriesEpisodes) 64.dp else 136.dp)
                )

                // Centered Title Logo, Metadata, Genres, Synopsis & Credits
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (hasSeriesEpisodes) 6.dp else 10.dp),
                    modifier = Modifier
                        .widthIn(max = 780.dp)
                        .fillMaxWidth()
                        .testTag("tv_centered_title_block")
                ) {
                    if (meta.type == "movie" && historyEntry?.isMovieWatched == true && kaiSettings.showWatchedBadges) {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("detail_movie_watched_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Watched",
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.watched_badge).uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldSuccess
                                )
                            }
                        }
                    }

                    if (!meta.logo.isNullOrBlank()) {
                        AsyncImage(
                            model = meta.logo,
                            contentDescription = meta.name,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.Center,
                            modifier = Modifier
                                .height(if (hasSeriesEpisodes) 52.dp else 72.dp)
                                .widthIn(max = 360.dp)
                        )
                    } else {
                        Text(
                            text = meta.name,
                            style = (if (hasSeriesEpisodes) {
                                MaterialTheme.typography.headlineLarge
                            } else {
                                MaterialTheme.typography.displaySmall
                            }).copy(
                                fontWeight = FontWeight.Bold,
                                shadow = titleShadow
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Compact centered metadata + genres strip
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val metaLine = listOfNotNull(
                            meta.releaseInfo?.takeIf { it.isNotBlank() },
                            meta.runtime?.takeIf { it.isNotBlank() },
                            meta.imdbRating?.takeIf { it.isNotBlank() }?.let { "IMDb ★ $it" }
                        ).joinToString("  •  ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    shadow = titleShadow
                                ),
                                color = BroadcastAmber,
                                maxLines = 1
                            )
                        }
                        meta.genres.take(3).forEach { genre ->
                            Surface(
                                color = colors.surfaceVariant.copy(alpha = 0.82f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.94f),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (!meta.description.isNullOrBlank()) {
                        Text(
                            text = meta.description,
                            style = MaterialTheme.typography.bodyMedium.copy(shadow = titleShadow),
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                            maxLines = if (hasSeriesEpisodes) 2 else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                        )
                    }

                    if (meta.cast.isNotEmpty() || meta.director.isNotEmpty()) {
                        val creditLine = buildString {
                            if (meta.director.isNotEmpty()) {
                                append("Directed by ${meta.director.take(2).joinToString(", ")}")
                            }
                            if (meta.cast.isNotEmpty()) {
                                if (isNotEmpty()) append("  •  ")
                                append("Starring: ${meta.cast.take(4).joinToString(", ")}")
                            }
                        }
                        Text(
                            text = creditLine,
                            style = MaterialTheme.typography.bodySmall.copy(shadow = titleShadow),
                            color = Color.White.copy(alpha = 0.82f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (hasSeriesEpisodes) 10.dp else 16.dp))

                // Centered Action Row: Play / Resume, + Library, Mark Watched, Available Streams
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                ) {
                    TvActionPill(
                        text = if (isPendingAutoPlay) "Starting..." else playButtonLabel,
                        icon = Icons.Default.PlayArrow,
                        primary = true,
                        onClick = onPrimaryPlay,
                        modifier = Modifier
                            .focusRequester(primaryPlayFocusRequester)
                            .testTag("detail_play_button")
                    )
                    TvActionPill(
                        text = stringResource(
                            if (inWatchlist) R.string.in_library else R.string.add_to_library
                        ),
                        icon = if (inWatchlist) Icons.Default.Check else null,
                        onClick = onToggleWatchlist,
                        modifier = Modifier.testTag("detail_watchlist_button")
                    )
                    if (meta.type != "series" || selectedEpisode != null) {
                        val label = when {
                            meta.type == "series" && selectedEpisode != null ->
                                if (isCurrentTargetWatched) {
                                    "S${selectedEpisode.season ?: 1} E${selectedEpisode.episode ?: 1} Watched"
                                } else {
                                    "Mark E${selectedEpisode.episode ?: 1} Watched"
                                }
                            isCurrentTargetWatched -> stringResource(R.string.watched_badge)
                            else -> stringResource(R.string.mark_watched)
                        }
                        TvActionPill(
                            text = label,
                            icon = if (isCurrentTargetWatched) Icons.Default.CheckCircle else Icons.Outlined.CheckCircle,
                            accentColor = if (isCurrentTargetWatched) EmeraldSuccess else colors.primary,
                            onClick = { onToggleWatched(selectedEpisode, !isCurrentTargetWatched) },
                            modifier = Modifier.testTag("detail_toggle_watched_button")
                        )
                    }
                    TvActionPill(
                        text = "Available Streams",
                        icon = Icons.AutoMirrored.Filled.List,
                        onClick = onToggleManualStreams,
                        modifier = Modifier.testTag("detail_available_streams_button")
                    )
                }

                if (!autoPlayBannerMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = BroadcastAmber.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, BroadcastAmber.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .testTag("autoplay_explanation_banner")
                    ) {
                        Text(
                            text = autoPlayBannerMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = BroadcastAmber,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // Stremio-style horizontal Left-to-Right Episodes Strip at bottom of TV screen
                if (hasSeriesEpisodes) {
                    val seasonWatchedCount = visibleEpisodes.count { ep ->
                        historyEntry?.isEpisodeWatched(ep.id) == true
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Episodes",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    shadow = titleShadow
                                ),
                                color = Color.White
                            )
                            if (seasons.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(seasons, key = { "tv_season_$it" }) { s ->
                                        TvFilterChip(
                                            label = "Season $s",
                                            selected = selectedSeason == s,
                                            onClick = { onSelectSeason(s) },
                                            modifier = Modifier.testTag("tv_season_chip_$s")
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            if (seasonWatchedCount > 0 && kaiSettings.showWatchedBadges) {
                                Surface(
                                    color = EmeraldSuccess.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "$seasonWatchedCount / ${visibleEpisodes.size} watched",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldSuccess
                                        )
                                    }
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tv_horizontal_episodes_row")
                        ) {
                            itemsIndexed(visibleEpisodes, key = { idx, ep -> "tv_ep_block_${ep.id}_$idx" }) { _, ep ->
                                val epWatched = historyEntry?.isEpisodeWatched(ep.id) == true
                                TvEpisodeBlockCard(
                                    episode = ep,
                                    fallbackArtworkUrl = meta.background,
                                    secondaryFallbackUrl = meta.poster,
                                    selected = ep.id == model.selectedEpisodeId,
                                    watched = epWatched && kaiSettings.showWatchedBadges,
                                    onClick = { onSelectEpisode(ep.id) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            // LEFT PANE: Logo/Title, Poster, Rich Kai Metadata, Cast/Director, Synopsis, Actions, Seasons & Episodes
            LazyColumn(
                state = leftPaneListState,
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                item(key = "tv_detail_header") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (!meta.poster.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .width(104.dp)
                                    .aspectRatio(2f / 3f)
                            ) {
                                AsyncImage(
                                    model = meta.poster,
                                    contentDescription = meta.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                if (meta.type == "movie" && historyEntry?.isMovieWatched == true && kaiSettings.showWatchedBadges) {
                                    Surface(
                                        color = EmeraldSuccess,
                                        shape = CircleShape,
                                        border = BorderStroke(1.5.dp, colors.background),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .size(26.dp)
                                            .testTag("detail_movie_watched_badge")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Watched",
                                                tint = colors.background,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (meta.type == "movie" && historyEntry?.isMovieWatched == true && kaiSettings.showWatchedBadges) {
                                Surface(
                                    color = EmeraldSuccess.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Watched",
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.watched_badge).uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = EmeraldSuccess
                                        )
                                    }
                                }
                            }

                            // Official Title Logo artwork (Stremio-Kai signature touch) with clean title fallback
                            if (!meta.logo.isNullOrBlank()) {
                                AsyncImage(
                                    model = meta.logo,
                                    contentDescription = meta.name,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .height(54.dp)
                                        .widthIn(max = 260.dp)
                                )
                            } else {
                                Text(
                                    text = meta.name,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val metaLine = listOfNotNull(
                                meta.releaseInfo?.takeIf { it.isNotBlank() },
                                meta.runtime?.takeIf { it.isNotBlank() },
                                meta.imdbRating?.takeIf { it.isNotBlank() }?.let { "IMDb ★ $it" }
                            ).joinToString("  •  ")
                            if (metaLine.isNotBlank()) {
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = BroadcastAmber
                                )
                            }
                            if (meta.genres.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    meta.genres.take(4).forEach { genre ->
                                        Surface(
                                            color = colors.surfaceVariant.copy(alpha = 0.88f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f))
                                        ) {
                                            Text(
                                                text = genre,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.9f),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!meta.description.isNullOrBlank()) {
                    item(key = "tv_detail_synopsis") {
                        Text(
                            text = meta.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Rich Kai Cast & Director Credits Strip
                if (meta.director.isNotEmpty() || meta.cast.isNotEmpty()) {
                    item(key = "tv_detail_credits") {
                        Surface(
                            color = colors.surface.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (meta.director.isNotEmpty()) {
                                    Text(
                                        text = "Directed by ${meta.director.take(2).joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (meta.cast.isNotEmpty()) {
                                    Text(
                                        text = "Starring: ${meta.cast.take(5).joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "tv_detail_actions") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        TvActionPill(
                            text = if (isPendingAutoPlay) "Starting..." else playButtonLabel,
                            icon = Icons.Default.PlayArrow,
                            primary = true,
                            onClick = onPrimaryPlay,
                            modifier = Modifier
                                .focusRequester(primaryPlayFocusRequester)
                                .testTag("detail_play_button")
                        )
                        TvActionPill(
                            text = stringResource(
                                if (inWatchlist) R.string.in_library else R.string.add_to_library
                            ),
                            icon = if (inWatchlist) Icons.Default.Check else null,
                            onClick = onToggleWatchlist,
                            modifier = Modifier.testTag("detail_watchlist_button")
                        )
                        if (meta.type != "series" || selectedEpisode != null) {
                            val label = when {
                                meta.type == "series" && selectedEpisode != null ->
                                    if (isCurrentTargetWatched) {
                                        "S${selectedEpisode.season ?: 1} E${selectedEpisode.episode ?: 1} Watched"
                                    } else {
                                        "Mark E${selectedEpisode.episode ?: 1} Watched"
                                    }
                                isCurrentTargetWatched -> stringResource(R.string.watched_badge)
                                else -> stringResource(R.string.mark_watched)
                            }
                            TvActionPill(
                                text = label,
                                icon = if (isCurrentTargetWatched) Icons.Default.CheckCircle else Icons.Outlined.CheckCircle,
                                accentColor = if (isCurrentTargetWatched) EmeraldSuccess else colors.primary,
                                onClick = { onToggleWatched(selectedEpisode, !isCurrentTargetWatched) },
                                modifier = Modifier.testTag("detail_toggle_watched_button")
                            )
                        }
                        if (autoPlayEnabled) {
                            TvActionPill(
                                text = "Hide Streams",
                                icon = Icons.AutoMirrored.Filled.List,
                                onClick = onToggleManualStreams,
                                modifier = Modifier.testTag("detail_available_streams_button")
                            )
                        }
                    }
                }

                if ((meta.type.equals("series", ignoreCase = true) || visibleEpisodes.isNotEmpty()) && (seasons.isNotEmpty() || visibleEpisodes.isNotEmpty())) {
                    item(key = "tv_seasons_header") {
                        val seasonWatchedCount = visibleEpisodes.count { ep ->
                            historyEntry?.isEpisodeWatched(ep.id) == true
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Episodes",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                if (seasonWatchedCount > 0 && kaiSettings.showWatchedBadges) {
                                    Surface(
                                        color = EmeraldSuccess.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = EmeraldSuccess,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "$seasonWatchedCount / ${visibleEpisodes.size} watched",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldSuccess
                                            )
                                        }
                                    }
                                }
                            }

                            if (seasons.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    items(seasons, key = { "tv_season_$it" }) { s ->
                                        TvFilterChip(
                                            label = "Season $s",
                                            selected = selectedSeason == s,
                                            onClick = { onSelectSeason(s) },
                                            modifier = Modifier.testTag("tv_season_chip_$s")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(visibleEpisodes, key = { idx, ep -> "tv_ep_${ep.id}_$idx" }) { _, ep ->
                        val epWatched = historyEntry?.isEpisodeWatched(ep.id) == true
                        TvEpisodeRowCard(
                            episode = ep,
                            selected = ep.id == model.selectedEpisodeId,
                            watched = epWatched && kaiSettings.showWatchedBadges,
                            onClick = { onSelectEpisode(ep.id) }
                        )
                    }
                }
            }

            // RIGHT PANE: Stremio-Kai Frosted Glass Dedicated Scrollable Streams Panel
            Surface(
                color = colors.surface.copy(alpha = 0.86f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight()
                    .testTag("tv_streams_pane")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    val selectedEpWatched = selectedEpisode != null &&
                        historyEntry?.isEpisodeWatched(selectedEpisode.id) == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Available Streams",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selectedEpWatched && kaiSettings.showWatchedBadges) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Episode watched",
                                        tint = EmeraldSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (selectedEpisode != null) {
                                        val prefix = if (selectedEpWatched) "Watched • " else ""
                                        "${prefix}S${selectedEpisode.season ?: 1} E${selectedEpisode.episode ?: 1} • ${selectedEpisode.title.orEmpty()}"
                                    } else {
                                        "Select a stream and press OK to start watching"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selectedEpWatched) EmeraldSuccess else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!model.isLoadingStreams && orderedStreams.isNotEmpty()) {
                            Surface(
                                color = colors.primary.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "${orderedStreams.size} sources",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (!autoPlayBannerMessage.isNullOrBlank()) {
                        Surface(
                            color = BroadcastAmber.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, BroadcastAmber.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("autoplay_explanation_banner")
                        ) {
                            Text(
                                text = autoPlayBannerMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = BroadcastAmber,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }

                    when {
                        model.isLoadingStreams -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(color = colors.primary)
                                    Text(
                                        text = "Querying your Stremio stream add-ons...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        orderedStreams.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Extension,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Text(
                                        text = "No streams found for this title",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Install a Stremio stream add-on in Add-ons & IPTV to load playable streams.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant
                                    )
                                    TvActionPill(
                                        text = "Manage Stremio Add-ons",
                                        primary = true,
                                        onClick = onGoToAddons,
                                        modifier = Modifier.testTag("detail_install_addon_button")
                                    )
                                }
                            }
                        }
                        else -> {
                            LazyColumn(
                                state = streamsListState,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(orderedStreams) { index, stream ->
                                    val decision = streamEvaluation?.decisionFor(stream)
                                    val isAutoPick = autoPlayEnabled &&
                                        streamEvaluation?.bestCandidate?.stream === stream
                                    StreamSourceCard(
                                        stream = stream,
                                        decision = decision,
                                        isAutoPlayPick = isAutoPick,
                                        onPlayBuiltIn = { onPlayBuiltInStream(stream) },
                                        onOpenExternal = onOpenExternalStream,
                                        modifier = if (index == 0) {
                                            Modifier.focusRequester(firstStreamFocusRequester)
                                        } else {
                                            Modifier
                                        }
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
}

/**
 * Stremio-style horizontal 16:9 episode block card for the bottom TV episodes strip.
 * Keeps the upper hero artwork unobstructed while displaying each episode's thumbnail,
 * episode number pill, watched indicator, title, and air date / synopsis preview.
 */
@Composable
private fun TvEpisodeBlockCard(
    episode: StremioVideoEpisode,
    fallbackArtworkUrl: String?,
    secondaryFallbackUrl: String? = null,
    selected: Boolean,
    watched: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "tvEpBlockScale"
    )
    val borderColor = when {
        isFocused -> Color.White
        selected -> colors.primary
        watched -> EmeraldSuccess.copy(alpha = 0.7f)
        else -> Color.White.copy(alpha = 0.18f)
    }
    val artworkCandidates = remember(episode.thumbnail, fallbackArtworkUrl, secondaryFallbackUrl) {
        com.example.ui.components.buildArtworkFallbackChain(
            episode.thumbnail,
            fallbackArtworkUrl,
            secondaryFallbackUrl
        )
    }
    var artworkIndex by remember(artworkCandidates) { mutableIntStateOf(0) }
    val artworkUrl = artworkCandidates.getOrNull(artworkIndex)
    val airDate = remember(episode.released) { EpisodeTracker.formatShortDate(episode.released) }
    val subtitleLine = listOfNotNull(
        airDate.takeIf { it.isNotBlank() },
        episode.overview?.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant.copy(alpha = 0.92f),
        border = BorderStroke(if (isFocused) 2.5.dp else if (selected) 1.75.dp else 1.dp, borderColor),
        shadowElevation = if (isFocused) 14.dp else 4.dp,
        modifier = Modifier
            .width(236.dp)
            .height(124.dp)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .noIndicationClickable(onClick = onClick)
            .testTag("episode_card_${episode.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = episode.title ?: "Episode ${episode.episode ?: 1}",
                    contentScale = ContentScale.Crop,
                    onError = {
                        if (artworkIndex < artworkCandidates.size) {
                            artworkIndex += 1
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    colors.surfaceVariant,
                                    colors.background
                                )
                            )
                        )
                )
            }

            // Bottom-weighted scrim keeps thumbnail vivid at the top and text crisp at the bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.10f),
                            0.42f to Color.Black.copy(alpha = 0.34f),
                            0.74f to Color.Black.copy(alpha = 0.80f),
                            1.0f to Color.Black.copy(alpha = 0.94f)
                        )
                    )
            )

            // Top overlay: Episode badge on left + Watched indicator on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = when {
                        isFocused -> colors.primary
                        selected -> colors.primary.copy(alpha = 0.88f)
                        else -> Color.Black.copy(alpha = 0.68f)
                    },
                    shape = RoundedCornerShape(7.dp),
                    border = if (!isFocused && !selected) {
                        BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f))
                    } else {
                        null
                    }
                ) {
                    Text(
                        text = "E${episode.episode ?: 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isFocused || selected) colors.background else Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                if (watched) {
                    Surface(
                        color = EmeraldSuccess,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.55f)),
                        modifier = Modifier.size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Episode watched",
                                tint = colors.background,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Bottom overlay: Episode title + short air date / synopsis
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = episode.title?.takeIf { it.isNotBlank() } ?: "Episode ${episode.episode ?: 1}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitleLine.isNotBlank()) {
                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TvEpisodeRowCard(
    episode: StremioVideoEpisode,
    selected: Boolean,
    watched: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "tvEpScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> colors.primary.copy(alpha = 0.24f)
            selected -> colors.primary.copy(alpha = 0.14f)
            watched -> EmeraldSuccess.copy(alpha = 0.08f)
            else -> colors.surfaceVariant.copy(alpha = 0.8f)
        },
        label = "tvEpBg"
    )
    val borderColor = when {
        isFocused -> Color.White
        selected -> colors.primary
        watched -> EmeraldSuccess.copy(alpha = 0.55f)
        else -> Color.White.copy(alpha = 0.14f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (isFocused) 2.5.dp else if (selected) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isFocused) 10.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .noIndicationClickable(onClick = onClick)
            .testTag("episode_card_${episode.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = when {
                    isFocused -> colors.primary
                    selected -> colors.primary.copy(alpha = 0.25f)
                    watched -> EmeraldSuccess.copy(alpha = 0.2f)
                    else -> colors.background.copy(alpha = 0.7f)
                },
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "E${episode.episode ?: 1}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        isFocused -> colors.background
                        selected -> colors.primary
                        watched -> EmeraldSuccess
                        else -> Color.White
                    },
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title?.takeIf { it.isNotBlank() } ?: "Episode ${episode.episode ?: 1}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val airDate = remember(episode.released) { EpisodeTracker.formatShortDate(episode.released) }
                val subtitleLine = listOfNotNull(
                    airDate.takeIf { it.isNotBlank() },
                    episode.overview?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (subtitleLine.isNotBlank()) {
                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFocused) Color.White.copy(alpha = 0.88f) else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (watched) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Episode watched",
                    tint = EmeraldSuccess,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Unified, whole-card D-pad focusable Stream Source Card with Stremio-Kai quality/HDR/audio badges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StreamSourceCard(
    stream: ResolvedStream,
    onPlayBuiltIn: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    decision: StreamDecision? = null,
    isAutoPlayPick: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val externalTarget = stream.magnetUri ?: stream.externalUrl ?: stream.playableUrl
    val canActivate = stream.canPlayBuiltIn || !externalTarget.isNullOrBlank()

    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.025f else 1f,
        animationSpec = spring(stiffness = 520f),
        label = "streamCardScale"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isFocused) {
            colors.primary.copy(alpha = 0.22f)
        } else {
            colors.surfaceVariant.copy(alpha = 0.92f)
        },
        label = "streamCardBg"
    )
    val combinedText = "${stream.displayName} ${stream.detailText}"
    val qualityBadge = remember(combinedText) { extractStreamQualityBadge(combinedText) }
    val techTags = remember(combinedText) { extractStreamTechTags(combinedText) }

    val activateStream: () -> Unit = {
        if (stream.canPlayBuiltIn && stream.playableUrl != null) {
            onPlayBuiltIn(stream.playableUrl)
        } else if (!externalTarget.isNullOrBlank()) {
            onOpenExternal(externalTarget)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (isFocused) 3.dp else 1.dp,
            color = if (isFocused) colors.primary else Color.White.copy(alpha = 0.14f)
        ),
        shadowElevation = if (isFocused) 12.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable(enabled = canActivate)
            .noIndicationClickable(enabled = canActivate, onClick = activateStream)
            .testTag(if (stream.canPlayBuiltIn) "play_stream_button" else "external_player_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = if (isFocused) colors.primary else colors.background.copy(alpha = 0.82f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (isFocused) Color.White else colors.primary.copy(alpha = 0.4f)
                ),
                modifier = Modifier.size(width = 60.dp, height = 54.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (stream.canPlayBuiltIn) {
                            Icons.Default.PlayArrow
                        } else {
                            Icons.AutoMirrored.Filled.OpenInNew
                        },
                        contentDescription = null,
                        tint = if (isFocused) colors.background else colors.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    if (qualityBadge != null) {
                        Text(
                            text = qualityBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (isFocused) colors.background else BroadcastAmber,
                            maxLines = 1
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stream.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = if (isFocused) Color.White else colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFocused) {
                        Surface(
                            color = colors.primary,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (stream.canPlayBuiltIn) "PLAY" else "EXTERNAL",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.background,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (techTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        techTags.forEach { tag ->
                            Surface(
                                color = if (tag == "HDR" || tag == "DV") {
                                    BroadcastAmber.copy(alpha = 0.2f)
                                } else {
                                    Color.White.copy(alpha = 0.1f)
                                },
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (tag == "HDR" || tag == "DV") BroadcastAmber else Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = stream.detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFocused) Color.White else colors.onSurface.copy(alpha = 0.88f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (isAutoPlayPick && decision != null) {
                    Surface(
                        color = EmeraldSuccess.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "AutoPlay Pick • ${decision.reasonSummary.removePrefix("Selected: ")}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = EmeraldSuccess,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                } else if (decision != null && !decision.eligible) {
                    Surface(
                        color = BroadcastAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = decision.reasonSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = BroadcastAmber.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun streamQualityRank(stream: ResolvedStream): Int {
    val upper = "${stream.displayName} ${stream.detailText}".uppercase()
    var score = if (stream.canPlayBuiltIn) 100 else 0
    score += when {
        upper.contains("4K") || upper.contains("2160P") || upper.contains("UHD") -> 40
        upper.contains("1080P") || upper.contains("FHD") -> 30
        upper.contains("720P") -> 20
        upper.contains("480P") || upper.contains("SD") -> 10
        else -> 15
    }
    if (upper.contains("DV") || upper.contains("DOLBY VISION")) score += 6
    if (upper.contains("HDR")) score += 4
    if (upper.contains("ATMOS")) score += 3
    return score
}

private fun extractStreamQualityBadge(text: String): String? {
    val upper = text.uppercase()
    return when {
        upper.contains("4K") || upper.contains("2160P") || upper.contains("UHD") -> "4K"
        upper.contains("1080P") || upper.contains("FHD") -> "1080p"
        upper.contains("720P") -> "720p"
        upper.contains("480P") || upper.contains("SD") -> "SD"
        else -> null
    }
}

private fun extractStreamTechTags(text: String): List<String> {
    val upper = text.uppercase()
    val tags = mutableListOf<String>()
    if (upper.contains("DOLBY VISION") || Regex("\\bDV\\b").containsMatchIn(upper)) tags += "DV"
    if (upper.contains("HDR10+") || upper.contains("HDR10") || Regex("\\bHDR\\b").containsMatchIn(upper)) tags += "HDR"
    if (upper.contains("ATMOS")) tags += "ATMOS"
    else if (upper.contains("5.1")) tags += "5.1"
    else if (upper.contains("7.1")) tags += "7.1"
    if (upper.contains("HEVC") || upper.contains("X265") || upper.contains("H265")) tags += "HEVC"
    return tags.take(4)
}
