package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ADDON_PLACEMENT_BOTH
import com.example.data.model.ADDON_PLACEMENT_DISCOVER
import com.example.data.model.ADDON_PLACEMENT_HOME
import com.example.data.model.IptvSource
import com.example.data.model.StremioAddon
import com.example.data.model.UserProfile
import com.example.data.remote.BlackoutAuthPhase
import com.example.data.remote.BlackoutBackendManager
import com.example.data.remote.BlackoutOriginalsCatalogRegistry
import com.example.data.remote.BlackoutOriginalsTypeFilter
import com.example.data.remote.BlackoutServiceInfo
import com.example.data.remote.BlackoutSourceStatus
import com.example.data.remote.CustomAddonDirectoryStore
import com.example.data.remote.PhoneConfigureTarget
import com.example.data.remote.WebPortalUrlValidator
import com.example.ui.components.AddonLibraryDialog
import com.example.ui.components.BlackoutOriginalsCard
import com.example.ui.components.BlackoutOriginalsPickerDialog
import com.example.ui.components.LocalIsTv
import com.example.ui.components.PhoneHandoffDialog
import com.example.ui.components.ProfileAvatarCircle
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvCompactTogglePill
import com.example.ui.components.TvFilterChip
import com.example.ui.components.TvFocusCircleButton
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.theme.ProfilePickerFocusRing
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddonsAndSourcesScreen(
    activeProfile: UserProfile,
    allProfiles: List<UserProfile>,
    addonsState: UiState<List<StremioAddon>>,
    iptvSourcesState: UiState<List<IptvSource>>,
    isBusy: Boolean,
    onInstallAddon: (url: String, assignedProfileIds: List<String>, catalogPlacement: String) -> Unit,
    onUpdateAddonVisibility: (StremioAddon, Boolean, List<String>, String) -> Unit,
    onDeleteAddon: (String) -> Unit,
    onSaveIptvSource: (
        existingId: String?,
        name: String,
        sourceType: String,
        serverUrl: String,
        username: String,
        password: String,
        m3uUrl: String,
        epgUrl: String,
        serviceId: String
    ) -> Unit,
    onToggleIptvSource: (String, Boolean) -> Unit,
    onDeleteIptvSource: (String) -> Unit,
    onOpenWebPortal: (title: String, url: String) -> Unit,
    onRefreshAll: () -> Unit,
    onSwitchProfile: () -> Unit,
    onSignOut: () -> Unit,
    blackoutStatuses: Map<String, BlackoutSourceStatus> = emptyMap(),
    onDiscoverBlackoutServices: suspend (backendUrl: String) -> Result<List<BlackoutServiceInfo>> = {
        Result.failure(IllegalStateException("Blackout service discovery is not configured."))
    },
    onVerifyBlackoutLogin: suspend (
        backendUrl: String,
        serviceId: String,
        username: String,
        password: String
    ) -> Result<BlackoutServiceInfo> = { _, _, _, _ ->
        Result.failure(IllegalStateException("Blackout login verification is not configured."))
    },
    onReconnectBlackoutSource: (IptvSource) -> Unit = {},
    onSignOutBlackoutSession: (String) -> Unit = {},
    onConfigureBlackoutOriginals: (
        existingAddon: StremioAddon?,
        enabled: Boolean,
        assignedProfileIds: List<String>,
        catalogPlacement: String,
        enabledCatalogIds: List<String>
    ) -> Unit = { _, _, _, _, _ -> },
    isLocalMode: Boolean = false,
    focusEntryNonce: Long = 0L,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    val entryFocusRequester = remember { FocusRequester() }
    LaunchedEffect(focusEntryNonce) {
        if (focusEntryNonce > 0L) {
            withFrameNanos { }
            runCatching { entryFocusRequester.requestFocus() }
        }
    }
    val directoryStore = remember(context) { CustomAddonDirectoryStore(context) }
    var customDirectories by remember { mutableStateOf(directoryStore.loadDirectories()) }

    var showAddonDialog by remember { mutableStateOf(false) }
    var showAddonLibraryDialog by remember { mutableStateOf(false) }
    var showBlackoutOriginalsDialog by remember { mutableStateOf(false) }
    var showPhoneHandoffDialog by remember { mutableStateOf(false) }
    var phoneConfigureTarget by remember { mutableStateOf<PhoneConfigureTarget?>(null) }
    var showIptvDialog by remember { mutableStateOf(false) }
    var editingIptvSource by remember { mutableStateOf<IptvSource?>(null) }

    val addons = (addonsState as? UiState.Success)?.data.orEmpty()
    val iptvSources = (iptvSourcesState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (isTv) Modifier.background(HomeObsidianCanvas) else Modifier)
    ) {
        if (isBusy) {
            LinearProgressIndicator(
                color = CinemaCyan,
                modifier = Modifier.fillMaxWidth()
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("sources_screen"),
            contentPadding = if (isTv) {
                PaddingValues(horizontal = 24.dp, vertical = 14.dp)
            } else {
                PaddingValues(20.dp)
            },
            verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 18.dp)
        ) {
            if (isTv) {
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Add-ons & IPTV",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                            Surface(
                                color = Color(0xFF101929),
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ProfileAvatarCircle(profile = activeProfile, size = 20.dp)
                                    Text(
                                        text = activeProfile.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (isLocalMode) "• Local" else "• Synced",
                                        fontSize = 11.sp,
                                        color = if (isLocalMode) BroadcastAmber else CinemaCyan,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TvActionPill(
                                text = stringResource(R.string.switch_profile),
                                icon = Icons.Default.People,
                                compact = true,
                                onClick = onSwitchProfile,
                                modifier = Modifier
                                    .focusRequester(entryFocusRequester)
                                    .testTag("settings_switch_profile_button")
                            )
                            TvFocusCircleButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = "Refresh add-ons and IPTV",
                                size = 34.dp,
                                iconSize = 17.dp,
                                onClick = onRefreshAll
                            )
                            TvFocusCircleButton(
                                icon = if (isLocalMode) Icons.AutoMirrored.Filled.Login else Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(if (isLocalMode) R.string.sign_in_for_sync else R.string.sign_out),
                                size = 34.dp,
                                iconSize = 17.dp,
                                defaultIconTint = if (isLocalMode) CinemaCyan else Color.White.copy(alpha = 0.85f),
                                onClick = onSignOut,
                                modifier = Modifier.testTag("settings_sign_out_button")
                            )
                        }
                    }
                }
            } else {
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Add-ons & IPTV",
                                style = MaterialTheme.typography.headlineLarge
                            )
                            Text(
                                text = "Connect Stremio add-ons, IPTV logins, and manage profiles",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onRefreshAll) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh add-ons and IPTV")
                        }
                    }
                }

                item(key = "account_card") {
                    Surface(
                        color = SlateSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ProfileAvatarCircle(profile = activeProfile, size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeProfile.name,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isLocalMode) {
                                        "Local device only • Sign in to sync across TVs"
                                    } else {
                                        "Active household profile"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onSwitchProfile,
                                modifier = Modifier
                                    .focusRequester(entryFocusRequester)
                                    .testTag("settings_switch_profile_button")
                            ) {
                                Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.switch_profile))
                            }
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier.testTag("settings_sign_out_button")
                            ) {
                                Icon(
                                    imageVector = if (isLocalMode) Icons.AutoMirrored.Filled.Login else Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = stringResource(if (isLocalMode) R.string.sign_in_for_sync else R.string.sign_out),
                                    tint = if (isLocalMode) CinemaCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item(key = "stremio_section_header") {
                if (isTv) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = CinemaCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Stremio Add-ons",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvActionPill(
                                text = "Add-on Library",
                                icon = Icons.Default.Storefront,
                                primary = true,
                                compact = true,
                                onClick = { showAddonLibraryDialog = true },
                                modifier = Modifier.testTag("open_addon_library_button")
                            )
                            TvActionPill(
                                text = "Phone QR",
                                icon = Icons.Default.QrCode2,
                                compact = true,
                                onClick = {
                                    phoneConfigureTarget = null
                                    showPhoneHandoffDialog = true
                                },
                                modifier = Modifier.testTag("open_phone_handoff_button")
                            )
                            TvActionPill(
                                text = "Install URL",
                                icon = Icons.Default.Add,
                                compact = true,
                                onClick = { showAddonDialog = true },
                                modifier = Modifier.testTag("install_addon_button")
                            )
                        }
                    }
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Extension, contentDescription = null, tint = CinemaCyan)
                            Text("Stremio Add-ons", style = MaterialTheme.typography.titleLarge)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showAddonLibraryDialog = true },
                                modifier = Modifier.testTag("open_addon_library_button")
                            ) {
                                Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add-on Library")
                            }
                            OutlinedButton(
                                onClick = {
                                    phoneConfigureTarget = null
                                    showPhoneHandoffDialog = true
                                },
                                modifier = Modifier.testTag("open_phone_handoff_button")
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Phone QR")
                            }
                            OutlinedButton(
                                onClick = { showAddonDialog = true },
                                modifier = Modifier.testTag("install_addon_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Install URL")
                            }
                        }
                    }
                }
            }

            val blackoutOriginalsAddon = addons.firstOrNull { it.isBuiltInBlackoutOriginals }
            val otherAddons = addons.filterNot { it.isBuiltInBlackoutOriginals }

            item(key = "blackout_originals_builtin_card") {
                BlackoutOriginalsCard(
                    existingAddon = blackoutOriginalsAddon,
                    allProfiles = allProfiles,
                    onToggleEnabled = { nextEnabled ->
                        val defaultIds = blackoutOriginalsAddon?.enabledCatalogIds ?: emptyList()
                        val placement = blackoutOriginalsAddon?.normalizedCatalogPlacement
                            ?: ADDON_PLACEMENT_DISCOVER
                        val profiles = blackoutOriginalsAddon?.assignedProfileIds ?: emptyList()
                        onConfigureBlackoutOriginals(
                            blackoutOriginalsAddon,
                            nextEnabled,
                            profiles,
                            placement,
                            defaultIds
                        )
                    },
                    onSelectPlacement = { placement ->
                        val ids = blackoutOriginalsAddon?.enabledCatalogIds ?: emptyList()
                        val profiles = blackoutOriginalsAddon?.assignedProfileIds ?: emptyList()
                        onConfigureBlackoutOriginals(
                            blackoutOriginalsAddon,
                            true,
                            profiles,
                            placement,
                            ids
                        )
                    },
                    onToggleProfileAccess = { profileId ->
                        val current = blackoutOriginalsAddon?.assignedProfileIds ?: emptyList()
                        val updated = if (current.contains(profileId)) current - profileId else current + profileId
                        onConfigureBlackoutOriginals(
                            blackoutOriginalsAddon,
                            blackoutOriginalsAddon?.enabled ?: true,
                            updated,
                            blackoutOriginalsAddon?.normalizedCatalogPlacement ?: ADDON_PLACEMENT_DISCOVER,
                            blackoutOriginalsAddon?.enabledCatalogIds ?: emptyList()
                        )
                    },
                    onResetAllProfiles = {
                        onConfigureBlackoutOriginals(
                            blackoutOriginalsAddon,
                            blackoutOriginalsAddon?.enabled ?: true,
                            emptyList(),
                            blackoutOriginalsAddon?.normalizedCatalogPlacement ?: ADDON_PLACEMENT_DISCOVER,
                            blackoutOriginalsAddon?.enabledCatalogIds ?: emptyList()
                        )
                    },
                    onOpenNetworkPicker = { showBlackoutOriginalsDialog = true }
                )
            }

            items(otherAddons, key = { "addon_${it.id}" }) { addon ->
                AddonCard(
                    addon = addon,
                    allProfiles = allProfiles,
                    onToggleEnabled = { enabled ->
                        onUpdateAddonVisibility(
                            addon,
                            enabled,
                            addon.assignedProfileIds,
                            addon.normalizedCatalogPlacement
                        )
                    },
                    onSelectCatalogPlacement = { placement ->
                        onUpdateAddonVisibility(
                            addon,
                            addon.enabled,
                            addon.assignedProfileIds,
                            placement
                        )
                    },
                    onToggleProfileAccess = { profileId ->
                        val updated = if (addon.assignedProfileIds.contains(profileId)) {
                            addon.assignedProfileIds - profileId
                        } else {
                            addon.assignedProfileIds + profileId
                        }
                        onUpdateAddonVisibility(
                            addon,
                            addon.enabled,
                            updated,
                            addon.normalizedCatalogPlacement
                        )
                    },
                    onResetAllProfiles = {
                        onUpdateAddonVisibility(
                            addon,
                            addon.enabled,
                            emptyList(),
                            addon.normalizedCatalogPlacement
                        )
                    },
                    onDelete = { onDeleteAddon(addon.id) }
                )
            }

            item(key = "iptv_section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (isTv) 4.dp else 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 7.dp else 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LiveTv,
                            contentDescription = null,
                            tint = BroadcastAmber,
                            modifier = Modifier.size(if (isTv) 18.dp else 24.dp)
                        )
                        Text(
                            text = "IPTV Live TV Sources",
                            style = if (isTv) {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            color = if (isTv) Color.White else MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (isTv) {
                        TvActionPill(
                            text = "Add IPTV",
                            icon = Icons.Default.Add,
                            primary = true,
                            compact = true,
                            accentColor = BroadcastAmber,
                            onClick = {
                                editingIptvSource = null
                                showIptvDialog = true
                            },
                            modifier = Modifier.testTag("add_iptv_source_button")
                        )
                    } else {
                        Button(
                            onClick = {
                                editingIptvSource = null
                                showIptvDialog = true
                            },
                            modifier = Modifier.testTag("add_iptv_source_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add IPTV")
                        }
                    }
                }
            }

            if (iptvSources.isEmpty()) {
                item(key = "iptv_empty_hint") {
                    Surface(
                        color = SlateSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No IPTV service connected yet. Tap \"Add IPTV\" to connect Xtream Codes, an M3U playlist, Blackout backend, or a Web Portal URL.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(iptvSources, key = { "iptv_${it.id}" }) { source ->
                    IptvSourceCard(
                        source = source,
                        blackoutStatus = blackoutStatuses[source.id],
                        onToggle = { enabled -> onToggleIptvSource(source.id, enabled) },
                        onOpenWebPortal = if (source.isWebPortal && source.serverUrl.isNotBlank()) {
                            { onOpenWebPortal(source.name, source.serverUrl) }
                        } else {
                            null
                        },
                        onReconnectBlackout = if (source.isBlackout && source.enabled) {
                            { onReconnectBlackoutSource(source) }
                        } else {
                            null
                        },
                        onSignOutBlackout = if (source.isBlackout &&
                            blackoutStatuses[source.id]?.phase == BlackoutAuthPhase.AUTHENTICATED
                        ) {
                            { onSignOutBlackoutSession(source.id) }
                        } else {
                            null
                        },
                        onEdit = {
                            editingIptvSource = source
                            showIptvDialog = true
                        },
                        onDelete = { onDeleteIptvSource(source.id) }
                    )
                }
            }
        }
    }

    if (showBlackoutOriginalsDialog) {
        val blackoutOriginalsAddon = addons.firstOrNull { it.isBuiltInBlackoutOriginals }
        BlackoutOriginalsPickerDialog(
            existingAddon = blackoutOriginalsAddon,
            onDismiss = { showBlackoutOriginalsDialog = false },
            onSave = { enabledCatalogIds, catalogPlacement ->
                onConfigureBlackoutOriginals(
                    blackoutOriginalsAddon,
                    true,
                    blackoutOriginalsAddon?.assignedProfileIds ?: emptyList(),
                    catalogPlacement,
                    enabledCatalogIds
                )
                showBlackoutOriginalsDialog = false
            }
        )
    }

    if (showAddonDialog) {
        InstallAddonDialog(
            allProfiles = allProfiles,
            onDismiss = { showAddonDialog = false },
            onInstall = { url, profileIds, catalogPlacement ->
                onInstallAddon(url, profileIds, catalogPlacement)
                showAddonDialog = false
            }
        )
    }

    if (showIptvDialog) {
        IptvSourceDialog(
            existing = editingIptvSource,
            onDiscoverBlackoutServices = onDiscoverBlackoutServices,
            onVerifyBlackoutLogin = onVerifyBlackoutLogin,
            onDismiss = {
                showIptvDialog = false
                editingIptvSource = null
            },
            onSave = { name, type, serverUrl, user, pass, m3uUrl, epgUrl, serviceId ->
                onSaveIptvSource(
                    editingIptvSource?.id,
                    name,
                    type,
                    serverUrl,
                    user,
                    pass,
                    m3uUrl,
                    epgUrl,
                    serviceId
                )
                showIptvDialog = false
                editingIptvSource = null
            }
        )
    }

    if (showAddonLibraryDialog) {
        AddonLibraryDialog(
            installedAddons = addons,
            customDirectories = customDirectories,
            onInstallAddon = { manifestUrl ->
                onInstallAddon(manifestUrl, emptyList(), ADDON_PLACEMENT_HOME)
            },
            onAddCustomDirectory = { name, url ->
                directoryStore.addDirectory(name, url).also { res ->
                    res.onSuccess { updated -> customDirectories = updated }
                }
            },
            onRemoveCustomDirectory = { id ->
                customDirectories = directoryStore.removeDirectory(id)
            },
            onOpenPhoneHandoff = { target ->
                phoneConfigureTarget = target
                showPhoneHandoffDialog = true
            },
            onDismiss = { showAddonLibraryDialog = false }
        )
    }

    if (showPhoneHandoffDialog) {
        PhoneHandoffDialog(
            configureTarget = phoneConfigureTarget,
            isLocalMode = isLocalMode,
            onInstallAddonUrl = { manifestUrl ->
                onInstallAddon(manifestUrl, emptyList(), ADDON_PLACEMENT_HOME)
            },
            onAddCustomDirectory = { name, url ->
                directoryStore.addDirectory(name, url).onSuccess { updated ->
                    customDirectories = updated
                }
            },
            onSaveIptvM3u = { name, m3uUrl, epgUrl ->
                onSaveIptvSource(null, name, "m3u", "", "", "", m3uUrl, epgUrl, "")
            },
            onSaveIptvXtream = { name, serverUrl, username, password ->
                onSaveIptvSource(null, name, "xtream", serverUrl, username, password, "", "", "")
            },
            onSaveIptvBlackout = { name, serverUrl, serviceId, username, password ->
                onSaveIptvSource(null, name, "blackout", serverUrl, username, password, "", "", serviceId)
            },
            onDiscoverBlackoutServices = onDiscoverBlackoutServices,
            onDismiss = {
                showPhoneHandoffDialog = false
                phoneConfigureTarget = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonCard(
    addon: StremioAddon,
    allProfiles: List<UserProfile>,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectCatalogPlacement: (String) -> Unit,
    onToggleProfileAccess: (String) -> Unit,
    onResetAllProfiles: () -> Unit,
    onDelete: () -> Unit
) {
    val isTv = LocalIsTv.current
    var cardHasFocus by remember { mutableStateOf(false) }

    if (isTv) {
        Card(
            shape = RoundedCornerShape(13.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (cardHasFocus) Color(0xFF131D2E) else Color(0xFF0E1624)
            ),
            border = BorderStroke(
                width = if (cardHasFocus) 1.75.dp else 1.dp,
                color = if (cardHasFocus) ProfilePickerFocusRing.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.12f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { cardHasFocus = it.hasFocus }
                .testTag("addon_card_${addon.id}")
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
                                text = addon.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = addon.resources.joinToString(" • ").ifBlank { "catalog" },
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = CinemaCyan.copy(alpha = 0.88f),
                                maxLines = 1
                            )
                        }
                        if (addon.description.isNotBlank()) {
                            Text(
                                text = addon.description,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    TvCompactTogglePill(
                        checked = addon.enabled,
                        onCheckedChange = onToggleEnabled
                    )

                    TvFocusCircleButton(
                        icon = Icons.Default.Delete,
                        contentDescription = "Remove ${addon.name}",
                        size = 32.dp,
                        iconSize = 16.dp,
                        accentColor = MaterialTheme.colorScheme.error,
                        defaultIconTint = MaterialTheme.colorScheme.error.copy(alpha = 0.9f),
                        onClick = onDelete
                    )
                }

                if (addon.supportsCatalogResource || allProfiles.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (addon.supportsCatalogResource) {
                            Text(
                                text = "Tab:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.56f),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            TvFilterChip(
                                label = "Home",
                                selected = addon.normalizedCatalogPlacement == ADDON_PLACEMENT_HOME,
                                leadingIcon = Icons.Default.Home,
                                compact = true,
                                onClick = { onSelectCatalogPlacement(ADDON_PLACEMENT_HOME) },
                                modifier = Modifier.testTag("addon_placement_${addon.id}_home")
                            )
                            TvFilterChip(
                                label = "Discover",
                                selected = addon.normalizedCatalogPlacement == ADDON_PLACEMENT_DISCOVER,
                                leadingIcon = Icons.Default.Explore,
                                compact = true,
                                onClick = { onSelectCatalogPlacement(ADDON_PLACEMENT_DISCOVER) },
                                modifier = Modifier.testTag("addon_placement_${addon.id}_discover")
                            )
                            TvFilterChip(
                                label = "Both",
                                selected = addon.normalizedCatalogPlacement == ADDON_PLACEMENT_BOTH,
                                leadingIcon = Icons.Default.GridView,
                                compact = true,
                                onClick = { onSelectCatalogPlacement(ADDON_PLACEMENT_BOTH) },
                                modifier = Modifier.testTag("addon_placement_${addon.id}_both")
                            )
                        }

                        if (allProfiles.isNotEmpty()) {
                            if (addon.supportsCatalogResource) {
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = "Profiles:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.56f),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            TvFilterChip(
                                label = "All",
                                selected = addon.assignedProfileIds.isEmpty(),
                                compact = true,
                                onClick = onResetAllProfiles
                            )
                            allProfiles.forEach { prof ->
                                TvFilterChip(
                                    label = prof.name,
                                    selected = addon.assignedProfileIds.contains(prof.id),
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("addon_card_${addon.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = addon.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (addon.description.isNotBlank()) {
                        Text(
                            text = addon.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = addon.resources.joinToString(" • ").ifBlank { "catalog" },
                        style = MaterialTheme.typography.labelSmall,
                        color = CinemaCyan
                    )
                }
                Switch(
                    checked = addon.enabled,
                    onCheckedChange = onToggleEnabled
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove ${addon.name}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (addon.supportsCatalogResource) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Show catalogs in:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                AddonPlacementChipRow(
                    selectedPlacement = addon.normalizedCatalogPlacement,
                    tagPrefix = "addon_placement_${addon.id}",
                    onSelectPlacement = onSelectCatalogPlacement
                )
            }

            if (allProfiles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Visible to profiles:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = addon.assignedProfileIds.isEmpty(),
                        onClick = onResetAllProfiles,
                        label = { Text("All Profiles") }
                    )
                    allProfiles.forEach { prof ->
                        FilterChip(
                            selected = addon.assignedProfileIds.contains(prof.id),
                            onClick = { onToggleProfileAccess(prof.id) },
                            label = { Text(prof.name) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonPlacementChipRow(
    selectedPlacement: String,
    tagPrefix: String,
    onSelectPlacement: (String) -> Unit
) {
    val isTv = LocalIsTv.current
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
                onClick = { onSelectPlacement(ADDON_PLACEMENT_HOME) },
                modifier = Modifier.testTag("${tagPrefix}_home")
            )
            TvFilterChip(
                label = "Discover",
                selected = selectedPlacement == ADDON_PLACEMENT_DISCOVER,
                leadingIcon = Icons.Default.Explore,
                compact = true,
                onClick = { onSelectPlacement(ADDON_PLACEMENT_DISCOVER) },
                modifier = Modifier.testTag("${tagPrefix}_discover")
            )
            TvFilterChip(
                label = "Both",
                selected = selectedPlacement == ADDON_PLACEMENT_BOTH,
                leadingIcon = Icons.Default.GridView,
                compact = true,
                onClick = { onSelectPlacement(ADDON_PLACEMENT_BOTH) },
                modifier = Modifier.testTag("${tagPrefix}_both")
            )
        } else {
            FilterChip(
                selected = selectedPlacement == ADDON_PLACEMENT_HOME,
                onClick = { onSelectPlacement(ADDON_PLACEMENT_HOME) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Home") },
                modifier = Modifier.testTag("${tagPrefix}_home")
            )
            FilterChip(
                selected = selectedPlacement == ADDON_PLACEMENT_DISCOVER,
                onClick = { onSelectPlacement(ADDON_PLACEMENT_DISCOVER) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Explore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Discover") },
                modifier = Modifier.testTag("${tagPrefix}_discover")
            )
            FilterChip(
                selected = selectedPlacement == ADDON_PLACEMENT_BOTH,
                onClick = { onSelectPlacement(ADDON_PLACEMENT_BOTH) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.GridView,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Both") },
                modifier = Modifier.testTag("${tagPrefix}_both")
            )
        }
    }
}

@Composable
private fun IptvSourceCard(
    source: IptvSource,
    blackoutStatus: BlackoutSourceStatus?,
    onToggle: (Boolean) -> Unit,
    onOpenWebPortal: (() -> Unit)?,
    onReconnectBlackout: (() -> Unit)?,
    onSignOutBlackout: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isTv = LocalIsTv.current
    var cardHasFocus by remember { mutableStateOf(false) }
    val accent = when (source.sourceType) {
        "web" -> CinemaCyan
        "blackout" -> CinemaCyan
        else -> BroadcastAmber
    }
    val typeBadge = when (source.sourceType) {
        "m3u" -> "M3U"
        "web" -> "WEB"
        "blackout" -> "BLACKOUT"
        else -> "XTREAM"
    }

    if (isTv) {
        Card(
            shape = RoundedCornerShape(13.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (cardHasFocus) Color(0xFF131D2E) else Color(0xFF0E1624)
            ),
            border = BorderStroke(
                width = if (cardHasFocus) 1.75.dp else 1.dp,
                color = if (cardHasFocus) ProfilePickerFocusRing.copy(alpha = 0.85f) else accent.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { cardHasFocus = it.hasFocus }
                .testTag("iptv_source_card_${source.id}")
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
                            Surface(
                                color = accent.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = typeBadge,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = source.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (source.isBlackout && source.serviceId.isNotBlank()) {
                                Text(
                                    text = "• ${source.serviceId}",
                                    fontSize = 11.sp,
                                    color = CinemaCyan.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = if (source.sourceType == "m3u") source.m3uUrl else source.serverUrl,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    TvCompactTogglePill(
                        checked = source.enabled,
                        onCheckedChange = onToggle
                    )

                    TvFocusCircleButton(
                        icon = Icons.Default.Edit,
                        contentDescription = "Edit ${source.name}",
                        size = 32.dp,
                        iconSize = 16.dp,
                        onClick = onEdit
                    )

                    TvFocusCircleButton(
                        icon = Icons.Default.Delete,
                        contentDescription = "Delete ${source.name}",
                        size = 32.dp,
                        iconSize = 16.dp,
                        accentColor = MaterialTheme.colorScheme.error,
                        defaultIconTint = MaterialTheme.colorScheme.error.copy(alpha = 0.9f),
                        onClick = onDelete
                    )
                }

                if (source.isBlackout && blackoutStatus != null && blackoutStatus.message.isNotBlank()) {
                    BlackoutStatusBanner(status = blackoutStatus)
                }

                val hasActions = (source.isBlackout && (onReconnectBlackout != null || onSignOutBlackout != null)) ||
                    (onOpenWebPortal != null && source.enabled)
                if (hasActions) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (source.isBlackout && onReconnectBlackout != null) {
                            TvActionPill(
                                text = stringResource(R.string.blackout_reconnect),
                                icon = Icons.Default.Refresh,
                                compact = true,
                                onClick = onReconnectBlackout,
                                modifier = Modifier.testTag("reconnect_blackout_${source.id}")
                            )
                        }
                        if (source.isBlackout && onSignOutBlackout != null) {
                            TvActionPill(
                                text = stringResource(R.string.blackout_sign_out_session),
                                icon = Icons.AutoMirrored.Filled.Logout,
                                compact = true,
                                onClick = onSignOutBlackout,
                                modifier = Modifier.testTag("signout_blackout_${source.id}")
                            )
                        }
                        if (onOpenWebPortal != null && source.enabled) {
                            TvActionPill(
                                text = stringResource(R.string.open_web_portal),
                                icon = Icons.Default.OpenInBrowser,
                                compact = true,
                                onClick = onOpenWebPortal,
                                modifier = Modifier.testTag("launch_web_portal_${source.id}")
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceVariant),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_source_card_${source.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = accent.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = typeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = source.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (source.sourceType == "m3u") source.m3uUrl else source.serverUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (source.isBlackout && source.serviceId.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Service ID: ${source.serviceId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CinemaCyan.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(checked = source.enabled, onCheckedChange = onToggle)
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit ${source.name}")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete ${source.name}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (source.isBlackout && blackoutStatus != null && blackoutStatus.message.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                BlackoutStatusBanner(status = blackoutStatus)
            }

            if (source.isBlackout && (onReconnectBlackout != null || onSignOutBlackout != null)) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onReconnectBlackout != null) {
                        OutlinedButton(
                            onClick = onReconnectBlackout,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reconnect_blackout_${source.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = CinemaCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.blackout_reconnect))
                        }
                    }
                    if (onSignOutBlackout != null) {
                        OutlinedButton(
                            onClick = onSignOutBlackout,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("signout_blackout_${source.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.blackout_sign_out_session))
                        }
                    }
                }
            }

            if (onOpenWebPortal != null && source.enabled) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenWebPortal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("launch_web_portal_${source.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        tint = CinemaCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.open_web_portal))
                }
            }
        }
    }
}

@Composable
private fun BlackoutStatusBanner(status: BlackoutSourceStatus) {
    val (bgColor, fgColor, icon) = when (status.phase) {
        BlackoutAuthPhase.AUTHENTICATED -> Triple(
            CinemaCyan.copy(alpha = 0.14f),
            CinemaCyan,
            Icons.Default.CheckCircle
        )
        BlackoutAuthPhase.CONNECTING -> Triple(
            BroadcastAmber.copy(alpha = 0.14f),
            BroadcastAmber,
            Icons.Default.Refresh
        )
        BlackoutAuthPhase.SESSION_EXPIRED,
        BlackoutAuthPhase.INVALID_CREDENTIALS,
        BlackoutAuthPhase.ERROR -> Triple(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
            MaterialTheme.colorScheme.error,
            Icons.Default.Warning
        )
        BlackoutAuthPhase.IDLE -> Triple(
            Color.White.copy(alpha = 0.06f),
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Lock
        )
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (status.phase == BlackoutAuthPhase.CONNECTING) {
                CircularProgressIndicator(
                    color = fgColor,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = buildString {
                    append(status.message)
                    if (status.phase == BlackoutAuthPhase.AUTHENTICATED && status.hasGuideFix) {
                        append(" • Guide Fix")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = fgColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstallAddonDialog(
    allProfiles: List<UserProfile>,
    onDismiss: () -> Unit,
    onInstall: (String, List<String>, String) -> Unit
) {
    var manifestUrl by remember { mutableStateOf("") }
    var selectedProfileIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedPlacement by remember { mutableStateOf(ADDON_PLACEMENT_HOME) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text(stringResource(R.string.add_stremio_addon)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Paste any Stremio add-on URL (https://.../manifest.json, stremio://, or Stremio Web install link). On Android phones, tapping Install on any Stremio add-on site also opens StreamSync automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = manifestUrl,
                    onValueChange = {
                        manifestUrl = it
                        errorText = null
                    },
                    label = { Text("Manifest URL (https:// or stremio://)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("addon_manifest_url_input")
                )

                Text("Show catalogs in:", style = MaterialTheme.typography.labelLarge)
                AddonPlacementChipRow(
                    selectedPlacement = selectedPlacement,
                    tagPrefix = "install_addon_placement",
                    onSelectPlacement = { selectedPlacement = it }
                )
                Text(
                    text = "Pick Discover to browse this add-on in the full-screen Discover grid without crowding Home.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (allProfiles.isNotEmpty()) {
                    Text("Visible to profiles:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedProfileIds.isEmpty(),
                            onClick = { selectedProfileIds = emptyList() },
                            label = { Text("All Profiles") }
                        )
                        allProfiles.forEach { prof ->
                            FilterChip(
                                selected = selectedProfileIds.contains(prof.id),
                                onClick = {
                                    selectedProfileIds = if (selectedProfileIds.contains(prof.id)) {
                                        selectedProfileIds - prof.id
                                    } else {
                                        selectedProfileIds + prof.id
                                    }
                                },
                                label = { Text(prof.name) }
                            )
                        }
                    }
                }

                if (errorText != null) {
                    Text(errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = manifestUrl.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Please enter an add-on manifest URL."
                    } else {
                        onInstall(trimmed, selectedProfileIds, selectedPlacement)
                    }
                },
                modifier = Modifier.testTag("confirm_install_addon_button")
            ) {
                Text("Install")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IptvSourceDialog(
    existing: IptvSource?,
    onDiscoverBlackoutServices: suspend (backendUrl: String) -> Result<List<BlackoutServiceInfo>>,
    onVerifyBlackoutLogin: suspend (
        backendUrl: String,
        serviceId: String,
        username: String,
        password: String
    ) -> Result<BlackoutServiceInfo>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        sourceType: String,
        serverUrl: String,
        username: String,
        password: String,
        m3uUrl: String,
        epgUrl: String,
        serviceId: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "My IPTV") }
    var sourceType by remember { mutableStateOf(existing?.sourceType ?: "xtream") }
    var serverUrl by remember { mutableStateOf(existing?.serverUrl.orEmpty()) }
    var serviceId by remember { mutableStateOf(existing?.serviceId.orEmpty()) }
    var username by remember { mutableStateOf(existing?.username.orEmpty()) }
    var password by remember { mutableStateOf(existing?.password.orEmpty()) }
    var m3uUrl by remember { mutableStateOf(existing?.m3uUrl.orEmpty()) }
    var epgUrl by remember { mutableStateOf(existing?.epgUrl.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var discoveredServices by remember { mutableStateOf<List<BlackoutServiceInfo>>(emptyList()) }
    var isDiscoveringServices by remember { mutableStateOf(false) }
    var isVerifyingLogin by remember { mutableStateOf(false) }
    var verificationMessage by remember { mutableStateOf<String?>(null) }
    var verificationSucceeded by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text(if (existing == null) stringResource(R.string.add_iptv_source) else "Edit IPTV Source") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = sourceType == "xtream",
                        onClick = {
                            sourceType = "xtream"
                            errorText = null
                        },
                        label = { Text("Xtream Codes") },
                        modifier = Modifier.testTag("iptv_type_xtream_chip")
                    )
                    FilterChip(
                        selected = sourceType == "m3u",
                        onClick = {
                            sourceType = "m3u"
                            errorText = null
                        },
                        label = { Text("M3U Playlist") },
                        modifier = Modifier.testTag("iptv_type_m3u_chip")
                    )
                    FilterChip(
                        selected = sourceType == "blackout",
                        onClick = {
                            sourceType = "blackout"
                            errorText = null
                            verificationMessage = null
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.blackout_source)) },
                        modifier = Modifier.testTag("iptv_type_blackout_chip")
                    )
                    FilterChip(
                        selected = sourceType == "web",
                        onClick = {
                            sourceType = "web"
                            errorText = null
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.web_portal)) },
                        modifier = Modifier.testTag("iptv_type_web_chip")
                    )
                }

                Text(
                    text = when (sourceType) {
                        "xtream" -> "Use the Server URL, Username, and Password from your IPTV provider."
                        "m3u" -> "Paste your provider's .m3u or .m3u8 playlist URL and optional XMLTV guide link."
                        "blackout" -> "Enter your authorized Blackout backend URL, load or enter a Service ID, and sign in with your service credentials."
                        else -> "Enter your provider's web player URL. It opens inside StreamSync's built-in browser where you sign in directly."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorText = null
                    },
                    label = { Text("Source Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("iptv_source_name_input")
                )

                when (sourceType) {
                    "xtream" -> {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = { Text("Server URL (e.g. http://example.com:8080)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_server_url_input")
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_username_input")
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_password_input")
                        )
                        OutlinedTextField(
                            value = epgUrl,
                            onValueChange = { epgUrl = it },
                            label = { Text("XMLTV TV Guide URL (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    "m3u" -> {
                        OutlinedTextField(
                            value = m3uUrl,
                            onValueChange = { m3uUrl = it },
                            label = { Text("M3U Playlist URL") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_m3u_url_input")
                        )
                        OutlinedTextField(
                            value = epgUrl,
                            onValueChange = { epgUrl = it },
                            label = { Text("XMLTV TV Guide URL (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    "blackout" -> {
                        val blackoutBackendPresets = remember {
                            listOf(
                                "The Texan" to "http://thetexan.blackoutvault.bid"
                            )
                        }
                        Text(
                            text = "Blackout Backend Options:",
                            style = MaterialTheme.typography.labelMedium,
                            color = CinemaCyan
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            blackoutBackendPresets.forEach { (presetLabel, presetUrl) ->
                                val isPresetSelected = serverUrl.trim().trimEnd('/')
                                    .equals(presetUrl, ignoreCase = true)
                                FilterChip(
                                    selected = isPresetSelected,
                                    onClick = {
                                        if (!isPresetSelected) {
                                            discoveredServices = emptyList()
                                        }
                                        serverUrl = presetUrl
                                        errorText = null
                                        verificationMessage = null
                                    },
                                    label = { Text("$presetLabel ($presetUrl)") },
                                    modifier = Modifier.testTag(
                                        "blackout_backend_preset_${presetLabel.lowercase().replace(" ", "_")}"
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = {
                                serverUrl = it
                                errorText = null
                                verificationMessage = null
                            },
                            label = { Text("Blackout Backend URL (http:// or https://)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_blackout_url_input")
                        )

                        OutlinedButton(
                            onClick = {
                                errorText = null
                                verificationMessage = null
                                isDiscoveringServices = true
                                coroutineScope.launch {
                                    val result = onDiscoverBlackoutServices(serverUrl)
                                    isDiscoveringServices = false
                                    result.onSuccess { services ->
                                        discoveredServices = services
                                        if (serviceId.isBlank() && services.size == 1) {
                                            val only = services.first()
                                            serviceId = only.id
                                            if (name == "My IPTV" || name.isBlank()) {
                                                name = only.name
                                            }
                                        }
                                    }.onFailure { err ->
                                        discoveredServices = emptyList()
                                        errorText = err.localizedMessage ?: "Could not load services from backend."
                                    }
                                }
                            },
                            enabled = !isDiscoveringServices && serverUrl.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_blackout_load_services_button")
                        ) {
                            if (isDiscoveringServices) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.blackout_load_services))
                        }

                        if (discoveredServices.isNotEmpty()) {
                            Text(
                                text = "Select a Blackout Service:",
                                style = MaterialTheme.typography.labelMedium,
                                color = CinemaCyan
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                discoveredServices.forEach { svc ->
                                    FilterChip(
                                        selected = serviceId.equals(svc.id, ignoreCase = true),
                                        onClick = {
                                            serviceId = svc.id
                                            if (name == "My IPTV" || name.isBlank() ||
                                                discoveredServices.any { it.name == name }
                                            ) {
                                                name = svc.name
                                            }
                                            errorText = null
                                            verificationMessage = null
                                        },
                                        label = {
                                            Text(
                                                if (svc.hasGuideFix) "${svc.name} (EPG+)" else svc.name
                                            )
                                        },
                                        modifier = Modifier.testTag("blackout_service_chip_${svc.id}")
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = serviceId,
                            onValueChange = {
                                serviceId = it
                                errorText = null
                                verificationMessage = null
                            },
                            label = { Text("Service ID") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_blackout_service_id_input")
                        )

                        OutlinedTextField(
                            value = username,
                            onValueChange = {
                                username = it
                                errorText = null
                                verificationMessage = null
                            },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_username_input")
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                errorText = null
                                verificationMessage = null
                            },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_password_input")
                        )

                        OutlinedButton(
                            onClick = {
                                errorText = null
                                verificationMessage = null
                                verificationSucceeded = false
                                isVerifyingLogin = true
                                coroutineScope.launch {
                                    val result = onVerifyBlackoutLogin(
                                        serverUrl,
                                        serviceId,
                                        username,
                                        password
                                    )
                                    isVerifyingLogin = false
                                    result.onSuccess { svc ->
                                        verificationSucceeded = true
                                        verificationMessage = buildString {
                                            append("Authorized for ${svc.name}")
                                            if (svc.hasGuideFix) append(" • Guide Fix enabled")
                                        }
                                    }.onFailure { err ->
                                        verificationSucceeded = false
                                        verificationMessage = err.localizedMessage
                                            ?: "Blackout authorization failed."
                                    }
                                }
                            },
                            enabled = !isVerifyingLogin &&
                                serverUrl.isNotBlank() &&
                                serviceId.isNotBlank() &&
                                username.isNotBlank() &&
                                password.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_blackout_verify_login_button")
                        ) {
                            if (isVerifyingLogin) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.blackout_verify_login))
                        }

                        if (!verificationMessage.isNullOrBlank()) {
                            Surface(
                                color = if (verificationSucceeded) {
                                    CinemaCyan.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = verificationMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (verificationSucceeded) CinemaCyan else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = epgUrl,
                            onValueChange = { epgUrl = it },
                            label = { Text("XMLTV Fallback URL (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = {
                                serverUrl = it
                                errorText = null
                            },
                            label = { Text("Web App URL (e.g. https://portal.example.com)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_web_url_input")
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    when {
                        cleanName.isEmpty() -> {
                            errorText = "Source name is required."
                        }
                        sourceType == "xtream" &&
                            (serverUrl.isBlank() || username.isBlank() || password.isBlank()) -> {
                            errorText = "Server URL, username, and password are required."
                        }
                        sourceType == "m3u" && m3uUrl.isBlank() -> {
                            errorText = "M3U playlist URL is required."
                        }
                        sourceType == "blackout" -> {
                            val validatedUrl = BlackoutBackendManager.normalizeAndValidateBackendUrl(serverUrl)
                            val cleanService = serviceId.trim()
                            when {
                                validatedUrl.isFailure -> {
                                    errorText = validatedUrl.exceptionOrNull()?.localizedMessage
                                        ?: "Please enter a valid Blackout backend URL."
                                }
                                cleanService.isEmpty() -> {
                                    errorText = "Blackout Service ID is required."
                                }
                                username.isBlank() || password.isBlank() -> {
                                    errorText = "Username and password are required for Blackout login."
                                }
                                else -> {
                                    onSave(
                                        cleanName,
                                        "blackout",
                                        validatedUrl.getOrThrow(),
                                        username.trim(),
                                        password.trim(),
                                        "",
                                        epgUrl.trim(),
                                        cleanService
                                    )
                                }
                            }
                        }
                        sourceType == "web" -> {
                            val validated = WebPortalUrlValidator.normalizeAndValidate(serverUrl)
                            validated.onSuccess { normalized ->
                                onSave(cleanName, "web", normalized, "", "", "", "", "")
                            }.onFailure { err ->
                                errorText = err.localizedMessage ?: "Please enter a valid web portal URL."
                            }
                        }
                        else -> {
                            onSave(cleanName, sourceType, serverUrl, username, password, m3uUrl, epgUrl, "")
                        }
                    }
                },
                modifier = Modifier.testTag("save_iptv_source_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
