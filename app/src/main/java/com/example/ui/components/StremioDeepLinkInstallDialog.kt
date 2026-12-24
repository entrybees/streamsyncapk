package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ADDON_PLACEMENT_HOME
import com.example.data.model.StremioAddon
import com.example.data.model.StremioManifestDto
import com.example.data.model.UserProfile
import com.example.data.remote.StremioAddonClient
import com.example.data.remote.StremioDeepLinkParser
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceVariant

private sealed interface DeepLinkManifestPreviewState {
    data object Loading : DeepLinkManifestPreviewState
    data class Ready(
        val normalizedManifestUrl: String,
        val manifest: StremioManifestDto
    ) : DeepLinkManifestPreviewState
    data class Error(val message: String) : DeepLinkManifestPreviewState
}

/**
 * Confirmation dialog triggered automatically when the user taps a `stremio://` Install link
 * in a phone or TV browser (or inside StreamSync's WebPortal). Fetches the add-on manifest,
 * previews its metadata safely without exposing API keys in the URL path, and installs it
 * in one tap (syncing to all household TVs when signed in).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StremioDeepLinkInstallDialog(
    manifestUrl: String,
    existingAddons: List<StremioAddon>,
    allProfiles: List<UserProfile>,
    isLocalMode: Boolean,
    addonClient: StremioAddonClient = remember { StremioAddonClient() },
    onConfirmInstall: (
        normalizedUrl: String,
        manifest: StremioManifestDto,
        assignedProfileIds: List<String>,
        catalogPlacement: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var retryNonce by remember { mutableIntStateOf(0) }
    var previewState by remember(manifestUrl) {
        mutableStateOf<DeepLinkManifestPreviewState>(DeepLinkManifestPreviewState.Loading)
    }
    var selectedProfileIds by remember(manifestUrl) { mutableStateOf<Set<String>>(emptySet()) }
    val primaryFocusRequester = remember { FocusRequester() }
    val safeHost = remember(manifestUrl) { StremioDeepLinkParser.displayHost(manifestUrl) }

    LaunchedEffect(manifestUrl, retryNonce) {
        previewState = DeepLinkManifestPreviewState.Loading
        val result = addonClient.fetchManifest(manifestUrl)
        previewState = result.fold(
            onSuccess = { (normalized, manifest) ->
                DeepLinkManifestPreviewState.Ready(normalized, manifest)
            },
            onFailure = { err ->
                DeepLinkManifestPreviewState.Error(
                    err.localizedMessage ?: "Could not load this add-on's manifest."
                )
            }
        )
    }

    LaunchedEffect(previewState) {
        if (previewState is DeepLinkManifestPreviewState.Ready) {
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ObsidianBackground,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .padding(20.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .testTag("stremio_deeplink_install_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = CinemaCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = CinemaCyan,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.stremio_deeplink_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = safeHost,
                            style = MaterialTheme.typography.bodySmall,
                            color = CinemaCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when (val state = previewState) {
                    is DeepLinkManifestPreviewState.Loading -> {
                        Surface(
                            color = SlateSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = CinemaCyan,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                                Text(
                                    text = stringResource(R.string.stremio_deeplink_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("deeplink_install_cancel_button")
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    }

                    is DeepLinkManifestPreviewState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.stremio_deeplink_error_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("deeplink_install_cancel_button")
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = { retryNonce += 1 },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaCyan,
                                    contentColor = Color(0xFF06131F)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("deeplink_install_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    is DeepLinkManifestPreviewState.Ready -> {
                        val manifest = state.manifest
                        val normalizedUrl = state.normalizedManifestUrl
                        val alreadyInstalled = remember(existingAddons, manifest.id, normalizedUrl) {
                            existingAddons.any {
                                it.addonKey.equals(manifest.id, ignoreCase = true) ||
                                    StremioAddonClient.normalizeManifestUrl(it.manifestUrl)
                                        .equals(normalizedUrl, ignoreCase = true)
                            }
                        }
                        val resourceLabels = remember(manifest) {
                            manifest.extractedResourceNames().map { res ->
                                when (res.lowercase()) {
                                    "stream" -> "Streams"
                                    "catalog" -> "Catalogs"
                                    "subtitles" -> "Subtitles"
                                    "meta" -> "Metadata"
                                    else -> res.replaceFirstChar { it.uppercase() }
                                }
                            }.distinct()
                        }

                        Surface(
                            color = SlateSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (!manifest.logo.isNullOrBlank()) {
                                        AsyncImage(
                                            model = manifest.logo,
                                            contentDescription = manifest.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    } else {
                                        Surface(
                                            color = SlateSurfaceVariant,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Extension,
                                                    contentDescription = null,
                                                    tint = CinemaCyan,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = manifest.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (manifest.version.isNotBlank()) {
                                            Text(
                                                text = "v${manifest.version} • ${manifest.id}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                if (manifest.description.isNotBlank()) {
                                    Text(
                                        text = manifest.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (resourceLabels.isNotEmpty() || manifest.types.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        resourceLabels.forEach { label ->
                                            Surface(
                                                color = CinemaCyan.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CinemaCyan,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        manifest.types.take(4).forEach { mediaType ->
                                            Surface(
                                                color = SlateSurfaceVariant,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = mediaType.replaceFirstChar { it.uppercase() },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (alreadyInstalled) {
                            Surface(
                                color = CinemaCyan.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.stremio_deeplink_already_installed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        if (allProfiles.size > 1) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Available to Profiles",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedProfileIds.isEmpty(),
                                        onClick = { selectedProfileIds = emptySet() },
                                        label = { Text("All Profiles") }
                                    )
                                    allProfiles.forEach { profile ->
                                        val isSelected = selectedProfileIds.contains(profile.id)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                selectedProfileIds = if (isSelected) {
                                                    selectedProfileIds - profile.id
                                                } else {
                                                    selectedProfileIds + profile.id
                                                }
                                            },
                                            label = { Text(profile.name) }
                                        )
                                    }
                                }
                            }
                        }

                        if (!isLocalMode) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.stremio_deeplink_sync_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldSuccess
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("deeplink_install_cancel_button")
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = {
                                    onConfirmInstall(
                                        normalizedUrl,
                                        manifest,
                                        selectedProfileIds.toList(),
                                        ADDON_PLACEMENT_HOME
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaCyan,
                                    contentColor = Color(0xFF06131F)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .focusRequester(primaryFocusRequester)
                                    .testTag("deeplink_install_confirm_button")
                            ) {
                                Text(
                                    text = if (alreadyInstalled) {
                                        stringResource(R.string.stremio_deeplink_update_button)
                                    } else {
                                        stringResource(R.string.stremio_deeplink_install_button)
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
