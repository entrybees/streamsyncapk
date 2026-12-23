package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.NewEpisodeAlert
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.settings.LocalKaiSettings
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.theme.ProfilePickerCyanGlow
import com.example.ui.theme.ProfilePickerCyanTealBottom
import com.example.ui.theme.ProfilePickerCyanTealTop
import com.example.ui.theme.ProfilePickerDarkNavyGlyph
import com.example.ui.theme.ProfilePickerDarkPurpleGlyph
import com.example.ui.theme.ProfilePickerEdgeObsidian
import com.example.ui.theme.ProfilePickerFocusRing
import com.example.ui.theme.ProfilePickerKidsAmberText
import com.example.ui.theme.ProfilePickerMagentaBottom
import com.example.ui.theme.ProfilePickerSapphireBottom
import com.example.ui.theme.ProfilePickerSkyTop
import com.example.ui.theme.ProfilePickerVioletTop
import com.example.ui.theme.parseHexColor

fun profileIconForKey(key: String): ImageVector = when (key) {
    "movie" -> Icons.Default.Movie
    "sports" -> Icons.Default.SportsSoccer
    "music" -> Icons.Default.MusicNote
    "star" -> Icons.Default.Star
    "rocket" -> Icons.Default.RocketLaunch
    "kids" -> Icons.Default.ChildCare
    else -> Icons.Default.Face
}

val ProfileIconOptions = listOf(
    "movie" to "Cinema",
    "face" to "Classic",
    "sports" to "Sports",
    "music" to "Music",
    "star" to "Star",
    "rocket" to "Sci-Fi",
    "kids" to "Kids"
)

data class AvatarVisualSpec(
    val topColor: Color,
    val bottomColor: Color,
    val glyphTint: Color,
    val glossHighlight: Boolean
)

fun resolveAvatarVisualSpec(profile: UserProfile): AvatarVisualSpec {
    val hex = profile.avatarColorHex.trim().uppercase()
    val isVioletTone = hex == "#9B7BFF" || hex == "#C084FC" || hex == "#A855F7" || hex == "#7E22CE"
    val isCyanTealTone = hex == "#22D3EE" || hex == "#06B6D4" || hex == "#0E7490"
    val isSkyBlueTone = hex == "#38BDF8" || hex == "#0EA5E9" || hex == "#1D4ED8"

    return when {
        profile.kidsMode || profile.avatarIcon == "kids" -> {
            if (isSkyBlueTone || isCyanTealTone || hex.isEmpty()) {
                AvatarVisualSpec(
                    topColor = ProfilePickerSkyTop,
                    bottomColor = ProfilePickerSapphireBottom,
                    glyphTint = ProfilePickerDarkNavyGlyph,
                    glossHighlight = false
                )
            } else {
                val base = parseHexColor(profile.avatarColorHex, ProfilePickerSkyTop)
                AvatarVisualSpec(
                    topColor = lerp(base, Color.White, 0.14f),
                    bottomColor = lerp(base, ProfilePickerEdgeObsidian, 0.42f),
                    glyphTint = ProfilePickerDarkNavyGlyph,
                    glossHighlight = false
                )
            }
        }
        isVioletTone -> AvatarVisualSpec(
            topColor = ProfilePickerVioletTop,
            bottomColor = ProfilePickerMagentaBottom,
            glyphTint = ProfilePickerDarkPurpleGlyph,
            glossHighlight = false
        )
        isCyanTealTone || (isSkyBlueTone && profile.avatarIcon == "movie") -> AvatarVisualSpec(
            topColor = ProfilePickerCyanTealTop,
            bottomColor = ProfilePickerCyanTealBottom,
            glyphTint = Color.White,
            glossHighlight = true
        )
        isSkyBlueTone -> AvatarVisualSpec(
            topColor = ProfilePickerSkyTop,
            bottomColor = ProfilePickerSapphireBottom,
            glyphTint = ProfilePickerDarkNavyGlyph,
            glossHighlight = false
        )
        else -> {
            val base = parseHexColor(profile.avatarColorHex, ProfilePickerCyanTealTop)
            AvatarVisualSpec(
                topColor = lerp(base, Color.White, 0.14f),
                bottomColor = lerp(base, ProfilePickerEdgeObsidian, 0.46f),
                glyphTint = Color.White,
                glossHighlight = true
            )
        }
    }
}

