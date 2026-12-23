package com.example.ui.screens

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.IptvCategory
import com.example.data.model.IptvChannel
import com.example.data.model.IptvProgram
import com.example.ui.components.LocalIsTv
import com.example.ui.playback.LivePlaybackSession
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.TiviAccentBlue
import com.example.ui.theme.TiviCellActiveSurface
import com.example.ui.theme.TiviCellFocusedSurface
import com.example.ui.theme.TiviCellSurface
import com.example.ui.theme.TiviDivider
import com.example.ui.theme.TiviFocusInk
import com.example.ui.theme.TiviGuideCanvas
import com.example.ui.theme.TiviMutedText
import com.example.ui.theme.TiviSidebarSurface
import com.example.ui.theme.TiviWhiteFocus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val MINUTES_PER_HALF_HOUR = 30L
private const val HALF_HOUR_MS = MINUTES_PER_HALF_HOUR * 60_000L
private const val TIMELINE_SLOTS = 12 // 6 hours of scrollable EPG timeline
private const val EPG_HEADER_HEIGHT_DP = 36

fun formatEpgClock(timeMs: Long): String {
    if (timeMs <= 0L) return ""
    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    return fmt.format(Date(timeMs))
}

private fun formatEpgDateHeader(timeMs: Long): String {
    if (timeMs <= 0L) return ""
    val fmt = SimpleDateFormat("EEE, d MMM, h:mm a", Locale.getDefault())
    return fmt.format(Date(timeMs))
}

private fun formatRemainingMinutes(endMs: Long, nowMs: Long): String {
    if (endMs <= nowMs) return ""
    val mins = ((endMs - nowMs) / 60_000L).coerceAtLeast(1L)
    return if (mins >= 60L) {
        val h = mins / 60L
        val m = mins % 60L
        if (m == 0L) "${h}h" else "${h}h ${m}m"
    } else {
        "$mins min"
    }
}

/**
 * Flush, borderless TiviMate-inspired Top Preview Slot + Program Info stage.
 * Reports exact 16:9 preview slot coordinates so the single persistent PlayerView in [LiveTvScreen]
 * renders seamlessly inside this slot and expands to fullscreen without ever swapping surfaces.
 */
