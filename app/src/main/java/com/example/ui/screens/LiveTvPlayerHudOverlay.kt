package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.IptvChannel
import com.example.data.settings.LiveChannelPreviewStore
import com.example.data.settings.LiveChannelSnapshot
import androidx.compose.ui.input.pointer.pointerInput
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvFocusCircleButton
import com.example.ui.components.noIndicationClickable
import com.example.ui.playback.LiveTimeshiftUiState
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.ProfilePickerFocusRing
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Resolves up to [maxItems] recently watched live channels (putting [previousChannelKey] first
 * for instant "Last Ch" switching, and excluding [currentChannelKey]).
 */
internal fun resolveRecentLiveChannels(
    recentChannelKeys: List<String>,
    allChannels: List<IptvChannel>,
    currentChannelKey: String?,
    previousChannelKey: String? = null,
    maxItems: Int = 5
): List<IptvChannel> {
    if (allChannels.isEmpty() || maxItems <= 0) return emptyList()
    val byKey = allChannels.associateBy { it.channelKey }
    val orderedKeys = buildList {
        if (!previousChannelKey.isNullOrBlank()) add(previousChannelKey)
        addAll(recentChannelKeys)
    }
    return orderedKeys
        .asSequence()
        .filter { it.isNotBlank() && it != currentChannelKey }
        .distinct()
        .mapNotNull { byKey[it] }
        .take(maxItems)
        .toList()
}

/**
 * Extracts lightweight quality/format badges (e.g., 4K, FHD, HD, 60FPS) from live channel titles
 * or live Media3 technical badges so the Live TV HUD matches the crisp outlined badge strip on VOD.
 */
internal fun deriveLiveChannelBadges(
    channel: IptvChannel?,
    technicalBadges: VodTechnicalBadges = VodTechnicalBadges()
): List<String> = buildList {
    val tech = technicalBadges.asBadgeList()
    if (tech.isNotEmpty()) {
        addAll(tech)
        return@buildList
    }
    val upper = channel?.name.orEmpty().uppercase()
    when {
        Regex("\\b(4K|UHD|2160P)\\b").containsMatchIn(upper) -> add("4K")
        Regex("\\b(FHD|1080P)\\b").containsMatchIn(upper) -> add("FHD")
        Regex("\\b(HD|720P)\\b").containsMatchIn(upper) -> add("HD")
    }
    if (Regex("\\b60\\s*FPS\\b").containsMatchIn(upper)) {
        add("60FPS")
    }
    if (Regex("\\bHEVC\\b").containsMatchIn(upper)) {
        add("HEVC")
    }
}

internal fun formatLiveProgramRemaining(nowMs: Long, endMs: Long): String {
    if (endMs <= nowMs) return "LIVE"
    val minsLeft = ((endMs - nowMs) / 60_000L).coerceAtLeast(1L)
    return if (minsLeft >= 60L) {
        val h = minsLeft / 60L
        val m = minsLeft % 60L
        if (m > 0L) "- ${h}h ${m}m" else "- ${h}h"
    } else {
        "- ${minsLeft}m"
    }
}