@Composable
fun ProfileAvatarCircle(
    profile: UserProfile,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    luminousBorder: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val visual = remember(profile.avatarColorHex, profile.avatarIcon, profile.kidsMode) {
        resolveAvatarVisualSpec(profile)
    }
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(visual.topColor, visual.bottomColor)
                    )
                )
                .drawBehind {
                    if (this.size.width > 0f && this.size.height > 0f) {
                        val r = (this.size.width * 0.58f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (visual.glossHighlight) 0.34f else 0.18f),
                                    Color.White.copy(alpha = if (visual.glossHighlight) 0.10f else 0.04f),
                                    Color.Transparent
                                ),
                                center = Offset(this.size.width * 0.5f, this.size.height * 0.16f),
                                radius = r
                            ),
                            radius = r,
                            center = Offset(this.size.width * 0.5f, this.size.height * 0.16f)
                        )
                    }
                }
                .border(
                    width = if (luminousBorder) 1.5.dp else 1.dp,
                    color = if (luminousBorder) ProfilePickerFocusRing else Color.White.copy(alpha = 0.22f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = profileIconForKey(profile.avatarIcon),
                contentDescription = profile.name,
                tint = visual.glyphTint,
                modifier = Modifier.size(size * 0.48f)
            )
        }
        if (profile.hasPin && size >= 64.dp) {
            Surface(
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.primary),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "PIN protected",
                        tint = colors.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FocusablePosterCard(
    title: String,
    posterUrl: String?,
    subtitle: String? = null,
    rating: String? = null,
    isWatched: Boolean = false,
    onClick: () -> Unit,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 136.dp,
    showTextLabels: Boolean = true,
    minimalObsidianFocus: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val kaiSettings = LocalKaiSettings.current
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.98f
            isFocused -> if (minimalObsidianFocus) 1.07f else 1.06f
            else -> 1f
        },
        animationSpec = if (minimalObsidianFocus) {
            tween(durationMillis = 180, easing = FastOutSlowInEasing)
        } else {
            spring(stiffness = 500f)
        },
        label = "posterScale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isFocused && minimalObsidianFocus) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "posterFocusGlow"
    )
    val cardShape = RoundedCornerShape(if (minimalObsidianFocus) 12.dp else 14.dp)

    Column(
        modifier = modifier
            .width(cardWidth)
            .scale(scale)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused?.invoke()
            }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .drawBehind {
                    if (glowAlpha > 0.01f && size.maxDimension > 0f) {
                        val spread = 14.dp.toPx()
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ProfilePickerCyanGlow.copy(alpha = 0.42f * glowAlpha),
                                    ProfilePickerCyanGlow.copy(alpha = 0.16f * glowAlpha),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = (size.maxDimension * 0.78f).coerceAtLeast(1f)
                            ),
                            topLeft = Offset(-spread, -spread),
                            size = androidx.compose.ui.geometry.Size(
                                width = size.width + spread * 2f,
                                height = size.height + spread * 2f
                            ),
                            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                        )
                    }
                }
        ) {
            Card(
                shape = cardShape,
                colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused) 12.dp else 2.dp),
                border = BorderStroke(
                    width = when {
                        minimalObsidianFocus && isFocused -> 2.dp
                        minimalObsidianFocus -> 1.dp
                        isFocused -> 3.dp
                        else -> 1.dp
                    },
                    color = when {
                        minimalObsidianFocus && isFocused -> ProfilePickerFocusRing
                        minimalObsidianFocus -> Color.White.copy(alpha = 0.10f)
                        isFocused -> colors.primary
                        else -> Color.White.copy(alpha = 0.12f)
                    }
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(colors.surfaceVariant, HomeObsidianCanvas)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    if (isWatched && kaiSettings.showWatchedBadges) {
                        Surface(
                            color = EmeraldSuccess,
                            shape = CircleShape,
                            border = BorderStroke(1.5.dp, colors.background),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .size(26.dp)
                                .testTag("poster_watched_badge")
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

                    if (!rating.isNullOrBlank() && kaiSettings.showRatingsOnPosters) {
                        Surface(
                            color = if (minimalObsidianFocus) {
                                HomeObsidianCanvas.copy(alpha = 0.72f)
                            } else {
                                colors.background.copy(alpha = 0.84f)
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                width = if (minimalObsidianFocus) 1.dp else 0.5.dp,
                                color = Color.White.copy(alpha = if (minimalObsidianFocus) 0.12f else 0.14f)
                            ),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .testTag("poster_rating_badge")
                        ) {
                            if (minimalObsidianFocus) {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = ProfilePickerKidsAmberText)) {
                                            append("★ ")
                                        }
                                        withStyle(SpanStyle(color = Color.White)) {
                                            append(rating)
                                        }
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            } else {
                                Text(
                                    text = "★ $rating",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BroadcastAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showTextLabels) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isFocused) Color.White else colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

data class ContinueWatchingBadgeInfo(
    val pillText: String,
    val isUpNext: Boolean,
    val subtitleText: String,
    val progressFraction: Float,
    val targetEpisodeId: String
)

internal fun formatRemainingDuration(remainingMs: Long): String {
    if (remainingMs <= 0L) return ""
    val totalMinutes = ((remainingMs + 30_000L) / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m left"
        hours > 0L -> "${hours}h left"
        else -> "${minutes}m left"
    }
}

internal fun resolveContinueWatchingBadgeInfo(
    entry: WatchHistoryEntry,
    nextEpisodeAlert: NewEpisodeAlert? = null
): ContinueWatchingBadgeInfo {
    val isSeries = entry.mediaType.equals("series", ignoreCase = true)
    val currentEpFinished = isSeries && (
        entry.completed ||
            entry.isEpisodeWatched(entry.episodeId) ||
            (entry.durationMs > 0L && entry.progressFraction >= WatchHistoryEntry.WATCHED_THRESHOLD)
        )

    if (currentEpFinished && nextEpisodeAlert != null) {
        val nextEp = nextEpisodeAlert.nextEpisode
        val nextS = nextEp.season ?: 0
        val nextE = nextEp.episode ?: 0
        val epCode = if (nextS > 0 && nextE > 0) "S$nextS E$nextE" else ""
        val pill = if (epCode.isNotEmpty()) "$epCode • Up Next" else "Up Next"
        val epName = nextEp.title?.trim().orEmpty()
        val sub = when {
            epCode.isNotEmpty() && epName.isNotEmpty() -> "$epCode • Up Next · $epName"
            epCode.isNotEmpty() -> "$epCode • Up Next"
            epName.isNotEmpty() -> "Up Next · $epName"
            else -> "Up Next"
        }
        return ContinueWatchingBadgeInfo(
            pillText = pill,
            isUpNext = true,
            subtitleText = sub,
            progressFraction = 0f,
            targetEpisodeId = nextEp.id
        )
    }

    val remainingMs = if (entry.durationMs > 0L && entry.positionMs in 1L until entry.durationMs) {
        (entry.durationMs - entry.positionMs).coerceAtLeast(0L)
    } else {
        0L
    }
    val remainingLabel = if (!entry.isMovieWatched && !currentEpFinished) {
        formatRemainingDuration(remainingMs)
    } else {
        ""
    }

    val hasEpisodeNums = isSeries && entry.seasonNumber > 0 && entry.episodeNumber > 0
    val epCode = if (hasEpisodeNums) "S${entry.seasonNumber} E${entry.episodeNumber}" else ""

    val pill = when {
        entry.isMovieWatched -> ""
        hasEpisodeNums && remainingLabel.isNotBlank() -> "$epCode • $remainingLabel"
        remainingLabel.isNotBlank() -> remainingLabel
        hasEpisodeNums -> epCode
        else -> ""
    }

    val subtitle = when {
        hasEpisodeNums && remainingLabel.isNotBlank() -> "$epCode • $remainingLabel"
        hasEpisodeNums -> "S${entry.seasonNumber} • E${entry.episodeNumber} ${entry.episodeTitle}".trim()
        entry.isMovieWatched -> "Watched"
        remainingLabel.isNotBlank() -> remainingLabel
        else -> "Resume playback"
    }

    return ContinueWatchingBadgeInfo(
        pillText = pill,
        isUpNext = false,
        subtitleText = subtitle,
        progressFraction = entry.progressFraction.coerceAtLeast(0.05f),
        targetEpisodeId = entry.episodeId
    )
}

@Composable
fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    hasNewEpisode: Boolean = false,
    nextEpisodeAlert: NewEpisodeAlert? = null,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 136.dp,
    showTextLabels: Boolean = true,
    minimalObsidianFocus: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val isTv = LocalIsTv.current
    val kaiSettings = LocalKaiSettings.current
    val badgeInfo = remember(entry, nextEpisodeAlert) {
        resolveContinueWatchingBadgeInfo(entry, nextEpisodeAlert)
    }
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.98f
            isFocused -> if (minimalObsidianFocus) 1.07f else 1.06f
            else -> 1f
        },
        animationSpec = if (minimalObsidianFocus) {
            tween(durationMillis = 180, easing = FastOutSlowInEasing)
        } else {
            spring(stiffness = 500f)
        },
        label = "cwScale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isFocused && minimalObsidianFocus) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "cwFocusGlow"
    )

    Column(
        modifier = modifier
            .width(cardWidth)
            .scale(scale)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused?.invoke()
            }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .testTag("continue_watching_card_${entry.mediaId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .drawBehind {
                    if (glowAlpha > 0.01f && size.maxDimension > 0f) {
                        val spread = 14.dp.toPx()
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ProfilePickerCyanGlow.copy(alpha = 0.42f * glowAlpha),
                                    ProfilePickerCyanGlow.copy(alpha = 0.16f * glowAlpha),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = (size.maxDimension * 0.78f).coerceAtLeast(1f)
                            ),
                            topLeft = Offset(-spread, -spread),
                            size = androidx.compose.ui.geometry.Size(
                                width = size.width + spread * 2f,
                                height = size.height + spread * 2f
                            ),
                            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                        )
                    }
                }
        ) {
            Card(
                shape = RoundedCornerShape(if (minimalObsidianFocus) 12.dp else 14.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused) 12.dp else 2.dp),
                border = BorderStroke(
                    width = when {
                        minimalObsidianFocus && isFocused -> 2.dp
                        minimalObsidianFocus -> 1.dp
                        isFocused -> 3.dp
                        else -> 1.dp
                    },
                    color = when {
                        minimalObsidianFocus && isFocused -> ProfilePickerFocusRing
                        minimalObsidianFocus -> Color.White.copy(alpha = 0.10f)
                        isFocused -> colors.primary
                        else -> Color.White.copy(alpha = 0.12f)
                    }
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                val imageModel = entry.posterUrl.ifBlank { entry.backdropUrl }
                if (imageModel.isNotBlank()) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(colors.surfaceVariant, colors.background)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.50f to Color.Transparent,
                                    1f to colors.background.copy(alpha = 0.90f)
                                )
                            )
                        )
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = if (isFocused) 0.34f else 0.20f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (badgeInfo.isUpNext) {
                            CinemaCyan.copy(alpha = if (isFocused) 0.95f else 0.72f)
                        } else {
                            Color.White.copy(alpha = if (isFocused) 0.85f else 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(if (isTv) 30.dp else 34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = if (badgeInfo.isUpNext) {
                                "Play next episode of ${entry.title}"
                            } else {
                                "Resume ${entry.title}"
                            },
                            tint = Color.White.copy(alpha = if (isFocused) 0.96f else 0.78f),
                            modifier = Modifier.size(if (isTv) 18.dp else 20.dp)
                        )
                    }
                }
                if (hasNewEpisode && !badgeInfo.isUpNext) {
                    Surface(
                        color = BroadcastAmber,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "NEW EP",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.background,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                } else if (entry.isMovieWatched && kaiSettings.showWatchedBadges) {
                    Surface(
                        color = EmeraldSuccess,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, colors.background),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(26.dp)
                            .testTag("poster_watched_badge")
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
                if (!isTv) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.background.copy(alpha = 0.72f),
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove from Continue Watching",
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
                if (badgeInfo.pillText.isNotBlank()) {
                    Surface(
                        color = if (badgeInfo.isUpNext) {
                            Color(0xFF071B26).copy(alpha = 0.92f)
                        } else {
                            Color(0xFF060B13).copy(alpha = 0.84f)
                        },
                        shape = RoundedCornerShape(5.dp),
                        border = BorderStroke(
                            width = 0.75.dp,
                            color = if (badgeInfo.isUpNext) {
                                CinemaCyan.copy(alpha = 0.85f)
                            } else {
                                Color.White.copy(alpha = 0.16f)
                            }
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                start = 5.dp,
                                end = 5.dp,
                                bottom = if (badgeInfo.isUpNext) 6.dp else 8.dp
                            )
                            .testTag("cw_status_pill_${entry.mediaId}")
                    ) {
                        Text(
                            text = badgeInfo.pillText,
                            fontSize = if (isTv) 8.5.sp else 9.5.sp,
                            lineHeight = if (isTv) 10.sp else 11.sp,
                            fontWeight = if (badgeInfo.isUpNext) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (badgeInfo.isUpNext) CinemaCyan else Color.White.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!badgeInfo.isUpNext) {
                    LinearProgressIndicator(
                        progress = { badgeInfo.progressFraction },
                        color = if (entry.isMovieWatched) EmeraldSuccess else colors.primary,
                        trackColor = colors.background.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.5.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(CinemaCyan.copy(alpha = 0.85f))
                    )
                }
                }
            }
        }
        if (showTextLabels) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = entry.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isFocused) Color.White else colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val episodeWatched = entry.mediaType == "series" &&
                entry.isEpisodeWatched(entry.episodeId) &&
                !badgeInfo.isUpNext
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if ((episodeWatched || entry.isMovieWatched) && kaiSettings.showWatchedBadges) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Watched",
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = badgeInfo.subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        badgeInfo.isUpNext -> CinemaCyan
                        episodeWatched || entry.isMovieWatched -> EmeraldSuccess
                        else -> colors.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StreamSyncBrandBadge(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(listOf(colors.primary, BroadcastAmber))
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.LiveTv,
                contentDescription = null,
                tint = colors.background,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = "StreamSync",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.onBackground
        )
    }
}

