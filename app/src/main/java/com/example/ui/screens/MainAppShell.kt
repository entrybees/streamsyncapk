package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DevicePlaybackProfile
import com.example.data.model.IptvChannel
import com.example.auth.PlayServicesAvailability
import com.example.data.model.PlaybackRequest
import com.example.ui.components.AppUpdateBanner
import com.example.ui.components.GitHubUpdateBanner
import com.example.ui.components.GitHubUpdateDialog
import com.example.update.GitHubUpdateController
import com.example.update.GitHubUpdateUiState
import com.example.update.PlayInAppUpdateController
import com.example.data.model.UserProfile
import com.example.data.remote.KidsContentFilter
import com.example.data.remote.StremioAddonClient
import com.example.data.repository.HouseholdDataSource
import com.example.data.repository.HouseholdRepository
import com.example.data.repository.LocalHouseholdRepository
import com.example.data.settings.DeviceIdentityStore
import com.example.data.settings.IptvPreferencesStore
import com.example.data.settings.KaiSettingsStore
import com.example.data.settings.LocalKaiSettings
import com.example.ui.components.LocalIsTv
import com.example.ui.components.ProfileAvatarCircle
import com.example.ui.components.StreamSyncBrandBadge
import com.example.ui.components.StremioDeepLinkInstallDialog
import com.example.ui.components.TvCollapsibleSidebar
import com.example.ui.components.TvSidebarCollapsedWidth
import com.example.ui.components.TvSidebarNavItem
import com.example.ui.components.noIndicationClickable
import com.example.ui.navigation.DiscoverRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.LiveTvRoute
import com.example.ui.navigation.MediaDetailRoute
import com.example.ui.navigation.MultiViewRoute
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SourcesRoute
import com.example.ui.navigation.WebPortalRoute
import com.example.ui.playback.DeviceCapabilityProbe
import com.example.ui.playback.LivePlaybackSession
import com.example.ui.playback.NetworkSpeedEstimator
import com.example.ui.viewmodel.CatalogViewModel
import com.example.ui.viewmodel.HouseholdViewModel
import com.example.ui.viewmodel.IptvViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.firestore.FirebaseFirestore

