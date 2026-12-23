package com.example.ui.playback

import com.example.data.model.AudioFormatPreference
import com.example.data.model.ResolvedStream
import com.example.data.model.VideoFormatPreference
import java.util.Locale

enum class StreamVideoCodec(val label: String) {
    HEVC("HEVC / H.265"),
    AV1("AV1"),
    VP9("VP9"),
    H264("H.264 / AVC"),
    UNKNOWN("Unknown")
}

data class ParsedStreamInfo(
    val stream: ResolvedStream,
    val sizeBytes: Long?,
    val resolutionHeight: Int,
    val videoFormat: VideoFormatPreference,
    val isHybridDolbyVisionHdr10: Boolean,
    val dolbyVisionProfileHint: Int?,
    val videoCodec: StreamVideoCodec,
    val container: String,
    val audioFormat: AudioFormatPreference,
    val isTrueHdAtmos: Boolean,
    val hasLossyCoreFallback: Boolean,
    val detectedAudioLanguages: List<String>,
    val isMultiAudio: Boolean,
    val isRemux: Boolean,
    val isRealDebridCached: Boolean,
    val isRealDebridUncached: Boolean,
    val seedersHint: Int
) {
    val sizeGb: Double?
        get() = sizeBytes?.let { it.toDouble() / BYTES_PER_GIB }

    companion object {
        const val BYTES_PER_GIB = 1_073_741_824.0
    }
}

/**
 * Parses Stremio add-on stream metadata (Real-Debrid / Torrentio / MediaFusion / Comet / etc.)
 * including `behaviorHints.videoSize`, `behaviorHints.filename`, release naming conventions,
 * emoji language tags, HDR/DV profiles, audio codecs, remux markers, and RD cache markers.
 */
object StreamMetadataParser {

    private val sizeRegex = Regex(
        """(?i)(?:💾\s*)?(\d+(?:[.,]\d+)?)\s*(tib|tb|gib|gb|mib|mb)\b"""
    )
    private val seedersRegex = Regex("""👤\s*(\d+)""")
    private val containerRegex = Regex("""(?i)\.(mkv|mp4|m4v|ts|m2ts|webm|avi)\b""")
    private val runtimeHourMinRegex = Regex("""(?i)(\d+)\s*h(?:r|ours?)?\s*(\d+)?\s*m?""")
    private val runtimeMinRegex = Regex("""(?i)(\d+)\s*(?:min|mins|minutes|m)\b""")

    private val dvRegex = Regex("""(?i)(?:\b(?:dv|dovi|dolby[\s._-]*vision|dvhe)\b)""")
    private val hdr10PlusRegex = Regex("""(?i)\bhdr10\s*(?:\+|plus)\b""")
    private val hdr10Regex = Regex("""(?i)\b(?:hdr10|hdr|pq10|10bit[\s._-]*hdr)\b""")
    private val hlgRegex = Regex("""(?i)\bhlg\b""")
    private val hybridDvHdrRegex = Regex(
        """(?i)(?:dv[\s._+|/-]+hdr|hdr[\s._+|/-]+dv|dovi[\s._+|/-]+hdr|dvhe\.08|\bprofile[\s._-]*8\b|\bdv[\s._-]*p8\b)"""
    )
    private val dvP5Regex = Regex("""(?i)(?:dvhe\.05|\b(?:dv[\s._-]*)?profile[\s._-]*5\b|\bdv[\s._-]*p5\b)""")
    private val dvP7Regex = Regex("""(?i)(?:dvhe\.07|\b(?:dv[\s._-]*)?profile[\s._-]*7\b|\bdv[\s._-]*p7\b|\bfel\b|\bmel\b)""")
    private val dvP8Regex = Regex("""(?i)(?:dvhe\.08|\b(?:dv[\s._-]*)?profile[\s._-]*8\b|\bdv[\s._-]*p8\b)""")

    private val remuxRegex = Regex("""(?i)\b(?:bd[\s._-]*)?remux\b""")
    private val multiAudioRegex = Regex("""(?i)\b(?:multi(?:[\s._-]*audio)?|dual[\s._-]*audio)\b""")

    private val rdCachedRegex = Regex("""(?i)(?:\[\s*rd\+\s*]|\brd\+|⚡|\bcached\b|\binstant\b|\bad\+|\bpm\+|\btb\+)""")
    private val rdUncachedRegex = Regex("""(?i)(?:\[\s*rd\s+download\s*]|\brd\s*⏳|⏳|\buncached\b)""")

