package com.example.data.settings

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.DevicePlaybackProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
private data class CachedDeviceProfileRecord(
    val deviceId: String,
    val displayName: String,
    val deviceType: String,
    val measuredSpeedMbps: Double = 0.0,
    val speedMeasuredAtMs: Long = 0L,
    val hardwareSummary: DeviceHardwareCapabilities = DeviceHardwareCapabilities(),
    val config: AutoPlayConfig = AutoPlayConfig(),
    val lastActiveAtMs: Long = 0L
)

/**
 * Generates and persists a stable locally stored device identifier in a dedicated SharedPreferences
 * file that is NEVER cleared on normal sign-out, profile switch, or app restarts.
 * Also maintains a lightweight per-account local cache of this device's playback settings and
 * account defaults for instant cold-start playback and offline resilience.
 */
class DeviceIdentityStore(context: Context) {
    private val identityPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(IDENTITY_PREFS_NAME, Context.MODE_PRIVATE)
    private val cachePrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(CACHE_PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getOrCreateDeviceId(): String {
        val existing = identityPrefs.getString(KEY_STABLE_DEVICE_ID, null)
            ?.trim()
            ?.takeIf { it.matches(VALID_ID_REGEX) }
        if (existing != null) return existing

        val generated = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        identityPrefs.edit().putString(KEY_STABLE_DEVICE_ID, generated).apply()
        return generated
    }

    fun defaultFriendlyDeviceName(formFactor: DeviceFormFactor): String {
        val model = Build.MODEL?.trim().orEmpty()
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val raw = when {
            model.isNotBlank() && manufacturer.isNotBlank() &&
                !model.startsWith(manufacturer, ignoreCase = true) ->
                "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
            model.isNotBlank() -> model
            else -> when (formFactor) {
                DeviceFormFactor.TV -> "Living Room TV"
                DeviceFormFactor.TABLET -> "Android Tablet"
                DeviceFormFactor.PHONE -> "Android Phone"
            }
        }
        return raw.take(45).ifBlank { "My Device" }
    }

    fun detectFormFactor(isTv: Boolean, smallestScreenWidthDp: Int = 0): DeviceFormFactor {
        return when {
            isTv -> DeviceFormFactor.TV
            smallestScreenWidthDp >= 600 -> DeviceFormFactor.TABLET
            else -> DeviceFormFactor.PHONE
        }
    }

    fun saveCachedDeviceProfile(userId: String, profile: DevicePlaybackProfile) {
        val key = deviceCacheKey(userId, profile.deviceId)
        val record = CachedDeviceProfileRecord(
            deviceId = profile.deviceId,
            displayName = profile.displayName,
            deviceType = profile.deviceType,
            measuredSpeedMbps = profile.measuredSpeedMbps,
            speedMeasuredAtMs = profile.speedMeasuredAtMs,
            hardwareSummary = profile.hardwareSummary,
            config = profile.config.normalized(),
            lastActiveAtMs = profile.lastActiveAtMs
        )
        cachePrefs.edit()
            .putString(key, json.encodeToString(CachedDeviceProfileRecord.serializer(), record))
            .apply()
    }

    fun loadCachedDeviceProfile(userId: String, deviceId: String): DevicePlaybackProfile? {
        val raw = cachePrefs.getString(deviceCacheKey(userId, deviceId), null) ?: return null
        return runCatching {
            val rec = json.decodeFromString(CachedDeviceProfileRecord.serializer(), raw)
            DevicePlaybackProfile(
                id = rec.deviceId,
                deviceId = rec.deviceId,
                displayName = rec.displayName,
                deviceType = rec.deviceType,
                measuredSpeedMbps = rec.measuredSpeedMbps,
                speedMeasuredAtMs = rec.speedMeasuredAtMs,
                hardwareSummary = rec.hardwareSummary.normalized(),
                config = rec.config.normalized(),
                lastActiveAtMs = rec.lastActiveAtMs
            )
        }.getOrNull()
    }

    fun saveCachedAccountDefaults(userId: String, config: AutoPlayConfig) {
        cachePrefs.edit()
            .putString(
                defaultsCacheKey(userId),
                json.encodeToString(AutoPlayConfig.serializer(), config.normalized())
            )
            .apply()
    }

    fun loadCachedAccountDefaults(userId: String): AutoPlayConfig? {
        val raw = cachePrefs.getString(defaultsCacheKey(userId), null) ?: return null
        return runCatching {
            json.decodeFromString(AutoPlayConfig.serializer(), raw).normalized()
        }.getOrNull()
    }

    private fun deviceCacheKey(userId: String, deviceId: String): String =
        "device_cfg_${sanitizeKeyPart(userId)}_${sanitizeKeyPart(deviceId)}"

    private fun defaultsCacheKey(userId: String): String =
        "acct_defaults_${sanitizeKeyPart(userId)}"

    private fun sanitizeKeyPart(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)

    companion object {
        internal const val IDENTITY_PREFS_NAME = "streamsync_device_identity"
        internal const val CACHE_PREFS_NAME = "streamsync_autoplay_cache"
        private const val KEY_STABLE_DEVICE_ID = "stable_device_id"
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{4,128}$")
    }
}