@Composable
fun TiviMateTopInfoAndPreviewBar(
    channel: IptvChannel?,
    nowMs: Long,
    isFavorite: Boolean,
    showLivePreview: Boolean,
    showChannelNumbers: Boolean,
    onPreviewSlotPositioned: (LayoutCoordinates) -> Unit,
    onPreviewFocusChanged: (Boolean) -> Unit = {},
    onPlayFullscreen: (IptvChannel) -> Unit,
    onToggleFavorite: (IptvChannel, Boolean) -> Unit,
    onOpenMultiView: (IptvChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val currentProg = remember(channel, nowMs) { channel?.currentProgram(nowMs) }
    val nextProg = remember(channel, nowMs) { channel?.nextProgram(nowMs) }
    val progress = remember(channel, nowMs) { channel?.liveProgressFraction(nowMs) }

    val previewHeight = if (isTv) 174.dp else 118.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TiviGuideCanvas)
            .padding(
                start = if (isTv) 16.dp else 12.dp,
                end = if (isTv) 20.dp else 12.dp,
                top = if (isTv) 12.dp else 8.dp,
                bottom = if (isTv) 12.dp else 8.dp
            )
            .testTag("tivimate_top_info_bar"),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 12.dp)
    ) {
        // Left: Crisp 16:9 Borderless Preview Target Slot (populated by the single persistent PlayerView)
        if (showLivePreview && channel != null) {
            var previewFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .height(previewHeight)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            onPreviewSlotPositioned(coords)
                        }
                    }
                    .then(
                        if (previewFocused) {
                            Modifier.border(2.dp, TiviWhiteFocus, RoundedCornerShape(4.dp))
                        } else {
                            Modifier
                        }
                    )
                    .onFocusChanged { state ->
                        val focusedNow = state.isFocused || state.hasFocus
                        previewFocused = focusedNow
                        onPreviewFocusChanged(focusedNow)
                    }
                    .clickable(role = Role.Button) { onPlayFullscreen(channel) }
                    .testTag("tivimate_live_preview_box"),
                contentAlignment = Alignment.Center
            ) {
                // Underlying persistent PlayerView aligns directly onto this slot
            }
        } else if (channel != null) {
            // Subtle matte logo tile when live preview is toggled off
            Box(
                modifier = Modifier
                    .size(if (isTv) 92.dp else 68.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(TiviCellSurface)
                    .clickable(role = Role.Button) { onPlayFullscreen(channel) },
                contentAlignment = Alignment.Center
            ) {
                IptvChannelLogoTile(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    size = if (isTv) 92.dp else 68.dp
                )
            }
        }

        // Right: Clean editorial program details (large title, muted time + thin progress + remaining min, synopsis)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = if (isTv) 2.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (channel == null) {
                Text(
                    text = "Select a channel",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.8f)
                )
                Text(
                    text = "Highlight any channel in the guide to preview it live with sound, or press OK to watch fullscreen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TiviMutedText,
                    maxLines = 2
                )
            } else {
                val mainTitle = currentProg?.title?.ifBlank { null }
                    ?: channel.nowPlayingTitle.ifBlank { null }
                    ?: channel.name

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = mainTitle,
                        style = (if (isTv) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium).copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-0.2).sp
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    // Unobtrusive flat favorite toggle (no bubble background)
                    var favFocused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (favFocused) TiviWhiteFocus else Color.Transparent)
                            .onFocusChanged { favFocused = it.isFocused || it.hasFocus }
                            .clickable(
                                role = Role.Button,
                                onClick = { onToggleFavorite(channel, isFavorite) }
                            )
                            .testTag("tivimate_header_fav_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                            tint = when {
                                favFocused -> TiviFocusInk
                                isFavorite -> BroadcastAmber
                                else -> TiviMutedText
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Metadata line: Time range + thin inline progress bar + remaining time
                val startMs = currentProg?.startTimeMs?.takeIf { it > 0L } ?: channel.nowStartMs
                val endMs = currentProg?.endTimeMs?.takeIf { it > 0L } ?: channel.nowEndMs
                val timeRange = if (startMs > 0L && endMs > startMs) {
                    "${formatEpgClock(startMs)} — ${formatEpgClock(endMs)}"
                } else {
                    buildString {
                        if (showChannelNumbers && channel.channelNumber > 0) {
                            append("${channel.channelNumber}  •  ")
                        }
                        append(channel.name)
                        if (channel.groupTitle.isNotBlank()) {
                            append("  •  ${channel.groupTitle}")
                        }
                    }
                }
                val remainingLabel = formatRemainingMinutes(endMs, nowMs)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = timeRange,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = TiviMutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (progress != null) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                                    .background(Color.White.copy(alpha = 0.72f))
                            )
                        }
                    }

                    if (remainingLabel.isNotBlank()) {
                        Text(
                            text = remainingLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = TiviMutedText,
                            maxLines = 1
                        )
                    }
                }

                // Clean 2-line program synopsis (or subtle Up Next / Channel fallback)
                val description = currentProg?.description?.ifBlank { null }
                    ?: channel.nowPlayingDescription.ifBlank { null }

                if (description != null) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        ),
                        color = TiviMutedText.copy(alpha = 0.85f),
                        maxLines = if (isTv) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else {
                    val nextLabel = nextProg?.let { np ->
                        val t = if (np.startTimeMs > 0L) "${formatEpgClock(np.startTimeMs)}  " else ""
                        "Next: $t${np.title}"
                    } ?: channel.nextPlayingTitle.takeIf { it.isNotBlank() }?.let { "Next: $it" }
                        ?: "${channel.name}  •  ${channel.sourceName}"

                    Text(
                        text = nextLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = TiviMutedText.copy(alpha = 0.75f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * Borderless live corner preview attached directly to the shared [LivePlaybackSession].
 * Plays with sound immediately and hands off seamlessly to fullscreen with zero reconnect or pause.
 */
@OptIn(UnstableApi::class)
@Composable
private fun LiveCornerPreviewPlayer(
    channel: IptvChannel,
    livePlaybackSession: LivePlaybackSession,
    preferredAudioLanguage: String,
    modifier: Modifier = Modifier
) {
    val isBuffering by livePlaybackSession.isBuffering.collectAsStateWithLifecycle()
    val errorMessage by livePlaybackSession.errorMessage.collectAsStateWithLifecycle()
    val activeKey by livePlaybackSession.activeChannelKey.collectAsStateWithLifecycle()

    var previewViewRef by remember { mutableStateOf<PlayerView?>(null) }

    // Smart debounce while rapidly scrolling down channels; instant if already tuned (e.g. Back from fullscreen)
    LaunchedEffect(channel.channelKey, channel.streamUrl) {
        if (channel.streamUrl.isBlank()) return@LaunchedEffect
        val alreadyTuned = livePlaybackSession.isChannelReady(channel.channelKey, channel.streamUrl)
        if (!alreadyTuned) {
            delay(240L)
        }
        livePlaybackSession.ensurePlaying(
            channelKey = channel.channelKey,
            streamUrl = channel.streamUrl,
            fallbackUrl = channel.fallbackStreamUrl,
            title = channel.name,
            muted = false,
            preferredAudioLanguage = preferredAudioLanguage
        )
        previewViewRef?.let {
            livePlaybackSession.attachView(it, LivePlaybackSession.SurfaceOwner.PREVIEW)
        }
    }

    // Safely detach ONLY if this preview view is still the active owner (never steals surface from fullscreen!)
    DisposableEffect(previewViewRef) {
        onDispose {
            previewViewRef?.let {
                livePlaybackSession.detachView(it, LivePlaybackSession.SurfaceOwner.PREVIEW)
            }
        }
    }

    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_live_preview_player, null, false) as PlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    livePlaybackSession.attachView(this, LivePlaybackSession.SurfaceOwner.PREVIEW)
                    previewViewRef = this
                }
            },
            update = { view ->
                previewViewRef = view
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && errorMessage == null && activeKey == channel.channelKey) {
            CircularProgressIndicator(
                color = TiviAccentBlue,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
        }

        if (errorMessage != null && activeKey == channel.channelKey) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TiviSidebarSurface),
                contentAlignment = Alignment.Center
            ) {
                IptvChannelLogoTile(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    size = 48.dp
                )
            }
        }
    }
}

