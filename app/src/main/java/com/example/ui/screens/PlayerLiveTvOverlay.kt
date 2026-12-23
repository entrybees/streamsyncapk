package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IptvChannel
import com.example.ui.components.LocalIsTv
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.theme.ProfilePickerFocusRing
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
import kotlinx.coroutines.delay

private sealed interface MiniGuideGroupEntry {
    val stableKey: String

    data class Group(
        val id: String,
        val label: String,
        val icon: ImageVector? = null,
        val iconTint: Color = TiviMutedText,
        val count: Int? = null
    ) : MiniGuideGroupEntry {
        override val stableKey: String = "mg_grp_$id"
    }

    data object Divider : MiniGuideGroupEntry {
        override val stableKey: String = "mg_grp_divider"
    }
}

/**
 * Modern flat two-pane TiviMate-inspired fullscreen Live TV Mini-Guide overlay.
 *
 * - Left pane: Vertical Groups Rail (Favorites, Recent, and provider groups in factory order).
 * - Right pane: Flat matte channel list for the selected group.
 * - D-pad Left from ANY channel jumps straight to the Groups Rail (never scroll up through hundreds of channels!).
 * - D-pad Right (or OK) from any group jumps straight into that group's channels; D-pad Right from channels closes the drawer.
 */
@Composable
fun LiveTvMiniGuideDrawer(
    channels: List<IptvChannel>,
    currentChannelKey: String,
    favoriteKeys: Set<String>,
    recentKeys: List<String>,
    nowMs: Long,
    onSelectChannel: (IptvChannel) -> Unit,
    onClose: () -> Unit,
    orderedCategoryNames: List<String> = emptyList(),
    pinnedCategories: Set<String> = emptySet(),
    hiddenCategories: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current

    val visibleChannelsBase = remember(channels, hiddenCategories) {
        if (hiddenCategories.isEmpty()) channels
        else channels.filterNot { hiddenCategories.contains(it.groupTitle) }
    }

    val recentChannels = remember(channels, recentKeys) {
        val byKey = channels.associateBy { it.channelKey }
        recentKeys.mapNotNull { byKey[it] }
    }

    val providerGroups = remember(visibleChannelsBase, orderedCategoryNames, pinnedCategories, hiddenCategories) {
        val present = visibleChannelsBase
            .map { it.groupTitle }
            .filter { it.isNotBlank() && !hiddenCategories.contains(it) }
            .distinct()
        val presentSet = present.toSet()
        val factoryOrdered = orderedCategoryNames.filter { it in presentSet }
        val factorySet = factoryOrdered.toSet()
        val extras = present.filterNot { it in factorySet }
            .filterNot { grp -> grp.equals("Live TV", ignoreCase = true) && factoryOrdered.isNotEmpty() }
        val combined = (factoryOrdered + extras).distinct()
        val pinned = combined.filter { pinnedCategories.contains(it) }
        val normal = combined.filterNot { pinnedCategories.contains(it) }
        pinned + normal
    }

    val groupEntries = remember(providerGroups, favoriteKeys.size, recentChannels.size, pinnedCategories) {
        buildList<MiniGuideGroupEntry> {
            add(
                MiniGuideGroupEntry.Group(
                    id = "FAVORITES",
                    label = "Favorites",
                    icon = Icons.Default.Star,
                    iconTint = BroadcastAmber,
                    count = favoriteKeys.size.takeIf { it > 0 }
                )
            )
            if (recentChannels.isNotEmpty()) {
                add(
                    MiniGuideGroupEntry.Group(
                        id = "RECENT",
                        label = "Recent",
                        icon = Icons.Default.History,
                        iconTint = TiviAccentBlue,
                        count = recentChannels.size
                    )
                )
            }
            if (providerGroups.isNotEmpty()) {
                add(MiniGuideGroupEntry.Divider)
                providerGroups.forEach { grp ->
                    val isPinned = pinnedCategories.contains(grp)
                    add(
                        MiniGuideGroupEntry.Group(
                            id = grp,
                            label = grp,
                            icon = if (isPinned) Icons.Default.PushPin else null,
                            iconTint = TiviAccentBlue
                        )
                    )
                }
            }
        }
    }

    val currentChannel = remember(channels, currentChannelKey) {
        channels.firstOrNull { it.channelKey == currentChannelKey }
    }

    val initialGroup = remember(currentChannel, providerGroups, favoriteKeys) {
        val chGroup = currentChannel?.groupTitle.orEmpty()
        when {
            chGroup.isNotBlank() && chGroup in providerGroups -> chGroup
            currentChannel != null && favoriteKeys.contains(currentChannel.channelKey) -> "FAVORITES"
            providerGroups.isNotEmpty() -> providerGroups.first()
            else -> "FAVORITES"
        }
    }

    var selectedGroup by remember { mutableStateOf(initialGroup) }

    val filteredChannels = remember(visibleChannelsBase, channels, recentChannels, selectedGroup, favoriteKeys) {
        when (selectedGroup) {
            "FAVORITES" -> channels.filter { favoriteKeys.contains(it.channelKey) }
            "RECENT" -> recentChannels
            else -> visibleChannelsBase.filter { it.groupTitle == selectedGroup }
        }
    }

    val selectedGroupLabel = remember(selectedGroup) {
        when (selectedGroup) {
            "FAVORITES" -> "Favorites"
            "RECENT" -> "Recent"
            else -> selectedGroup
        }
    }

    val groupListState = rememberLazyListState()
    val channelListState = rememberLazyListState()
    val selectedGroupFocusRequester = remember { FocusRequester() }
    val channelFocusRequester = remember { FocusRequester() }

    var focusGroupRailTrigger by remember { mutableIntStateOf(0) }
    var focusChannelListTrigger by remember { mutableIntStateOf(0) }

    // Scroll right pane cleanly whenever selected group changes (without stealing focus from Groups rail)
    LaunchedEffect(selectedGroup) {
        val currentIdx = filteredChannels.indexOfFirst { it.channelKey == currentChannelKey }
        if (currentIdx >= 0) {
            channelListState.scrollToItem((currentIdx - 2).coerceAtLeast(0))
        } else {
            channelListState.scrollToItem(0)
        }
    }

    // Initial open: align both panes to the active group & channel, then focus the active channel
    LaunchedEffect(Unit) {
        val grpIdx = groupEntries.indexOfFirst { it is MiniGuideGroupEntry.Group && it.id == selectedGroup }
        if (grpIdx >= 0) {
            groupListState.scrollToItem((grpIdx - 2).coerceAtLeast(0))
        }
        val chIdx = filteredChannels.indexOfFirst { it.channelKey == currentChannelKey }
        if (chIdx >= 0) {
            channelListState.scrollToItem((chIdx - 2).coerceAtLeast(0))
        }
        delay(48L)
        if (filteredChannels.isNotEmpty()) {
            runCatching { channelFocusRequester.requestFocus() }
                .onFailure { runCatching { selectedGroupFocusRequester.requestFocus() } }
        } else {
            runCatching { selectedGroupFocusRequester.requestFocus() }
        }
    }

    // Jump focus straight to the active group in the left rail (1 press Left from ANY channel!)
    LaunchedEffect(focusGroupRailTrigger) {
        if (focusGroupRailTrigger == 0) return@LaunchedEffect
        val grpIdx = groupEntries.indexOfFirst { it is MiniGuideGroupEntry.Group && it.id == selectedGroup }
        if (grpIdx >= 0) {
            groupListState.scrollToItem((grpIdx - 2).coerceAtLeast(0))
        }
        delay(32L)
        runCatching { selectedGroupFocusRequester.requestFocus() }
    }

    // Jump focus straight into the right channel list (1 press Right or OK from ANY group!)
    LaunchedEffect(focusChannelListTrigger) {
        if (focusChannelListTrigger == 0) return@LaunchedEffect
        if (filteredChannels.isEmpty()) return@LaunchedEffect
        val currentIdx = filteredChannels.indexOfFirst { it.channelKey == currentChannelKey }
        val targetIdx = if (currentIdx >= 0) currentIdx else 0
        channelListState.scrollToItem((targetIdx - 2).coerceAtLeast(0))
        delay(32L)
        runCatching { channelFocusRequester.requestFocus() }
    }

    val activeChannelIndex = remember(filteredChannels, currentChannelKey) {
        val idx = filteredChannels.indexOfFirst { it.channelKey == currentChannelKey }
        if (idx >= 0) idx else 0
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .safeDrawingPadding()
            .testTag("player_live_mini_guide")
    ) {
        val wideLayout = isTv || maxWidth >= 600.dp
        val drawerWidth = if (wideLayout) 568.dp else (maxWidth * 0.94f).coerceAtMost(460.dp)
        val groupPaneWidth = if (wideLayout) 204.dp else 136.dp

        Row(
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
        ) {
            // LEFT PANE: Flat Vertical Groups Rail (same TiviMate look & factory order as main Guide)
            Column(
                modifier = Modifier
                    .width(groupPaneWidth)
                    .fillMaxHeight()
                    .background(TiviSidebarSurface.copy(alpha = 0.95f))
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.DirectionRight -> {
                                if (filteredChannels.isNotEmpty()) {
                                    focusChannelListTrigger++
                                    true
                                } else {
                                    true
                                }
                            }
                            Key.DirectionLeft -> true // Keep focus anchored cleanly inside Groups rail
                            else -> false
                        }
                    }
                    .testTag("mini_guide_groups_rail")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Groups",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.2.sp
                        ),
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = "${providerGroups.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TiviMutedText
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = TiviDivider)

                LazyColumn(
                    state = groupListState,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(
                        items = groupEntries,
                        key = { _, entry -> entry.stableKey }
                    ) { _, entry ->
                        when (entry) {
                            MiniGuideGroupEntry.Divider -> {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = TiviDivider,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            is MiniGuideGroupEntry.Group -> {
                                val isSelected = selectedGroup == entry.id
                                MiniGuideGroupRow(
                                    label = entry.label,
                                    selected = isSelected,
                                    leadingIcon = entry.icon,
                                    leadingIconTint = entry.iconTint,
                                    trailingCount = entry.count,
                                    focusRequester = if (isSelected) selectedGroupFocusRequester else null,
                                    onFocused = {
                                        if (selectedGroup != entry.id) {
                                            selectedGroup = entry.id
                                        }
                                    },
                                    onClick = {
                                        selectedGroup = entry.id
                                        if (filteredChannels.isNotEmpty()) {
                                            focusChannelListTrigger++
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            VerticalDivider(thickness = 1.dp, color = TiviDivider)

            // RIGHT PANE: Flat Matte Channel List for Selected Group
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(TiviGuideCanvas.copy(alpha = 0.95f))
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.DirectionLeft -> {
                                focusGroupRailTrigger++
                                true
                            }
                            Key.DirectionRight -> {
                                onClose()
                                true
                            }
                            else -> false
                        }
                    }
                    .testTag("mini_guide_channels_list")
            ) {
                // Slim borderless header showing selected group + channel count
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .padding(start = 14.dp, end = if (isTv) 14.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = selectedGroupLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${filteredChannels.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TiviMutedText,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    if (!isTv) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(role = Role.Button, onClick = onClose),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close TV Guide",
                                tint = TiviMutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = TiviDivider)

                if (filteredChannels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (selectedGroup) {
                                "FAVORITES" -> "No favorite channels yet. Star a channel to pin it here."
                                "RECENT" -> "Watch any live channel and it will appear here."
                                else -> "No channels in this group."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TiviMutedText
                        )
                    }
                } else {
                    LazyColumn(
                        state = channelListState,
                        contentPadding = PaddingValues(vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(
                            items = filteredChannels,
                            key = { _, ch -> "mg_ch_${selectedGroup}_${ch.channelKey}" }
                        ) { index, ch ->
                            val isCurrent = ch.channelKey == currentChannelKey
                            val isFav = favoriteKeys.contains(ch.channelKey)
                            val prog = remember(ch, nowMs) { ch.currentProgram(nowMs) }
                            val progress = remember(ch, nowMs) { ch.liveProgressFraction(nowMs) }
                            val nowTitle = prog?.title?.ifBlank { null }
                                ?: ch.nowPlayingTitle.ifBlank { null }
                                ?: ch.groupTitle

                            MiniGuideChannelRow(
                                channel = ch,
                                nowTitle = nowTitle,
                                progress = progress,
                                isCurrent = isCurrent,
                                isFavorite = isFav,
                                focusRequester = if (index == activeChannelIndex) channelFocusRequester else null,
                                onClick = { onSelectChannel(ch) }
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = TiviDivider.copy(alpha = 0.55f)
                            )
                        }
                    }
                }

                if (isTv) {
                    HorizontalDivider(thickness = 1.dp, color = TiviDivider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TiviSidebarSurface.copy(alpha = 0.9f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "← Groups   •   OK Watch   •   → Close",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = TiviMutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            VerticalDivider(thickness = 1.dp, color = TiviDivider)
        }
    }
}

@Composable
private fun MiniGuideGroupRow(
    label: String,
    selected: Boolean,
    leadingIcon: ImageVector?,
    leadingIconTint: Color,
    trailingCount: Int?,
    focusRequester: FocusRequester?,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    focused -> TiviWhiteFocus
                    selected -> TiviCellActiveSurface.copy(alpha = 0.78f)
                    else -> Color.Transparent
                }
            )
            .onFocusChanged { state ->
                val nowFocused = state.isFocused || state.hasFocus
                focused = nowFocused
                if (nowFocused) onFocused()
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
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
                fontSize = 13.5.sp,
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
private fun MiniGuideChannelRow(
    channel: IptvChannel,
    nowTitle: String,
    progress: Float?,
    isCurrent: Boolean,
    isFavorite: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .background(
                when {
                    focused -> TiviCellFocusedSurface
                    isCurrent -> TiviCellActiveSurface.copy(alpha = 0.65f)
                    else -> Color.Transparent
                }
            )
            .then(
                if (focused) {
                    Modifier.border(1.5.dp, TiviWhiteFocus, RoundedCornerShape(4.dp))
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag("mini_guide_ch_${channel.channelKey}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (channel.channelNumber > 0) {
            Text(
                text = channel.channelNumber.toString(),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (isCurrent) TiviAccentBlue else TiviMutedText,
                maxLines = 1,
                modifier = Modifier.width(26.dp)
            )
        }

        IptvChannelLogoTile(
            logoUrl = channel.logoUrl,
            channelName = channel.name,
            size = 32.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = if (isCurrent || focused) FontWeight.Medium else FontWeight.Normal
                    ),
                    color = when {
                        isCurrent -> TiviAccentBlue
                        focused -> Color.White
                        else -> Color(0xFFDDE3EE)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isCurrent) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Now playing",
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
                    text = nowTitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = if (focused) Color.White.copy(alpha = 0.85f) else TiviMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                                .background(TiviAccentBlue.copy(alpha = 0.9f))
                        )
                    }
                }
            }
        }

        if (isFavorite) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = "Favorite",
                tint = BroadcastAmber.copy(alpha = 0.9f),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
fun LiveTvZapBanner(
    channel: IptvChannel,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val currentProg = remember(channel, nowMs) { channel.currentProgram(nowMs) }
    val nextProg = remember(channel, nowMs) { channel.nextProgram(nowMs) }
    val progress = remember(channel, nowMs) { channel.liveProgressFraction(nowMs) }
    val nowTitle = currentProg?.title?.ifBlank { channel.nowPlayingTitle }
        ?: channel.nowPlayingTitle.ifBlank { "Live Broadcast" }
    val startMs = currentProg?.startTimeMs?.takeIf { it > 0L } ?: channel.nowStartMs
    val endMs = currentProg?.endTimeMs?.takeIf { it > 0L } ?: channel.nowEndMs
    val timeLabel = if (startMs > 0L && endMs > startMs) {
        "${formatEpgClock(startMs)} – ${formatEpgClock(endMs)}"
    } else {
        "LIVE"
    }
    val nextLabel = nextProg?.title?.ifBlank { channel.nextPlayingTitle } ?: channel.nextPlayingTitle

    Surface(
        color = HomeObsidianCanvas.copy(alpha = 0.78f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .testTag("player_live_zap_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IptvChannelLogoTile(
                logoUrl = channel.logoUrl,
                channelName = channel.name,
                size = 50.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (channel.channelNumber > 0) {
                        OutlinedTechBadge(
                            text = "CH ${channel.channelNumber}",
                            borderColor = ProfilePickerFocusRing.copy(alpha = 0.85f),
                            textColor = Color.White
                        )
                    }
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                Text(
                    text = nowTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (nextLabel.isNotBlank()) "Next: $nextLabel" else channel.groupTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isTv) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Up/Down: Zap  •  Left: Guide",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.62f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveTvBottomEpgBar(
    channel: IptvChannel?,
    fallbackTitle: String,
    fallbackSubtitle: String,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val currentProg = remember(channel, nowMs) { channel?.currentProgram(nowMs) }
    val nextProg = remember(channel, nowMs) { channel?.nextProgram(nowMs) }
    val progress = remember(channel, nowMs) { channel?.liveProgressFraction(nowMs) }
    val nowTitle = currentProg?.title?.ifBlank { channel?.nowPlayingTitle.orEmpty() }
        ?.ifBlank { fallbackSubtitle.ifBlank { fallbackTitle } }
        ?: fallbackSubtitle.ifBlank { "Live Broadcast" }
    val startMs = currentProg?.startTimeMs?.takeIf { it > 0L } ?: (channel?.nowStartMs ?: 0L)
    val endMs = currentProg?.endTimeMs?.takeIf { it > 0L } ?: (channel?.nowEndMs ?: 0L)
    val nextLabel = nextProg?.title?.ifBlank { channel?.nextPlayingTitle.orEmpty() }
        ?: channel?.nextPlayingTitle.orEmpty()

    Surface(
        color = TiviGuideCanvas.copy(alpha = 0.88f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, TiviDivider),
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_live_epg_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (channel != null && channel.channelNumber > 0) {
                        Text(
                            text = "${channel.channelNumber}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TiviAccentBlue
                        )
                    }
                    Text(
                        text = nowTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (startMs > 0L && endMs > startMs) {
                    Text(
                        text = "${formatEpgClock(startMs)} – ${formatEpgClock(endMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TiviMutedText
                    )
                } else {
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TiviAccentBlue
                    )
                }
            }

            if (progress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                            .background(TiviAccentBlue)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (nextLabel.isNotBlank()) "Next: $nextLabel" else (channel?.groupTitle ?: "Live TV"),
                    style = MaterialTheme.typography.labelSmall,
                    color = TiviMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isTv) {
                    Text(
                        text = "Ch +/-: Zap  •  Left: Guide  •  0–9: Channel #",
                        style = MaterialTheme.typography.labelSmall,
                        color = TiviMutedText.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelNumberInputOsd(
    digits: String,
    matchedChannelName: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HomeObsidianCanvas.copy(alpha = 0.80f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, ProfilePickerFocusRing.copy(alpha = 0.7f)),
        modifier = modifier.testTag("player_channel_number_osd")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = "CH $digits",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = ProfilePickerFocusRing
            )
            if (!matchedChannelName.isNullOrBlank()) {
                Text(
                    text = matchedChannelName,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
