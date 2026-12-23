package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ADDON_PLACEMENT_BOTH
import com.example.data.model.ADDON_PLACEMENT_DISCOVER
import com.example.data.model.ADDON_PLACEMENT_HOME
import com.example.data.model.StremioAddon
import com.example.data.model.UserProfile
import com.example.data.remote.BlackoutOriginalsCatalogRegistry
import com.example.data.remote.BlackoutOriginalsCategory
import com.example.data.remote.BlackoutOriginalsTypeFilter
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ProfilePickerFocusRing
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceVariant

/**
 * Featured built-in card for Blackout Originals inside Add-ons & Sources.
 * Connects privately behind the scenes without exposing any external URL or configurator page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlackoutOriginalsCard(
    existingAddon: StremioAddon?,
    allProfiles: List<UserProfile>,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPlacement: (String) -> Unit,
    onToggleProfileAccess: (String) -> Unit,
    onResetAllProfiles: () -> Unit,
    onOpenNetworkPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val isEnabled = existingAddon?.enabled == true
    val currentPlacement = existingAddon?.normalizedCatalogPlacement ?: ADDON_PLACEMENT_DISCOVER
    val assignedProfiles = existingAddon?.assignedProfileIds ?: emptyList()
    val selectionSummary = if (existingAddon != null) {
        BlackoutOriginalsCatalogRegistry.formatSelectionSummary(existingAddon.enabledCatalogIds)
    } else {
        "Choose streaming networks like Netflix, HBO Max, Apple TV+, Disney+, Hulu & more"
    }
    var cardHasFocus by remember { mutableStateOf(false) }

    if (isTv) {
        Card(
            shape = RoundedCornerShape(13.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (cardHasFocus) Color(0xFF131D2E) else Color(0xFF0E1624)
            ),
            border = BorderStroke(
                width = if (cardHasFocus) 1.75.dp else 1.dp,
                color = when {
                    cardHasFocus -> ProfilePickerFocusRing.copy(alpha = 0.85f)
                    isEnabled -> CinemaCyan.copy(alpha = 0.42f)
                    else -> Color.White.copy(alpha = 0.12f)
                }
            ),
            modifier = modifier
                .fillMaxWidth()
                .onFocusChanged { cardHasFocus = it.hasFocus }
                .testTag("blackout_originals_card")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                color = CinemaCyan.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = CinemaCyan,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = "BUILT-IN",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CinemaCyan
                                    )
                                }
                            }
                        }
                        Text(
                            text = selectionSummary,
                            fontSize = 11.5.sp,
                            color = if (isEnabled) CinemaCyan.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    TvActionPill(
                        text = if (isEnabled) "Networks" else "Pick & Enable",
                        icon = Icons.Default.Tune,
                        primary = !isEnabled,
                        compact = true,
                        onClick = onOpenNetworkPicker,
                        modifier = Modifier.testTag("blackout_originals_configure_button")
                    )

                    TvCompactTogglePill(
                        checked = isEnabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("blackout_originals_toggle")
                    )
                }

                if (isEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Tab:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.56f),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        TvFilterChip(
                            label = "Home",
                            selected = currentPlacement == ADDON_PLACEMENT_HOME,
                            leadingIcon = Icons.Default.Home,
                            compact = true,
                            onClick = { onSelectPlacement(ADDON_PLACEMENT_HOME) },
                            modifier = Modifier.testTag("blackout_originals_placement_home")
                        )
                        TvFilterChip(
                            label = "Discover",
                            selected = currentPlacement == ADDON_PLACEMENT_DISCOVER,
                            leadingIcon = Icons.Default.Explore,
                            compact = true,
                            onClick = { onSelectPlacement(ADDON_PLACEMENT_DISCOVER) },
                            modifier = Modifier.testTag("blackout_originals_placement_discover")
                        )
                        TvFilterChip(
                            label = "Both",
                            selected = currentPlacement == ADDON_PLACEMENT_BOTH,
                            leadingIcon = Icons.Default.GridView,
                            compact = true,
                            onClick = { onSelectPlacement(ADDON_PLACEMENT_BOTH) },
                            modifier = Modifier.testTag("blackout_originals_placement_both")
                        )

                        if (allProfiles.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Profiles:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.56f),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            TvFilterChip(
                                label = "All",
                                selected = assignedProfiles.isEmpty(),
                                compact = true,
                                onClick = onResetAllProfiles
                            )
                            allProfiles.forEach { prof ->
                                TvFilterChip(
                                    label = prof.name,
                                    selected = assignedProfiles.contains(prof.id),
                                    compact = true,
                                    onClick = { onToggleProfileAccess(prof.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceVariant),
        border = BorderStroke(
            width = if (isEnabled) 1.5.dp else 1.dp,
            color = if (isEnabled) CinemaCyan.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("blackout_originals_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = CinemaCyan.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = CinemaCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "BUILT-IN • ORIGINALS",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = CinemaCyan
                                )
                            }
                        }
                        if (isEnabled) {
                            Surface(
                                color = EmeraldSuccess.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "ACTIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldSuccess,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = BlackoutOriginalsCatalogRegistry.DISPLAY_NAME,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = selectionSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isEnabled) CinemaCyan.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("blackout_originals_toggle")
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEnabled) {
                    OutlinedButton(
                        onClick = onOpenNetworkPicker,
                        modifier = Modifier.testTag("blackout_originals_configure_button")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Choose Networks & Lists")
                    }
                } else {
                    Button(
                        onClick = onOpenNetworkPicker,
                        modifier = Modifier.testTag("blackout_originals_configure_button")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Networks & Enable")
                    }
                }
            }

            if (isEnabled) {
                Text(
                    text = "Show catalogs in:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = currentPlacement == ADDON_PLACEMENT_HOME,
                        onClick = { onSelectPlacement(ADDON_PLACEMENT_HOME) },
                        leadingIcon = {
                            Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Home") },
                        modifier = Modifier.testTag("blackout_originals_placement_home")
                    )
                    FilterChip(
                        selected = currentPlacement == ADDON_PLACEMENT_DISCOVER,
                        onClick = { onSelectPlacement(ADDON_PLACEMENT_DISCOVER) },
                        leadingIcon = {
                            Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Discover") },
                        modifier = Modifier.testTag("blackout_originals_placement_discover")
                    )
                    FilterChip(
                        selected = currentPlacement == ADDON_PLACEMENT_BOTH,
                        onClick = { onSelectPlacement(ADDON_PLACEMENT_BOTH) },
                        leadingIcon = {
                            Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Both") },
                        modifier = Modifier.testTag("blackout_originals_placement_both")
                    )
                }

                if (allProfiles.isNotEmpty()) {
                    Text(
                        text = "Visible to profiles:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = assignedProfiles.isEmpty(),
                            onClick = onResetAllProfiles,
                            label = { Text("All Profiles") }
                        )
                        allProfiles.forEach { prof ->
                            FilterChip(
                                selected = assignedProfiles.contains(prof.id),
                                onClick = { onToggleProfileAccess(prof.id) },
                                label = { Text(prof.name) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * TV- and touch-friendly picker dialog for selecting which Blackout Originals
 * curated lists, streaming networks, media types, and tab placement to display.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlackoutOriginalsPickerDialog(
    existingAddon: StremioAddon?,
    onDismiss: () -> Unit,
    onSave: (enabledCatalogIds: List<String>, catalogPlacement: String) -> Unit
) {
    val isTv = LocalIsTv.current
    val initialGroups = remember(existingAddon) {
        if (existingAddon == null) {
            BlackoutOriginalsCatalogRegistry.ALL_GROUP_IDS
        } else {
            BlackoutOriginalsCatalogRegistry.extractSelectedGroupIds(existingAddon.enabledCatalogIds)
        }
    }
    val initialTypeFilter = remember(existingAddon) {
        if (existingAddon == null) {
            BlackoutOriginalsTypeFilter.BOTH
        } else {
            BlackoutOriginalsCatalogRegistry.extractTypeFilter(existingAddon.enabledCatalogIds)
        }
    }
    val initialPlacement = remember(existingAddon) {
        existingAddon?.normalizedCatalogPlacement ?: ADDON_PLACEMENT_DISCOVER
    }

    var selectedGroupIds by remember { mutableStateOf(initialGroups) }
    var typeFilter by remember { mutableStateOf(initialTypeFilter) }
    var selectedPlacement by remember { mutableStateOf(initialPlacement) }

    val curatedGroups = remember {
        BlackoutOriginalsCatalogRegistry.ALL_GROUPS.filter { it.category == BlackoutOriginalsCategory.CURATED }
    }
    val networkGroups = remember {
        BlackoutOriginalsCatalogRegistry.ALL_GROUPS.filter { it.category == BlackoutOriginalsCategory.NETWORK }
    }

    val matchingCatalogIds = remember(selectedGroupIds, typeFilter) {
        BlackoutOriginalsCatalogRegistry.ALL_GROUPS
            .filter { selectedGroupIds.contains(it.id) }
            .flatMap { it.catalogIds(typeFilter) }
            .distinct()
    }
    val resolvedIds = remember(selectedGroupIds, typeFilter) {
        BlackoutOriginalsCatalogRegistry.resolveEnabledCatalogIds(selectedGroupIds, typeFilter)
    }
    val activeCatalogCount = matchingCatalogIds.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        BackHandler(onBack = onDismiss)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.76f))
                .padding(horizontal = if (isTv) 28.dp else 24.dp, vertical = if (isTv) 16.dp else 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = SlateSurface,
                shape = RoundedCornerShape(if (isTv) 18.dp else 22.dp),
                border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.6f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .heightIn(max = if (isTv) 510.dp else 600.dp)
                    .testTag("blackout_originals_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(if (isTv) 16.dp else 22.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Blackout Originals",
                                style = if (isTv) {
                                    MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                },
                                color = Color.White
                            )
                            Text(
                                text = "Choose which streaming networks and curated lists appear in your app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        if (isTv) {
                            TvActionPill(
                                text = "Close",
                                icon = Icons.Default.Close,
                                compact = true,
                                onClick = onDismiss,
                                modifier = Modifier.testTag("bo_dialog_close_button")
                            )
                        } else {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("bo_dialog_close_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Close")
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 14.dp)
                    ) {
                        // Quick Presets
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Quick Presets",
                                style = MaterialTheme.typography.labelLarge,
                                color = CinemaCyan
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isTv) {
                                    TvActionPill(
                                        text = "Select All (${BlackoutOriginalsCatalogRegistry.ALL_GROUPS.size})",
                                        compact = true,
                                        onClick = {
                                            selectedGroupIds = BlackoutOriginalsCatalogRegistry.ALL_GROUP_IDS
                                            typeFilter = BlackoutOriginalsTypeFilter.BOTH
                                        },
                                        modifier = Modifier.testTag("bo_preset_all")
                                    )
                                    TvActionPill(
                                        text = "Top Streaming",
                                        compact = true,
                                        onClick = {
                                            selectedGroupIds = BlackoutOriginalsCatalogRegistry.POPULAR_GROUP_IDS
                                        },
                                        modifier = Modifier.testTag("bo_preset_popular")
                                    )
                                    TvActionPill(
                                        text = "Kids Only",
                                        compact = true,
                                        onClick = {
                                            selectedGroupIds = BlackoutOriginalsCatalogRegistry.KIDS_GROUP_IDS
                                        },
                                        modifier = Modifier.testTag("bo_preset_kids")
                                    )
                                    TvActionPill(
                                        text = "Clear",
                                        compact = true,
                                        onClick = { selectedGroupIds = emptySet() },
                                        modifier = Modifier.testTag("bo_preset_clear")
                                    )
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            selectedGroupIds = BlackoutOriginalsCatalogRegistry.ALL_GROUP_IDS
                                            typeFilter = BlackoutOriginalsTypeFilter.BOTH
                                        },
                                        modifier = Modifier.testTag("bo_preset_all")
                                    ) {
                                        Text("Select All (${BlackoutOriginalsCatalogRegistry.ALL_GROUPS.size})")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            selectedGroupIds = BlackoutOriginalsCatalogRegistry.POPULAR_GROUP_IDS
                                        },
                                        modifier = Modifier.testTag("bo_preset_popular")
                                    ) {
                                        Text("Top Streaming")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            selectedGroupIds = BlackoutOriginalsCatalogRegistry.KIDS_GROUP_IDS
                                        },
                                        modifier = Modifier.testTag("bo_preset_kids")
                                    ) {
                                        Text("Kids Only")
                                    }
                                    TextButton(
                                        onClick = { selectedGroupIds = emptySet() },
                                        modifier = Modifier.testTag("bo_preset_clear")
                                    ) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }

                        // Content Type Filter
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Include",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BlackoutOriginalsTypeFilter.entries.forEach { option ->
                                    if (isTv) {
                                        TvFilterChip(
                                            label = option.label,
                                            selected = typeFilter == option,
                                            compact = true,
                                            onClick = { typeFilter = option },
                                            modifier = Modifier.testTag("bo_type_${option.name.lowercase()}")
                                        )
                                    } else {
                                        FilterChip(
                                            selected = typeFilter == option,
                                            onClick = { typeFilter = option },
                                            label = { Text(option.label) },
                                            modifier = Modifier.testTag("bo_type_${option.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }

                        // Curated Collections
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Curated Collections",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                curatedGroups.forEach { group ->
                                    val isSelected = selectedGroupIds.contains(group.id)
                                    val onToggle = {
                                        selectedGroupIds = if (isSelected) {
                                            selectedGroupIds - group.id
                                        } else {
                                            selectedGroupIds + group.id
                                        }
                                    }
                                    if (isTv) {
                                        TvFilterChip(
                                            label = group.label,
                                            selected = isSelected,
                                            leadingIcon = if (isSelected) Icons.Default.Check else null,
                                            compact = true,
                                            onClick = onToggle,
                                            modifier = Modifier.testTag("bo_group_${group.id}")
                                        )
                                    } else {
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = onToggle,
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            label = { Text(group.label) },
                                            modifier = Modifier.testTag("bo_group_${group.id}")
                                        )
                                    }
                                }
                            }
                        }

                        // Streaming Networks
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Streaming Networks",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                networkGroups.forEach { group ->
                                    val isSelected = selectedGroupIds.contains(group.id)
                                    val chipText = if (group.isSeriesOnly) "${group.label} (Series)" else group.label
                                    val onToggle = {
                                        selectedGroupIds = if (isSelected) {
                                            selectedGroupIds - group.id
                                        } else {
                                            selectedGroupIds + group.id
                                        }
                                    }
                                    if (isTv) {
                                        TvFilterChip(
                                            label = chipText,
                                            selected = isSelected,
                                            leadingIcon = if (isSelected) Icons.Default.Check else null,
                                            compact = true,
                                            onClick = onToggle,
                                            modifier = Modifier.testTag("bo_group_${group.id}")
                                        )
                                    } else {
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = onToggle,
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            label = { Text(chipText) },
                                            modifier = Modifier.testTag("bo_group_${group.id}")
                                        )
                                    }
                                }
                            }
                        }

                        // Placement Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Show catalogs in:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isTv) {
                                    TvFilterChip(
                                        label = "Home",
                                        selected = selectedPlacement == ADDON_PLACEMENT_HOME,
                                        leadingIcon = Icons.Default.Home,
                                        compact = true,
                                        onClick = { selectedPlacement = ADDON_PLACEMENT_HOME },
                                        modifier = Modifier.testTag("bo_dialog_placement_home")
                                    )
                                    TvFilterChip(
                                        label = "Discover",
                                        selected = selectedPlacement == ADDON_PLACEMENT_DISCOVER,
                                        leadingIcon = Icons.Default.Explore,
                                        compact = true,
                                        onClick = { selectedPlacement = ADDON_PLACEMENT_DISCOVER },
                                        modifier = Modifier.testTag("bo_dialog_placement_discover")
                                    )
                                    TvFilterChip(
                                        label = "Both",
                                        selected = selectedPlacement == ADDON_PLACEMENT_BOTH,
                                        leadingIcon = Icons.Default.GridView,
                                        compact = true,
                                        onClick = { selectedPlacement = ADDON_PLACEMENT_BOTH },
                                        modifier = Modifier.testTag("bo_dialog_placement_both")
                                    )
                                } else {
                                    FilterChip(
                                        selected = selectedPlacement == ADDON_PLACEMENT_HOME,
                                        onClick = { selectedPlacement = ADDON_PLACEMENT_HOME },
                                        leadingIcon = { Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Home") },
                                        modifier = Modifier.testTag("bo_dialog_placement_home")
                                    )
                                    FilterChip(
                                        selected = selectedPlacement == ADDON_PLACEMENT_DISCOVER,
                                        onClick = { selectedPlacement = ADDON_PLACEMENT_DISCOVER },
                                        leadingIcon = { Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Discover") },
                                        modifier = Modifier.testTag("bo_dialog_placement_discover")
                                    )
                                    FilterChip(
                                        selected = selectedPlacement == ADDON_PLACEMENT_BOTH,
                                        onClick = { selectedPlacement = ADDON_PLACEMENT_BOTH },
                                        leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Both") },
                                        modifier = Modifier.testTag("bo_dialog_placement_both")
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (activeCatalogCount > 0) {
                                "$activeCatalogCount catalogs across ${selectedGroupIds.size} selections"
                            } else {
                                "Select at least 1 network or list"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activeCatalogCount > 0) CinemaCyan else MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isTv) {
                                TvActionPill(
                                    text = "Cancel",
                                    compact = true,
                                    onClick = onDismiss
                                )
                                TvActionPill(
                                    text = "Save & Enable",
                                    primary = true,
                                    compact = true,
                                    enabled = activeCatalogCount > 0,
                                    onClick = { onSave(resolvedIds, selectedPlacement) },
                                    modifier = Modifier.testTag("bo_save_button")
                                )
                            } else {
                                TextButton(onClick = onDismiss) {
                                    Text("Cancel")
                                }
                                Button(
                                    enabled = activeCatalogCount > 0,
                                    onClick = { onSave(resolvedIds, selectedPlacement) },
                                    modifier = Modifier.testTag("bo_save_button")
                                ) {
                                    Text("Save & Enable")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