    // Strict language matchers (flag emojis + unambiguous ISO-639-2 / full names / bracketed 2-letter codes)
    private val languagePatterns: List<Pair<String, Regex>> = listOf(
        "en" to Regex("""(?i)(?:🇺🇸|🇬🇧|🇦🇺|🇨🇦|\b(?:eng|english)\b|\[en])"""),
        "ru" to Regex("""(?i)(?:🇷🇺|\b(?:rus|russian|рус|русский)\b|\[ru])"""),
        "es" to Regex("""(?i)(?:🇪🇸|🇲🇽|\b(?:spa|esp|spanish|latino|castellano|español)\b|\[es])"""),
        "fr" to Regex("""(?i)(?:🇫🇷|\b(?:fre|fra|french|français|vff|vfq|truefrench)\b|\[fr])"""),
        "de" to Regex("""(?i)(?:🇩🇪|\b(?:ger|deu|german|deutsch)\b|\[de])"""),
        "it" to Regex("""(?i)(?:🇮🇹|\b(?:ita|italian|italiano)\b|\[it])"""),
        "pt" to Regex("""(?i)(?:🇵🇹|🇧🇷|\b(?:por|portuguese|português|dublado)\b|\[pt])"""),
        "ja" to Regex("""(?i)(?:🇯🇵|\b(?:jpn|jap|japanese|日本語)\b|\[ja])"""),
        "ko" to Regex("""(?i)(?:🇰🇷|\b(?:kor|korean|한국어)\b|\[ko])"""),
        "zh" to Regex("""(?i)(?:🇨🇳|🇹🇼|🇭🇰|\b(?:chi|zho|chinese|mandarin|cantonese)\b|\[zh])"""),
        "hi" to Regex("""(?i)(?:🇮🇳|\b(?:hin|hindi)\b|\[hi])"""),
        "pl" to Regex("""(?i)(?:🇵🇱|\b(?:pol|polish|polski|lektor)\b|\[pl])"""),
        "tr" to Regex("""(?i)(?:🇹🇷|\b(?:tur|turkish|türkçe)\b|\[tr])"""),
        "uk" to Regex("""(?i)(?:🇺🇦|\b(?:ukr|ukrainian|укр)\b|\[uk])"""),
        "ar" to Regex("""(?i)(?:🇸🇦|\b(?:ara|arabic)\b|\[ar])"""),
        "nl" to Regex("""(?i)(?:🇳🇱|\b(?:dut|nld|dutch|nederlands)\b|\[nl])"""),
        "sv" to Regex("""(?i)(?:🇸🇪|\b(?:swe|swedish|svenska)\b|\[sv])""")
    )

    fun parse(stream: ResolvedStream): ParsedStreamInfo {
        val combined = listOfNotNull(
            stream.displayName,
            stream.detailText,
            stream.fileName,
            stream.bingeGroup
        ).joinToString(" \n ")

        val sizeBytes = stream.videoSizeBytes?.takeIf { it > 0L } ?: extractSizeBytes(combined)
        val resolutionHeight = extractResolution(combined)
        val hasDv = dvRegex.containsMatchIn(combined)
        val hasHdr10Plus = hdr10PlusRegex.containsMatchIn(combined)
        val hasHdr10 = hdr10Regex.containsMatchIn(combined)
        val hasHlg = hlgRegex.containsMatchIn(combined)

        val dvProfileHint = when {
            !hasDv -> null
            dvP5Regex.containsMatchIn(combined) -> 5
            dvP7Regex.containsMatchIn(combined) -> 7
            dvP8Regex.containsMatchIn(combined) -> 8
            else -> null
        }
        val isHybridDvHdr = hasDv && (
            hybridDvHdrRegex.containsMatchIn(combined) ||
                dvProfileHint == 8 ||
                hasHdr10 ||
                hasHdr10Plus
            )

        val videoFormat = when {
            hasDv -> VideoFormatPreference.DOLBY_VISION
            hasHdr10Plus -> VideoFormatPreference.HDR10_PLUS
            hasHdr10 -> VideoFormatPreference.HDR10
            hasHlg -> VideoFormatPreference.HLG
            else -> VideoFormatPreference.SDR
        }

        val codec = extractVideoCodec(combined)
        val container = containerRegex.find(stream.fileName ?: combined)
            ?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
            ?: containerRegex.find(stream.playableUrl.orEmpty())
                ?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
            ?: "unknown"

        val (audioFormat, isTrueHdAtmos, hasLossyCore) = extractAudioFormat(combined)
        val languages = extractLanguages(combined)
        val isMulti = multiAudioRegex.containsMatchIn(combined) || languages.size > 1
        val isRemux = remuxRegex.containsMatchIn(combined)
        val isUncached = rdUncachedRegex.containsMatchIn(combined)
        val isCached = !isUncached && rdCachedRegex.containsMatchIn(combined)
        val seeders = seedersRegex.find(combined)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        return ParsedStreamInfo(
            stream = stream,
            sizeBytes = sizeBytes,
            resolutionHeight = resolutionHeight,
            videoFormat = videoFormat,
            isHybridDolbyVisionHdr10 = isHybridDvHdr,
            dolbyVisionProfileHint = dvProfileHint,
            videoCodec = codec,
            container = container,
            audioFormat = audioFormat,
            isTrueHdAtmos = isTrueHdAtmos,
            hasLossyCoreFallback = hasLossyCore,
            detectedAudioLanguages = languages,
            isMultiAudio = isMulti,
            isRemux = isRemux,
            isRealDebridCached = isCached,
            isRealDebridUncached = isUncached,
            seedersHint = seeders
        )
    }

