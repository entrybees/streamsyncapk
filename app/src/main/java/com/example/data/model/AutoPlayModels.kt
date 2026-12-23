package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable

enum class VideoFormatPreference(val label: String, val shortBadge: String) {
    DOLBY_VISION("Dolby Vision", "DV"),
    HDR10_PLUS("HDR10+", "HDR10+"),
    HDR10("HDR10", "HDR10"),
    HLG("HLG", "HLG"),
    SDR("SDR (Standard)", "SDR");

    companion object {
        val DEFAULT_ORDER: List<String> = entries.map { it.name }

        fun fromNameOrNull(raw: String?): VideoFormatPreference? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }

        fun sanitizeOrder(raw: List<String>): List<String> {
            val valid = raw.mapNotNull { fromNameOrNull(it)?.name }.distinct()
            val missing = DEFAULT_ORDER.filterNot { it in valid }
            return (valid + missing).take(entries.size)
        }
    }
}

enum class ResolutionCap(val label: String, val maxHeightPx: Int) {
    UHD_4K("4K UHD (2160p)", 2160),
    FHD_1080P("Full HD (1080p)", 1080),
    HD_720P("HD (720p)", 720),
    SD_480P("SD (480p)", 480);

    companion object {
        fun fromName(raw: String?): ResolutionCap =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UHD_4K
    }
}

enum class AudioFormatPreference(val label: String, val shortBadge: String) {
    DOLBY_ATMOS("Dolby Atmos", "Atmos"),
    DOLBY_TRUEHD("Dolby TrueHD", "TrueHD"),
    DTS_HD_MA("DTS-HD Master Audio", "DTS-HD MA"),
    EAC3("Dolby Digital+ (E-AC3)", "E-AC3"),
    AC3("Dolby Digital (AC3)", "AC3"),
    DTS("DTS", "DTS"),
    AAC("AAC Stereo / 5.1", "AAC");

    companion object {
        val DEFAULT_ORDER: List<String> = listOf(
            DOLBY_ATMOS.name,
            DOLBY_TRUEHD.name,
            DTS_HD_MA.name,
            EAC3.name,
            AC3.name,
            DTS.name,
            AAC.name
        )

        fun fromNameOrNull(raw: String?): AudioFormatPreference? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }

        fun sanitizeOrder(raw: List<String>): List<String> {
            val valid = raw.mapNotNull { fromNameOrNull(it)?.name }.distinct()
            val missing = DEFAULT_ORDER.filterNot { it in valid }
            return (valid + missing).take(entries.size)
        }
    }
}

enum class RemuxPolicy(val label: String, val description: String) {
    EXCLUDE("Exclude Remux", "Never automatically select remux files"),
    ALLOW_WITHIN_LIMITS("Allow Within Limits", "Allow remux if it fits file-size and speed limits"),
    PRIORITIZE_WHEN_SUITABLE("Prioritize Remux", "Prefer remux when within size, network, and device limits");

    companion object {
        fun fromName(raw: String?): RemuxPolicy =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ALLOW_WITHIN_LIMITS
    }
}

enum class UnknownLanguagePolicy(val label: String, val description: String) {
    ALLOW("Allow Unknown", "Permit streams whose audio language cannot be determined"),
    SKIP("Skip Unknown", "Skip streams unless a permitted audio language is detected");

    companion object {
        fun fromName(raw: String?): UnknownLanguagePolicy =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ALLOW
    }
}

enum class SubtitleMode(val label: String, val description: String) {
    ALWAYS_ON("Always On", "Enable preferred subtitles automatically"),
    FORCED_ONLY("Forced Only", "Only show forced/foreign-dialogue subtitles"),
    ALWAYS_OFF("Always Off", "Keep subtitles disabled by default");

    companion object {
        fun fromName(raw: String?): SubtitleMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FORCED_ONLY
    }
}

enum class DeviceFormFactor(val key: String, val label: String) {
    TV("tv", "Google TV / Android TV"),
    TABLET("tablet", "Tablet"),
    PHONE("phone", "Android Phone");

    companion object {
        fun fromKey(raw: String?): DeviceFormFactor =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: PHONE
    }
}

