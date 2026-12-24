package com.example.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import coil.compose.AsyncImage
import com.example.data.model.IptvChannel
import com.example.livetv.playback.Media3LivePlayback
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFilterChip
import com.example.ui.components.TvFocusCircleButton
import com.example.ui.components.TvFocusableContainer
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceBright
import com.example.ui.theme.SlateSurfaceVariant
import java.util.Locale

@Composable
fun MultiViewScreen(
    allChannels: List<IptvChannel>,
    favoriteKeys: Set<String>,
    initialChannelKey: String,
    onOpenFullscreen: (IptvChannel) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    var screenCount by remember { mutableIntStateOf(2) } // 2 or 4 screens
    var activeAudioSlot by remember { mutableIntStateOf(0) }
    var pickerSlotIndex by remember { mutableStateOf<Int?>(null) }

    val slotChannels = remember(allChannels, initialChannelKey) {
        val initialList = mutableListOf<IptvChannel?>()
        val first = allChannels.firstOrNull { it.channelKey == initialChannelKey } ?: allChannels.firstOrNull()
        val rest = allChannels.filter { it.channelKey != first?.channelKey }
        initialList.add(first)
        initialList.add(rest.getOrNull(0))
        initialList.add(rest.getOrNull(1))
        initialList.add(rest.getOrNull(2))
        mutableStateListOf<IptvChannel?>().apply { addAll(initialList) }
    }

    BackHandler {
        if (pickerSlotIndex != null) {
            pickerSlotIndex = null
        } else {
            onBack()
        }
    }

    LaunchedEffect(screenCount) {
        if (activeAudioSlot >= screenCount) {
            activeAudioSlot = 0
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .padding(horizontal = if (isTv) 16.dp else 10.dp, vertical = 10.dp)
            .testTag("multiview_screen"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Top Multi-View Control Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TvFocusCircleButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Exit Multi-View",
                size = 44.dp,
                iconSize = 20.dp,
                defaultContainerColor = SlateSurfaceVariant,
                onClick = onBack,
                modifier = Modifier.testTag("multiview_back_button")
            )

            if (isTv) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = null,
                            tint = CinemaCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Multi-View Live TV",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = "Focus or tap any screen for audio • Slot ${activeAudioSlot + 1} audio active",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val activeChannel = slotChannels.getOrNull(activeAudioSlot)
            Row(
                modifier = Modifier
                    .then(if (!isTv) Modifier.weight(1f).horizontalScroll(rememberScrollState()) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionPill(
                    text = "2 Screens",
                    icon = Icons.Default.ViewColumn,
                    primary = screenCount == 2,
                    onClick = { screenCount = 2 },
                    modifier = Modifier.testTag("multiview_2_button")
                )
                TvActionPill(
                    text = "4 Screens",
                    icon = Icons.Default.GridView,
                    primary = screenCount == 4,
                    onClick = { screenCount = 4 },
                    modifier = Modifier.testTag("multiview_4_button")
                )
                TvActionPill(
                    text = "Change Ch",
                    icon = Icons.Default.SwapHoriz,
                    primary = false,
                    onClick = { pickerSlotIndex = activeAudioSlot },
                    modifier = Modifier.testTag("multiview_change_channel_button")
                )
                if (activeChannel != null) {
                    TvActionPill(
                        text = "Fullscreen",
                        icon = Icons.Default.Fullscreen,
                        primary = true,
                        onClick = { onOpenFullscreen(activeChannel) },
                        modifier = Modifier.testTag("multiview_fullscreen_button")
                    )
                }
            }
        }

        // Split-Screen Grid: keep panes 0 & 1 mounted in the same tree so toggling 2 <-> 4 screens
        // never tears down or reconnects the first two live streams.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MultiViewPane(
                    slotIndex = 0,
                    screenCount = screenCount,
                    channel = slotChannels.getOrNull(0),
                    isAudioActive = activeAudioSlot == 0,
                    onActivateAudio = { activeAudioSlot = 0 },
                    onChangeChannel = { pickerSlotIndex = 0 },
                    onExpandFullscreen = { ch -> onOpenFullscreen(ch) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                MultiViewPane(
                    slotIndex = 1,
                    screenCount = screenCount,
                    channel = slotChannels.getOrNull(1),
                    isAudioActive = activeAudioSlot == 1,
                    onActivateAudio = { activeAudioSlot = 1 },
                    onChangeChannel = { pickerSlotIndex = 1 },
                    onExpandFullscreen = { ch -> onOpenFullscreen(ch) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
            if (screenCount == 4) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MultiViewPane(
                        slotIndex = 2,
                        screenCount = screenCount,
                        channel = slotChannels.getOrNull(2),
                        isAudioActive = activeAudioSlot == 2,
                        onActivateAudio = { activeAudioSlot = 2 },
                        onChangeChannel = { pickerSlotIndex = 2 },
                        onExpandFullscreen = { ch -> onOpenFullscreen(ch) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    MultiViewPane(
                        slotIndex = 3,
                        screenCount = screenCount,
                        channel = slotChannels.getOrNull(3),
                        isAudioActive = activeAudioSlot == 3,
                        onActivateAudio = { activeAudioSlot = 3 },
                        onChangeChannel = { pickerSlotIndex = 3 },
                        onExpandFullscreen = { ch -> onOpenFullscreen(ch) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

    val pickingSlot = pickerSlotIndex
    if (pickingSlot != null) {
        MultiViewChannelPickerDialog(
            slotNumber = pickingSlot + 1,
            channels = allChannels,
            favoriteKeys = favoriteKeys,
            currentChannelKey = slotChannels.getOrNull(pickingSlot)?.channelKey.orEmpty(),
            onSelectChannel = { selected ->
                if (pickingSlot in slotChannels.indices) {
                    slotChannels[pickingSlot] = selected
                    activeAudioSlot = pickingSlot
                }
                pickerSlotIndex = null
            },
            onDismiss = { pickerSlotIndex = null }
        )
    }
}

/**
 * RAM-aware Multi-View buffer profile: keeps enough live cushion (6-14s on low-RAM TVs,
 * 10-20s on normal devices) to prevent constant micro-rebuffers across 2-4 simultaneous
 * streams, while staying far smaller than ExoPlayer's 50s default to avoid TV memory pressure.
 */
@OptIn(UnstableApi::class)
private fun createMultiViewLoadControl(context: Context): DefaultLoadControl {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val isLowMemoryDevice = activityManager?.isLowRamDevice == true ||
        (activityManager?.memoryClass ?: 0) in 1..255

    val minBufferMs = if (isLowMemoryDevice) 6_000 else 10_000
    val maxBufferMs = if (isLowMemoryDevice) 14_000 else 20_000

    return DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            minBufferMs,
            maxBufferMs,
            1_200, // bufferForPlaybackMs: enough initial cushion to avoid immediate rebuffer loops
            2_500  // bufferForPlaybackAfterRebufferMs: rebuild solid cushion after any network dip
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiViewPane(
    slotIndex: Int,
    screenCount: Int,
    channel: IptvChannel?,
    isAudioActive: Boolean,
    onActivateAudio: () -> Unit,
    onChangeChannel: () -> Unit,
    onExpandFullscreen: (IptvChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // Key playback UI states to slotIndex (matching exoPlayer's lifetime) so the listener
    // attached in DisposableEffect(exoPlayer) ALWAYS updates the exact state read by the UI
    // even after the user swaps channels in this slot.
    var rawBuffering by remember(slotIndex) { mutableStateOf(channel != null) }
    var hasRenderedFirstFrame by remember(slotIndex) { mutableStateOf(false) }
    var showBufferingSpinner by remember(slotIndex) { mutableStateOf(channel != null) }
    var streamError by remember(slotIndex) { mutableStateOf(false) }
    var hasDoneInitialStagger by remember(slotIndex) { mutableStateOf(false) }
    var isAppInBackground by remember(slotIndex) { mutableStateOf(false) }

    val latestAudioActive by rememberUpdatedState(isAudioActive)
    val latestChannelUrl by rememberUpdatedState(channel?.streamUrl.orEmpty())
    val latestChannelName by rememberUpdatedState(channel?.name.orEmpty())

    val exoPlayer = remember(slotIndex) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setUserAgent("StreamSync/1.0 Android")
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setAllowedVideoJoiningTimeMs(3_000L)
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setExceedVideoConstraintsIfNecessary(true)
                .build()
        }
        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(httpFactory))
            .setLoadControl(createMultiViewLoadControl(context))
            .build()
            .apply {
                // Prevent 2-4 simultaneous streams from fighting over Android TV refresh-rate hints.
                videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    streamError = false
                    rawBuffering = false
                } else {
                    rawBuffering = playbackState == Player.STATE_BUFFERING && !exoPlayer.isPlaying
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                rawBuffering = false
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    hasRenderedFirstFrame = true
                    rawBuffering = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                streamError = true
                rawBuffering = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Pause all Multi-View players immediately when the user presses Home or backgrounds the app,
    // and cleanly resume at the live edge when returning to the foreground.
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isAppInBackground = true
                    exoPlayer.volume = 0f
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (isAppInBackground) {
                        isAppInBackground = false
                        exoPlayer.volume = if (latestAudioActive) 1.0f else 0.0f
                        if (latestChannelUrl.isNotBlank()) {
                            streamError = false
                            hasRenderedFirstFrame = false
                            rawBuffering = true
                            Media3LivePlayback.play(exoPlayer, latestChannelUrl, latestChannelName)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Debounce mid-playback buffering spinner so brief live-segment hiccups never flash a wheel
    // over actively playing video, while initial tuning and genuine stalls still show feedback.
    LaunchedEffect(rawBuffering, hasRenderedFirstFrame, channel?.streamUrl, streamError, isAppInBackground) {
        if (channel == null || streamError || !rawBuffering || isAppInBackground) {
            showBufferingSpinner = false
        } else if (!hasRenderedFirstFrame) {
            showBufferingSpinner = true
        } else {
            delay(750L)
            if (rawBuffering && !isAppInBackground) {
                showBufferingSpinner = true
            }
        }
    }

    // Disable captions/text and cap adaptive HLS quality to fit split-screen tile dimensions.
    // Keep audio tracks attached (muted via volume = 0f) so live MPEG-TS/HLS panes keep stable
    // audio-clock sync and never stall/freeze on muted slots until clicked.
    LaunchedEffect(exoPlayer, screenCount) {
        val maxWidth = if (screenCount >= 4) 960 else 1280
        val maxHeight = if (screenCount >= 4) 540 else 720
        val maxBitrate = if (screenCount >= 4) 3_500_000 else 6_000_000
        val maxFrameRate = if (screenCount >= 4) 30 else 60
        val currentParams = exoPlayer.trackSelectionParameters
        val needsTrackUpdate =
            !currentParams.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) ||
            currentParams.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO) ||
            currentParams.maxVideoWidth != maxWidth ||
            currentParams.maxVideoHeight != maxHeight ||
            currentParams.maxVideoBitrate != maxBitrate ||
            currentParams.maxVideoFrameRate != maxFrameRate
        if (needsTrackUpdate) {
            exoPlayer.trackSelectionParameters = currentParams
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .setMaxVideoSize(maxWidth, maxHeight)
                .setMaxVideoBitrate(maxBitrate)
                .setMaxVideoFrameRate(maxFrameRate)
                .build()
        }
    }

    LaunchedEffect(exoPlayer, isAudioActive, isAppInBackground) {
        exoPlayer.volume = if (isAudioActive && !isAppInBackground) 1.0f else 0.0f
    }

    LaunchedEffect(channel?.streamUrl) {
        streamError = false
        hasRenderedFirstFrame = false
        val url = channel?.streamUrl.orEmpty()
        if (url.isBlank()) {
            exoPlayer.stop()
            rawBuffering = false
            showBufferingSpinner = false
        } else {
            rawBuffering = true
            showBufferingSpinner = true
            // Stagger initial multi-stream startup slightly so decoders and HTTP handshakes
            // initialize cleanly one-by-one instead of spiking CPU/network simultaneously.
            if (!hasDoneInitialStagger) {
                hasDoneInitialStagger = true
                if (slotIndex > 0) {
                    delay(slotIndex * 220L)
                }
            }
            if (!isAppInBackground) {
                Media3LivePlayback.play(exoPlayer, url, channel?.name.orEmpty())
            }
        }
    }

    // Lightweight live stall-recovery & state self-healing watchdog:
    // keeps buffering UI strictly synced with actual player state and auto-nudges a live pane
    // if it stays stuck buffering/stalled for >10s (up to 3 retries per channel).
    LaunchedEffect(exoPlayer, channel?.streamUrl, isAppInBackground) {
        val url = channel?.streamUrl.orEmpty()
        if (url.isBlank() || isAppInBackground) return@LaunchedEffect
        var stalledSec = 0
        var retries = 0
        while (true) {
            delay(1_000L)
            if (isAppInBackground || streamError) {
                stalledSec = 0
                continue
            }
            val playingNow = exoPlayer.isPlaying
            val state = exoPlayer.playbackState
            if (playingNow || state == Player.STATE_READY) {
                if (playingNow) hasRenderedFirstFrame = true
                rawBuffering = false
                stalledSec = 0
            } else if (state == Player.STATE_BUFFERING || state == Player.STATE_ENDED) {
                rawBuffering = true
                stalledSec++
                if (stalledSec >= 10 && retries < 3) {
                    retries++
                    stalledSec = 0
                    Media3LivePlayback.play(exoPlayer, url, channel?.name.orEmpty())
                }
            }
        }
    }

    TvFocusableContainer(
        onClick = {
            if (!isAudioActive) {
                onActivateAudio()
            } else if (channel != null) {
                onChangeChannel()
            } else {
                onChangeChannel()
            }
        },
        // Use unclipped RectangleShape + 1.0f scale so SurfaceView stays on Android TV's
        // zero-copy rectangular hardware overlay path without GPU rounded-mask compositing.
        shape = RectangleShape,
        defaultContainerColor = SlateSurface,
        focusedContainerColor = SlateSurface,
        defaultBorderColor = if (isAudioActive) BroadcastAmber else Color.White.copy(alpha = 0.16f),
        focusedBorderColor = CinemaCyan,
        focusedScale = 1.0f,
        modifier = modifier
            .onFocusChanged { if (it.isFocused) onActivateAudio() }
            .testTag("multiview_pane_$slotIndex")
    ) { isFocused ->
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            if (channel != null && !streamError) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            keepScreenOn = true
                            isFocusable = false
                            isFocusableInTouchMode = false
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (channel == null) Icons.Default.Add else Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = if (channel == null) CinemaCyan else BroadcastAmber,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (channel == null) "Select Channel for Screen ${slotIndex + 1}" else "${channel.name} stream unavailable",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
            }

            if (showBufferingSpinner && channel != null && !streamError) {
                CircularProgressIndicator(
                    color = BroadcastAmber,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.Center)
                )
            }

            // Top Overlay Bar: Channel Pill + Quick Expand button in one Row so long channel names
            // ellipsize cleanly without ever colliding with the fullscreen icon on narrow phones.
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isAudioActive) BroadcastAmber else Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isAudioActive) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (isAudioActive) "Audio active" else "Muted",
                            tint = if (isAudioActive) BroadcastAmber else Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = channel?.let {
                                if (it.channelNumber > 0) "#${it.channelNumber} ${it.name}" else it.name
                            } ?: "Screen ${slotIndex + 1}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (channel != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape
                    ) {
                        TvFocusCircleButton(
                            icon = Icons.Default.Fullscreen,
                            contentDescription = "Expand ${channel.name} fullscreen",
                            size = 34.dp,
                            iconSize = 18.dp,
                            defaultContainerColor = Color.Transparent,
                            onClick = { onExpandFullscreen(channel) }
                        )
                    }
                }
            }

            // Bottom hint when focused
            if (isFocused) {
                Surface(
                    color = CinemaCyan.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (isAudioActive) "OK: Swap Channel" else "OK: Switch Audio Here",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = ObsidianBackground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiViewChannelPickerDialog(
    slotNumber: Int,
    channels: List<IptvChannel>,
    favoriteKeys: Set<String>,
    currentChannelKey: String,
    onSelectChannel: (IptvChannel) -> Unit,
    onDismiss: () -> Unit
) {
    val groups = remember(channels) {
        channels.map { it.groupTitle }.filter { it.isNotBlank() }.distinct().sorted()
    }
    var selectedGroup by remember { mutableStateOf("ALL") }
    val filtered = remember(channels, selectedGroup, favoriteKeys) {
        when (selectedGroup) {
            "ALL" -> channels
            "FAVORITES" -> channels.filter { favoriteKeys.contains(it.channelKey) }
            else -> channels.filter { it.groupTitle == selectedGroup }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = SlateSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 580.dp)
                .padding(16.dp)
                .testTag("multiview_channel_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .height(420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Choose Channel for Screen $slotNumber",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    TvFocusCircleButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close picker",
                        size = 40.dp,
                        iconSize = 18.dp,
                        defaultContainerColor = SlateSurfaceVariant,
                        onClick = onDismiss
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    item(key = "mvp_all") {
                        TvFilterChip(
                            label = "All (${channels.size})",
                            selected = selectedGroup == "ALL",
                            onClick = { selectedGroup = "ALL" }
                        )
                    }
                    item(key = "mvp_fav") {
                        TvFilterChip(
                            label = "Favorites (${favoriteKeys.size})",
                            selected = selectedGroup == "FAVORITES",
                            leadingIcon = Icons.Default.Star,
                            accentColor = BroadcastAmber,
                            onClick = { selectedGroup = "FAVORITES" }
                        )
                    }
                    items(groups, key = { "mvp_grp_$it" }) { grp ->
                        TvFilterChip(
                            label = grp,
                            selected = selectedGroup == grp,
                            onClick = { selectedGroup = grp }
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filtered, key = { it.channelKey }) { ch ->
                        val isCurrent = ch.channelKey == currentChannelKey
                        TvFocusableContainer(
                            onClick = { onSelectChannel(ch) },
                            shape = RoundedCornerShape(10.dp),
                            defaultContainerColor = if (isCurrent) CinemaCyan.copy(alpha = 0.16f) else SlateSurfaceVariant,
                            focusedContainerColor = SlateSurfaceBright,
                            focusedBorderColor = CinemaCyan,
                            focusedScale = 1.015f,
                            modifier = Modifier.fillMaxWidth()
                        ) { _ ->
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (ch.channelNumber > 0) {
                                    Text(
                                        text = "#${ch.channelNumber}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = CinemaCyan
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(ObsidianBackground),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (ch.logoUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = ch.logoUrl,
                                            contentDescription = ch.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(3.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.LiveTv,
                                            contentDescription = null,
                                            tint = BroadcastAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (ch.nowPlayingTitle.isNotBlank()) {
                                        Text(
                                            text = ch.nowPlayingTitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CinemaCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