private data class NavDestinationItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopDestinations = listOf(
    NavDestinationItem(HomeRoute, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavDestinationItem(DiscoverRoute, R.string.nav_discover, Icons.Filled.Search, Icons.Outlined.Search, "nav_discover"),
    NavDestinationItem(LibraryRoute, R.string.nav_library, Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_library"),
    NavDestinationItem(LiveTvRoute, R.string.nav_live_tv, Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_live_tv"),
    NavDestinationItem(SourcesRoute, R.string.nav_sources, Icons.Filled.Extension, Icons.Outlined.Extension, "nav_sources"),
    NavDestinationItem(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

internal fun isTopLevelNavDestination(destination: NavDestination?): Boolean {
    if (destination == null) return false
    return TopDestinations.any { destination.hasRoute(it.route::class) }
}

internal fun navigateToTopLevelDestination(
    navController: NavController,
    route: Any
) {
    // Pop any stacked detail/sub-screens (e.g., MediaDetail, WebPortal, MultiView) first so
    // clicking Home/Discover/Library always returns to the tab itself instead of saving and
    // immediately restoring the detail screen on top.
    while (navController.currentDestination != null &&
        !isTopLevelNavDestination(navController.currentDestination)
    ) {
        if (!navController.popBackStack()) break
    }
    if (navController.currentDestination?.hasRoute(route::class) == true) {
        return
    }
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun MainAppShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    kaiSettingsStore: KaiSettingsStore,
    isLocalMode: Boolean = false,
    pendingAddonUrl: String? = null,
    onConsumePendingAddonUrl: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val householdViewModel: HouseholdViewModel = viewModel(
        key = "${if (isLocalMode) "local" else "cloud"}_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val repo: HouseholdDataSource = if (isLocalMode) {
                    LocalHouseholdRepository(app.applicationContext)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    HouseholdRepository(FirebaseFirestore.getInstance(databaseId))
                }
                HouseholdViewModel(
                    repository = repo,
                    addonClient = StremioAddonClient(),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    appContext = app.applicationContext
                )
            }
        }
    )

    val catalogViewModel: CatalogViewModel = viewModel(key = "catalog_$currentUserId")
    val iptvViewModel: IptvViewModel = viewModel(key = "iptv_$currentUserId")
    val kaiSettings = LocalKaiSettings.current
    val colors = MaterialTheme.colorScheme

    val profilesState by householdViewModel.profilesState.collectAsStateWithLifecycle()
    val activeProfile by householdViewModel.activeProfile.collectAsStateWithLifecycle()
    val addonsState by householdViewModel.addonsState.collectAsStateWithLifecycle()
    val iptvSourcesState by householdViewModel.iptvSourcesState.collectAsStateWithLifecycle()
    val watchHistoryState by householdViewModel.watchHistoryState.collectAsStateWithLifecycle()
    val watchlistState by householdViewModel.watchlistState.collectAsStateWithLifecycle()
    val iptvFavoritesState by householdViewModel.iptvFavoritesState.collectAsStateWithLifecycle()
    val devicesState by householdViewModel.devicesState.collectAsStateWithLifecycle()
    val accountAutoPlayDefaults by householdViewModel.accountAutoPlayDefaults.collectAsStateWithLifecycle()
    val bannerMessage by householdViewModel.bannerMessage.collectAsStateWithLifecycle()
    val isBusy by householdViewModel.isBusy.collectAsStateWithLifecycle()

    val isTvDevice = LocalIsTv.current
    val deviceContext = LocalContext.current.applicationContext
    val deviceIdentityStore = remember(deviceContext) { DeviceIdentityStore(deviceContext) }
    val currentDeviceId = remember(deviceIdentityStore) { deviceIdentityStore.getOrCreateDeviceId() }
    val currentDeviceFormFactor = remember(deviceIdentityStore, isTvDevice, deviceContext) {
        deviceIdentityStore.detectFormFactor(
            isTv = isTvDevice,
            smallestScreenWidthDp = deviceContext.resources.configuration.smallestScreenWidthDp
        )
    }
    val probedHardware = remember(deviceContext) { DeviceCapabilityProbe.probe(deviceContext) }
    val linkSpeedHintMbps = remember(deviceContext) {
        NetworkSpeedEstimator.estimateLinkSpeedHintMbps(deviceContext)
    }

    LaunchedEffect(currentUserId, currentDeviceId) {
        val cachedProfile = deviceIdentityStore.loadCachedDeviceProfile(currentUserId, currentDeviceId)
        householdViewModel.registerOrRestoreDevice(
            deviceId = currentDeviceId,
            defaultDisplayName = deviceIdentityStore.defaultFriendlyDeviceName(currentDeviceFormFactor),
            formFactor = currentDeviceFormFactor,
            hardwareCapabilities = probedHardware,
            initialMeasuredSpeedMbps = cachedProfile?.measuredSpeedMbps ?: 0.0,
            cachedLocalProfile = cachedProfile,
            onSynced = { synced ->
                deviceIdentityStore.saveCachedDeviceProfile(currentUserId, synced)
            }
        )
    }

    val registeredDevices = (devicesState as? UiState.Success)?.data.orEmpty()
    val activeDeviceProfile = remember(
        registeredDevices,
        currentDeviceId,
        currentUserId,
        accountAutoPlayDefaults,
        probedHardware,
        currentDeviceFormFactor
    ) {
        registeredDevices.firstOrNull { it.deviceId == currentDeviceId || it.id == currentDeviceId }
            ?: deviceIdentityStore.loadCachedDeviceProfile(currentUserId, currentDeviceId)
                ?.copy(hardwareSummary = probedHardware)
            ?: DevicePlaybackProfile(
                id = currentDeviceId,
                deviceId = currentDeviceId,
                displayName = deviceIdentityStore.defaultFriendlyDeviceName(currentDeviceFormFactor),
                deviceType = currentDeviceFormFactor.key,
                hardwareSummary = probedHardware,
                config = accountAutoPlayDefaults
            )
    }

    LaunchedEffect(activeDeviceProfile, currentUserId) {
        deviceIdentityStore.saveCachedDeviceProfile(currentUserId, activeDeviceProfile)
    }
    LaunchedEffect(accountAutoPlayDefaults, currentUserId) {
        deviceIdentityStore.saveCachedAccountDefaults(currentUserId, accountAutoPlayDefaults)
    }

    var autoPlayFallbackNotice by remember { mutableStateOf<String?>(null) }
    val shellScope = rememberCoroutineScope()
    var isRunningSpeedTest by remember { mutableStateOf(false) }
    var lastSpeedTestResult by remember { mutableStateOf<com.example.ui.playback.SpeedTestResult?>(null) }

    val latestDeviceProfile by rememberUpdatedState(activeDeviceProfile)
    val runDeviceSpeedTest: () -> Unit = {
        if (!isRunningSpeedTest) {
            isRunningSpeedTest = true
            shellScope.launch {
                val targetProfile = latestDeviceProfile
                val result = NetworkSpeedEstimator.runSpeedTest(targetProfile.config)
                lastSpeedTestResult = result
                isRunningSpeedTest = false
                if (result.errorMessage == null && result.measuredMbps > 0.0) {
                    val updated = latestDeviceProfile.copy(
                        measuredSpeedMbps = result.measuredMbps,
                        speedMeasuredAtMs = System.currentTimeMillis()
                    )
                    deviceIdentityStore.saveCachedDeviceProfile(currentUserId, updated)
                    householdViewModel.updateDeviceProfile(updated, silent = false)
                }
            }
        }
    }

    // Quietly refresh CDN speed on launch only when unmeasured or older than 24h,
    // with automatic dip-confirmation so transient Wi-Fi blips never tank AutoPlay.
    LaunchedEffect(currentUserId, currentDeviceId) {
        delay(2_500L)
        val initialProfile = latestDeviceProfile
        if (!isRunningSpeedTest &&
            NetworkSpeedEstimator.shouldAutoRefreshSpeed(
                measuredSpeedMbps = initialProfile.measuredSpeedMbps,
                speedMeasuredAtMs = initialProfile.speedMeasuredAtMs
            )
        ) {
            isRunningSpeedTest = true
            try {
                val firstProbe = NetworkSpeedEstimator.runSpeedTest(initialProfile.config)
                val resolved = NetworkSpeedEstimator.resolveAutoSpeedTestUpdate(
                    previousMbps = latestDeviceProfile.measuredSpeedMbps,
                    firstResult = firstProbe,
                    runConfirmationProbe = {
                        delay(750L)
                        NetworkSpeedEstimator.runSpeedTest(latestDeviceProfile.config)
                    }
                )
                if (resolved != null) {
                    lastSpeedTestResult = resolved
                    val updated = latestDeviceProfile.copy(
                        measuredSpeedMbps = resolved.measuredMbps,
                        speedMeasuredAtMs = System.currentTimeMillis()
                    )
                    deviceIdentityStore.saveCachedDeviceProfile(currentUserId, updated)
                    householdViewModel.updateDeviceProfile(updated, silent = true)
                }
            } finally {
                isRunningSpeedTest = false
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            householdViewModel.clearBanner()
        }
    }

    val handleSignOut: () -> Unit = {
        iptvViewModel.clearAllBlackoutSessions()
        onSignOut()
    }

    val appContextForUpdate = LocalContext.current.applicationContext
    val hasPlayServicesForUpdates = remember(appContextForUpdate) {
        PlayServicesAvailability.isAvailable(appContextForUpdate)
    }
    val updateController = remember(appContextForUpdate, hasPlayServicesForUpdates) {
        if (hasPlayServicesForUpdates) {
            runCatching { PlayInAppUpdateController(appContextForUpdate) }.getOrNull()
        } else {
            null
        }
    }
    val appUpdateState by (updateController?.state
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<com.example.update.AppUpdateUiState>(com.example.update.AppUpdateUiState.Idle) })
        .collectAsStateWithLifecycle()
    val appUpdateBannerDismissed by (updateController?.bannerDismissed
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(true) })
        .collectAsStateWithLifecycle()
    val updateFlowLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        updateController?.onUpdateFlowResult(result.resultCode)
    }
    val updateLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(updateController, updateLifecycleOwner) {
        if (updateController != null) {
            updateController.startMonitoring()
            updateController.checkForUpdates(userInitiated = false)
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateController?.checkForUpdates(userInitiated = false)
            }
        }
        updateLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            updateLifecycleOwner.lifecycle.removeObserver(observer)
            updateController?.stopMonitoring()
        }
    }

    val gitHubUpdateController = remember { GitHubUpdateController() }
    val gitHubUpdateState by gitHubUpdateController.state.collectAsStateWithLifecycle()
    val gitHubDownloadState by gitHubUpdateController.downloadState.collectAsStateWithLifecycle()
    val gitHubBannerDismissed by gitHubUpdateController.bannerDismissed.collectAsStateWithLifecycle()
    val showGitHubUpdateDialog by gitHubUpdateController.showDetailsDialog.collectAsStateWithLifecycle()

    LaunchedEffect(gitHubUpdateController) {
        gitHubUpdateController.checkOnStartup(this)
    }

    val startGitHubInAppUpdate: (com.example.update.GitHubReleaseInfo) -> Unit = { release ->
        gitHubUpdateController.downloadAndInstall(
            context = appContextForUpdate,
            scope = shellScope,
            release = release
        )
    }

    var localDeepLinkAddonUrl by remember { mutableStateOf<String?>(null) }
    val activeDeepLinkAddonUrl = pendingAddonUrl ?: localDeepLinkAddonUrl
    if (!activeDeepLinkAddonUrl.isNullOrBlank()) {
        val existingAddonsForDialog = (addonsState as? UiState.Success)?.data.orEmpty()
        val profilesForDialog = (profilesState as? UiState.Success)?.data.orEmpty()
        StremioDeepLinkInstallDialog(
            manifestUrl = activeDeepLinkAddonUrl,
            existingAddons = existingAddonsForDialog,
            allProfiles = profilesForDialog,
            isLocalMode = isLocalMode,
            onConfirmInstall = { normalizedUrl, manifest, assignedProfiles, placement ->
                householdViewModel.installValidatedStremioAddon(
                    normalizedManifestUrl = normalizedUrl,
                    manifest = manifest,
                    assignedProfileIds = assignedProfiles,
                    catalogPlacement = placement
                )
                if (pendingAddonUrl != null) {
                    onConsumePendingAddonUrl()
                }
                localDeepLinkAddonUrl = null
            },
            onDismiss = {
                if (pendingAddonUrl != null) {
                    onConsumePendingAddonUrl()
                }
                localDeepLinkAddonUrl = null
            }
        )
    }

    val currentProfile = activeProfile
    if (currentProfile == null) {
        Scaffold(
            containerColor = colors.background,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            ProfilePickerScreen(
                profilesState = profilesState,
                onProfileSelected = { householdViewModel.selectProfile(it.id) },
                onVerifyPin = { prof, pin -> householdViewModel.verifyProfilePin(prof, pin) },
                onSaveProfile = { existing, name, color, icon, pin, clearPin, kids, autoSelect ->
                    householdViewModel.saveProfile(existing, name, color, icon, pin, clearPin, kids, autoSelect)
                },
                onDeleteProfile = { householdViewModel.deleteProfile(it) },
                onSignOut = handleSignOut,
                isLocalMode = isLocalMode,
                modifier = Modifier.padding(padding)
            )
        }
        return
    }

    // Scope add-ons to the active profile
    val allAddons = (addonsState as? UiState.Success)?.data.orEmpty()
    val profileAddons = remember(allAddons, currentProfile.id) {
        allAddons.filter { it.isVisibleForProfile(currentProfile.id) }
    }
    val allIptvSources = (iptvSourcesState as? UiState.Success)?.data.orEmpty()
    val historyItemsForChecks = (watchHistoryState as? UiState.Success)?.data.orEmpty()
    val watchlistItemsForChecks = (watchlistState as? UiState.Success)?.data.orEmpty()

    val toggleAutoPlayNext: (Boolean) -> Unit = { enabled ->
        kaiSettingsStore.update { it.copy(autoPlayNextEpisode = enabled) }
    }

    LaunchedEffect(currentProfile.id) {
        catalogViewModel.resetForProfileSwitch()
    }

    LaunchedEffect(currentProfile.id, currentProfile.kidsMode, profileAddons) {
        catalogViewModel.loadHomeCatalogs(profileAddons, kidsMode = currentProfile.kidsMode)
        catalogViewModel.loadDiscoverCatalogs(profileAddons, kidsMode = currentProfile.kidsMode)
    }

    LaunchedEffect(currentProfile.id, profileAddons, historyItemsForChecks, watchlistItemsForChecks) {
        catalogViewModel.checkNewEpisodes(profileAddons, historyItemsForChecks, watchlistItemsForChecks)
    }

    LaunchedEffect(allIptvSources) {
        iptvViewModel.syncSources(allIptvSources)
    }

    val appContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val iptvPrefsStore = remember(appContext) { IptvPreferencesStore(appContext) }
    val iptvPrefs by iptvPrefsStore.state.collectAsStateWithLifecycle()
    val livePlaybackSession = remember(appContext) { LivePlaybackSession(appContext) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    var isLiveFullscreen by remember { mutableStateOf(false) }
    var pendingLiveLaunchChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var pendingLiveLaunchNonce by remember { mutableLongStateOf(0L) }
    var contentFocusNonce by remember { mutableLongStateOf(0L) }
    var appliedInitialSidebarFocusProfileId by remember { mutableStateOf<String?>(null) }
    var returnRouteAfterLiveFullscreen by remember { mutableStateOf<Any?>(null) }
    val isOnLiveTvRoute = currentDest?.hasRoute<LiveTvRoute>() == true
    val isInPlayer = currentDest?.hasRoute<PlayerRoute>() == true ||
        currentDest?.hasRoute<WebPortalRoute>() == true ||
        currentDest?.hasRoute<MultiViewRoute>() == true ||
        ((isOnLiveTvRoute || pendingLiveLaunchChannel != null) && isLiveFullscreen)
    var activePlaybackRequest by remember { mutableStateOf<PlaybackRequest?>(null) }

    val isLiveSessionActive = isOnLiveTvRoute ||
        pendingLiveLaunchChannel != null ||
        (currentDest?.hasRoute<PlayerRoute>() == true && activePlaybackRequest?.isLive == true)
    val isLiveSessionActiveState by rememberUpdatedState(isLiveSessionActive)

    // Ensure fullscreen state resets cleanly whenever leaving Live TV (without clobbering an incoming launch)
    var wasOnLiveTvRoute by remember { mutableStateOf(false) }
    LaunchedEffect(isOnLiveTvRoute) {
        if (wasOnLiveTvRoute && !isOnLiveTvRoute) {
            isLiveFullscreen = false
            returnRouteAfterLiveFullscreen = null
        }
        wasOnLiveTvRoute = isOnLiveTvRoute
    }

    // Keep shared live ExoPlayer strictly synced with whether Live TV is active
    LaunchedEffect(isLiveSessionActive) {
        livePlaybackSession.setSessionActive(isLiveSessionActive)
    }

    // Pause on app background (immediately on ON_PAUSE/ON_STOP), resume cleanly when returning to Live TV
    DisposableEffect(lifecycleOwner, livePlaybackSession) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> livePlaybackSession.pauseForBackground()
                Lifecycle.Event.ON_RESUME -> livePlaybackSession.resumeFromBackground(isLiveSessionActiveState)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            livePlaybackSession.stopAndRelease()
        }
    }

    val homeCatalogsState by catalogViewModel.homeCatalogs.collectAsStateWithLifecycle()
    val discoverCatalogsState by catalogViewModel.discoverCatalogs.collectAsStateWithLifecycle()
    val newEpisodeAlerts by catalogViewModel.newEpisodeAlerts.collectAsStateWithLifecycle()
    val continueWatchingUpNext by catalogViewModel.continueWatchingUpNext.collectAsStateWithLifecycle()
    val searchResultsState by catalogViewModel.searchResults.collectAsStateWithLifecycle()
    val availableGenres by catalogViewModel.availableGenres.collectAsStateWithLifecycle()
    val detailState by catalogViewModel.detailState.collectAsStateWithLifecycle()

    val rawIptvState by iptvViewModel.iptvState.collectAsStateWithLifecycle()
    val iptvState = remember(rawIptvState, currentProfile.kidsMode) {
        if (!currentProfile.kidsMode) {
            rawIptvState
        } else {
            when (val st = rawIptvState) {
                is UiState.Success -> UiState.Success(KidsContentFilter.filterIptvCatalog(st.data))
                else -> st
            }
        }
    }
    val blackoutStatuses by iptvViewModel.blackoutStatuses.collectAsStateWithLifecycle()
    val iptvCategory by iptvViewModel.selectedCategory.collectAsStateWithLifecycle()
    val iptvSearchQuery by iptvViewModel.searchQuery.collectAsStateWithLifecycle()

    val allLiveChannels = remember(iptvState) {
        (iptvState as? UiState.Success)?.data?.channels.orEmpty()
    }
    val liveFavoriteKeys = remember(iptvFavoritesState) {
        (iptvFavoritesState as? UiState.Success)?.data.orEmpty().map { it.channelKey }.toSet()
    }

    val channelToPlaybackRequest: (IptvChannel) -> PlaybackRequest = { ch ->
        val prog = ch.currentProgram()
        PlaybackRequest(
            mediaId = ch.channelKey,
            mediaType = "tv",
            title = ch.name,
            subtitle = prog?.title?.ifBlank { ch.nowPlayingTitle }?.ifBlank { ch.groupTitle }
                ?: ch.nowPlayingTitle.ifBlank { ch.groupTitle },
            posterUrl = ch.logoUrl,
            streamUrl = ch.streamUrl,
            isLive = true,
            fallbackStreamUrl = ch.fallbackStreamUrl
        )
    }

    val launchPlayback: (PlaybackRequest) -> Unit = { req ->
        if (req.isLive && req.mediaId.isNotBlank()) {
            iptvPrefsStore.recordChannelWatched(req.mediaId)
            allLiveChannels.firstOrNull { it.channelKey == req.mediaId }?.let { ch ->
                iptvViewModel.ensureGuideLoadedForChannel(ch)
            }
            livePlaybackSession.setFullscreenActive(true)
        }
        activePlaybackRequest = req
        navController.navigate(PlayerRoute)
    }

    val openMultiView: (IptvChannel?) -> Unit = { initialCh ->
        navController.navigate(MultiViewRoute(initialChannelKey = initialCh?.channelKey.orEmpty()))
    }

    val openWebPortal: (String, String) -> Unit = { title, url ->
        navController.navigate(WebPortalRoute(title = title, url = url))
    }

    val isTv = LocalIsTv.current
    val navigateToTopDestination: (Any) -> Unit = { route ->
        autoPlayFallbackNotice = null
        navigateToTopLevelDestination(navController, route)
    }

    val openLiveChannelInNewPlayer: (IptvChannel, Any?) -> Unit = { channel, returnRoute ->
        val resolved = allLiveChannels.firstOrNull { it.channelKey == channel.channelKey }
            ?: allLiveChannels.firstOrNull {
                channel.streamUrl.isNotBlank() && it.streamUrl == channel.streamUrl
            }
            ?: channel
        iptvPrefsStore.recordChannelWatched(resolved.channelKey)
        iptvViewModel.ensureGuideLoadedForChannel(resolved)
        livePlaybackSession.setSessionActive(true)
        pendingLiveLaunchChannel = resolved
        pendingLiveLaunchNonce += 1L
        returnRouteAfterLiveFullscreen = returnRoute
        isLiveFullscreen = true
        navigateToTopDestination(LiveTvRoute)
    }

    val openLiveRequestInNewPlayer: (PlaybackRequest, Any?) -> Unit = { req, returnRoute ->
        val fallbackChannel = IptvChannel(
            channelKey = req.mediaId.ifBlank { req.streamUrl },
            sourceId = "",
            sourceName = "Live TV",
            name = req.title.ifBlank { "Live Channel" },
            streamUrl = req.streamUrl,
            logoUrl = req.posterUrl,
            groupTitle = req.subtitle,
            fallbackStreamUrl = req.fallbackStreamUrl
        )
        openLiveChannelInNewPlayer(fallbackChannel, returnRoute)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useSideRail = isTv || maxWidth >= 600.dp

        Scaffold(
            containerColor = colors.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = if (isInPlayer || isTv) WindowInsets(0, 0, 0, 0) else WindowInsets.navigationBars,
            bottomBar = {
                if (!useSideRail && !isInPlayer) {
                    NavigationBar(
                        containerColor = colors.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentDest?.hasRoute(dest.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTopDestination(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = when (dest.route) {
                                            SourcesRoute -> "Sources"
                                            LiveTvRoute -> "Live"
                                            else -> stringResource(dest.labelRes)
                                        },
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.primary,
                                    selectedTextColor = colors.primary,
                                    indicatorColor = colors.primary.copy(alpha = 0.18f)
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = if (useSideRail && !isInPlayer) TvSidebarCollapsedWidth else 0.dp)
                ) {
                    if (!useSideRail && !isInPlayer) {
                        CompactTopProfileBar(
                            profile = currentProfile,
                            onSwitchProfile = { householdViewModel.clearActiveProfile() }
                        )
                    }

                    if (!isInPlayer) {
                        GitHubUpdateBanner(
                            state = gitHubUpdateState,
                            dismissed = gitHubBannerDismissed,
                            onOpenDownload = startGitHubInAppUpdate,
                            onShowDetails = { gitHubUpdateController.openDetailsDialog() },
                            onDismiss = { gitHubUpdateController.dismissBanner() },
                            downloadState = gitHubDownloadState
                        )
                        if (hasPlayServicesForUpdates && updateController != null) {
                            AppUpdateBanner(
                                state = appUpdateState,
                                dismissed = appUpdateBannerDismissed,
                                onStartUpdate = { updateController.startUpdateFlow(updateFlowLauncher) },
                                onCompleteUpdate = { updateController.completeDownloadedUpdate() },
                                onDismiss = { updateController.dismissBanner() }
                            )
                        }
                    }

                    val availableGitHubRelease = (gitHubUpdateState as? GitHubUpdateUiState.UpdateAvailable)?.release
                    if (showGitHubUpdateDialog && availableGitHubRelease != null) {
                        GitHubUpdateDialog(
                            release = availableGitHubRelease,
                            onOpenDownload = startGitHubInAppUpdate,
                            onDismiss = { gitHubUpdateController.closeDetailsDialog() },
                            downloadState = gitHubDownloadState,
                            onInstallReadyApk = { apkFile ->
                                gitHubUpdateController.triggerInstallOrPermission(
                                    context = appContextForUpdate,
                                    release = availableGitHubRelease,
                                    apkFile = apkFile
                                )
                            },
                            onOpenInstallSettings = {
                                val opened = gitHubUpdateController.openInstallPermissionSettings(appContextForUpdate)
                                if (!opened) {
                                    shellScope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Open Fire TV Settings → My Fire TV → Developer Options → Install Unknown Apps → StreamSync ON."
                                        )
                                    }
                                }
                            },
                            onCancelDownload = { gitHubUpdateController.cancelDownload() }
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        composable<HomeRoute>(
                            enterTransition = {
                                if (initialState.destination.hasRoute<LiveTvRoute>()) EnterTransition.None else fadeIn()
                            },
                            exitTransition = {
                                if (targetState.destination.hasRoute<LiveTvRoute>()) ExitTransition.None else fadeOut()
                            },
                            popEnterTransition = { EnterTransition.None }
                        ) {
                            HomeScreen(
                                activeProfile = currentProfile,
                                watchHistoryState = watchHistoryState,
                                watchlistState = watchlistState,
                                iptvFavoritesState = iptvFavoritesState,
                                catalogsState = homeCatalogsState,
                                newEpisodeAlerts = newEpisodeAlerts,
                                continueWatchingUpNext = continueWatchingUpNext,
                                onOpenMedia = { mediaId, mediaType, title, posterUrl, episodeId ->
                                    navController.navigate(
                                        MediaDetailRoute(mediaId, mediaType, title, posterUrl, episodeId)
                                    )
                                },
                                onToggleWatchlist = { mediaId, mediaType, title, posterUrl, year, inList ->
                                    householdViewModel.toggleWatchlist(
                                        mediaId, mediaType, title, posterUrl, year, inList
                                    )
                                },
                                onRemoveWatchHistory = { householdViewModel.removeFromContinueWatching(it) },
                                onPlayLiveChannel = { req ->
                                    openLiveRequestInNewPlayer(req, HomeRoute)
                                },
                                onRefreshCatalogs = {
                                    catalogViewModel.loadHomeCatalogs(
                                        addons = profileAddons,
                                        kidsMode = currentProfile.kidsMode,
                                        forceRefresh = true
                                    )
                                    catalogViewModel.checkNewEpisodes(
                                        profileAddons,
                                        historyItemsForChecks,
                                        watchlistItemsForChecks,
                                        forceRefresh = true
                                    )
                                },
                                onGoToLiveTv = {
                                    navigateToTopDestination(LiveTvRoute)
                                },
                                liveChannels = allLiveChannels,
                                focusEntryNonce = contentFocusNonce
                            )
                        }

                        composable<DiscoverRoute>(
                            enterTransition = {
                                if (initialState.destination.hasRoute<LiveTvRoute>()) EnterTransition.None else fadeIn()
                            },
                            exitTransition = {
                                if (targetState.destination.hasRoute<LiveTvRoute>()) ExitTransition.None else fadeOut()
                            },
                            popEnterTransition = { EnterTransition.None }
                        ) {
                            BackHandler(enabled = currentDest?.hasRoute<DiscoverRoute>() == true) {
                                navigateToTopDestination(HomeRoute)
                            }
                            val watchedMovieIds = remember(historyItemsForChecks) {
                                historyItemsForChecks.filter { it.isMovieWatched }.map { it.mediaId }.toSet()
                            }
                            DiscoverScreen(
                                searchResultsState = searchResultsState,
                                iptvState = iptvState,
                                discoverCatalogsState = discoverCatalogsState,
                                watchedMovieIds = watchedMovieIds,
                                kidsMode = currentProfile.kidsMode,
                                availableGenres = availableGenres,
                                useClickToTypeSearch = useSideRail,
                                onSearch = { q ->
                                    catalogViewModel.search(
                                        query = q,
                                        addons = profileAddons,
                                        kidsMode = currentProfile.kidsMode
                                    )
                                },
                                onDiscover = { q, genre ->
                                    catalogViewModel.search(
                                        query = q,
                                        addons = profileAddons,
                                        kidsMode = currentProfile.kidsMode,
                                        genre = genre
                                    )
                                },
                                onOpenMedia = { mediaId, mediaType, title, posterUrl ->
                                    navController.navigate(
                                        MediaDetailRoute(mediaId, mediaType, title, posterUrl)
                                    )
                                },
                                onPlayLiveChannel = { req ->
                                    openLiveRequestInNewPlayer(req, DiscoverRoute)
                                },
                                focusEntryNonce = contentFocusNonce
                            )
                        }

                        composable<LibraryRoute>(
                            popEnterTransition = { EnterTransition.None }
                        ) {
                            BackHandler(enabled = currentDest?.hasRoute<LibraryRoute>() == true) {
                                navigateToTopDestination(HomeRoute)
                            }
                            val watchedMovieIds = remember(historyItemsForChecks) {
                                historyItemsForChecks.filter { it.isMovieWatched }.map { it.mediaId }.toSet()
                            }
                            LibraryScreen(
                                activeProfile = currentProfile,
                                watchlistState = watchlistState,
                                watchedMovieIds = watchedMovieIds,
                                newEpisodeAlerts = newEpisodeAlerts,
                                onOpenMedia = { mediaId, mediaType, title, posterUrl ->
                                    navController.navigate(
                                        MediaDetailRoute(mediaId, mediaType, title, posterUrl)
                                    )
                                },
                                onOpenNewEpisode = { alert ->
                                    navController.navigate(
                                        MediaDetailRoute(
                                            mediaId = alert.mediaId,
                                            mediaType = "series",
                                            title = alert.seriesTitle,
                                            posterUrl = alert.posterUrl,
                                            episodeId = alert.nextEpisode.id
                                        )
                                    )
                                },
                                focusEntryNonce = contentFocusNonce
                            )
                        }

                        composable<LiveTvRoute>(
                            enterTransition = { EnterTransition.None },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { ExitTransition.None }
                        ) {
                            BackHandler(
                                enabled = !isLiveFullscreen && currentDest?.hasRoute<LiveTvRoute>() == true
                            ) {
                                livePlaybackSession.setSessionActive(false)
                                navigateToTopDestination(HomeRoute)
                            }
                            LiveTvScreen(
                                activeProfile = currentProfile,
                                sourcesState = iptvSourcesState,
                                iptvState = iptvState,
                                favoritesState = iptvFavoritesState,
                                iptvPrefs = iptvPrefs,
                                selectedCategory = iptvCategory,
                                searchQuery = iptvSearchQuery,
                                livePlaybackSession = livePlaybackSession,
                                isFullscreen = isLiveFullscreen,
                                isRouteActive = isLiveSessionActive,
                                onFullscreenChange = { full ->
                                    val returnTarget = if (!full) returnRouteAfterLiveFullscreen else null
                                    if (returnTarget != null) {
                                        // Keep isLiveFullscreen = true while leaving LiveTvRoute so the
                                        // Live Guide stays hidden behind the black fullscreen backdrop
                                        // until LaunchedEffect(isOnLiveTvRoute) resets it after navigation.
                                        returnRouteAfterLiveFullscreen = null
                                        pendingLiveLaunchChannel = null
                                        livePlaybackSession.setSessionActive(false)
                                        navigateToTopDestination(returnTarget)
                                    } else {
                                        isLiveFullscreen = full
                                    }
                                },
                                pendingLaunchChannel = pendingLiveLaunchChannel,
                                pendingLaunchNonce = pendingLiveLaunchNonce,
                                onConsumePendingLaunch = { pendingLiveLaunchChannel = null },
                                onRecordChannelWatched = { chKey ->
                                    iptvPrefsStore.recordChannelWatched(chKey)
                                },
                                onSelectCategory = { iptvViewModel.selectCategory(it) },
                                onSearchChange = { iptvViewModel.updateSearchQuery(it) },
                                onToggleFavorite = { channel, currentlyFav ->
                                    householdViewModel.toggleIptvFavorite(channel, currentlyFav)
                                },
                                onTogglePinCategory = { iptvPrefsStore.togglePinnedCategory(it) },
                                onToggleHideCategory = { iptvPrefsStore.toggleHiddenCategory(it) },
                                onUnhideAllCategories = { iptvPrefsStore.unhideAllCategories() },
                                onChangeViewMode = { iptvPrefsStore.setViewMode(it) },
                                onToggleLivePreview = { iptvPrefsStore.setShowLivePreview(it) },
                                onOpenMultiView = { ch ->
                                    returnRouteAfterLiveFullscreen = null
                                    isLiveFullscreen = false
                                    openMultiView(ch)
                                },
                                onOpenWebPortal = openWebPortal,
                                onRefresh = {
                                    iptvViewModel.syncSources(allIptvSources, forceRefresh = true)
                                },
                                onOpenSources = {
                                    navigateToTopDestination(SourcesRoute)
                                },
                                onChannelFocused = { ch ->
                                    iptvViewModel.ensureGuideLoadedForChannel(ch)
                                },
                                onPrefetchGuides = { visible, background ->
                                    iptvViewModel.prefetchGuidesForVisibleAndBackground(visible, background)
                                },
                                onPauseGuidePrefetch = {
                                    iptvViewModel.pauseBackgroundGuidePrefetch()
                                },
                                focusEntryNonce = contentFocusNonce
                            )
                        }

                        composable<SourcesRoute> {
                            BackHandler(enabled = currentDest?.hasRoute<SourcesRoute>() == true) {
                                navigateToTopDestination(HomeRoute)
                            }
                            val profilesList = (profilesState as? UiState.Success)?.data.orEmpty()
                            AddonsAndSourcesScreen(
                                activeProfile = currentProfile,
                                allProfiles = profilesList,
                                addonsState = addonsState,
                                iptvSourcesState = iptvSourcesState,
                                isBusy = isBusy,
                                onInstallAddon = { url, assigned, placement ->
                                    householdViewModel.installStremioAddon(url, assigned, placement)
                                },
                                onUpdateAddonVisibility = { addon, enabled, assigned, placement ->
                                    householdViewModel.updateAddonVisibility(addon, enabled, assigned, placement)
                                },
                                onDeleteAddon = { householdViewModel.deleteAddon(it) },
                                onSaveIptvSource = { id, name, type, srv, user, pass, m3u, epg, svcId ->
                                    if (id != null) {
                                        iptvViewModel.clearBlackoutSession(id)
                                    }
                                    householdViewModel.saveIptvSource(
                                        existingId = id,
                                        name = name,
                                        sourceType = type,
                                        serverUrl = srv,
                                        username = user,
                                        password = pass,
                                        m3uUrl = m3u,
                                        epgUrl = epg,
                                        serviceId = svcId
                                    )
                                },
                                onToggleIptvSource = { id, enabled ->
                                    if (!enabled) {
                                        iptvViewModel.clearBlackoutSession(id)
                                    }
                                    householdViewModel.toggleIptvSource(id, enabled)
                                },
                                onDeleteIptvSource = { id ->
                                    iptvViewModel.clearBlackoutSession(id)
                                    householdViewModel.deleteIptvSource(id)
                                },
                                onOpenWebPortal = openWebPortal,
                                onRefreshAll = {
                                    catalogViewModel.loadHomeCatalogs(
                                        addons = profileAddons,
                                        kidsMode = currentProfile.kidsMode,
                                        forceRefresh = true
                                    )
                                    catalogViewModel.loadDiscoverCatalogs(
                                        addons = profileAddons,
                                        kidsMode = currentProfile.kidsMode,
                                        forceRefresh = true
                                    )
                                    catalogViewModel.checkNewEpisodes(
                                        profileAddons,
                                        historyItemsForChecks,
                                        watchlistItemsForChecks,
                                        forceRefresh = true
                                    )
                                    iptvViewModel.syncSources(allIptvSources, forceRefresh = true)
                                },
                                onSwitchProfile = { householdViewModel.clearActiveProfile() },
                                onSignOut = handleSignOut,
                                blackoutStatuses = blackoutStatuses,
                                onDiscoverBlackoutServices = { backendUrl ->
                                    iptvViewModel.discoverBlackoutServices(backendUrl)
                                },
                                onVerifyBlackoutLogin = { backendUrl, svcId, user, pass ->
                                    iptvViewModel.verifyBlackoutLogin(backendUrl, svcId, user, pass)
                                },
                                onReconnectBlackoutSource = { src ->
                                    iptvViewModel.reconnectBlackoutSource(src, allIptvSources)
                                },
                                onSignOutBlackoutSession = { id ->
                                    iptvViewModel.clearBlackoutSession(id)
                                },
                                onConfigureBlackoutOriginals = { existing, enabled, profiles, placement, catalogIds ->
                                    householdViewModel.saveBlackoutOriginalsConfig(
                                        existingAddon = existing,
                                        enabled = enabled,
                                        assignedProfileIds = profiles,
                                        catalogPlacement = placement,
                                        enabledCatalogIds = catalogIds
                                    )
                                },
                                isLocalMode = isLocalMode,
                                focusEntryNonce = contentFocusNonce
                            )
                        }

                        composable<SettingsRoute> {
                            BackHandler(enabled = currentDest?.hasRoute<SettingsRoute>() == true) {
                                navigateToTopDestination(HomeRoute)
                            }
                            SettingsScreen(
                                activeProfile = currentProfile,
                                settings = kaiSettings,
                                settingsStore = kaiSettingsStore,
                                isLocalMode = isLocalMode,
                                onOpenSources = { navigateToTopDestination(SourcesRoute) },
                                onSwitchProfile = { householdViewModel.clearActiveProfile() },
                                onSignOut = handleSignOut,
                                appUpdateState = appUpdateState,
                                onCheckForUpdates = { updateController?.checkForUpdates(userInitiated = true) },
                                onStartAppUpdate = { updateController?.startUpdateFlow(updateFlowLauncher) },
                                onCompleteAppUpdate = { updateController?.completeDownloadedUpdate() },
                                onOpenPlayStore = {
                                    PlayInAppUpdateController.openPlayStoreListing(appContextForUpdate)
                                },
                                gitHubUpdateState = gitHubUpdateState,
                                onCheckGitHubUpdates = { gitHubUpdateController.checkManually(shellScope) },
                                onOpenGitHubUpdate = startGitHubInAppUpdate,
                                onShowGitHubUpdateDialog = { gitHubUpdateController.openDetailsDialog() },
                                isGooglePlayServicesAvailable = hasPlayServicesForUpdates,
                                focusEntryNonce = contentFocusNonce,
                                registeredDevices = registeredDevices,
                                currentDeviceId = currentDeviceId,
                                activeDeviceProfile = activeDeviceProfile,
                                accountAutoPlayDefaults = accountAutoPlayDefaults,
                                linkSpeedHintMbps = linkSpeedHintMbps,
                                onUpdateDeviceProfile = { updated ->
                                    if (updated.deviceId == currentDeviceId) {
                                        deviceIdentityStore.saveCachedDeviceProfile(currentUserId, updated)
                                    }
                                    householdViewModel.updateDeviceProfile(updated, silent = false)
                                },
                                onSaveAccountAutoPlayDefaults = { cfg ->
                                    deviceIdentityStore.saveCachedAccountDefaults(currentUserId, cfg)
                                    householdViewModel.saveAccountAutoPlayDefaults(cfg)
                                },
                                onRenameDevice = { devId, newName ->
                                    householdViewModel.renameDevice(devId, newName)
                                },
                                onResetDeviceToDefaults = { dev ->
                                    householdViewModel.resetDeviceToAccountDefaults(dev) { reset ->
                                        if (reset.deviceId == currentDeviceId) {
                                            deviceIdentityStore.saveCachedDeviceProfile(currentUserId, reset)
                                        }
                                    }
                                },
                                onRemoveDevice = { devId ->
                                    householdViewModel.removeRegisteredDevice(devId)
                                },
                                isRunningSpeedTest = isRunningSpeedTest,
                                lastSpeedTestResult = lastSpeedTestResult,
                                onRunSpeedTest = runDeviceSpeedTest
                            )
                        }

                        composable<MediaDetailRoute>(
                            exitTransition = {
                                if (targetState.destination.hasRoute<PlayerRoute>()) ExitTransition.None else fadeOut()
                            },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { ExitTransition.None }
                        ) { entry ->
                            BackHandler {
                                autoPlayFallbackNotice = null
                                navController.popBackStack()
                            }
                            val route = entry.toRoute<MediaDetailRoute>()
                            val addonsSignature = remember(profileAddons) {
                                profileAddons.joinToString("|") { "${it.id}:${it.manifestUrl}:${it.enabled}" }
                            }
                            var hasLoadedInitialDetail by rememberSaveable(route.mediaId, route.mediaType, route.episodeId) {
                                mutableStateOf(false)
                            }
                            var lastLoadedAddonsSignature by rememberSaveable(route.mediaId, route.mediaType, route.episodeId) {
                                mutableStateOf("")
                            }
                            LaunchedEffect(route.mediaId, route.mediaType, route.episodeId, addonsSignature) {
                                val alreadyLoadedSameMedia = hasLoadedInitialDetail &&
                                    lastLoadedAddonsSignature == addonsSignature &&
                                    catalogViewModel.hasLoadedMediaDetail(route.mediaType, route.mediaId)
                                if (!alreadyLoadedSameMedia) {
                                    hasLoadedInitialDetail = true
                                    lastLoadedAddonsSignature = addonsSignature
                                    catalogViewModel.loadMediaDetail(
                                        addons = profileAddons,
                                        type = route.mediaType,
                                        mediaId = route.mediaId,
                                        fallbackTitle = route.title,
                                        fallbackPoster = route.posterUrl,
                                        initialEpisodeId = route.episodeId
                                    )
                                }
                            }
                            val watchlistItems = (watchlistState as? UiState.Success)?.data.orEmpty()
                            val historyItems = (watchHistoryState as? UiState.Success)?.data.orEmpty()
                            val inWatchlist = watchlistItems.any { it.mediaId == route.mediaId }
                            val matchingHistory = historyItems.firstOrNull { it.mediaId == route.mediaId }

                            MediaDetailScreen(
                                detailState = detailState,
                                inWatchlist = inWatchlist,
                                historyEntry = matchingHistory,
                                onBack = {
                                    autoPlayFallbackNotice = null
                                    navController.popBackStack()
                                },
                                onToggleWatchlist = { mediaId, mediaType, title, posterUrl, year ->
                                    householdViewModel.toggleWatchlist(
                                        mediaId, mediaType, title, posterUrl, year, inWatchlist
                                    )
                                },
                                onToggleWatched = { mediaId, mediaType, title, posterUrl, backdropUrl, episodeId, episodeTitle, season, epNum, markWatched ->
                                    householdViewModel.toggleWatchedStatus(
                                        mediaId = mediaId,
                                        mediaType = mediaType,
                                        title = title,
                                        posterUrl = posterUrl,
                                        backdropUrl = backdropUrl,
                                        episodeId = episodeId,
                                        episodeTitle = episodeTitle,
                                        seasonNumber = season,
                                        episodeNumber = epNum,
                                        markAsWatched = markWatched
                                    )
                                },
                                onSelectEpisode = { videoId ->
                                    catalogViewModel.selectEpisodeAndLoadStreams(
                                        profileAddons, route.mediaType, videoId
                                    )
                                },
                                onPlayStream = launchPlayback,
                                onGoToAddons = {
                                    navigateToTopDestination(SourcesRoute)
                                },
                                deviceProfile = activeDeviceProfile,
                                linkSpeedHintMbps = linkSpeedHintMbps,
                                autoPlayFallbackNotice = autoPlayFallbackNotice,
                                onDismissAutoPlayNotice = { autoPlayFallbackNotice = null }
                            )
                        }

                        composable<PlayerRoute>(
                            enterTransition = { EnterTransition.None },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { ExitTransition.None }
                        ) {
                            val req = activePlaybackRequest
                            if (req != null) {
                                PlayerScreen(
                                    request = req,
                                    autoPlayNextEnabled = kaiSettings.autoPlayNextEpisode,
                                    onToggleAutoPlayNext = toggleAutoPlayNext,
                                    resolveNextEpisode = { current ->
                                        catalogViewModel.resolveNextEpisodePlayback(
                                            addons = profileAddons,
                                            currentRequest = current,
                                            deviceProfile = activeDeviceProfile,
                                            linkSpeedHintMbps = linkSpeedHintMbps
                                        )
                                    },
                                    onPlayNextEpisode = { nextReq ->
                                        activePlaybackRequest = nextReq
                                        if (!nextReq.isLive && nextReq.episodeId.isNotBlank()) {
                                            catalogViewModel.syncDetailSelectedEpisode(
                                                addons = profileAddons,
                                                type = nextReq.mediaType,
                                                mediaId = nextReq.mediaId,
                                                episodeId = nextReq.episodeId
                                            )
                                        }
                                    },
                                    onOpenNextEpisodeDetails = { nextEpisodeId ->
                                        if (catalogViewModel.hasLoadedMediaDetail(req.mediaType, req.mediaId)) {
                                            catalogViewModel.syncDetailSelectedEpisode(
                                                addons = profileAddons,
                                                type = req.mediaType,
                                                mediaId = req.mediaId,
                                                episodeId = nextEpisodeId
                                            )
                                            navController.popBackStack()
                                        } else {
                                            navController.popBackStack()
                                            navController.navigate(
                                                MediaDetailRoute(
                                                    mediaId = req.mediaId,
                                                    mediaType = req.mediaType,
                                                    title = req.title,
                                                    posterUrl = req.posterUrl,
                                                    episodeId = nextEpisodeId
                                                )
                                            ) {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    onSaveProgress = { posMs, durMs ->
                                        householdViewModel.savePlaybackProgress(req, posMs, durMs)
                                    },
                                    onBack = { navController.popBackStack() },
                                    liveChannels = allLiveChannels,
                                    favoriteChannelKeys = liveFavoriteKeys,
                                    recentChannelKeys = iptvPrefs.recentChannelKeys,
                                    previousChannelKey = iptvPrefs.previousChannelKey,
                                    onSwitchLiveChannel = { nextChannel ->
                                        iptvPrefsStore.recordChannelWatched(nextChannel.channelKey)
                                        iptvViewModel.ensureGuideLoadedForChannel(nextChannel)
                                        activePlaybackRequest = channelToPlaybackRequest(nextChannel)
                                    },
                                    onToggleLiveFavorite = { ch, currentlyFav ->
                                        householdViewModel.toggleIptvFavorite(ch, currentlyFav)
                                    },
                                    onOpenMultiView = { currentCh ->
                                        navController.popBackStack()
                                        openMultiView(currentCh)
                                    },
                                    livePlaybackSession = livePlaybackSession,
                                    autoPlayConfig = activeDeviceProfile.config,
                                    onMeasuredBandwidthSample = { sampleMbps ->
                                        val currentProfile = latestDeviceProfile
                                        val previousMbps = currentProfile.measuredSpeedMbps
                                        val smoothed = NetworkSpeedEstimator.recordPassiveSample(
                                            previousMbps = previousMbps,
                                            newSampleMbps = sampleMbps
                                        )
                                        // Only persist when initializing an unmeasured device or raising an underestimate.
                                        if (previousMbps <= 0.0 || smoothed >= previousMbps + 0.5) {
                                            val updated = currentProfile.copy(
                                                measuredSpeedMbps = smoothed,
                                                speedMeasuredAtMs = System.currentTimeMillis()
                                            )
                                            deviceIdentityStore.saveCachedDeviceProfile(currentUserId, updated)
                                            householdViewModel.updateDeviceProfile(updated, silent = true)
                                        }
                                    },
                                    onAllCandidatesFailed = { failureSummary ->
                                        autoPlayFallbackNotice = failureSummary
                                        navController.popBackStack()
                                    }
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }

                        composable<MultiViewRoute> { entry ->
                            val route = entry.toRoute<MultiViewRoute>()
                            MultiViewScreen(
                                allChannels = allLiveChannels,
                                favoriteKeys = liveFavoriteKeys,
                                initialChannelKey = route.initialChannelKey,
                                onOpenFullscreen = { ch ->
                                    navController.popBackStack()
                                    openLiveChannelInNewPlayer(ch, null)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<WebPortalRoute> { entry ->
                            val route = entry.toRoute<WebPortalRoute>()
                            WebPortalScreen(
                                title = route.title,
                                url = route.url,
                                onExit = { navController.popBackStack() },
                                onStremioDeepLink = { manifestUrl ->
                                    localDeepLinkAddonUrl = manifestUrl
                                }
                            )
                        }
                    }
                }

                if (useSideRail && !isInPlayer) {
                    val sidebarItems = TopDestinations.map { dest ->
                        val selected = currentDest?.hasRoute(dest.route::class) == true
                        TvSidebarNavItem(
                            route = dest.route,
                            label = stringResource(dest.labelRes),
                            selectedIcon = dest.selectedIcon,
                            unselectedIcon = dest.unselectedIcon,
                            selected = selected,
                            testTag = dest.testTag,
                            onClick = {
                                navigateToTopDestination(dest.route)
                                contentFocusNonce += 1L
                            }
                        )
                    }
                    val shouldRequestInitialHomeFocus =
                        appliedInitialSidebarFocusProfileId != currentProfile.id &&
                            (currentDest == null || currentDest.hasRoute<HomeRoute>())
                    TvCollapsibleSidebar(
                        profile = currentProfile,
                        items = sidebarItems,
                        onSwitchProfile = { householdViewModel.clearActiveProfile() },
                        requestInitialSelectedFocus = shouldRequestInitialHomeFocus,
                        onInitialSelectedFocusHandled = {
                            appliedInitialSidebarFocusProfileId = currentProfile.id
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .zIndex(10f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactTopProfileBar(
    profile: UserProfile,
    onSwitchProfile: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.background,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StreamSyncBrandBadge()
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = colors.surfaceVariant,
                modifier = Modifier
                    .noIndicationClickable(onClick = onSwitchProfile)
                    .testTag("top_switch_profile_button")
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileAvatarCircle(profile = profile, size = 28.dp)
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
