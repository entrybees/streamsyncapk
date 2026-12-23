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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioFormatPreference
import com.example.data.model.AutoPlayConfig
import com.example.data.model.AutoPlayLanguageCatalog
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.RemuxPolicy
import com.example.data.model.ResolutionCap
import com.example.data.model.SubtitleMode
import com.example.data.model.UnknownLanguagePolicy
import com.example.data.model.VideoFormatPreference
import com.example.data.model.autoPlayLanguageLabel
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFilterChip
import com.example.ui.playback.NetworkSpeedEstimator
import com.example.ui.playback.SpeedTestResult
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SmartAutoPlaySettingsPanel(
    devices: List<DevicePlaybackProfile>,
    currentDeviceId: String,
    activeDeviceProfile: DevicePlaybackProfile,
    accountDefaults: AutoPlayConfig,
    linkSpeedHintMbps: Double,
    editTarget: AutoPlayEditTarget,
    onSelectEditTarget: (AutoPlayEditTarget) -> Unit,
    onUpdateTargetConfig: (AutoPlayConfig) -> Unit,
    onResetThisDeviceToDefaults: () -> Unit,
    isRunningSpeedTest: Boolean,
    lastSpeedTestResult: SpeedTestResult?,
    onRunSpeedTest: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var showAdvanced by remember { mutableStateOf(false) }

    val targetDevice: DevicePlaybackProfile? = remember(editTarget, devices, activeDeviceProfile, currentDeviceId) {
        when (editTarget) {
            AutoPlayEditTarget.AccountDefaults -> null
            is AutoPlayEditTarget.Device -> {
                devices.firstOrNull { it.deviceId == editTarget.deviceId }
                    ?: activeDeviceProfile.takeIf { it.deviceId == editTarget.deviceId }
                    ?: activeDeviceProfile
            }
        }
    }
    val editingConfig = targetDevice?.config ?: accountDefaults
    val isEditingThisDevice = targetDevice?.deviceId == currentDeviceId
    val isEditingDefaults = editTarget is AutoPlayEditTarget.AccountDefaults

    val scopeTitle = when {
        isEditingDefaults -> "Editing: Account Defaults (New Devices Only)"
        isEditingThisDevice -> "Editing: ${targetDevice?.displayName ?: "This Device"} (This Device)"
        else -> "Editing: ${targetDevice?.displayName ?: "Remote Device"} (Remote Device)"
    }
    val scopeAccent = when {
        isEditingDefaults -> BroadcastAmber
        isEditingThisDevice -> EmeraldSuccess
        else -> CinemaCyan
    }

    val allDevicesForSwitcher = remember(devices, activeDeviceProfile, currentDeviceId) {
        if (devices.any { it.deviceId == currentDeviceId }) devices
        else listOf(activeDeviceProfile) + devices
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.testTag("smart_autoplay_settings_panel")
    ) {
        // Persistent Editing Scope Banner (prevents accidentally modifying another TV)
        Surface(
            color = scopeAccent.copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.2.dp, scopeAccent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("autoplay_editing_scope_banner")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = scopeTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = scopeAccent
                )
                Text(
                    text = if (isEditingDefaults) {
                        "Changes here apply to newly added devices only. Your existing TVs and phones keep their own settings."
                    } else {
                        "Playback settings below apply ONLY to this device. Your Library, watch progress, and Live TV stay synced across all devices."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allDevicesForSwitcher.forEach { dev ->
                        val isMe = dev.deviceId == currentDeviceId
                        val selected = editTarget is AutoPlayEditTarget.Device && editTarget.deviceId == dev.deviceId
                        TvFilterChip(
                            label = if (isMe) "${dev.displayName} (This)" else dev.displayName,
                            selected = selected,
                            onClick = { onSelectEditTarget(AutoPlayEditTarget.Device(dev.deviceId)) },
                            modifier = Modifier.testTag("scope_chip_${dev.deviceId}")
                        )
                    }
                    TvFilterChip(
                        label = "Account Defaults",
                        selected = isEditingDefaults,
                        onClick = { onSelectEditTarget(AutoPlayEditTarget.AccountDefaults) },
                        modifier = Modifier.testTag("scope_chip_account_defaults")
                    )
                }
            }
        }

        // SECTION 1: AUTOPLAY
        AutoPlaySectionCard(
            title = "1. AutoPlay",
            description = "Automatically pick and start the best eligible Real-Debrid / Stremio stream with instant playback."
        ) {
            AutoPlaySwitchRow(
                title = "Enable Smart AutoPlay",
                description = "Start playback immediately when pressing Play or choosing an episode. Manual stream selection remains available.",
                checked = editingConfig.autoPlayEnabled,
                onToggle = { onUpdateTargetConfig(editingConfig.copy(autoPlayEnabled = it)) },
                testTag = "autoplay_master_toggle"
            )
            AutoPlaySwitchRow(
                title = "Automatic Fallback on Error or Buffering",
                description = "Try the next eligible ranked stream automatically if playback fails, buffers continuously, or contains only excluded audio.",
                checked = editingConfig.autoFallbackEnabled,
                onToggle = { onUpdateTargetConfig(editingConfig.copy(autoFallbackEnabled = it)) },
                testTag = "autoplay_fallback_toggle"
            )
        }

        // SECTION 2: VIDEO QUALITY
        AutoPlaySectionCard(
            title = "2. Video Quality",
            description = "Match streams to this device's real display, HDR, Dolby Vision, and hardware decoder capabilities."
        ) {
            if (targetDevice != null) {
                val hwBadges = remember(targetDevice.hardwareSummary) { targetDevice.hardwareSummary.summaryBadges() }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    hwBadges.forEach { badge ->
                        DeviceMetaBadge(
                            text = badge,
                            accent = if (badge.startsWith("Dolby") || badge.startsWith("HDR")) BroadcastAmber else CinemaCyan
                        )
                    }
                }
            }

            Text(
                text = "Maximum Resolution",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResolutionCap.entries.forEach { cap ->
                    TvFilterChip(
                        label = cap.label,
                        selected = editingConfig.maxResolution == cap.name,
                        onClick = { onUpdateTargetConfig(editingConfig.copy(maxResolution = cap.name)) },
                        modifier = Modifier.testTag("res_cap_${cap.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Video Format Priority (top = preferred when compatible)",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            PriorityReorderList(
                items = editingConfig.videoFormatPriority,
                labelOf = { VideoFormatPreference.fromNameOrNull(it)?.label ?: it },
                tagPrefix = "video_priority",
                onReorder = { reordered ->
                    onUpdateTargetConfig(editingConfig.copy(videoFormatPriority = reordered))
                }
            )
        }

        // SECTION 3: NETWORK & FILE SIZE
        AutoPlaySectionCard(
            title = "3. Network & File Size",
            description = "Hard file-size caps are never overridden by resolution or audio quality. Bitrate is checked against sustainable speed."
        ) {
            if (isEditingThisDevice) {
                val effectiveSustainable = remember(
                    activeDeviceProfile.measuredSpeedMbps,
                    linkSpeedHintMbps,
                    editingConfig
                ) {
                    NetworkSpeedEstimator.computeEffectiveSustainableMbps(
                        measuredSpeedMbps = activeDeviceProfile.measuredSpeedMbps,
                        linkSpeedHintMbps = linkSpeedHintMbps,
                        config = editingConfig
                    )
                }
                Surface(
                    color = colors.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (activeDeviceProfile.measuredSpeedMbps > 0.0) {
                                        String.format(
                                            Locale.US,
                                            "Measured: %.1f Mbps  •  Safe Budget: %.1f Mbps",
                                            activeDeviceProfile.measuredSpeedMbps,
                                            effectiveSustainable
                                        )
                                    } else if (effectiveSustainable > 0.0) {
                                        String.format(
                                            Locale.US,
                                            "Estimated Link Budget: %.0f Mbps (run test for accuracy)",
                                            effectiveSustainable
                                        )
                                    } else {
                                        "Speed not measured yet — auto-measured on launch or tap Run Speed Test"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                                if (lastSpeedTestResult != null) {
                                    Text(
                                        text = lastSpeedTestResult.errorMessage
                                            ?: String.format(
                                                Locale.US,
                                                "Last test (%s): %.1f Mbps • %d ms latency",
                                                lastSpeedTestResult.sourceLabel,
                                                lastSpeedTestResult.measuredMbps,
                                                lastSpeedTestResult.latencyMs
                                            ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (lastSpeedTestResult.errorMessage != null) CrimsonError else EmeraldSuccess
                                    )
                                }
                            }
                            if (isRunningSpeedTest) {
                                CircularProgressIndicator(
                                    color = colors.primary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        TvActionPill(
                            text = if (isRunningSpeedTest) "Testing Connection..." else "Run Speed Test",
                            icon = Icons.Default.Speed,
                            primary = true,
                            enabled = !isRunningSpeedTest,
                            onClick = onRunSpeedTest,
                            modifier = Modifier.testTag("autoplay_run_speed_test_button")
                        )
                    }
                }
            }

            // Movie File Size Limit
            SizeLimitSelector(
                title = "Maximum Movie File Size (Hard Limit)",
                currentGb = editingConfig.maxMovieSizeGb,
                presets = listOf(5.0, 10.0, 15.0, 25.0, 40.0, 60.0, 0.0),
                stepGb = 1.0,
                maxGb = 500.0,
                tagPrefix = "movie_size",
                onChange = { onUpdateTargetConfig(editingConfig.copy(maxMovieSizeGb = it)) }
            )

            // Episode File Size Limit
            SizeLimitSelector(
                title = "Maximum TV Episode File Size (Hard Limit)",
                currentGb = editingConfig.maxEpisodeSizeGb,
                presets = listOf(1.5, 3.0, 5.0, 8.0, 15.0, 0.0),
                stepGb = 0.5,
                maxGb = 200.0,
                tagPrefix = "episode_size",
                onChange = { onUpdateTargetConfig(editingConfig.copy(maxEpisodeSizeGb = it)) }
            )
        }

        // SECTION 4: AUDIO QUALITY
        AutoPlaySectionCard(
            title = "4. Audio Quality",
            description = "Prefer audio formats supported by this TV, soundbar, or AVR. Unsupported lossless tracks are avoided automatically."
        ) {
            PriorityReorderList(
                items = editingConfig.audioFormatPriority,
                labelOf = { AudioFormatPreference.fromNameOrNull(it)?.label ?: it },
                tagPrefix = "audio_priority",
                onReorder = { reordered ->
                    onUpdateTargetConfig(editingConfig.copy(audioFormatPriority = reordered))
                }
            )
        }

        // SECTION 5: AUDIO LANGUAGE
        AutoPlaySectionCard(
            title = "5. Audio Language",
            description = "Choose preferred spoken audio languages and hard-exclude unwanted dubs (for example, Russian)."
        ) {
            Text(
                text = "Preferred Audio Languages (in order: ${editingConfig.preferredAudioLanguages.joinToString(" → ") { autoPlayLanguageLabel(it) }})",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutoPlayLanguageCatalog.take(12).forEach { lang ->
                    val selected = lang.code in editingConfig.preferredAudioLanguages
                    TvFilterChip(
                        label = lang.label,
                        selected = selected,
                        onClick = {
                            val next = if (selected) {
                                (editingConfig.preferredAudioLanguages - lang.code).ifEmpty { listOf("en") }
                            } else {
                                editingConfig.preferredAudioLanguages + lang.code
                            }
                            onUpdateTargetConfig(
                                editingConfig.copy(
                                    preferredAudioLanguages = next,
                                    excludedAudioLanguages = editingConfig.excludedAudioLanguages - lang.code
                                )
                            )
                        },
                        modifier = Modifier.testTag("preferred_lang_${lang.code}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Excluded Audio Languages (Hard Block)",
                style = MaterialTheme.typography.labelLarge,
                color = BroadcastAmber
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val commonExcludeCodes = listOf("ru", "es", "fr", "de", "it", "pt", "pl", "tr", "uk", "hi", "ja", "ko", "zh")
                commonExcludeCodes.forEach { code ->
                    val excluded = code in editingConfig.excludedAudioLanguages
                    TvFilterChip(
                        label = if (excluded) "✕ ${autoPlayLanguageLabel(code)}" else autoPlayLanguageLabel(code),
                        selected = excluded,
                        onClick = {
                            val next = if (excluded) {
                                editingConfig.excludedAudioLanguages - code
                            } else {
                                editingConfig.excludedAudioLanguages + code
                            }
                            onUpdateTargetConfig(
                                editingConfig.copy(
                                    excludedAudioLanguages = next,
                                    preferredAudioLanguages = (editingConfig.preferredAudioLanguages - code).ifEmpty { listOf("en") }
                                )
                            )
                        },
                        modifier = Modifier.testTag("excluded_lang_$code")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Unknown Audio Language Handling",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnknownLanguagePolicy.entries.forEach { policy ->
                    TvFilterChip(
                        label = policy.label,
                        selected = editingConfig.unknownAudioLanguagePolicy == policy.name,
                        onClick = {
                            onUpdateTargetConfig(editingConfig.copy(unknownAudioLanguagePolicy = policy.name))
                        },
                        modifier = Modifier.testTag("unknown_lang_${policy.name.lowercase()}")
                    )
                }
            }
        }

        // SECTION 6: SUBTITLES (INDEPENDENT OF AUDIO)
        AutoPlaySectionCard(
            title = "6. Subtitles",
            description = "Subtitle preferences are controlled independently from audio language selection."
        ) {
            Text(
                text = "Subtitle Mode",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubtitleMode.entries.forEach { mode ->
                    TvFilterChip(
                        label = mode.label,
                        selected = editingConfig.subtitleMode == mode.name,
                        onClick = { onUpdateTargetConfig(editingConfig.copy(subtitleMode = mode.name)) },
                        modifier = Modifier.testTag("subtitle_mode_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Preferred Subtitle Language",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutoPlayLanguageCatalog.take(10).forEach { lang ->
                    TvFilterChip(
                        label = lang.label,
                        selected = editingConfig.preferredSubtitleLanguage == lang.code,
                        onClick = { onUpdateTargetConfig(editingConfig.copy(preferredSubtitleLanguage = lang.code)) },
                        modifier = Modifier.testTag("subtitle_lang_${lang.code}")
                    )
                }
            }

            AutoPlaySwitchRow(
                title = "Prefer Subtitles Matching Active Audio",
                description = "Optional: match subtitle language to the playing audio track when available.",
                checked = editingConfig.preferSubtitlesMatchingAudio,
                onToggle = { onUpdateTargetConfig(editingConfig.copy(preferSubtitlesMatchingAudio = it)) },
                testTag = "autoplay_subs_match_audio_toggle"
            )
        }

        // SECTION 7: REMUX PREFERENCES
        AutoPlaySectionCard(
            title = "7. Remux Preferences",
            description = "Remux streams are evaluated against your file-size limits, network speed, and device capabilities."
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RemuxPolicy.entries.forEach { policy ->
                    TvFilterChip(
                        label = policy.label,
                        selected = editingConfig.remuxPolicy == policy.name,
                        onClick = { onUpdateTargetConfig(editingConfig.copy(remuxPolicy = policy.name)) },
                        modifier = Modifier.testTag("remux_policy_${policy.name.lowercase()}")
                    )
                }
            }
            Text(
                text = RemuxPolicy.fromName(editingConfig.remuxPolicy).description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }

        // EXPANDABLE ADVANCED CONTROLS
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TvActionPill(
                    text = if (showAdvanced) "Hide Advanced Network & Fallback Controls" else "Show Advanced Network & Fallback Controls",
                    icon = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.testTag("autoplay_advanced_toggle")
                )

                if (showAdvanced) {
                    Text(
                        text = "Manual Bandwidth Cap",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0.0 to "Auto", 25.0 to "25 Mbps", 50.0 to "50 Mbps", 100.0 to "100 Mbps", 200.0 to "200 Mbps")
                            .forEach { (mbps, label) ->
                                TvFilterChip(
                                    label = label,
                                    selected = editingConfig.networkBandwidthCapMbps == mbps,
                                    onClick = { onUpdateTargetConfig(editingConfig.copy(networkBandwidthCapMbps = mbps)) },
                                    modifier = Modifier.testTag("bw_cap_${mbps.toInt()}")
                                )
                            }
                    }

                    Text(
                        text = "Network Safety Margin (conservative reserve)",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 25, 35, 45).forEach { pct ->
                            TvFilterChip(
                                label = "$pct%",
                                selected = editingConfig.networkSafetyMarginPercent == pct,
                                onClick = { onUpdateTargetConfig(editingConfig.copy(networkSafetyMarginPercent = pct)) },
                                modifier = Modifier.testTag("safety_margin_$pct")
                            )
                        }
                    }

                    Text(
                        text = "Bitrate Spike Headroom Multiplier",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1.2, 1.35, 1.5, 1.75).forEach { mult ->
                            TvFilterChip(
                                label = "${mult}x",
                                selected = editingConfig.bitrateHeadroomMultiplier == mult,
                                onClick = { onUpdateTargetConfig(editingConfig.copy(bitrateHeadroomMultiplier = mult)) },
                                modifier = Modifier.testTag("headroom_${(mult * 100).toInt()}")
                            )
                        }
                    }

                    Text(
                        text = "Sustained Buffering Fallback Timer",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(8, 12, 18, 25).forEach { sec ->
                            TvFilterChip(
                                label = "${sec}s",
                                selected = editingConfig.sustainedBufferingFallbackSec == sec,
                                onClick = { onUpdateTargetConfig(editingConfig.copy(sustainedBufferingFallbackSec = sec)) },
                                modifier = Modifier.testTag("buffer_fallback_${sec}s")
                            )
                        }
                    }

                    if (isEditingThisDevice) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TvActionPill(
                            text = "Reset This Device to Account Defaults",
                            icon = Icons.Default.RestartAlt,
                            accentColor = BroadcastAmber,
                            onClick = onResetThisDeviceToDefaults,
                            modifier = Modifier.testTag("autoplay_reset_this_device_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoPlaySectionCard(
    title: String,
    description: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

@Composable
private fun AutoPlaySwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    testTag: String
) {
    val colors = MaterialTheme.colorScheme
    TvActionPill(
        text = "${if (checked) "ON" else "OFF"} • $title",
        primary = checked,
        accentColor = if (checked) colors.primary else colors.onSurfaceVariant,
        onClick = { onToggle(!checked) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
    Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SizeLimitSelector(
    title: String,
    currentGb: Double,
    presets: List<Double>,
    stepGb: Double,
    maxGb: Double,
    tagPrefix: String,
    onChange: (Double) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            DeviceMetaBadge(
                text = formatLimitGb(currentGb),
                accent = if (currentGb > 0.0) CinemaCyan else BroadcastAmber
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { gb ->
                TvFilterChip(
                    label = formatLimitGb(gb),
                    selected = currentGb == gb,
                    onClick = { onChange(gb) },
                    modifier = Modifier.testTag("${tagPrefix}_preset_${(gb * 10).toInt()}")
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvActionPill(
                text = "-${formatLimitGb(stepGb)}",
                icon = Icons.Default.Remove,
                onClick = {
                    val next = (currentGb - stepGb).coerceAtLeast(0.0)
                    onChange(Math.round(next * 10.0) / 10.0)
                },
                modifier = Modifier.testTag("${tagPrefix}_decrease")
            )
            TvActionPill(
                text = "+${formatLimitGb(stepGb)}",
                icon = Icons.Default.Add,
                onClick = {
                    val base = if (currentGb <= 0.0) stepGb else currentGb + stepGb
                    val next = base.coerceAtMost(maxGb)
                    onChange(Math.round(next * 10.0) / 10.0)
                },
                modifier = Modifier.testTag("${tagPrefix}_increase")
            )
        }
    }
}

@Composable
private fun PriorityReorderList(
    items: List<String>,
    labelOf: (String) -> String,
    tagPrefix: String,
    onReorder: (List<String>) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { index, key ->
            Surface(
                color = colors.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (index == 0) colors.primary else colors.onSurfaceVariant
                    )
                    Text(
                        text = labelOf(key),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (index > 0) {
                                val mutable = items.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index - 1, item)
                                onReorder(mutable)
                            }
                        },
                        enabled = index > 0,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("${tagPrefix}_up_${key.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowUp,
                            contentDescription = "Move ${labelOf(key)} up",
                            tint = if (index > 0) Color.White else colors.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (index < items.lastIndex) {
                                val mutable = items.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index + 1, item)
                                onReorder(mutable)
                            }
                        },
                        enabled = index < items.lastIndex,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("${tagPrefix}_down_${key.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Move ${labelOf(key)} down",
                            tint = if (index < items.lastIndex) Color.White else colors.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }
    }
}