/**
 * Flush, modern TiviMate-inspired EPG TV Guide Grid.
 * Features a sticky date/time header, continuous blue vertical NOW hairline with top dot,
 * plain channel numbers, active blue channel title + play triangle, and flat matte program blocks.
 */
@Composable
fun TiviMateEpgGrid(
    channels: List<IptvChannel>,
    focusedChannelKey: String?,
    favoriteKeys: Set<String>,
    nowMs: Long,
    showChannelNumbers: Boolean,
    listState: LazyListState,
    onFocusChannel: (IptvChannel) -> Unit,
    onPlayChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (IptvChannel, Boolean) -> Unit,
    activeChannelFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val density = LocalDensity.current
    val timelineScrollState = rememberScrollState()

    val slotWidthDp = if (isTv) 184.dp else 138.dp
    val channelColWidthDp = if (isTv) 220.dp else 142.dp
    val rowHeightDp = if (isTv) 50.dp else 46.dp

    // Anchor timeline start to the half-hour boundary just before "now" (gives left context like screenshot)
    val timelineStartMs = remember(nowMs / 60_000L) {
        val currentHalfHour = (nowMs / HALF_HOUR_MS) * HALF_HOUR_MS
        currentHalfHour - HALF_HOUR_MS
    }
    val timelineEndMs = timelineStartMs + TIMELINE_SLOTS * HALF_HOUR_MS

    val nowMinutesOffset = ((nowMs - timelineStartMs).toFloat() / 60_000f)
        .coerceIn(0f, (TIMELINE_SLOTS * MINUTES_PER_HALF_HOUR).toFloat())
    val nowOffsetDp = slotWidthDp * (nowMinutesOffset / MINUTES_PER_HALF_HOUR.toFloat())

    // Initial horizontal scroll positions the NOW indicator cleanly ~25% into the timeline (just like reference)
    LaunchedEffect(Unit) {
        val initialPx = with(density) { (nowOffsetDp - 78.dp).coerceAtLeast(0.dp).roundToPx() }
        timelineScrollState.scrollTo(initialPx)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TiviGuideCanvas)
            .testTag("tivimate_epg_grid")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sticky Date & Time Slot Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(EPG_HEADER_HEIGHT_DP.dp)
                    .background(TiviGuideCanvas),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left sticky date & current clock (e.g. "Fri, 14 Nov, 10:35 PM")
                Box(
                    modifier = Modifier
                        .width(channelColWidthDp)
                        .fillMaxHeight()
                        .padding(start = if (isTv) 16.dp else 10.dp, end = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = formatEpgDateHeader(nowMs),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = if (isTv) 13.sp else 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color(0xFFD5DCE8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right synced 30-minute time slot markers
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(timelineScrollState),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (slotIdx in 0 until TIMELINE_SLOTS) {
                        val slotMs = timelineStartMs + slotIdx * HALF_HOUR_MS
                        val isCurrentSlot = nowMs >= slotMs && nowMs < (slotMs + HALF_HOUR_MS)
                        Box(
                            modifier = Modifier
                                .width(slotWidthDp)
                                .fillMaxHeight()
                                .padding(start = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = formatEpgClock(slotMs),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = if (isTv) 13.sp else 11.sp,
                                    fontWeight = if (isCurrentSlot) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = if (isCurrentSlot) Color.White else TiviMutedText.copy(alpha = 0.58f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = TiviDivider)

            // Channel Rows + Synced Flat Matte EPG Program Blocks
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(channels, key = { "epg_${it.channelKey}" }) { channel ->
                    val isActiveChannel = channel.channelKey == focusedChannelKey
                    TiviMateEpgChannelRow(
                        channel = channel,
                        isActiveChannel = isActiveChannel,
                        isFavorite = favoriteKeys.contains(channel.channelKey),
                        showChannelNumbers = showChannelNumbers,
                        channelColWidthDp = channelColWidthDp,
                        slotWidthDp = slotWidthDp,
                        rowHeightDp = rowHeightDp,
                        timelineStartMs = timelineStartMs,
                        timelineEndMs = timelineEndMs,
                        nowMs = nowMs,
                        timelineScrollState = timelineScrollState,
                        activeFocusRequester = if (isActiveChannel) activeChannelFocusRequester else null,
                        onFocusChannel = { onFocusChannel(channel) },
                        onPlayChannel = { onPlayChannel(channel) },
                        onToggleFavorite = { onToggleFavorite(channel, favoriteKeys.contains(channel.channelKey)) }
                    )
                }
            }
        }

        // Continuous Vertical Blue NOW Hairline + Top Dot (exactly like the reference image)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val channelColPx = channelColWidthDp.toPx()
            val headerBottomPx = EPG_HEADER_HEIGHT_DP.dp.toPx()
            val nowX = channelColPx + nowOffsetDp.toPx() - timelineScrollState.value.toFloat()
            if (nowX >= channelColPx && nowX <= size.width) {
                // Continuous vertical NOW line down through all rows
                drawLine(
                    color = TiviAccentBlue.copy(alpha = 0.82f),
                    start = Offset(nowX, headerBottomPx),
                    end = Offset(nowX, size.height),
                    strokeWidth = 1.5.dp.toPx()
                )
                // Crisp blue dot sitting right on the header hairline
                drawCircle(
                    color = TiviAccentBlue,
                    radius = 3.2.dp.toPx(),
                    center = Offset(nowX, headerBottomPx)
                )
            }
        }
    }
}

@Composable
private fun TiviMateEpgChannelRow(
    channel: IptvChannel,
    isActiveChannel: Boolean,
    isFavorite: Boolean,
    showChannelNumbers: Boolean,
    channelColWidthDp: Dp,
    slotWidthDp: Dp,
    rowHeightDp: Dp,
    timelineStartMs: Long,
    timelineEndMs: Long,
    nowMs: Long,
    timelineScrollState: androidx.compose.foundation.ScrollState,
    activeFocusRequester: FocusRequester?,
    onFocusChannel: () -> Unit,
    onPlayChannel: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val isTv = LocalIsTv.current
    var channelFocused by remember { mutableStateOf(false) }

    val rowPrograms = remember(channel.programs, channel.nowPlayingTitle, timelineStartMs, timelineEndMs) {
        buildTimelinePrograms(channel, timelineStartMs, timelineEndMs, nowMs)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeightDp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Sticky Channel Column: Plain Number + Square Logo + Channel Name + Active Play Triangle
        Row(
            modifier = Modifier
                .width(channelColWidthDp)
                .fillMaxHeight()
                .then(if (activeFocusRequester != null) Modifier.focusRequester(activeFocusRequester) else Modifier)
                .clip(RoundedCornerShape(4.dp))
                .background(
                    when {
                        channelFocused -> TiviCellFocusedSurface
                        else -> Color.Transparent
                    }
                )
                .then(
                    if (channelFocused) {
                        Modifier.border(1.5.dp, TiviWhiteFocus, RoundedCornerShape(4.dp))
                    } else {
                        Modifier
                    }
                )
                .onFocusChanged { state ->
                    val isNowFocused = state.isFocused || state.hasFocus
                    channelFocused = isNowFocused
                    if (isNowFocused) onFocusChannel()
                }
                .clickable(
                    role = Role.Button,
                    onClick = {
                        onFocusChannel()
                        onPlayChannel()
                    }
                )
                .padding(start = if (isTv) 16.dp else 10.dp, end = 10.dp)
                .testTag("epg_channel_${channel.channelKey}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 7.dp)
        ) {
            if (showChannelNumbers) {
                Text(
                    text = channel.channelNumber.takeIf { it > 0 }?.toString() ?: "",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (isTv) 13.sp else 11.sp,
                        fontWeight = if (isActiveChannel) FontWeight.Medium else FontWeight.Normal
                    ),
                    color = if (isActiveChannel) TiviAccentBlue else TiviMutedText,
                    maxLines = 1,
                    modifier = Modifier.width(if (isTv) 26.dp else 20.dp)
                )
            }

            IptvChannelLogoTile(
                logoUrl = channel.logoUrl,
                channelName = channel.name,
                size = if (isTv) 34.dp else 28.dp
            )

            Text(
                text = channel.name,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = if (isTv) 14.sp else 12.sp,
                    fontWeight = if (isActiveChannel || channelFocused) FontWeight.Medium else FontWeight.Normal
                ),
                color = when {
                    isActiveChannel -> TiviAccentBlue
                    channelFocused -> Color.White
                    else -> Color(0xFFDDE3EE)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (isActiveChannel) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Currently previewing",
                    tint = TiviAccentBlue,
                    modifier = Modifier.size(15.dp)
                )
            } else if (isFavorite) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Favorite channel",
                    tint = BroadcastAmber.copy(alpha = 0.85f),
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        // Right Synced Flat Matte EPG Program Cells
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(timelineScrollState),
            verticalAlignment = Alignment.CenterVertically
        ) {
            rowPrograms.forEachIndexed { idx, slot ->
                val durationMin = ((slot.endMs - slot.startMs).coerceAtLeast(15 * 60_000L)) / 60_000f
                val cellWidthDp = slotWidthDp * (durationMin / MINUTES_PER_HALF_HOUR.toFloat())
                val isCurrentlyAiring = nowMs >= slot.startMs && nowMs < slot.endMs
                val isHighlightedActive = isActiveChannel && isCurrentlyAiring

                FlatEpgProgramCell(
                    title = slot.title,
                    widthDp = cellWidthDp,
                    isHighlightedActive = isHighlightedActive,
                    onFocus = onFocusChannel,
                    onClick = {
                        onFocusChannel()
                        onPlayChannel()
                    },
                    modifier = Modifier.testTag("epg_cell_${channel.channelKey}_$idx")
                )
            }
        }
    }
}

@Composable
private fun FlatEpgProgramCell(
    title: String,
    widthDp: Dp,
    isHighlightedActive: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }

    val bgColor = when {
        focused -> TiviCellFocusedSurface
        isHighlightedActive -> TiviCellActiveSurface
        else -> TiviCellSurface
    }

    Box(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .padding(end = 4.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .then(
                if (focused) {
                    Modifier.border(1.5.dp, TiviWhiteFocus, RoundedCornerShape(4.dp))
                } else {
                    Modifier
                }
            )
            .onFocusChanged { state ->
                val isNowFocused = state.isFocused || state.hasFocus
                focused = isNowFocused
                if (isNowFocused) onFocus()
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = if (focused || isHighlightedActive) FontWeight.Medium else FontWeight.Normal
            ),
            color = when {
                focused || isHighlightedActive -> Color.White
                else -> Color(0xFFB9C2D1)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class TimelineSlotItem(
    val title: String,
    val startMs: Long,
    val endMs: Long
)

private fun buildTimelinePrograms(
    channel: IptvChannel,
    timelineStartMs: Long,
    timelineEndMs: Long,
    nowMs: Long
): List<TimelineSlotItem> {
    val valid = channel.programs
        .filter { it.endTimeMs > timelineStartMs && it.startTimeMs < timelineEndMs }
        .sortedBy { it.startTimeMs }

    if (valid.isEmpty()) {
        val currentTitle = channel.nowPlayingTitle.ifBlank { channel.name }
        val nextTitle = channel.nextPlayingTitle.ifBlank { "Live Broadcast" }
        val currentHalf = ((nowMs / HALF_HOUR_MS) * HALF_HOUR_MS).coerceIn(timelineStartMs, timelineEndMs - HALF_HOUR_MS)
        val result = mutableListOf<TimelineSlotItem>()
        if (currentHalf > timelineStartMs) {
            result.add(TimelineSlotItem("No guide info", timelineStartMs, currentHalf))
        }
        val currentEnd = (currentHalf + HALF_HOUR_MS * 2).coerceAtMost(timelineEndMs)
        result.add(TimelineSlotItem(currentTitle, currentHalf, currentEnd))
        var cursor = currentEnd
        while (cursor < timelineEndMs) {
            val nextEnd = (cursor + HALF_HOUR_MS * 2).coerceAtMost(timelineEndMs)
            result.add(TimelineSlotItem(nextTitle, cursor, nextEnd))
            cursor = nextEnd
        }
        return result
    }

    val result = mutableListOf<TimelineSlotItem>()
    var cursor = timelineStartMs
    for (prog in valid) {
        val clampedStart = prog.startTimeMs.coerceAtLeast(timelineStartMs)
        val clampedEnd = prog.endTimeMs.coerceAtMost(timelineEndMs)
        if (clampedEnd <= cursor) continue
        if (clampedStart > cursor + 60_000L) {
            result.add(TimelineSlotItem("No information", cursor, clampedStart))
        }
        val actualStart = clampedStart.coerceAtLeast(cursor)
        result.add(TimelineSlotItem(prog.title.ifBlank { channel.name }, actualStart, clampedEnd))
        cursor = clampedEnd
    }
    if (cursor < timelineEndMs - 60_000L) {
        result.add(TimelineSlotItem("No information", cursor, timelineEndMs))
    }
    return result
}

/**
 * Clean flat matte Channel List View (modern replacement for the old bubbly card list).
 */
@Composable
fun TiviMateChannelList(
    channels: List<IptvChannel>,
    focusedChannelKey: String?,
    favoriteKeys: Set<String>,
    nowMs: Long,
    showChannelNumbers: Boolean,
    listState: LazyListState,
    onFocusChannel: (IptvChannel) -> Unit,
    onPlayChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (IptvChannel, Boolean) -> Unit,
    onOpenMultiView: (IptvChannel) -> Unit,
    activeChannelFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
        modifier = modifier
            .fillMaxSize()
            .background(TiviGuideCanvas)
            .testTag("tivimate_channel_list")
    ) {
        items(channels, key = { "list_${it.channelKey}" }) { channel ->
            val isFav = favoriteKeys.contains(channel.channelKey)
            val isActive = channel.channelKey == focusedChannelKey
            val currentProg = remember(channel, nowMs) { channel.currentProgram(nowMs) }
            val progress = remember(channel, nowMs) { channel.liveProgressFraction(nowMs) }
            val showTitle = currentProg?.title?.ifBlank { null }
                ?: channel.nowPlayingTitle.ifBlank { null }
                ?: channel.groupTitle
            var rowFocused by remember { mutableStateOf(false) }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .then(
                            if (isActive && activeChannelFocusRequester != null) {
                                Modifier.focusRequester(activeChannelFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                        .background(
                            when {
                                rowFocused -> TiviCellFocusedSurface
                                isActive -> TiviCellActiveSurface.copy(alpha = 0.65f)
                                else -> Color.Transparent
                            }
                        )
                        .then(
                            if (rowFocused) {
                                Modifier.border(1.5.dp, TiviWhiteFocus, RoundedCornerShape(4.dp))
                            } else {
                                Modifier
                            }
                        )
                        .onFocusChanged { state ->
                            val isNowFocused = state.isFocused || state.hasFocus
                            rowFocused = isNowFocused
                            if (isNowFocused) onFocusChannel(channel)
                        }
                        .clickable(role = Role.Button) {
                            onFocusChannel(channel)
                            onPlayChannel(channel)
                        }
                        .padding(horizontal = 16.dp)
                        .testTag("channel_list_row_${channel.channelKey}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (showChannelNumbers) {
                        Text(
                            text = channel.channelNumber.takeIf { it > 0 }?.toString() ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isActive) TiviAccentBlue else TiviMutedText,
                            modifier = Modifier.width(28.dp)
                        )
                    }

                    IptvChannelLogoTile(
                        logoUrl = channel.logoUrl,
                        channelName = channel.name,
                        size = 34.dp
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = channel.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isActive || rowFocused) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = if (isActive) TiviAccentBlue else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Now previewing",
                                    tint = TiviAccentBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = showTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = TiviMutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (progress != null) {
                                Box(
                                    modifier = Modifier
                                        .width(44.dp)
                                        .height(2.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                                            .background(TiviAccentBlue.copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }

                    // Subtle flat Multi-View & Favorite actions (zero circular bubble chrome)
                    FlatIconAction(
                        icon = Icons.Default.GridView,
                        contentDescription = "Open in Multi-View",
                        tint = TiviMutedText,
                        onClick = { onOpenMultiView(channel) }
                    )
                    FlatIconAction(
                        icon = if (isFav) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFav) "Remove from favorites" else "Add to favorites",
                        tint = if (isFav) BroadcastAmber else TiviMutedText,
                        onClick = { onToggleFavorite(channel, isFav) }
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = TiviDivider.copy(alpha = 0.65f))
            }
        }
    }
}

@Composable
private fun FlatIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .background(if (focused) TiviWhiteFocus else Color.Transparent)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (focused) TiviFocusInk else tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun IptvChannelLogoTile(
    logoUrl: String,
    channelName: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF151A24)),
        contentAlignment = Alignment.Center
    ) {
        if (logoUrl.isNotBlank()) {
            AsyncImage(
                model = logoUrl,
                contentDescription = channelName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Default.LiveTv,
                contentDescription = channelName,
                tint = TiviMutedText,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}

/**
 * Clean flat dark dialog for pinning and hiding channel groups.
 */
@Composable
fun ManageIptvGroupsDialog(
    categories: List<IptvCategory>,
    channelCountsByGroup: Map<String, Int>,
    pinnedCategories: Set<String>,
    hiddenCategories: Set<String>,
    onTogglePin: (String) -> Unit,
    onToggleHide: (String) -> Unit,
    onUnhideAll: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = TiviSidebarSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, TiviDivider),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .fillMaxHeight(0.82f)
                .testTag("manage_groups_dialog")
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Manage Groups",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                            color = Color.White
                        )
                        Text(
                            text = "Pin favorite groups to the top or hide categories you don't watch.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TiviMutedText
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hiddenCategories.isNotEmpty()) {
                            var unhideFocused by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (unhideFocused) TiviWhiteFocus else TiviCellSurface)
                                    .onFocusChanged { unhideFocused = it.isFocused || it.hasFocus }
                                    .clickable(role = Role.Button, onClick = onUnhideAll)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Show All (${hiddenCategories.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (unhideFocused) TiviFocusInk else Color.White
                                )
                            }
                        }
                        FlatIconAction(
                            icon = Icons.Default.Close,
                            contentDescription = "Close group manager",
                            tint = Color.White,
                            onClick = onDismiss
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 1.dp, color = TiviDivider)

                LazyColumn(
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(categories, key = { "mg_${it.name}" }) { cat ->
                        val isPinned = pinnedCategories.contains(cat.name)
                        val isHidden = hiddenCategories.contains(cat.name)
                        val count = channelCountsByGroup[cat.name] ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (isHidden) TiviMutedText.copy(alpha = 0.55f) else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$count channels" +
                                        (if (isPinned) "  •  Pinned" else "") +
                                        (if (isHidden) "  •  Hidden" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPinned) TiviAccentBlue else TiviMutedText
                                )
                            }
                            FlatIconAction(
                                icon = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (isPinned) "Unpin ${cat.name}" else "Pin ${cat.name}",
                                tint = if (isPinned) TiviAccentBlue else TiviMutedText,
                                onClick = { onTogglePin(cat.name) }
                            )
                            FlatIconAction(
                                icon = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isHidden) "Show ${cat.name}" else "Hide ${cat.name}",
                                tint = if (isHidden) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.85f),
                                onClick = { onToggleHide(cat.name) }
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = TiviDivider.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}
