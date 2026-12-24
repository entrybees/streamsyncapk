package com.example.ui.screens

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.model.IptvSource
import com.example.data.model.UserProfile
import com.example.data.remote.WebPortalUrlValidator
import com.example.data.settings.IptvUserPrefs
import com.example.data.settings.LiveChannelPreviewStore
import com.example.data.settings.LiveTvViewMode
import com.example.data.settings.LocalKaiSettings
import com.example.data.settings.PlayerAspectMode
import com.example.ui.components.LocalIsTv
import com.example.ui.components.VoiceStatusBanner
import com.example.ui.components.rememberVoiceInputController
import com.example.ui.playback.LivePlaybackSession
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.TiviAccentBlue
import com.example.ui.theme.TiviCellActiveSurface
import com.example.ui.theme.TiviCellSurface
import com.example.ui.theme.TiviDivider
import com.example.ui.theme.TiviFocusInk
import com.example.ui.theme.TiviGuideCanvas
import com.example.ui.theme.TiviMutedText
import com.example.ui.theme.TiviSidebarSurface
import com.example.ui.theme.TiviWhiteFocus
import com.example.ui.viewmodel.IptvCatalogData
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

private const val SOURCE_PREFIX = "SOURCE::"

private data class PlaylistSection(
    val sourceId: String,
    val sourceName: String,
    val groups: List<String>
)

private data class CompactGroupTab(
    val id: String,
    val label: String
)

private fun sourceGroupCategoryId(sourceId: String, groupName: String): String = "$SOURCE_PREFIX$sourceId::$groupName"

internal fun categoryIdForChannel(channel: IptvChannel, isMultiPlaylist: Boolean): String {
    return if (isMultiPlaylist) {
        sourceGroupCategoryId(channel.sourceId, channel.groupTitle)
    } else {
        channel.groupTitle
    }
}

internal fun resolveLiveTvResumeCategory(
    lastChannel: IptvChannel?,
    currentSelectedCategory: String,
    validCategoryIds: Set<String>,
    isMultiPlaylist: Boolean,
    isFavorite: Boolean,
    isRecent: Boolean,
    fallbackCategoryId: String
): String {
    if (lastChannel == null) {
        return if (currentSelectedCategory in validCategoryIds) currentSelectedCategory else fallbackCategoryId
    }
    if (currentSelectedCategory == "FAVORITES" && isFavorite) {
        return "FAVORITES"
    }
    if (currentSelectedCategory == "RECENT" && isRecent) {
        return "RECENT"
    }
    val channelGroupId = categoryIdForChannel(lastChannel, isMultiPlaylist)
    if (currentSelectedCategory == channelGroupId && channelGroupId in validCategoryIds) {
        return currentSelectedCategory
    }
    return when {
        channelGroupId in validCategoryIds -> channelGroupId
        isRecent && "RECENT" in validCategoryIds -> "RECENT"
        isFavorite && "FAVORITES" in validCategoryIds -> "FAVORITES"
        currentSelectedCategory in validCategoryIds -> currentSelectedCategory
        else -> fallbackCategoryId
    }
}