internal fun formatTimeshiftClock(durationMs: Long): String {
    val totalSec = (durationMs / 1_000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

private data class LiveHudActionSpec(
    val id: String,
    val focusRequester: FocusRequester,
    val content: @Composable (Modifier) -> Unit
)

/**
 * Translucent Hulu-inspired Live TV Player HUD Overlay matching [VodPlayerHudOverlay] aesthetics.
 *
 * - Soft transparent top & bottom atmospheric vignettes keep the live video completely unobstructed.
 * - Top-left floating channel logo, bold shadowed title, now-playing program subtitle, and crisp
 *   outlined status/quality badges ([LIVE], [CH #], [HD]/[4K], [PAUSED]).
 * - Bottom translucent live program progress track (same sleek thin white line + vertical tick
 *   geometry as VOD) with clock window, remaining time, and Up Next line.
 * - Bottom row of frosted circular glass actions with shadowed labels underneath and full D-pad
 *   Left/Right focus chaining.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveTvPlayerHudOverlay(
    channel: IptvChannel?,
    fallbackTitle: String,
    fallbackSubtitle: String,
    nowMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    resizeMode: Int,
    hasPreviousChannel: Boolean,
    canZapChannels: Boolean,
    showGuideAction: Boolean,
    showMultiViewAction: Boolean,
    showFavoriteAction: Boolean,
    showTracksAction: Boolean = false,
    subtitlesEnabled: Boolean = false,
    technicalBadges: VodTechnicalBadges = VodTechnicalBadges(),
    playPauseFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevChannel: (() -> Unit)?,
    onNextChannel: (() -> Unit)?,
    onOpenGuide: (() -> Unit)?,
    onLastChannel: (() -> Unit)?,
    onOpenMultiView: (() -> Unit)?,
    onToggleFavorite: (() -> Unit)?,
    onOpenTracks: (() -> Unit)? = null,
    onCycleAspectRatio: () -> Unit,
    recentChannels: List<IptvChannel> = emptyList(),
    channelSnapshots: Map<String, LiveChannelSnapshot> = emptyMap(),
    onSelectRecentChannel: ((IptvChannel) -> Unit)? = null,
    timeshiftState: LiveTimeshiftUiState = LiveTimeshiftUiState(),
    timeshiftSeekStepSeconds: Int = 15,
    onRewindTimeshift: (() -> Unit)? = null,
    onForwardTimeshift: (() -> Unit)? = null,
    onJumpToLive: (() -> Unit)? = null,
    onSeekTimeshiftFraction: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val horizontalPad = if (isTv) 44.dp else 18.dp
    val topPad = if (isTv) 28.dp else 14.dp
    val bottomPad = if (isTv) 26.dp else 14.dp
    val displayRecentChannels = remember(recentChannels, channel?.channelKey) {
        recentChannels
            .filter { it.channelKey != channel?.channelKey }
            .distinctBy { it.channelKey }
            .take(5)
    }
    val hasRecentStrip = displayRecentChannels.isNotEmpty() && onSelectRecentChannel != null
    val firstRecentFocus = remember { FocusRequester() }

    val channelTitle = channel?.name?.ifBlank { fallbackTitle } ?: fallbackTitle
    val currentProg = remember(channel, nowMs) { channel?.currentProgram(nowMs) }
    val nextProg = remember(channel, nowMs) { channel?.nextProgram(nowMs) }
    val progress = remember(channel, nowMs) { channel?.liveProgressFraction(nowMs) }

    val nowProgramTitle = currentProg?.title?.ifBlank { null }
        ?: channel?.nowPlayingTitle?.ifBlank { null }
        ?: fallbackSubtitle.ifBlank { null }
        ?: channel?.groupTitle?.ifBlank { null }
        ?: "Live Broadcast"

    val startMs = currentProg?.startTimeMs?.takeIf { it > 0L } ?: (channel?.nowStartMs ?: 0L)
    val endMs = currentProg?.endTimeMs?.takeIf { it > 0L } ?: (channel?.nowEndMs ?: 0L)
    val hasScheduleWindow = startMs > 0L && endMs > startMs
    val clockWindowText = if (hasScheduleWindow) {
        "${formatEpgClock(startMs)} – ${formatEpgClock(endMs)}"
    } else {
        "LIVE"
    }
    val remainingLabel = if (hasScheduleWindow && endMs > nowMs) {
        formatLiveProgramRemaining(nowMs, endMs)
    } else {
        "LIVE"
    }
    val nextLabel = nextProg?.title?.ifBlank { null }
        ?: channel?.nextPlayingTitle?.ifBlank { null }
        ?: ""

    val qualityBadges = remember(channel?.name, technicalBadges) {
        deriveLiveChannelBadges(channel, technicalBadges)
    }
    val aspectLabel = when (resizeMode) {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
        else -> "Fit"
    }

    val circleSmall = if (isTv) 46.dp else 42.dp
    val iconSmall = if (isTv) 22.dp else 20.dp
    val circlePrimary = if (isTv) 54.dp else 48.dp
    val iconPrimary = if (isTv) 28.dp else 25.dp

    // Persistent FocusRequesters for smooth left-to-right D-pad traversal across the bottom row
    val guideFocus = remember { FocusRequester() }
    val lastChFocus = remember { FocusRequester() }
    val prevChFocus = remember { FocusRequester() }
    val rewindFocus = remember { FocusRequester() }
    val forwardFocus = remember { FocusRequester() }
    val jumpLiveFocus = remember { FocusRequester() }
    val nextChFocus = remember { FocusRequester() }
    val multiViewFocus = remember { FocusRequester() }
    val favFocus = remember { FocusRequester() }
    val tracksFocus = remember { FocusRequester() }
    val aspectFocus = remember { FocusRequester() }

    val leftActions = buildList {
        if (showGuideAction && onOpenGuide != null) {
            add(
                LiveHudActionSpec("guide", guideFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.CalendarViewWeek,
                        label = "Guide",
                        contentDescription = "Open Channel Guide",
                        circleSize = circleSmall,
                        iconSize = iconSmall,
                        onClick = onOpenGuide,
                        modifier = mod.testTag("player_live_guide_button")
                    )
                }
            )
        }
        if (hasPreviousChannel && onLastChannel != null) {
            add(
                LiveHudActionSpec("last_ch", lastChFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.History,
                        label = "Last Ch",
                        contentDescription = "Return to Previous Channel",
                        circleSize = circleSmall,
                        iconSize = iconSmall,
                        onClick = onLastChannel,
                        modifier = mod.testTag("player_last_channel_button")
                    )
                }
            )
        }
    }

    val centerActions = buildList {
        if (canZapChannels && onPrevChannel != null) {
            add(
                LiveHudActionSpec("prev_ch", prevChFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.KeyboardArrowDown,
                        label = "Ch -",
                        contentDescription = "Previous Channel",
                        circleSize = circleSmall,
                        iconSize = iconSmall + 2.dp,
                        onClick = onPrevChannel,
                        modifier = mod.testTag("player_channel_down_button")
                    )
                }
            )
        }
        if (timeshiftState.isActive && onRewindTimeshift != null) {
            add(
                LiveHudActionSpec("timeshift_rewind", rewindFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.FastRewind,
                        label = "-${timeshiftSeekStepSeconds}s",
                        contentDescription = "Rewind $timeshiftSeekStepSeconds seconds",
                        circleSize = circleSmall,
                        iconSize = iconSmall,
                        onClick = onRewindTimeshift,
                        modifier = mod.testTag("player_live_rewind_button")
                    )
                }
            )
        }
        add(
            LiveHudActionSpec("play_pause", playPauseFocusRequester) { mod ->
                VodHudCircleAction(
                    icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    label = if (isPlaying) "Pause" else "Play",
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    circleSize = circlePrimary,
                    iconSize = iconPrimary,
                    emphasizePrimary = true,
                    onClick = onTogglePlayPause,
                    modifier = mod.testTag("player_play_pause_button")
                )
            }
        )
        if (timeshiftState.isActive && onForwardTimeshift != null) {
            add(
                LiveHudActionSpec("timeshift_forward", forwardFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.FastForward,
                        label = "+${timeshiftSeekStepSeconds}s",
                        contentDescription = "Fast forward $timeshiftSeekStepSeconds seconds",
                        circleSize = circleSmall,
                        iconSize = iconSmall,
                        onClick = onForwardTimeshift,
                        modifier = mod.testTag("player_live_forward_button")
                    )
                }
            )
        }
        if (timeshiftState.isActive && timeshiftState.isBehindLive && onJumpToLive != null) {
            add(
                LiveHudActionSpec("timeshift_go_live", jumpLiveFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.SkipNext,
                        label = stringResource(R.string.live_timeshift_go_live),
                        contentDescription = "Jump to Live",
                        circleSize = circleSmall,
                        iconSize = iconSmall + 2.dp,
                        defaultIconTint = CinemaCyan,
                        onClick = onJumpToLive,
                        modifier = mod.testTag("player_live_jump_live_button")
                    )
                }
            )
        }
        if (canZapChannels && onNextChannel != null) {
            add(
                LiveHudActionSpec("next_ch", nextChFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.KeyboardArrowUp,
                        label = "Ch +",
                        contentDescription = "Next Channel",
                        circleSize = circleSmall,
                        iconSize = iconSmall + 2.dp,
                        onClick = onNextChannel,
                        modifier = mod.testTag("player_channel_up_button")
                    )
                }
            )
        }
    }

    val rightActions = buildList {
        if (showMultiViewAction && onOpenMultiView != null) {
            add(
                LiveHudActionSpec("multiview", multiViewFocus) { mod ->
                    VodHudCircleAction(
                        icon = Icons.Default.GridView,
                        label = "Multi-View",
                        contentDescription = "Open Multi-View",
                        circleSize = circleSmall,
                        iconSize = iconSmall,
                        onClick = onOpenMultiView,
                        modifier = mod.testTag("player_live_multiview_button")
                    )
                }
            )
        }
        if (showFavoriteAction && onToggleFavorite != null) {
            add(
                LiveHudActionSpec("favorite", favFocus) { mod ->
                    VodHudCircleAction(
                        icon = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                        label = if (isFavorite) "Saved" else "Favorite",
                        contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                        circleSize = circleSmall,
                        iconSize = iconSmall,
                        defaultIconTint = if (isFavorite) BroadcastAmber else Color.White,
                        onClick = onToggleFavorite,
                        modifier = mod.testTag("player_live_fav_button")
                    )
                }
            )
        }
        if (showTracksAction && onOpenTracks != null) {
            add(
                LiveHudActionSpec("tracks", tracksFocus) { mod ->
                    VodHudCircleAction(
                        icon = if (subtitlesEnabled) Icons.Default.ClosedCaption else Icons.Default.Audiotrack,
                        label = "Tracks",
                        contentDescription = "Audio and Subtitles",
                        circleSize = circleSmall,
                        iconSize = iconSmall,
                        onClick = onOpenTracks,
                        modifier = mod.testTag("player_tracks_button")
                    )
                }
            )
        }
        add(
            LiveHudActionSpec("aspect", aspectFocus) { mod ->
                VodHudCircleAction(
                    icon = Icons.Default.AspectRatio,
                    label = aspectLabel,
                    contentDescription = "Cycle Aspect Ratio",
                    circleSize = circleSmall,
                    iconSize = iconSmall,
                    onClick = onCycleAspectRatio,
                    modifier = mod.testTag("player_aspect_ratio_button")
                )
            }
        )
    }

    val orderedActions = leftActions + centerActions + rightActions
    val focusChainById = remember(orderedActions.map { it.id }) {
        orderedActions.mapIndexed { index, spec ->
            val leftReq = orderedActions.getOrNull(index - 1)?.focusRequester
            val rightReq = orderedActions.getOrNull(index + 1)?.focusRequester
            spec.id to (leftReq to rightReq)
        }.toMap()
    }

    @Composable
    fun RenderAction(spec: LiveHudActionSpec) {
        val (leftReq, rightReq) = focusChainById[spec.id] ?: (null to null)
        val navModifier = Modifier
            .focusRequester(spec.focusRequester)
            .focusProperties {
                if (leftReq != null) left = leftReq
                if (rightReq != null) right = rightReq
                if (hasRecentStrip) up = firstRecentFocus
            }
        spec.content(navModifier)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("live_hud_overlay")
    ) {
        // Soft, airy transparent atmospheric scrims matching VodPlayerHudOverlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.62f),
                        0.26f to Color.Black.copy(alpha = 0.24f),
                        0.50f to Color.Black.copy(alpha = 0.08f),
                        0.72f to Color.Black.copy(alpha = 0.36f),
                        1.0f to Color.Black.copy(alpha = 0.82f)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            // Top-Left Floating Channel Identity, Current Program & Crisp Outlined Badges
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = topPad),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!isTv) {
                    TvFocusCircleButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Guide",
                        size = 42.dp,
                        iconSize = 20.dp,
                        defaultContainerColor = Color.White.copy(alpha = 0.16f),
                        onClick = onBack,
                        modifier = Modifier.testTag("player_back_button")
                    )
                }

                if (channel != null && channel.logoUrl.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.32f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        IptvChannelLogoTile(
                            logoUrl = channel.logoUrl,
                            channelName = channel.name,
                            size = if (isTv) 48.dp else 40.dp,
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = channelTitle,
                        style = (if (isTv) {
                            MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        }).copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.65f),
                                offset = Offset(0f, 2f),
                                blurRadius = 8f
                            )
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("live_hud_title")
                    )

                    if (nowProgramTitle.isNotBlank()) {
                        Text(
                            text = nowProgramTitle,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = if (isTv) 15.sp else 13.sp,
                                fontWeight = FontWeight.Medium,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.6f),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 6f
                                )
                            ),
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("live_hud_program")
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("live_hud_badges")
                    ) {
                        // Crisp LIVE or BEHIND LIVE badge with luminous indicator dot
                        val isBehindLiveBadge = timeshiftState.isActive && timeshiftState.isBehindLive
                        val liveBadgeAccent = if (isBehindLiveBadge) BroadcastAmber else ProfilePickerFocusRing
                        Surface(
                            color = if (isBehindLiveBadge) BroadcastAmber.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(1.2.dp, liveBadgeAccent.copy(alpha = 0.92f)),
                            modifier = Modifier.testTag("live_hud_timeshift_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.5.dp)
                                        .clip(CircleShape)
                                        .background(liveBadgeAccent)
                                )
                                Text(
                                    text = if (isBehindLiveBadge) {
                                        "-${formatTimeshiftClock(timeshiftState.behindLiveMs)} ${stringResource(R.string.live_timeshift_behind_live_suffix)}"
                                    } else {
                                        "LIVE"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }

                        if (timeshiftState.isActive && timeshiftState.bufferedDurationMs >= 5_000L) {
                            OutlinedTechBadge(
                                text = "BUFFER ${formatTimeshiftClock(timeshiftState.bufferedDurationMs)}",
                                borderColor = CinemaCyan.copy(alpha = 0.72f),
                                textColor = Color.White.copy(alpha = 0.94f),
                                containerColor = CinemaCyan.copy(alpha = 0.14f)
                            )
                        } else if (!timeshiftState.statusNote.isNullOrBlank()) {
                            OutlinedTechBadge(
                                text = timeshiftState.statusNote.uppercase(),
                                borderColor = BroadcastAmber.copy(alpha = 0.65f),
                                textColor = Color.White.copy(alpha = 0.88f)
                            )
                        }

                        if (channel != null && channel.channelNumber > 0) {
                            OutlinedTechBadge(text = "CH ${channel.channelNumber}")
                        }

                        qualityBadges.forEach { badge ->
                            OutlinedTechBadge(text = badge)
                        }

                        val groupLabel = channel?.groupTitle?.trim().orEmpty()
                        if (groupLabel.isNotBlank() && groupLabel.length <= 24) {
                            OutlinedTechBadge(
                                text = groupLabel.uppercase(),
                                borderColor = Color.White.copy(alpha = 0.55f),
                                textColor = Color.White.copy(alpha = 0.9f)
                            )
                        }

                        if (!isPlaying) {
                            OutlinedTechBadge(
                                text = "PAUSED",
                                borderColor = ProfilePickerFocusRing.copy(alpha = 0.85f),
                                containerColor = Color.White.copy(alpha = 0.16f)
                            )
                        }
                    }
                }
            }

            // Bottom Recent Channels Quick-Switch Strip + Live Program Progress + Circular Glass Action Row
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .padding(bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 12.dp)
            ) {
                if (hasRecentStrip && onSelectRecentChannel != null) {
                    LiveHudRecentChannelsStrip(
                        recentChannels = displayRecentChannels,
                        channelSnapshots = channelSnapshots,
                        nowMs = nowMs,
                        firstCardFocusRequester = firstRecentFocus,
                        downTargetFocusRequester = playPauseFocusRequester,
                        isTv = isTv,
                        onSelectChannel = onSelectRecentChannel
                    )
                }

                if (timeshiftState.isActive && timeshiftState.bufferedDurationMs >= 3_000L) {
                    LiveTimeshiftBufferStrip(
                        timeshiftState = timeshiftState,
                        isTv = isTv,
                        onSeekFraction = onSeekTimeshiftFraction
                    )
                }

                LiveProgramProgressStrip(
                    nowProgramTitle = nowProgramTitle,
                    clockWindowText = clockWindowText,
                    remainingLabel = remainingLabel,
                    nextLabel = nextLabel,
                    fallbackGroup = channel?.groupTitle?.ifBlank { "Live TV" } ?: "Live TV",
                    progressFraction = progress,
                    isTv = isTv,
                    hasRecentStrip = hasRecentStrip
                )

                if (isTv) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            leftActions.forEach { RenderAction(it) }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(if (timeshiftState.isActive) 16.dp else 24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            centerActions.forEach { RenderAction(it) }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rightActions.forEach { RenderAction(it) }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        orderedActions.forEach { RenderAction(it) }
                    }
                }
            }
        }
    }
}

/**
 * Compact rolling timeshift scrubber showing how much of the current live channel is buffered
 * locally and where playback sits relative to the live edge. Supports tap-to-seek on touchscreens.
 */
@Composable
private fun LiveTimeshiftBufferStrip(
    timeshiftState: LiveTimeshiftUiState,
    isTv: Boolean,
    onSeekFraction: ((Float) -> Unit)?
) {
    val bufferedMs = timeshiftState.bufferedDurationMs.coerceAtLeast(1_000L)
    val playheadFraction = if (timeshiftState.isBehindLive) {
        (timeshiftState.playbackPositionInBufferMs.toFloat() / bufferedMs.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }
    val shadowStyle = Shadow(
        color = Color.Black.copy(alpha = 0.72f),
        offset = Offset(0f, 1.5f),
        blurRadius = 6f
    )
    val leftLabel = "-${formatTimeshiftClock(bufferedMs)}"
    val rightLabel = if (timeshiftState.isBehindLive) {
        "-${formatTimeshiftClock(timeshiftState.behindLiveMs)}"
    } else {
        "LIVE"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_timeshift_buffer_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = leftLabel,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = if (isTv) 12.sp else 11.sp,
                shadow = shadowStyle
            ),
            color = CinemaCyan.copy(alpha = 0.92f),
            maxLines = 1
        )

        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
                .then(
                    if (onSeekFraction != null) {
                        Modifier.pointerInput(bufferedMs) {
                            detectTapGestures { offset ->
                                if (size.width > 0) {
                                    onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            val trackPx = 4.dp.toPx()
            val centerY = size.height / 2f
            val topY = centerY - trackPx / 2f
            val radius = CornerRadius(trackPx / 2f, trackPx / 2f)

            // Full buffered rewind window in subtle cyan
            drawRoundRect(
                color = CinemaCyan.copy(alpha = 0.34f),
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackPx),
                cornerRadius = radius
            )

            // Played portion up to current playhead
            val activeWidth = (size.width * playheadFraction).coerceIn(0f, size.width)
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = if (timeshiftState.isBehindLive) BroadcastAmber else CinemaCyan,
                    topLeft = Offset(0f, topY),
                    size = Size(activeWidth, trackPx),
                    cornerRadius = radius
                )
            }

            // Crisp playhead marker
            val thumbRadius = 5.5.dp.toPx()
            val thumbX = activeWidth.coerceIn(thumbRadius, size.width - thumbRadius)
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )
        }

        Text(
            text = rightLabel,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (isTv) 12.sp else 11.sp,
                shadow = shadowStyle
            ),
            color = if (timeshiftState.isBehindLive) BroadcastAmber else ProfilePickerFocusRing,
            maxLines = 1,
            modifier = Modifier.testTag("live_timeshift_offset_label")
        )
    }
}

