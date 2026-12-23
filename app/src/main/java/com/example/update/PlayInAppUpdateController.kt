package com.example.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.example.BuildConfig
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallState
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val versionName: String, val versionCode: Int) : AppUpdateUiState
    data class Available(
        val availableVersionCode: Int,
        val isFlexibleAllowed: Boolean,
        val isImmediateAllowed: Boolean
    ) : AppUpdateUiState
    data class Downloading(val progressPercent: Int?) : AppUpdateUiState
    data object Downloaded : AppUpdateUiState
    data class Unavailable(val message: String) : AppUpdateUiState
}

/**
 * Wraps Google Play's official In-App Updates API ([AppUpdateManager]) with lifecycle-safe
 * flexible download monitoring, TV/phone fallback to the Play Store listing, and pure state mapping.
 */
class PlayInAppUpdateController(
    private val appContext: Context,
    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(appContext.applicationContext)
) {
    private val _state = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private val _bannerDismissed = MutableStateFlow(false)
    val bannerDismissed: StateFlow<Boolean> = _bannerDismissed.asStateFlow()

    @Volatile
    private var latestUpdateInfo: AppUpdateInfo? = null
    private var listenerRegistered = false

    private val installStateListener = InstallStateUpdatedListener { installState ->
        handleInstallState(installState)
    }

    fun startMonitoring() {
        if (!listenerRegistered) {
            runCatching {
                appUpdateManager.registerListener(installStateListener)
                listenerRegistered = true
            }
        }
    }

    fun stopMonitoring() {
        if (listenerRegistered) {
            runCatching {
                appUpdateManager.unregisterListener(installStateListener)
            }
            listenerRegistered = false
        }
    }

    fun checkForUpdates(userInitiated: Boolean) {
        if (userInitiated) {
            _bannerDismissed.value = false
            _state.value = AppUpdateUiState.Checking
        }

        runCatching {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    latestUpdateInfo = info
                    val mapped = mapUpdateAvailability(
                        updateAvailability = info.updateAvailability(),
                        installStatus = info.installStatus(),
                        availableVersionCode = info.availableVersionCode(),
                        isFlexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
                        isImmediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
                        userInitiated = userInitiated
                    )
                    _state.value = mapped
                    if (mapped is AppUpdateUiState.Downloaded) {
                        _bannerDismissed.value = false
                    }
                }
                .addOnFailureListener {
                    if (userInitiated) {
                        _state.value = AppUpdateUiState.Unavailable(
                            "Unable to reach Google Play In-App Updates. You can check the Play Store directly."
                        )
                    } else if (_state.value is AppUpdateUiState.Checking) {
                        _state.value = AppUpdateUiState.Idle
                    }
                }
        }.onFailure {
            if (userInitiated) {
                _state.value = AppUpdateUiState.Unavailable(
                    "Google Play update check is unavailable on this device."
                )
            }
        }
    }

    fun startUpdateFlow(
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        onFallbackToPlayStore: () -> Unit = { openPlayStoreListing(appContext) }
    ) {
        val info = latestUpdateInfo
        if (info == null) {
            onFallbackToPlayStore()
            return
        }
        val updateType = when {
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> {
                onFallbackToPlayStore()
                return
            }
        }
        val options = AppUpdateOptions.newBuilder(updateType).build()
        val launched = runCatching {
            appUpdateManager.startUpdateFlowForResult(info, launcher, options)
        }.getOrDefault(false)

        if (!launched) {
            onFallbackToPlayStore()
        }
    }

    fun onUpdateFlowResult(resultCode: Int) {
        if (resultCode == Activity.RESULT_CANCELED) {
            // Keep state clean if user dismissed the Play prompt
            if (_state.value is AppUpdateUiState.Downloading) {
                checkForUpdates(userInitiated = false)
            }
        }
    }

    fun completeDownloadedUpdate() {
        runCatching {
            appUpdateManager.completeUpdate()
        }
    }

    fun dismissBanner() {
        _bannerDismissed.value = true
    }

    internal fun handleInstallState(installState: InstallState) {
        _state.value = mapInstallStatus(
            status = installState.installStatus(),
            bytesDownloaded = installState.bytesDownloaded(),
            totalBytesToDownload = installState.totalBytesToDownload(),
            currentState = _state.value
        )
        if (_state.value is AppUpdateUiState.Downloaded) {
            _bannerDismissed.value = false
        }
    }

    companion object {
        fun mapUpdateAvailability(
            updateAvailability: Int,
            installStatus: Int,
            availableVersionCode: Int,
            isFlexibleAllowed: Boolean,
            isImmediateAllowed: Boolean,
            userInitiated: Boolean,
            currentVersionName: String = BuildConfig.VERSION_NAME,
            currentVersionCode: Int = BuildConfig.VERSION_CODE
        ): AppUpdateUiState {
            if (installStatus == InstallStatus.DOWNLOADED) {
                return AppUpdateUiState.Downloaded
            }
            if (installStatus == InstallStatus.DOWNLOADING || installStatus == InstallStatus.PENDING) {
                return AppUpdateUiState.Downloading(progressPercent = null)
            }
            val isAvailable = updateAvailability == UpdateAvailability.UPDATE_AVAILABLE ||
                updateAvailability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            if (isAvailable && (isFlexibleAllowed || isImmediateAllowed)) {
                return AppUpdateUiState.Available(
                    availableVersionCode = availableVersionCode,
                    isFlexibleAllowed = isFlexibleAllowed,
                    isImmediateAllowed = isImmediateAllowed
                )
            }
            return if (userInitiated) {
                AppUpdateUiState.UpToDate(
                    versionName = currentVersionName,
                    versionCode = currentVersionCode
                )
            } else {
                AppUpdateUiState.Idle
            }
        }

        fun mapInstallStatus(
            status: Int,
            bytesDownloaded: Long,
            totalBytesToDownload: Long,
            currentState: AppUpdateUiState
        ): AppUpdateUiState {
            return when (status) {
                InstallStatus.PENDING -> AppUpdateUiState.Downloading(progressPercent = 0)
                InstallStatus.DOWNLOADING -> {
                    val pct = if (totalBytesToDownload > 0L) {
                        ((bytesDownloaded * 100L) / totalBytesToDownload).toInt().coerceIn(0, 100)
                    } else {
                        null
                    }
                    AppUpdateUiState.Downloading(progressPercent = pct)
                }
                InstallStatus.DOWNLOADED -> AppUpdateUiState.Downloaded
                InstallStatus.INSTALLED -> AppUpdateUiState.UpToDate(
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE
                )
                InstallStatus.FAILED -> AppUpdateUiState.Unavailable(
                    "Update download failed. Try again or open Google Play."
                )
                InstallStatus.CANCELED -> AppUpdateUiState.Idle
                else -> currentState
            }
        }

        fun openPlayStoreListing(context: Context) {
            val pkg = context.packageName
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(marketIntent) }
                .onFailure { runCatching { context.startActivity(webIntent) } }
        }
    }
}