@Composable
fun NewEpisodeAlertCard(
    alert: NewEpisodeAlert,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isTv = LocalIsTv.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "newEpScale"
    )
    val epSeason = alert.nextEpisode.season ?: 1
    val epNum = alert.nextEpisode.episode ?: 1
    val badgeLabel = if (alert.newEpisodeCount > 1) {
        "S${epSeason} E${epNum} +${alert.newEpisodeCount - 1}"
    } else {
        "S${epSeason} E${epNum}"
    }
    val cardHeight = if (isTv) 60.dp else 68.dp
    val cardWidth = if (isTv) 208.dp else 238.dp
    val thumbWidth = if (isTv) 80.dp else 92.dp
    val cardSurface = if (isTv) Color(0xFF131922) else colors.surfaceVariant

    Card(
        shape = RoundedCornerShape(if (isTv) 10.dp else 12.dp),
        colors = CardDefaults.cardColors(containerColor = cardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused) 10.dp else 2.dp),
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = if (isFocused) ProfilePickerFocusRing else BroadcastAmber.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .noIndicationClickable(onClick = onClick)
            .testTag("new_episode_card_${alert.mediaId}")
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(thumbWidth)
                    .fillMaxHeight()
            ) {
                val imageCandidates = remember(
                    alert.mediaId,
                    alert.nextEpisode.thumbnail,
                    alert.backdropUrl,
                    alert.posterUrl
                ) {
                    val imdbFallbackPoster = alert.mediaId
                        .takeIf { it.startsWith("tt") && it.length >= 6 }
                        ?.let { "https://images.metahub.space/poster/medium/$it/img" }
                    buildArtworkFallbackChain(
                        alert.nextEpisode.thumbnail,
                        alert.backdropUrl,
                        alert.posterUrl,
                        imdbFallbackPoster
                    )
                }
                var imageCandidateIndex by remember(imageCandidates) { mutableIntStateOf(0) }
                val activeImageModel = imageCandidates.getOrNull(imageCandidateIndex)
                if (!activeImageModel.isNullOrBlank()) {
                    AsyncImage(
                        model = activeImageModel,
                        contentDescription = alert.seriesTitle,
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (imageCandidateIndex < imageCandidates.size) {
                                imageCandidateIndex += 1
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NewReleases,
                            contentDescription = null,
                            tint = BroadcastAmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.65f to Color.Transparent,
                                    1f to cardSurface
                                )
                            )
                        )
                )
            }

            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(
                        start = 6.dp,
                        end = if (isTv) 8.dp else 10.dp,
                        top = 4.dp,
                        bottom = 4.dp
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        color = BroadcastAmber,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            fontSize = if (isTv) 9.sp else 9.5.sp,
                            lineHeight = if (isTv) 11.sp else 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0A0D12),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    if (alert.releasedDateLabel.isNotBlank()) {
                        Text(
                            text = alert.releasedDateLabel,
                            fontSize = if (isTv) 9.5.sp else 10.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = alert.seriesTitle,
                    fontSize = if (isTv) 12.sp else 13.sp,
                    lineHeight = if (isTv) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = alert.nextEpisode.title?.takeIf { it.isNotBlank() } ?: "Episode $epNum",
                    fontSize = if (isTv) 10.sp else 11.sp,
                    lineHeight = if (isTv) 12.sp else 13.sp,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

internal fun buildArtworkFallbackChain(vararg candidates: String?): List<String> =
    candidates.mapNotNull { it?.trim()?.takeIf { url -> url.isNotEmpty() } }.distinct()