internal fun resolveChannelScrollIndex(
    channels: List<IptvChannel>,
    targetChannelKey: String?
): Int {
    if (targetChannelKey.isNullOrBlank()) return 0
    val idx = channels.indexOfFirst { it.channelKey == targetChannelKey }
    return if (idx >= 0) idx else 0
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LiveTvScreen(
    activeProfile: UserProfile,
    sourcesState: UiState<List<IptvSource>>,
    iptvState: UiState<IptvCatalogData>,
    favoritesState: UiState<List<IptvFavorite>>,
    iptvPrefs: IptvUserPrefs,
    selectedCategory: String,
    searchQuery: String,
    livePlaybackSession: LivePlaybackSession,
    isFullscreen: Boolean,
    isRouteActive: Boolean = true,
    onFullscreenChange: (Boolean) -> Unit,
    pendingLaunchChannel: IptvChannel? = null,
    pendingLaunchNonce: Long = 0L,
    onConsumePendingLaunch: () -> Unit = {},
    onRecordChannelWatched: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleFavorite: (IptvChannel, Boolean) -> Unit,
    onTogglePinCategory: (String) -> Unit,
    onToggleHideCategory: (String) -> Unit,
    onUnhideAllCategories: () -> Unit,
    onChangeViewMode: (LiveTvViewMode) -> Unit,
    onToggleLivePreview: (Boolean) -> Unit,
    onOpenMultiView: (IptvChannel?) -> Unit,
    onOpenWebPortal: (title: String, url: String) -> Unit,
    onRefresh: () -> Unit,
    onOpenSources: () -> Unit,
    onChannelFocused: (IptvChannel) -> Unit = {},
    onPrefetchGuides: (visible: List<IptvChannel>, background: List<IptvChannel>) -> Unit = { _, _ -> },
    onPauseGuidePrefetch: () -> Unit = {},
    focusEntryNonce: Long = 0L,
    modifier: Modifier = Modifier
) {
    DisposableEffect(Unit) {
        onDispose { onPauseGuidePrefetch() }
    }
    val isTv = LocalIsTv.current
    val kaiSettings = LocalKaiSettings.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val sources = (sourcesState as? UiState.Success)?.data.orEmpty()
    val enabledSources = remember(sources) { sources.filter { it.enabled } }
    val webPortals = remember(enabledSources, activeProfile.kidsMode) {
        if (activeProfile.kidsMode) emptyList() else enabledSources.filter { it.isWebPortal }
    }
    val nativeIptvSources = remember(enabledSources) { enabledSources.filterNot { it.isWebPortal } }
    val favorites = (favoritesState as? UiState.Success)?.data.orEmpty()
    val favoriteKeys = remember(favorites) { favorites.map { it.channelKey }.toSet() }

    val allCatalogChannels = remember(iptvState) {
        (iptvState as? UiState.Success)?.data?.channels.orEmpty()
    }

    var showManageGroupsDialog by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Shared coordinates & state for the ONE persistent PlayerView (corner preview <-> fullscreen)
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var previewSlotCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var previewSlotFocused by remember { mutableStateOf(false) }
    var focusedChannelKey by remember {
        mutableStateOf<String?>(
            livePlaybackSession.activeChannelKey.value
                ?: iptvPrefs.lastChannelKey.ifBlank { null }
        )
    }
    var fullscreenChannelKey by remember { mutableStateOf<String?>(null) }
    var externalFallbackChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var wasFullscreen by remember { mutableStateOf(false) }
    var pendingResumeLastChannel by remember { mutableStateOf(pendingLaunchChannel == null) }
    var resumeTargetChannelKey by remember {
        mutableStateOf<String?>(
            if (pendingLaunchChannel == null) iptvPrefs.lastChannelKey.ifBlank { null } else null
        )
    }
    var previousRouteActive by remember { mutableStateOf(isRouteActive) }
    val activeChannelFocusRequester = remember { FocusRequester() }
    val selectedGroupFocusRequester = remember { FocusRequester() }
    var lastHandledFocusEntryNonce by remember { mutableLongStateOf(0L) }

    val initialFullscreenResizeMode = when (kaiSettings.defaultAspectRatio) {
        PlayerAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        PlayerAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        PlayerAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }
    var fullscreenResizeMode by remember { mutableIntStateOf(initialFullscreenResizeMode) }

    // Keep live NOW hairline & program progress bars ticking every 30s
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Whenever returning to Live TV from Search, Home, Movies, or Multi-View, resume the last watched channel
    LaunchedEffect(isRouteActive) {
        if (isRouteActive && !previousRouteActive && pendingLaunchChannel == null && !isFullscreen) {
            val savedLast = iptvPrefs.lastChannelKey.ifBlank { null }
            if (savedLast != null) {
                resumeTargetChannelKey = savedLast
                focusedChannelKey = savedLast
                pendingResumeLastChannel = true
            }
        }
        previousRouteActive = isRouteActive
    }

    // Consume an external live channel launch (e.g. from Home Pinned Live Channels, Discover, or Multi-View)
    LaunchedEffect(pendingLaunchNonce) {
        val incoming = pendingLaunchChannel ?: return@LaunchedEffect
        pendingResumeLastChannel = false
        resumeTargetChannelKey = null
        focusedChannelKey = incoming.channelKey
        fullscreenChannelKey = incoming.channelKey
        externalFallbackChannel = incoming
        onRecordChannelWatched(incoming.channelKey)
        onChannelFocused(incoming)
        onFullscreenChange(true)
        onConsumePendingLaunch()
    }

    // Stop live stream only if live preview is disabled AND we are not in fullscreen
    LaunchedEffect(iptvPrefs.showLivePreview, isFullscreen) {
        if (isFullscreen || !iptvPrefs.showLivePreview) {
            previewSlotFocused = false
        }
        if (!iptvPrefs.showLivePreview && !isFullscreen) {
            livePlaybackSession.stopAndRelease()
        }
    }

    // Restore TV remote focus (and group/scroll if zapped across groups) right back to the active channel when exiting fullscreen
    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            wasFullscreen = true
        } else if (wasFullscreen) {
            wasFullscreen = false
            val lastKey = fullscreenChannelKey ?: focusedChannelKey ?: iptvPrefs.lastChannelKey.ifBlank { null }
            if (!lastKey.isNullOrBlank()) {
                resumeTargetChannelKey = lastKey
                focusedChannelKey = lastKey
                pendingResumeLastChannel = true
            } else {
                delay(40L)
                runCatching { activeChannelFocusRequester.requestFocus() }
            }
        }
    }

    val openFullscreenChannel: (IptvChannel) -> Unit = { channel ->
        focusedChannelKey = channel.channelKey
        fullscreenChannelKey = channel.channelKey
        externalFallbackChannel = channel
        onRecordChannelWatched(channel.channelKey)
        onChannelFocused(channel)
        onFullscreenChange(true)
    }

    val switchFullscreenChannel: (IptvChannel) -> Unit = { nextChannel ->
        focusedChannelKey = nextChannel.channelKey
        fullscreenChannelKey = nextChannel.channelKey
        externalFallbackChannel = nextChannel
        onRecordChannelWatched(nextChannel.channelKey)
        onChannelFocused(nextChannel)
    }

    val effectiveFullscreenKey = pendingLaunchChannel?.channelKey ?: fullscreenChannelKey
    val activeVideoChannel = remember(
        isFullscreen,
        effectiveFullscreenKey,
        focusedChannelKey,
        allCatalogChannels,
        pendingLaunchChannel,
        externalFallbackChannel
    ) {
        val targetKey = if (isFullscreen) effectiveFullscreenKey ?: focusedChannelKey else focusedChannelKey
        allCatalogChannels.firstOrNull { it.channelKey == targetKey }
            ?: pendingLaunchChannel?.takeIf { targetKey == null || it.channelKey == targetKey }
            ?: externalFallbackChannel?.takeIf { targetKey == null || it.channelKey == targetKey }
            ?: allCatalogChannels.firstOrNull()
    }

    val previewRect: Rect? = remember(rootCoords, previewSlotCoords, isFullscreen) {
        val root = rootCoords?.takeIf { it.isAttached } ?: return@remember null
        val slot = previewSlotCoords?.takeIf { it.isAttached } ?: return@remember null
        runCatching { root.localBoundingBoxOf(slot, clipBounds = false) }.getOrNull()
    }

    // Drive the single persistent ExoPlayer directly:
    // - Instant 0ms tune when entering fullscreen or zapping in fullscreen (no-op if already previewing!)
    // - Smooth 220ms debounce while rapid D-pad scrolling in the guide
    val shouldRunVideo = isRouteActive && activeVideoChannel != null && (iptvPrefs.showLivePreview || isFullscreen)
    LaunchedEffect(
        activeVideoChannel?.channelKey,
        activeVideoChannel?.streamUrl,
        isFullscreen,
        shouldRunVideo,
        kaiSettings.liveTimeshiftMinutes
    ) {
        val ch = activeVideoChannel ?: return@LaunchedEffect
        if (!shouldRunVideo || ch.streamUrl.isBlank()) return@LaunchedEffect
        val alreadyTuned = livePlaybackSession.isChannelReady(ch.channelKey, ch.streamUrl)
        if (!isFullscreen && !alreadyTuned) {
            delay(220L)
        }
        livePlaybackSession.ensurePlaying(
            channelKey = ch.channelKey,
            streamUrl = ch.streamUrl,
            fallbackUrl = ch.fallbackStreamUrl,
            title = ch.name,
            muted = false,
            preferredAudioLanguage = kaiSettings.preferredAudioLanguage,
            enableTimeshift = isFullscreen && kaiSettings.liveTimeshiftMinutes > 0,
            timeshiftMinutes = kaiSettings.liveTimeshiftMinutes
        )
        // Remember channels actively watched in live preview (after a short dwell so rapid D-pad scrolling isn't saved)
        if (!isFullscreen && !pendingResumeLastChannel) {
            delay(1_200L)
            if (isRouteActive && activeVideoChannel?.channelKey == ch.channelKey) {
                onRecordChannelWatched(ch.channelKey)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TiviGuideCanvas)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) rootCoords = coords
            }
            .testTag("live_tv_screen")
    ) {
        // LAYER 1: Live TV Guide UI (stays mounted while fullscreen so Back returns in <16ms!)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (isFullscreen) 0f else 1f }
                .then(
                    if (isFullscreen) {
                        Modifier.focusProperties {
                            canFocus = false
                            enter = { FocusRequester.Cancel }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            if (enabledSources.isEmpty()) {
                EmptyLiveTvState(
                    title = stringResource(R.string.no_iptv_title),
                    body = stringResource(R.string.no_iptv_body),
                    actionLabel = stringResource(R.string.add_iptv_source),
                    actionTestTag = "empty_add_iptv_button",
                    onAction = onOpenSources
                )
            } else {
                if (webPortals.isNotEmpty()) {
                    FlatWebPortalsStrip(
                        portals = webPortals,
                        onOpenWebPortal = onOpenWebPortal
                    )
                }

                if (nativeIptvSources.isEmpty()) {
                    EmptyLiveTvState(
                        title = "No native TV guide source yet",
                        body = "Select a Web Portal above or add an Xtream Codes, M3U, or Blackout source in Sources for a live EPG TV Guide.",
                        actionLabel = "Manage Sources",
                        actionTestTag = "manage_iptv_sources_button",
                        onAction = onOpenSources
                    )
                } else {
                    val voiceController = rememberVoiceInputController(
                        promptText = stringResource(R.string.voice_search_prompt_live_tv),
                        onPartialResult = { partial -> onSearchChange(partial) },
                        onFinalResult = { spoken -> onSearchChange(spoken) }
                    )

                    SlimLiveTvTopBar(
                        searchQuery = searchQuery,
                        onSearchChange = onSearchChange,
                        onSubmitSearch = {
                            keyboardController?.hide()
                            focusManager.moveFocus(FocusDirection.Down)
                        },
                        voiceAvailable = true,
                        isListening = voiceController.isListening,
                        onVoiceClick = voiceController.onToggleListening,
                        viewMode = iptvPrefs.viewMode,
                        showLivePreview = iptvPrefs.showLivePreview,
                        isTv = isTv,
                        onToggleViewMode = {
                            val nextMode = if (iptvPrefs.viewMode == LiveTvViewMode.EPG_GRID) {
                                LiveTvViewMode.CHANNEL_LIST
                            } else {
                                LiveTvViewMode.EPG_GRID
                            }
                            onChangeViewMode(nextMode)
                        },
                        onToggleLivePreview = { onToggleLivePreview(!iptvPrefs.showLivePreview) },
                        onOpenManageGroups = { showManageGroupsDialog = true },
                        onOpenMultiView = { onOpenMultiView(null) },
                        onRefresh = onRefresh,
                        onOpenSources = onOpenSources
                    )

                    VoiceStatusBanner(
                        controller = voiceController,
                        listeningHint = stringResource(R.string.voice_search_prompt_live_tv),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    HorizontalDivider(thickness = 1.dp, color = TiviDivider)

                    when (iptvState) {
                        is UiState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = TiviAccentBlue, strokeWidth = 2.5.dp)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Loading Live TV guide...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TiviMutedText
                                    )
                                }
                            }
                        }
                        is UiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text(
                                        text = iptvState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        FlatTextActionButton(label = "Retry", onClick = onRefresh)
                                        FlatTextActionButton(label = "Edit Sources", primary = true, onClick = onOpenSources)
                                    }
                                }
                            }
                        }
                        is UiState.Success -> {
                            val data = iptvState.data
                            val channelCountsByGroup = remember(data.channels) {
                                data.channels.groupingBy { it.groupTitle }.eachCount()
                            }
                            val visibleChannelsBase = remember(data.channels, iptvPrefs.hiddenCategories) {
                                if (iptvPrefs.hiddenCategories.isEmpty()) data.channels
                                else data.channels.filterNot { iptvPrefs.hiddenCategories.contains(it.groupTitle) }
                            }
                            val recentChannels = remember(data.channels, iptvPrefs.recentChannelKeys) {
                                val byKey = data.channels.associateBy { it.channelKey }
                                iptvPrefs.recentChannelKeys.mapNotNull { byKey[it] }
                            }

                            val playlistSections = remember(
                                data.categories,
                                visibleChannelsBase,
                                nativeIptvSources,
                                iptvPrefs.pinnedCategories,
                                iptvPrefs.hiddenCategories
                            ) {
                                val factoryCategoryOrder = data.categories.map { it.name }
                                val factoryCategorySet = factoryCategoryOrder.toSet()
                                val channelsBySource = visibleChannelsBase.groupBy { it.sourceId }
                                val sourceOrder = nativeIptvSources.map { it.id to it.name }.toMutableList()
                                channelsBySource.keys.forEach { sid ->
                                    if (sourceOrder.none { it.first == sid }) {
                                        val name = channelsBySource[sid]?.firstOrNull()?.sourceName?.ifBlank { "Playlist" } ?: "Playlist"
                                        sourceOrder.add(sid to name)
                                    }
                                }
                                sourceOrder.mapNotNull { (sourceId, sourceName) ->
                                    val srcChannels = channelsBySource[sourceId].orEmpty()
                                    if (srcChannels.isEmpty()) return@mapNotNull null

                                    val presentGroups = srcChannels
                                        .map { it.groupTitle }
                                        .filter { it.isNotBlank() && !iptvPrefs.hiddenCategories.contains(it) }
                                        .toSet()

                                    val orderedFromFactory = factoryCategoryOrder.filter { it in presentGroups }
                                    val extras = presentGroups.filterNot { it in factoryCategorySet }
                                        .filterNot { grp ->
                                            grp.equals("Live TV", ignoreCase = true) && orderedFromFactory.isNotEmpty()
                                        }
                                    val allForSource = (orderedFromFactory + extras).distinct()
                                    val pinned = allForSource.filter { iptvPrefs.pinnedCategories.contains(it) }
                                    val normal = allForSource.filterNot { iptvPrefs.pinnedCategories.contains(it) }

                                    PlaylistSection(
                                        sourceId = sourceId,
                                        sourceName = sourceName.ifBlank { "Playlist" },
                                        groups = pinned + normal
                                    )
                                }
                            }

                            val isMultiPlaylist = playlistSections.size > 1

                            val validCategoryIds = remember(playlistSections, isMultiPlaylist) {
                                buildSet {
                                    add("FAVORITES")
                                    add("RECENT")
                                    playlistSections.forEach { sec ->
                                        sec.groups.forEach { grp ->
                                            add(if (isMultiPlaylist) sourceGroupCategoryId(sec.sourceId, grp) else grp)
                                        }
                                    }
                                }
                            }

                            val firstGroupCategoryId = remember(playlistSections, isMultiPlaylist) {
                                val firstSec = playlistSections.firstOrNull()
                                val firstGrp = firstSec?.groups?.firstOrNull()
                                when {
                                    firstSec != null && firstGrp != null -> {
                                        if (isMultiPlaylist) sourceGroupCategoryId(firstSec.sourceId, firstGrp) else firstGrp
                                    }
                                    else -> "FAVORITES"
                                }
                            }

                            val effectiveResumeKey = resumeTargetChannelKey
                                ?: iptvPrefs.lastChannelKey.ifBlank { null }
                            val resumeChannel = remember(pendingResumeLastChannel, effectiveResumeKey, data.channels) {
                                if (pendingResumeLastChannel && !effectiveResumeKey.isNullOrBlank()) {
                                    data.channels.firstOrNull { it.channelKey == effectiveResumeKey }
                                } else {
                                    null
                                }
                            }

                            val defaultCategoryId = remember(
                                resumeChannel,
                                validCategoryIds,
                                isMultiPlaylist,
                                favoriteKeys,
                                recentChannels,
                                firstGroupCategoryId
                            ) {
                                resolveLiveTvResumeCategory(
                                    lastChannel = resumeChannel,
                                    currentSelectedCategory = "ALL",
                                    validCategoryIds = validCategoryIds,
                                    isMultiPlaylist = isMultiPlaylist,
                                    isFavorite = resumeChannel?.let { favoriteKeys.contains(it.channelKey) } == true,
                                    isRecent = resumeChannel?.let { ch -> recentChannels.any { it.channelKey == ch.channelKey } } == true,
                                    fallbackCategoryId = firstGroupCategoryId
                                )
                            }

                            LaunchedEffect(selectedCategory, validCategoryIds, defaultCategoryId) {
                                if (selectedCategory == "ALL" || selectedCategory !in validCategoryIds) {
                                    onSelectCategory(defaultCategoryId)
                                }
                            }

                            val effectiveSelectedCategory = if (selectedCategory in validCategoryIds) {
                                selectedCategory
                            } else {
                                defaultCategoryId
                            }

                            val expandedPlaylists = remember { mutableStateMapOf<String, Boolean>() }
                            LaunchedEffect(playlistSections) {
                                playlistSections.forEach { sec ->
                                    if (sec.sourceId !in expandedPlaylists) {
                                        expandedPlaylists[sec.sourceId] = true
                                    }
                                }
                            }

                            val filteredChannels = remember(
                                visibleChannelsBase,
                                data.channels,
                                recentChannels,
                                effectiveSelectedCategory,
                                searchQuery,
                                favoriteKeys
                            ) {
                                if (searchQuery.isNotBlank()) {
                                    val q = searchQuery.trim()
                                    return@remember visibleChannelsBase.filter { ch ->
                                        ch.name.contains(q, ignoreCase = true) ||
                                            ch.groupTitle.contains(q, ignoreCase = true) ||
                                            ch.nowPlayingTitle.contains(q, ignoreCase = true) ||
                                            ch.channelNumber.toString() == q
                                    }
                                }
                                when {
                                    effectiveSelectedCategory == "FAVORITES" ->
                                        data.channels.filter { favoriteKeys.contains(it.channelKey) }
                                    effectiveSelectedCategory == "RECENT" ->
                                        recentChannels
                                    effectiveSelectedCategory.startsWith(SOURCE_PREFIX) -> {
                                        val payload = effectiveSelectedCategory.removePrefix(SOURCE_PREFIX)
                                        val sourceId = payload.substringBefore("::")
                                        val groupPart = payload.substringAfter("::", "")
                                        visibleChannelsBase.filter { it.sourceId == sourceId && it.groupTitle == groupPart }
                                    }
                                    else ->
                                        visibleChannelsBase.filter { it.groupTitle == effectiveSelectedCategory }
                                }
                            }

                            val focusedChannel = remember(filteredChannels, focusedChannelKey, resumeChannel) {
                                filteredChannels.firstOrNull { it.channelKey == focusedChannelKey }
                                    ?: resumeChannel
                                    ?: filteredChannels.firstOrNull()
                            }

                            val channelListState = rememberLazyListState()

                            // Resume directly onto the last watched channel's group, scroll offset, and TV focus
                            LaunchedEffect(
                                pendingResumeLastChannel,
                                resumeChannel?.channelKey,
                                effectiveSelectedCategory,
                                filteredChannels,
                                searchQuery,
                                isFullscreen,
                                isRouteActive
                            ) {
                                if (!pendingResumeLastChannel || isFullscreen || !isRouteActive) return@LaunchedEffect
                                val target = resumeChannel
                                if (target == null) {
                                    if (data.channels.isNotEmpty() || effectiveResumeKey.isNullOrBlank()) {
                                        pendingResumeLastChannel = false
                                        resumeTargetChannelKey = null
                                    }
                                    return@LaunchedEffect
                                }

                                if (searchQuery.isBlank()) {
                                    val targetCategory = resolveLiveTvResumeCategory(
                                        lastChannel = target,
                                        currentSelectedCategory = effectiveSelectedCategory,
                                        validCategoryIds = validCategoryIds,
                                        isMultiPlaylist = isMultiPlaylist,
                                        isFavorite = favoriteKeys.contains(target.channelKey),
                                        isRecent = recentChannels.any { it.channelKey == target.channelKey },
                                        fallbackCategoryId = firstGroupCategoryId
                                    )
                                    if (target.sourceId.isNotBlank()) {
                                        expandedPlaylists[target.sourceId] = true
                                    }
                                    focusedChannelKey = target.channelKey
                                    if (selectedCategory != targetCategory) {
                                        onSelectCategory(targetCategory)
                                        return@LaunchedEffect
                                    }
                                } else {
                                    focusedChannelKey = target.channelKey
                                }

                                val targetIdx = filteredChannels.indexOfFirst { it.channelKey == target.channelKey }
                                if (targetIdx >= 0) {
                                    channelListState.scrollToItem(targetIdx, 0)
                                    onChannelFocused(target)
                                    if (isTv) {
                                        delay(50L)
                                        runCatching { activeChannelFocusRequester.requestFocus() }
                                    }
                                }
                                pendingResumeLastChannel = false
                                resumeTargetChannelKey = null
                            }

                            LaunchedEffect(focusedChannel?.channelKey, pendingResumeLastChannel) {
                                if (pendingResumeLastChannel) return@LaunchedEffect
                                focusedChannel?.let { ch ->
                                    if (!isFullscreen) {
                                        focusedChannelKey = ch.channelKey
                                        onChannelFocused(ch)
                                    }
                                }
                            }

                            LaunchedEffect(effectiveSelectedCategory, searchQuery) {
                                val targetIdx = resolveChannelScrollIndex(filteredChannels, focusedChannelKey)
                                channelListState.scrollToItem(targetIdx, 0)
                            }

                            // Auto-load EPG for visible rows immediately and gently trickle Favorites, Recents,
                            // and the rest of the active category in the background while browsing the guide.
                            val latestFilteredChannels by rememberUpdatedState(filteredChannels)
                            val latestAllChannels by rememberUpdatedState(data.channels)
                            val latestRecentChannels by rememberUpdatedState(recentChannels)
                            val latestFavoriteKeys by rememberUpdatedState(favoriteKeys)
                            val firstFilteredKey = filteredChannels.firstOrNull()?.channelKey
                            val filteredCount = filteredChannels.size

                            LaunchedEffect(
                                isFullscreen,
                                isRouteActive,
                                effectiveSelectedCategory,
                                searchQuery,
                                filteredCount,
                                firstFilteredKey
                            ) {
                                if (isFullscreen || !isRouteActive || filteredCount == 0) {
                                    onPauseGuidePrefetch()
                                    return@LaunchedEffect
                                }
                                snapshotFlow {
                                    val visibleInfo = channelListState.layoutInfo.visibleItemsInfo
                                    if (visibleInfo.isEmpty()) {
                                        0 to (filteredCount - 1).coerceAtMost(14)
                                    } else {
                                        visibleInfo.first().index to visibleInfo.last().index
                                    }
                                }
                                    .distinctUntilChanged()
                                    .collectLatest { (firstVisible, lastVisible) ->
                                        delay(180L)
                                        val currentList = latestFilteredChannels
                                        if (currentList.isEmpty()) return@collectLatest
                                        val startIdx = (firstVisible - 3).coerceAtLeast(0)
                                        val endIdx = (lastVisible + 5).coerceAtMost(currentList.lastIndex)
                                        val visibleSlice = if (startIdx <= endIdx) {
                                            currentList.subList(startIdx, endIdx + 1)
                                        } else {
                                            currentList.take(16)
                                        }
                                        val favSlice = latestAllChannels.filter {
                                            latestFavoriteKeys.contains(it.channelKey)
                                        }
                                        val backgroundSlice = buildList {
                                            addAll(favSlice)
                                            addAll(latestRecentChannels)
                                            if (endIdx + 1 <= currentList.lastIndex) {
                                                addAll(currentList.subList(endIdx + 1, currentList.size))
                                            }
                                            if (startIdx > 0) {
                                                addAll(currentList.subList(0, startIdx))
                                            }
                                        }
                                        onPrefetchGuides(visibleSlice, backgroundSlice)
                                    }
                            }

                            val handleManualCategorySelect: (String) -> Unit = { cat ->
                                pendingResumeLastChannel = false
                                resumeTargetChannelKey = null
                                onSelectCategory(cat)
                            }

                            val handleChannelFocus: (IptvChannel) -> Unit = { ch ->
                                if (!pendingResumeLastChannel) {
                                    focusedChannelKey = ch.channelKey
                                }
                            }

                            if (data.sourceErrors.isNotEmpty()) {
                                Text(
                                    text = data.sourceErrors.joinToString("  •  "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f))
                                        .padding(horizontal = 16.dp, vertical = 5.dp)
                                )
                            }

                            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                val useTwoPaneGuide = isTv || maxWidth >= 600.dp

                                if (useTwoPaneGuide) {
                                    LaunchedEffect(focusEntryNonce, isFullscreen, pendingResumeLastChannel, effectiveSelectedCategory) {
                                        if (focusEntryNonce > 0L && focusEntryNonce != lastHandledFocusEntryNonce && !isFullscreen && !pendingResumeLastChannel) {
                                            lastHandledFocusEntryNonce = focusEntryNonce
                                            withFrameNanos { }
                                            runCatching { selectedGroupFocusRequester.requestFocus() }
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxSize()) {
                                        PlaylistsAndGroupsSidebar(
                                            playlistSections = playlistSections,
                                            isMultiPlaylist = isMultiPlaylist,
                                            expandedPlaylists = expandedPlaylists,
                                            selectedCategory = effectiveSelectedCategory,
                                            favoritesCount = favorites.size,
                                            recentCount = recentChannels.size,
                                            pinnedCategories = iptvPrefs.pinnedCategories,
                                            onTogglePlaylistExpanded = { sid ->
                                                expandedPlaylists[sid] = !(expandedPlaylists[sid] ?: true)
                                            },
                                            onSelectCategory = handleManualCategorySelect,
                                            selectedGroupFocusRequester = selectedGroupFocusRequester,
                                            modifier = Modifier
                                                .width(if (isTv) 216.dp else 190.dp)
                                                .fillMaxHeight()
                                        )

                                        VerticalDivider(thickness = 1.dp, color = TiviDivider)

                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .background(TiviGuideCanvas)
                                        ) {
                                            TiviMateTopInfoAndPreviewBar(
                                                channel = focusedChannel,
                                                nowMs = nowMs,
                                                isFavorite = focusedChannel?.let { favoriteKeys.contains(it.channelKey) } ?: false,
                                                showLivePreview = iptvPrefs.showLivePreview,
                                                showChannelNumbers = iptvPrefs.showChannelNumbers,
                                                onPreviewSlotPositioned = { previewSlotCoords = it },
                                                onPreviewFocusChanged = { previewSlotFocused = it },
                                                onPlayFullscreen = openFullscreenChannel,
                                                onToggleFavorite = onToggleFavorite,
                                                onOpenMultiView = { ch -> onOpenMultiView(ch) }
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                            ) {
                                                if (filteredChannels.isEmpty()) {
                                                    EmptyChannelsPanel(
                                                        selectedCategory = effectiveSelectedCategory,
                                                        kidsMode = activeProfile.kidsMode,
                                                        hasSearchQuery = searchQuery.isNotBlank()
                                                    )
                                                } else if (iptvPrefs.viewMode == LiveTvViewMode.EPG_GRID) {
                                                    TiviMateEpgGrid(
                                                        channels = filteredChannels,
                                                        focusedChannelKey = focusedChannel?.channelKey,
                                                        favoriteKeys = favoriteKeys,
                                                        nowMs = nowMs,
                                                        showChannelNumbers = iptvPrefs.showChannelNumbers,
                                                        listState = channelListState,
                                                        onFocusChannel = handleChannelFocus,
                                                        onPlayChannel = openFullscreenChannel,
                                                        onToggleFavorite = onToggleFavorite,
                                                        activeChannelFocusRequester = activeChannelFocusRequester
                                                    )
                                                } else {
                                                    TiviMateChannelList(
                                                        channels = filteredChannels,
                                                        focusedChannelKey = focusedChannel?.channelKey,
                                                        favoriteKeys = favoriteKeys,
                                                        nowMs = nowMs,
                                                        showChannelNumbers = iptvPrefs.showChannelNumbers,
                                                        listState = channelListState,
                                                        onFocusChannel = handleChannelFocus,
                                                        onPlayChannel = openFullscreenChannel,
                                                        onToggleFavorite = onToggleFavorite,
                                                        onOpenMultiView = { onOpenMultiView(it) },
                                                        activeChannelFocusRequester = activeChannelFocusRequester
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    val compactTabs = remember(playlistSections, isMultiPlaylist, recentChannels.size) {
                                        buildList {
                                            add(CompactGroupTab("FAVORITES", "Favorites"))
                                            if (recentChannels.isNotEmpty()) add(CompactGroupTab("RECENT", "Recent"))
                                            playlistSections.forEach { sec ->
                                                sec.groups.forEach { g ->
                                                    val id = if (isMultiPlaylist) sourceGroupCategoryId(sec.sourceId, g) else g
                                                    add(CompactGroupTab(id, g))
                                                }
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.fillMaxSize()) {
                                        TiviMateTopInfoAndPreviewBar(
                                            channel = focusedChannel,
                                            nowMs = nowMs,
                                            isFavorite = focusedChannel?.let { favoriteKeys.contains(it.channelKey) } ?: false,
                                            showLivePreview = iptvPrefs.showLivePreview,
                                            showChannelNumbers = iptvPrefs.showChannelNumbers,
                                            onPreviewSlotPositioned = { previewSlotCoords = it },
                                            onPreviewFocusChanged = { previewSlotFocused = it },
                                            onPlayFullscreen = openFullscreenChannel,
                                            onToggleFavorite = onToggleFavorite,
                                            onOpenMultiView = { ch -> onOpenMultiView(ch) }
                                        )

                                        HorizontalDivider(thickness = 1.dp, color = TiviDivider)

                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(TiviSidebarSurface)
                                        ) {
                                            items(compactTabs, key = { "ctab_${it.id}" }) { tab ->
                                                val selected = effectiveSelectedCategory == tab.id
                                                Column(
                                                    modifier = Modifier
                                                        .clickable(role = Role.Tab) { handleManualCategorySelect(tab.id) }
                                                        .padding(top = 10.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text(
                                                        text = tab.label,
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                        ),
                                                        color = if (selected) Color.White else TiviMutedText,
                                                        maxLines = 1
                                                    )
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .width(28.dp)
                                                            .height(2.dp)
                                                            .background(if (selected) TiviAccentBlue else Color.Transparent)
                                                    )
                                                }
                                            }
                                        }

                                        HorizontalDivider(thickness = 1.dp, color = TiviDivider)

                                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            if (filteredChannels.isEmpty()) {
                                                EmptyChannelsPanel(
                                                    selectedCategory = effectiveSelectedCategory,
                                                    kidsMode = activeProfile.kidsMode,
                                                    hasSearchQuery = searchQuery.isNotBlank()
                                                )
                                            } else if (iptvPrefs.viewMode == LiveTvViewMode.EPG_GRID) {
                                                TiviMateEpgGrid(
                                                    channels = filteredChannels,
                                                    focusedChannelKey = focusedChannel?.channelKey,
                                                    favoriteKeys = favoriteKeys,
                                                    nowMs = nowMs,
                                                    showChannelNumbers = iptvPrefs.showChannelNumbers,
                                                    listState = channelListState,
                                                    onFocusChannel = handleChannelFocus,
                                                    onPlayChannel = openFullscreenChannel,
                                                    onToggleFavorite = onToggleFavorite,
                                                    activeChannelFocusRequester = activeChannelFocusRequester
                                                )
                                            } else {
                                                TiviMateChannelList(
                                                    channels = filteredChannels,
                                                    focusedChannelKey = focusedChannel?.channelKey,
                                                    favoriteKeys = favoriteKeys,
                                                    nowMs = nowMs,
                                                    showChannelNumbers = iptvPrefs.showChannelNumbers,
                                                    listState = channelListState,
                                                    onFocusChannel = handleChannelFocus,
                                                    onPlayChannel = openFullscreenChannel,
                                                    onToggleFavorite = onToggleFavorite,
                                                    onOpenMultiView = { onOpenMultiView(it) },
                                                    activeChannelFocusRequester = activeChannelFocusRequester
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (showManageGroupsDialog) {
                                ManageIptvGroupsDialog(
                                    categories = data.categories,
                                    channelCountsByGroup = channelCountsByGroup,
                                    pinnedCategories = iptvPrefs.pinnedCategories,
                                    hiddenCategories = iptvPrefs.hiddenCategories,
                                    onTogglePin = onTogglePinCategory,
                                    onToggleHide = onToggleHideCategory,
                                    onUnhideAll = onUnhideAllCategories,
                                    onDismiss = { showManageGroupsDialog = false }
                                )
                            }
                        }
                    }
                }
            }
        }

        // LAYER 2: Pure black cinema backdrop when fullscreen is active
        if (isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .zIndex(5f)
            )
        }

        // LAYER 3: THE SINGLE PERSISTENT PlayerView (NEVER detached or recreated between preview & fullscreen!)
        if (shouldRunVideo && activeVideoChannel != null) {
            val previewBuffering by livePlaybackSession.isBuffering.collectAsStateWithLifecycle()
            val previewPlaying by livePlaybackSession.isPlaying.collectAsStateWithLifecycle()
            val previewError by livePlaybackSession.errorMessage.collectAsStateWithLifecycle()
            val activeSessionKey by livePlaybackSession.activeChannelKey.collectAsStateWithLifecycle()

            var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
            val previewCaptureContext = LocalContext.current
            val latestPreviewPlaying by rememberUpdatedState(previewPlaying)
            val latestPlayerView by rememberUpdatedState(playerViewRef)

            DisposableEffect(Unit) {
                onDispose {
                    playerViewRef?.let { view ->
                        livePlaybackSession.detachView(view, LivePlaybackSession.SurfaceOwner.PREVIEW)
                        view.player = null
                    }
                }
            }

            // Passively capture compact 16:9 "last seen" frames for Home Pinned Live Channel cards.
            // Runs after the detach DisposableEffect above so onDispose snaps the final frame first.
            LaunchedEffect(activeSessionKey, activeVideoChannel.channelKey, previewPlaying, playerViewRef) {
                val view = playerViewRef ?: return@LaunchedEffect
                if (!previewPlaying || activeSessionKey != activeVideoChannel.channelKey) return@LaunchedEffect
                delay(1600L)
                var captured = false
                repeat(4) {
                    if (!captured) {
                        captured = LiveChannelPreviewStore.captureFromPlayerView(
                            context = previewCaptureContext,
                            channelKey = activeVideoChannel.channelKey,
                            streamUrl = activeVideoChannel.streamUrl,
                            playerView = view
                        )
                        if (!captured) delay(1500L)
                    }
                }
                while (true) {
                    delay(15_000L)
                    LiveChannelPreviewStore.captureFromPlayerView(
                        context = previewCaptureContext,
                        channelKey = activeVideoChannel.channelKey,
                        streamUrl = activeVideoChannel.streamUrl,
                        playerView = view
                    )
                }
            }

            DisposableEffect(activeVideoChannel.channelKey, activeVideoChannel.streamUrl) {
                onDispose {
                    if (latestPreviewPlaying) {
                        LiveChannelPreviewStore.captureFromPlayerViewAsync(
                            context = previewCaptureContext,
                            channelKey = activeVideoChannel.channelKey,
                            streamUrl = activeVideoChannel.streamUrl,
                            playerView = latestPlayerView
                        )
                    }
                }
            }

            val videoBoxModifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .zIndex(6f)
            } else if (previewRect != null && previewRect.width > 1f && previewRect.height > 1f) {
                Modifier
                    .offset { IntOffset(previewRect.left.roundToInt(), previewRect.top.roundToInt()) }
                    .size(
                        width = with(density) { previewRect.width.toDp() },
                        height = with(density) { previewRect.height.toDp() }
                    )
                    .clip(RoundedCornerShape(4.dp))
                    .then(
                        if (previewSlotFocused) {
                            Modifier.border(2.dp, TiviWhiteFocus, RoundedCornerShape(4.dp))
                        } else {
                            Modifier
                        }
                    )
                    // Non-focusable tap handler so touch devices can tap preview without stealing TV D-pad focus!
                    .pointerInput(activeVideoChannel.channelKey) {
                        detectTapGestures {
                            openFullscreenChannel(activeVideoChannel)
                        }
                    }
                    .zIndex(2f)
            } else {
                Modifier
                    .size(1.dp)
                    .zIndex(2f)
            }

            Box(
                modifier = videoBoxModifier
                    .background(Color.Black)
                    .focusProperties {
                        canFocus = false
                        enter = { FocusRequester.Cancel }
                    },
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_live_preview_player, null, false) as PlayerView).apply {
                            useController = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            isClickable = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            player = livePlaybackSession.getOrCreatePlayer(kaiSettings.preferredAudioLanguage)
                            playerViewRef = this
                        }
                    },
                    update = { view ->
                        playerViewRef = view
                        view.isFocusable = false
                        view.isFocusableInTouchMode = false
                        view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        val targetPlayer = livePlaybackSession.getOrCreatePlayer(kaiSettings.preferredAudioLanguage)
                        if (view.player !== targetPlayer) {
                            view.player = targetPlayer
                        }
                        view.keepScreenOn = isFullscreen
                        view.resizeMode = if (isFullscreen) {
                            fullscreenResizeMode
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .focusProperties { canFocus = false }
                )

                // Subtle loading indicator ONLY in corner preview mode when genuinely buffering
                if (!isFullscreen && previewBuffering && !previewPlaying && previewError == null && activeSessionKey == activeVideoChannel.channelKey) {
                    CircularProgressIndicator(
                        color = TiviAccentBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Fallback logo tile in corner preview if stream failed
                if (!isFullscreen && previewError != null && activeSessionKey == activeVideoChannel.channelKey) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(TiviSidebarSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        IptvChannelLogoTile(
                            logoUrl = activeVideoChannel.logoUrl,
                            channelName = activeVideoChannel.name,
                            size = 48.dp
                        )
                    }
                }
            }
        }

        // LAYER 4: Fullscreen Live TV Controls, Zapper & Mini-Guide Overlay
        if (isFullscreen && activeVideoChannel != null) {
            val orderedCategoryNames = remember(iptvState) {
                (iptvState as? UiState.Success)?.data?.categories?.map { it.name }.orEmpty()
            }
            FullscreenLiveTvOverlay(
                channel = activeVideoChannel,
                allChannels = allCatalogChannels.ifEmpty { listOf(activeVideoChannel) },
                favoriteKeys = favoriteKeys,
                recentChannelKeys = iptvPrefs.recentChannelKeys,
                previousChannelKey = iptvPrefs.previousChannelKey,
                nowMs = nowMs,
                resizeMode = fullscreenResizeMode,
                onChangeResizeMode = { fullscreenResizeMode = it },
                livePlaybackSession = livePlaybackSession,
                onSwitchChannel = switchFullscreenChannel,
                onToggleFavorite = onToggleFavorite,
                onOpenMultiView = { ch ->
                    onOpenMultiView(ch)
                },
                onExitFullscreen = {
                    onFullscreenChange(false)
                },
                orderedCategoryNames = orderedCategoryNames,
                pinnedCategories = iptvPrefs.pinnedCategories,
                hiddenCategories = iptvPrefs.hiddenCategories,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(7f)
            )
        }
    }
}