/**
 * Translucent bottom live broadcast progress line matching [VodTimelineScrubber]'s crisp
 * white track + vertical tick aesthetic — zero opaque dark card boxes covering the video.
 */
@Composable
private fun LiveProgramProgressStrip(
    nowProgramTitle: String,
    clockWindowText: String,
    remainingLabel: String,
    nextLabel: String,
    fallbackGroup: String,
    progressFraction: Float?,
    isTv: Boolean,
    hasRecentStrip: Boolean = false
) {
    val activeFraction = (progressFraction ?: 1f).coerceIn(0f, 1f)
    val shadowStyle = Shadow(
        color = Color.Black.copy(alpha = 0.7f),
        offset = Offset(0f, 1.5f),
        blurRadius = 6f
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("player_live_epg_bar"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Program clock window + live track + right-aligned remaining time
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = clockWindowText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (isTv) 13.sp else 11.5.sp,
                    shadow = shadowStyle
                ),
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1
            )

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(18.dp)
            ) {
                val trackPx = 4.5.dp.toPx()
                val centerY = size.height / 2f
                val topY = centerY - trackPx / 2f
                val radius = CornerRadius(trackPx / 2f, trackPx / 2f)

                // Unplayed translucent track
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackPx),
                    cornerRadius = radius
                )

                // Active elapsed broadcast progress
                val activeWidth = (size.width * activeFraction).coerceIn(0f, size.width)
                if (activeWidth > 0f) {
                    drawRoundRect(
                        color = if (progressFraction != null) Color.White else ProfilePickerFocusRing,
                        topLeft = Offset(0f, topY),
                        size = Size(activeWidth, trackPx),
                        cornerRadius = radius
                    )
                }

                // Crisp Hulu-style vertical live edge tick
                val tickWidth = 3.dp.toPx()
                val tickHeight = 14.dp.toPx()
                val thumbX = activeWidth.coerceIn(tickWidth / 2f, size.width - tickWidth / 2f)
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(thumbX - tickWidth / 2f, centerY - tickHeight / 2f),
                    size = Size(tickWidth, tickHeight),
                    cornerRadius = CornerRadius(tickWidth / 2f, tickWidth / 2f)
                )
            }

            Text(
                text = remainingLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isTv) 13.sp else 11.5.sp,
                    shadow = shadowStyle
                ),
                color = if (remainingLabel == "LIVE") ProfilePickerFocusRing else Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                modifier = Modifier.testTag("live_hud_remaining_time")
            )
        }

        // Up Next line on the left + subtle remote hint on the right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val leftFoot = when {
                nextLabel.isNotBlank() -> "Next: $nextLabel"
                progressFraction != null -> "${(progressFraction * 100f).roundToInt()}% through $nowProgramTitle"
                else -> fallbackGroup
            }
            Text(
                text = leftFoot,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (isTv) 13.sp else 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = shadowStyle
                ),
                color = Color.White.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isTv) {
                Text(
                    text = if (hasRecentStrip) {
                        "Up: Recent Channels  •  Left/Right: Controls  •  0–9: Channel #"
                    } else {
                        "Up/Down: Zap  •  Left: Guide  •  0–9: Channel #"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        shadow = shadowStyle
                    ),
                    color = Color.White.copy(alpha = 0.66f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LiveHudRecentChannelsStrip(
    recentChannels: List<IptvChannel>,
    channelSnapshots: Map<String, LiveChannelSnapshot>,
    nowMs: Long,
    firstCardFocusRequester: FocusRequester,
    downTargetFocusRequester: FocusRequester,
    isTv: Boolean,
    onSelectChannel: (IptvChannel) -> Unit
) {
    val shadowStyle = Shadow(
        color = Color.Black.copy(alpha = 0.72f),
        offset = Offset(0f, 1.5f),
        blurRadius = 6f
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_hud_recent_channels_strip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = CinemaCyan,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(R.string.recent_channels_label),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (isTv) 10.5.sp else 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    shadow = shadowStyle
                ),
                color = Color.White.copy(alpha = 0.84f)
            )
        }
        LazyRow(
            contentPadding = PaddingValues(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 8.dp)
        ) {
            itemsIndexed(recentChannels, key = { _, ch -> ch.channelKey }) { index, recentChannel ->
                val snapshot = LiveChannelPreviewStore.resolveSnapshot(
                    snapshots = channelSnapshots,
                    channelKey = recentChannel.channelKey,
                    streamUrl = recentChannel.streamUrl
                )
                LiveHudRecentChannelCard(
                    channel = recentChannel,
                    snapshot = snapshot,
                    nowMs = nowMs,
                    isLastChannel = index == 0,
                    isTv = isTv,
                    onClick = { onSelectChannel(recentChannel) },
                    modifier = Modifier
                        .then(
                            if (index == 0) Modifier.focusRequester(firstCardFocusRequester) else Modifier
                        )
                        .focusProperties {
                            down = downTargetFocusRequester
                        }
                )
            }
        }
    }
}