    fun parseRuntimeMinutes(runtimeRaw: String?): Int? {
        if (runtimeRaw.isNullOrBlank()) return null
        val trimmed = runtimeRaw.trim()
        trimmed.toIntOrNull()?.takeIf { it in 5..600 }?.let { return it }
        runtimeHourMinRegex.find(trimmed)?.let { m ->
            val hours = m.groupValues[1].toIntOrNull() ?: 0
            val mins = m.groupValues[2].toIntOrNull() ?: 0
            val total = hours * 60 + mins
            if (total in 5..600) return total
        }
        runtimeMinRegex.find(trimmed)?.let { m ->
            val mins = m.groupValues[1].toIntOrNull()
            if (mins != null && mins in 5..600) return mins
        }
        return null
    }

    private fun extractSizeBytes(text: String): Long? {
        val match = sizeRegex.find(text) ?: return null
        val num = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return null
        if (num <= 0.0) return null
        val unit = match.groupValues[2].lowercase(Locale.US)
        val bytes = when (unit) {
            "tb", "tib" -> num * 1_099_511_627_776.0
            "gb", "gib" -> num * 1_073_741_824.0
            "mb", "mib" -> num * 1_048_576.0
            else -> return null
        }
        return bytes.toLong().takeIf { it > 0L }
    }

    private fun extractResolution(text: String): Int {
        val lower = text.lowercase(Locale.US)
        return when {
            Regex("""(?i)\b(?:2160p?|3840x2160|4k|uhd)\b""").containsMatchIn(lower) -> 2160
            Regex("""(?i)\b1440p?\b""").containsMatchIn(lower) -> 1440
            Regex("""(?i)\b(?:1080p?|1920x1080|fhd)\b""").containsMatchIn(lower) -> 1080
            Regex("""(?i)\b720p?\b""").containsMatchIn(lower) -> 720
            Regex("""(?i)\b(?:480p?|576p?|sd|dvdrip)\b""").containsMatchIn(lower) -> 480
            else -> 0
        }
    }

    private fun extractVideoCodec(text: String): StreamVideoCodec {
        return when {
            Regex("""(?i)\b(?:av1|av01)\b""").containsMatchIn(text) -> StreamVideoCodec.AV1
            Regex("""(?i)\b(?:hevc|h\.?265|x265)\b""").containsMatchIn(text) -> StreamVideoCodec.HEVC
            Regex("""(?i)\bvp9\b""").containsMatchIn(text) -> StreamVideoCodec.VP9
            Regex("""(?i)\b(?:h\.?264|x264|avc)\b""").containsMatchIn(text) -> StreamVideoCodec.H264
            else -> StreamVideoCodec.UNKNOWN
        }
    }

    private fun extractAudioFormat(text: String): Triple<AudioFormatPreference, Boolean, Boolean> {
        val hasAtmos = Regex("""(?i)\batmos\b""").containsMatchIn(text)
        val hasTrueHd = Regex("""(?i)\btrue[\s._-]*hd\b""").containsMatchIn(text)
        val hasDtsHdMa = Regex("""(?i)\bdts[\s._-]*hd(?:[\s._-]*(?:ma|hra))?\b|\bdts[\s._-]*x\b""").containsMatchIn(text)
        val hasEac3 = Regex("""(?i)\b(?:e[\s._-]*ac[\s._-]*3|dd\+|ddp(?:5\.1|7\.1|2\.0)?|dolby[\s._-]*digital[\s._-]*plus)\b""")
            .containsMatchIn(text)
        val hasAc3 = Regex("""(?i)\b(?:ac[\s._-]*3|dd5\.1|dd2\.0|dolby[\s._-]*digital)\b""").containsMatchIn(text)
        val hasDts = Regex("""(?i)\bdts\b""").containsMatchIn(text)

        val hasLossyCore = hasEac3 || hasAc3
        val format = when {
            hasAtmos -> AudioFormatPreference.DOLBY_ATMOS
            hasTrueHd -> AudioFormatPreference.DOLBY_TRUEHD
            hasDtsHdMa -> AudioFormatPreference.DTS_HD_MA
            hasEac3 -> AudioFormatPreference.EAC3
            hasAc3 -> AudioFormatPreference.AC3
            hasDts -> AudioFormatPreference.DTS
            else -> AudioFormatPreference.AAC
        }
        return Triple(format, hasAtmos && hasTrueHd, hasLossyCore)
    }

    private fun extractLanguages(text: String): List<String> {
        val found = mutableListOf<String>()
        for ((code, regex) in languagePatterns) {
            if (regex.containsMatchIn(text)) {
                found.add(code)
            }
        }
        return found.distinct()
    }
}
