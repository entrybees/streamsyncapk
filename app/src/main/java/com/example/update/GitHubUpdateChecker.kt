package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "GitHubUpdateChecker"
private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
private val VERSION_SEGMENT_REGEX = Regex("\\d+(?:\\.\\d+)*")

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkAssetUrl: String?,
    val apkAssetName: String?,
    val apkSizeBytes: Long?
) {
    val displayVersion: String
        get() = tagName.trim().ifBlank { releaseName.trim() }

    val preferredDownloadUrl: String
        get() = apkAssetUrl?.takeIf { it.isNotBlank() } ?: htmlUrl
}

sealed interface GitHubUpdateUiState {
    data object Idle : GitHubUpdateUiState
    data object Checking : GitHubUpdateUiState
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val latestRemoteTag: String? = null
    ) : GitHubUpdateUiState
    data class UpdateAvailable(
        val release: GitHubReleaseInfo
    ) : GitHubUpdateUiState
    data class NotConfigured(
        val message: String
    ) : GitHubUpdateUiState
    data class Error(
        val message: String
    ) : GitHubUpdateUiState
}

/**
 * Lightweight GitHub Releases update checker backed by OkHttp.
 *
 * Queries `https://api.github.com/repos/{owner}/{repo}/releases/latest`, compares the latest tag
 * against [BuildConfig.VERSION_NAME] / [BuildConfig.VERSION_CODE], and validates all returned
 * GitHub download URLs before opening them.
 */
