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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.SlateSurface
import com.example.update.AppUpdateUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUpdateBanner(
    state: AppUpdateUiState,
    dismissed: Boolean,
    onStartUpdate: () -> Unit,
    onCompleteUpdate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = !dismissed && (
        state is AppUpdateUiState.Available ||
            state is AppUpdateUiState.Downloading ||
            state is AppUpdateUiState.Downloaded
        )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val isReady = state is AppUpdateUiState.Downloaded
        val accent = if (isReady) EmeraldSuccess else CinemaCyan

        Surface(
            color = SlateSurface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.25.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("app_update_banner")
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = when (state) {
                                is AppUpdateUiState.Downloaded -> Icons.Default.RestartAlt
                                is AppUpdateUiState.Downloading -> Icons.Default.Download
                                else -> Icons.Default.SystemUpdate
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = when (state) {
                                    is AppUpdateUiState.Available -> "New StreamSync update available"
                                    is AppUpdateUiState.Downloading -> {
                                        val pct = state.progressPercent
                                        if (pct != null) "Downloading update ($pct%)..." else "Downloading update..."
                                    }
                                    is AppUpdateUiState.Downloaded -> "Update ready to install"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = when (state) {
                                    is AppUpdateUiState.Available -> "Download from Google Play without leaving the app."
                                    is AppUpdateUiState.Downloading -> "You can keep browsing while Google Play downloads it."
                                    is AppUpdateUiState.Downloaded -> "Restart StreamSync to apply the latest version."
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (state) {
                            is AppUpdateUiState.Available -> {
                                TvActionPill(
                                    text = "Update Now",
                                    icon = Icons.Default.Download,
                                    primary = true,
                                    accentColor = CinemaCyan,
                                    onClick = onStartUpdate,
                                    modifier = Modifier.testTag("app_update_now_button")
                                )
                                TvActionPill(
                                    text = "Later",
                                    icon = Icons.Default.Close,
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("app_update_dismiss_button")
                                )
                            }
                            is AppUpdateUiState.Downloaded -> {
                                TvActionPill(
                                    text = "Restart to Install",
                                    icon = Icons.Default.RestartAlt,
                                    primary = true,
                                    accentColor = EmeraldSuccess,
                                    onClick = onCompleteUpdate,
                                    modifier = Modifier.testTag("app_update_restart_button")
                                )
                            }
                            else -> Unit
                        }
                    }
                }

                if (state is AppUpdateUiState.Downloading) {
                    val pct = state.progressPercent
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            color = CinemaCyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(
                            color = CinemaCyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
