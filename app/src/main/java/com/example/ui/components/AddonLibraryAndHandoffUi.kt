package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.StremioAddon
import com.example.data.remote.AddonDirectoryClient
import com.example.data.remote.AddonDirectoryEntry
import com.example.data.remote.AddonLibraryCategory
import com.example.data.remote.BuiltInAddonLibrary
import com.example.data.remote.CustomAddonDirectory
import com.example.data.remote.CustomAddonDirectoryStore
import com.example.data.remote.PhoneConfigureTarget
import com.example.data.remote.PhoneHandoffPayload
import com.example.data.remote.BlackoutServiceInfo
import com.example.data.remote.PhoneHandoffServer
import com.example.data.remote.PhoneHandoffSession
import com.example.data.remote.StremioAddonClient
import com.example.data.remote.StremioDeepLinkParser
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceVariant
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Renders a crisp ISO-18004 QR code bitmap for scanning across the living room.
 */
fun generateQrImageBitmap(content: String, sizePx: Int = 512): ImageBitmap? {
    if (content.isBlank()) return null
    return runCatching {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
    }.getOrNull()
}

@Composable
fun PhoneHandoffDialog(
    configureTarget: PhoneConfigureTarget? = null,
    isLocalMode: Boolean = false,
    onInstallAddonUrl: (String) -> Unit,
    onAddCustomDirectory: (name: String, url: String) -> Unit,
    onSaveIptvM3u: (name: String, m3uUrl: String, epgUrl: String) -> Unit,
    onSaveIptvXtream: (name: String, serverUrl: String, username: String, password: String) -> Unit,
    onSaveIptvBlackout: (name: String, serverUrl: String, serviceId: String, username: String, password: String) -> Unit = { _, _, _, _, _ -> },
    onDiscoverBlackoutServices: (suspend (backendUrl: String) -> Result<List<BlackoutServiceInfo>>)? = null,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val closeFocusRequester = remember { FocusRequester() }
    var session by remember { mutableStateOf<PhoneHandoffSession?>(null) }
    var serverError by remember { mutableStateOf<String?>(null) }
    val receivedEvents = remember { mutableStateListOf<String>() }

    DisposableEffect(configureTarget) {
        val server = PhoneHandoffServer(
            configureTarget = configureTarget,
            onDiscoverBlackoutServices = onDiscoverBlackoutServices,
            onPayloadReceived = { payload ->
                scope.launch(Dispatchers.Main) {
                    when (payload) {
                        is PhoneHandoffPayload.InstallAddon -> {
                            val host = StremioDeepLinkParser.displayHost(payload.manifestUrl)
                            receivedEvents.add(0, "Installing add-on from $host")
                            onInstallAddonUrl(payload.manifestUrl)
                        }
                        is PhoneHandoffPayload.AddDirectory -> {
                            val label = payload.name.ifBlank { payload.directoryUrl }
                            receivedEvents.add(0, "Added directory: $label")
                            onAddCustomDirectory(payload.name, payload.directoryUrl)
                        }
                        is PhoneHandoffPayload.SaveIptvM3u -> {
                            receivedEvents.add(0, "Saved M3U IPTV: ${payload.name}")
                            onSaveIptvM3u(payload.name, payload.m3uUrl, payload.epgUrl)
                        }
                        is PhoneHandoffPayload.SaveIptvXtream -> {
                            receivedEvents.add(0, "Saved Xtream IPTV: ${payload.name}")
                            onSaveIptvXtream(
                                payload.name,
                                payload.serverUrl,
                                payload.username,
                                payload.password
                            )
                        }
                        is PhoneHandoffPayload.SaveIptvBlackout -> {
                            receivedEvents.add(0, "Saved Blackout IPTV: ${payload.name}")
                            onSaveIptvBlackout(
                                payload.name,
                                payload.serverUrl,
                                payload.serviceId,
                                payload.username,
                                payload.password
                            )
                        }
                    }
                }
            }
        )
        val started = server.start(scope)
        started.onSuccess {
            session = it
            serverError = null
        }.onFailure { err ->
            session = null
            serverError = err.localizedMessage ?: "Unable to start local Wi-Fi setup page."
        }
        onDispose {
            server.stop()
        }
    }

    LaunchedEffect(Unit) {
        runCatching { closeFocusRequester.requestFocus() }
    }

    val qrBitmap = remember(session?.qrUrl) {
        session?.qrUrl?.let { generateQrImageBitmap(it, 512) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ObsidianBackground,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.5f)),
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 780.dp)
                .fillMaxWidth()
                .testTag("phone_handoff_dialog")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val wideLayout = maxWidth >= 560.dp
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = null,
                                tint = CinemaCyan,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = if (configureTarget != null) {
                                        "Configure ${configureTarget.addonName} on Phone"
                                    } else {
                                        "Add from Phone (QR Code)"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "Temporary private Wi-Fi setup page • closes when you exit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TvActionPill(
                            text = "Done",
                            icon = Icons.Default.Close,
                            onClick = onDismiss,
                            modifier = Modifier
                                .focusRequester(closeFocusRequester)
                                .testTag("phone_handoff_close_button")
                        )
                    }

                    if (serverError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = serverError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else if (session != null) {
                        val contentBlock: @Composable () -> Unit = {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (configureTarget != null) {
                                    Text(
                                        text = "1. Point your phone camera at the QR code.\n" +
                                            "2. Tap \"Open ${configureTarget.addonName} Config Page\" on your phone.\n" +
                                            "3. Copy the generated manifest link, paste it on the page, and tap Send to TV.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                } else {
                                    Text(
                                        text = "1. Make sure your phone is on the same Wi-Fi network.\n" +
                                            "2. Scan the QR code with your phone's camera.\n" +
                                            "3. Paste any Stremio add-on URL, custom directory JSON, or IPTV playlist and tap Send to TV.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                }

                                Surface(
                                    color = SlateSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Wifi,
                                            contentDescription = null,
                                            tint = CinemaCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = session?.displayUrl.orEmpty(),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            color = CinemaCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("phone_handoff_url_text")
                                        )
                                    }
                                }

                                if (!isLocalMode) {
                                    Surface(
                                        color = CinemaCyan.copy(alpha = 0.10f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.30f))
                                    ) {
                                        Text(
                                            text = "Tip: With StreamSync on your Android phone, tapping Install (stremio://) on any add-on site installs it directly and syncs straight to this TV.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                }

                                if (receivedEvents.isNotEmpty()) {
                                    Surface(
                                        color = EmeraldSuccess.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("phone_handoff_received_banner")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = EmeraldSuccess,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "Received from Phone",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = EmeraldSuccess
                                                )
                                            }
                                            receivedEvents.take(3).forEach { msg ->
                                                Text(
                                                    text = msg,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val qrCard: @Composable () -> Unit = {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .size(220.dp)
                                    .testTag("phone_handoff_qr_image")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (qrBitmap != null) {
                                        Image(
                                            bitmap = qrBitmap,
                                            contentDescription = "QR code to open StreamSync TV setup on your phone",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        CircularProgressIndicator(color = CinemaCyan)
                                    }
                                }
                            }
                        }

                        if (wideLayout) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                qrCard()
                                Box(modifier = Modifier.weight(1f)) {
                                    contentBlock()
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                qrCard()
                                contentBlock()
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddonLibraryDialog(
    installedAddons: List<StremioAddon>,
    customDirectories: List<CustomAddonDirectory>,
    onInstallAddon: (manifestUrl: String) -> Unit,
    onAddCustomDirectory: (name: String, url: String) -> Result<List<CustomAddonDirectory>>,
    onRemoveCustomDirectory: (id: String) -> Unit,
    onOpenPhoneHandoff: (PhoneConfigureTarget?) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val directoryClient = remember { AddonDirectoryClient() }

    // null = Built-in Starter Library; non-null = selected custom directory ID
    var selectedDirectoryId by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf(AddonLibraryCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDirectoryDialog by remember { mutableStateOf(false) }

    var customEntries by remember { mutableStateOf<List<AddonDirectoryEntry>>(emptyList()) }
    var isLoadingCustom by remember { mutableStateOf(false) }
    var customError by remember { mutableStateOf<String?>(null) }
    var customReloadTick by remember { mutableStateOf(0) }

    // If the currently selected custom directory was removed, snap back to Starter Library
    LaunchedEffect(customDirectories, selectedDirectoryId) {
        if (selectedDirectoryId != null && customDirectories.none { it.id == selectedDirectoryId }) {
            selectedDirectoryId = null
        }
    }

    val activeCustomDirectory = customDirectories.firstOrNull { it.id == selectedDirectoryId }

    LaunchedEffect(activeCustomDirectory?.id, customReloadTick) {
        if (activeCustomDirectory == null) {
            customEntries = emptyList()
            customError = null
            isLoadingCustom = false
        } else {
            isLoadingCustom = true
            customError = null
            val res = directoryClient.fetchDirectory(activeCustomDirectory)
            res.onSuccess { entries ->
                customEntries = entries
                customError = null
            }.onFailure { err ->
                customEntries = emptyList()
                customError = err.localizedMessage ?: "Failed to load custom directory."
            }
            isLoadingCustom = false
        }
    }

    val activeSourceEntries = if (activeCustomDirectory == null) {
        BuiltInAddonLibrary.starterAddons
    } else {
        customEntries
    }

    val availableCategories = remember(activeSourceEntries) {
        val present = activeSourceEntries.map { it.category }.toSet()
        listOf(AddonLibraryCategory.ALL) + AddonLibraryCategory.entries.filter {
            it != AddonLibraryCategory.ALL && it in present
        }
    }

    LaunchedEffect(availableCategories) {
        if (selectedCategory !in availableCategories) {
            selectedCategory = AddonLibraryCategory.ALL
        }
    }

    val installedUrlsNormalized = remember(installedAddons) {
        installedAddons.map { StremioAddonClient.normalizeManifestUrl(it.manifestUrl).lowercase() }.toSet()
    }
    val installedKeys = remember(installedAddons) {
        installedAddons.map { it.addonKey.lowercase() }.toSet()
    }

    val filteredEntries = remember(activeSourceEntries, selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        activeSourceEntries.filter { entry ->
            (selectedCategory == AddonLibraryCategory.ALL || entry.category == selectedCategory) &&
                (q.isBlank() ||
                    entry.name.contains(q, ignoreCase = true) ||
                    entry.description.contains(q, ignoreCase = true) ||
                    entry.types.any { it.contains(q, ignoreCase = true) })
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ObsidianBackground,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.4f)),
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .testTag("addon_library_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Pinned compact top bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storefront,
                            contentDescription = null,
                            tint = CinemaCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = "Add-on Library",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TvActionPill(
                        text = "Close",
                        icon = Icons.Default.Close,
                        onClick = onDismiss,
                        modifier = Modifier.testTag("library_close_button")
                    )
                }

                // Scrollable controls + add-on catalog so compact screens never starve the list
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("library_addon_list"),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "library_actions_bar") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TvActionPill(
                                text = "Phone QR",
                                icon = Icons.Default.QrCode2,
                                onClick = { onOpenPhoneHandoff(null) },
                                modifier = Modifier.testTag("library_phone_qr_button")
                            )
                            TvActionPill(
                                text = "Add Directory",
                                icon = Icons.Default.Language,
                                onClick = { showAddDirectoryDialog = true },
                                modifier = Modifier.testTag("library_add_directory_button")
                            )
                        }
                    }

                    // Directory source switcher row
                    item(key = "library_directory_tabs") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item(key = "dir_starter") {
                                TvFilterChip(
                                    label = "Starter Library",
                                    selected = selectedDirectoryId == null,
                                    onClick = {
                                        selectedDirectoryId = null
                                        selectedCategory = AddonLibraryCategory.ALL
                                    },
                                    leadingIcon = Icons.Default.Storefront,
                                    modifier = Modifier.testTag("directory_tab_starter")
                                )
                            }
                            items(customDirectories, key = { "dir_${it.id}" }) { dir ->
                                TvFilterChip(
                                    label = dir.name,
                                    selected = selectedDirectoryId == dir.id,
                                    onClick = {
                                        selectedDirectoryId = dir.id
                                        selectedCategory = AddonLibraryCategory.ALL
                                    },
                                    leadingIcon = Icons.Default.Language,
                                    modifier = Modifier.testTag("directory_tab_${dir.id}")
                                )
                            }
                        }
                    }

                    // Active custom directory controls (refresh / remove)
                    if (activeCustomDirectory != null) {
                        item(key = "library_custom_dir_controls") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeCustomDirectory.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TvActionPill(
                                        text = "Refresh",
                                        icon = Icons.Default.Refresh,
                                        onClick = { customReloadTick++ },
                                        modifier = Modifier.testTag("directory_refresh_button")
                                    )
                                    TvActionPill(
                                        text = "Remove",
                                        icon = Icons.Default.Delete,
                                        accentColor = MaterialTheme.colorScheme.error,
                                        onClick = { onRemoveCustomDirectory(activeCustomDirectory.id) },
                                        modifier = Modifier.testTag("directory_remove_button")
                                    )
                                }
                            }
                        }
                    }

                    // Search bar (TV click-to-type so D-pad never auto-opens keyboard)
                    item(key = "library_search_bar") {
                        TvClickToTypeSearchBar(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "Filter add-ons by name or type...",
                            tvPlaceholder = "Press OK to filter add-ons...",
                            onSubmitSearch = {},
                            testTag = "library_search_input",
                            clearButtonTestTag = "library_search_clear",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Category filter chips
                    item(key = "library_categories") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(availableCategories, key = { "cat_${it.name}" }) { cat ->
                                TvFilterChip(
                                    label = cat.label,
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    modifier = Modifier.testTag("library_cat_${cat.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Body content
                    when {
                        isLoadingCustom -> {
                            item(key = "library_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(color = CinemaCyan)
                                        Text(
                                            text = "Loading ${activeCustomDirectory?.name.orEmpty()}...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        customError != null -> {
                            item(key = "library_error") {
                                Surface(
                                    color = SlateSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Could not load custom directory",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = customError.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TvActionPill(
                                            text = "Retry",
                                            icon = Icons.Default.Refresh,
                                            onClick = { customReloadTick++ }
                                        )
                                    }
                                }
                            }
                        }
                        filteredEntries.isEmpty() -> {
                            item(key = "library_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No matching add-ons found.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        else -> {
                            items(filteredEntries, key = { "${it.sourceLabel}_${it.manifestUrl}" }) { entry ->
                                val isInstalled = installedUrlsNormalized.contains(
                                    StremioAddonClient.normalizeManifestUrl(entry.manifestUrl).lowercase()
                                ) || installedKeys.contains(entry.id.lowercase())

                                AddonLibraryEntryCard(
                                    entry = entry,
                                    isInstalled = isInstalled,
                                    onInstall = { onInstallAddon(entry.manifestUrl) },
                                    onConfigureOnPhone = {
                                        onOpenPhoneHandoff(
                                            PhoneConfigureTarget(
                                                addonName = entry.name,
                                                configureUrl = entry.configureUrl
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDirectoryDialog) {
        AddCustomDirectoryDialog(
            onDismiss = { showAddDirectoryDialog = false },
            onSave = { name, url ->
                val result = onAddCustomDirectory(name, url)
                result.onSuccess { list ->
                    selectedDirectoryId = list.lastOrNull()?.id
                    showAddDirectoryDialog = false
                }
                result.exceptionOrNull()?.localizedMessage
            },
            onUsePhoneQr = {
                showAddDirectoryDialog = false
                onOpenPhoneHandoff(null)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonLibraryEntryCard(
    entry: AddonDirectoryEntry,
    isInstalled: Boolean,
    onInstall: () -> Unit,
    onConfigureOnPhone: () -> Unit
) {
    val sanitizedId = remember(entry.id) {
        entry.id.lowercase().replace(Regex("[^a-z0-9]+"), "_")
    }
    Surface(
        color = SlateSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isInstalled) EmeraldSuccess.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_addon_$sanitizedId")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            val wideCard = maxWidth >= 460.dp

            val actionsRow: @Composable () -> Unit = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (entry.isConfigurable) {
                        TvActionPill(
                            text = "Configure",
                            icon = Icons.Default.Tune,
                            primary = entry.requiresConfiguration && !isInstalled,
                            onClick = onConfigureOnPhone,
                            modifier = Modifier.testTag("library_configure_$sanitizedId")
                        )
                    }
                    if (!entry.requiresConfiguration) {
                        TvActionPill(
                            text = if (isInstalled) "Reinstall" else "Install",
                            icon = if (isInstalled) Icons.Default.Refresh else Icons.Default.Add,
                            primary = !isInstalled,
                            onClick = onInstall,
                            modifier = Modifier.testTag("library_install_$sanitizedId")
                        )
                    }
                }
            }

            val infoContent: @Composable (Modifier) -> Unit = { colMod ->
                Column(
                    modifier = colMod,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = CinemaCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = entry.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaCyan,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (isInstalled) {
                            Surface(
                                color = EmeraldSuccess.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Installed",
                                        tint = EmeraldSuccess,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "Installed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSuccess
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (entry.types.isNotEmpty()) {
                        Text(
                            text = entry.types.joinToString(" • ") { it.replaceFirstChar { c -> c.uppercase() } },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            val iconTile: @Composable () -> Unit = {
                Surface(
                    color = SlateSurfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (entry.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = entry.logoUrl,
                                contentDescription = entry.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = CinemaCyan,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            if (wideCard) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    iconTile()
                    infoContent(Modifier.weight(1f))
                    actionsRow()
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        iconTile()
                        infoContent(Modifier.weight(1f))
                    }
                    actionsRow()
                }
            }
        }
    }
}

@Composable
private fun AddCustomDirectoryDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, url: String) -> String?,
    onUsePhoneQr: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text("Add Custom Add-on Directory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a URL to any Stremio add-on collection JSON to browse it inside your Add-on Library—or send it effortlessly from your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Directory Label (Optional)") },
                    placeholder = { Text("e.g. Community Add-ons") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_directory_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        errorMsg = null
                    },
                    label = { Text("Directory JSON URL") },
                    placeholder = { Text("https://example.com/addons.json") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_directory_url_input")
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedButton(
                    onClick = onUsePhoneQr,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PhonelinkSetup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send URL from Phone (QR)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onSave(name, url)
                    if (err != null) {
                        errorMsg = err
                    }
                },
                enabled = url.isNotBlank(),
                modifier = Modifier.testTag("custom_directory_save_button")
            ) {
                Text("Add Directory")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