class GitHubUpdateChecker(
    private val repoSlug: String = UpdateConfig.GITHUB_UPDATE_REPO,
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val apiBaseUrl: String = "https://api.github.com"
) {
    fun isConfigured(): Boolean = isValidRepoSlug(repoSlug)

    fun configuredRepo(): String = repoSlug.trim()

    suspend fun checkLatestRelease(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        userInitiated: Boolean = false
    ): GitHubUpdateUiState {
        val cleanRepo = repoSlug.trim()
        if (!isValidRepoSlug(cleanRepo)) {
            return if (userInitiated) {
                GitHubUpdateUiState.NotConfigured(
                    "Set GITHUB_UPDATE_REPO in UpdateConfig.kt (e.g. \"your-username/streamsync-sideload\") to enable GitHub update checks."
                )
            } else {
                GitHubUpdateUiState.Idle
            }
        }

        return withContext(Dispatchers.IO) {
            try {
                val url = "${apiBaseUrl.trimEnd('/')}/repos/$cleanRepo/releases/latest"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", "StreamSync-Sideload/$currentVersionName")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext if (userInitiated) {
                            val msg = when (response.code) {
                                404 -> "No public GitHub Release found for $cleanRepo. Make sure the repository is Public and has a published (non-draft, non-prerelease) release."
                                403 -> "GitHub API rate limit reached. Try again in a few minutes."
                                else -> "Update check failed (HTTP ${response.code})."
                            }
                            GitHubUpdateUiState.Error(msg)
                        } else {
                            GitHubUpdateUiState.Idle
                        }
                    }

                    val bodyStr = response.body?.string().orEmpty()
                    val release = parseReleaseJson(bodyStr)
                    if (release == null) {
                        return@withContext if (userInitiated) {
                            GitHubUpdateUiState.UpToDate(currentVersionName, currentVersionCode)
                        } else {
                            GitHubUpdateUiState.Idle
                        }
                    }

                    val versionCandidate = if (extractNumericSegments(release.tagName) != null) {
                        release.tagName
                    } else {
                        release.releaseName
                    }

                    if (isNewerVersion(versionCandidate, currentVersionName, currentVersionCode)) {
                        GitHubUpdateUiState.UpdateAvailable(release)
                    } else if (userInitiated) {
                        GitHubUpdateUiState.UpToDate(
                            currentVersionName = currentVersionName,
                            currentVersionCode = currentVersionCode,
                            latestRemoteTag = release.displayVersion
                        )
                    } else {
                        GitHubUpdateUiState.Idle
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "GitHub update check failed: ${t.message}")
                if (userInitiated) {
                    GitHubUpdateUiState.Error(
                        "Unable to reach GitHub Releases. Check your internet connection and try again."
                    )
                } else {
                    GitHubUpdateUiState.Idle
                }
            }
        }
    }

    companion object {
        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun isValidRepoSlug(repo: String): Boolean {
            val trimmed = repo.trim()
            return trimmed.isNotEmpty() && REPO_SLUG_REGEX.matches(trimmed)
        }

        /**
         * Ensures only HTTPS links hosted on official GitHub domains are opened for APK updates.
         */
        fun isTrustedGitHubUrl(rawUrl: String?): Boolean {
            if (rawUrl.isNullOrBlank()) return false
            val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
            if (!parsed.isHttps) return false
            val host = parsed.host.lowercase(Locale.US)
            return host == "github.com" ||
                host.endsWith(".github.com") ||
                host == "githubusercontent.com" ||
                host.endsWith(".githubusercontent.com")
        }

        fun parseReleaseJson(jsonBody: String): GitHubReleaseInfo? {
            if (jsonBody.isBlank()) return null
            val obj = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
                return null
            }
            val tagName = obj.optString("tag_name", "").trim()
            val htmlUrl = obj.optString("html_url", "").trim()
            if (tagName.isBlank() || !isTrustedGitHubUrl(htmlUrl)) {
                return null
            }
            val releaseName = obj.optString("name", "").trim().ifBlank { tagName }
            val releaseNotes = obj.optString("body", "").trim()

            var apkUrl: String? = null
            var apkName: String? = null
            var apkSize: Long? = null

            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "").trim()
                    val downloadUrl = asset.optString("browser_download_url", "").trim()
                    if (name.lowercase(Locale.US).endsWith(".apk") && isTrustedGitHubUrl(downloadUrl)) {
                        apkUrl = downloadUrl
                        apkName = name
                        val size = asset.optLong("size", -1L)
                        apkSize = if (size > 0L) size else null
                        break
                    }
                }
            }

            return GitHubReleaseInfo(
                tagName = tagName,
                releaseName = releaseName,
                releaseNotes = releaseNotes,
                htmlUrl = htmlUrl,
                apkAssetUrl = apkUrl,
                apkAssetName = apkName,
                apkSizeBytes = apkSize
            )
        }

        /**
         * Compares a GitHub release tag (e.g. `v50`, `v50.0`, `v50.1`, `release-50.2`, `v49.0-firetv`)
         * against the installed [currentVersionName] and [currentVersionCode].
         */
        fun isNewerVersion(
            remoteTag: String,
            currentVersionName: String = BuildConfig.VERSION_NAME,
            currentVersionCode: Int = BuildConfig.VERSION_CODE
        ): Boolean {
            val remoteParts = extractNumericSegments(remoteTag) ?: return false
            val currentNameParts = extractNumericSegments(currentVersionName)
            val currentParts = currentNameParts ?: listOf(currentVersionCode)

            val cmp = compareSegments(remoteParts, currentParts)
            if (cmp != 0) {
                return cmp > 0
            }

            // If remote tag has only a single integer (e.g., "v50") and currentVersionName was non-numeric,
            // fall back to direct versionCode check.
            if (currentNameParts == null && remoteParts.size == 1) {
                return remoteParts[0] > currentVersionCode
            }
            return false
        }

        internal fun extractNumericSegments(versionString: String): List<Int>? {
            val match = VERSION_SEGMENT_REGEX.find(versionString.trim()) ?: return null
            val parts = match.value.split('.').mapNotNull { it.toIntOrNull() }
            return parts.takeIf { it.isNotEmpty() }
        }

        private fun compareSegments(a: List<Int>, b: List<Int>): Int {
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val av = a.getOrElse(i) { 0 }
                val bv = b.getOrElse(i) { 0 }
                if (av != bv) return av.compareTo(bv)
            }
            return 0
        }

        fun formatFileSize(bytes: Long?): String? {
            if (bytes == null || bytes <= 0L) return null
            val mb = bytes.toDouble() / (1024.0 * 1024.0)
            return if (mb >= 1.0) {
                String.format(Locale.US, "%.1f MB", mb)
            } else {
                val kb = bytes.toDouble() / 1024.0
                String.format(Locale.US, "%.0f KB", kb)
            }
        }

        fun openDownloadUrl(context: Context, release: GitHubReleaseInfo): Boolean {
            val targetUrl = release.preferredDownloadUrl
            if (!isTrustedGitHubUrl(targetUrl)) {
                Log.w(TAG, "Refusing to open untrusted update URL.")
                return false
            }
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(viewIntent, "Open update link with").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(chooser)
                true
            }.getOrElse {
                runCatching {
                    context.startActivity(viewIntent)
                    true
                }.getOrElse { err ->
                    Log.w(TAG, "No activity available to open update URL: ${err.message}")
                    false
                }
            }
        }

        fun openReleasesPage(context: Context, repoSlug: String = UpdateConfig.GITHUB_UPDATE_REPO): Boolean {
            val clean = repoSlug.trim()
            if (!isValidRepoSlug(clean)) return false
            val url = "https://github.com/$clean/releases"
            if (!isTrustedGitHubUrl(url)) return false
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}

/**
 * Session-scoped state holder for GitHub Releases update checks and direct in-app APK downloads.
 * Ensures the automatic startup check runs at most once per app session while supporting manual
 * refreshes from Settings and direct Fire TV / Android APK installation without a browser.
 */
