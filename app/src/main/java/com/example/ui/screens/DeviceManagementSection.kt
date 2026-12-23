package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.RemuxPolicy
import com.example.data.model.ResolutionCap
import com.example.ui.components.TvActionPill
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import java.util.Locale

sealed interface AutoPlayEditTarget {
    data class Device(val deviceId: String) : AutoPlayEditTarget
    data object AccountDefaults : AutoPlayEditTarget
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeviceManagementSection(
    devices: List<DevicePlaybackProfile>,
    currentDeviceId: String,
    activeDeviceProfile: DevicePlaybackProfile,
    accountDefaults: AutoPlayConfig,
    editTarget: AutoPlayEditTarget,
    onSelectEditTarget: (AutoPlayEditTarget, Boolean) -> Unit,
    onRenameDevice: (deviceId: String, newName: String) -> Unit,
    onResetDeviceToDefaults: (DevicePlaybackProfile) -> Unit,
    onRemoveDevice: (deviceId: String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var renamingDevice by remember { mutableStateOf<DevicePlaybackProfile?>(null) }
    var renameText by remember { mutableStateOf("") }

    val displayDevices = remember(devices, activeDeviceProfile, currentDeviceId) {
        val merged = if (devices.any { it.deviceId == currentDeviceId }) {
            devices
        } else {
            listOf(activeDeviceProfile) + devices
        }
        merged.sortedWith(
            compareByDescending<DevicePlaybackProfile> { it.deviceId == currentDeviceId }
                .thenByDescending { it.lastActiveAtMs }
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.testTag("device_management_section")
    ) {
        // Account Defaults Card
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(
                width = if (editTarget is AutoPlayEditTarget.AccountDefaults) 1.5.dp else 1.dp,
                color = if (editTarget is AutoPlayEditTarget.AccountDefaults) {
                    BroadcastAmber
                } else {
                    Color.White.copy(alpha = 0.09f)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = BroadcastAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Account Defaults (New Devices Only)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "Seeds newly installed devices on this account. Changing Account Defaults never overwrites already-configured TVs or phones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DeviceMetaBadge(
                        text = if (accountDefaults.autoPlayEnabled) "AutoPlay On" else "AutoPlay Off",
                        accent = if (accountDefaults.autoPlayEnabled) EmeraldSuccess else colors.onSurfaceVariant
                    )
                    DeviceMetaBadge(
                        text = ResolutionCap.fromName(accountDefaults.maxResolution).label,
                        accent = CinemaCyan
                    )
                    DeviceMetaBadge(
                        text = "Movie ≤ ${formatLimitGb(accountDefaults.maxMovieSizeGb)}",
                        accent = Color.White.copy(alpha = 0.85f)
                    )
                    DeviceMetaBadge(
                        text = "Ep ≤ ${formatLimitGb(accountDefaults.maxEpisodeSizeGb)}",
                        accent = Color.White.copy(alpha = 0.85f)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionPill(
                        text = "Edit Account Defaults",
                        icon = Icons.Default.Settings,
                        primary = editTarget is AutoPlayEditTarget.AccountDefaults,
                        accentColor = BroadcastAmber,
                        onClick = { onSelectEditTarget(AutoPlayEditTarget.AccountDefaults, true) },
                        modifier = Modifier.testTag("edit_account_defaults_button")
                    )
                    TvActionPill(
                        text = "Reset This Device to Defaults",
                        icon = Icons.Default.RestartAlt,
                        accentColor = CinemaCyan,
                        onClick = { onResetDeviceToDefaults(activeDeviceProfile) },
                        modifier = Modifier.testTag("device_reset_to_defaults_button")
                    )
                }
            }
        }

        // Registered Devices List
        Text(
            text = "Registered Devices (${displayDevices.size})",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier.padding(top = 4.dp)
        )

        displayDevices.forEach { device ->
            val isThisDevice = device.deviceId == currentDeviceId
            val isEditingThis = editTarget is AutoPlayEditTarget.Device && editTarget.deviceId == device.deviceId
            val formIcon = when (device.formFactor) {
                DeviceFormFactor.TV -> Icons.Default.Tv
                DeviceFormFactor.TABLET -> Icons.Default.TabletAndroid
                DeviceFormFactor.PHONE -> Icons.Default.PhoneAndroid
            }

            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    width = if (isEditingThis) 1.5.dp else 1.dp,
                    color = when {
                        isEditingThis -> colors.primary
                        isThisDevice -> EmeraldSuccess.copy(alpha = 0.45f)
                        else -> Color.White.copy(alpha = 0.09f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_card_${device.deviceId}")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = (if (isThisDevice) EmeraldSuccess else colors.primary).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = formIcon,
                                contentDescription = device.formFactor.label,
                                tint = if (isThisDevice) EmeraldSuccess else colors.primary,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = device.displayName.ifBlank { "Unnamed Device" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isThisDevice) {
                                    DeviceMetaBadge(text = "This Device", accent = EmeraldSuccess)
                                }
                            }
                            Text(
                                text = buildString {
                                    append(device.formFactor.label)
                                    append("  •  ")
                                    append(
                                        if (device.measuredSpeedMbps > 0.0) {
                                            String.format(Locale.US, "%.0f Mbps measured", device.measuredSpeedMbps)
                                        } else {
                                            "Speed not measured yet"
                                        }
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }

                    // Hardware Capabilities Badges
                    val hwBadges = remember(device.hardwareSummary) { device.hardwareSummary.summaryBadges() }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        hwBadges.forEach { badge ->
                            DeviceMetaBadge(
                                text = badge,
                                accent = if (badge.startsWith("Dolby") || badge.startsWith("HDR")) {
                                    BroadcastAmber
                                } else {
                                    CinemaCyan
                                }
                            )
                        }
                    }

                    // Concise per-device policy summary
                    Text(
                        text = buildString {
                            append(if (device.config.autoPlayEnabled) "AutoPlay On" else "AutoPlay Off")
                            append(" • Max Movie: ${formatLimitGb(device.config.maxMovieSizeGb)}")
                            append(" • Max Ep: ${formatLimitGb(device.config.maxEpisodeSizeGb)}")
                            append(" • ${RemuxPolicy.fromName(device.config.remuxPolicy).label}")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.82f)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TvActionPill(
                            text = if (isEditingThis) "Editing AutoPlay" else "Edit AutoPlay Settings",
                            icon = Icons.Default.Speed,
                            primary = isThisDevice || isEditingThis,
                            onClick = { onSelectEditTarget(AutoPlayEditTarget.Device(device.deviceId), true) },
                            modifier = Modifier.testTag("edit_device_settings_${device.deviceId}")
                        )
                        TvActionPill(
                            text = "Rename",
                            icon = Icons.Default.Edit,
                            onClick = {
                                renamingDevice = device
                                renameText = device.displayName
                            },
                            modifier = Modifier.testTag("rename_device_${device.deviceId}")
                        )
                        if (!isThisDevice) {
                            TvActionPill(
                                text = "Remove",
                                icon = Icons.Default.Delete,
                                accentColor = CrimsonError,
                                onClick = { onRemoveDevice(device.deviceId) },
                                modifier = Modifier.testTag("remove_device_${device.deviceId}")
                            )
                        }
                    }

                    if (renamingDevice?.deviceId == device.deviceId) {
                        Surface(
                            color = colors.surfaceVariant.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Rename Device (keeps all playback settings intact)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                                OutlinedTextField(
                                    value = renameText,
                                    onValueChange = { renameText = it.take(50) },
                                    label = { Text("Device Name") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("rename_device_input")
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            val trimmed = renameText.trim()
                                            if (trimmed.isNotEmpty()) {
                                                onRenameDevice(device.deviceId, trimmed)
                                                renamingDevice = null
                                            }
                                        },
                                        modifier = Modifier.testTag("rename_device_confirm_button")
                                    ) {
                                        Text("Save Name")
                                    }
                                    OutlinedButton(
                                        onClick = { renamingDevice = null },
                                        modifier = Modifier.testTag("rename_device_cancel_button")
                                    ) {
                                        Text("Cancel")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeviceMetaBadge(
    text: String,
    accent: Color
) {
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.4f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

internal fun formatLimitGb(gb: Double): String = when {
    gb <= 0.0 -> "Unlimited"
    gb >= 10.0 && gb % 1.0 == 0.0 -> "${gb.toInt()} GB"
    else -> String.format(Locale.US, "%.1f GB", gb)
}
