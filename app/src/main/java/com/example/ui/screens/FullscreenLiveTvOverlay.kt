package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.data.model.IptvChannel
import com.example.data.settings.LiveChannelPreviewStore
import com.example.data.settings.LocalKaiSettings
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFocusCircleButton
import com.example.ui.playback.LivePlaybackSession
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.theme.ProfilePickerFocusRing
import com.example.ui.theme.TiviAccentBlue
import kotlinx.coroutines.delay

/**
 * Zero-lag Fullscreen Live TV HUD & remote-control overlay rendered directly above the
 * single persistent [LivePlaybackSession] PlayerView inside [LiveTvScreen].
 *
 * Because it never navigates away from [LiveTvScreen] and never swaps PlayerView surfaces,
 * entering fullscreen has zero black screen and pressing Back returns to the guide in <16ms.
 */
@OptIn(UnstableApi::class)
@Composable
fun FullscreenLiveTvOverlay(
    channel: IptvChannel,
    allChannels: List<IptvChannel>,
    favoriteKeys: Set<String>,
    recentChannelKeys: List<String>,
    previousChannelKey: String,
    nowMs: Long,
    resizeMode: Int,
    onChangeResizeMode: (Int) -> Unit,
    livePlaybackSession: LivePlaybackSession,
    onSwitchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (IptvChannel, Boolean) -> Unit,
    onOpenMultiView: (IptvChannel) -> Unit,
    onExitFullscreen: () -> Unit,
    orderedCategoryNames: List<String> = emptyList(),
    pinnedCategories: Set<String> = emptySet(),
    hiddenCategories: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val kaiSettings = LocalKaiSettings.current
    val colors = MaterialTheme.colorScheme

    val isBuffering by livePlaybackSession.isBuffering.collectAsStateWithLifecycle()
    val isPlaying by livePlaybackSession.isPlaying.collectAsStateWithLifecycle()
    val errorMessage by livePlaybackSession.errorMessage.collectAsStateWithLifecycle()
    val timeshiftState by livePlaybackSession.timeshiftState.collectAsStateWithLifecycle()
    val timeshiftSeekStepSec = kaiSettings.seekStepSeconds.coerceIn(10, 30)

    val openedAtMs = remember { System.currentTimeMillis() }
    var controlsVisible by remember { mutableStateOf(false) }
    var lastInteractionTick by remember { mutableIntStateOf(0) }
    var showMiniGuide by remember { mutableStateOf(false) }
    var showZapBanner by remember(channel.channelKey) { mutableStateOf(true) }
    var zapBannerTick by remember { mutableIntStateOf(0) }
    var numberInputBuffer by remember { mutableStateOf("") }
    var toastText by remember { mutableStateOf<String?>(null) }
    var toastTick by remember { mutableIntStateOf(0) }
    var hasHudFocus by remember { mutableStateOf(false) }

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val errorBackFocusRequester = remember { FocusRequester() }

    val previousChannel = remember(previousChannelKey, allChannels, channel.channelKey) {
        if (previousChannelKey.isBlank() || previousChannelKey == channel.channelKey) null
        else allChannels.firstOrNull { it.channelKey == previousChannelKey }
    }
    val recentChannels = remember(recentChannelKeys, previousChannelKey, allChannels, channel.channelKey) {
        resolveRecentLiveChannels(
            recentChannelKeys = recentChannelKeys,
            allChannels = allChannels,
            currentChannelKey = channel.channelKey,
            previousChannelKey = previousChannelKey
        )
    }
    LaunchedEffect(Unit) {
        LiveChannelPreviewStore.ensureLoaded(context)
    }
    val liveChannelSnapshots by LiveChannelPreviewStore.snapshots.collectAsStateWithLifecycle()
    val isFavorite = favoriteKeys.contains(channel.channelKey)

    // Hide system bars only on phones/tablets; Android TV has no system bars so avoid relayout lag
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

    val bumpControls: () -> Unit = {
        controlsVisible = true
        lastInteractionTick++
    }

    val zapByOffset: (Int) -> Unit = { delta ->
        if (allChannels.size > 1) {
            val currentIdx = allChannels.indexOfFirst { it.channelKey == channel.channelKey }
                .takeIf { it >= 0 } ?: 0
            val nextIdx = (currentIdx + delta + allChannels.size) % allChannels.size
            val nextCh = allChannels[nextIdx]
            controlsVisible = false
            showMiniGuide = false
            showZapBanner = true
            zapBannerTick++
            onSwitchChannel(nextCh)
        }
    }

    val togglePlayPause: () -> Unit = {
        val player = livePlaybackSession.getOrCreatePlayer(kaiSettings.preferredAudioLanguage)
        if (player.isPlaying) {
            player.pause()
        } else {
            player.playWhenReady = true
            player.play()
        }
        livePlaybackSession.refreshTimeshiftState()
        bumpControls()
    }

    val rewindTimeshift: () -> Unit = {
        if (livePlaybackSession.seekTimeshiftBy(-timeshiftSeekStepSec * 1_000L)) {
            val behind = livePlaybackSession.timeshiftState.value.behindLiveMs
            toastText = if (behind > 0L) {
                "Rewind -${timeshiftSeekStepSec}s  •  -${formatTimeshiftClock(behind)}"
            } else {
                "Rewind -${timeshiftSeekStepSec}s"
            }
            toastTick++
            bumpControls()
        }
    }

    val forwardTimeshift: () -> Unit = {
        if (livePlaybackSession.seekTimeshiftBy(timeshiftSeekStepSec * 1_000L)) {
            val updated = livePlaybackSession.timeshiftState.value
            toastText = if (updated.isBehindLive) {
                "Forward +${timeshiftSeekStepSec}s  •  -${formatTimeshiftClock(updated.behindLiveMs)}"
            } else {
                "Back to LIVE"
            }
            toastTick++
            bumpControls()
        }
    }

    val jumpToLive: () -> Unit = {
        if (livePlaybackSession.jumpToLive()) {
            toastText = "Jumped to LIVE"
            toastTick++
            bumpControls()
        }
    }

    // Keep live timeshift offset & buffered duration ticking smoothly while fullscreen is open
    LaunchedEffect(channel.channelKey) {
        while (true) {
            livePlaybackSession.refreshTimeshiftState()
            delay(500L)
        }
    }

    // Auto-hide zap banner after 3s
    LaunchedEffect(showZapBanner, zapBannerTick, channel.channelKey) {
        if (showZapBanner) {
            delay(3_000L)
            showZapBanner = false
        }
    }

    // Auto-hide brief status toast
    LaunchedEffect(toastTick) {
        if (toastText != null) {
            delay(1_200L)
            toastText = null
        }
    }

    // Auto-hide HUD while playing
    LaunchedEffect(controlsVisible, isPlaying, lastInteractionTick, errorMessage, kaiSettings.hudAutoHideSeconds) {
        if (controlsVisible && isPlaying && errorMessage == null) {
            delay(kaiSettings.hudAutoHideSeconds * 1_000L)
            controlsVisible = false
        }
    }

    // Numeric channel input (0-9)
    LaunchedEffect(numberInputBuffer, allChannels) {
        if (numberInputBuffer.isNotBlank()) {
            delay(1_200L)
            val targetNum = numberInputBuffer.toIntOrNull()
            val match = targetNum?.let { num ->
                allChannels.firstOrNull { it.channelNumber == num }
                    ?: allChannels.getOrNull(num - 1)
            }
            numberInputBuffer = ""
            if (match != null && match.channelKey != channel.channelKey) {
                controlsVisible = false
                showMiniGuide = false
                showZapBanner = true
                zapBannerTick++
                onSwitchChannel(match)
            } else if (match == null) {
                toastText = "Channel #$targetNum not found"
                toastTick++
            }
        }
    }

    // Route TV focus cleanly to fullscreen root or open controls
    LaunchedEffect(controlsVisible, showMiniGuide, errorMessage) {
        when {
            errorMessage != null -> {
                delay(60L)
                runCatching { errorBackFocusRequester.requestFocus() }
            }
            showMiniGuide -> Unit // Mini-guide requests its own focus
            controlsVisible -> {
                delay(50L)
                runCatching { playPauseFocusRequester.requestFocus() }
            }
            else -> {
                hasHudFocus = false
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    // Instant Back handling: close mini-guide -> hide user-opened HUD -> exit fullscreen immediately
    BackHandler(enabled = true) {
        when {
            showMiniGuide -> {
                showMiniGuide = false
                runCatching { rootFocusRequester.requestFocus() }
            }
            controlsVisible && errorMessage == null -> {
                controlsVisible = false
                runCatching { rootFocusRequester.requestFocus() }
            }
            else -> onExitFullscreen()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (showMiniGuide) return@onPreviewKeyEvent false

                // Numeric remote channel entry (0-9)
                if (allChannels.isNotEmpty()) {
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
                        if (numberInputBuffer.length < 4) numberInputBuffer += digit
                        return@onPreviewKeyEvent true
                    }
                }

                when (keyEvent.key) {
                    Key.ChannelUp, Key.PageUp -> {
                        zapByOffset(1)
                        true
                    }
                    Key.ChannelDown, Key.PageDown -> {
                        zapByOffset(-1)
                        true
                    }
                    Key.Guide -> {
                        if (allChannels.isNotEmpty()) {
                            controlsVisible = false
                            showMiniGuide = true
                            true
                        } else false
                    }
                    Key.MediaPlayPause, Key.Spacebar -> {
                        if (errorMessage == null) {
                            togglePlayPause()
                            true
                        } else false
                    }
                    Key.MediaPause -> {
                        if (errorMessage == null) {
                            val player = livePlaybackSession.getOrCreatePlayer(kaiSettings.preferredAudioLanguage)
                            if (player.isPlaying) player.pause()
                            livePlaybackSession.refreshTimeshiftState()
                            bumpControls()
                            true
                        } else false
                    }
                    Key.MediaPlay -> {
                        if (errorMessage == null) {
                            val player = livePlaybackSession.getOrCreatePlayer(kaiSettings.preferredAudioLanguage)
                            player.playWhenReady = true
                            player.play()
                            livePlaybackSession.refreshTimeshiftState()
                            bumpControls()
                            true
                        } else false
                    }
                    Key.MediaRewind -> {
                        if (errorMessage == null && timeshiftState.isActive) {
                            rewindTimeshift()
                            true
                        } else false
                    }
                    Key.MediaFastForward -> {
                        if (errorMessage == null && timeshiftState.isActive) {
                            forwardTimeshift()
                            true
                        } else false
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (errorMessage != null) return@onPreviewKeyEvent false
                        // Ignore key repeat right as fullscreen opens from clicking a channel
                        if (System.currentTimeMillis() - openedAtMs < 240L) return@onPreviewKeyEvent true
                        if (!controlsVisible) {
                            bumpControls()
                            return@onPreviewKeyEvent true
                        }
                        if (!hasHudFocus) {
                            runCatching { playPauseFocusRequester.requestFocus() }
                            return@onPreviewKeyEvent true
                        }
                        lastInteractionTick++
                        false
                    }
                    Key.DirectionUp -> {
                        if (!controlsVisible) {
                            zapByOffset(1)
                            true
                        } else {
                            lastInteractionTick++
                            false
                        }
                    }
                    Key.DirectionDown -> {
                        if (!controlsVisible) {
                            zapByOffset(-1)
                            true
                        } else {
                            lastInteractionTick++
                            false
                        }
                    }
                    Key.DirectionLeft -> {
                        if (!controlsVisible) {
                            if (allChannels.isNotEmpty()) {
                                showMiniGuide = true
                            } else {
                                bumpControls()
                            }
                            true
                        } else {
                            lastInteractionTick++
                            false
                        }
                    }
                    Key.DirectionRight -> {
                        if (!controlsVisible) {
                            bumpControls()
                            true
                        } else {
                            lastInteractionTick++
                            false
                        }
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    when {
                        showMiniGuide -> showMiniGuide = false
                        controlsVisible && errorMessage == null -> controlsVisible = false
                        else -> bumpControls()
                    }
                }
            }
            .testTag("live_fullscreen_overlay")
    ) {
        // Only show spinner when genuinely buffering AND NOT actively playing
        if (isBuffering && !isPlaying && errorMessage == null) {
            CircularProgressIndicator(
                color = TiviAccentBlue,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Subtle persistent pill when paused with Timeshift active and HUD hidden
        AnimatedVisibility(
            visible = !isPlaying && !isBuffering && !controlsVisible && !showMiniGuide && errorMessage == null && timeshiftState.isActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(horizontal = if (isTv) 32.dp else 16.dp, vertical = if (isTv) 22.dp else 12.dp)
        ) {
            Surface(
                color = HomeObsidianCanvas.copy(alpha = 0.84f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, BroadcastAmber.copy(alpha = 0.8f)),
                modifier = Modifier.testTag("live_timeshift_paused_pill")
            ) {
                Text(
                    text = if (timeshiftState.behindLiveMs > 0L) {
                        "PAUSED  •  -${formatTimeshiftClock(timeshiftState.behindLiveMs)} behind live  •  Buffer ${formatTimeshiftClock(timeshiftState.bufferedDurationMs)}"
                    } else {
                        "PAUSED  •  BUFFERING LIVE (${formatTimeshiftClock(timeshiftState.bufferedDurationMs)})"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        // Brief toast (aspect ratio or channel lookup feedback)
        AnimatedVisibility(
            visible = toastText != null && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 64.dp)
        ) {
            toastText?.let { msg ->
                Surface(
                    color = HomeObsidianCanvas.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ProfilePickerFocusRing.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Error card
        if (errorMessage != null) {
            Surface(
                color = HomeObsidianCanvas.copy(alpha = 0.88f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Stream Error",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.error
                    )
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    TvActionPill(
                        text = "Back to Guide",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        primary = true,
                        onClick = onExitFullscreen,
                        modifier = Modifier
                            .focusRequester(errorBackFocusRequester)
                            .testTag("player_error_back_button")
                    )
                }
            }
        }

        // Auto-hiding Fullscreen Live TV HUD (matches VOD translucent Hulu-style aesthetics)
        AnimatedVisibility(
            visible = controlsVisible && errorMessage == null && !showMiniGuide,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            LiveTvPlayerHudOverlay(
                channel = channel,
                fallbackTitle = channel.name,
                fallbackSubtitle = channel.groupTitle,
                nowMs = nowMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                resizeMode = resizeMode,
                hasPreviousChannel = previousChannel != null,
                canZapChannels = allChannels.size > 1,
                showGuideAction = allChannels.isNotEmpty(),
                showMultiViewAction = true,
                showFavoriteAction = true,
                playPauseFocusRequester = playPauseFocusRequester,
                onBack = onExitFullscreen,
                onTogglePlayPause = togglePlayPause,
                onPrevChannel = { zapByOffset(-1) },
                onNextChannel = { zapByOffset(1) },
                onOpenGuide = {
                    controlsVisible = false
                    showMiniGuide = true
                },
                onLastChannel = previousChannel?.let { prev ->
                    {
                        controlsVisible = false
                        showZapBanner = true
                        zapBannerTick++
                        onSwitchChannel(prev)
                    }
                },
                onOpenMultiView = { onOpenMultiView(channel) },
                onToggleFavorite = {
                    onToggleFavorite(channel, isFavorite)
                    bumpControls()
                },
                onCycleAspectRatio = {
                    val next = when (resizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    onChangeResizeMode(next)
                    toastText = when (next) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Aspect: Fit"
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Aspect: Zoom"
                        else -> "Aspect: Fill"
                    }
                    toastTick++
                    bumpControls()
                },
                recentChannels = recentChannels,
                channelSnapshots = liveChannelSnapshots,
                onSelectRecentChannel = { selectedChannel ->
                    controlsVisible = false
                    showZapBanner = true
                    zapBannerTick++
                    onSwitchChannel(selectedChannel)
                },
                timeshiftState = timeshiftState,
                timeshiftSeekStepSeconds = timeshiftSeekStepSec,
                onRewindTimeshift = rewindTimeshift,
                onForwardTimeshift = forwardTimeshift,
                onJumpToLive = jumpToLive,
                onSeekTimeshiftFraction = { fraction ->
                    if (livePlaybackSession.seekTimeshiftToFraction(fraction)) {
                        bumpControls()
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .onFocusChanged { hasHudFocus = it.hasFocus }
            )
        }

        // Brief Zap Banner on entering fullscreen or zapping channels
        AnimatedVisibility(
            visible = showZapBanner && !controlsVisible && !showMiniGuide && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(horizontal = if (isTv) 28.dp else 14.dp, vertical = if (isTv) 22.dp else 14.dp)
        ) {
            LiveTvZapBanner(
                channel = channel,
                nowMs = nowMs
            )
        }

        // Numeric channel entry HUD (0-9 remote keys)
        AnimatedVisibility(
            visible = numberInputBuffer.isNotBlank() && !showMiniGuide,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(24.dp)
        ) {
            val targetNum = numberInputBuffer.toIntOrNull()
            val previewMatch = targetNum?.let { num ->
                allChannels.firstOrNull { it.channelNumber == num } ?: allChannels.getOrNull(num - 1)
            }
            ChannelNumberInputOsd(
                digits = numberInputBuffer,
                matchedChannelName = previewMatch?.name
            )
        }

        // Left-edge translucent Mini-Guide drawer (D-pad Left or Guide key)
        AnimatedVisibility(
            visible = showMiniGuide,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
        ) {
            LiveTvMiniGuideDrawer(
                channels = allChannels,
                currentChannelKey = channel.channelKey,
                favoriteKeys = favoriteKeys,
                recentKeys = recentChannelKeys,
                nowMs = nowMs,
                orderedCategoryNames = orderedCategoryNames,
                pinnedCategories = pinnedCategories,
                hiddenCategories = hiddenCategories,
                onSelectChannel = { selectedCh ->
                    showMiniGuide = false
                    controlsVisible = false
                    showZapBanner = true
                    zapBannerTick++
                    onSwitchChannel(selectedCh)
                },
                onClose = {
                    showMiniGuide = false
                    runCatching { rootFocusRequester.requestFocus() }
                }
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