class GitHubUpdateController(
    private val checker: GitHubUpdateChecker = GitHubUpdateChecker()
) {
    private val _state = MutableStateFlow<GitHubUpdateUiState>(GitHubUpdateUiState.Idle)
    val state: StateFlow<GitHubUpdateUiState> = _state.asStateFlow()

    private val _bannerDismissed = MutableStateFlow(false)
    val bannerDismissed: StateFlow<Boolean> = _bannerDismissed.asStateFlow()

    private val _showDetailsDialog = MutableStateFlow(false)
    val showDetailsDialog: StateFlow<Boolean> = _showDetailsDialog.asStateFlow()

    private val _downloadState = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    val downloadState: StateFlow<ApkDownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var startupCheckStarted = false
    private var downloadJob: kotlinx.coroutines.Job? = null

    fun isConfigured(): Boolean = checker.isConfigured()

    fun configuredRepo(): String = checker.configuredRepo()

    fun checkOnStartup(scope: CoroutineScope) {
        if (startupCheckStarted || !checker.isConfigured()) return
        startupCheckStarted = true
        scope.launch {
            val result = checker.checkLatestRelease(userInitiated = false)
            if (result is GitHubUpdateUiState.UpdateAvailable) {
                _state.value = result
            }
        }
    }

    fun checkManually(scope: CoroutineScope) {
        _bannerDismissed.value = false
        _state.value = GitHubUpdateUiState.Checking
        scope.launch {
            val result = checker.checkLatestRelease(userInitiated = true)
            _state.value = result
        }
    }

    fun dismissBanner() {
        _bannerDismissed.value = true
    }

    fun openDetailsDialog() {
        _showDetailsDialog.value = true
    }

    fun closeDetailsDialog() {
        _showDetailsDialog.value = false
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.value = ApkDownloadState.Idle
    }

    fun downloadAndInstall(
        context: Context,
        scope: CoroutineScope,
        release: GitHubReleaseInfo
    ) {
        val appContext = context.applicationContext
        _showDetailsDialog.value = true

        // If already downloaded for this exact release, jump straight to install/permission step
        val existingReady = _downloadState.value
        if (existingReady is ApkDownloadState.ReadyToInstall &&
            existingReady.release.tagName == release.tagName &&
            existingReady.apkFile.exists()
        ) {
            triggerInstallOrPermission(appContext, release, existingReady.apkFile)
            return
        }
        if (existingReady is ApkDownloadState.NeedsInstallPermission &&
            existingReady.release.tagName == release.tagName &&
            existingReady.apkFile.exists()
        ) {
            triggerInstallOrPermission(appContext, release, existingReady.apkFile)
            return
        }

        if (release.apkAssetUrl.isNullOrBlank()) {
            _downloadState.value = ApkDownloadState.Error(
                release = release,
                message = "No .apk asset was attached to ${release.displayVersion} on GitHub."
            )
            return
        }

        downloadJob?.cancel()
        _downloadState.value = ApkDownloadState.Downloading(
            release = release,
            bytesDownloaded = 0L,
            totalBytes = release.apkSizeBytes ?: -1L
        )

        downloadJob = scope.launch {
            val result = GitHubApkInstaller.downloadReleaseApk(
                context = appContext,
                release = release,
                onProgress = { downloaded, total ->
                    _downloadState.value = ApkDownloadState.Downloading(
                        release = release,
                        bytesDownloaded = downloaded,
                        totalBytes = total
                    )
                }
            )
            result.onSuccess { apkFile ->
                triggerInstallOrPermission(appContext, release, apkFile)
            }.onFailure { err ->
                _downloadState.value = ApkDownloadState.Error(
                    release = release,
                    message = err.message ?: "Update download failed."
                )
            }
        }
    }

    fun triggerInstallOrPermission(
        context: Context,
        release: GitHubReleaseInfo,
        apkFile: java.io.File
    ) {
        val appContext = context.applicationContext
        if (!apkFile.exists()) {
            _downloadState.value = ApkDownloadState.Error(
                release = release,
                message = "Downloaded update file expired. Tap Retry Download to fetch it again."
            )
            return
        }

        if (!GitHubApkInstaller.canRequestPackageInstalls(appContext)) {
            _downloadState.value = ApkDownloadState.NeedsInstallPermission(release, apkFile)
            return
        }

        _downloadState.value = ApkDownloadState.ReadyToInstall(release, apkFile)
        GitHubApkInstaller.launchApkInstaller(appContext, apkFile).onFailure { err ->
            _downloadState.value = ApkDownloadState.Error(
                release = release,
                message = err.message ?: "Could not launch the system installer."
            )
        }
    }

    fun openInstallPermissionSettings(context: Context): Boolean {
        return GitHubApkInstaller.openInstallUnknownAppsSettings(context.applicationContext)
    }

    fun openUpdate(context: Context, release: GitHubReleaseInfo): Boolean {
        return GitHubUpdateChecker.openDownloadUrl(context, release)
    }
}
