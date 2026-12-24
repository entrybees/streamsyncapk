package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.SlateSurface
import com.example.update.ApkDownloadState
import com.example.update.GitHubReleaseInfo
import com.example.update.GitHubUpdateChecker
import com.example.update.GitHubUpdateUiState
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitHubUpdateBanner(
    state: GitHubUpdateUiState,
    dismissed: Boolean,
    onOpenDownload: (GitHubReleaseInfo) -> Unit,
    onShowDetails: () -> Unit,
    onDismiss: () -> Unit,
    downloadState: ApkDownloadState = ApkDownloadState.Idle,
    modifier: Modifier = Modifier
) {
    val available = state as? GitHubUpdateUiState.UpdateAvailable
    val visible = !dismissed && available != null

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val release = available?.release ?: return@AnimatedVisibility
        val apkSizeLabel = GitHubUpdateChecker.formatFileSize(release.apkSizeBytes)
        val previewNotes = release.releaseNotes
            .lineSequence()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("#").trim() }
            .firstOrNull { it.isNotBlank() }

        val isDownloading = downloadState is ApkDownloadState.Downloading
        val bannerSubtitle = when (downloadState) {
            is ApkDownloadState.Downloading -> {
                val pct = downloadState.progressFraction?.let { "${(it * 100f).roundToInt()}%" } ?: "..."
                "Downloading update inside StreamSync ($pct)..."
            }
            is ApkDownloadState.ReadyToInstall -> "Update downloaded and ready to install!"
            is ApkDownloadState.NeedsInstallPermission -> "Allow StreamSync to install updates in Settings, then tap Install."
            else -> buildString {
                if (!previewNotes.isNullOrBlank()) {
                    append(previewNotes)
                } else if (!release.apkAssetName.isNullOrBlank()) {
                    append(release.apkAssetName)
                    if (!apkSizeLabel.isNullOrBlank()) {
                        append(" • $apkSizeLabel")
                    }
                } else {
                    append("A newer StreamSync Sideload release is ready on GitHub.")
                }
            }
        }

        Surface(
            color = SlateSurface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.25.dp, CinemaCyan.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("github_update_banner")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = CinemaCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Update Available: ${release.displayVersion}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = bannerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TvActionPill(
                            text = if (isDownloading) "Downloading..." else stringResource(R.string.github_update_open_button),
                            icon = Icons.Default.Download,
                            primary = true,
                            accentColor = CinemaCyan,
                            onClick = { onOpenDownload(release) },
                            modifier = Modifier.testTag("github_update_open_button")
                        )
                        TvActionPill(
                            text = stringResource(R.string.github_update_details_button),
                            icon = Icons.Default.Description,
                            onClick = onShowDetails,
                            modifier = Modifier.testTag("github_update_details_button")
                        )
                        TvActionPill(
                            text = stringResource(R.string.github_update_later_button),
                            icon = Icons.Default.Close,
                            onClick = onDismiss,
                            modifier = Modifier.testTag("github_update_dismiss_button")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitHubUpdateDialog(
    release: GitHubReleaseInfo,
    onOpenDownload: (GitHubReleaseInfo) -> Unit,
    onDismiss: () -> Unit,
    downloadState: ApkDownloadState = ApkDownloadState.Idle,
    onInstallReadyApk: (File) -> Unit = {},
    onOpenInstallSettings: () -> Unit = {},
    onCancelDownload: () -> Unit = {}
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    val primaryFocusRequester = remember { FocusRequester() }
    val apkSizeLabel = GitHubUpdateChecker.formatFileSize(release.apkSizeBytes)

    LaunchedEffect(isTv, downloadState::class) {
        if (isTv) {
            delay(80L)
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    Dialog(
        onDismissRequest = {
            if (downloadState !is ApkDownloadState.Downloading) {
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 580.dp)
                .testTag("github_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = CinemaCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = CinemaCyan,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "StreamSync Update Available",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "New: ${release.displayVersion}  •  Installed: v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CinemaCyan
                        )
                    }
                }

                if (!release.apkAssetName.isNullOrBlank()) {
                    Surface(
                        color = Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = buildString {
                                append("APK: ${release.apkAssetName}")
                                if (!apkSizeLabel.isNullOrBlank()) {
                                    append(" ($apkSizeLabel)")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Live Download / Permission / Ready Status Panel
                when (downloadState) {
                    is ApkDownloadState.Downloading -> {
                        val fraction = downloadState.progressFraction
                        val downloadedLabel = GitHubUpdateChecker.formatFileSize(downloadState.bytesDownloaded) ?: "0 KB"
                        val totalLabel = GitHubUpdateChecker.formatFileSize(downloadState.totalBytes)
                        Surface(
                            color = CinemaCyan.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.40f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_update_download_progress")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Downloading update...",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    Text(
                                        text = buildString {
                                            append(downloadedLabel)
                                            if (!totalLabel.isNullOrBlank()) append(" / $totalLabel")
                                            if (fraction != null) append(" (${(fraction * 100f).roundToInt()}%)")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CinemaCyan
                                    )
                                }
                                if (fraction != null) {
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        color = CinemaCyan,
                                        trackColor = Color.White.copy(alpha = 0.15f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = CinemaCyan,
                                        trackColor = Color.White.copy(alpha = 0.15f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                }
                            }
                        }
                    }

                    is ApkDownloadState.NeedsInstallPermission -> {
                        Surface(
                            color = BroadcastAmber.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BroadcastAmber.copy(alpha = 0.50f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_update_permission_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = BroadcastAmber,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "One-Time Fire TV / Android Permission Needed",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (downloadState.apkFile != null) {
                                            "The update is already downloaded! Tap Allow Unknown Apps below, turn StreamSync ON, then reopen StreamSync and tap Install Update Now."
                                        } else {
                                            "Before downloading, allow StreamSync to install updates once. Tap Allow Unknown Apps below, turn StreamSync ON, then reopen StreamSync and tap Download & Install."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }
                    }

                    is ApkDownloadState.ReadyToInstall -> {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.50f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_update_ready_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Update downloaded! Tap Install Update Now if the Android / Fire TV install prompt did not appear automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }

                    is ApkDownloadState.Error -> {
                        Surface(
                            color = colors.errorContainer.copy(alpha = 0.30f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.50f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_update_error_card")
                        ) {
                            Text(
                                text = downloadState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    ApkDownloadState.Idle -> Unit
                }

                // Release notes
                Surface(
                    color = Color(0xFF0A0D14),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp, max = 180.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = release.releaseName.ifBlank { "What's New" },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Text(
                            text = release.releaseNotes.ifBlank {
                                "Includes the latest StreamSync Sideload improvements and fixes."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (downloadState) {
                        is ApkDownloadState.Downloading -> {
                            TvActionPill(
                                text = "Cancel Download",
                                icon = Icons.Default.Close,
                                primary = false,
                                onClick = onCancelDownload,
                                modifier = Modifier
                                    .focusRequester(primaryFocusRequester)
                                    .testTag("github_update_cancel_download_button")
                            )
                        }

                        is ApkDownloadState.NeedsInstallPermission -> {
                            TvActionPill(
                                text = "Allow Unknown Apps",
                                icon = Icons.Default.Security,
                                primary = true,
                                accentColor = BroadcastAmber,
                                onClick = onOpenInstallSettings,
                                modifier = Modifier
                                    .focusRequester(primaryFocusRequester)
                                    .testTag("github_update_allow_unknown_apps_button")
                            )
                            val readyFile = downloadState.apkFile
                            TvActionPill(
                                text = if (readyFile != null) "Install Update Now" else "Continue Download",
                                icon = if (readyFile != null) Icons.Default.InstallMobile else Icons.Default.Download,
                                primary = true,
                                accentColor = EmeraldSuccess,
                                onClick = {
                                    if (readyFile != null) {
                                        onInstallReadyApk(readyFile)
                                    } else {
                                        onOpenDownload(release)
                                    }
                                },
                                modifier = Modifier.testTag("github_update_install_now_button")
                            )
                            TvActionPill(
                                text = stringResource(R.string.github_update_later_button),
                                icon = Icons.Default.Close,
                                onClick = onDismiss,
                                modifier = Modifier.testTag("github_update_dialog_dismiss_button")
                            )
                        }

                        is ApkDownloadState.ReadyToInstall -> {
                            TvActionPill(
                                text = "Install Update Now",
                                icon = Icons.Default.InstallMobile,
                                primary = true,
                                accentColor = EmeraldSuccess,
                                onClick = { onInstallReadyApk(downloadState.apkFile) },
                                modifier = Modifier
                                    .focusRequester(primaryFocusRequester)
                                    .testTag("github_update_install_now_button")
                            )
                            TvActionPill(
                                text = stringResource(R.string.github_update_later_button),
                                icon = Icons.Default.Close,
                                onClick = onDismiss,
                                modifier = Modifier.testTag("github_update_dialog_dismiss_button")
                            )
                        }

                        is ApkDownloadState.Error -> {
                            TvActionPill(
                                text = "Retry Download",
                                icon = Icons.Default.Refresh,
                                primary = true,
                                accentColor = CinemaCyan,
                                onClick = { onOpenDownload(release) },
                                modifier = Modifier
                                    .focusRequester(primaryFocusRequester)
                                    .testTag("github_update_dialog_open_button")
                            )
                            TvActionPill(
                                text = stringResource(R.string.github_update_later_button),
                                icon = Icons.Default.Close,
                                onClick = onDismiss,
                                modifier = Modifier.testTag("github_update_dialog_dismiss_button")
                            )
                        }

                        ApkDownloadState.Idle -> {
                            TvActionPill(
                                text = stringResource(R.string.github_update_open_button),
                                icon = Icons.Default.Download,
                                primary = true,
                                accentColor = CinemaCyan,
                                onClick = { onOpenDownload(release) },
                                modifier = Modifier
                                    .focusRequester(primaryFocusRequester)
                                    .testTag("github_update_dialog_open_button")
                            )
                            TvActionPill(
                                text = stringResource(R.string.github_update_later_button),
                                icon = Icons.Default.Close,
                                onClick = onDismiss,
                                modifier = Modifier.testTag("github_update_dialog_dismiss_button")
                            )
                        }
                    }
                }
            }
        }
    }
}
