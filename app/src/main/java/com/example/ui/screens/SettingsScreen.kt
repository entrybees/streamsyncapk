package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.diagnostics.CrashDiagnosticsStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.UserProfile
import com.example.data.settings.DolbyVisionMode
import com.example.data.settings.HeroSourceFilter
import com.example.data.settings.KaiAccentPreset
import com.example.data.settings.KaiSettings
import com.example.data.settings.KaiSettingsStore
import com.example.data.settings.KaiThemeMode
import com.example.data.settings.PlayerAspectMode
import com.example.data.settings.PosterSizeMode
import com.example.data.settings.SubtitleBgStyle
import com.example.data.settings.SubtitleColorPreset
import com.example.data.settings.SupportedLanguageOptions
import com.example.data.settings.SupportedSubtitleLanguageOptions
import com.example.ui.components.LocalIsTv
import com.example.ui.components.ProfileAvatarCircle
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFilterChip
import com.example.ui.components.TvFocusableContainer
import com.example.ui.playback.SpeedTestResult
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.update.AppUpdateUiState
import com.example.update.GitHubReleaseInfo
import com.example.update.GitHubUpdateChecker
import com.example.update.GitHubUpdateUiState
import com.example.update.UpdateConfig
import kotlinx.coroutines.delay

private enum class SettingsCategory(
    val label: String,
    val subtitle: String,
    val icon: ImageVector
) {
    SMART_AUTOPLAY("Smart AutoPlay", "Automatic stream selection & limits", Icons.Default.Bolt),
    DEVICES("Devices", "Per-device profiles & Account Defaults", Icons.Default.Devices),
    APPEARANCE("Appearance & OLED", "Pure black OLED, glass & accents", Icons.Default.Palette),
    HOME_NAV("Home & Hero", "Dynamic hero banner & sidebar", Icons.Default.Home),
    PLAYBACK("Playback", "Speed, Skip Intro, Up Next & HUD", Icons.Default.PlayCircle),
    AUDIO_SUBS("Audio & Subtitles", "Smart languages & subtitle styling", Icons.Default.ClosedCaption),
    ACCOUNT("Account & Sources", "Profile, Add-ons & defaults", Icons.Default.AccountCircle)
}

