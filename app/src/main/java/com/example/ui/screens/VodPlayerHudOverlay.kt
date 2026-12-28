package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioVideoEpisode
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFocusCircleButton
import com.example.ui.components.noIndicationClickable
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.theme.ProfilePickerCyanGlow
import com.example.ui.theme.ProfilePickerFocusRing
import kotlin.math.roundToInt

/**
 * Technical playback badges displayed in crisp Hulu-style white-outlined boxes
 * under the title (e.g., [4K] [DV] [5.1] or [HD] [5.1]).
 */
data class VodTechnicalBadges(
    val resolutionBadge: String? = null,
    val hdrBadge: String? = null,
    val audioBadge: String? = null,
    val videoCodecLabel: String? = null,
    val audioTrackLabel: String? = null
) {
    fun asBadgeList(): List<String> = listOfNotNull(resolutionBadge, hdrBadge, audioBadge)
}

/**
 * Derives crisp Hulu-style technical badges from live Media3 video/audio format metadata
 * with a fallback parse on stream labels/explanations so badges appear immediately on load.
 */
internal fun deriveVodTechnicalBadges(
    videoHeightPx: Int,
    videoMimeType: String?,
    videoCodecs: String?,
    isHdr: Boolean,
    isDolbyVision: Boolean,
    audioChannelCount: Int,
    audioCodecLabel: String?,
    fallbackText: String,
    videoWidthPx: Int = 0
): VodTechnicalBadges {
    val upper = fallbackText.uppercase()

    val resolutionBadge = when {
        videoWidthPx >= 3600 || videoHeightPx >= 2000 -> "4K"
        videoWidthPx >= 1800 || videoHeightPx >= 1000 -> "HD"
        videoWidthPx >= 1200 || videoHeightPx >= 700 -> "HD"
        videoWidthPx > 0 || videoHeightPx > 0 -> "SD"
        upper.contains("2160P") || upper.contains("4K") || upper.contains("UHD") -> "4K"
        upper.contains("1080P") || upper.contains("720P") || upper.contains("HD") -> "HD"
        else -> null
    }

    val hdrBadge = when {
        isDolbyVision || upper.contains("DOLBY VISION") || Regex("\\bDV\\b").containsMatchIn(upper) -> "DV"
        upper.contains("HDR10+") -> "HDR10+"
        isHdr || upper.contains("HDR10") || upper.contains("HDR") -> "HDR"
        else -> null
    }

    val audioUpper = (audioCodecLabel.orEmpty() + " " + upper).uppercase()
    val audioBadge = when {
        audioUpper.contains("ATMOS") -> "ATMOS"
        audioChannelCount >= 8 || upper.contains("7.1") -> "7.1"
        audioChannelCount >= 6 || upper.contains("5.1") -> "5.1"
        audioChannelCount == 2 || upper.contains("2.0") -> "2.0"
        else -> null
    }

    val codec = when {
        videoMimeType?.contains("hevc", ignoreCase = true) == true ||
            videoCodecs?.startsWith("hev", ignoreCase = true) == true ||
            videoCodecs?.startsWith("hvc", ignoreCase = true) == true -> "HEVC"
        videoMimeType?.contains("av01", ignoreCase = true) == true ||
            videoCodecs?.startsWith("av01", ignoreCase = true) == true -> "AV1"
        videoMimeType?.contains("avc", ignoreCase = true) == true ||
            videoCodecs?.startsWith("avc", ignoreCase = true) == true -> "H.264"
        videoMimeType?.contains("dolby-vision", ignoreCase = true) == true -> "Dolby Vision"
        else -> null
    }

    return VodTechnicalBadges(
        resolutionBadge = resolutionBadge,
        hdrBadge = hdrBadge,
        audioBadge = audioBadge,
        videoCodecLabel = codec,
        audioTrackLabel = audioCodecLabel?.takeIf { it.isNotBlank() }
    )
}

