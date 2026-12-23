package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AutoPlayPlaybackCandidate
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.PlaybackRequest
import com.example.data.model.ResolvedStream
import com.example.data.model.StremioVideoEpisode
import com.example.data.model.WatchHistoryEntry
import com.example.data.remote.EpisodeTracker
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.focusable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import com.example.ui.components.LocalIsTv
import com.example.ui.components.noIndicationClickable
import com.example.ui.playback.SmartStreamEvaluator
import com.example.ui.playback.StreamDecision
import com.example.ui.playback.StreamEvaluationResult
import com.example.ui.playback.StreamMetadataParser
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.viewmodel.MediaDetailUiModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaDetailScreen(
    detailState: UiState<MediaDetailUiModel>,
    inWatchlist: Boolean,
    historyEntry: WatchHistoryEntry?,
    onBack: () -> Unit,
    onToggleWatchlist: (mediaId: String, mediaType: String, title: String, posterUrl: String, year: String) -> Unit,
    onToggleWatched: (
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
    ) -> Unit,
    onSelectEpisode: (videoId: String) -> Unit,
    onPlayStream: (PlaybackRequest) -> Unit,
    onGoToAddons: () -> Unit,
    deviceProfile: DevicePlaybackProfile? = null,
    linkSpeedHintMbps: Double = 0.0,
    autoPlayFallbackNotice: String? = null,
    onDismissAutoPlayNotice: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useTvSplitLayout = isTv || maxWidth >= 840.dp
        when (detailState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinemaCyan)
                }
            }
            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(detailState.message, color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onBack) { Text("Go Back") }
                }
            }
            is UiState.Success -> {
                val model = detailState.data
                val meta = model.meta
                val filteredVideos = remember(meta.videos) {
                    EpisodeTracker.filterPlayableEpisodes(meta.videos)
                }
                val seasons = remember(filteredVideos) {
                    filteredVideos.mapNotNull { it.season }.filter { it > 0 }.distinct().sorted()
                }
                var selectedSeason by remember(meta.id, seasons) {
                    val activeEp = filteredVideos.firstOrNull { it.id == model.selectedEpisodeId }
                    mutableIntStateOf(activeEp?.season?.takeIf { it > 0 } ?: seasons.firstOrNull() ?: 1)
                }
                val visibleEpisodes = remember(filteredVideos, selectedSeason) {
                    if (seasons.isEmpty()) filteredVideos
                    else filteredVideos.filter { (it.season ?: 1) == selectedSeason }
                }
                val selectedEpisode = filteredVideos.firstOrNull { it.id == model.selectedEpisodeId }
                val isEpisodeContext = meta.type.equals("series", ignoreCase = true) || filteredVideos.isNotEmpty()
                val parsedRuntimeMinutes = remember(meta.runtime) {
                    StreamMetadataParser.parseRuntimeMinutes(meta.runtime)
                }
                val effectiveConfig = deviceProfile?.config
                val autoPlayEnabled = effectiveConfig?.autoPlayEnabled == true

                val streamEvaluation: StreamEvaluationResult? = remember(
                    model.streams,
                    deviceProfile,
                    isEpisodeContext,
                    parsedRuntimeMinutes,
                    linkSpeedHintMbps
                ) {
                    if (deviceProfile == null || model.streams.isEmpty()) {
                        null
                    } else {
                        runCatching {
                            SmartStreamEvaluator.evaluate(
                                streams = model.streams,
                                config = deviceProfile.config,
                                hardware = deviceProfile.hardwareSummary,
                                isEpisode = isEpisodeContext,
                                durationMinutes = parsedRuntimeMinutes,
                                measuredSpeedMbps = deviceProfile.measuredSpeedMbps,
                                linkSpeedHintMbps = linkSpeedHintMbps
                            )
                        }.onFailure { err ->
                            Log.w("MediaDetailScreen", "SmartStreamEvaluator failed", err)
                        }.getOrNull()
                    }
                }

                val displayStreams = remember(model.streams, streamEvaluation) {
                    if (streamEvaluation == null) {
                        model.streams
                    } else {
                        val eligibleStreams = streamEvaluation.rankedEligible.map { it.stream }
                        val ineligibleStreams = streamEvaluation.allDecisions
                            .filterNot { it.eligible }
                            .map { it.stream }
                        eligibleStreams + ineligibleStreams
                    }
                }

                var pendingAutoPlayTargetId by remember(meta.id) { mutableStateOf<String?>(null) }
                var inlineAutoPlayMessage by remember(meta.id, model.selectedEpisodeId) {
                    mutableStateOf<String?>(null)
                }
                var showManualStreams by remember(meta.id, autoPlayEnabled) {
                    mutableStateOf(!autoPlayEnabled || !autoPlayFallbackNotice.isNullOrBlank())
                }
                LaunchedEffect(autoPlayFallbackNotice) {
                    if (!autoPlayFallbackNotice.isNullOrBlank()) {
                        showManualStreams = true
                    }
                }

                val hasResumableProgress = remember(historyEntry, meta.type, model.selectedEpisodeId) {
                    val matchesEp = historyEntry != null &&
                        (meta.type != "series" || historyEntry.episodeId == model.selectedEpisodeId)
                    matchesEp &&
                        (historyEntry?.positionMs ?: 0L) > 5_000L &&
                        (historyEntry?.progressFraction ?: 0f) < 0.92f
                }

                val playButtonLabel = remember(hasResumableProgress, selectedEpisode, meta.type, autoPlayEnabled) {
                    val base = if (hasResumableProgress) "Resume" else "Play"
                    val epSuffix = if (meta.type == "series" && selectedEpisode != null) {
                        " S${selectedEpisode.season ?: 1} E${selectedEpisode.episode ?: 1}"
                    } else {
                        ""
                    }
                    "$base$epSuffix"
                }

                val launchBuiltInStream: (
                    stream: ResolvedStream,
                    candidates: List<AutoPlayPlaybackCandidate>,
                    selectionSummary: String
                ) -> Unit = { stream, candidates, selectionSummary ->
                    val url = stream.playableUrl
                    if (!url.isNullOrBlank()) {
                        val matchesHistoryEpisode = historyEntry != null &&
                            (meta.type != "series" || historyEntry.episodeId == model.selectedEpisodeId)
                        val effectiveResumeMs = if (matchesHistoryEpisode &&
                            (historyEntry?.progressFraction ?: 0f) < 0.92f
                        ) {
                            historyEntry?.positionMs ?: 0L
                        } else {
                            0L
                        }
                        onDismissAutoPlayNotice()
                        onPlayStream(
                            PlaybackRequest(
                                mediaId = meta.id,
                                mediaType = meta.type,
                                title = meta.name,
                                subtitle = selectedEpisode?.title.orEmpty(),
                                posterUrl = meta.poster.orEmpty(),
                                backdropUrl = meta.background.orEmpty(),
                                streamUrl = url,
                                isLive = false,
                                episodeId = model.selectedEpisodeId,
                                seasonNumber = selectedEpisode?.season ?: 0,
                                episodeNumber = selectedEpisode?.episode ?: 0,
                                resumePositionMs = effectiveResumeMs,
                                subtitleTracks = model.subtitles,
                                seriesEpisodes = filteredVideos,
                                preferredAddonName = stream.addonName,
                                fallbackCandidates = candidates,
                                selectionExplanation = selectionSummary,
                                autoFallbackEnabled = effectiveConfig?.autoFallbackEnabled ?: true,
                                durationHintMinutes = parsedRuntimeMinutes,
                                requestHeaders = stream.requestHeaders
                            )
                        )
                    }
                }

                val triggerSmartPlay: () -> Unit = {
                    inlineAutoPlayMessage = null
                    if (model.isLoadingStreams) {
                        pendingAutoPlayTargetId = model.selectedEpisodeId
                    } else if (autoPlayEnabled && streamEvaluation != null) {
                        val best = streamEvaluation.bestCandidate
                        if (best != null) {
                            launchBuiltInStream(
                                best.stream,
                                streamEvaluation.toFallbackCandidates(),
                                best.reasonSummary
                            )
                        } else {
                            inlineAutoPlayMessage = streamEvaluation.noEligibleReasonSummary
                                .ifBlank { "No eligible streams matched this device's AutoPlay settings. Pick one manually below." }
                            showManualStreams = true
                        }
                    } else {
                        val firstPlayable = displayStreams.firstOrNull { it.canPlayBuiltIn }
                        if (firstPlayable != null) {
                            launchBuiltInStream(firstPlayable, emptyList(), "")
                        } else {
                            inlineAutoPlayMessage = "No directly playable streams available. Select a stream manually below or check your add-ons."
                            showManualStreams = true
                        }
                    }
                }

                val handleEpisodeClick: (String) -> Unit = { videoId ->
                    inlineAutoPlayMessage = null
                    if (autoPlayEnabled) {
                        if (videoId == model.selectedEpisodeId && !model.isLoadingStreams) {
                            triggerSmartPlay()
                        } else {
                            pendingAutoPlayTargetId = videoId
                            if (videoId != model.selectedEpisodeId) {
                                onSelectEpisode(videoId)
                            }
                        }
                    } else {
                        onSelectEpisode(videoId)
                    }
                }

                // Auto-launch the instant streams finish loading when Play or an Episode triggered Smart AutoPlay
                LaunchedEffect(
                    pendingAutoPlayTargetId,
                    model.selectedEpisodeId,
                    model.isLoadingStreams,
                    model.streams,
                    streamEvaluation
                ) {
                    val target = pendingAutoPlayTargetId
                    if (target != null && target == model.selectedEpisodeId && !model.isLoadingStreams) {
                        pendingAutoPlayTargetId = null
                        if (autoPlayEnabled && streamEvaluation != null) {
                            val best = streamEvaluation.bestCandidate
                            if (best != null) {
                                launchBuiltInStream(
                                    best.stream,
                                    streamEvaluation.toFallbackCandidates(),
                                    best.reasonSummary
                                )
                            } else {
                                inlineAutoPlayMessage = streamEvaluation.noEligibleReasonSummary
                                    .ifBlank { "No eligible streams matched this device's AutoPlay settings. Pick one manually below." }
                                showManualStreams = true
                            }
                        } else {
                            val firstPlayable = displayStreams.firstOrNull { it.canPlayBuiltIn }
                            if (firstPlayable != null) {
                                launchBuiltInStream(firstPlayable, emptyList(), "")
                            } else if (model.streams.isEmpty()) {
                                inlineAutoPlayMessage = "No streams returned by your add-ons for this episode."
                                showManualStreams = true
                            }
                        }
                    }
                }

                val activeExplanationBanner = autoPlayFallbackNotice?.takeIf { it.isNotBlank() }
                    ?: inlineAutoPlayMessage
                    ?: if (autoPlayEnabled && !model.isLoadingStreams && model.streams.isNotEmpty() &&
                        streamEvaluation != null && streamEvaluation.bestCandidate == null
                    ) {
                        streamEvaluation.noEligibleReasonSummary
                    } else {
                        null
                    }

                val openExternalUri: (String) -> Unit = { uri ->
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(
                            context,
                            "No external app installed on this device to open this stream link.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                if (useTvSplitLayout) {
                    MediaDetailTvSplitLayout(
                        model = model,
                        seasons = seasons,
                        selectedSeason = selectedSeason,
                        onSelectSeason = { selectedSeason = it },
                        visibleEpisodes = visibleEpisodes,
                        selectedEpisode = selectedEpisode,
                        inWatchlist = inWatchlist,
                        historyEntry = historyEntry,
                        playButtonLabel = playButtonLabel,
                        autoPlayEnabled = autoPlayEnabled,
                        showManualStreams = showManualStreams,
                        onToggleManualStreams = { showManualStreams = !showManualStreams },
                        isPendingAutoPlay = pendingAutoPlayTargetId != null,
                        streamEvaluation = streamEvaluation,
                        displayStreams = displayStreams,
                        autoPlayBannerMessage = activeExplanationBanner,
                        onPrimaryPlay = triggerSmartPlay,
                        onToggleWatchlist = {
                            onToggleWatchlist(
                                meta.id,
                                meta.type,
                                meta.name,
                                meta.poster.orEmpty(),
                                meta.releaseInfo.orEmpty()
                            )
                        },
                        onToggleWatched = { ep, markWatched ->
                            onToggleWatched(
                                meta.id,
                                meta.type,
                                meta.name,
                                meta.poster.orEmpty(),
                                meta.background.orEmpty(),
                                ep?.id.orEmpty(),
                                ep?.title.orEmpty(),
                                ep?.season ?: 0,
                                ep?.episode ?: 0,
                                markWatched
                            )
                        },
                        onSelectEpisode = handleEpisodeClick,
                        onPlayBuiltInStream = { stream ->
                            val decision = streamEvaluation?.decisionFor(stream)
                            launchBuiltInStream(stream, emptyList(), decision?.reasonSummary.orEmpty())
                        },
                        onOpenExternalStream = openExternalUri,
                        onGoToAddons = onGoToAddons
                    )
                } else {
                BackHandler(enabled = autoPlayEnabled && showManualStreams) {
                    showManualStreams = false
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("media_detail_screen"),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    item(key = "detail_hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                        ) {
                            val backdrop = meta.background?.takeIf { it.isNotBlank() } ?: meta.poster
                            if (!backdrop.isNullOrBlank()) {
                                AsyncImage(
                                    model = backdrop,
                                    contentDescription = meta.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(SlateSurfaceVariant)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                ObsidianBackground.copy(alpha = 0.35f),
                                                ObsidianBackground
                                            )
                                        )
                                    )
                            )

                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                                    .size(48.dp)
                                    .testTag("detail_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                if (!meta.poster.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .width(96.dp)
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
                                        if (meta.type == "movie" && historyEntry?.isMovieWatched == true) {
                                            Surface(
                                                color = EmeraldSuccess,
                                                shape = CircleShape,
                                                border = BorderStroke(1.5.dp, ObsidianBackground),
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
                                                        tint = ObsidianBackground,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    if (meta.type == "movie" && historyEntry?.isMovieWatched == true) {
                                        Surface(
                                            color = EmeraldSuccess.copy(alpha = 0.2f),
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
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EmeraldSuccess
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    Text(
                                        text = meta.name,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val metaLine = listOfNotNull(
                                        meta.releaseInfo?.takeIf { it.isNotBlank() },
                                        meta.runtime?.takeIf { it.isNotBlank() },
                                        meta.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" }
                                    ).joinToString("  •  ")
                                    if (metaLine.isNotBlank()) {
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BroadcastAmber
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "detail_info") {
                        val isCurrentTargetWatched = if (meta.type == "series" && selectedEpisode != null) {
                            historyEntry?.isEpisodeWatched(selectedEpisode.id) == true
                        } else {
                            historyEntry?.isMovieWatched == true
                        }
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = triggerSmartPlay,
                                    modifier = Modifier.testTag("detail_play_button")
                                ) {
                                    if (pendingAutoPlayTargetId != null) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Starting...")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(playButtonLabel)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        onToggleWatchlist(
                                            meta.id,
                                            meta.type,
                                            meta.name,
                                            meta.poster.orEmpty(),
                                            meta.releaseInfo.orEmpty()
                                        )
                                    },
                                    modifier = Modifier.testTag("detail_watchlist_button")
                                ) {
                                    if (inWatchlist) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        stringResource(
                                            if (inWatchlist) R.string.in_library else R.string.add_to_library
                                        )
                                    )
                                }

                                if (meta.type != "series" || selectedEpisode != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onToggleWatched(
                                                meta.id,
                                                meta.type,
                                                meta.name,
                                                meta.poster.orEmpty(),
                                                meta.background.orEmpty(),
                                                selectedEpisode?.id.orEmpty(),
                                                selectedEpisode?.title.orEmpty(),
                                                selectedEpisode?.season ?: 0,
                                                selectedEpisode?.episode ?: 0,
                                                !isCurrentTargetWatched
                                            )
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrentTargetWatched) EmeraldSuccess else MaterialTheme.colorScheme.outline
                                        ),
                                        modifier = Modifier.testTag("detail_toggle_watched_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isCurrentTargetWatched) Icons.Default.CheckCircle else Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = if (isCurrentTargetWatched) EmeraldSuccess else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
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
                                        Text(
                                            text = label,
                                            color = if (isCurrentTargetWatched) EmeraldSuccess else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                if (autoPlayEnabled) {
                                    OutlinedButton(
                                        onClick = { showManualStreams = !showManualStreams },
                                        modifier = Modifier.testTag("detail_available_streams_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.List,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (showManualStreams) "Hide Streams" else "Available Streams")
                                    }
                                }
                            }

                            if (meta.genres.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    meta.genres.take(5).forEach { genre ->
                                        Surface(
                                            color = SlateSurfaceVariant,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = genre,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (!meta.description.isNullOrBlank()) {
                                Text(
                                    text = meta.description,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if ((meta.type.equals("series", ignoreCase = true) || filteredVideos.isNotEmpty()) && filteredVideos.isNotEmpty()) {
                        item(key = "episodes_section") {
                            val seasonWatchedCount = visibleEpisodes.count { ep ->
                                historyEntry?.isEpisodeWatched(ep.id) == true
                            }
                            Column(
                                modifier = Modifier.padding(top = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Episodes",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    if (seasonWatchedCount > 0) {
                                        Surface(
                                            color = EmeraldSuccess.copy(alpha = 0.16f),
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
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(seasons, key = { "season_$it" }) { s ->
                                            FilterChip(
                                                selected = selectedSeason == s,
                                                onClick = { selectedSeason = s },
                                                label = { Text("Season $s") },
                                                modifier = Modifier.testTag("season_chip_$s")
                                            )
                                        }
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(visibleEpisodes, key = { idx, ep -> "${ep.id}_$idx" }) { _, ep ->
                                        val epWatched = historyEntry?.isEpisodeWatched(ep.id) == true
                                        EpisodeCard(
                                            episode = ep,
                                            selected = ep.id == model.selectedEpisodeId,
                                            watched = epWatched,
                                            onClick = { handleEpisodeClick(ep.id) },
                                            onToggleWatched = {
                                                onToggleWatched(
                                                    meta.id,
                                                    meta.type,
                                                    meta.name,
                                                    meta.poster.orEmpty(),
                                                    meta.background.orEmpty(),
                                                    ep.id,
                                                    ep.title.orEmpty(),
                                                    ep.season ?: selectedSeason,
                                                    ep.episode ?: 0,
                                                    !epWatched
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!activeExplanationBanner.isNullOrBlank()) {
                        item(key = "autoplay_explanation_banner") {
                            Surface(
                                color = BroadcastAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, BroadcastAmber.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                    .testTag("autoplay_explanation_banner")
                            ) {
                                Text(
                                    text = activeExplanationBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BroadcastAmber,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    if (showManualStreams) {
                        item(key = "streams_header") {
                            val selectedEpWatched = selectedEpisode != null &&
                                historyEntry?.isEpisodeWatched(selectedEpisode.id) == true
                            Column(
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp)
                            ) {
                                Text(
                                    text = "Available Streams",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (selectedEpWatched) {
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
                                            "Resolved from your active Stremio add-ons"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selectedEpWatched) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (model.isLoadingStreams) {
                            item(key = "streams_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = CinemaCyan,
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    Text("Querying installed stream add-ons...")
                                }
                            }
                        } else if (displayStreams.isEmpty()) {
                            item(key = "streams_empty") {
                                Surface(
                                    color = SlateSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                ) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Extension,
                                                contentDescription = null,
                                                tint = CinemaCyan
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "No streams found for this title",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Install a Stremio stream add-on (for example, your configured Torrentio or HTTP add-on manifest URL) in Add-ons & IPTV.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Button(
                                            onClick = onGoToAddons,
                                            modifier = Modifier.testTag("detail_install_addon_button")
                                        ) {
                                            Text("Manage Stremio Add-ons")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(displayStreams) { stream ->
                                val decision = streamEvaluation?.decisionFor(stream)
                                val isAutoPick = autoPlayEnabled &&
                                    streamEvaluation?.bestCandidate?.stream === stream
                                StreamSourceCard(
                                    stream = stream,
                                    decision = decision,
                                    isAutoPlayPick = isAutoPick,
                                    onPlayBuiltIn = {
                                        launchBuiltInStream(stream, emptyList(), decision?.reasonSummary.orEmpty())
                                    },
                                    onOpenExternal = openExternalUri,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp)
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

@Composable
private fun EpisodeCard(
    episode: StremioVideoEpisode,
    selected: Boolean,
    watched: Boolean,
    onClick: () -> Unit,
    onToggleWatched: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "mobileEpScale"
    )
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isFocused -> CinemaCyan.copy(alpha = 0.24f)
                selected -> CinemaCyan.copy(alpha = 0.16f)
                watched -> EmeraldSuccess.copy(alpha = 0.08f)
                else -> SlateSurfaceVariant
            }
        ),
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else if (selected) 2.dp else 1.dp,
            color = when {
                isFocused -> Color.White
                selected -> CinemaCyan
                watched -> EmeraldSuccess.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .width(228.dp)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .noIndicationClickable(onClick = onClick)
            .testTag("episode_card_${episode.id}")
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 6.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Episode ${episode.episode ?: 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            selected || isFocused -> CinemaCyan
                            watched -> EmeraldSuccess
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    val airDate = remember(episode.released) { EpisodeTracker.formatShortDate(episode.released) }
                    if (airDate.isNotBlank()) {
                        Text(
                            text = "• $airDate",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (EpisodeTracker.isEpisodeReleased(episode.released)) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                BroadcastAmber
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onToggleWatched,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("episode_watched_toggle_${episode.id}")
                ) {
                    Icon(
                        imageVector = if (watched) Icons.Default.CheckCircle else Icons.Outlined.CheckCircle,
                        contentDescription = if (watched) "Episode watched — tap to unmark" else "Mark episode watched",
                        tint = if (watched) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = episode.title ?: "Episode ${episode.episode ?: 1}",
                style = MaterialTheme.typography.titleSmall,
                color = if (watched && !selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 6.dp)
            )
            if (!episode.overview.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = episode.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
        }
    }
}