data class AutoPlayLanguageChoice(
    val code: String,
    val label: String
)

val AutoPlayLanguageCatalog: List<AutoPlayLanguageChoice> = listOf(
    AutoPlayLanguageChoice("en", "English"),
    AutoPlayLanguageChoice("es", "Spanish"),
    AutoPlayLanguageChoice("fr", "French"),
    AutoPlayLanguageChoice("de", "German"),
    AutoPlayLanguageChoice("it", "Italian"),
    AutoPlayLanguageChoice("pt", "Portuguese"),
    AutoPlayLanguageChoice("ja", "Japanese"),
    AutoPlayLanguageChoice("ko", "Korean"),
    AutoPlayLanguageChoice("zh", "Chinese"),
    AutoPlayLanguageChoice("hi", "Hindi"),
    AutoPlayLanguageChoice("ru", "Russian"),
    AutoPlayLanguageChoice("pl", "Polish"),
    AutoPlayLanguageChoice("tr", "Turkish"),
    AutoPlayLanguageChoice("ar", "Arabic"),
    AutoPlayLanguageChoice("nl", "Dutch"),
    AutoPlayLanguageChoice("sv", "Swedish"),
    AutoPlayLanguageChoice("uk", "Ukrainian")
)

fun autoPlayLanguageLabel(code: String): String {
    val clean = code.trim().lowercase()
    return AutoPlayLanguageCatalog.firstOrNull { it.code == clean }?.label
        ?: clean.uppercase().ifBlank { "Unknown" }
}