/**
 * Slim borderless top utility bar above the Live TV guide.
 * Uses Click-to-Type on TV so D-pad Up NEVER auto-opens the on-screen keyboard,
 * and labels the view-mode switcher by the destination mode ("List View" / "TV Guide").
 */
@Composable
private fun SlimLiveTvTopBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    voiceAvailable: Boolean,
    isListening: Boolean,
    onVoiceClick: () -> Unit,
    viewMode: LiveTvViewMode,
    showLivePreview: Boolean,
    isTv: Boolean,
    onToggleViewMode: () -> Unit,
    onToggleLivePreview: () -> Unit,
    onOpenManageGroups: () -> Unit,
    onOpenMultiView: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSources: () -> Unit
) {
    var searchFocused by remember { mutableStateOf(false) }
    var showTvSearchDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(TiviGuideCanvas)
            .padding(horizontal = if (isTv) 16.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isTv) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (searchFocused) TiviWhiteFocus else Color.Transparent)
                    .onFocusChanged { searchFocused = it.isFocused || it.hasFocus }
                    .clickable(role = Role.Button) { showTvSearchDialog = true }
                    .padding(horizontal = 10.dp)
                    .testTag("iptv_search_input"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search channels",
                    tint = if (searchFocused) TiviFocusInk else TiviMutedText,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = searchQuery.ifBlank { "Search all channels..." },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = if (searchFocused || searchQuery.isNotBlank()) FontWeight.Medium else FontWeight.Normal
                    ),
                    color = when {
                        searchFocused -> TiviFocusInk
                        searchQuery.isNotBlank() -> Color.White
                        else -> TiviMutedText.copy(alpha = 0.72f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (searchFocused && searchQuery.isBlank()) {
                    Text(
                        text = "Press OK to type",
                        style = MaterialTheme.typography.labelSmall,
                        color = TiviFocusInk.copy(alpha = 0.65f),
                        maxLines = 1
                    )
                }
            }
            if (searchQuery.isNotEmpty()) {
                TopBarFlatIcon(
                    icon = Icons.Default.Close,
                    contentDescription = "Clear search",
                    tint = TiviMutedText,
                    onClick = { onSearchChange("") },
                    testTag = "iptv_clear_search_button"
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (searchFocused) TiviCellSurface else Color.Transparent)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search channels",
                    tint = if (searchFocused) Color.White else TiviMutedText,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search all channels...",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = TiviMutedText.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            color = Color.White
                        ),
                        cursorBrush = SolidColor(TiviAccentBlue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { searchFocused = it.isFocused }
                            .testTag("iptv_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    TopBarFlatIcon(
                        icon = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = TiviMutedText,
                        onClick = { onSearchChange("") },
                        testTag = "iptv_clear_search_button"
                    )
                }
            }
        }

        if (voiceAvailable) {
            TopBarFlatIcon(
                icon = Icons.Default.Mic,
                contentDescription = "Voice search",
                tint = if (isListening) TiviAccentBlue else TiviMutedText,
                onClick = onVoiceClick,
                testTag = "iptv_voice_search_button"
            )
        }

        val inGuideMode = viewMode == LiveTvViewMode.EPG_GRID
        TopBarFlatIcon(
            icon = if (inGuideMode) {
                Icons.AutoMirrored.Filled.FormatListBulleted
            } else {
                Icons.Default.CalendarViewWeek
            },
            label = if (isTv) {
                if (inGuideMode) "List View" else "TV Guide"
            } else null,
            contentDescription = if (inGuideMode) "Switch to Channel List" else "Switch to TV Guide",
            tint = TiviMutedText,
            onClick = onToggleViewMode,
            testTag = "iptv_view_mode_toggle"
        )

        if (isTv) {
            TopBarFlatIcon(
                icon = Icons.Default.PictureInPictureAlt,
                contentDescription = if (showLivePreview) "Hide live preview" else "Show live preview",
                tint = if (showLivePreview) TiviAccentBlue else TiviMutedText,
                onClick = onToggleLivePreview,
                testTag = "iptv_preview_toggle"
            )
        }

        TopBarFlatIcon(
            icon = Icons.Default.GridView,
            label = if (isTv) "Multi" else null,
            contentDescription = "Open Multi-View",
            tint = TiviMutedText,
            onClick = onOpenMultiView,
            testTag = "iptv_multiview_button"
        )

        TopBarFlatIcon(
            icon = Icons.Default.Tune,
            contentDescription = "Manage groups",
            tint = TiviMutedText,
            onClick = onOpenManageGroups,
            testTag = "iptv_manage_groups_button"
        )

        TopBarFlatIcon(
            icon = Icons.Default.Refresh,
            contentDescription = "Refresh IPTV guide",
            tint = TiviMutedText,
            onClick = onRefresh,
            testTag = "refresh_iptv_button"
        )

        TopBarFlatIcon(
            icon = Icons.Default.Add,
            contentDescription = "Manage IPTV sources",
            tint = TiviMutedText,
            onClick = onOpenSources,
            testTag = "manage_iptv_sources_button"
        )
    }

    if (showTvSearchDialog) {
        FlatTvSearchDialog(
            initialValue = searchQuery,
            onApply = { newQuery ->
                onSearchChange(newQuery)
                showTvSearchDialog = false
                onSubmitSearch()
            },
            onDismiss = { showTvSearchDialog = false }
        )
    }
}