@Composable
private fun LiveHudRecentChannelCard(
    channel: IptvChannel,
    snapshot: LiveChannelSnapshot?,
    nowMs: Long,
    isLastChannel: Boolean,
    isTv: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> 1.05f
            else -> 1f
        },
        animationSpec = spring(stiffness = 480f),
        label = "recentLiveCardScale"
    )
    val snapshotFile = remember(snapshot?.filePath, snapshot?.capturedAtMs) {
        snapshot?.filePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }
    val programLabel = remember(channel, nowMs) {
        channel.currentProgram(nowMs)?.title?.trim().orEmpty()
            .ifBlank { channel.nowPlayingTitle.trim() }
            .ifBlank { channel.groupTitle.ifBlank { "Live TV" } }
    }
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .width(if (isTv) 146.dp else 128.dp)
            .height(if (isTv) 68.dp else 60.dp)
            .scale(scale)
            .clip(shape)
            .background(Color(0xFF0A121F).copy(alpha = 0.86f))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> ProfilePickerFocusRing
                    isLastChannel -> CinemaCyan.copy(alpha = 0.45f)
                    else -> Color.White.copy(alpha = 0.18f)
                },
                shape = shape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .semantics {
                role = Role.Button
                contentDescription = "Switch to ${channel.name}, $programLabel"
            }
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .testTag("live_hud_recent_channel_${channel.channelKey}")
    ) {
        if (snapshotFile != null && snapshot != null) {
            val imageRequest = remember(snapshotFile.absolutePath, snapshot.capturedAtMs) {
                ImageRequest.Builder(context)
                    .data(snapshotFile)
                    .memoryCacheKey("live_snap_${channel.channelKey}_${snapshot.capturedAtMs}")
                    .diskCacheKey("live_snap_${channel.channelKey}_${snapshot.capturedAtMs}")
                    .crossfade(120)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF152740), Color(0xFF0B1423))
                        )
                    )
            ) {
                if (channel.logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp)
                            .size(34.dp)
                            .alpha(0.24f)
                    )
                }
            }
        }

        // Bottom readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 0.25f),
                            0.45f to Color(0xFF060B13).copy(alpha = 0.48f),
                            1f to Color(0xFF04080F).copy(alpha = 0.92f)
                        )
                    )
                )
        )

        // Top-left LAST CH or CH # badge
        if (isLastChannel || channel.channelNumber > 0) {
            Surface(
                color = if (isLastChannel) {
                    Color(0xFF061B26).copy(alpha = 0.92f)
                } else {
                    Color.Black.copy(alpha = 0.62f)
                },
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(
                    width = 0.75.dp,
                    color = if (isLastChannel) CinemaCyan.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f)
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 5.dp, top = 5.dp)
            ) {
                Text(
                    text = if (isLastChannel) {
                        stringResource(R.string.last_channel_chip_badge)
                    } else {
                        "CH ${channel.channelNumber}"
                    },
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    color = if (isLastChannel) CinemaCyan else Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.padding(horizontal = 4.5.dp, vertical = 1.5.dp)
                )
            }
        }

        // Bottom logo + channel name + live show
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF0C1422).copy(alpha = 0.90f)),
                contentAlignment = Alignment.Center
            ) {
                if (channel.logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = BroadcastAmber,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    fontSize = if (isTv) 10.5.sp else 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = programLabel,
                    fontSize = if (isTv) 8.5.sp else 8.sp,
                    lineHeight = 10.sp,
                    color = Color.White.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
