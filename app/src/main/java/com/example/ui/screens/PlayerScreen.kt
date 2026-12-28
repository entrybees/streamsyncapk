package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import android.os.Handler
import android.os.Looper
import com.example.R
import com.example.data.model.AutoPlayConfig
import com.example.data.model.AutoPlayPlaybackCandidate
import com.example.data.model.IptvChannel
import com.example.data.model.PlaybackRequest
import com.example.data.model.SubtitleMode
import com.example.data.remote.EpisodeTracker
import com.example.data.settings.DolbyVisionMode
import com.example.data.settings.LiveChannelPreviewStore
import com.example.data.settings.LocalKaiSettings
import com.example.data.settings.PlayerAspectMode
import com.example.livetv.playback.Media3LivePlayback
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFocusCircleButton
import com.example.ui.components.TvFocusableContainer
import com.example.ui.playback.AudioSwitchSnapshot
import com.example.ui.playback.AudioTrackInspectionResult
import com.example.ui.playback.AudioTrackSafety
import com.example.ui.playback.AutoPlaySubtitleResolver
import com.example.ui.playback.CandidateFallbackController
import com.example.ui.playback.ContainerAudioPolicyInspector
import com.example.ui.playback.ContainerAudioTrackDescriptor
import com.example.ui.playback.ContainerSubtitleTrackDescriptor
import com.example.ui.playback.DolbyVisionFrameDropWatchdog
import com.example.ui.playback.FallbackAdvanceResult
import com.example.ui.playback.LivePlaybackSession
import com.example.ui.playback.SubtitleTrackDecision
import com.example.ui.playback.VodDecoderAndBufferPolicy
import com.example.ui.playback.VodNoticeClipDetector
import com.example.ui.playback.VodPlaybackHelpers
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.viewmodel.NextEpisodeResolution
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class PlayerTrackOption(
    val id: String,
    val label: String,
    val detail: String,
    val group: Tracks.Group,
    val trackIndex: Int,
    val selected: Boolean,
    val supported: Boolean = true,
    val codecLabel: String = ""
)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    request: PlaybackRequest,
    autoPlayNextEnabled: Boolean,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    resolveNextEpisode: suspend (PlaybackRequest) -> NextEpisodeResolution,
    onPlayNextEpisode: (PlaybackRequest) -> Unit,
    onOpenNextEpisodeDetails: (episodeId: String) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit,
    liveChannels: List<IptvChannel> = emptyList(),
    favoriteChannelKeys: Set<String> = emptySet(),
    recentChannelKeys: List<String> = emptyList(),
    previousChannelKey: String = "",
    onSwitchLiveChannel: ((IptvChannel) -> Unit)? = null,
    onToggleLiveFavorite: ((IptvChannel, Boolean) -> Unit)? = null,
    onOpenMultiView: ((IptvChannel) -> Unit)? = null,
    livePlaybackSession: LivePlaybackSession? = null,
    autoPlayConfig: AutoPlayConfig = AutoPlayConfig(),
    onMeasuredBandwidthSample: (Double) -> Unit = {},
    onAllCandidatesFailed: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val kaiSettings = LocalKaiSettings.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val playbackKey = "${request.streamUrl}|${request.episodeId}"
    val useSharedLiveSession = request.isLive && livePlaybackSession != null
    val alreadyPlayingLive = remember(playbackKey, useSharedLiveSession) {
        useSharedLiveSession && livePlaybackSession?.isChannelReady(request.mediaId, request.streamUrl) == true
    }
    val openedAtMs = remember(playbackKey) { System.currentTimeMillis() }

    val effectiveSubtitleMode = remember(autoPlayConfig.subtitleMode) {
        SubtitleMode.fromName(autoPlayConfig.subtitleMode)
    }
    var fallbackController by remember(playbackKey) {
        val candidates = request.fallbackCandidates.takeIf { it.isNotEmpty() } ?: listOf(
            AutoPlayPlaybackCandidate(
                streamUrl = request.streamUrl,
                addonName = request.preferredAddonName,
                displayName = request.title,
                detailText = request.subtitle,
                selectionSummary = request.selectionExplanation,
                requestHeaders = request.requestHeaders
            )
        )
        mutableStateOf(
            CandidateFallbackController(
                candidates = candidates,
                currentIndex = 0,
                autoFallbackEnabled = !request.isLive &&
                    request.autoFallbackEnabled &&
                    autoPlayConfig.autoFallbackEnabled
            )
        )
    }
    var autoAppliedAudioPolicyForIndex by remember(playbackKey) { mutableIntStateOf(-1) }
    var autoAppliedSubtitlePolicyForIndex by remember(playbackKey) { mutableIntStateOf(-1) }
    var userManuallyToggledSubs by remember(playbackKey) { mutableStateOf(false) }

    var controlsVisible by remember(playbackKey) { mutableStateOf(!alreadyPlayingLive) }
    var lastInteractionTick by remember(playbackKey) { mutableIntStateOf(0) }
    var isBuffering by remember(playbackKey) { mutableStateOf(!alreadyPlayingLive) }
    var isPlaying by remember(playbackKey) { mutableStateOf(true) }
    var playbackEnded by remember(playbackKey) { mutableStateOf(false) }
    var exitedOnEnd by remember(playbackKey) { mutableStateOf(false) }
    var isExitingVod by remember(playbackKey) { mutableStateOf(false) }
    val playerViewHolder = remember { arrayOfNulls<PlayerView>(1) }
    val latestAutoPlayNext by rememberUpdatedState(autoPlayNextEnabled)
    var playbackError by remember(playbackKey) { mutableStateOf<String?>(null) }

    val initialStreamHint = remember(playbackKey) {
        val firstCand = request.fallbackCandidates.firstOrNull()
        "${request.selectionExplanation} ${firstCand?.displayName.orEmpty()} ${firstCand?.detailText.orEmpty()}"
    }
    var forceHdr10Fallback by remember(playbackKey, kaiSettings.dolbyVisionMode) {
        mutableStateOf(
            !request.isLive &&
                kaiSettings.dolbyVisionMode == DolbyVisionMode.PREFER_HDR10 &&
                VodDecoderAndBufferPolicy.hasHdr10BaseLayer(
                    videoCodecs = null,
                    streamMetadataHint = initialStreamHint
                )
        )
    }
    var hdr10ResumeOverrideMs by remember(playbackKey) { mutableLongStateOf(-1L) }
    val dvFrameDropWatchdog = remember(playbackKey, forceHdr10Fallback) { DolbyVisionFrameDropWatchdog() }

    val initialResizeMode = when (kaiSettings.defaultAspectRatio) {
        PlayerAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        PlayerAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        PlayerAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }
    var resizeMode by remember(playbackKey) { mutableIntStateOf(initialResizeMode) }
    var playbackSpeed by remember(playbackKey) {
        mutableFloatStateOf(if (request.isLive) 1.0f else kaiSettings.defaultPlaybackSpeed)
    }
    var triedTsFallback by remember(playbackKey) { mutableStateOf(false) }

    var currentPositionMs by remember(playbackKey) { mutableLongStateOf(request.resumePositionMs.coerceAtLeast(0L)) }
    var bufferedPositionMs by remember(playbackKey) { mutableLongStateOf(0L) }
    var durationMs by remember(playbackKey) { mutableLongStateOf(0L) }
    var isScrubbing by remember(playbackKey) { mutableStateOf(false) }
    var scrubPositionMs by remember(playbackKey) { mutableFloatStateOf(0f) }
    var lastScrubKeyAtMs by remember(playbackKey) { mutableLongStateOf(0L) }
    var consecutiveScrubSteps by remember(playbackKey) { mutableIntStateOf(0) }

    var hasSubtitles by remember(playbackKey) { mutableStateOf(request.subtitleTracks.isNotEmpty()) }
    var subtitlesEnabled by remember(playbackKey) {
        mutableStateOf(
            if (request.isLive) {
                kaiSettings.subtitlesEnabledByDefault && kaiSettings.preferredSubtitleLanguage != "off"
            } else {
                effectiveSubtitleMode != SubtitleMode.ALWAYS_OFF
            }
        )
    }
    var audioTracks by remember(playbackKey) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var subtitleTracks by remember(playbackKey) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var failedAudioTrackIds by remember(playbackKey) { mutableStateOf<Set<String>>(emptySet()) }
    var pendingAudioSwitch by remember(playbackKey) { mutableStateOf<AudioSwitchSnapshot?>(null) }
    var recoveredAudioOverrideError by remember(playbackKey) { mutableStateOf(false) }
    var showTracksDrawer by remember(playbackKey) { mutableStateOf(false) }
    var showInfoOverlay by remember(playbackKey) { mutableStateOf(false) }
    var vodTechnicalBadges by remember(playbackKey) {
        val cand = request.fallbackCandidates.firstOrNull()
        mutableStateOf(
            deriveVodTechnicalBadges(
                videoHeightPx = 0,
                videoMimeType = null,
                videoCodecs = null,
                isHdr = false,
                isDolbyVision = false,
                audioChannelCount = 0,
                audioCodecLabel = null,
                fallbackText = "${request.selectionExplanation} ${cand?.displayName.orEmpty()} ${cand?.detailText.orEmpty()}"
            )
        )
    }
    var vodNerdStats by remember(playbackKey) { mutableStateOf(VodNerdStats()) }
    var vodVideoDecoderName by remember(playbackKey) { mutableStateOf("") }
    var vodTotalContentBytes by remember(playbackKey) { mutableStateOf<Long?>(null) }
    var vodRawMediaContentBytes by remember(playbackKey) { mutableStateOf<Long?>(null) }
    var noticeFallbackTriggeredForIndex by remember(playbackKey) { mutableIntStateOf(-1) }
    var vodLiveTransferMbps by remember(playbackKey) { mutableStateOf(0.0) }
    var skipIntroDismissed by remember(playbackKey) { mutableStateOf(false) }
    var skipIntroTimedOut by remember(playbackKey) { mutableStateOf(false) }

    // TiviMate Live TV in-player state
    val currentLiveChannel = remember(request.isLive, request.mediaId, liveChannels) {
        if (!request.isLive) null else liveChannels.firstOrNull { it.channelKey == request.mediaId }
    }
    val previousLiveChannel = remember(request.isLive, previousChannelKey, liveChannels, request.mediaId) {
        if (!request.isLive || previousChannelKey.isBlank() || previousChannelKey == request.mediaId) null
        else liveChannels.firstOrNull { it.channelKey == previousChannelKey }
    }
    val recentLiveChannels = remember(request.isLive, recentChannelKeys, previousChannelKey, liveChannels, request.mediaId) {
        if (!request.isLive) emptyList()
        else resolveRecentLiveChannels(
            recentChannelKeys = recentChannelKeys,
            allChannels = liveChannels,
            currentChannelKey = request.mediaId,
            previousChannelKey = previousChannelKey
        )
    }
    LaunchedEffect(request.isLive) {
        if (request.isLive) {
            LiveChannelPreviewStore.ensureLoaded(context)
        }
    }
    val liveChannelSnapshots by LiveChannelPreviewStore.snapshots.collectAsStateWithLifecycle()
    var showLiveGuideDrawer by remember { mutableStateOf(false) }
    var showZapBanner by remember(playbackKey) { mutableStateOf(request.isLive && currentLiveChannel != null) }
    var zapBannerTick by remember { mutableIntStateOf(0) }
    var numberInputBuffer by remember { mutableStateOf("") }
    var liveNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(request.isLive) {
        if (request.isLive) {
            while (true) {
                delay(30_000L)
                liveNowMs = System.currentTimeMillis()
            }
        }
    }

    LaunchedEffect(showZapBanner, zapBannerTick, playbackKey) {
        if (showZapBanner && request.isLive) {
            delay(3_500L)
            showZapBanner = false
        }
    }

    var seekToastText by remember(playbackKey) { mutableStateOf<String?>(null) }
    var seekToastTick by remember(playbackKey) { mutableIntStateOf(0) }

    // Auto-tune numeric remote channel entry (0-9) after short pause
    LaunchedEffect(numberInputBuffer, liveChannels) {
        if (numberInputBuffer.isNotBlank() && request.isLive && onSwitchLiveChannel != null) {
            delay(1_250L)
            val targetNum = numberInputBuffer.toIntOrNull()
            val match = targetNum?.let { num ->
                liveChannels.firstOrNull { it.channelNumber == num }
                    ?: liveChannels.getOrNull(num - 1)
            }
            numberInputBuffer = ""
            if (match != null && match.channelKey != request.mediaId) {
                controlsVisible = false
                showLiveGuideDrawer = false
                showZapBanner = true
                zapBannerTick++
                onSwitchLiveChannel(match)
            } else if (match == null) {
                seekToastText = "Channel #$targetNum not found"
                seekToastTick++
            }
        }
    }

    val zapChannelByOffset: (Int) -> Unit = { delta ->
        if (request.isLive && liveChannels.size > 1 && onSwitchLiveChannel != null) {
            val currentIdx = liveChannels.indexOfFirst { it.channelKey == request.mediaId }
                .takeIf { it >= 0 } ?: 0
            val nextIdx = (currentIdx + delta + liveChannels.size) % liveChannels.size
            val nextCh = liveChannels[nextIdx]
            controlsVisible = false
            showLiveGuideDrawer = false
            showZapBanner = true
            zapBannerTick++
            onSwitchLiveChannel(nextCh)
        }
    }

    // TV remote focus tracking
    val rootFocusRequester = remember(playbackKey) { FocusRequester() }
    val playPauseFocusRequester = remember(playbackKey) { FocusRequester() }
    val seekbarFocusRequester = remember(playbackKey) { FocusRequester() }
    val errorBackFocusRequester = remember(playbackKey) { FocusRequester() }
    val skipIntroFocusRequester = remember(playbackKey) { FocusRequester() }
    val upNextPlayFocusRequester = remember(playbackKey) { FocusRequester() }
    val tracksCloseFocusRequester = remember(playbackKey) { FocusRequester() }
    val infoCloseFocusRequester = remember(playbackKey) { FocusRequester() }
    var hasHudFocus by remember(playbackKey) { mutableStateOf(false) }
    var isSeekbarFocused by remember(playbackKey) { mutableStateOf(false) }
    var isSkipIntroFocused by remember(playbackKey) { mutableStateOf(false) }
    var isUpNextFocused by remember(playbackKey) { mutableStateOf(false) }

    val seekStepMs = kaiSettings.seekStepSeconds * 1_000L

    val bumpControlsTimer: () -> Unit = {
        controlsVisible = true
        lastInteractionTick++
    }

    val nextEpisode = remember(playbackKey, request.seriesEpisodes) {
        if (request.isLive || request.mediaType != "series") null
        else EpisodeTracker.findNextEpisode(
            videos = request.seriesEpisodes,
            currentEpisodeId = request.episodeId,
            currentSeason = request.seasonNumber,
            currentEpisode = request.episodeNumber
        )
    }

    var showUpNextCard by remember(playbackKey) { mutableStateOf(false) }
    var upNextDismissed by remember(playbackKey) { mutableStateOf(false) }
    var upNextCountdownSec by remember(playbackKey) { mutableIntStateOf(kaiSettings.upNextCountdownSec) }
    var isResolvingNext by remember(playbackKey) { mutableStateOf(false) }
    var nextResolution by remember(playbackKey) { mutableStateOf<NextEpisodeResolution?>(null) }
    var launchedNext by remember(playbackKey) { mutableStateOf(false) }

    // Hide system bars for true full-screen cinema playback on touch devices; skip redundant relayout on TV
    DisposableEffect(context, isTv) {
        val insetsController = if (!isTv) {
            context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        } else {
            null
        }
        insetsController?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Claim FULLSCREEN surface priority immediately so an exiting preview can never steal the surface
    DisposableEffect(useSharedLiveSession, livePlaybackSession) {
        if (useSharedLiveSession) {
            livePlaybackSession?.setFullscreenActive(true)
        }
        onDispose {
            if (useSharedLiveSession) {
                livePlaybackSession?.setFullscreenActive(false)
            }
        }
    }

    val buildVodMediaItem: (String) -> MediaItem = remember(playbackKey, autoPlayConfig, effectiveSubtitleMode) {
        { targetStreamUrl ->
            val prefSub = autoPlayConfig.preferredSubtitleLanguage.ifBlank { kaiSettings.preferredSubtitleLanguage }
            val enableExternalSubs = effectiveSubtitleMode == SubtitleMode.ALWAYS_ON && prefSub != "off"
            val subtitleConfigs = request.subtitleTracks
                .asSequence()
                .filter { it.url.isNotBlank() }
                .take(12)
                .mapNotNull { sub ->
                    runCatching {
                        val trimmedSubUrl = sub.url.trim()
                        val mime = if (trimmedSubUrl.endsWith(".vtt", ignoreCase = true)) {
                            MimeTypes.TEXT_VTT
                        } else {
                            MimeTypes.APPLICATION_SUBRIP
                        }
                        val isPreferred = enableExternalSubs && sub.lang.startsWith(prefSub, ignoreCase = true)
                        MediaItem.SubtitleConfiguration.Builder(Uri.parse(trimmedSubUrl))
                            .setMimeType(mime)
                            .setLanguage(sub.lang)
                            .setSelectionFlags(if (isPreferred) C.SELECTION_FLAG_DEFAULT else 0)
                            .build()
                    }.onFailure { err ->
                        Log.w("PlayerScreen", "Skipping malformed subtitle track: ${sub.url}", err)
                    }.getOrNull()
                }
                .toList()
            MediaItem.Builder()
                .setUri(targetStreamUrl.trim())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(request.title)
                        .setSubtitle(request.subtitle)
                        .build()
                )
                .setSubtitleConfigurations(subtitleConfigs)
                .build()
        }
    }

    val playerOwnerKey = if (useSharedLiveSession) {
        "shared_live_session"
    } else {
        "$playbackKey|hdr10=$forceHdr10Fallback"
    }
    val vodBandwidthMeter = remember(playerOwnerKey, useSharedLiveSession, request.isLive) {
        if (useSharedLiveSession || request.isLive) {
            null
        } else {
            DefaultBandwidthMeter.Builder(context).build()
        }
    }

    DisposableEffect(vodBandwidthMeter) {
        if (vodBandwidthMeter != null) {
            var lastReportedAtMs = 0L
            val bwListener = BandwidthMeter.EventListener { elapsedMs, bytesTransferred, _ ->
                runCatching {
                    if (elapsedMs >= 80 && bytesTransferred >= 64 * 1024L) {
                        val liveMbps = (bytesTransferred * 8.0) / (elapsedMs * 1000.0)
                        if (liveMbps in 0.2..5000.0) {
                            vodLiveTransferMbps = liveMbps
                        }
                    }
                    val now = System.currentTimeMillis()
                    // Only consider substantial unthrottled transfer bursts (>= 2 MB) rather than
                    // tiny buffer-full trickles or ExoPlayer's low initial country-default estimate.
                    if (now - lastReportedAtMs >= 15_000L && elapsedMs >= 250 && bytesTransferred >= 2 * 1024 * 1024L) {
                        val sampleMbps = (bytesTransferred * 8.0) / (elapsedMs * 1000.0)
                        if (sampleMbps in 1.0..2500.0) {
                            lastReportedAtMs = now
                            onMeasuredBandwidthSample(sampleMbps)
                        }
                    }
                }.onFailure { err ->
                    Log.w("PlayerScreen", "Bandwidth sample callback error", err)
                }
            }
            vodBandwidthMeter.addEventListener(Handler(Looper.getMainLooper()), bwListener)
            onDispose {
                runCatching { vodBandwidthMeter.removeEventListener(bwListener) }
            }
        } else {
            onDispose {}
        }
    }

    val vodHttpFactory = remember(playerOwnerKey) {
        val activeHeaders = fallbackController.currentCandidate?.requestHeaders ?: request.requestHeaders
        val (initialUa, initialHeaders) = VodPlaybackHelpers.extractUserAgentAndHeaders(activeHeaders)
        DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(VodPlaybackHelpers.VOD_CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(VodPlaybackHelpers.VOD_READ_TIMEOUT_MS)
            .setUserAgent(initialUa)
            .apply {
                if (initialHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(initialHeaders)
                }
            }
    }

    val exoPlayer = remember(playerOwnerKey) {
        if (useSharedLiveSession) {
            livePlaybackSession!!.getOrCreatePlayer(kaiSettings.preferredAudioLanguage)
        } else {
            val mediaSourceFactory = DefaultMediaSourceFactory(context)
                .setDataSourceFactory(vodHttpFactory)

            val renderersFactory = if (request.isLive) {
                DefaultRenderersFactory(context)
                    .setEnableDecoderFallback(true)
            } else {
                VodDecoderAndBufferPolicy.buildVodRenderersFactory(
                    context = context,
                    forceHdr10HevcFallback = forceHdr10Fallback
                )
            }
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            val builder = ExoPlayer.Builder(context, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
                .setHandleAudioBecomingNoisy(true)
            if (vodBandwidthMeter != null) {
                builder.setBandwidthMeter(vodBandwidthMeter)
            }
            if (request.isLive) {
                val fastLiveLoadControl = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(4_000, 20_000, 450, 1_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
                builder.setLoadControl(fastLiveLoadControl)
            } else {
                builder.setLoadControl(VodDecoderAndBufferPolicy.buildVodLoadControl(context))
            }

            builder.build().apply {
                val prefAudioList = if (request.isLive) {
                    listOf(kaiSettings.preferredAudioLanguage).filter { it.isNotBlank() && it != "und" }
                } else {
                    autoPlayConfig.preferredAudioLanguages.filter { it.isNotBlank() && it != "und" }
                }
                val prefSub = if (request.isLive) {
                    kaiSettings.preferredSubtitleLanguage
                } else {
                    autoPlayConfig.preferredSubtitleLanguage
                }
                val enableSubs = if (request.isLive) {
                    kaiSettings.subtitlesEnabledByDefault && prefSub != "off"
                } else {
                    effectiveSubtitleMode != SubtitleMode.ALWAYS_OFF
                }

                val paramsBuilder = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enableSubs)
                if (prefAudioList.isNotEmpty()) {
                    paramsBuilder.setPreferredAudioLanguages(*prefAudioList.toTypedArray())
                }
                if (enableSubs && prefSub != "off" && prefSub.isNotBlank()) {
                    paramsBuilder.setPreferredTextLanguage(prefSub)
                }
                if (!request.isLive && effectiveSubtitleMode == SubtitleMode.FORCED_ONLY) {
                    paramsBuilder.setPreferredTextRoleFlags(C.ROLE_FLAG_SUBTITLE)
                }
                trackSelectionParameters = paramsBuilder.build()

                if (request.isLive) {
                    Media3LivePlayback.play(this, request.streamUrl, request.title)
                } else {
                    runCatching {
                        val activeUrl = fallbackController.currentCandidate?.streamUrl
                            ?.takeIf { it.isNotBlank() }
                            ?: request.streamUrl
                        setMediaItem(buildVodMediaItem(activeUrl))
                        val safeSpeed = kaiSettings.defaultPlaybackSpeed.coerceIn(0.25f, 4.0f)
                        if (safeSpeed != 1.0f) {
                            playbackParameters = PlaybackParameters(safeSpeed)
                        }
                        val resumeAt = if (hdr10ResumeOverrideMs >= 0L) {
                            hdr10ResumeOverrideMs.also { hdr10ResumeOverrideMs = -1L }
                        } else {
                            request.resumePositionMs
                        }
                        if (resumeAt > 3000L) {
                            seekTo(resumeAt)
                        }
                        playWhenReady = true
                        prepare()
                    }.onFailure { err ->
                        Log.e("PlayerScreen", "Initial VOD media load failed", err)
                        playbackError = err.localizedMessage ?: "Unable to initialize this video stream."
                        isBuffering = false
                        controlsVisible = true
                    }
                }
            }
        }
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var isPlayerDisposed by remember(playerOwnerKey) { mutableStateOf(false) }
    var isAppBackgrounded by remember(playerOwnerKey) { mutableStateOf(false) }
    var progressSavedForBackground by remember(playerOwnerKey) { mutableStateOf(false) }
    var scheduledFallbackForIndex by remember(playbackKey) { mutableIntStateOf(-1) }

    // Subtle AutoPlay selection toast when VOD opens via Smart AutoPlay
    LaunchedEffect(playbackKey, request.selectionExplanation) {
        if (!request.isLive && request.selectionExplanation.isNotBlank()) {
            seekToastText = request.selectionExplanation.replace("Selected: ", "AutoPlay • ")
            seekToastTick++
        }
    }

    val executeVodFallback: (String) -> Boolean = { reason ->
        if (isPlayerDisposed || request.isLive || !fallbackController.autoFallbackEnabled) {
            false
        } else {
            val (nextState, outcome) = fallbackController.advanceOnFailure(reason)
            fallbackController = nextState
            when (outcome) {
                is FallbackAdvanceResult.SwitchTo -> {
                    runCatching {
                        playbackError = null
                        isBuffering = true
                        recoveredAudioOverrideError = false
                        pendingAudioSwitch = null
                        failedAudioTrackIds = emptySet()
                        vodTotalContentBytes = null
                        vodRawMediaContentBytes = null
                        vodVideoDecoderName = ""
                        dvFrameDropWatchdog.reset()
                        val (nextUa, nextHeaders) = VodPlaybackHelpers.extractUserAgentAndHeaders(
                            outcome.nextCandidate.requestHeaders
                        )
                        vodHttpFactory.setUserAgent(nextUa)
                        vodHttpFactory.setDefaultRequestProperties(nextHeaders)
                        val resumeAt = if (fallbackController.smoothPlaybackAccumulatedMs == 0L) {
                            request.resumePositionMs.coerceAtLeast(0L)
                        } else {
                            currentPositionMs.coerceAtLeast(exoPlayer.currentPosition.coerceAtLeast(0L))
                        }
                        exoPlayer.setMediaItem(buildVodMediaItem(outcome.nextCandidate.streamUrl))
                        if (resumeAt > 3_000L) {
                            exoPlayer.seekTo(resumeAt)
                        }
                        exoPlayer.playWhenReady = !isAppBackgrounded
                        exoPlayer.prepare()
                        seekToastText = outcome.toastMessage
                        seekToastTick++
                    }.onFailure { err ->
                        Log.e("PlayerScreen", "Failed switching to fallback candidate", err)
                        playbackError = err.localizedMessage ?: "Fallback stream failed to initialize."
                        isBuffering = false
                        controlsVisible = true
                    }
                    true
                }
                is FallbackAdvanceResult.Exhausted -> {
                    if (request.fallbackCandidates.size > 1 && onAllCandidatesFailed != null) {
                        runCatching { onAllCandidatesFailed(outcome.summaryReason) }
                            .onFailure { err -> Log.e("PlayerScreen", "onAllCandidatesFailed callback failed", err) }
                        true
                    } else {
                        false
                    }
                }
            }
        }
    }

    // Always post VOD fallback switches onto the main looper so ExoPlayer is never mutated or released
    // synchronously from inside its own Player.Listener or AnalyticsListener dispatch callbacks.
    val scheduleVodFallback: (String) -> Boolean = { reason ->
        val canHandle = !isPlayerDisposed &&
            !request.isLive &&
            fallbackController.autoFallbackEnabled &&
            (fallbackController.hasNextCandidate ||
                (request.fallbackCandidates.size > 1 && onAllCandidatesFailed != null))
        if (!canHandle) {
            false
        } else if (scheduledFallbackForIndex == fallbackController.currentIndex) {
            true
        } else {
            val targetIdx = fallbackController.currentIndex
            scheduledFallbackForIndex = targetIdx
            mainHandler.post {
                if (!isPlayerDisposed && fallbackController.currentIndex == targetIdx) {
                    val handled = executeVodFallback(reason)
                    if (!handled && !isPlayerDisposed) {
                        playbackError = "Stream playback failed ($reason)."
                        isBuffering = false
                        controlsVisible = true
                    }
                }
            }
            true
        }
    }

    // Ensure shared live session is tuned to this channel (instant no-op if already previewing!)
    LaunchedEffect(useSharedLiveSession, playbackKey) {
        if (useSharedLiveSession) {
            val session = livePlaybackSession!!
            playbackError = null
            val alreadyReady = session.isChannelReady(request.mediaId, request.streamUrl)
            session.ensurePlaying(
                channelKey = request.mediaId,
                streamUrl = request.streamUrl,
                fallbackUrl = request.fallbackStreamUrl,
                title = request.title,
                muted = false,
                preferredAudioLanguage = kaiSettings.preferredAudioLanguage
            )
            isBuffering = !alreadyReady && exoPlayer.playbackState == Player.STATE_BUFFERING
            isPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady
        }
    }

    // Sync terminal errors from the shared live session (after automatic .ts/.m3u8 fallback)
    LaunchedEffect(useSharedLiveSession, livePlaybackSession, playbackKey) {
        if (useSharedLiveSession && livePlaybackSession != null) {
            livePlaybackSession.errorMessage.collect { err ->
                if (err != null) {
                    playbackError = err
                    isBuffering = false
                    controlsVisible = true
                }
            }
        }
    }

    val togglePlayPause: () -> Unit = {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
            isPlaying = false
        } else {
            if (playbackEnded) {
                exoPlayer.seekTo(0L)
                playbackEnded = false
            }
            exoPlayer.play()
            isPlaying = true
        }
        bumpControlsTimer()
    }

    val seekRelative: (Long, String, Boolean) -> Unit = { deltaMs, label, showHud ->
        if (!request.isLive) {
            val maxDur = durationMs.takeIf { it > 0L } ?: exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, maxDur)
            exoPlayer.seekTo(target)
            currentPositionMs = target
            seekToastText = label
            seekToastTick++
            if (showHud) {
                bumpControlsTimer()
            }
        }
    }

    val triggerNextEpisode: () -> Unit = {
        if (!launchedNext && nextEpisode != null) {
            launchedNext = true
            scope.launch {
                isResolvingNext = true
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                if (!request.isLive && dur > 0L) {
                    onSaveProgress(dur, dur)
                }
                val resolved = nextResolution ?: resolveNextEpisode(request)
                nextResolution = resolved
                isResolvingNext = false
                when (resolved) {
                    is NextEpisodeResolution.Ready -> onPlayNextEpisode(resolved.request)
                    is NextEpisodeResolution.NeedsManualSelection -> onOpenNextEpisodeDetails(resolved.episode.id)
                    is NextEpisodeResolution.None -> {
                        launchedNext = false
                        showUpNextCard = false
                    }
                }
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (isPlayerDisposed) return
                runCatching {
                    isBuffering = playbackState == Player.STATE_BUFFERING && !exoPlayer.isPlaying
                    if (playbackState == Player.STATE_READY) {
                        isBuffering = false
                        val dur = exoPlayer.duration
                        if (!request.isLive &&
                            fallbackController.hasNextCandidate &&
                            noticeFallbackTriggeredForIndex != fallbackController.currentIndex
                        ) {
                            val noticeReason = runCatching {
                                val activeCand = fallbackController.currentCandidate
                                val expectedBytes = activeCand?.videoSizeBytes ?: activeCand?.let {
                                    parseFileSizeBytesFromText("${it.displayName} ${it.detailText}")
                                }
                                val vFmt = exoPlayer.videoFormat
                                val vBitrate = listOf(
                                    vFmt?.bitrate ?: Format.NO_VALUE,
                                    vFmt?.averageBitrate ?: Format.NO_VALUE,
                                    vFmt?.peakBitrate ?: Format.NO_VALUE
                                ).firstOrNull { it > 0 }?.toLong()
                                val vFps = vFmt?.frameRate?.takeIf { it > 0f }
                                val meta = exoPlayer.mediaMetadata
                                val metaText = listOfNotNull(
                                    meta.title?.toString(),
                                    meta.subtitle?.toString(),
                                    meta.description?.toString(),
                                    meta.artist?.toString(),
                                    meta.albumTitle?.toString()
                                ).joinToString(" ").takeIf { it.isNotBlank() }
                                VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                                    mediaType = request.mediaType,
                                    durationMs = dur,
                                    expectedSizeBytes = expectedBytes,
                                    actualContentBytes = vodRawMediaContentBytes ?: vodTotalContentBytes,
                                    hasVideoTrack = vFmt != null,
                                    audioTrackCount = if (audioTracks.isNotEmpty()) audioTracks.size else null,
                                    videoFrameRate = vFps,
                                    videoBitrateBps = vBitrate,
                                    containerMetadataText = metaText
                                )
                            }.getOrNull()
                            if (noticeReason != null) {
                                noticeFallbackTriggeredForIndex = fallbackController.currentIndex
                                if (scheduleVodFallback(noticeReason)) {
                                    return
                                }
                            }
                        }
                        if (dur > 0L) durationMs = dur
                    }
                    if (playbackState == Player.STATE_ENDED && !request.isLive) {
                        val willAutoPlayNext = latestAutoPlayNext && nextEpisode != null && !upNextDismissed
                        playbackEnded = true
                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                        if (dur > 0L) {
                            currentPositionMs = dur
                            durationMs = dur
                            onSaveProgress(dur, dur)
                        }
                        if (willAutoPlayNext) {
                            controlsVisible = true
                            showUpNextCard = true
                        } else {
                            controlsVisible = false
                            showUpNextCard = false
                        }
                    }
                }.onFailure { err ->
                    Log.w("PlayerScreen", "onPlaybackStateChanged error", err)
                }
            }

            override fun onRenderedFirstFrame() {
                isBuffering = false
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    isBuffering = false
                } else if (!request.isLive && !playbackEnded && exoPlayer.playbackState != Player.STATE_ENDED) {
                    controlsVisible = true
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (isPlayerDisposed) return
                runCatching {
                    val parsedAudio = mutableListOf<PlayerTrackOption>()
                    val parsedSubs = mutableListOf<PlayerTrackOption>()
                    var selectedVideoWidth = 0
                    var selectedVideoHeight = 0
                    var selectedVideoMime: String? = null
                    var selectedVideoCodecs: String? = null
                    var selectedVideoHdr = false
                    var selectedVideoDv = false
                    var selectedAudioChannels = 0
                    var selectedAudioCodec: String? = null

                    tracks.groups.forEachIndexed { groupIdx, group ->
                        when (group.type) {
                            C.TRACK_TYPE_VIDEO -> {
                                for (i in 0 until group.length) {
                                    val fmt = group.getTrackFormat(i)
                                    if (group.isTrackSelected(i) || selectedVideoHeight == 0) {
                                        if (fmt.width > 0) selectedVideoWidth = fmt.width
                                        if (fmt.height > 0) selectedVideoHeight = fmt.height
                                        selectedVideoMime = fmt.sampleMimeType
                                        selectedVideoCodecs = fmt.codecs
                                        val transfer = fmt.colorInfo?.colorTransfer
                                        selectedVideoHdr = transfer == C.COLOR_TRANSFER_ST2084 || transfer == C.COLOR_TRANSFER_HLG
                                        selectedVideoDv = fmt.sampleMimeType?.contains("dolby-vision", ignoreCase = true) == true ||
                                            fmt.codecs?.startsWith("dvhe", ignoreCase = true) == true ||
                                            fmt.codecs?.startsWith("dvh1", ignoreCase = true) == true
                                    }
                                }
                            }
                            C.TRACK_TYPE_AUDIO -> {
                                for (i in 0 until group.length) {
                                    val fmt = group.getTrackFormat(i)
                                    val langName = readableLanguage(fmt.language)
                                    val isSupported = group.isTrackSupported(i)
                                    val codecLabel = AudioTrackSafety.formatAudioCodecLabel(
                                        sampleMimeType = fmt.sampleMimeType,
                                        codecs = fmt.codecs
                                    )
                                    val label = fmt.label?.takeIf { it.isNotBlank() } ?: langName
                                    val detail = AudioTrackSafety.buildAudioTrackDetail(
                                        languageDisplay = langName,
                                        label = label,
                                        channelCount = fmt.channelCount,
                                        sampleMimeType = fmt.sampleMimeType,
                                        isSupported = isSupported,
                                        codecs = fmt.codecs
                                    )
                                    val isSelected = group.isTrackSelected(i)
                                    if (isSelected || selectedAudioChannels == 0) {
                                        if (fmt.channelCount > 0) selectedAudioChannels = fmt.channelCount
                                        if (codecLabel.isNotBlank()) selectedAudioCodec = codecLabel
                                    }
                                    parsedAudio += PlayerTrackOption(
                                        id = "a_${groupIdx}_$i",
                                        label = label,
                                        detail = detail,
                                        group = group,
                                        trackIndex = i,
                                        selected = isSelected,
                                        supported = isSupported,
                                        codecLabel = codecLabel
                                    )
                                }
                            }
                            C.TRACK_TYPE_TEXT -> {
                                for (i in 0 until group.length) {
                                    val fmt = group.getTrackFormat(i)
                                    val langName = readableLanguage(fmt.language)
                                    val label = fmt.label?.takeIf { it.isNotBlank() } ?: langName
                                    parsedSubs += PlayerTrackOption(
                                        id = "s_${groupIdx}_$i",
                                        label = label,
                                        detail = fmt.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty(),
                                        group = group,
                                        trackIndex = i,
                                        selected = group.isTrackSelected(i)
                                    )
                                }
                            }
                        }
                    }
                    audioTracks = parsedAudio.sortedByDescending { it.supported }
                    subtitleTracks = parsedSubs
                    if (parsedSubs.isNotEmpty()) hasSubtitles = true
                    if (!request.isLive) {
                        val activeCand = fallbackController.candidates.getOrNull(fallbackController.currentIndex)
                        val activeHint = "${request.selectionExplanation} ${activeCand?.displayName.orEmpty()} ${activeCand?.detailText.orEmpty()}"
                        // If Prefer HDR10 is selected and actual codecs confirm a DV Profile 7/8 base layer, switch cleanly
                        if (!forceHdr10Fallback &&
                            kaiSettings.dolbyVisionMode == DolbyVisionMode.PREFER_HDR10 &&
                            selectedVideoDv &&
                            VodDecoderAndBufferPolicy.hasHdr10BaseLayer(selectedVideoCodecs, activeHint)
                        ) {
                            mainHandler.post {
                                if (!isPlayerDisposed && !isExitingVod && !forceHdr10Fallback) {
                                    hdr10ResumeOverrideMs = exoPlayer.currentPosition.coerceAtLeast(currentPositionMs)
                                    vodVideoDecoderName = ""
                                    forceHdr10Fallback = true
                                }
                            }
                        }
                        vodTechnicalBadges = deriveVodTechnicalBadges(
                            videoHeightPx = selectedVideoHeight,
                            videoWidthPx = selectedVideoWidth,
                            videoMimeType = if (forceHdr10Fallback && selectedVideoDv) "video/hevc" else selectedVideoMime,
                            videoCodecs = selectedVideoCodecs,
                            isHdr = selectedVideoHdr || (forceHdr10Fallback && selectedVideoDv),
                            isDolbyVision = selectedVideoDv && !forceHdr10Fallback,
                            audioChannelCount = selectedAudioChannels,
                            audioCodecLabel = selectedAudioCodec,
                            fallbackText = if (forceHdr10Fallback) {
                                activeHint.replace("Dolby Vision", "HDR10", ignoreCase = true)
                                    .replace(Regex("\\bDV\\b", RegexOption.IGNORE_CASE), "HDR10")
                            } else {
                                activeHint
                            }
                        )

                        if (fallbackController.hasNextCandidate &&
                            noticeFallbackTriggeredForIndex != fallbackController.currentIndex
                        ) {
                            val noticeReason = runCatching {
                                val hasVideo = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
                                val videoFmt = tracks.groups
                                    .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
                                    ?.getTrackFormat(0)
                                    ?: exoPlayer.videoFormat
                                val vFps = videoFmt?.frameRate?.takeIf { it > 0f }
                                val vBitrate = listOf(
                                    videoFmt?.bitrate ?: Format.NO_VALUE,
                                    videoFmt?.averageBitrate ?: Format.NO_VALUE,
                                    videoFmt?.peakBitrate ?: Format.NO_VALUE
                                ).firstOrNull { it > 0 }?.toLong()
                                val expectedBytes = activeCand?.videoSizeBytes ?: activeCand?.let {
                                    parseFileSizeBytesFromText("${it.displayName} ${it.detailText}")
                                }
                                val meta = exoPlayer.mediaMetadata
                                val metaText = listOfNotNull(
                                    meta.title?.toString(),
                                    meta.subtitle?.toString(),
                                    meta.description?.toString(),
                                    meta.artist?.toString(),
                                    meta.albumTitle?.toString()
                                ).joinToString(" ").takeIf { it.isNotBlank() }
                                VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                                    mediaType = request.mediaType,
                                    durationMs = exoPlayer.duration,
                                    expectedSizeBytes = expectedBytes,
                                    actualContentBytes = vodRawMediaContentBytes ?: vodTotalContentBytes,
                                    hasVideoTrack = hasVideo,
                                    audioTrackCount = parsedAudio.size,
                                    videoFrameRate = vFps,
                                    videoBitrateBps = vBitrate,
                                    containerMetadataText = metaText
                                )
                            }.getOrNull()
                            if (noticeReason != null) {
                                noticeFallbackTriggeredForIndex = fallbackController.currentIndex
                                if (scheduleVodFallback(noticeReason)) {
                                    return
                                }
                            }
                        }
                    }

                    // VOD Smart AutoPlay container audio-language & independent subtitle enforcement
                    if (!request.isLive) {
                        val activeCandIdx = fallbackController.currentIndex
                        if (autoAppliedAudioPolicyForIndex != activeCandIdx && parsedAudio.isNotEmpty()) {
                            val audioDescriptors = mutableListOf<ContainerAudioTrackDescriptor>()
                            tracks.groups.forEachIndexed { gIdx, grp ->
                                if (grp.type == C.TRACK_TYPE_AUDIO) {
                                    for (tIdx in 0 until grp.length) {
                                        val fmt = grp.getTrackFormat(tIdx)
                                        audioDescriptors += ContainerAudioTrackDescriptor(
                                            groupIndex = gIdx,
                                            trackIndex = tIdx,
                                            languageCode = fmt.language,
                                            label = fmt.label.orEmpty(),
                                            supported = grp.isTrackSupported(tIdx),
                                            selected = grp.isTrackSelected(tIdx)
                                        )
                                    }
                                }
                            }
                            when (
                                val inspection = ContainerAudioPolicyInspector.inspect(
                                    tracks = audioDescriptors,
                                    preferredLanguages = autoPlayConfig.preferredAudioLanguages,
                                    excludedLanguages = autoPlayConfig.excludedAudioLanguages
                                )
                            ) {
                                is AudioTrackInspectionResult.AllTracksExcluded -> {
                                    autoAppliedAudioPolicyForIndex = activeCandIdx
                                    scheduleVodFallback("excluded audio language in file")
                                    return
                                }
                                is AudioTrackInspectionResult.SelectPreferredTrack -> {
                                    autoAppliedAudioPolicyForIndex = activeCandIdx
                                    val targetGroup = tracks.groups.getOrNull(inspection.groupIndex)
                                    val trackGroup = targetGroup?.mediaTrackGroup
                                    if (trackGroup != null && inspection.trackIndex in 0 until trackGroup.length) {
                                        mainHandler.post {
                                            if (!isPlayerDisposed) {
                                                runCatching {
                                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                        .buildUpon()
                                                        .setOverrideForType(
                                                            TrackSelectionOverride(trackGroup, inspection.trackIndex)
                                                        )
                                                        .build()
                                                }.onFailure { err ->
                                                    Log.w("PlayerScreen", "Failed applying preferred audio track override", err)
                                                }
                                            }
                                        }
                                    }
                                }
                                AudioTrackInspectionResult.KeepCurrent -> {
                                    autoAppliedAudioPolicyForIndex = activeCandIdx
                                }
                            }
                        }

                        if (!userManuallyToggledSubs &&
                            autoAppliedSubtitlePolicyForIndex != activeCandIdx &&
                            parsedSubs.isNotEmpty()
                        ) {
                            autoAppliedSubtitlePolicyForIndex = activeCandIdx
                            val activeAudioLang = tracks.groups
                                .filter { it.type == C.TRACK_TYPE_AUDIO }
                                .firstNotNullOfOrNull { grp ->
                                    (0 until grp.length).firstOrNull { grp.isTrackSelected(it) }
                                        ?.let { grp.getTrackFormat(it).language }
                                }
                            val subDescriptors = mutableListOf<ContainerSubtitleTrackDescriptor>()
                            tracks.groups.forEachIndexed { gIdx, grp ->
                                if (grp.type == C.TRACK_TYPE_TEXT) {
                                    for (tIdx in 0 until grp.length) {
                                        val fmt = grp.getTrackFormat(tIdx)
                                        val isForced = (fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0 ||
                                            fmt.label?.contains("forced", ignoreCase = true) == true
                                        subDescriptors += ContainerSubtitleTrackDescriptor(
                                            groupIndex = gIdx,
                                            trackIndex = tIdx,
                                            languageCode = fmt.language,
                                            label = fmt.label.orEmpty(),
                                            isForced = isForced,
                                            selected = grp.isTrackSelected(tIdx)
                                        )
                                    }
                                }
                            }
                            when (
                                val decision = AutoPlaySubtitleResolver.resolve(
                                    tracks = subDescriptors,
                                    config = autoPlayConfig,
                                    activeAudioLanguage = activeAudioLang
                                )
                            ) {
                                SubtitleTrackDecision.DisableSubtitles -> {
                                    subtitlesEnabled = false
                                    mainHandler.post {
                                        if (!isPlayerDisposed) {
                                            runCatching {
                                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                    .buildUpon()
                                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                                    .build()
                                            }.onFailure { err ->
                                                Log.w("PlayerScreen", "Failed disabling subtitle track", err)
                                            }
                                        }
                                    }
                                }
                                is SubtitleTrackDecision.SelectTrack -> {
                                    val targetGroup = tracks.groups.getOrNull(decision.groupIndex)
                                    val trackGroup = targetGroup?.mediaTrackGroup
                                    if (trackGroup != null && decision.trackIndex in 0 until trackGroup.length) {
                                        subtitlesEnabled = true
                                        mainHandler.post {
                                            if (!isPlayerDisposed) {
                                                runCatching {
                                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                        .buildUpon()
                                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                                        .setOverrideForType(
                                                            TrackSelectionOverride(trackGroup, decision.trackIndex)
                                                        )
                                                        .build()
                                                }.onFailure { err ->
                                                    Log.w("PlayerScreen", "Failed applying subtitle track override", err)
                                                }
                                            }
                                        }
                                    }
                                }
                                SubtitleTrackDecision.LeaveDefault -> Unit
                            }
                        }
                    }
                }.onFailure { err ->
                    Log.w("PlayerScreen", "onTracksChanged error", err)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isPlayerDisposed || useSharedLiveSession) {
                    // LivePlaybackSession handles .ts/.m3u8 fallback and emits terminal errors via errorMessage
                    return
                }
                runCatching {
                    val switchSnapshot = pendingAudioSwitch
                    val elapsedSinceSwitch = if (switchSnapshot != null) {
                        System.currentTimeMillis() - switchSnapshot.switchedAtMs
                    } else {
                        Long.MAX_VALUE
                    }
                    if (switchSnapshot != null && AudioTrackSafety.shouldRecoverFromAudioTrackSwitch(
                            errorCode = error.errorCode,
                            hasActiveAudioSwitch = true,
                            elapsedSinceSwitchMs = elapsedSinceSwitch
                        )
                    ) {
                        failedAudioTrackIds = failedAudioTrackIds + switchSnapshot.targetTrackId
                        pendingAudioSwitch = null
                        playbackError = null
                        isBuffering = true
                        val resumePos = switchSnapshot.resumePositionMs.coerceAtLeast(currentPositionMs)
                        mainHandler.post {
                            if (!isPlayerDisposed) {
                                runCatching {
                                    exoPlayer.trackSelectionParameters = switchSnapshot.previousParams
                                    if (!request.isLive && resumePos > 0L) {
                                        exoPlayer.seekTo(resumePos)
                                    }
                                    exoPlayer.prepare()
                                    exoPlayer.playWhenReady = switchSnapshot.wasPlaying && !isAppBackgrounded
                                }.onFailure { err ->
                                    Log.w("PlayerScreen", "Audio recovery restore failed", err)
                                }
                            }
                        }
                        seekToastText = "${switchSnapshot.targetTrackLabel} isn't supported on this device — restored previous audio"
                        seekToastTick++
                        return
                    }

                    val hasAudioOverride = exoPlayer.trackSelectionParameters.overrides.values
                        .any { it.type == C.TRACK_TYPE_AUDIO }
                    if (!recoveredAudioOverrideError && hasAudioOverride &&
                        AudioTrackSafety.isAudioOrDecoderErrorCode(error.errorCode)
                    ) {
                        recoveredAudioOverrideError = true
                        playbackError = null
                        isBuffering = true
                        val resumePos = currentPositionMs.coerceAtLeast(exoPlayer.currentPosition.coerceAtLeast(0L))
                        mainHandler.post {
                            if (!isPlayerDisposed) {
                                runCatching {
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                        .build()
                                    if (!request.isLive && resumePos > 0L) {
                                        exoPlayer.seekTo(resumePos)
                                    }
                                    exoPlayer.prepare()
                                    exoPlayer.playWhenReady = !isAppBackgrounded
                                }.onFailure { err ->
                                    Log.w("PlayerScreen", "Default audio fallback failed", err)
                                }
                            }
                        }
                        seekToastText = "Audio track unsupported on this device — switched to default audio"
                        seekToastTick++
                        return
                    }

                    if (request.isLive && !triedTsFallback) {
                        val fallbackUrl = request.fallbackStreamUrl.takeIf { it.isNotBlank() && it != request.streamUrl }
                            ?: when {
                                request.streamUrl.substringBefore('?').endsWith(".ts", ignoreCase = true) ->
                                    request.streamUrl.substringBefore('?').dropLast(3) + ".m3u8"
                                request.streamUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ->
                                    request.streamUrl.substringBefore('?').dropLast(5) + ".ts"
                                else -> null
                            }
                        if (!fallbackUrl.isNullOrBlank()) {
                            triedTsFallback = true
                            playbackError = null
                            isBuffering = true
                            mainHandler.post {
                                if (!isPlayerDisposed) {
                                    runCatching { Media3LivePlayback.play(exoPlayer, fallbackUrl, request.title) }
                                }
                            }
                            return
                        }
                    }
                    if (!request.isLive && scheduleVodFallback("playback error")) {
                        return
                    }
                    playbackError = VodPlaybackHelpers.formatPlaybackError(error)
                    isBuffering = false
                    controlsVisible = true
                }.onFailure { err ->
                    Log.e("PlayerScreen", "onPlayerError handler failed", err)
                    playbackError = VodPlaybackHelpers.formatPlaybackError(error)
                    isBuffering = false
                    controlsVisible = true
                }
            }
        }
        exoPlayer.addListener(listener)
        // Immediately synchronize current state so already-playing shared live streams never show a stuck spinner
        isPlaying = exoPlayer.isPlaying
        isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING && !exoPlayer.isPlaying
        onDispose {
            isPlayerDisposed = true
            mainHandler.removeCallbacksAndMessages(null)
            if (!request.isLive && !launchedNext) {
                runCatching {
                    onSaveProgress(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                }.onFailure { err ->
                    Log.w("PlayerScreen", "Saving playback progress on dispose failed", err)
                }
            }
            runCatching { exoPlayer.removeListener(listener) }
            if (!useSharedLiveSession) {
                runCatching { exoPlayer.release() }
            }
        }
    }

    val inSkipIntroWindow = !request.isLive &&
        request.mediaType == "series" &&
        kaiSettings.showSkipIntroButton &&
        !skipIntroDismissed &&
        !showTracksDrawer &&
        playbackError == null &&
        currentPositionMs in 5_000L..270_000L

    // Reset auto-hide timer if the viewer rewinds back to the very start of the episode
    LaunchedEffect(currentPositionMs < 4_000L) {
        if (currentPositionMs < 4_000L && skipIntroTimedOut) {
            skipIntroTimedOut = false
        }
    }

    val showSkipIntroNow = inSkipIntroWindow && !skipIntroTimedOut

    // Timed auto-hide for the floating Skip Intro button (counts only while actively playing)
    LaunchedEffect(
        inSkipIntroWindow,
        skipIntroTimedOut,
        isPlaying,
        kaiSettings.skipIntroDisplaySeconds,
        playbackKey
    ) {
        val displaySec = kaiSettings.skipIntroDisplaySeconds
        if (inSkipIntroWindow && !skipIntroTimedOut && isPlaying && displaySec > 0) {
            delay(displaySec * 1_000L)
            skipIntroTimedOut = true
            isSkipIntroFocused = false
        }
    }

    LaunchedEffect(showSkipIntroNow) {
        if (!showSkipIntroNow) {
            isSkipIntroFocused = false
        }
    }

    LaunchedEffect(showUpNextCard, upNextDismissed) {
        if (!showUpNextCard || upNextDismissed) {
            isUpNextFocused = false
        }
    }

    // Explicit TV focus routing
    LaunchedEffect(
        controlsVisible,
        playbackError,
        showUpNextCard,
        playbackEnded,
        showTracksDrawer,
        showInfoOverlay,
        showSkipIntroNow
    ) {
        if (playbackError != null) {
            delay(80L)
            runCatching { errorBackFocusRequester.requestFocus() }
        } else if (showInfoOverlay) {
            delay(80L)
            runCatching { infoCloseFocusRequester.requestFocus() }
        } else if (showTracksDrawer) {
            delay(80L)
            runCatching { tracksCloseFocusRequester.requestFocus() }
        } else if (showUpNextCard && nextEpisode != null && !upNextDismissed && playbackEnded) {
            delay(80L)
            runCatching { upNextPlayFocusRequester.requestFocus() }
        } else if (controlsVisible) {
            delay(65L)
            runCatching { playPauseFocusRequester.requestFocus() }
        } else if (isTv && showSkipIntroNow) {
            hasHudFocus = false
            isSeekbarFocused = false
            delay(65L)
            runCatching { skipIntroFocusRequester.requestFocus() }
        } else {
            hasHudFocus = false
            isSeekbarFocused = false
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    // Clear brief seek toast indicator
    LaunchedEffect(seekToastTick) {
        if (seekToastText != null) {
            delay(1_100L)
            seekToastText = null
        }
    }

    // Auto-hide the unified HUD while playing (never auto-hide while paused, tracks drawer, or info panel open!)
    LaunchedEffect(
        controlsVisible,
        isPlaying,
        isScrubbing,
        lastInteractionTick,
        playbackError,
        playbackEnded,
        showTracksDrawer,
        showInfoOverlay,
        kaiSettings.hudAutoHideSeconds
    ) {
        if (controlsVisible && isPlaying && !isScrubbing && !showTracksDrawer && !showInfoOverlay && playbackError == null && !playbackEnded) {
            delay(kaiSettings.hudAutoHideSeconds * 1_000L)
            controlsVisible = false
        }
    }

    // Collect live Media3 decoder & HTTP response Content-Length telemetry for VOD Stats for Nerds
    DisposableEffect(exoPlayer, request.isLive) {
        if (!request.isLive) {
            val analyticsListener = object : AnalyticsListener {
                override fun onVideoDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long
                ) {
                    if (decoderName.isNotBlank()) {
                        vodVideoDecoderName = decoderName
                    }
                }

                override fun onLoadCompleted(
                    eventTime: AnalyticsListener.EventTime,
                    loadEventInfo: LoadEventInfo,
                    mediaLoadData: MediaLoadData
                ) {
                    if (isPlayerDisposed) return
                    runCatching {
                        val uriStr = runCatching { loadEventInfo.uri?.toString() }.getOrNull()
                        val headers = loadEventInfo.responseHeaders ?: emptyMap()
                        val parsedLen = runCatching { parseContentLengthFromHeaders(headers) }.getOrNull()
                        if (parsedLen != null) {
                            vodTotalContentBytes = parsedLen
                        }
                        val rawVideoLen = runCatching {
                            VodNoticeClipDetector.parseRawVideoContentLength(headers, uriStr)
                        }.getOrNull()
                        if (rawVideoLen != null) {
                            vodRawMediaContentBytes = rawVideoLen
                        }
                        if (!request.isLive &&
                            fallbackController.hasNextCandidate &&
                            noticeFallbackTriggeredForIndex != fallbackController.currentIndex
                        ) {
                            val noticeReason = runCatching {
                                val activeCand = fallbackController.currentCandidate
                                val expectedBytes = activeCand?.videoSizeBytes ?: activeCand?.let {
                                    parseFileSizeBytesFromText("${it.displayName} ${it.detailText}")
                                }
                                val vFmt = exoPlayer.videoFormat
                                val vFps = vFmt?.frameRate?.takeIf { it > 0f }
                                val vBitrate = listOf(
                                    vFmt?.bitrate ?: Format.NO_VALUE,
                                    vFmt?.averageBitrate ?: Format.NO_VALUE,
                                    vFmt?.peakBitrate ?: Format.NO_VALUE
                                ).firstOrNull { it > 0 }?.toLong()
                                VodNoticeClipDetector.detectNoticeFromNetworkResponse(
                                    resolvedUri = uriStr,
                                    responseHeaders = headers
                                ) ?: VodNoticeClipDetector.detectNoticeFromPlaybackProfile(
                                    mediaType = request.mediaType,
                                    durationMs = exoPlayer.duration,
                                    expectedSizeBytes = expectedBytes,
                                    actualContentBytes = rawVideoLen ?: vodRawMediaContentBytes ?: parsedLen ?: vodTotalContentBytes,
                                    hasVideoTrack = vFmt != null,
                                    audioTrackCount = if (audioTracks.isNotEmpty()) audioTracks.size else null,
                                    videoFrameRate = vFps,
                                    videoBitrateBps = vBitrate
                                )
                            }.getOrNull()
                            if (noticeReason != null) {
                                noticeFallbackTriggeredForIndex = fallbackController.currentIndex
                                scheduleVodFallback(noticeReason)
                            }
                        }
                    }.onFailure { err ->
                        Log.w("PlayerScreen", "onLoadCompleted telemetry error", err)
                    }
                }
            }
            exoPlayer.addAnalyticsListener(analyticsListener)
            onDispose {
                runCatching { exoPlayer.removeAnalyticsListener(analyticsListener) }
            }
        } else {
            onDispose {}
        }
    }

    val captureVodNerdStats: () -> VodNerdStats = captureStats@{
        if (isPlayerDisposed) return@captureStats VodNerdStats()
        runCatching {
            val vFmt = exoPlayer.videoFormat
            val aFmt = exoPlayer.audioFormat
            val vSize = exoPlayer.videoSize
            val counters = exoPlayer.videoDecoderCounters
            counters?.ensureUpdated()

        val activeCand = fallbackController.candidates.getOrNull(fallbackController.currentIndex)
        val candSizeBytes = activeCand?.let {
            parseFileSizeBytesFromText("${it.displayName} ${it.detailText}")
        }
        val effectiveSizeBytes = vodTotalContentBytes ?: candSizeBytes

        val rawVideoBitrate = listOf(
            vFmt?.bitrate ?: Format.NO_VALUE,
            vFmt?.averageBitrate ?: Format.NO_VALUE,
            vFmt?.peakBitrate ?: Format.NO_VALUE
        ).firstOrNull { it > 0 }?.toLong() ?: 0L

        val rawAudioBitrate = listOf(
            aFmt?.bitrate ?: Format.NO_VALUE,
            aFmt?.averageBitrate ?: Format.NO_VALUE,
            aFmt?.peakBitrate ?: Format.NO_VALUE
        ).firstOrNull { it > 0 }?.toLong() ?: 0L

        val durMs = exoPlayer.duration.coerceAtLeast(0L).takeIf { it > 0L } ?: durationMs
        val (effectiveVideoBitrate, isBitrateEst) = resolveEffectiveVideoBitrate(
            formatBitrateBps = rawVideoBitrate,
            totalContentBytes = effectiveSizeBytes,
            durationMs = durMs,
            audioBitrateBps = rawAudioBitrate
        )

        val videoCodecStr = buildList {
            val baseCodec = when {
                vFmt?.sampleMimeType?.contains("hevc", ignoreCase = true) == true ||
                    vFmt?.codecs?.startsWith("hev", ignoreCase = true) == true ||
                    vFmt?.codecs?.startsWith("hvc", ignoreCase = true) == true -> "HEVC (H.265)"
                vFmt?.sampleMimeType?.contains("av01", ignoreCase = true) == true ||
                    vFmt?.codecs?.startsWith("av01", ignoreCase = true) == true -> "AV1"
                vFmt?.sampleMimeType?.contains("avc", ignoreCase = true) == true ||
                    vFmt?.codecs?.startsWith("avc", ignoreCase = true) == true -> "H.264 (AVC)"
                vFmt?.sampleMimeType?.contains("vp9", ignoreCase = true) == true -> "VP9"
                vFmt?.sampleMimeType?.contains("dolby-vision", ignoreCase = true) == true -> "Dolby Vision"
                else -> vodTechnicalBadges.videoCodecLabel
            }
            if (!baseCodec.isNullOrBlank()) add(baseCodec)

            val transfer = vFmt?.colorInfo?.colorTransfer
            val colorLabel = when {
                vFmt?.sampleMimeType?.contains("dolby-vision", ignoreCase = true) == true ||
                    vFmt?.codecs?.startsWith("dvhe", ignoreCase = true) == true ||
                    vFmt?.codecs?.startsWith("dvh1", ignoreCase = true) == true -> "Dolby Vision"
                transfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
                transfer == C.COLOR_TRANSFER_HLG -> "HLG"
                vodTechnicalBadges.hdrBadge != null -> vodTechnicalBadges.hdrBadge
                vFmt != null -> "SDR"
                else -> null
            }
            if (!colorLabel.isNullOrBlank() && none { it.equals(colorLabel, ignoreCase = true) }) {
                add(colorLabel)
            }
        }.joinToString(" • ")

        val audioCodecStr = if (aFmt != null) {
            AudioTrackSafety.formatAudioCodecLabel(
                sampleMimeType = aFmt.sampleMimeType,
                codecs = aFmt.codecs
            ).ifBlank { vodTechnicalBadges.audioTrackLabel.orEmpty() }
        } else {
            vodTechnicalBadges.audioTrackLabel.orEmpty()
        }

        val widthPx = (vFmt?.width?.takeIf { it > 0 } ?: vSize.width).coerceAtLeast(0)
        val heightPx = (vFmt?.height?.takeIf { it > 0 } ?: vSize.height).coerceAtLeast(0)
        val fps = vFmt?.frameRate?.takeIf { it > 0f && it != Format.NO_VALUE.toFloat() } ?: 0f
        val bufferAhead = (exoPlayer.bufferedPosition - exoPlayer.currentPosition).coerceAtLeast(0L)
        val meterEstimateMbps = vodBandwidthMeter?.bitrateEstimate
            ?.takeIf { it > 0L }
            ?.let { it / 1_000_000.0 }
            ?: 0.0
        val effectiveNetworkMbps = vodLiveTransferMbps.takeIf { it > 0.0 } ?: meterEstimateMbps

        VodNerdStats(
            videoBitrateBps = effectiveVideoBitrate,
            videoBitrateIsEstimated = isBitrateEst,
            audioBitrateBps = rawAudioBitrate,
            resolutionWidth = widthPx,
            resolutionHeight = heightPx,
            frameRateFps = fps,
            videoCodecDetail = videoCodecStr,
            videoDecoderName = vodVideoDecoderName,
            audioCodecDetail = audioCodecStr,
            audioSampleRateHz = aFmt?.sampleRate?.takeIf { it > 0 } ?: 0,
            audioChannelCount = aFmt?.channelCount?.takeIf { it > 0 } ?: 0,
            bufferAheadMs = bufferAhead,
            droppedFrames = counters?.droppedBufferCount ?: 0,
            renderedFrames = counters?.renderedOutputBufferCount ?: 0,
            networkSpeedMbps = effectiveNetworkMbps,
            fileSizeBytes = effectiveSizeBytes,
            playbackSpeed = playbackSpeed
        )
        }.onFailure { err ->
            Log.w("PlayerScreen", "captureVodNerdStats error", err)
        }.getOrElse { VodNerdStats() }
    }

    // Refresh Nerd Stats immediately upon opening the Info panel
    LaunchedEffect(showInfoOverlay, playbackKey) {
        if (showInfoOverlay && !request.isLive) {
            vodNerdStats = captureVodNerdStats()
        }
    }

    // Pause playback immediately on ON_PAUSE/ON_STOP when the user hits Home or backgrounds the app,
    // observing the host Activity lifecycle directly (matching Live TV) as well as the NavBackStackEntry.
    val navLifecycleOwner = LocalLifecycleOwner.current
    val activityLifecycleOwner = remember(context) {
        context.findActivity() as? androidx.lifecycle.LifecycleOwner
    }
    DisposableEffect(navLifecycleOwner, activityLifecycleOwner, exoPlayer, request.isLive, useSharedLiveSession) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isAppBackgrounded = true
                    if (!useSharedLiveSession) {
                        runCatching {
                            if (!request.isLive && !progressSavedForBackground) {
                                val dur = exoPlayer.duration.coerceAtLeast(0L)
                                if (dur > 0L) {
                                    onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), dur)
                                }
                                progressSavedForBackground = true
                            }
                            exoPlayer.playWhenReady = false
                            exoPlayer.pause()
                            isPlaying = false
                        }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    isAppBackgrounded = false
                    progressSavedForBackground = false
                }
                else -> Unit
            }
        }
        val owners = listOfNotNull(activityLifecycleOwner, navLifecycleOwner).distinct()
        owners.forEach { it.lifecycle.addObserver(observer) }
        onDispose {
            owners.forEach { it.lifecycle.removeObserver(observer) }
        }
    }

    // Sync timeline position, self-heal buffering/playing flags, save progress, and monitor Up Next window
    LaunchedEffect(exoPlayer, playbackKey, nextEpisode) {
        var tick = 0
        while (true) {
            delay(400L)
            tick++
            val playingNow = exoPlayer.isPlaying
            val bufferingNow = exoPlayer.playbackState == Player.STATE_BUFFERING && !playingNow
            if (isPlaying != playingNow) isPlaying = playingNow
            if (isBuffering != bufferingNow) isBuffering = bufferingNow

            val dur = exoPlayer.duration.coerceAtLeast(0L)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            if (dur > 0L) durationMs = dur
            bufferedPositionMs = buf
            if (!isScrubbing) currentPositionMs = pos

            if (!request.isLive) {
                if (showInfoOverlay && tick % 2 == 0) {
                    vodNerdStats = captureVodNerdStats()
                }
                if (tick % 20 == 0 && exoPlayer.isPlaying && dur > 0L) {
                    onSaveProgress(pos, dur)
                }
                // Sustained buffering watchdog with stability guard
                if (playbackError == null && !playbackEnded) {
                    val (updatedFallback, shouldFallback) = fallbackController.onPlaybackTick(
                        nowMs = System.currentTimeMillis(),
                        deltaMs = 400L,
                        isPlaying = playingNow,
                        isBuffering = bufferingNow,
                        sustainedBufferingThresholdSec = autoPlayConfig.sustainedBufferingFallbackSec
                    )
                    fallbackController = updatedFallback
                    if (shouldFallback) {
                        scheduleVodFallback("sustained buffering")
                    }

                    // Smart Dolby Vision -> hardware 4K HDR10 auto-fallback when DV decoder drops heavy frames
                    if (!forceHdr10Fallback &&
                        !isExitingVod &&
                        kaiSettings.dolbyVisionMode == DolbyVisionMode.AUTO
                    ) {
                        val counters = exoPlayer.videoDecoderCounters
                        if (counters != null) {
                            counters.ensureUpdated()
                            val vFmt = exoPlayer.videoFormat
                            val activeCand = fallbackController.candidates.getOrNull(fallbackController.currentIndex)
                            val metaHint = "${request.selectionExplanation} ${activeCand?.displayName.orEmpty()} ${activeCand?.detailText.orEmpty()}"
                            val isDvActive = VodDecoderAndBufferPolicy.isUsingDolbyVisionDecoder(
                                decoderName = vodVideoDecoderName,
                                videoMimeType = vFmt?.sampleMimeType
                            )
                            val hasHdr10Layer = VodDecoderAndBufferPolicy.hasHdr10BaseLayer(
                                videoCodecs = vFmt?.codecs,
                                streamMetadataHint = metaHint
                            )
                            val shouldSwitchToHdr10 = dvFrameDropWatchdog.onSample(
                                deltaMs = 400L,
                                isPlaying = playingNow,
                                bufferedAheadMs = (buf - pos).coerceAtLeast(0L),
                                renderedFramesTotal = counters.renderedOutputBufferCount,
                                droppedFramesTotal = counters.droppedBufferCount,
                                isDolbyVisionActive = isDvActive,
                                hasHdr10BaseLayer = hasHdr10Layer
                            )
                            if (shouldSwitchToHdr10) {
                                hdr10ResumeOverrideMs = pos
                                vodVideoDecoderName = ""
                                seekToastText = context.getString(R.string.dolby_vision_switched_hdr10_toast)
                                seekToastTick++
                                forceHdr10Fallback = true
                            }
                        }
                    }
                }
                if (nextEpisode != null && dur > 45_000L && !upNextDismissed) {
                    val remainingMs = dur - pos
                    if (remainingMs in 1L..25_000L && nextResolution == null && !isResolvingNext) {
                        isResolvingNext = true
                        launch {
                            nextResolution = resolveNextEpisode(request)
                            isResolvingNext = false
                        }
                    }
                    if (remainingMs in 1L..12_000L && !showUpNextCard) {
                        showUpNextCard = true
                    }
                }
            }
        }
    }

    // Pre-resolve when Up Next appears
    LaunchedEffect(showUpNextCard, playbackKey) {
        if (showUpNextCard && nextEpisode != null && nextResolution == null && !isResolvingNext) {
            isResolvingNext = true
            nextResolution = resolveNextEpisode(request)
            isResolvingNext = false
        }
    }

    // Countdown timer for Auto-Play Next Episode
    LaunchedEffect(showUpNextCard, autoPlayNextEnabled, upNextDismissed, playbackEnded, playbackKey, kaiSettings.upNextCountdownSec) {
        if (showUpNextCard && autoPlayNextEnabled && !upNextDismissed && nextEpisode != null && !launchedNext) {
            upNextCountdownSec = if (playbackEnded) 5 else kaiSettings.upNextCountdownSec
            while (upNextCountdownSec > 0 && showUpNextCard && autoPlayNextEnabled && !upNextDismissed) {
                delay(1_000L)
                upNextCountdownSec--
            }
            if (upNextCountdownSec <= 0 && showUpNextCard && autoPlayNextEnabled && !upNextDismissed && !launchedNext) {
                triggerNextEpisode()
            }
        }
    }

    // Cleanly detach and hide the video SurfaceView BEFORE navigating back so Dolby Vision / HDR
    // hardware surfaces on Google TV never leave a frozen movie frame stuck on screen.
    val exitPlayerCleanly: () -> Unit = {
        if (!exitedOnEnd) {
            exitedOnEnd = true
            if (!request.isLive) {
                runCatching {
                    onSaveProgress(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                }
                isExitingVod = true
                runCatching { exoPlayer.volume = 0f }
                runCatching { exoPlayer.playWhenReady = false }
                runCatching { exoPlayer.pause() }
                runCatching { exoPlayer.clearVideoSurface() }
                runCatching {
                    playerViewHolder[0]?.let { pv ->
                        pv.player = null
                        pv.visibility = View.GONE
                    }
                    playerViewHolder[0] = null
                }
                runCatching { exoPlayer.stop() }
            }
            onBack()
        }
    }

    // Automatically return to the Movie/Series Detail screen when playback finishes with no Auto-Play Next
    LaunchedEffect(
        playbackEnded,
        autoPlayNextEnabled,
        nextEpisode,
        upNextDismissed,
        playbackError,
        launchedNext,
        playbackKey
    ) {
        val shouldAutoExit = playbackEnded &&
            !request.isLive &&
            playbackError == null &&
            !launchedNext &&
            !exitedOnEnd &&
            (nextEpisode == null || !autoPlayNextEnabled || upNextDismissed)
        if (shouldAutoExit) {
            exitPlayerCleanly()
        }
    }

    // Back key: close info / mini-guide / settings drawer -> hide HUD if playing on TV -> save & exit player
    BackHandler {
        when {
            showInfoOverlay -> {
                showInfoOverlay = false
                bumpControlsTimer()
            }
            showLiveGuideDrawer -> {
                showLiveGuideDrawer = false
                runCatching { rootFocusRequester.requestFocus() }
            }
            showTracksDrawer -> {
                showTracksDrawer = false
                bumpControlsTimer()
            }
            isTv && controlsVisible && isPlaying && playbackError == null && !playbackEnded -> {
                controlsVisible = false
            }
            isTv && showSkipIntroNow && !controlsVisible -> {
                skipIntroDismissed = true
                isSkipIntroFocused = false
                runCatching { rootFocusRequester.requestFocus() }
            }
            else -> {
                exitPlayerCleanly()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    if (showTracksDrawer || showLiveGuideDrawer || showInfoOverlay) {
                        // Let open side drawers and info sheet handle all D-pad & OK keys natively
                        return@onPreviewKeyEvent false
                    }
                    // Numeric remote channel entry (0-9) during Live TV
                    if (request.isLive && liveChannels.isNotEmpty() && onSwitchLiveChannel != null) {
                        val digit = when (keyEvent.key) {
                            Key.Zero, Key.NumPad0 -> "0"
                            Key.One, Key.NumPad1 -> "1"
                            Key.Two, Key.NumPad2 -> "2"
                            Key.Three, Key.NumPad3 -> "3"
                            Key.Four, Key.NumPad4 -> "4"
                            Key.Five, Key.NumPad5 -> "5"
                            Key.Six, Key.NumPad6 -> "6"
                            Key.Seven, Key.NumPad7 -> "7"
                            Key.Eight, Key.NumPad8 -> "8"
                            Key.Nine, Key.NumPad9 -> "9"
                            else -> null
                        }
                        if (digit != null) {
                            if (numberInputBuffer.length < 4) {
                                numberInputBuffer += digit
                            }
                            return@onPreviewKeyEvent true
                        }
                    }
                    when (keyEvent.key) {
                        Key.ChannelUp, Key.PageUp -> {
                            if (request.isLive && liveChannels.size > 1 && onSwitchLiveChannel != null) {
                                zapChannelByOffset(1)
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.ChannelDown, Key.PageDown -> {
                            if (request.isLive && liveChannels.size > 1 && onSwitchLiveChannel != null) {
                                zapChannelByOffset(-1)
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.Guide -> {
                            if (request.isLive && liveChannels.isNotEmpty()) {
                                controlsVisible = false
                                showLiveGuideDrawer = true
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.MediaPlayPause, Key.Spacebar -> {
                            if (playbackError == null) {
                                togglePlayPause()
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.MediaPlay -> {
                            if (playbackError == null) {
                                if (playbackEnded) {
                                    exoPlayer.seekTo(0L)
                                    playbackEnded = false
                                }
                                exoPlayer.play()
                                isPlaying = true
                                bumpControlsTimer()
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.MediaPause -> {
                            if (playbackError == null) {
                                exoPlayer.pause()
                                isPlaying = false
                                bumpControlsTimer()
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.MediaFastForward -> {
                            if (playbackError == null && !request.isLive) {
                                seekRelative(seekStepMs, "+${kaiSettings.seekStepSeconds}s", true)
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.MediaRewind -> {
                            if (playbackError == null && !request.isLive) {
                                seekRelative(-seekStepMs, "-${kaiSettings.seekStepSeconds}s", true)
                                return@onPreviewKeyEvent true
                            }
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (playbackError != null) return@onPreviewKeyEvent false
                            // Ignore stray key-repeat right as fullscreen opens from the TV guide
                            if (request.isLive && System.currentTimeMillis() - openedAtMs < 260L) {
                                return@onPreviewKeyEvent true
                            }
                            // Let floating Skip Intro / Up Next action pills handle OK/Enter directly!
                            if (isSkipIntroFocused || isUpNextFocused) {
                                return@onPreviewKeyEvent false
                            }
                            if (!controlsVisible) {
                                if (request.isLive) {
                                    bumpControlsTimer()
                                } else {
                                    togglePlayPause()
                                }
                                return@onPreviewKeyEvent true
                            }
                            if (isSeekbarFocused && !request.isLive) {
                                togglePlayPause()
                                return@onPreviewKeyEvent true
                            }
                            if (!hasHudFocus) {
                                togglePlayPause()
                                runCatching { playPauseFocusRequester.requestFocus() }
                                return@onPreviewKeyEvent true
                            }
                            lastInteractionTick++
                            return@onPreviewKeyEvent false
                        }
                        Key.DirectionLeft -> {
                            if (playbackError != null) return@onPreviewKeyEvent false
                            if (!controlsVisible) {
                                if (!request.isLive) {
                                    seekRelative(-seekStepMs, "-${kaiSettings.seekStepSeconds}s", true)
                                } else if (liveChannels.isNotEmpty()) {
                                    // TiviMate signature shortcut: D-pad Left opens the translucent TV Mini-Guide!
                                    showLiveGuideDrawer = true
                                } else {
                                    bumpControlsTimer()
                                }
                                return@onPreviewKeyEvent true
                            }
                            if (isSeekbarFocused && !request.isLive) {
                                val now = System.currentTimeMillis()
                                consecutiveScrubSteps = if (now - lastScrubKeyAtMs < 550L) consecutiveScrubSteps + 1 else 1
                                lastScrubKeyAtMs = now
                                val stepSec = when {
                                    consecutiveScrubSteps >= 14 -> 60
                                    consecutiveScrubSteps >= 7 -> 30
                                    consecutiveScrubSteps >= 3 -> 15
                                    else -> 10
                                }
                                seekRelative(-(stepSec * 1_000L), "-${stepSec}s", true)
                                return@onPreviewKeyEvent true
                            }
                            lastInteractionTick++
                            return@onPreviewKeyEvent false
                        }
                        Key.DirectionRight -> {
                            if (playbackError != null) return@onPreviewKeyEvent false
                            if (!controlsVisible) {
                                if (!request.isLive) {
                                    seekRelative(seekStepMs, "+${kaiSettings.seekStepSeconds}s", true)
                                } else {
                                    bumpControlsTimer()
                                }
                                return@onPreviewKeyEvent true
                            }
                            if (isSeekbarFocused && !request.isLive) {
                                val now = System.currentTimeMillis()
                                consecutiveScrubSteps = if (now - lastScrubKeyAtMs < 550L) consecutiveScrubSteps + 1 else 1
                                lastScrubKeyAtMs = now
                                val stepSec = when {
                                    consecutiveScrubSteps >= 14 -> 60
                                    consecutiveScrubSteps >= 7 -> 30
                                    consecutiveScrubSteps >= 3 -> 15
                                    else -> 10
                                }
                                seekRelative(stepSec * 1_000L, "+${stepSec}s", true)
                                return@onPreviewKeyEvent true
                            }
                            lastInteractionTick++
                            return@onPreviewKeyEvent false
                        }
                        Key.DirectionUp -> {
                            if (playbackError != null) return@onPreviewKeyEvent false
                            if (!controlsVisible) {
                                if (request.isLive && liveChannels.size > 1 && onSwitchLiveChannel != null) {
                                    zapChannelByOffset(1)
                                } else {
                                    bumpControlsTimer()
                                }
                                return@onPreviewKeyEvent true
                            }
                            lastInteractionTick++
                            return@onPreviewKeyEvent false
                        }
                        Key.DirectionDown -> {
                            if (playbackError != null) return@onPreviewKeyEvent false
                            if (!controlsVisible) {
                                if (request.isLive && liveChannels.size > 1 && onSwitchLiveChannel != null) {
                                    zapChannelByOffset(-1)
                                } else {
                                    bumpControlsTimer()
                                }
                                return@onPreviewKeyEvent true
                            }
                            lastInteractionTick++
                            return@onPreviewKeyEvent false
                        }
                        else -> Unit
                    }
                }
                false
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    if (showInfoOverlay) {
                        showInfoOverlay = false
                        bumpControlsTimer()
                    } else if (showLiveGuideDrawer) {
                        showLiveGuideDrawer = false
                    } else if (showTracksDrawer) {
                        showTracksDrawer = false
                        bumpControlsTimer()
                    } else if (controlsVisible) {
                        if (isPlaying && playbackError == null && !playbackEnded) {
                            controlsVisible = false
                        }
                    } else {
                        bumpControlsTimer()
                    }
                }
            }
            .testTag("player_screen")
    ) {
        // Native Media3 video surface + custom Kai subtitle styling
        if (!isExitingVod) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        isFocusable = false
                        isFocusableInTouchMode = false
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        if (useSharedLiveSession) {
                            livePlaybackSession?.attachView(this, LivePlaybackSession.SurfaceOwner.FULLSCREEN)
                        } else {
                            player = exoPlayer
                        }
                        playerViewHolder[0] = this
                    }
                },
                update = { view ->
                    runCatching {
                        playerViewHolder[0] = view
                        if (useSharedLiveSession) {
                            livePlaybackSession?.attachView(view, LivePlaybackSession.SurfaceOwner.FULLSCREEN)
                        } else if (!isPlayerDisposed && view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                        view.useController = false
                        view.resizeMode = resizeMode
                        view.subtitleView?.apply {
                            setApplyEmbeddedStyles(false)
                            setApplyEmbeddedFontSizes(false)
                            setFixedTextSize(
                                TypedValue.COMPLEX_UNIT_SP,
                                kaiSettings.subtitleFontSizeSp.coerceIn(10f, 48f)
                            )
                            setStyle(
                                CaptionStyleCompat(
                                    kaiSettings.subtitleColorPreset.argb,
                                    kaiSettings.subtitleBackgroundStyle.bgArgb,
                                    android.graphics.Color.TRANSPARENT,
                                    kaiSettings.subtitleBackgroundStyle.edgeType,
                                    android.graphics.Color.BLACK,
                                    Typeface.DEFAULT_BOLD
                                )
                            )
                        }
                    }.onFailure { err ->
                        Log.w("PlayerScreen", "PlayerView update failed", err)
                    }
                },
                onRelease = { view ->
                    if (playerViewHolder[0] === view) {
                        playerViewHolder[0] = null
                    }
                    if (useSharedLiveSession) {
                        livePlaybackSession?.detachView(view, LivePlaybackSession.SurfaceOwner.FULLSCREEN)
                    } else {
                        runCatching { view.player = null }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isBuffering && playbackError == null) {
            CircularProgressIndicator(
                color = colors.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Brief visual toast when seeking or changing speed
        AnimatedVisibility(
            visible = seekToastText != null && playbackError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 86.dp)
        ) {
            seekToastText?.let { label ->
                Surface(
                    color = colors.background.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, colors.primary)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (playbackError != null) {
            Surface(
                color = colors.background.copy(alpha = 0.94f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, colors.error.copy(alpha = 0.7f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 480.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Playback Error",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.error
                    )
                    Text(
                        text = playbackError!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!request.isLive) {
                            val activeCand = fallbackController.currentCandidate
                            val targetUrl = activeCand?.streamUrl?.takeIf { it.isNotBlank() } ?: request.streamUrl
                            val targetHeaders = activeCand?.requestHeaders ?: request.requestHeaders
                            TvActionPill(
                                text = "External Player",
                                icon = Icons.AutoMirrored.Filled.OpenInNew,
                                primary = true,
                                onClick = {
                                    VodPlaybackHelpers.launchExternalPlayer(
                                        context = context,
                                        streamUrl = targetUrl,
                                        title = request.title,
                                        requestHeaders = targetHeaders
                                    )
                                },
                                modifier = Modifier
                                    .focusRequester(errorBackFocusRequester)
                                    .testTag("player_error_external_button")
                            )
                        }
                        TvActionPill(
                            text = "Go Back",
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            primary = request.isLive,
                            onClick = exitPlayerCleanly,
                            modifier = Modifier
                                .then(if (request.isLive) Modifier.focusRequester(errorBackFocusRequester) else Modifier)
                                .testTag("player_error_back_button")
                        )
                    }
                }
            }
        }

        // Unified Auto-Hiding Cinema Overlay
        AnimatedVisibility(
            visible = controlsVisible && playbackError == null && !showTracksDrawer && !showLiveGuideDrawer && !showInfoOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            if (!request.isLive) {
                VodPlayerHudOverlay(
                    request = request,
                    isPlaying = isPlaying,
                    currentPositionMs = currentPositionMs,
                    bufferedPositionMs = bufferedPositionMs,
                    durationMs = durationMs,
                    isScrubbing = isScrubbing,
                    scrubPositionMs = scrubPositionMs,
                    isSeekbarFocused = isSeekbarFocused,
                    technicalBadges = vodTechnicalBadges,
                    nextEpisode = nextEpisode,
                    isResolvingNext = isResolvingNext,
                    playPauseFocusRequester = playPauseFocusRequester,
                    seekbarFocusRequester = seekbarFocusRequester,
                    onBack = exitPlayerCleanly,
                    onStartOver = {
                        exoPlayer.seekTo(0L)
                        currentPositionMs = 0L
                        playbackEnded = false
                        exoPlayer.play()
                        isPlaying = true
                        seekToastText = "Started Over"
                        seekToastTick++
                        bumpControlsTimer()
                    },
                    onTogglePlayPause = togglePlayPause,
                    onPlayNext = {
                        bumpControlsTimer()
                        triggerNextEpisode()
                    },
                    onOpenSettings = {
                        showTracksDrawer = true
                        bumpControlsTimer()
                    },
                    onToggleInfo = {
                        showInfoOverlay = !showInfoOverlay
                        bumpControlsTimer()
                    },
                    onScrubChange = { newMs ->
                        isScrubbing = true
                        scrubPositionMs = newMs
                        lastInteractionTick++
                    },
                    onScrubFinish = { targetMs ->
                        val clamped = targetMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
                        exoPlayer.seekTo(clamped)
                        currentPositionMs = clamped
                        isScrubbing = false
                        bumpControlsTimer()
                    },
                    onSeekbarFocusChanged = { focused ->
                        isSeekbarFocused = focused
                        if (focused) lastInteractionTick++
                    },
                    onInteraction = { lastInteractionTick++ },
                    modifier = Modifier
                        .fillMaxSize()
                        .onFocusChanged { hasHudFocus = it.hasFocus }
                )
            } else {
                val isFavNow = currentLiveChannel != null && favoriteChannelKeys.contains(currentLiveChannel.channelKey)
                val hasTrackOptions = audioTracks.size > 1 || subtitleTracks.isNotEmpty() || hasSubtitles
                LiveTvPlayerHudOverlay(
                    channel = currentLiveChannel,
                    fallbackTitle = request.title,
                    fallbackSubtitle = request.subtitle,
                    nowMs = liveNowMs,
                    isPlaying = isPlaying,
                    isFavorite = isFavNow,
                    resizeMode = resizeMode,
                    hasPreviousChannel = previousLiveChannel != null && onSwitchLiveChannel != null,
                    canZapChannels = liveChannels.size > 1 && onSwitchLiveChannel != null,
                    showGuideAction = liveChannels.isNotEmpty(),
                    showMultiViewAction = currentLiveChannel != null && onOpenMultiView != null,
                    showFavoriteAction = currentLiveChannel != null && onToggleLiveFavorite != null,
                    showTracksAction = hasTrackOptions,
                    subtitlesEnabled = subtitlesEnabled,
                    technicalBadges = vodTechnicalBadges,
                    playPauseFocusRequester = playPauseFocusRequester,
                    onBack = onBack,
                    onTogglePlayPause = togglePlayPause,
                    onPrevChannel = if (liveChannels.size > 1 && onSwitchLiveChannel != null) {
                        { zapChannelByOffset(-1) }
                    } else {
                        null
                    },
                    onNextChannel = if (liveChannels.size > 1 && onSwitchLiveChannel != null) {
                        { zapChannelByOffset(1) }
                    } else {
                        null
                    },
                    onOpenGuide = if (liveChannels.isNotEmpty()) {
                        {
                            controlsVisible = false
                            showLiveGuideDrawer = true
                        }
                    } else {
                        null
                    },
                    onLastChannel = if (previousLiveChannel != null && onSwitchLiveChannel != null) {
                        {
                            controlsVisible = false
                            showZapBanner = true
                            zapBannerTick++
                            onSwitchLiveChannel(previousLiveChannel)
                        }
                    } else {
                        null
                    },
                    onOpenMultiView = if (currentLiveChannel != null && onOpenMultiView != null) {
                        { onOpenMultiView(currentLiveChannel) }
                    } else {
                        null
                    },
                    onToggleFavorite = if (currentLiveChannel != null && onToggleLiveFavorite != null) {
                        {
                            onToggleLiveFavorite(currentLiveChannel, isFavNow)
                            bumpControlsTimer()
                        }
                    } else {
                        null
                    },
                    onOpenTracks = if (hasTrackOptions) {
                        {
                            showTracksDrawer = true
                            bumpControlsTimer()
                        }
                    } else {
                        null
                    },
                    onCycleAspectRatio = {
                        resizeMode = when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        seekToastText = when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                            else -> "Fit"
                        }
                        seekToastTick++
                        bumpControlsTimer()
                    },
                    recentChannels = recentLiveChannels,
                    channelSnapshots = liveChannelSnapshots,
                    onSelectRecentChannel = if (onSwitchLiveChannel != null) {
                        { selectedChannel ->
                            controlsVisible = false
                            showZapBanner = true
                            zapBannerTick++
                            onSwitchLiveChannel(selectedChannel)
                        }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .onFocusChanged { hasHudFocus = it.hasFocus }
                )
            }
        }

        // TiviMate Live TV Zap Banner (shown briefly when switching channels with HUD hidden)
        AnimatedVisibility(
            visible = request.isLive &&
                showZapBanner &&
                !controlsVisible &&
                !showLiveGuideDrawer &&
                playbackError == null &&
                currentLiveChannel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(horizontal = if (isTv) 36.dp else 16.dp, vertical = 22.dp)
        ) {
            currentLiveChannel?.let { ch ->
                LiveTvZapBanner(channel = ch, nowMs = liveNowMs)
            }
        }

        // Numeric Remote Channel Entry OSD (0-9)
        AnimatedVisibility(
            visible = request.isLive && numberInputBuffer.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(top = 24.dp, end = if (isTv) 36.dp else 18.dp)
        ) {
            val targetNum = numberInputBuffer.toIntOrNull()
            val previewMatch = targetNum?.let { num ->
                liveChannels.firstOrNull { it.channelNumber == num } ?: liveChannels.getOrNull(num - 1)
            }
            ChannelNumberInputOsd(
                digits = numberInputBuffer,
                matchedChannelName = previewMatch?.name
            )
        }

        // In-Player Translucent TiviMate Live TV Mini-Guide Drawer (Left Edge)
        AnimatedVisibility(
            visible = request.isLive && showLiveGuideDrawer && playbackError == null,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
        ) {
            LiveTvMiniGuideDrawer(
                channels = liveChannels,
                currentChannelKey = request.mediaId,
                favoriteKeys = favoriteChannelKeys,
                recentKeys = recentChannelKeys,
                nowMs = liveNowMs,
                onSelectChannel = { selected ->
                    showLiveGuideDrawer = false
                    controlsVisible = false
                    showZapBanner = true
                    zapBannerTick++
                    onSwitchLiveChannel?.invoke(selected)
                },
                onClose = {
                    showLiveGuideDrawer = false
                    runCatching { rootFocusRequester.requestFocus() }
                }
            )
        }

        // Quick Skip Intro Floating Pill (Stremio-Kai inspired)
        AnimatedVisibility(
            visible = showSkipIntroNow && !showInfoOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .safeDrawingPadding()
                .padding(
                    horizontal = if (isTv) 44.dp else 20.dp,
                    vertical = if (controlsVisible && !request.isLive) 156.dp else if (controlsVisible) 114.dp else 28.dp
                )
        ) {
            TvActionPill(
                text = "${stringResource(R.string.skip_intro_button)} (+${kaiSettings.skipIntroSeconds}s)",
                icon = Icons.Default.FastForward,
                primary = true,
                onClick = {
                    val jumpMs = kaiSettings.skipIntroSeconds * 1_000L
                    skipIntroDismissed = true
                    isSkipIntroFocused = false
                    seekRelative(jumpMs, "Skipped Intro (+${kaiSettings.skipIntroSeconds}s)", false)
                    if (!controlsVisible) {
                        runCatching { rootFocusRequester.requestFocus() }
                    }
                },
                modifier = Modifier
                    .focusRequester(skipIntroFocusRequester)
                    .onFocusChanged { isSkipIntroFocused = it.isFocused || it.hasFocus }
                    .testTag("player_skip_intro_button")
            )
        }

        // In-Player Translucent Playback Settings & Audio/Subtitle Track Drawer
        AnimatedVisibility(
            visible = showTracksDrawer && playbackError == null,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
        ) {
            Surface(
                color = if (!request.isLive) HomeObsidianCanvas.copy(alpha = 0.88f) else colors.surface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 390.dp)
                    .fillMaxHeight()
                    .safeDrawingPadding()
                    .testTag("player_tracks_drawer")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!request.isLive) "Playback Settings" else stringResource(R.string.player_tracks_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        TvFocusCircleButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Close settings menu",
                            size = 42.dp,
                            iconSize = 20.dp,
                            defaultContainerColor = Color.White.copy(alpha = 0.14f),
                            onClick = {
                                showTracksDrawer = false
                                bumpControlsTimer()
                            },
                            modifier = Modifier.focusRequester(tracksCloseFocusRequester)
                        )
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (!request.isLive) {
                            item(key = "hdr_playback") {
                                Text(
                                    text = "Playback",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            item(key = "setting_speed") {
                                TrackOptionRow(
                                    label = "Playback Speed",
                                    detail = "${playbackSpeed}x (click to cycle)",
                                    selected = playbackSpeed != 1.0f,
                                    onClick = {
                                        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                        val nextIdx = (speeds.indexOfFirst { it == playbackSpeed } + 1) % speeds.size
                                        val nextSpeed = speeds[nextIdx]
                                        playbackSpeed = nextSpeed
                                        exoPlayer.playbackParameters = PlaybackParameters(nextSpeed)
                                        seekToastText = "Speed ${nextSpeed}x"
                                        seekToastTick++
                                    }
                                )
                            }
                            item(key = "setting_aspect") {
                                val aspectLabel = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                    else -> "Fit"
                                }
                                TrackOptionRow(
                                    label = "Screen Fit",
                                    detail = "$aspectLabel (click to cycle)",
                                    selected = resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FIT,
                                    onClick = {
                                        resizeMode = when (resizeMode) {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                        seekToastText = when (resizeMode) {
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                            else -> "Fit"
                                        }
                                        seekToastTick++
                                    }
                                )
                            }
                            if (request.mediaType == "series") {
                                item(key = "setting_autonext") {
                                    TrackOptionRow(
                                        label = "Auto-Play Next Episode",
                                        detail = if (autoPlayNextEnabled) "Enabled" else "Off",
                                        selected = autoPlayNextEnabled,
                                        onClick = {
                                            onToggleAutoPlayNext(!autoPlayNextEnabled)
                                            seekToastText = if (!autoPlayNextEnabled) "Auto-Next On" else "Auto-Next Off"
                                            seekToastTick++
                                        }
                                    )
                                }
                            }
                            item(key = "setting_external_player") {
                                TrackOptionRow(
                                    label = "Open in External Player",
                                    detail = "Launch VLC, MX Player, Nova, or Kodi",
                                    selected = false,
                                    onClick = {
                                        val activeCand = fallbackController.currentCandidate
                                        val targetUrl = activeCand?.streamUrl?.takeIf { it.isNotBlank() } ?: request.streamUrl
                                        val targetHeaders = activeCand?.requestHeaders ?: request.requestHeaders
                                        exoPlayer.pause()
                                        isPlaying = false
                                        onSaveProgress(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                                        showTracksDrawer = false
                                        VodPlaybackHelpers.launchExternalPlayer(
                                            context = context,
                                            streamUrl = targetUrl,
                                            title = request.title,
                                            requestHeaders = targetHeaders
                                        )
                                    },
                                    modifier = Modifier.testTag("player_settings_external_player")
                                )
                            }
                        }

                        if (audioTracks.isNotEmpty()) {
                            item(key = "hdr_audio") {
                                Text(
                                    text = "Audio Tracks",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(audioTracks, key = { it.id }) { track ->
                                val isPlayable = track.supported && track.id !in failedAudioTrackIds
                                val displayDetail = if (!isPlayable && !track.detail.contains("Unsupported", ignoreCase = true)) {
                                    listOf(track.detail, "Unsupported on this device")
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                } else {
                                    track.detail
                                }
                                TrackOptionRow(
                                    label = track.label,
                                    detail = displayDetail,
                                    selected = track.selected && isPlayable,
                                    supported = isPlayable,
                                    onClick = {
                                        if (!isPlayable) {
                                            val codecInfo = track.codecLabel.ifBlank { track.label }
                                            seekToastText = "$codecInfo isn't supported on this device"
                                            seekToastTick++
                                            return@TrackOptionRow
                                        }
                                        val prevParams = exoPlayer.trackSelectionParameters
                                        pendingAudioSwitch = AudioSwitchSnapshot(
                                            previousParams = prevParams,
                                            targetTrackId = track.id,
                                            targetTrackLabel = track.codecLabel.ifBlank { track.label },
                                            resumePositionMs = exoPlayer.currentPosition.coerceAtLeast(currentPositionMs),
                                            wasPlaying = exoPlayer.playWhenReady,
                                            switchedAtMs = System.currentTimeMillis()
                                        )
                                        recoveredAudioOverrideError = false
                                        exoPlayer.trackSelectionParameters = prevParams
                                            .buildUpon()
                                            .setOverrideForType(
                                                TrackSelectionOverride(
                                                    track.group.mediaTrackGroup,
                                                    listOf(track.trackIndex)
                                                )
                                            )
                                            .build()
                                        seekToastText = "Audio: ${track.label}"
                                        seekToastTick++
                                    }
                                )
                            }
                        }

                        item(key = "hdr_subs") {
                            Text(
                                text = "Subtitles",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.primary,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        item(key = "sub_off") {
                            TrackOptionRow(
                                label = "Off",
                                detail = "Disable subtitles",
                                selected = !subtitlesEnabled,
                                onClick = {
                                    subtitlesEnabled = false
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                        .build()
                                    seekToastText = "Subtitles Off"
                                    seekToastTick++
                                }
                            )
                        }

                        items(subtitleTracks, key = { it.id }) { track ->
                            TrackOptionRow(
                                label = track.label,
                                detail = track.detail,
                                selected = subtitlesEnabled && track.selected,
                                onClick = {
                                    subtitlesEnabled = true
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                        .setOverrideForType(
                                            TrackSelectionOverride(
                                                track.group.mediaTrackGroup,
                                                listOf(track.trackIndex)
                                            )
                                        )
                                        .build()
                                    seekToastText = "Subtitles: ${track.label}"
                                    seekToastTick++
                                }
                            )
                        }
                    }
                }
            }
        }

        // Translucent VOD Media Info Panel (opened via Hulu-style Info button)
        if (!request.isLive) {
            val activeCand = fallbackController.candidates.getOrNull(fallbackController.currentIndex)
            val sourceLabel = listOfNotNull(
                activeCand?.addonName?.takeIf { it.isNotBlank() },
                activeCand?.displayName?.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            VodPlayerInfoPanel(
                visible = showInfoOverlay && playbackError == null && !showTracksDrawer,
                request = request,
                technicalBadges = vodTechnicalBadges,
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                activeSourceLabel = sourceLabel,
                nextEpisode = nextEpisode,
                closeFocusRequester = infoCloseFocusRequester,
                onPlayNext = {
                    showInfoOverlay = false
                    triggerNextEpisode()
                },
                onClose = {
                    showInfoOverlay = false
                    bumpControlsTimer()
                },
                nerdStats = vodNerdStats,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Up Next Episode Overlay Card
        AnimatedVisibility(
            visible = showUpNextCard && nextEpisode != null && !upNextDismissed && !showTracksDrawer && !showInfoOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(
                    horizontal = if (isTv) 44.dp else 20.dp,
                    vertical = if (controlsVisible && !request.isLive) 156.dp else 24.dp
                )
        ) {
            nextEpisode?.let { ep ->
                Surface(
                    color = colors.surface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(2.dp, colors.primary.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .widthIn(min = 280.dp, max = 380.dp)
                        .onFocusChanged { isUpNextFocused = it.hasFocus }
                        .testTag("player_up_next_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = colors.primary,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.up_next_label),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.background,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "S${ep.season ?: 1} • E${ep.episode ?: 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = BroadcastAmber
                            )
                        }
                        Text(
                            text = ep.title?.takeIf { it.isNotBlank() } ?: "Episode ${ep.episode ?: 1}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val statusLine = when {
                            isResolvingNext -> "Finding stream for next episode..."
                            autoPlayNextEnabled -> "Playing automatically in ${upNextCountdownSec}s"
                            else -> "Auto-Next is off — select Play Next to continue"
                        }
                        Text(
                            text = statusLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvActionPill(
                                text = stringResource(R.string.play_next_now),
                                icon = Icons.Default.SkipNext,
                                primary = true,
                                enabled = !launchedNext,
                                onClick = triggerNextEpisode,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(upNextPlayFocusRequester)
                                    .testTag("player_up_next_play_button")
                            )
                            TvActionPill(
                                text = stringResource(R.string.cancel),
                                primary = false,
                                onClick = {
                                    upNextDismissed = true
                                    showUpNextCard = false
                                },
                                modifier = Modifier.testTag("player_up_next_cancel_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    detail: String,
    selected: Boolean,
    supported: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    TvFocusableContainer(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        defaultContainerColor = when {
            !supported -> colors.surfaceVariant.copy(alpha = 0.36f)
            selected -> colors.primary.copy(alpha = 0.18f)
            else -> colors.surfaceVariant.copy(alpha = 0.72f)
        },
        focusedContainerColor = if (supported) colors.primary.copy(alpha = 0.3f) else colors.surfaceVariant.copy(alpha = 0.58f),
        defaultBorderColor = when {
            !supported -> BroadcastAmber.copy(alpha = 0.28f)
            selected -> colors.primary
            else -> Color.White.copy(alpha = 0.1f)
        },
        focusedBorderColor = if (supported) Color.White else BroadcastAmber,
        focusedScale = 1.02f,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (supported) Color.White else Color.White.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (supported) colors.onSurfaceVariant else BroadcastAmber.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!supported) {
                Surface(
                    color = BroadcastAmber.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, BroadcastAmber.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Unsupported",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = BroadcastAmber,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun readableLanguage(code: String?): String {
    if (code.isNullOrBlank() || code == "und") return "Original / Default"
    return try {
        val loc = Locale.forLanguageTag(code)
        loc.displayLanguage.replaceFirstChar { it.uppercase() }.ifBlank { code.uppercase() }
    } catch (_: Exception) {
        code.uppercase()
    }
}

private fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
