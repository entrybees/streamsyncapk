package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

private const val INSTALLER_TAG = "GitHubApkInstaller"
private const val UPDATES_SUBDIR = "updates"
private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
private const val MAX_REDIRECT_HOPS = 5

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val release: GitHubReleaseInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ApkDownloadState {
        val progressFraction: Float?
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class NeedsInstallPermission(
        val release: GitHubReleaseInfo,
        val apkFile: File? = null
    ) : ApkDownloadState

    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkFile: File
    ) : ApkDownloadState

    data class Error(
        val release: GitHubReleaseInfo,
        val message: String
    ) : ApkDownloadState
}

/**
 * Downloads verified GitHub Release APKs directly inside the app and launches the native
 * Android / Fire OS package installer via a scoped [FileProvider], avoiding Amazon Silk browser.
 */
object GitHubApkInstaller {

    private val downloadHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun downloadReleaseApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
        httpClient: OkHttpClient = downloadHttpClient,
        allowUntrustedHostForTesting: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        val initialUrl = release.apkAssetUrl?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(
                IllegalStateException("This GitHub release does not have an attached .apk file.")
            )

        if (!allowUntrustedHostForTesting && !GitHubUpdateChecker.isTrustedGitHubUrl(initialUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("Refusing to download APK from an untrusted URL.")
            )
        }

        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
        // Remove previous downloaded APKs to keep Fire TV storage tidy
        updatesDir.listFiles()?.forEach { old ->
            runCatching { old.delete() }
        }

        val finalFile = expectedApkFile(context, release)
        val partFile = File(updatesDir, "${finalFile.name}.part")

        try {
            val response = executeFollowingTrustedRedirects(
                httpClient = httpClient,
                initialUrl = initialUrl,
                allowUntrustedHostForTesting = allowUntrustedHostForTesting
            )

            response.use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Download failed (HTTP ${resp.code}). Please try again.")
                    )
                }

                val body = resp.body
                    ?: return@withContext Result.failure(
                        IllegalStateException("Empty response received while downloading update.")
                    )
                val totalBytes = body.contentLength().takeIf { it > 0L }
                    ?: release.apkSizeBytes
                    ?: -1L

                var downloaded = 0L
                var lastProgressEmitAt = 0L
                val buffer = ByteArray(32 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            if (!coroutineContext.isActive) {
                                throw CancellationException("APK download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastProgressEmitAt >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastProgressEmitAt = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                if (!isValidApkArchiveHeader(partFile)) {
                    runCatching { partFile.delete() }
                    return@withContext Result.failure(
                        IllegalStateException("Downloaded file was not a valid APK package. Please retry.")
                    )
                }

                if (finalFile.exists()) {
                    finalFile.delete()
                }
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded)
                Result.success(finalFile)
            }
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            Log.w(INSTALLER_TAG, "APK download failed: ${t.message}")
            Result.failure(
                IllegalStateException(
                    t.message?.takeIf { it.isNotBlank() }
                        ?: "Unable to download update. Check your Wi-Fi connection and try again."
                )
            )
        }
    }

    private fun executeFollowingTrustedRedirects(
        httpClient: OkHttpClient,
        initialUrl: String,
        allowUntrustedHostForTesting: Boolean
    ): okhttp3.Response {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECT_HOPS) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "StreamSync-Sideload/${BuildConfig.VERSION_NAME}")
                .header("Accept", "application/octet-stream, application/vnd.android.package-archive, */*")
                .get()
                .build()

            val response = httpClient.newCall(request).execute()
            val code = response.code
            if (code in 300..399) {
                val location = response.header("Location")?.trim()
                response.close()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Update server returned an incomplete redirect.")
                }
                val resolved = request.url.resolve(location)?.toString()
                    ?: throw IllegalStateException("Update server returned an invalid redirect URL.")
                if (!allowUntrustedHostForTesting && !GitHubUpdateChecker.isTrustedGitHubUrl(resolved)) {
                    throw IllegalStateException("Blocked redirect to untrusted host during update download.")
                }
                currentUrl = resolved
                continue
            }
            return response
        }
        throw IllegalStateException("Too many redirects while downloading update.")
    }

    internal fun expectedApkFile(context: Context, release: GitHubReleaseInfo): File {
        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR)
        val safeTag = release.tagName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(40)
            .ifBlank { "latest" }
        return File(updatesDir, "streamsync-$safeTag.apk")
    }

    fun findCachedValidApk(context: Context, release: GitHubReleaseInfo): File? {
        val file = expectedApkFile(context, release)
        if (!isValidApkArchiveHeader(file)) return null
        val expectedSize = release.apkSizeBytes
        if (expectedSize != null && expectedSize > 0L && file.length() != expectedSize) {
            return null
        }
        return file
    }

    internal fun isValidApkArchiveHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        val header = ByteArray(4)
        file.inputStream().use { input ->
            if (input.read(header) < 4) return false
        }
        return header[0] == 'P'.code.toByte() &&
            header[1] == 'K'.code.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun openInstallUnknownAppsSettings(context: Context): Boolean {
        val packageUri = Uri.parse("package:${context.packageName}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val unknownSourcesIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching {
                context.startActivity(unknownSourcesIntent)
                true
            }.getOrDefault(false)
            if (opened) return true
        }

        // Fire OS fallback: open App Details settings if Manage Unknown App Sources is unavailable
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(detailsIntent)
            true
        }.getOrDefault(false)
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
        if (!apkFile.exists()) {
            return Result.failure(IllegalStateException("Downloaded APK file is no longer available. Please download again."))
        }
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }.onFailure { err ->
            Log.w(INSTALLER_TAG, "Failed to launch Android package installer: ${err.message}")
        }
    }
}