@Keep
@IgnoreExtraProperties
@Serializable
data class AutoPlayConfig(
    val autoPlayEnabled: Boolean = true,
    val autoFallbackEnabled: Boolean = true,
    val maxResolution: String = ResolutionCap.UHD_4K.name,
    val videoFormatPriority: List<String> = VideoFormatPreference.DEFAULT_ORDER,
    val maxMovieSizeGb: Double = 25.0,
    val maxEpisodeSizeGb: Double = 8.0,
    val remuxPolicy: String = RemuxPolicy.ALLOW_WITHIN_LIMITS.name,
    val networkBandwidthCapMbps: Double = 0.0,
    val networkSafetyMarginPercent: Int = 25,
    val bitrateHeadroomMultiplier: Double = 1.35,
    val sustainedBufferingFallbackSec: Int = 12,
    val audioFormatPriority: List<String> = AudioFormatPreference.DEFAULT_ORDER,
    val preferredAudioLanguages: List<String> = listOf("en"),
    val excludedAudioLanguages: List<String> = emptyList(),
    val unknownAudioLanguagePolicy: String = UnknownLanguagePolicy.ALLOW.name,
    val preferredSubtitleLanguage: String = "en",
    val subtitleMode: String = SubtitleMode.FORCED_ONLY.name,
    val preferSubtitlesMatchingAudio: Boolean = false
) {
    fun normalized(): AutoPlayConfig {
        val cleanPreferred = preferredAudioLanguages
            .map { it.trim().lowercase() }
            .filter { it.length in 2..8 }
            .distinct()
            .take(12)
            .ifEmpty { listOf("en") }
        val cleanExcluded = excludedAudioLanguages
            .map { it.trim().lowercase() }
            .filter { it.length in 2..8 }
            .distinct()
            .take(20)
        return copy(
            maxResolution = ResolutionCap.fromName(maxResolution).name,
            videoFormatPriority = VideoFormatPreference.sanitizeOrder(videoFormatPriority),
            maxMovieSizeGb = maxMovieSizeGb.coerceIn(0.0, 500.0),
            maxEpisodeSizeGb = maxEpisodeSizeGb.coerceIn(0.0, 200.0),
            remuxPolicy = RemuxPolicy.fromName(remuxPolicy).name,
            networkBandwidthCapMbps = networkBandwidthCapMbps.coerceIn(0.0, 10_000.0),
            networkSafetyMarginPercent = networkSafetyMarginPercent.coerceIn(5, 70),
            bitrateHeadroomMultiplier = bitrateHeadroomMultiplier.coerceIn(1.0, 3.0),
            sustainedBufferingFallbackSec = sustainedBufferingFallbackSec.coerceIn(5, 45),
            audioFormatPriority = AudioFormatPreference.sanitizeOrder(audioFormatPriority),
            preferredAudioLanguages = cleanPreferred,
            excludedAudioLanguages = cleanExcluded,
            unknownAudioLanguagePolicy = UnknownLanguagePolicy.fromName(unknownAudioLanguagePolicy).name,
            preferredSubtitleLanguage = preferredSubtitleLanguage.trim().lowercase().take(12).ifBlank { "en" },
            subtitleMode = SubtitleMode.fromName(subtitleMode).name
        )
    }

    fun toFirestoreMap(): Map<String, Any> {
        val safe = normalized()
        return mapOf(
            "autoPlayEnabled" to safe.autoPlayEnabled,
            "autoFallbackEnabled" to safe.autoFallbackEnabled,
            "maxResolution" to safe.maxResolution,
            "videoFormatPriority" to safe.videoFormatPriority,
            "maxMovieSizeGb" to safe.maxMovieSizeGb,
            "maxEpisodeSizeGb" to safe.maxEpisodeSizeGb,
            "remuxPolicy" to safe.remuxPolicy,
            "networkBandwidthCapMbps" to safe.networkBandwidthCapMbps,
            "networkSafetyMarginPercent" to safe.networkSafetyMarginPercent,
            "bitrateHeadroomMultiplier" to safe.bitrateHeadroomMultiplier,
            "sustainedBufferingFallbackSec" to safe.sustainedBufferingFallbackSec,
            "audioFormatPriority" to safe.audioFormatPriority,
            "preferredAudioLanguages" to safe.preferredAudioLanguages,
            "excludedAudioLanguages" to safe.excludedAudioLanguages,
            "unknownAudioLanguagePolicy" to safe.unknownAudioLanguagePolicy,
            "preferredSubtitleLanguage" to safe.preferredSubtitleLanguage,
            "subtitleMode" to safe.subtitleMode,
            "preferSubtitlesMatchingAudio" to safe.preferSubtitlesMatchingAudio
        )
    }

    companion object {
        fun fromFirestoreMap(raw: Map<String, Any?>?): AutoPlayConfig {
            if (raw == null) return AutoPlayConfig()
            val defaults = AutoPlayConfig()
            return AutoPlayConfig(
                autoPlayEnabled = (raw["autoPlayEnabled"] as? Boolean) ?: defaults.autoPlayEnabled,
                autoFallbackEnabled = (raw["autoFallbackEnabled"] as? Boolean) ?: defaults.autoFallbackEnabled,
                maxResolution = (raw["maxResolution"] as? String) ?: defaults.maxResolution,
                videoFormatPriority = (raw["videoFormatPriority"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.takeIf { it.isNotEmpty() }
                    ?: defaults.videoFormatPriority,
                maxMovieSizeGb = (raw["maxMovieSizeGb"] as? Number)?.toDouble() ?: defaults.maxMovieSizeGb,
                maxEpisodeSizeGb = (raw["maxEpisodeSizeGb"] as? Number)?.toDouble() ?: defaults.maxEpisodeSizeGb,
                remuxPolicy = (raw["remuxPolicy"] as? String) ?: defaults.remuxPolicy,
                networkBandwidthCapMbps = (raw["networkBandwidthCapMbps"] as? Number)?.toDouble()
                    ?: defaults.networkBandwidthCapMbps,
                networkSafetyMarginPercent = (raw["networkSafetyMarginPercent"] as? Number)?.toInt()
                    ?: defaults.networkSafetyMarginPercent,
                bitrateHeadroomMultiplier = (raw["bitrateHeadroomMultiplier"] as? Number)?.toDouble()
                    ?: defaults.bitrateHeadroomMultiplier,
                sustainedBufferingFallbackSec = (raw["sustainedBufferingFallbackSec"] as? Number)?.toInt()
                    ?: defaults.sustainedBufferingFallbackSec,
                audioFormatPriority = (raw["audioFormatPriority"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.takeIf { it.isNotEmpty() }
                    ?: defaults.audioFormatPriority,
                preferredAudioLanguages = (raw["preferredAudioLanguages"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.takeIf { it.isNotEmpty() }
                    ?: defaults.preferredAudioLanguages,
                excludedAudioLanguages = (raw["excludedAudioLanguages"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?: defaults.excludedAudioLanguages,
                unknownAudioLanguagePolicy = (raw["unknownAudioLanguagePolicy"] as? String)
                    ?: defaults.unknownAudioLanguagePolicy,
                preferredSubtitleLanguage = (raw["preferredSubtitleLanguage"] as? String)
                    ?: defaults.preferredSubtitleLanguage,
                subtitleMode = (raw["subtitleMode"] as? String) ?: defaults.subtitleMode,
                preferSubtitlesMatchingAudio = (raw["preferSubtitlesMatchingAudio"] as? Boolean)
                    ?: defaults.preferSubtitlesMatchingAudio
            ).normalized()
        }
    }
}

@Keep
@IgnoreExtraProperties
@Serializable
data class DeviceHardwareCapabilities(
    val maxDisplayWidth: Int = 1920,
    val maxDisplayHeight: Int = 1080,
    val supportsDolbyVision: Boolean = false,
    val supportedDolbyVisionProfiles: List<Int> = emptyList(),
    val supportsHdr10: Boolean = false,
    val supportsHdr10Plus: Boolean = false,
    val supportsHlg: Boolean = false,
    val supportsHevcHardware: Boolean = true,
    val supportsAv1Hardware: Boolean = false,
    val supportsVp9Hardware: Boolean = true,
    val supportedAudioFormats: List<String> = listOf(
        AudioFormatPreference.AAC.name,
        AudioFormatPreference.AC3.name,
        AudioFormatPreference.EAC3.name
    ),
    val supportsAudioPassthrough: Boolean = false,
    val probedAtMs: Long = 0L
) {
    val maxResolutionLabel: String
        get() = when {
            maxDisplayHeight >= 2100 || maxDisplayWidth >= 3800 -> "4K UHD"
            maxDisplayHeight >= 1000 || maxDisplayWidth >= 1900 -> "1080p FHD"
            maxDisplayHeight >= 700 -> "720p HD"
            else -> "${maxDisplayHeight}p"
        }

    fun summaryBadges(): List<String> = buildList {
        add(maxResolutionLabel)
        if (supportsDolbyVision) {
            val profiles = supportedDolbyVisionProfiles.takeIf { it.isNotEmpty() }
                ?.joinToString("/") { "P$it" }
            add(if (profiles != null) "Dolby Vision ($profiles)" else "Dolby Vision")
        }
        if (supportsHdr10Plus) add("HDR10+")
        else if (supportsHdr10) add("HDR10")
        if (supportsHevcHardware) add("HEVC HW")
        if (supportsAv1Hardware) add("AV1 HW")
        if (AudioFormatPreference.DOLBY_ATMOS.name in supportedAudioFormats) add("Atmos")
        if (AudioFormatPreference.DOLBY_TRUEHD.name in supportedAudioFormats) add("TrueHD")
        if (AudioFormatPreference.DTS_HD_MA.name in supportedAudioFormats) add("DTS-HD")
        if (supportsAudioPassthrough) add("HDMI Passthrough")
    }

    fun normalized(): DeviceHardwareCapabilities = copy(
        maxDisplayWidth = maxDisplayWidth.coerceIn(320, 15360),
        maxDisplayHeight = maxDisplayHeight.coerceIn(240, 8640),
        supportedDolbyVisionProfiles = supportedDolbyVisionProfiles
            .filter { it in 0..20 }
            .distinct()
            .sorted()
            .take(12),
        supportedAudioFormats = supportedAudioFormats
            .mapNotNull { AudioFormatPreference.fromNameOrNull(it)?.name }
            .distinct()
            .ifEmpty { listOf(AudioFormatPreference.AAC.name) }
            .take(12),
        probedAtMs = probedAtMs.coerceAtLeast(0L)
    )

    fun toFirestoreMap(): Map<String, Any> {
        val safe = normalized()
        return mapOf(
            "maxDisplayWidth" to safe.maxDisplayWidth,
            "maxDisplayHeight" to safe.maxDisplayHeight,
            "supportsDolbyVision" to safe.supportsDolbyVision,
            "supportedDolbyVisionProfiles" to safe.supportedDolbyVisionProfiles,
            "supportsHdr10" to safe.supportsHdr10,
            "supportsHdr10Plus" to safe.supportsHdr10Plus,
            "supportsHlg" to safe.supportsHlg,
            "supportsHevcHardware" to safe.supportsHevcHardware,
            "supportsAv1Hardware" to safe.supportsAv1Hardware,
            "supportsVp9Hardware" to safe.supportsVp9Hardware,
            "supportedAudioFormats" to safe.supportedAudioFormats,
            "supportsAudioPassthrough" to safe.supportsAudioPassthrough,
            "probedAtMs" to safe.probedAtMs
        )
    }

    companion object {
        fun fromFirestoreMap(raw: Map<String, Any?>?): DeviceHardwareCapabilities {
            if (raw == null) return DeviceHardwareCapabilities()
            val defaults = DeviceHardwareCapabilities()
            return DeviceHardwareCapabilities(
                maxDisplayWidth = (raw["maxDisplayWidth"] as? Number)?.toInt() ?: defaults.maxDisplayWidth,
                maxDisplayHeight = (raw["maxDisplayHeight"] as? Number)?.toInt() ?: defaults.maxDisplayHeight,
                supportsDolbyVision = (raw["supportsDolbyVision"] as? Boolean) ?: defaults.supportsDolbyVision,
                supportedDolbyVisionProfiles = (raw["supportedDolbyVisionProfiles"] as? List<*>)
                    ?.mapNotNull { (it as? Number)?.toInt() }
                    ?: defaults.supportedDolbyVisionProfiles,
                supportsHdr10 = (raw["supportsHdr10"] as? Boolean) ?: defaults.supportsHdr10,
                supportsHdr10Plus = (raw["supportsHdr10Plus"] as? Boolean) ?: defaults.supportsHdr10Plus,
                supportsHlg = (raw["supportsHlg"] as? Boolean) ?: defaults.supportsHlg,
                supportsHevcHardware = (raw["supportsHevcHardware"] as? Boolean) ?: defaults.supportsHevcHardware,
                supportsAv1Hardware = (raw["supportsAv1Hardware"] as? Boolean) ?: defaults.supportsAv1Hardware,
                supportsVp9Hardware = (raw["supportsVp9Hardware"] as? Boolean) ?: defaults.supportsVp9Hardware,
                supportedAudioFormats = (raw["supportedAudioFormats"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.takeIf { it.isNotEmpty() }
                    ?: defaults.supportedAudioFormats,
                supportsAudioPassthrough = (raw["supportsAudioPassthrough"] as? Boolean)
                    ?: defaults.supportsAudioPassthrough,
                probedAtMs = (raw["probedAtMs"] as? Number)?.toLong() ?: defaults.probedAtMs
            ).normalized()
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AccountAutoPlayDefaults(
    @DocumentId val id: String = "accountDefaults",
    val config: AutoPlayConfig = AutoPlayConfig(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DevicePlaybackProfile(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val displayName: String = "",
    val deviceType: String = DeviceFormFactor.PHONE.key,
    val measuredSpeedMbps: Double = 0.0,
    val speedMeasuredAtMs: Long = 0L,
    val hardwareSummary: DeviceHardwareCapabilities = DeviceHardwareCapabilities(),
    val config: AutoPlayConfig = AutoPlayConfig(),
    val lastActiveAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val formFactor: DeviceFormFactor
        get() = DeviceFormFactor.fromKey(deviceType)
}

@Serializable
data class AutoPlayPlaybackCandidate(
    val streamUrl: String,
    val addonName: String,
    val displayName: String,
    val detailText: String,
    val selectionSummary: String = "",
    val videoSizeBytes: Long? = null,
    val audioFormatHint: String = "",
    val videoFormatHint: String = "",
    val requestHeaders: Map<String, String> = emptyMap()
)
