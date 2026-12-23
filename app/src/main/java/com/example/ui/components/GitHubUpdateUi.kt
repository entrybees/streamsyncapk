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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.SlateSurface
import com.example.update.GitHubReleaseInfo
import com.example.update.GitHubUpdateChecker
import com.example.update.GitHubUpdateUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitHubUpdateBanner(
    state: GitHubUpdateUiState,
    dismissed: Boolean,
    onOpenDownload: (GitHubReleaseInfo) -> Unit,
    onShowDetails: () -> Unit,
    onDismiss: () -> Unit,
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
                                text = buildString {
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
                                },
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
                            text = stringResource(R.string.github_update_open_button),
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
    onDismiss: () -> Unit
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    val openFocusRequester = remember { FocusRequester() }
    val apkSizeLabel = GitHubUpdateChecker.formatFileSize(release.apkSizeBytes)

    LaunchedEffect(isTv) {
        if (isTv) {
            delay(80L)
            runCatching { openFocusRequester.requestFocus() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .testTag("github_update_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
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

                Surface(
                    color = Color(0xFF0A0D14),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp, max = 220.dp)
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
                    TvActionPill(
                        text = stringResource(R.string.github_update_open_button),
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        primary = true,
                        accentColor = CinemaCyan,
                        onClick = { onOpenDownload(release) },
                        modifier = Modifier
                            .focusRequester(openFocusRequester)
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