@Composable
fun SettingsScreen(
    activeProfile: UserProfile,
    settings: KaiSettings,
    settingsStore: KaiSettingsStore,
    isLocalMode: Boolean,
    onOpenSources: () -> Unit,
    onSwitchProfile: () -> Unit,
    onSignOut: () -> Unit,
    appUpdateState: AppUpdateUiState = AppUpdateUiState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onStartAppUpdate: () -> Unit = {},
    onCompleteAppUpdate: () -> Unit = {},
    onOpenPlayStore: () -> Unit = {},
    gitHubUpdateState: GitHubUpdateUiState = GitHubUpdateUiState.Idle,
    onCheckGitHubUpdates: () -> Unit = {},
    onOpenGitHubUpdate: (GitHubReleaseInfo) -> Unit = {},
    onShowGitHubUpdateDialog: () -> Unit = {},
    isGooglePlayServicesAvailable: Boolean = true,
    focusEntryNonce: Long = 0L,
    registeredDevices: List<DevicePlaybackProfile> = emptyList(),
    currentDeviceId: String = "dev_local_default",
    activeDeviceProfile: DevicePlaybackProfile = DevicePlaybackProfile(
        id = currentDeviceId,
        deviceId = currentDeviceId,
        displayName = "This Device"
    ),
    accountAutoPlayDefaults: AutoPlayConfig = AutoPlayConfig(),
    linkSpeedHintMbps: Double = 0.0,
    onUpdateDeviceProfile: (DevicePlaybackProfile) -> Unit = {},
    onSaveAccountAutoPlayDefaults: (AutoPlayConfig) -> Unit = {},
    onRenameDevice: (deviceId: String, newName: String) -> Unit = { _, _ -> },
    onResetDeviceToDefaults: (DevicePlaybackProfile) -> Unit = {},
    onRemoveDevice: (deviceId: String) -> Unit = {},
    isRunningSpeedTest: Boolean = false,
    lastSpeedTestResult: SpeedTestResult? = null,
    onRunSpeedTest: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    var selectedCategory by remember { mutableStateOf(SettingsCategory.SMART_AUTOPLAY) }
    var editTarget by remember(currentDeviceId) {
        mutableStateOf<AutoPlayEditTarget>(AutoPlayEditTarget.Device(currentDeviceId))
    }
    val detailListState = rememberLazyListState()
    val entryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(focusEntryNonce) {
        if (focusEntryNonce > 0L) {
            withFrameNanos { }
            runCatching { entryFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(selectedCategory) {
        detailListState.scrollToItem(0, 0)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen")
    ) {
        val useSplitLayout = isTv || maxWidth >= 760.dp
        val horizontalPad = if (isTv) 32.dp else 20.dp

        if (useSplitLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPad, vertical = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // LEFT CATEGORY RAIL (Stremio-Kai UI-driven settings style)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .width(276.dp)
                        .fillMaxHeight()
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "kai_settings_header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.settings_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White
                                    )
                                    Text(
                                        text = activeProfile.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        items(SettingsCategory.entries, key = { it.name }) { category ->
                            SettingsCategoryRow(
                                category = category,
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                modifier = if (selectedCategory == category) {
                                    Modifier.focusRequester(entryFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                        }
                    }
                }

                // RIGHT SETTINGS DETAIL PANEL
                LazyColumn(
                    state = detailListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "section_banner_${selectedCategory.name}") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = selectedCategory.label,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = selectedCategory.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    item(key = "section_content_${selectedCategory.name}") {
                        SettingsCategoryContent(
                            category = selectedCategory,
                            activeProfile = activeProfile,
                            settings = settings,
                            settingsStore = settingsStore,
                            isLocalMode = isLocalMode,
                            onOpenSources = onOpenSources,
                            onSwitchProfile = onSwitchProfile,
                            onSignOut = onSignOut,
                            appUpdateState = appUpdateState,
                            onCheckForUpdates = onCheckForUpdates,
                            onStartAppUpdate = onStartAppUpdate,
                            onCompleteAppUpdate = onCompleteAppUpdate,
                            onOpenPlayStore = onOpenPlayStore,
                            gitHubUpdateState = gitHubUpdateState,
                            onCheckGitHubUpdates = onCheckGitHubUpdates,
                            onOpenGitHubUpdate = onOpenGitHubUpdate,
                            onShowGitHubUpdateDialog = onShowGitHubUpdateDialog,
                            isGooglePlayServicesAvailable = isGooglePlayServicesAvailable,
                            registeredDevices = registeredDevices,
                            currentDeviceId = currentDeviceId,
                            activeDeviceProfile = activeDeviceProfile,
                            accountAutoPlayDefaults = accountAutoPlayDefaults,
                            linkSpeedHintMbps = linkSpeedHintMbps,
                            editTarget = editTarget,
                            onSelectEditTarget = { target, jumpToAutoPlay ->
                                editTarget = target
                                if (jumpToAutoPlay) {
                                    selectedCategory = SettingsCategory.SMART_AUTOPLAY
                                }
                            },
                            onUpdateDeviceProfile = onUpdateDeviceProfile,
                            onSaveAccountAutoPlayDefaults = onSaveAccountAutoPlayDefaults,
                            onRenameDevice = onRenameDevice,
                            onResetDeviceToDefaults = onResetDeviceToDefaults,
                            onRemoveDevice = onRemoveDevice,
                            isRunningSpeedTest = isRunningSpeedTest,
                            lastSpeedTestResult = lastSpeedTestResult,
                            onRunSpeedTest = onRunSpeedTest
                        )
                    }
                }
            }
        } else {
            // Mobile / Compact layout
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 14.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = horizontalPad)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SettingsCategory.entries, key = { it.name }) { category ->
                        TvFilterChip(
                            label = category.label,
                            selected = selectedCategory == category,
                            leadingIcon = category.icon,
                            onClick = { selectedCategory = category },
                            modifier = Modifier.testTag("settings_cat_${category.name.lowercase()}")
                        )
                    }
                }

                LazyColumn(
                    state = detailListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "mobile_section_${selectedCategory.name}") {
                        SettingsCategoryContent(
                            category = selectedCategory,
                            activeProfile = activeProfile,
                            settings = settings,
                            settingsStore = settingsStore,
                            isLocalMode = isLocalMode,
                            onOpenSources = onOpenSources,
                            onSwitchProfile = onSwitchProfile,
                            onSignOut = onSignOut,
                            appUpdateState = appUpdateState,
                            onCheckForUpdates = onCheckForUpdates,
                            onStartAppUpdate = onStartAppUpdate,
                            onCompleteAppUpdate = onCompleteAppUpdate,
                            onOpenPlayStore = onOpenPlayStore,
                            gitHubUpdateState = gitHubUpdateState,
                            onCheckGitHubUpdates = onCheckGitHubUpdates,
                            onOpenGitHubUpdate = onOpenGitHubUpdate,
                            onShowGitHubUpdateDialog = onShowGitHubUpdateDialog,
                            isGooglePlayServicesAvailable = isGooglePlayServicesAvailable,
                            registeredDevices = registeredDevices,
                            currentDeviceId = currentDeviceId,
                            activeDeviceProfile = activeDeviceProfile,
                            accountAutoPlayDefaults = accountAutoPlayDefaults,
                            linkSpeedHintMbps = linkSpeedHintMbps,
                            editTarget = editTarget,
                            onSelectEditTarget = { target, jumpToAutoPlay ->
                                editTarget = target
                                if (jumpToAutoPlay) {
                                    selectedCategory = SettingsCategory.SMART_AUTOPLAY
                                }
                            },
                            onUpdateDeviceProfile = onUpdateDeviceProfile,
                            onSaveAccountAutoPlayDefaults = onSaveAccountAutoPlayDefaults,
                            onRenameDevice = onRenameDevice,
                            onResetDeviceToDefaults = onResetDeviceToDefaults,
                            onRemoveDevice = onRemoveDevice,
                            isRunningSpeedTest = isRunningSpeedTest,
                            lastSpeedTestResult = lastSpeedTestResult,
                            onRunSpeedTest = onRunSpeedTest
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryRow(
    category: SettingsCategory,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    TvFocusableContainer(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        defaultContainerColor = if (selected) colors.primary.copy(alpha = 0.16f) else Color.Transparent,
        focusedContainerColor = colors.primary.copy(alpha = 0.28f),
        defaultBorderColor = if (selected) colors.primary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.06f),
        focusedBorderColor = colors.primary,
        focusedScale = 1.02f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_cat_${category.name.lowercase()}")
    ) { isFocused ->
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = if (isFocused || selected) colors.primary else Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = category.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFocused) Color.White.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsCategoryContent(
    category: SettingsCategory,
    activeProfile: UserProfile,
    settings: KaiSettings,
    settingsStore: KaiSettingsStore,
    isLocalMode: Boolean,
    onOpenSources: () -> Unit,
    onSwitchProfile: () -> Unit,
    onSignOut: () -> Unit,
    appUpdateState: AppUpdateUiState,
    onCheckForUpdates: () -> Unit,
    onStartAppUpdate: () -> Unit,
    onCompleteAppUpdate: () -> Unit,
    onOpenPlayStore: () -> Unit,
    gitHubUpdateState: GitHubUpdateUiState,
    onCheckGitHubUpdates: () -> Unit,
    onOpenGitHubUpdate: (GitHubReleaseInfo) -> Unit,
    onShowGitHubUpdateDialog: () -> Unit,
    isGooglePlayServicesAvailable: Boolean,
    registeredDevices: List<DevicePlaybackProfile>,
    currentDeviceId: String,
    activeDeviceProfile: DevicePlaybackProfile,
    accountAutoPlayDefaults: AutoPlayConfig,
    linkSpeedHintMbps: Double,
    editTarget: AutoPlayEditTarget,
    onSelectEditTarget: (AutoPlayEditTarget, Boolean) -> Unit,
    onUpdateDeviceProfile: (DevicePlaybackProfile) -> Unit,
    onSaveAccountAutoPlayDefaults: (AutoPlayConfig) -> Unit,
    onRenameDevice: (deviceId: String, newName: String) -> Unit,
    onResetDeviceToDefaults: (DevicePlaybackProfile) -> Unit,
    onRemoveDevice: (deviceId: String) -> Unit,
    isRunningSpeedTest: Boolean,
    lastSpeedTestResult: SpeedTestResult?,
    onRunSpeedTest: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (category) {
            SettingsCategory.SMART_AUTOPLAY -> {
                SmartAutoPlaySettingsPanel(
                    devices = registeredDevices,
                    currentDeviceId = currentDeviceId,
                    activeDeviceProfile = activeDeviceProfile,
                    accountDefaults = accountAutoPlayDefaults,
                    linkSpeedHintMbps = linkSpeedHintMbps,
                    editTarget = editTarget,
                    onSelectEditTarget = { target -> onSelectEditTarget(target, false) },
                    onUpdateTargetConfig = { updatedConfig ->
                        when (val t = editTarget) {
                            AutoPlayEditTarget.AccountDefaults -> {
                                onSaveAccountAutoPlayDefaults(updatedConfig)
                            }
                            is AutoPlayEditTarget.Device -> {
                                val targetDev = registeredDevices.firstOrNull { it.deviceId == t.deviceId }
                                    ?: activeDeviceProfile.takeIf { it.deviceId == t.deviceId }
                                    ?: activeDeviceProfile
                                onUpdateDeviceProfile(targetDev.copy(config = updatedConfig))
                            }
                        }
                    },
                    onResetThisDeviceToDefaults = { onResetDeviceToDefaults(activeDeviceProfile) },
                    isRunningSpeedTest = isRunningSpeedTest,
                    lastSpeedTestResult = lastSpeedTestResult,
                    onRunSpeedTest = onRunSpeedTest
                )
            }
            SettingsCategory.DEVICES -> {
                DeviceManagementSection(
                    devices = registeredDevices,
                    currentDeviceId = currentDeviceId,
                    activeDeviceProfile = activeDeviceProfile,
                    accountDefaults = accountAutoPlayDefaults,
                    editTarget = editTarget,
                    onSelectEditTarget = onSelectEditTarget,
                    onRenameDevice = onRenameDevice,
                    onResetDeviceToDefaults = onResetDeviceToDefaults,
                    onRemoveDevice = onRemoveDevice
                )
            }
            SettingsCategory.APPEARANCE -> {
                SettingsGroupCard(
                    title = "Visual Theme Profile",
                    description = "Choose Pure OLED Black for zero light bleed on OLED TVs and phones, or Kai Glass Midnight."
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        KaiThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            TvFocusableContainer(
                                onClick = { settingsStore.update { it.copy(themeMode = mode) } },
                                shape = RoundedCornerShape(14.dp),
                                defaultContainerColor = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceVariant.copy(alpha = 0.7f),
                                focusedContainerColor = colors.primary.copy(alpha = 0.25f),
                                defaultBorderColor = if (selected) colors.primary else Color.White.copy(alpha = 0.1f),
                                focusedBorderColor = Color.White,
                                focusedScale = 1.015f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_theme_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when (mode) {
                                                    KaiThemeMode.OLED_BLACK -> Color.Black
                                                    KaiThemeMode.GLASS_MIDNIGHT -> Color(0xFF141530)
                                                    KaiThemeMode.CINEMA_DARK -> Color(0xFF1C2333)
                                                }
                                            )
                                            .border(1.5.dp, colors.primary, CircleShape)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = mode.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = colors.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Accent & Focus Glow Color",
                    description = "Colors focus halos, primary buttons, progress bars, and highlights."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KaiAccentPreset.entries.forEach { preset ->
                            TvFilterChip(
                                label = preset.label,
                                selected = settings.accentPreset == preset,
                                accentColor = preset.color,
                                onClick = { settingsStore.update { it.copy(accentPreset = preset) } },
                                modifier = Modifier.testTag("settings_accent_${preset.name.lowercase()}")
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Poster Size & Density",
                    description = "Adjust how large movie and series posters appear in Home rows."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PosterSizeMode.entries.forEach { sizeMode ->
                            TvFilterChip(
                                label = sizeMode.label,
                                selected = settings.posterSize == sizeMode,
                                onClick = { settingsStore.update { it.copy(posterSize = sizeMode) } }
                            )
                        }
                    }
                }

                SettingsToggleCard(
                    title = "Show IMDb Ratings on Posters",
                    description = "Display star rating badges in the top-right corner of catalog posters.",
                    checked = settings.showRatingsOnPosters,
                    onToggle = { checked -> settingsStore.update { it.copy(showRatingsOnPosters = checked) } }
                )

                SettingsToggleCard(
                    title = "Show Watched Checkmarks",
                    description = "Display green checkmarks on completed movies and episodes.",
                    checked = settings.showWatchedBadges,
                    onToggle = { checked -> settingsStore.update { it.copy(showWatchedBadges = checked) } }
                )
            }

            SettingsCategory.HOME_NAV -> {
                SettingsToggleCard(
                    title = "Dynamic Hero Banner",
                    description = "Show the full-bleed cinematic spotlight banner at the top of Home.",
                    checked = settings.showHeroBanner,
                    onToggle = { checked -> settingsStore.update { it.copy(showHeroBanner = checked) } }
                )

                SettingsToggleCard(
                    title = "Auto-Rotate Hero Spotlight",
                    description = "Automatically cycle featured titles in the Home Hero Banner every 10 seconds.",
                    checked = settings.heroAutoRotate,
                    onToggle = { checked -> settingsStore.update { it.copy(heroAutoRotate = checked) } }
                )

                SettingsGroupCard(
                    title = "Hero Banner Source Filter",
                    description = "Choose which catalog titles appear in your Home Hero Banner."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroSourceFilter.entries.forEach { filter ->
                            TvFilterChip(
                                label = filter.label,
                                selected = settings.heroSourceFilter == filter,
                                onClick = { settingsStore.update { it.copy(heroSourceFilter = filter) } }
                            )
                        }
                    }
                }

                SettingsToggleCard(
                    title = "Focus-Triggered Hero Metadata Preview",
                    description = "Highlighting any poster on Home updates the top spotlight with its backdrop, rating, and synopsis.",
                    checked = settings.focusPreviewOnHome,
                    onToggle = { checked -> settingsStore.update { it.copy(focusPreviewOnHome = checked) } }
                )

                SettingsToggleCard(
                    title = "Dim Left Icon Rail When Idle",
                    description = "Subtly dims the slim left icon rail while browsing posters and brightens it when focused.",
                    checked = settings.autoHideSidebarOnTv,
                    onToggle = { checked -> settingsStore.update { it.copy(autoHideSidebarOnTv = checked) } }
                )
            }

            SettingsCategory.PLAYBACK -> {
                SettingsToggleCard(
                    title = "Auto-Play Next Episode",
                    description = "Automatically resolve and start the next series episode when the current one ends.",
                    checked = settings.autoPlayNextEpisode,
                    onToggle = { checked -> settingsStore.update { it.copy(autoPlayNextEpisode = checked) } }
                )

                SettingsGroupCard(
                    title = "Up Next Countdown Timer",
                    description = "Seconds to wait before automatically starting the next episode."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(5, 10, 15).forEach { sec ->
                            TvFilterChip(
                                label = "${sec}s",
                                selected = settings.upNextCountdownSec == sec,
                                onClick = { settingsStore.update { it.copy(upNextCountdownSec = sec) } }
                            )
                        }
                    }
                }

                SettingsToggleCard(
                    title = "Show Quick Skip Intro Button",
                    description = "Displays a one-click Skip Intro button during the opening minutes of series episodes.",
                    checked = settings.showSkipIntroButton,
                    onToggle = { checked -> settingsStore.update { it.copy(showSkipIntroButton = checked) } }
                )

                if (settings.showSkipIntroButton) {
                    SettingsGroupCard(
                        title = "Skip Intro On-Screen Timer",
                        description = "How long the floating Skip Intro button stays visible before auto-hiding (10s and up, or Full to keep it up through the opening)."
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(10, 15, 20, 30, 45, 60, 0).forEach { sec ->
                                TvFilterChip(
                                    label = if (sec == 0) "Full" else "${sec}s",
                                    selected = settings.skipIntroDisplaySeconds == sec,
                                    onClick = { settingsStore.update { it.copy(skipIntroDisplaySeconds = sec) } },
                                    modifier = Modifier.testTag("skip_intro_timer_${sec}")
                                )
                            }
                        }
                    }

                    SettingsGroupCard(
                        title = "Skip Intro Jump Duration",
                        description = "How far forward Skip Intro jumps (85s is the standard TV & anime intro length)."
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(60, 85, 90, 120).forEach { sec ->
                                TvFilterChip(
                                    label = "+${sec}s",
                                    selected = settings.skipIntroSeconds == sec,
                                    onClick = { settingsStore.update { it.copy(skipIntroSeconds = sec) } }
                                )
                            }
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Remote Seek Step (Left / Right)",
                    description = "Seconds skipped when pressing Rewind / Fast-Forward or Left / Right on your remote."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(10, 15, 30).forEach { sec ->
                            TvFilterChip(
                                label = "${sec}s",
                                selected = settings.seekStepSeconds == sec,
                                onClick = { settingsStore.update { it.copy(seekStepSeconds = sec) } }
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Default Playback Speed",
                    description = "Starting speed for movies and episodes (you can also adjust speed live in the player)."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                            TvFilterChip(
                                label = "${spd}x",
                                selected = settings.defaultPlaybackSpeed == spd,
                                onClick = { settingsStore.update { it.copy(defaultPlaybackSpeed = spd) } }
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Default Video Aspect Ratio",
                    description = "Choose Fit (original), Zoom (fill 16:9), or Stretch."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PlayerAspectMode.entries.forEach { aspect ->
                            TvFilterChip(
                                label = aspect.label,
                                selected = settings.defaultAspectRatio == aspect,
                                onClick = { settingsStore.update { it.copy(defaultAspectRatio = aspect) } }
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Player Overlay Auto-Hide Delay",
                    description = "Seconds before playback controls fade out while playing."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(3, 5, 8).forEach { sec ->
                            TvFilterChip(
                                label = "${sec}s",
                                selected = settings.hudAutoHideSeconds == sec,
                                onClick = { settingsStore.update { it.copy(hudAutoHideSeconds = sec) } }
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = stringResource(R.string.live_timeshift_settings_title),
                    description = stringResource(R.string.live_timeshift_settings_description)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(0, 5, 10, 20).forEach { mins ->
                            TvFilterChip(
                                label = if (mins == 0) "Off" else "$mins min",
                                selected = settings.liveTimeshiftMinutes == mins,
                                onClick = { settingsStore.update { it.copy(liveTimeshiftMinutes = mins) } },
                                modifier = Modifier.testTag("settings_live_timeshift_$mins")
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = stringResource(R.string.dolby_vision_settings_title),
                    description = stringResource(R.string.dolby_vision_settings_description)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DolbyVisionMode.entries.forEach { mode ->
                            TvFilterChip(
                                label = mode.label,
                                selected = settings.dolbyVisionMode == mode,
                                onClick = { settingsStore.update { it.copy(dolbyVisionMode = mode) } },
                                modifier = Modifier.testTag("settings_dv_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                SettingsToggleCard(
                    title = "Prioritize Highest Quality Streams",
                    description = "Automatically sort 4K / HDR / 1080p built-in playable streams to the top of Available Streams.",
                    checked = settings.preferHighestQualityBadge,
                    onToggle = { checked -> settingsStore.update { it.copy(preferHighestQualityBadge = checked) } }
                )
            }

            SettingsCategory.AUDIO_SUBS -> {
                SettingsGroupCard(
                    title = "Preferred Audio Language",
                    description = "Automatically selects this audio track whenever a stream includes multiple languages."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SupportedLanguageOptions.forEach { lang ->
                            TvFilterChip(
                                label = lang.label,
                                selected = settings.preferredAudioLanguage == lang.code,
                                onClick = { settingsStore.update { it.copy(preferredAudioLanguage = lang.code) } }
                            )
                        }
                    }
                }

                SettingsToggleCard(
                    title = "Enable Subtitles by Default",
                    description = "Automatically turn on matching subtitles when starting playback.",
                    checked = settings.subtitlesEnabledByDefault,
                    onToggle = { checked -> settingsStore.update { it.copy(subtitlesEnabledByDefault = checked) } }
                )

                SettingsGroupCard(
                    title = "Preferred Subtitle Language",
                    description = "Smart track selector prefers embedded or Stremio subtitles in this language."
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SupportedSubtitleLanguageOptions.forEach { lang ->
                            TvFilterChip(
                                label = lang.label,
                                selected = settings.preferredSubtitleLanguage == lang.code,
                                onClick = {
                                    settingsStore.update {
                                        it.copy(
                                            preferredSubtitleLanguage = lang.code,
                                            subtitlesEnabledByDefault = lang.code != "off"
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Subtitle Appearance & Live Preview",
                    description = "Customize font size, text color, and background readability."
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Live Subtitle Preview Banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(82.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0A0D14))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            val bgAlpha = when (settings.subtitleBackgroundStyle) {
                                SubtitleBgStyle.NONE_SHADOW -> Color.Transparent
                                SubtitleBgStyle.SEMI_BLACK -> Color.Black.copy(alpha = 0.6f)
                                SubtitleBgStyle.SOLID_BLACK -> Color.Black.copy(alpha = 0.94f)
                            }
                            Surface(
                                color = bgAlpha,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "StreamSync Kai — Live Subtitle Preview",
                                    color = settings.subtitleColorPreset.previewColor,
                                    fontSize = (settings.subtitleFontSizeSp * 0.85f).sp,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        shadow = if (settings.subtitleBackgroundStyle == SubtitleBgStyle.NONE_SHADOW) {
                                            Shadow(color = Color.Black, offset = Offset(2f, 2f), blurRadius = 4f)
                                        } else null
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "Font Size",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(16f to "Small", 20f to "Medium", 24f to "Large", 28f to "XL").forEach { (spVal, lbl) ->
                                TvFilterChip(
                                    label = lbl,
                                    selected = settings.subtitleFontSizeSp == spVal,
                                    onClick = { settingsStore.update { it.copy(subtitleFontSizeSp = spVal) } }
                                )
                            }
                        }

                        Text(
                            text = "Text Color",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SubtitleColorPreset.entries.forEach { preset ->
                                TvFilterChip(
                                    label = preset.label,
                                    selected = settings.subtitleColorPreset == preset,
                                    accentColor = preset.previewColor,
                                    onClick = { settingsStore.update { it.copy(subtitleColorPreset = preset) } }
                                )
                            }
                        }

                        Text(
                            text = "Background Style",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SubtitleBgStyle.entries.forEach { style ->
                                TvFilterChip(
                                    label = style.label,
                                    selected = settings.subtitleBackgroundStyle == style,
                                    onClick = { settingsStore.update { it.copy(subtitleBackgroundStyle = style) } }
                                )
                            }
                        }
                    }
                }
            }

            SettingsCategory.ACCOUNT -> {
                SettingsGroupCard(
                    title = "Active Household Profile",
                    description = if (isLocalMode) {
                        "Local Device Mode — Sign in to sync profiles, lists, and add-ons across Fire TV, Android TV, and phones."
                    } else {
                        "Synced securely to your StreamSync Cloud Household."
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ProfileAvatarCircle(profile = activeProfile, size = 54.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeProfile.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = if (activeProfile.kidsMode) "Kids Profile" else "Standard Profile",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeProfile.kidsMode) EmeraldSuccess else colors.onSurfaceVariant
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TvActionPill(
                                text = stringResource(R.string.switch_profile),
                                icon = Icons.Default.AccountCircle,
                                primary = true,
                                onClick = onSwitchProfile,
                                modifier = Modifier.testTag("settings_switch_profile_button")
                            )
                            TvActionPill(
                                text = stringResource(R.string.nav_sources),
                                icon = Icons.Default.Extension,
                                onClick = onOpenSources,
                                modifier = Modifier.testTag("settings_open_sources_button")
                            )
                            TvActionPill(
                                text = if (isLocalMode) stringResource(R.string.sign_in_for_sync) else stringResource(R.string.sign_out),
                                icon = Icons.AutoMirrored.Filled.Logout,
                                accentColor = if (isLocalMode) BroadcastAmber else CrimsonError,
                                onClick = onSignOut,
                                modifier = Modifier.testTag("settings_sign_out_button")
                            )
                        }
                    }
                }

                val configuredRepo = UpdateConfig.GITHUB_UPDATE_REPO.trim()
                SettingsGroupCard(
                    title = "App Updates (GitHub Releases)",
                    description = buildString {
                        append("Current version: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}). ")
                        if (GitHubUpdateChecker.isValidRepoSlug(configuredRepo)) {
                            append("Checks $configuredRepo once on startup and on demand.")
                        } else {
                            append("Configure GITHUB_UPDATE_REPO in UpdateConfig.kt to check GitHub Releases.")
                        }
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val ghStatusText = when (gitHubUpdateState) {
                            is GitHubUpdateUiState.Idle ->
                                if (GitHubUpdateChecker.isValidRepoSlug(configuredRepo)) {
                                    "Ready to check GitHub Releases for newer sideload builds."
                                } else {
                                    "GitHub update repo not configured yet (UpdateConfig.GITHUB_UPDATE_REPO)."
                                }
                            is GitHubUpdateUiState.Checking -> "Checking GitHub Releases for updates..."
                            is GitHubUpdateUiState.UpToDate -> {
                                val remoteSuffix = gitHubUpdateState.latestRemoteTag
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { " (Latest on GitHub: $it)" }
                                    .orEmpty()
                                "You're up to date on v${gitHubUpdateState.currentVersionName}.$remoteSuffix"
                            }
                            is GitHubUpdateUiState.UpdateAvailable -> {
                                val sizeStr = GitHubUpdateChecker.formatFileSize(gitHubUpdateState.release.apkSizeBytes)
                                buildString {
                                    append("New version available: ${gitHubUpdateState.release.displayVersion}")
                                    if (!sizeStr.isNullOrBlank()) append(" ($sizeStr)")
                                    append(".")
                                }
                            }
                            is GitHubUpdateUiState.NotConfigured -> gitHubUpdateState.message
                            is GitHubUpdateUiState.Error -> gitHubUpdateState.message
                        }
                        Text(
                            text = ghStatusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (gitHubUpdateState) {
                                is GitHubUpdateUiState.UpToDate -> EmeraldSuccess
                                is GitHubUpdateUiState.UpdateAvailable -> CinemaCyan
                                is GitHubUpdateUiState.NotConfigured,
                                is GitHubUpdateUiState.Error -> BroadcastAmber
                                else -> colors.onSurfaceVariant
                            }
                        )

                        if (gitHubUpdateState is GitHubUpdateUiState.UpdateAvailable &&
                            gitHubUpdateState.release.releaseNotes.isNotBlank()
                        ) {
                            Surface(
                                color = Color(0xFF0A0D14),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = gitHubUpdateState.release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when (gitHubUpdateState) {
                                is GitHubUpdateUiState.UpdateAvailable -> {
                                    TvActionPill(
                                        text = stringResource(R.string.github_update_open_button),
                                        icon = Icons.Default.Download,
                                        primary = true,
                                        accentColor = CinemaCyan,
                                        onClick = { onOpenGitHubUpdate(gitHubUpdateState.release) },
                                        modifier = Modifier.testTag("settings_open_github_update_button")
                                    )
                                    TvActionPill(
                                        text = stringResource(R.string.github_update_details_button),
                                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                                        onClick = onShowGitHubUpdateDialog,
                                        modifier = Modifier.testTag("settings_github_update_details_button")
                                    )
                                }
                                else -> {
                                    TvActionPill(
                                        text = if (gitHubUpdateState is GitHubUpdateUiState.Checking) {
                                            "Checking..."
                                        } else {
                                            stringResource(R.string.github_update_check_button)
                                        },
                                        icon = Icons.Default.SystemUpdate,
                                        primary = true,
                                        enabled = gitHubUpdateState !is GitHubUpdateUiState.Checking,
                                        onClick = onCheckGitHubUpdates,
                                        modifier = Modifier.testTag("settings_check_updates_button")
                                    )
                                }
                            }

                            if (gitHubUpdateState is GitHubUpdateUiState.UpdateAvailable) {
                                TvActionPill(
                                    text = "Re-check",
                                    icon = Icons.Default.RestartAlt,
                                    onClick = onCheckGitHubUpdates,
                                    modifier = Modifier.testTag("settings_recheck_github_updates_button")
                                )
                            }

                            if (isGooglePlayServicesAvailable) {
                                when (appUpdateState) {
                                    is AppUpdateUiState.Available -> {
                                        TvActionPill(
                                            text = "Play Update Now",
                                            icon = Icons.Default.Download,
                                            onClick = onStartAppUpdate,
                                            modifier = Modifier.testTag("settings_update_now_button")
                                        )
                                    }
                                    is AppUpdateUiState.Downloaded -> {
                                        TvActionPill(
                                            text = "Restart to Install",
                                            icon = Icons.Default.RestartAlt,
                                            accentColor = EmeraldSuccess,
                                            onClick = onCompleteAppUpdate,
                                            modifier = Modifier.testTag("settings_update_restart_button")
                                        )
                                    }
                                    else -> {
                                        TvActionPill(
                                            text = "Open Play Store",
                                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                                            onClick = onOpenPlayStore,
                                            modifier = Modifier.testTag("settings_open_play_store_button")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val diagContext = LocalContext.current
                var recordedCrash by remember {
                    mutableStateOf(CrashDiagnosticsStore.readLastCrash(diagContext))
                }
                val crashSnapshot = recordedCrash
                if (crashSnapshot != null) {
                    val formattedCrashTime = remember(crashSnapshot.timestampMs) {
                        runCatching {
                            SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                .format(Date(crashSnapshot.timestampMs))
                        }.getOrDefault("")
                    }
                    SettingsGroupCard(
                        title = "Last Crash Diagnostics",
                        description = buildString {
                            append("Captured on thread \"${crashSnapshot.threadName}\"")
                            if (formattedCrashTime.isNotBlank()) {
                                append(" at $formattedCrashTime")
                            }
                            append(". Share this summary if you report a crash.")
                        }
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.testTag("settings_crash_diagnostics_card")
                        ) {
                            Text(
                                text = crashSnapshot.exceptionSummary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = CrimsonError
                            )
                            if (crashSnapshot.stackTracePreview.isNotBlank()) {
                                Surface(
                                    color = Color(0xFF0A0D14),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = crashSnapshot.stackTracePreview,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.80f),
                                        maxLines = 10,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                            TvActionPill(
                                text = "Clear Crash Log",
                                icon = Icons.Default.RestartAlt,
                                accentColor = BroadcastAmber,
                                onClick = {
                                    CrashDiagnosticsStore.clear(diagContext)
                                    recordedCrash = null
                                },
                                modifier = Modifier.testTag("settings_clear_crash_log_button")
                            )
                        }
                    }
                }

                SettingsGroupCard(
                    title = "Reset Settings",
                    description = "Restore Pure OLED Black theme, Hero Banner, playback, and smart subtitle defaults."
                ) {
                    TvActionPill(
                        text = "Restore Default Settings",
                        icon = Icons.Default.RestartAlt,
                        accentColor = BroadcastAmber,
                        onClick = { settingsStore.resetDefaults() },
                        modifier = Modifier.testTag("settings_reset_defaults_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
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
private fun SettingsToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val statusColor by animateColorAsState(
        targetValue = if (checked) colors.primary else colors.onSurfaceVariant,
        label = "toggleColor"
    )
    TvFocusableContainer(
        onClick = { onToggle(!checked) },
        shape = RoundedCornerShape(18.dp),
        defaultContainerColor = colors.surface,
        focusedContainerColor = colors.surfaceVariant,
        defaultBorderColor = Color.White.copy(alpha = 0.09f),
        focusedBorderColor = colors.primary,
        focusedScale = 1.012f,
        modifier = Modifier.fillMaxWidth()
    ) { isFocused ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = Color.White
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFocused) Color.White.copy(alpha = 0.84f) else colors.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.background,
                    checkedTrackColor = statusColor,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.8f),
                    uncheckedTrackColor = colors.surfaceVariant
                )
            )
        }
    }
}