internal fun formatVodSubtitleLine(request: PlaybackRequest): String {
    if (request.mediaType == "series" && request.seasonNumber > 0) {
        val epPrefix = "S${request.seasonNumber} E${request.episodeNumber}"
        val cleanSub = request.subtitle.trim()
        return if (cleanSub.isNotBlank() && !cleanSub.equals(epPrefix, ignoreCase = true)) {
            "$epPrefix - $cleanSub"
        } else {
            epPrefix
        }
    }
    return request.subtitle.trim()
}

internal fun formatVodRemainingTime(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0L) return "--:--"
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    return "- ${formatVodTime(remaining)}"
}

internal fun formatVodTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/**
 * Translucent Hulu-inspired VOD Player HUD Overlay for Android TV & Mobile.
 *
 * Features:
 * - Soft transparent top & bottom atmospheric vignettes (no opaque boxes covering video).
 * - Top-left floating title, episode/subtitle line, and crisp outlined technical badges ([4K] [5.1]).
 * - D-pad Up focusable timeline scrubber bar with moving timestamp underneath the thumb and
 *   remaining time (`- 01:24:10`) on the right.
 * - Centered circular transport trio (`Start Over`, `Pause/Play`, `Play Next` when a next episode
 *   exists) + right-aligned `Settings` and `Info` circular buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VodPlayerHudOverlay(
    request: PlaybackRequest,
    isPlaying: Boolean,
    currentPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    scrubPositionMs: Float,
    isSeekbarFocused: Boolean,
    technicalBadges: VodTechnicalBadges,
    nextEpisode: StremioVideoEpisode?,
    isResolvingNext: Boolean,
    playPauseFocusRequester: FocusRequester,
    seekbarFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onStartOver: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleInfo: () -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubFinish: (Long) -> Unit,
    onSeekbarFocusChanged: (Boolean) -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val horizontalPad = if (isTv) 44.dp else 20.dp
    val topPad = if (isTv) 28.dp else 14.dp
    val bottomPad = if (isTv) 32.dp else 18.dp
    val safeDuration = durationMs.coerceAtLeast(1L)
    val displayPosMs = if (isScrubbing) {
        scrubPositionMs.toLong().coerceIn(0L, safeDuration)
    } else {
        currentPositionMs.coerceIn(0L, safeDuration)
    }
    val progressFraction = if (durationMs > 0L) {
        (displayPosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bufferedFraction = if (durationMs > 0L) {
        (bufferedPositionMs.coerceIn(0L, safeDuration).toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val subtitleLine = remember(request.mediaType, request.seasonNumber, request.episodeNumber, request.subtitle) {
        formatVodSubtitleLine(request)
    }
    val badges = remember(technicalBadges) { technicalBadges.asBadgeList() }

    Box(modifier = modifier.fillMaxSize()) {
        // Soft, airy transparent atmospheric scrims so the video shines right through
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.62f),
                        0.26f to Color.Black.copy(alpha = 0.24f),
                        0.50f to Color.Black.copy(alpha = 0.08f),
                        0.72f to Color.Black.copy(alpha = 0.36f),
                        1.0f to Color.Black.copy(alpha = 0.80f)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            // Top-Left Floating Title, Episode Metadata & Crisp Outlined Technical Badges
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = topPad),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isTv) {
                    TvFocusCircleButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Exit Player",
                        size = 42.dp,
                        iconSize = 20.dp,
                        defaultContainerColor = Color.White.copy(alpha = 0.16f),
                        onClick = onBack,
                        modifier = Modifier.testTag("player_back_button")
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = request.title,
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
                        modifier = Modifier.testTag("vod_hud_title")
                    )

                    if (subtitleLine.isNotBlank()) {
                        Text(
                            text = subtitleLine,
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
                            modifier = Modifier.testTag("vod_hud_subtitle")
                        )
                    }

                    if (badges.isNotEmpty() || !isPlaying) {
                        Spacer(modifier = Modifier.height(2.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("vod_hud_badges")
                        ) {
                            badges.forEach { badge ->
                                OutlinedTechBadge(text = badge)
                            }
                            if (!isPlaying) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(3.dp),
                                    border = BorderStroke(1.dp, ProfilePickerFocusRing.copy(alpha = 0.75f))
                                ) {
                                    Text(
                                        text = "PAUSED",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp
                                        ),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Transparent Scrubber Bar + Centered Transport Trio + Right Settings & Info
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .padding(bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 14.dp)
            ) {
                VodTimelineScrubber(
                    progressFraction = progressFraction,
                    bufferedFraction = bufferedFraction,
                    displayPosMs = displayPosMs,
                    durationMs = durationMs,
                    isFocused = isSeekbarFocused,
                    isTv = isTv,
                    seekbarFocusRequester = seekbarFocusRequester,
                    downFocusRequester = playPauseFocusRequester,
                    onScrubFraction = { frac ->
                        if (durationMs > 0L) {
                            onScrubChange((frac.coerceIn(0f, 1f) * durationMs.toFloat()))
                        }
                    },
                    onScrubCommit = { frac ->
                        if (durationMs > 0L) {
                            onScrubFinish((frac.coerceIn(0f, 1f) * durationMs.toDouble()).toLong())
                        }
                    },
                    onFocusChanged = onSeekbarFocusChanged,
                    onInteraction = onInteraction
                )

                // Hulu-style Bottom Action Row: Centered [Start Over, Pause, Play Next] + Right [Settings, Info]
                val startOverFocusRequester = remember { FocusRequester() }
                val playNextFocusRequester = remember { FocusRequester() }
                val settingsFocusRequester = remember { FocusRequester() }
                val infoFocusRequester = remember { FocusRequester() }
                val hasNext = nextEpisode != null

                Box(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.align(if (isTv) Alignment.Center else Alignment.CenterStart),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 26.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VodHudCircleAction(
                            icon = Icons.Filled.SkipPrevious,
                            label = "Start Over",
                            contentDescription = "Start Over from beginning",
                            circleSize = if (isTv) 48.dp else 44.dp,
                            iconSize = if (isTv) 24.dp else 22.dp,
                            onClick = onStartOver,
                            modifier = Modifier
                                .focusRequester(startOverFocusRequester)
                                .focusProperties {
                                    up = seekbarFocusRequester
                                    right = playPauseFocusRequester
                                }
                                .testTag("player_start_over_button")
                        )

                        VodHudCircleAction(
                            icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            label = if (isPlaying) "Pause" else "Play",
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            circleSize = if (isTv) 54.dp else 48.dp,
                            iconSize = if (isTv) 28.dp else 26.dp,
                            emphasizePrimary = true,
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .focusRequester(playPauseFocusRequester)
                                .focusProperties {
                                    up = seekbarFocusRequester
                                    left = startOverFocusRequester
                                    right = if (hasNext) playNextFocusRequester else settingsFocusRequester
                                }
                                .testTag("player_play_pause_button")
                        )

                        if (hasNext) {
                            VodHudCircleAction(
                                icon = Icons.Filled.SkipNext,
                                label = if (isResolvingNext) "Loading..." else "Play Next",
                                contentDescription = "Play Next Episode",
                                circleSize = if (isTv) 48.dp else 44.dp,
                                iconSize = if (isTv) 24.dp else 22.dp,
                                loading = isResolvingNext,
                                onClick = onPlayNext,
                                modifier = Modifier
                                    .focusRequester(playNextFocusRequester)
                                    .focusProperties {
                                        up = seekbarFocusRequester
                                        left = playPauseFocusRequester
                                        right = settingsFocusRequester
                                    }
                                    .testTag("player_skip_next_button")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 22.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VodHudCircleAction(
                            icon = Icons.Filled.Settings,
                            label = "Settings",
                            contentDescription = "Playback Settings",
                            circleSize = if (isTv) 48.dp else 44.dp,
                            iconSize = if (isTv) 23.dp else 21.dp,
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .focusRequester(settingsFocusRequester)
                                .focusProperties {
                                    up = seekbarFocusRequester
                                    left = if (hasNext) playNextFocusRequester else playPauseFocusRequester
                                    right = infoFocusRequester
                                }
                                .testTag("player_settings_button")
                        )

                        VodHudCircleAction(
                            icon = Icons.Outlined.Info,
                            label = "Info",
                            contentDescription = "Media Info",
                            circleSize = if (isTv) 48.dp else 44.dp,
                            iconSize = if (isTv) 23.dp else 21.dp,
                            onClick = onToggleInfo,
                            modifier = Modifier
                                .focusRequester(infoFocusRequester)
                                .focusProperties {
                                    up = seekbarFocusRequester
                                    left = settingsFocusRequester
                                }
                                .testTag("player_info_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OutlinedTechBadge(
    text: String,
    borderColor: Color = Color.White.copy(alpha = 0.85f),
    textColor: Color = Color.White,
    containerColor: Color = Color.Transparent
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(containerColor)
            .border(
                width = 1.2.dp,
                color = borderColor,
                shape = RoundedCornerShape(3.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            ),
            color = textColor
        )
    }
}

@Composable
private fun VodTimelineScrubber(
    progressFraction: Float,
    bufferedFraction: Float,
    displayPosMs: Long,
    durationMs: Long,
    isFocused: Boolean,
    isTv: Boolean,
    seekbarFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester,
    onScrubFraction: (Float) -> Unit,
    onScrubCommit: (Float) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onInteraction: () -> Unit
) {
    val density = LocalDensity.current
    val trackHeight by animateDpAsState(
        targetValue = if (isFocused) 7.dp else 4.5.dp,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "scrubber_track_height"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isFocused) 24.dp else 16.dp,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "scrubber_thumb_height"
    )
    val remainingText = formatVodRemainingTime(displayPosMs, durationMs)
    val currentTimeText = formatVodTime(displayPosMs)
    var latestDragFraction by remember { mutableStateOf(progressFraction) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(seekbarFocusRequester)
            .focusProperties { down = downFocusRequester }
            .onFocusChanged { state ->
                onFocusChanged(state.isFocused)
                if (state.isFocused) onInteraction()
            }
            .focusable()
            .testTag("player_seekbar"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Subtle scrub direction hint only when D-pad focused on the timeline bar
        if (isTv && isFocused) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    color = HomeObsidianCanvas.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ProfilePickerFocusRing.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "◀  Left / Right to Scrub  ▶",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp
                        ),
                        color = ProfilePickerFocusRing,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Track Row + Right-aligned Remaining Time (- 02:21:57) matching Hulu layout
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .pointerInput(durationMs) {
                        detectTapGestures { offset ->
                            if (size.width > 0 && durationMs > 0L) {
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                onScrubCommit(frac)
                            }
                        }
                    }
                    .pointerInput(durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (size.width > 0 && durationMs > 0L) {
                                    latestDragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    onScrubFraction(latestDragFraction)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (size.width > 0 && durationMs > 0L) {
                                    latestDragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    onScrubFraction(latestDragFraction)
                                }
                            },
                            onDragEnd = {
                                onScrubCommit(latestDragFraction)
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (size.width <= 0f || size.height <= 0f) return@Canvas
                    val trackPx = trackHeight.toPx()
                    val centerY = size.height / 2f
                    val topY = centerY - trackPx / 2f
                    val radius = CornerRadius(trackPx / 2f, trackPx / 2f)
                    val safeProgress = progressFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                    val safeBuffered = bufferedFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f

                    // Unplayed transparent track
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (isFocused) 0.38f else 0.30f),
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, trackPx),
                        cornerRadius = radius
                    )

                    // Buffered track
                    if (safeBuffered > safeProgress) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.45f),
                            topLeft = Offset(0f, topY),
                            size = Size((size.width * safeBuffered).coerceIn(0f, size.width), trackPx),
                            cornerRadius = radius
                        )
                    }

                    // Active progress bar (glows luminous cyan-white when D-pad focused)
                    val activeWidth = (size.width * safeProgress).coerceIn(0f, size.width)
                    if (isFocused && activeWidth > 0f) {
                        drawRoundRect(
                            color = ProfilePickerCyanGlow.copy(alpha = 0.35f),
                            topLeft = Offset(0f, topY - 3.dp.toPx()),
                            size = Size(activeWidth, trackPx + 6.dp.toPx()),
                            cornerRadius = CornerRadius((trackPx + 6.dp.toPx()) / 2f, (trackPx + 6.dp.toPx()) / 2f)
                        )
                    }
                    if (activeWidth > 0f) {
                        drawRoundRect(
                            color = if (isFocused) ProfilePickerFocusRing else Color.White,
                            topLeft = Offset(0f, topY),
                            size = Size(activeWidth, trackPx),
                            cornerRadius = radius
                        )
                    }

                    // Crisp Hulu-style vertical scrubber thumb tick (safe even during narrow/0px initial passes)
                    val tickWidth = (if (isFocused) 4.dp.toPx() else 3.dp.toPx()).coerceAtMost(size.width)
                    val tickHeight = thumbHeight.toPx()
                    val minThumbX = (tickWidth / 2f).coerceAtMost(size.width / 2f)
                    val maxThumbX = (size.width - tickWidth / 2f).coerceAtLeast(minThumbX)
                    val thumbX = activeWidth.coerceIn(minThumbX, maxThumbX)
                    if (isFocused) {
                        drawRoundRect(
                            color = ProfilePickerCyanGlow.copy(alpha = 0.55f),
                            topLeft = Offset(thumbX - tickWidth * 1.4f, centerY - tickHeight / 2f - 2.dp.toPx()),
                            size = Size(tickWidth * 2.8f, tickHeight + 4.dp.toPx()),
                            cornerRadius = CornerRadius(tickWidth * 1.4f, tickWidth * 1.4f)
                        )
                    }
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(thumbX - tickWidth / 2f, centerY - tickHeight / 2f),
                        size = Size(tickWidth, tickHeight),
                        cornerRadius = CornerRadius(tickWidth / 2f, tickWidth / 2f)
                    )
                }
            }

            Text(
                text = remainingText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (isTv) 13.5.sp else 12.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 1f),
                        blurRadius = 4f
                    )
                ),
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.testTag("vod_hud_remaining_time")
            )
        }

        // Dynamic Floating Current Timestamp directly beneath the scrubber thumb (just like Hulu!)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = if (isTv) 72.dp else 58.dp)
                .height(20.dp)
        ) {
            val maxW = with(density) { maxWidth.toPx() }
            val estLabelW = with(density) { (if (currentTimeText.length > 5) 68.dp else 48.dp).toPx() }
            val safeProgress = progressFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            val targetOffsetX = if (maxW <= 0f || !maxW.isFinite()) {
                0f
            } else {
                ((maxW * safeProgress) - (estLabelW / 2f))
                    .coerceIn(0f, (maxW - estLabelW).coerceAtLeast(0f))
            }

            Text(
                text = currentTimeText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isTv) 13.5.sp else 12.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.7f),
                        offset = Offset(0f, 1f),
                        blurRadius = 5f
                    )
                ),
                color = if (isFocused) ProfilePickerFocusRing else Color.White,
                modifier = Modifier
                    .offset { IntOffset(targetOffsetX.roundToInt(), 0) }
                    .testTag("vod_hud_current_time")
            )
        }
    }
}

@Composable
internal fun VodHudCircleAction(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    circleSize: Dp,
    iconSize: Dp,
    emphasizePrimary: Boolean = false,
    loading: Boolean = false,
    defaultIconTint: Color = Color.White,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.94f
            isFocused -> 1.12f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "vod_circle_scale"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            emphasizePrimary -> Color.White.copy(alpha = 0.34f)
            else -> Color.White.copy(alpha = 0.24f)
        },
        animationSpec = tween(durationMillis = 150),
        label = "vod_circle_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isFocused) HomeObsidianCanvas else defaultIconTint,
        animationSpec = tween(durationMillis = 150),
        label = "vod_circle_icon"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .noIndicationClickable(
                interactionSource = interactionSource,
                onClick = onClick
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(circleSize)
                .scale(scale)
                .drawBehind {
                    if (isFocused && size.minDimension > 0f) {
                        drawCircle(
                            color = ProfilePickerCyanGlow.copy(alpha = 0.34f),
                            radius = size.minDimension / 2f + 7.dp.toPx()
                        )
                    }
                }
                .clip(CircleShape)
                .background(containerColor)
                .border(
                    width = if (isFocused) 2.dp else 1.dp,
                    color = if (isFocused) ProfilePickerFocusRing else Color.White.copy(alpha = 0.22f),
                    shape = CircleShape
                )
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = iconTint,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(iconSize * 0.85f)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 12.5.sp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.75f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 6f
                )
            ),
            color = if (isFocused) Color.White else Color.White.copy(alpha = 0.88f),
            maxLines = 1
        )
    }
}

/**
 * Translucent Info Panel opened by the Hulu-style "Info" button.
 * Shows current title, episode metadata, technical format badges, active stream details,
 * and quick Play Next action for series episodes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VodPlayerInfoPanel(
    visible: Boolean,
    request: PlaybackRequest,
    technicalBadges: VodTechnicalBadges,
    currentPositionMs: Long,
    durationMs: Long,
    activeSourceLabel: String,
    nextEpisode: StremioVideoEpisode?,
    closeFocusRequester: FocusRequester,
    onPlayNext: () -> Unit,
    onClose: () -> Unit,
    nerdStats: VodNerdStats = VodNerdStats(),
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = HomeObsidianCanvas.copy(alpha = 0.88f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .widthIn(min = 340.dp, max = 600.dp)
                .safeDrawingPadding()
                .padding(24.dp)
                .testTag("player_info_panel")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subLine = formatVodSubtitleLine(request)
                        if (subLine.isNotBlank()) {
                            Text(
                                text = subLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))
                    TvFocusCircleButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close info panel",
                        size = 40.dp,
                        iconSize = 18.dp,
                        defaultContainerColor = Color.White.copy(alpha = 0.14f),
                        onClick = onClose,
                        modifier = Modifier
                            .focusRequester(closeFocusRequester)
                            .testTag("player_info_close_button")
                    )
                }

                val badges = technicalBadges.asBadgeList()
                if (badges.isNotEmpty() || !technicalBadges.videoCodecLabel.isNullOrBlank()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        badges.forEach { badge -> OutlinedTechBadge(text = badge) }
                        technicalBadges.videoCodecLabel?.let { codec -> OutlinedTechBadge(text = codec) }
                        technicalBadges.audioTrackLabel?.let { audio -> OutlinedTechBadge(text = audio) }
                    }
                }

                if (durationMs > 0L) {
                    Text(
                        text = "Progress: ${formatVodTime(currentPositionMs)} / ${formatVodTime(durationMs)}  (${formatVodRemainingTime(currentPositionMs, durationMs)} left)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                if (activeSourceLabel.isNotBlank()) {
                    Text(
                        text = "Stream: $activeSourceLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = CinemaCyan.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (request.selectionExplanation.isNotBlank()) {
                    Text(
                        text = request.selectionExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                VodNerdStatsCard(stats = nerdStats)

                if (nextEpisode != null) {
                    val nextLabel = buildString {
                        append("Up Next: S${nextEpisode.season ?: 1} E${nextEpisode.episode ?: 1}")
                        if (!nextEpisode.title.isNullOrBlank()) {
                            append(" - ${nextEpisode.title}")
                        }
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = nextLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            TvActionPill(
                                text = "Play Next",
                                icon = Icons.Filled.SkipNext,
                                primary = true,
                                onClick = {
                                    onClose()
                                    onPlayNext()
                                },
                                modifier = Modifier.testTag("player_info_play_next_button")
                            )
                        }
                    }
                }
            }
        }
    }
}