@Composable
private fun FlatTvSearchDialog(
    initialValue: String,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(initialValue) }
    val inputFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { inputFocusRequester.requestFocus() }
        keyboardController?.show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = TiviSidebarSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, TiviDivider),
            modifier = Modifier
                .fillMaxWidth(0.65f)
                .widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Search Channels or Shows",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = Color.White
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text("Type channel name, number, or show...", color = TiviMutedText)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onApply(draft) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TiviAccentBlue,
                        unfocusedBorderColor = TiviDivider,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = TiviAccentBlue,
                        focusedContainerColor = TiviGuideCanvas,
                        unfocusedContainerColor = TiviGuideCanvas
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(inputFocusRequester)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (draft.isNotEmpty()) {
                        FlatTextActionButton(
                            label = "Clear",
                            onClick = {
                                draft = ""
                                onApply("")
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    FlatTextActionButton(label = "Cancel", onClick = onDismiss)
                    Spacer(modifier = Modifier.width(8.dp))
                    FlatTextActionButton(
                        label = "Search",
                        primary = true,
                        onClick = { onApply(draft) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBarFlatIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    label: String? = null,
    testTag: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .background(if (focused) TiviWhiteFocus else Color.Transparent)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (label != null) 8.dp else 6.dp, vertical = 6.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (focused) TiviFocusInk else tint,
            modifier = Modifier.size(18.dp)
        )
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (focused) TiviFocusInk else tint,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlaylistsAndGroupsSidebar(
    playlistSections: List<PlaylistSection>,
    isMultiPlaylist: Boolean,
    expandedPlaylists: Map<String, Boolean>,
    selectedCategory: String,
    favoritesCount: Int,
    recentCount: Int,
    pinnedCategories: Set<String>,
    onTogglePlaylistExpanded: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    selectedGroupFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .background(TiviSidebarSurface)
            .testTag("tivimate_groups_rail")
    ) {
        item(key = "quick_fav") {
            SidebarGroupRow(
                label = "Favorites",
                selected = selectedCategory == "FAVORITES",
                indented = false,
                leadingIcon = Icons.Default.Star,
                leadingIconTint = BroadcastAmber,
                trailingCount = favoritesCount.takeIf { it > 0 },
                onClick = { onSelectCategory("FAVORITES") },
                focusRequester = if (selectedCategory == "FAVORITES") selectedGroupFocusRequester else null,
                testTag = "sidebar_favorites_group"
            )
        }

        if (recentCount > 0) {
            item(key = "quick_recent") {
                SidebarGroupRow(
                    label = "Recent",
                    selected = selectedCategory == "RECENT",
                    indented = false,
                    leadingIcon = Icons.Default.History,
                    leadingIconTint = TiviAccentBlue,
                    trailingCount = recentCount,
                    onClick = { onSelectCategory("RECENT") },
                    focusRequester = if (selectedCategory == "RECENT") selectedGroupFocusRequester else null,
                    testTag = "sidebar_recent_group"
                )
            }
        }

        item(key = "sidebar_divider") {
            HorizontalDivider(
                thickness = 1.dp,
                color = TiviDivider,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        if (!isMultiPlaylist) {
            val groups = playlistSections.firstOrNull()?.groups.orEmpty()
            items(
                items = groups,
                key = { grp -> "grp_$grp" }
            ) { groupName ->
                val isPinned = pinnedCategories.contains(groupName)
                SidebarGroupRow(
                    label = groupName,
                    selected = selectedCategory == groupName,
                    indented = false,
                    leadingIcon = if (isPinned) Icons.Default.PushPin else null,
                    leadingIconTint = TiviAccentBlue,
                    onClick = { onSelectCategory(groupName) },
                    focusRequester = if (selectedCategory == groupName) selectedGroupFocusRequester else null
                )
            }
        } else {
            playlistSections.forEach { section ->
                val isExpanded = expandedPlaylists[section.sourceId] ?: true
                item(key = "pl_hdr_${section.sourceId}") {
                    SidebarPlaylistHeaderRow(
                        title = section.sourceName,
                        expanded = isExpanded,
                        onClick = { onTogglePlaylistExpanded(section.sourceId) }
                    )
                }
                if (isExpanded) {
                    items(
                        items = section.groups,
                        key = { grp -> "pl_grp_${section.sourceId}_$grp" }
                    ) { groupName ->
                        val groupId = sourceGroupCategoryId(section.sourceId, groupName)
                        val isPinned = pinnedCategories.contains(groupName)
                        SidebarGroupRow(
                            label = groupName,
                            selected = selectedCategory == groupId,
                            indented = true,
                            leadingIcon = if (isPinned) Icons.Default.PushPin else null,
                            leadingIconTint = TiviAccentBlue,
                            onClick = { onSelectCategory(groupId) },
                            focusRequester = if (selectedCategory == groupId) selectedGroupFocusRequester else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarPlaylistHeaderRow(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (focused) TiviWhiteFocus else Color.Transparent)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (focused) TiviFocusInk else Color(0xFFE6ECF5),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "Collapse $title" else "Expand $title",
            tint = if (focused) TiviFocusInk else TiviMutedText,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SidebarGroupRow(
    label: String,
    selected: Boolean,
    indented: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = TiviMutedText,
    trailingCount: Int? = null,
    focusRequester: FocusRequester? = null,
    testTag: String? = null
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    focused -> TiviWhiteFocus
                    selected -> TiviCellActiveSurface.copy(alpha = 0.7f)
                    else -> Color.Transparent
                }
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = if (indented) 18.dp else 12.dp,
                end = 12.dp,
                top = 9.dp,
                bottom = 9.dp
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (focused) TiviFocusInk else leadingIconTint,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = if (focused || selected) FontWeight.Medium else FontWeight.Normal
            ),
            color = when {
                focused -> TiviFocusInk
                selected -> Color.White
                else -> Color(0xFFB4BECE)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingCount != null) {
            Text(
                text = trailingCount.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = if (focused) TiviFocusInk.copy(alpha = 0.72f) else TiviMutedText
            )
        }
    }
}

@Composable
private fun EmptyLiveTvState(
    title: String,
    body: String,
    actionLabel: String,
    actionTestTag: String,
    onAction: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TiviGuideCanvas)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.LiveTv,
                contentDescription = null,
                tint = TiviAccentBlue,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = TiviMutedText,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlatTextActionButton(
                label = actionLabel,
                primary = true,
                onClick = onAction,
                testTag = actionTestTag
            )
        }
    }
}

@Composable
private fun FlatTextActionButton(
    label: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    testTag: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    focused -> TiviWhiteFocus
                    primary -> TiviAccentBlue
                    else -> TiviCellSurface
                }
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (focused || primary) TiviFocusInk else Color.White
        )
    }
}

@Composable
private fun EmptyChannelsPanel(
    selectedCategory: String,
    kidsMode: Boolean = false,
    hasSearchQuery: Boolean = false
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(TiviGuideCanvas)
            .padding(24.dp)
    ) {
        Text(
            text = when {
                selectedCategory == "FAVORITES" -> "No favorite channels yet. Star any channel to pin it here."
                selectedCategory == "RECENT" -> "Watch any live channel and it will appear in Recent."
                kidsMode && !hasSearchQuery -> stringResource(R.string.kids_live_tv_empty_hint)
                else -> "No channels match your current filter."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TiviMutedText,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun FlatWebPortalsStrip(
    portals: List<IptvSource>,
    onOpenWebPortal: (title: String, url: String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TiviSidebarSurface)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = TiviAccentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.web_portals_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = TiviMutedText
                    )
                }
            }
            items(portals, key = { "web_portal_${it.id}" }) { portal ->
                var focused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (focused) TiviWhiteFocus else TiviCellSurface)
                        .onFocusChanged { focused = it.isFocused || it.hasFocus }
                        .clickable(role = Role.Button) { onOpenWebPortal(portal.name, portal.serverUrl) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("live_tv_web_portal_${portal.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        tint = if (focused) TiviFocusInk else TiviAccentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = portal.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = if (focused) TiviFocusInk else Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = WebPortalUrlValidator.extractDisplayHost(portal.serverUrl),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (focused) TiviFocusInk.copy(alpha = 0.72f) else TiviMutedText,
                        maxLines = 1
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = TiviDivider)
    }
}
