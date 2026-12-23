package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.UserProfile
import com.example.ui.components.LocalIsTv
import com.example.ui.components.ProfileIconOptions
import com.example.ui.components.noIndicationClickable
import com.example.ui.components.profileIconForKey
import com.example.ui.components.resolveAvatarVisualSpec
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ProfilePalette
import com.example.ui.theme.ProfilePickerBrandBottom
import com.example.ui.theme.ProfilePickerBrandTop
import com.example.ui.theme.ProfilePickerCenterMidnight
import com.example.ui.theme.ProfilePickerCyanGlow
import com.example.ui.theme.ProfilePickerDarkNavyGlyph
import com.example.ui.theme.ProfilePickerEdgeObsidian
import com.example.ui.theme.ProfilePickerFocusRing
import com.example.ui.theme.ProfilePickerKidsAmberText
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.parseHexColor
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilePickerScreen(
    profilesState: UiState<List<UserProfile>>,
    onProfileSelected: (UserProfile) -> Unit,
    onVerifyPin: (UserProfile, String) -> Boolean,
    onSaveProfile: (
        existing: UserProfile?,
        name: String,
        colorHex: String,
        iconKey: String,
        rawPin: String,
        clearPin: Boolean,
        kidsMode: Boolean,
        autoSelect: Boolean
    ) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSignOut: () -> Unit,
    isLocalMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    var manageMode by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<UserProfile?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pinPromptProfile by remember { mutableStateOf<UserProfile?>(null) }
    val firstProfileFocusRequester = remember { FocusRequester() }

    val loadedProfiles = (profilesState as? UiState.Success)?.data
    LaunchedEffect(loadedProfiles?.size, showCreateDialog, editingProfile, pinPromptProfile) {
        if (loadedProfiles != null && !showCreateDialog && editingProfile == null && pinPromptProfile == null) {
            delay(80L)
            runCatching { firstProfileFocusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ProfilePickerEdgeObsidian,
                        ProfilePickerCenterMidnight,
                        ProfilePickerEdgeObsidian
                    )
                )
            )
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ProfilePickerCenterMidnight.copy(alpha = 0.95f),
                            ProfilePickerCenterMidnight.copy(alpha = 0.55f),
                            ProfilePickerEdgeObsidian
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.48f),
                        radius = maxOf(size.width, size.height) * 0.68f
                    )
                )
            }
            .safeDrawingPadding()
            .testTag("profile_picker_screen")
    ) {
        val wideLayout = isTv || maxWidth >= 700.dp
        val horizontalPad = if (wideLayout) 40.dp else 24.dp
        val verticalPad = if (wideLayout) 20.dp else 20.dp
        val itemCount = ((loadedProfiles?.size ?: 0) + if ((loadedProfiles?.size ?: 0) < 8) 1 else 0).coerceAtLeast(1)
        val avatarSize = when {
            !wideLayout -> 112.dp
            itemCount <= 4 && maxWidth >= 820.dp -> 128.dp
            itemCount == 5 -> 114.dp
            else -> 104.dp
        }
        val avatarSpacing = when {
            !wideLayout -> 20.dp
            itemCount <= 4 -> 28.dp
            itemCount == 5 -> 22.dp
            else -> 18.dp
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!wideLayout) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(vertical = verticalPad),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header Bar: Glowing Cyan-Blue Brand Icon + Wordmark (left) & Frosted Glass Sign Out Pill (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfilePickerBrandMark()
                FrostedGlassPillButton(
                    text = stringResource(if (isLocalMode) R.string.sign_in_for_sync else R.string.sign_out),
                    icon = if (isLocalMode) Icons.AutoMirrored.Filled.Login else Icons.AutoMirrored.Filled.Logout,
                    active = false,
                    onClick = onSignOut,
                    modifier = Modifier.testTag("profile_picker_sign_out_button")
                )
            }

            if (wideLayout) {
                Spacer(modifier = Modifier.weight(0.48f))
            } else {
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Centered Title & Muted Subtitle
            Text(
                text = stringResource(R.string.whos_watching),
                fontSize = if (wideLayout) 32.sp else 30.sp,
                lineHeight = if (wideLayout) 38.sp else 36.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.5).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = horizontalPad)
                    .testTag("profile_picker_title")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isLocalMode) {
                    "Local device mode — profiles, add-ons, and IPTV are saved on this device. Sign in anytime to sync across TVs."
                } else {
                    stringResource(R.string.whos_watching_subtitle)
                },
                fontSize = if (wideLayout) 13.5.sp else 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Normal,
                color = MutedSlate,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = horizontalPad)
                    .widthIn(max = 560.dp)
                    .testTag("profile_picker_subtitle")
            )

            Spacer(modifier = Modifier.height(if (wideLayout) 18.dp else 28.dp))

            when (profilesState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.height(avatarSize + 52.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ProfilePickerCyanGlow)
                    }
                }
                is UiState.Error -> {
                    Text(
                        text = profilesState.message,
                        color = colors.error,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = horizontalPad)
                    )
                }
                is UiState.Success -> {
                    val profiles = profilesState.data
                    if (wideLayout) {
                        val rowState = rememberLazyListState()
                        val density = LocalDensity.current
                        var focusedTileIndex by remember { mutableIntStateOf(-1) }
                        val canScrollLeft by remember(rowState) {
                            derivedStateOf { rowState.canScrollBackward }
                        }
                        val canScrollRight by remember(rowState) {
                            derivedStateOf { rowState.canScrollForward }
                        }

                        LaunchedEffect(focusedTileIndex, profiles.size) {
                            if (focusedTileIndex < 0) return@LaunchedEffect
                            if (!rowState.canScrollBackward && !rowState.canScrollForward) return@LaunchedEffect
                            val layoutInfo = rowState.layoutInfo
                            val viewportWidth = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
                            if (viewportWidth <= 0) return@LaunchedEffect
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusedTileIndex }
                            val itemWidthPx = itemInfo?.size ?: with(density) { (avatarSize + 21.dp).roundToPx() }
                            val centerOffset = -((viewportWidth - itemWidthPx) / 2).coerceAtLeast(0)
                            rowState.animateScrollToItem(
                                index = focusedTileIndex,
                                scrollOffset = centerOffset
                            )
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            LazyRow(
                                state = rowState,
                                horizontalArrangement = Arrangement.spacedBy(
                                    space = avatarSpacing,
                                    alignment = Alignment.CenterHorizontally
                                ),
                                contentPadding = PaddingValues(
                                    horizontal = horizontalPad,
                                    vertical = 16.dp
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_picker_row")
                            ) {
                                itemsIndexed(
                                    items = profiles,
                                    key = { _, profile -> "profile_${profile.id}" }
                                ) { index, profile ->
                                    MinimalProfileAvatarTile(
                                        profile = profile,
                                        avatarSize = avatarSize,
                                        manageMode = manageMode,
                                        onFocusGained = { focusedTileIndex = index },
                                        onClick = {
                                            if (manageMode) {
                                                editingProfile = profile
                                            } else if (profile.hasPin) {
                                                pinPromptProfile = profile
                                            } else {
                                                onProfileSelected(profile)
                                            }
                                        },
                                        modifier = if (index == 0) {
                                            Modifier.focusRequester(firstProfileFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                }

                                if (profiles.size < 8) {
                                    item(key = "add_profile_tile") {
                                        MinimalAddProfileTile(
                                            avatarSize = avatarSize,
                                            onFocusGained = { focusedTileIndex = profiles.size },
                                            onClick = { showCreateDialog = true },
                                            modifier = if (profiles.isEmpty()) {
                                                Modifier.focusRequester(firstProfileFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        )
                                    }
                                }
                            }

                            if (canScrollLeft) {
                                Surface(
                                    shape = CircleShape,
                                    color = ProfilePickerEdgeObsidian.copy(alpha = 0.82f),
                                    border = BorderStroke(1.dp, ProfilePickerFocusRing.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 10.dp, bottom = 24.dp)
                                        .size(30.dp)
                                        .testTag("profile_picker_scroll_left_hint")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = "More profiles to the left",
                                            tint = ProfilePickerFocusRing,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            if (canScrollRight) {
                                Surface(
                                    shape = CircleShape,
                                    color = ProfilePickerEdgeObsidian.copy(alpha = 0.82f),
                                    border = BorderStroke(1.dp, ProfilePickerFocusRing.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 10.dp, bottom = 24.dp)
                                        .size(30.dp)
                                        .testTag("profile_picker_scroll_right_hint")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "More profiles to the right",
                                            tint = ProfilePickerFocusRing,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(avatarSpacing, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad)
                                .testTag("profile_picker_row")
                        ) {
                            profiles.forEachIndexed { index, profile ->
                                MinimalProfileAvatarTile(
                                    profile = profile,
                                    avatarSize = avatarSize,
                                    manageMode = manageMode,
                                    onClick = {
                                        if (manageMode) {
                                            editingProfile = profile
                                        } else if (profile.hasPin) {
                                            pinPromptProfile = profile
                                        } else {
                                            onProfileSelected(profile)
                                        }
                                    },
                                    modifier = if (index == 0) {
                                        Modifier.focusRequester(firstProfileFocusRequester)
                                    } else {
                                        Modifier
                                    }
                                )
                            }

                            if (profiles.size < 8) {
                                MinimalAddProfileTile(
                                    avatarSize = avatarSize,
                                    onClick = { showCreateDialog = true },
                                    modifier = if (profiles.isEmpty()) {
                                        Modifier.focusRequester(firstProfileFocusRequester)
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }
                    }

                    if (wideLayout) {
                        Spacer(modifier = Modifier.weight(0.68f))
                    } else {
                        Spacer(modifier = Modifier.height(32.dp))
                    }

                    if (profiles.isNotEmpty()) {
                        FrostedGlassPillButton(
                            text = if (manageMode) stringResource(R.string.done) else stringResource(R.string.manage_profiles),
                            icon = Icons.Default.Edit,
                            active = manageMode,
                            onClick = { manageMode = !manageMode },
                            modifier = Modifier.testTag("manage_profiles_button")
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingProfile != null) {
        val isFirstProfile = (profilesState as? UiState.Success)?.data.isNullOrEmpty()
        ProfileEditorDialog(
            existingProfile = editingProfile,
            onDismiss = {
                showCreateDialog = false
                editingProfile = null
            },
            onSave = { name, colorHex, iconKey, rawPin, clearPin, kidsMode ->
                onSaveProfile(
                    editingProfile,
                    name,
                    colorHex,
                    iconKey,
                    rawPin,
                    clearPin,
                    kidsMode,
                    editingProfile == null && isFirstProfile
                )
                showCreateDialog = false
                editingProfile = null
            },
            onDelete = editingProfile?.let { prof ->
                {
                    onDeleteProfile(prof.id)
                    editingProfile = null
                }
            }
        )
    }

    pinPromptProfile?.let { lockedProfile ->
        PinVerificationDialog(
            profile = lockedProfile,
            onDismiss = { pinPromptProfile = null },
            onVerify = { pin ->
                val ok = onVerifyPin(lockedProfile, pin)
                if (ok) {
                    pinPromptProfile = null
                    onProfileSelected(lockedProfile)
                }
                ok
            }
        )
    }
}

@Composable
private fun ProfilePickerBrandMark(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.testTag("profile_picker_brand_mark")
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ProfilePickerCyanGlow.copy(alpha = 0.48f),
                                ProfilePickerCyanGlow.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.maxDimension * 0.92f
                        ),
                        radius = size.maxDimension * 0.92f
                    )
                }
                .clip(RoundedCornerShape(11.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(ProfilePickerBrandTop, ProfilePickerBrandBottom)
                    )
                )
                .border(
                    width = 1.dp,
                    color = ProfilePickerFocusRing.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(11.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.LiveTv,
                contentDescription = stringResource(R.string.app_name),
                tint = ProfilePickerDarkNavyGlyph,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = stringResource(R.string.app_name),
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.2).sp,
            color = Color.White
        )
    }
}

@Composable
private fun FrostedGlassPillButton(
    text: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "frostedPillScale"
    )
    val fillColor by animateColorAsState(
        targetValue = when {
            focused -> Color.White.copy(alpha = 0.14f)
            active -> ProfilePickerCyanGlow.copy(alpha = 0.18f)
            else -> Color.White.copy(alpha = 0.06f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "frostedPillFill"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> ProfilePickerFocusRing.copy(alpha = 0.92f)
            active -> ProfilePickerCyanGlow.copy(alpha = 0.65f)
            else -> Color.White.copy(alpha = 0.12f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "frostedPillBorder"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            focused || active -> Color.White
            else -> Color.White.copy(alpha = 0.65f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "frostedPillContent"
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = fillColor,
        border = BorderStroke(if (focused) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .noIndicationClickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = if (focused || active) FontWeight.Medium else FontWeight.Normal,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MinimalProfileAvatarTile(
    profile: UserProfile,
    avatarSize: Dp,
    manageMode: Boolean,
    onFocusGained: () -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.03f
            focused -> 1.10f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "profileAvatarScale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "profileFocusGlow"
    )
    val labelColor by animateColorAsState(
        targetValue = if (focused) Color.White else Color.White.copy(alpha = 0.88f),
        animationSpec = tween(durationMillis = 180),
        label = "profileLabelColor"
    )

    val visual = remember(profile.avatarColorHex, profile.avatarIcon, profile.kidsMode) {
        resolveAvatarVisualSpec(profile)
    }
    val ringGap = 3.dp
    val ringStroke = 2.5.dp
    val outerRingSize = avatarSize + (ringGap + ringStroke) * 2
    val labelFontSize = if (avatarSize <= 114.dp) 15.5.sp else 17.sp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(outerRingSize + 10.dp)
            .onFocusChanged {
                val nowFocused = it.isFocused
                focused = nowFocused
                if (nowFocused) onFocusGained()
            }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .testTag("profile_tile_${profile.name}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(outerRingSize)
                .scale(scale)
                .drawBehind {
                    if (glowAlpha > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ProfilePickerCyanGlow.copy(alpha = 0.48f * glowAlpha),
                                    ProfilePickerCyanGlow.copy(alpha = 0.18f * glowAlpha),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.maxDimension * 0.72f
                            ),
                            radius = size.maxDimension * 0.72f
                        )
                    }
                }
                .then(
                    if (focused) {
                        Modifier.border(
                            width = ringStroke,
                            color = ProfilePickerFocusRing,
                            shape = CircleShape
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            // Glossy circular avatar disc
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(visual.topColor, visual.bottomColor)
                        )
                    )
                    .drawBehind {
                        // Subtle top specular dome sheen matching the glass-disc TV aesthetic
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (visual.glossHighlight) 0.34f else 0.18f),
                                    Color.White.copy(alpha = if (visual.glossHighlight) 0.10f else 0.04f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.16f),
                                radius = size.width * 0.58f
                            ),
                            radius = size.width * 0.58f,
                            center = Offset(size.width * 0.5f, size.height * 0.16f)
                        )
                    }
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (focused) 0.35f else 0.14f),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = profileIconForKey(profile.avatarIcon),
                    contentDescription = profile.name,
                    tint = visual.glyphTint,
                    modifier = Modifier.size(avatarSize * 0.46f)
                )

                if (manageMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ProfilePickerEdgeObsidian.copy(alpha = 0.62f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit ${profile.name}",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }

            if (profile.hasPin) {
                Surface(
                    shape = CircleShape,
                    color = ProfilePickerCenterMidnight,
                    border = BorderStroke(1.dp, ProfilePickerFocusRing.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "PIN protected",
                            tint = ProfilePickerFocusRing,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (avatarSize <= 114.dp) 10.dp else 13.dp))

        Text(
            text = profile.name,
            fontSize = labelFontSize,
            fontWeight = if (focused) FontWeight.Medium else FontWeight.Normal,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        if (profile.kidsMode) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = BroadcastAmber.copy(alpha = 0.18f),
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(0.75.dp, ProfilePickerKidsAmberText.copy(alpha = 0.32f)),
                modifier = Modifier.testTag("profile_kids_badge_${profile.name}")
            ) {
                Text(
                    text = "KIDS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = ProfilePickerKidsAmberText,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun MinimalAddProfileTile(
    avatarSize: Dp,
    onFocusGained: () -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.03f
            focused -> 1.10f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "addProfileAvatarScale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "addProfileFocusGlow"
    )
    val labelColor by animateColorAsState(
        targetValue = if (focused) Color.White else MutedSlate,
        animationSpec = tween(durationMillis = 180),
        label = "addProfileLabelColor"
    )

    val ringGap = 3.dp
    val ringStroke = 2.5.dp
    val outerRingSize = avatarSize + (ringGap + ringStroke) * 2
    val labelFontSize = if (avatarSize <= 114.dp) 15.5.sp else 17.sp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(outerRingSize + 10.dp)
            .onFocusChanged {
                val nowFocused = it.isFocused
                focused = nowFocused
                if (nowFocused) onFocusGained()
            }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .testTag("add_profile_button")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(outerRingSize)
                .scale(scale)
                .drawBehind {
                    if (glowAlpha > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ProfilePickerCyanGlow.copy(alpha = 0.42f * glowAlpha),
                                    ProfilePickerCyanGlow.copy(alpha = 0.14f * glowAlpha),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.maxDimension * 0.72f
                            ),
                            radius = size.maxDimension * 0.72f
                        )
                    }
                }
                .then(
                    if (focused) {
                        Modifier.border(
                            width = ringStroke,
                            color = ProfilePickerFocusRing,
                            shape = CircleShape
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (focused) 0.16f else 0.10f),
                                Color.White.copy(alpha = if (focused) 0.08f else 0.05f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (focused) 0.28f else 0.12f),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.add_profile),
                    tint = if (focused) Color.White else Color.White.copy(alpha = 0.48f),
                    modifier = Modifier.size(avatarSize * 0.34f)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (avatarSize <= 114.dp) 10.dp else 13.dp))

        Text(
            text = stringResource(R.string.add_profile),
            fontSize = labelFontSize,
            fontWeight = if (focused) FontWeight.Medium else FontWeight.Normal,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorDialog(
    existingProfile: UserProfile?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean, Boolean) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(existingProfile?.name.orEmpty()) }
    var colorHex by remember { mutableStateOf(existingProfile?.avatarColorHex ?: ProfilePalette.first()) }
    var iconKey by remember { mutableStateOf(existingProfile?.avatarIcon ?: "movie") }
    var pinInput by remember { mutableStateOf("") }
    var clearPin by remember { mutableStateOf(false) }
    var kidsMode by remember { mutableStateOf(existingProfile?.kidsMode ?: false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = {
            Text(
                text = if (existingProfile == null) stringResource(R.string.add_profile) else stringResource(R.string.edit_profile),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 30) name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                Text("Avatar Color", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfilePalette.forEach { hex ->
                        val selected = hex.equals(colorHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }

                Text("Avatar Icon", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileIconOptions.forEach { (key, label) ->
                        FilterChip(
                            selected = iconKey == key,
                            onClick = { iconKey = key },
                            label = { Text(label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = profileIconForKey(key),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { input ->
                        if (input.length <= 4 && input.all { it.isDigit() }) {
                            pinInput = input
                            if (input.isNotEmpty()) clearPin = false
                        }
                    },
                    label = {
                        Text(
                            if (existingProfile?.hasPin == true && !clearPin) {
                                "Change 4-Digit PIN (leave blank to keep)"
                            } else {
                                "Optional 4-Digit PIN"
                            }
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_pin_input")
                )

                if (existingProfile?.hasPin == true) {
                    TextButton(onClick = {
                        clearPin = !clearPin
                        if (clearPin) pinInput = ""
                    }) {
                        Text(if (clearPin) "PIN will be removed" else "Remove existing PIN")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Kids Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Badge profile for family-friendly viewing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = kidsMode,
                        onCheckedChange = { kidsMode = it }
                    )
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isEmpty()) {
                        validationError = "Please enter a profile name."
                    } else if (pinInput.isNotEmpty() && pinInput.length != 4) {
                        validationError = "PIN must be exactly 4 digits."
                    } else {
                        onSave(clean, colorHex, iconKey, pinInput, clearPin, kidsMode)
                    }
                },
                modifier = Modifier.testTag("save_profile_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_profile_button")
                    ) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
private fun PinVerificationDialog(
    profile: UserProfile,
    onDismiss: () -> Unit,
    onVerify: (String) -> Boolean
) {
    var pin by remember { mutableStateOf("") }
    var wrongPin by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        icon = {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = CinemaCyan
            )
        },
        title = { Text("Enter PIN for ${profile.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        if (input.length <= 4 && input.all { it.isDigit() }) {
                            pin = input
                            wrongPin = false
                            if (input.length == 4) {
                                if (!onVerify(input)) {
                                    wrongPin = true
                                    pin = ""
                                }
                            }
                        }
                    },
                    label = { Text("4-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verify_pin_input")
                )
                if (wrongPin) {
                    Text(
                        text = "Incorrect PIN. Try again.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!onVerify(pin)) {
                        wrongPin = true
                        pin = ""
                    }
                }
            ) {
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
