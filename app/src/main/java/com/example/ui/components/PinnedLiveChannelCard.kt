package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.settings.LiveChannelSnapshot
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.ProfilePickerCyanGlow
import com.example.ui.theme.ProfilePickerFocusRing
import java.io.File

private val LiveRedBadgeColor = Color(0xFFD92626)
private val LiveCardCornerRadius = 12.dp

/**
 * Computes a proportional 16:9 Pinned Live Channel card width on Google TV so the live row sits
 * cleanly between the Hero banner and movie posters without crowding the viewport.
 */
internal fun computeTvLiveChannelCardWidthDp(rowPosterWidth: Dp): Dp {
    return (rowPosterWidth * 2.0f).coerceIn(146.dp, 184.dp)
}

internal fun resolvePinnedLiveSubtitle(
    favorite: IptvFavorite,
    liveChannel: IptvChannel?,
    nowMs: Long = System.currentTimeMillis()
): String {
    val currentTitle = liveChannel?.currentProgram(nowMs)?.title?.trim().orEmpty()
        .ifBlank { liveChannel?.nowPlayingTitle?.trim().orEmpty() }
    if (currentTitle.isNotBlank()) return currentTitle
    val group = liveChannel?.groupTitle?.trim().orEmpty()
        .ifBlank { favorite.groupTitle.trim() }
    return if (group.isNotBlank()) "Live • $group" else "Live Broadcast"
}

@Composable
fun PinnedLiveChannelCard(
    favorite: IptvFavorite,
    liveChannel: IptvChannel? = null,
    snapshot: LiveChannelSnapshot? = null,
    cardWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showPinBadge: Boolean = true,
    liveBadgeText: String? = null,
    liveBadgeColor: Color = LiveRedBadgeColor,
    cardTestTag: String = "pinned_live_card_${favorite.channelKey}",
    snapshotTestTag: String = "pinned_live_snapshot_${favorite.channelKey}"
) {
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cardHeight = cardWidth * (9f / 16f)
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.97f
            isFocused -> 1.05f
            else -> 1f
        },
        animationSpec = spring(stiffness = 460f),
        label = "pinnedLiveScale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = tween(durationMillis = 170),
        label = "pinnedLiveGlow"
    )

    val subtitle = remember(favorite, liveChannel) {
        resolvePinnedLiveSubtitle(favorite, liveChannel)
    }
    val liveProgress = remember(liveChannel) {
        liveChannel?.liveProgressFraction()
    }
    val snapshotFile = remember(snapshot?.filePath, snapshot?.capturedAtMs) {
        snapshot?.filePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }
    val shape = RoundedCornerShape(LiveCardCornerRadius)

    Box(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .scale(scale)
            .drawBehind {
                if (glowAlpha > 0.01f) {
                    val spread = 9.dp.toPx()
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ProfilePickerCyanGlow.copy(alpha = 0.42f * glowAlpha),
                                ProfilePickerCyanGlow.copy(alpha = 0.14f * glowAlpha),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.maxDimension * 0.72f
                        ),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2f, size.height + spread * 2f),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(Color(0xFF0A121E))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) ProfilePickerFocusRing else Color.White.copy(alpha = 0.14f),
                shape = shape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .semantics {
                role = Role.Button
                contentDescription = "${favorite.channelName}, $subtitle"
            }
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .testTag(cardTestTag)
    ) {
        // Layer 1: Captured "last seen on TV" 16:9 frame or rich atmospheric studio fallback
        if (snapshotFile != null && snapshot != null) {
            val imageRequest = remember(snapshotFile.absolutePath, snapshot.capturedAtMs) {
                ImageRequest.Builder(context)
                    .data(snapshotFile)
                    .memoryCacheKey("live_snap_${favorite.channelKey}_${snapshot.capturedAtMs}")
                    .diskCacheKey("live_snap_${favorite.channelKey}_${snapshot.capturedAtMs}")
                    .crossfade(180)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(snapshotTestTag)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF13243A),
                                Color(0xFF0C1829),
                                Color(0xFF070C14)
                            )
                        )
                    )
            ) {
                // Subtle broadcast studio ambient highlight
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    CinemaCyan.copy(alpha = 0.18f),
                                    Color.Transparent
                                ),
                                center = Offset(260f, 36f),
                                radius = 260f
                            )
                        )
                )
                val fallbackLogo = favorite.logoUrl.ifBlank { liveChannel?.logoUrl.orEmpty() }
                if (fallbackLogo.isNotBlank()) {
                    AsyncImage(
                        model = fallbackLogo,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 14.dp, bottom = 14.dp)
                            .size(if (isTv) 54.dp else 68.dp)
                            .alpha(0.24f)
                    )
                }
            }
        }

        // Layer 2: Cinematic bottom-heavy readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 0.24f),
                            0.30f to Color.Transparent,
                            0.56f to Color(0xFF060B13).copy(alpha = 0.62f),
                            1f to Color(0xFF050910).copy(alpha = 0.94f)
                        )
                    )
                )
        )

        // Layer 3: Top-left LIVE / SPORTS pill
        Surface(
            color = liveBadgeColor,
            shape = RoundedCornerShape(5.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = if (isTv) 6.dp else 8.dp, start = if (isTv) 7.dp else 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isTv) 4.5.dp else 5.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
                Text(
                    text = liveBadgeText ?: stringResource(R.string.live_badge),
                    fontSize = if (isTv) 8.5.sp else 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        // Layer 4: Top-right subtle translucent Pin indicator (pinned favorites only)
        if (showPinBadge) {
            Surface(
                color = Color.Black.copy(alpha = 0.50f),
                shape = CircleShape,
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.20f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = if (isTv) 6.dp else 7.dp, end = if (isTv) 6.dp else 7.dp)
                    .size(if (isTv) 19.dp else 22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier
                            .size(if (isTv) 10.dp else 12.dp)
                            .rotate(35f)
                    )
                }
            }
        }

        // Layer 5: Bottom channel logo + title + live show subtitle + progress bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    start = if (isTv) 7.dp else 9.dp,
                    end = if (isTv) 7.dp else 9.dp,
                    bottom = if (isTv) 6.dp else 7.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 4.dp else 5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 6.dp else 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val logoModel = favorite.logoUrl.ifBlank { liveChannel?.logoUrl.orEmpty() }
                Box(
                    modifier = Modifier
                        .size(if (isTv) 24.dp else 30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF0C1422).copy(alpha = 0.90f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (logoModel.isNotBlank()) {
                        AsyncImage(
                            model = logoModel,
                            contentDescription = favorite.channelName,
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
                            modifier = Modifier.size(if (isTv) 13.dp else 16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = favorite.channelName,
                        fontSize = if (isTv) 11.sp else 12.5.sp,
                        lineHeight = if (isTv) 13.sp else 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = if (isTv) 9.sp else 10.5.sp,
                        lineHeight = if (isTv) 11.sp else 13.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Sleek live progress track along the bottom edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
            ) {
                if (liveProgress != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(liveProgress.coerceIn(0.06f, 1f))
                            .clip(CircleShape)
                            .background(CinemaCyan)
                    )
                }
            }
        }
    }
}
