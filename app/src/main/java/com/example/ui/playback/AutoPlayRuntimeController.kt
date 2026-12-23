package com.example.ui.playback

import com.example.data.model.AutoPlayConfig
import com.example.data.model.AutoPlayPlaybackCandidate
import com.example.data.model.SubtitleMode
import java.util.Locale

data class ContainerAudioTrackDescriptor(
    val groupIndex: Int,
    val trackIndex: Int,
    val languageCode: String?,
    val label: String,
    val supported: Boolean,
    val selected: Boolean
)

sealed interface AudioTrackInspectionResult {
    data object KeepCurrent : AudioTrackInspectionResult
    data class SelectPreferredTrack(
        val groupIndex: Int,
        val trackIndex: Int,
        val languageCode: String
    ) : AudioTrackInspectionResult

    data class AllTracksExcluded(
        val excludedLanguages: List<String>
    ) : AudioTrackInspectionResult
}

data class ContainerSubtitleTrackDescriptor(
    val groupIndex: Int,
    val trackIndex: Int,
    val languageCode: String?,
    val label: String,
    val isForced: Boolean,
    val selected: Boolean
)

sealed interface SubtitleTrackDecision {
    data object DisableSubtitles : SubtitleTrackDecision
    data class SelectTrack(val groupIndex: Int, val trackIndex: Int) : SubtitleTrackDecision
    data object LeaveDefault : SubtitleTrackDecision
}

/**
 * Normalizes ISO-639-1 / ISO-639-2 / BCP-47 track language codes (e.g. "eng", "en-US", "rus", "ru")
 * into canonical 2-letter codes matching [AutoPlayConfig] language preferences.
 */
object AudioLanguageNormalizer {
    private val iso3ToIso1 = mapOf(
        "eng" to "en", "en" to "en", "english" to "en",
        "rus" to "ru", "ru" to "ru", "russian" to "ru",
        "spa" to "es", "esp" to "es", "es" to "es", "spanish" to "es",
        "fre" to "fr", "fra" to "fr", "fr" to "fr", "french" to "fr",
        "ger" to "de", "deu" to "de", "de" to "de", "german" to "de",
        "ita" to "it", "it" to "it", "italian" to "it",
        "por" to "pt", "pt" to "pt", "portuguese" to "pt",
        "jpn" to "ja", "jap" to "ja", "ja" to "ja", "japanese" to "ja",
        "kor" to "ko", "ko" to "ko", "korean" to "ko",
        "chi" to "zh", "zho" to "zh", "zh" to "zh", "chinese" to "zh",
        "hin" to "hi", "hi" to "hi", "hindi" to "hi",
        "pol" to "pl", "pl" to "pl", "polish" to "pl",
        "tur" to "tr", "tr" to "tr", "turkish" to "tr",
        "ukr" to "uk", "uk" to "uk", "ukrainian" to "uk",
        "ara" to "ar", "ar" to "ar", "arabic" to "ar",
        "dut" to "nl", "nld" to "nl", "nl" to "nl", "dutch" to "nl",
        "swe" to "sv", "sv" to "sv", "swedish" to "sv"
    )

    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().lowercase(Locale.US)
        if (cleaned == "und" || cleaned == "unknown" || cleaned == "none") return null
        val primary = cleaned.substringBefore('-').substringBefore('_')
        return iso3ToIso1[primary] ?: primary.take(2).takeIf { it.length == 2 }
    }
}

/**
 * Inspects actual opened media container audio tracks against user preferred and excluded
 * audio languages. Catches mislabeled streams (e.g., a stream whose container only contains
 * Russian audio despite not tagging Russian in its filename) and forces track switching on
 * multi-audio containers so preferred permitted audio plays instead of an excluded track.
 */
object ContainerAudioPolicyInspector {

    fun inspect(
        tracks: List<ContainerAudioTrackDescriptor>,
        preferredLanguages: List<String>,
        excludedLanguages: List<String>
    ): AudioTrackInspectionResult {
        if (tracks.isEmpty()) return AudioTrackInspectionResult.KeepCurrent

        val excluded = excludedLanguages.mapNotNull { AudioLanguageNormalizer.normalize(it) }.toSet()
        val preferred = preferredLanguages.mapNotNull { AudioLanguageNormalizer.normalize(it) }

        val supportedTracks = tracks.filter { it.supported }.ifEmpty { tracks }
        val normalizedWithTracks = supportedTracks.map { track ->
            val fromCode = AudioLanguageNormalizer.normalize(track.languageCode)
            val fromLabel = if (fromCode == null) inferFromLabel(track.label) else null
            track to (fromCode ?: fromLabel)
        }

        val knownLanguageTracks = normalizedWithTracks.filter { it.second != null }
        val permittedTracks = normalizedWithTracks.filter { (_, lang) ->
            lang == null || lang !in excluded
        }

        // If every single audio track in the container has a known excluded language -> reject stream!
        if (excluded.isNotEmpty() && knownLanguageTracks.isNotEmpty() && permittedTracks.isEmpty()) {
            val foundExcluded = knownLanguageTracks.mapNotNull { it.second }.distinct()
            return AudioTrackInspectionResult.AllTracksExcluded(foundExcluded)
        }

        // Find the highest-priority preferred & permitted track
        if (preferred.isNotEmpty()) {
            for (prefLang in preferred) {
                if (prefLang in excluded) continue
                val match = permittedTracks.firstOrNull { (_, lang) -> lang == prefLang }?.first
                if (match != null) {
                    return if (match.selected) {
                        AudioTrackInspectionResult.KeepCurrent
                    } else {
                        AudioTrackInspectionResult.SelectPreferredTrack(
                            groupIndex = match.groupIndex,
                            trackIndex = match.trackIndex,
                            languageCode = prefLang
                        )
                    }
                }
            }
        }

        // If the currently selected track is excluded, switch to the first permitted track
        val currentSelected = normalizedWithTracks.firstOrNull { it.first.selected }
        if (currentSelected != null && currentSelected.second != null && currentSelected.second in excluded) {
            val fallbackPermitted = permittedTracks.firstOrNull()
            if (fallbackPermitted != null) {
                return AudioTrackInspectionResult.SelectPreferredTrack(
                    groupIndex = fallbackPermitted.first.groupIndex,
                    trackIndex = fallbackPermitted.first.trackIndex,
                    languageCode = fallbackPermitted.second ?: "und"
                )
            }
        }

        return AudioTrackInspectionResult.KeepCurrent
    }

    private fun inferFromLabel(label: String): String? {
        val lower = label.lowercase(Locale.US)
        return when {
            lower.contains("english") -> "en"
            lower.contains("russian") || lower.contains("рус") -> "ru"
            lower.contains("spanish") || lower.contains("español") || lower.contains("latino") -> "es"
            lower.contains("french") || lower.contains("français") -> "fr"
            lower.contains("german") || lower.contains("deutsch") -> "de"
            lower.contains("italian") -> "it"
            lower.contains("portuguese") -> "pt"
            lower.contains("japanese") -> "ja"
            lower.contains("korean") -> "ko"
            lower.contains("chinese") || lower.contains("mandarin") -> "zh"
            else -> null
        }
    }
}

/**
 * Resolves subtitle selection strictly independently from audio language selection.
 */
object AutoPlaySubtitleResolver {

    fun effectiveSubtitleLanguage(
        config: AutoPlayConfig,
        activeAudioLanguage: String?
    ): String {
        if (config.preferSubtitlesMatchingAudio) {
            val audioNorm = AudioLanguageNormalizer.normalize(activeAudioLanguage)
            if (audioNorm != null) return audioNorm
        }
        return AudioLanguageNormalizer.normalize(config.preferredSubtitleLanguage) ?: "en"
    }

    fun resolve(
        tracks: List<ContainerSubtitleTrackDescriptor>,
        config: AutoPlayConfig,
        activeAudioLanguage: String?
    ): SubtitleTrackDecision {
        val mode = SubtitleMode.fromName(config.subtitleMode)
        if (mode == SubtitleMode.ALWAYS_OFF) {
            return SubtitleTrackDecision.DisableSubtitles
        }
        if (tracks.isEmpty()) {
            return if (mode == SubtitleMode.FORCED_ONLY) {
                SubtitleTrackDecision.DisableSubtitles
            } else {
                SubtitleTrackDecision.LeaveDefault
            }
        }

        val targetLang = effectiveSubtitleLanguage(config, activeAudioLanguage)
        val normalized = tracks.map { it to AudioLanguageNormalizer.normalize(it.languageCode) }

        return when (mode) {
            SubtitleMode.ALWAYS_OFF -> SubtitleTrackDecision.DisableSubtitles
            SubtitleMode.FORCED_ONLY -> {
                val forcedPreferred = normalized.firstOrNull { (t, lang) ->
                    t.isForced && lang == targetLang
                }?.first ?: normalized.firstOrNull { (t, _) -> t.isForced }?.first
                if (forcedPreferred != null) {
                    SubtitleTrackDecision.SelectTrack(forcedPreferred.groupIndex, forcedPreferred.trackIndex)
                } else {
                    SubtitleTrackDecision.DisableSubtitles
                }
            }
            SubtitleMode.ALWAYS_ON -> {
                val fullPreferred = normalized.firstOrNull { (t, lang) ->
                    !t.isForced && lang == targetLang
                }?.first ?: normalized.firstOrNull { (_, lang) ->
                    lang == targetLang
                }?.first ?: tracks.firstOrNull()
                if (fullPreferred != null) {
                    SubtitleTrackDecision.SelectTrack(fullPreferred.groupIndex, fullPreferred.trackIndex)
                } else {
                    SubtitleTrackDecision.LeaveDefault
                }
            }
        }
    }
}

sealed interface FallbackAdvanceResult {
    data class SwitchTo(
        val nextCandidate: AutoPlayPlaybackCandidate,
        val nextIndex: Int,
        val toastMessage: String
    ) : FallbackAdvanceResult

    data class Exhausted(
        val summaryReason: String
    ) : FallbackAdvanceResult
}

/**
 * Pure state machine governing automatic candidate fallback progression & stability guarding
 * during VOD playback. Prevents thrashing once a stream is playing smoothly while recovering
 * cleanly from startup errors, excluded-only audio containers, or sustained buffering stalls.
 */
data class CandidateFallbackController(
    val candidates: List<AutoPlayPlaybackCandidate>,
    val currentIndex: Int = 0,
    val autoFallbackEnabled: Boolean = true,
    val smoothPlaybackAccumulatedMs: Long = 0L,
    val bufferingStartedAtMs: Long? = null,
    val failureReasons: List<String> = emptyList()
) {
    val currentCandidate: AutoPlayPlaybackCandidate?
        get() = candidates.getOrNull(currentIndex)

    val hasNextCandidate: Boolean
        get() = autoFallbackEnabled && currentIndex + 1 < candidates.size

    val isPlaybackStable: Boolean
        get() = smoothPlaybackAccumulatedMs >= STABILITY_THRESHOLD_MS

    fun onPlaybackTick(
        nowMs: Long,
        deltaMs: Long,
        isPlaying: Boolean,
        isBuffering: Boolean,
        sustainedBufferingThresholdSec: Int
    ): Pair<CandidateFallbackController, Boolean> {
        if (isPlaying && !isBuffering) {
            return copy(
                smoothPlaybackAccumulatedMs = (smoothPlaybackAccumulatedMs + deltaMs).coerceAtMost(600_000L),
                bufferingStartedAtMs = null
            ) to false
        }
        if (isBuffering && !isPlaying && hasNextCandidate) {
            val start = bufferingStartedAtMs ?: nowMs
            val effectiveThresholdSec = if (isPlaybackStable) {
                (sustainedBufferingThresholdSec * 2).coerceAtMost(60)
            } else {
                sustainedBufferingThresholdSec.coerceIn(5, 45)
            }
            val elapsedMs = nowMs - start
            val shouldFallback = elapsedMs >= effectiveThresholdSec * 1_000L
            return copy(bufferingStartedAtMs = start) to shouldFallback
        }
        return copy(bufferingStartedAtMs = null) to false
    }

    fun advanceOnFailure(reason: String): Pair<CandidateFallbackController, FallbackAdvanceResult> {
        val updatedReasons = failureReasons + reason
        if (!autoFallbackEnabled || currentIndex + 1 >= candidates.size) {
            val summary = if (candidates.size <= 1) {
                "Playback failed ($reason). Choose another stream manually."
            } else {
                "Tried ${currentIndex + 1} AutoPlay streams without stable playback ($reason). Select a stream manually below."
            }
            return copy(failureReasons = updatedReasons, bufferingStartedAtMs = null) to
                FallbackAdvanceResult.Exhausted(summary)
        }
        val nextIdx = currentIndex + 1
        val next = candidates[nextIdx]
        val nextState = copy(
            currentIndex = nextIdx,
            smoothPlaybackAccumulatedMs = 0L,
            bufferingStartedAtMs = null,
            failureReasons = updatedReasons
        )
        return nextState to FallbackAdvanceResult.SwitchTo(
            nextCandidate = next,
            nextIndex = nextIdx,
            toastMessage = "Switched to backup stream ${nextIdx + 1}/${candidates.size} ($reason)"
        )
    }

    companion object {
        const val STABILITY_THRESHOLD_MS = 25_000L
    }
}

/**
 * Ultra-conservative detector for provider takedown / "infringing file" / error-notice
 * placeholder videos (e.g., short 10–35s red-screen MP4 clips substituted by debrid or
 * Stremio add-ons in place of a full movie or episode).
 *
 * Designed to avoid false positives on real content (including short 3–7 min cartoons):
 * - Only matches explicit, unambiguous takedown/error URL/header/filename patterns, OR
 * - Clips under 45 seconds when expecting a full movie/episode, OR
 * - Clips under 90 seconds where the real HTTP Content-Length (< 20 MB) contradicts a large
 *   expected release (>= 150 MB).
 */
object VodNoticeClipDetector {

    private const val MAX_UNCONDITIONAL_NOTICE_DURATION_MS = 65_000L
    private const val MAX_MISMATCH_NOTICE_DURATION_MS = 180_000L
    private const val MAX_STATIC_SLATE_DURATION_MS = 300_000L
    private const val MIN_EXPECTED_REAL_RELEASE_BYTES = 100L * 1024L * 1024L
    private const val MAX_ACTUAL_NOTICE_BYTES = 20L * 1024L * 1024L
    private const val MAX_TINY_SLATE_FILE_BYTES = 5L * 1024L * 1024L
    private const val MIN_MEDIA_SLATE_BYTES = 10_000L
    private const val MAX_STATIC_SLATE_FPS = 5.0f
    private const val MAX_STATIC_SLATE_AVG_BITRATE_BPS = 180_000L
    private const val MAX_STATIC_SLATE_VIDEO_BITRATE_BPS = 95_000L

    private val contentRangeTotalRegex = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

    private val metadataNoticeRegex = Regex(
        """(?i)(?:\binfringing[\s._-]*file\b|\bcopyright[\s._-]*(?:infringement|takedown|claim|removed)\b|\bdmca[\s._-]*(?:takedown|notice|removed)\b|\bfile[\s._-]*has[\s._-]*been[\s._-]*removed\b|\bremoved[\s._-]*due[\s._-]*to[\s._-]*copyright\b|\bcouldn'?t[\s._-]*start[\s._-]*this[\s._-]*stream\b|\bslate[\s._-]*v\d+\.\d+\b|\berror[\s._-]*slate\b)"""
    )

    private val noticeUrlOrFileRegex = Regex(
        """(?i)(?:infringing(?:[\s._-]*file)?|copyright[\s._-]*(?:infringement|takedown|removed)|dmca[\s._-]*(?:takedown|removed)|red[\s._-]*screen|error[\s._-]*slate|access[\s._-]*denied|invalid[\s._-]*api[\s._-]*key|account[\s._-]*locked|torrent[\s._-]*error|download[\s._-]*failed|error[\s._-]*video|not[\s._-]*cached|no[\s._-]*cached|unavailable[\s._-]*file)\.(?:mp4|mkv|webm|m4v|ts|mov)\b|/(?:infringing(?:_file)?|dmca_takedown|red_screen|error_slate|slate|access_denied|torrent_error|debrid_error)(?:/|\?|$)"""
    )

    fun isExplicitNoticeMetadata(
        displayName: String?,
        detailText: String?,
        fileName: String?,
        playableUrl: String?
    ): Boolean {
        val text = listOfNotNull(displayName, detailText, fileName).joinToString(" ")
        if (text.isNotBlank() && metadataNoticeRegex.containsMatchIn(text)) {
            return true
        }
        val urlOrFile = listOfNotNull(fileName, playableUrl).joinToString(" ")
        return urlOrFile.isNotBlank() && noticeUrlOrFileRegex.containsMatchIn(urlOrFile)
    }

    /**
     * Parses total HTTP media response length including small (< 5 MB) static error-slate MP4s
     * (which [parseContentLengthFromHeaders] intentionally ignores for Nerd Stats).
     * Filters out non-video and segmented (HLS/DASH) responses and safely handles null header keys
     * returned by Java's [java.net.HttpURLConnection.getHeaderFields] for the HTTP status line.
     */
    fun parseRawVideoContentLength(
        headers: Map<*, List<*>?>,
        requestUri: String? = null
    ): Long? {
        if (headers.isEmpty()) return null
        val lowerUri = requestUri?.lowercase(Locale.US).orEmpty()
        if (lowerUri.contains(".m3u8") ||
            lowerUri.contains(".mpd") ||
            lowerUri.contains(".ts?") ||
            lowerUri.endsWith(".ts") ||
            lowerUri.contains(".m4s")
        ) {
            return null
        }
        val contentType = headers.entries
            .firstOrNull { (k, _) -> (k as? String)?.equals("Content-Type", ignoreCase = true) == true }
            ?.value
            ?.firstNotNullOfOrNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
            ?.lowercase(Locale.US)
            .orEmpty()
        if (contentType.isNotBlank() &&
            (contentType.contains("mpegurl") ||
                contentType.contains("mp2t") ||
                contentType.contains("dash+xml") ||
                (!contentType.startsWith("video/") &&
                    !contentType.contains("octet-stream") &&
                    !contentType.contains("matroska") &&
                    !contentType.contains("mp4")))
        ) {
            return null
        }
        val contentRange = headers.entries
            .firstOrNull { (k, _) -> (k as? String)?.equals("Content-Range", ignoreCase = true) == true }
            ?.value
            ?.firstNotNullOfOrNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
        if (!contentRange.isNullOrBlank()) {
            val total = contentRangeTotalRegex.find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
            if (total != null && total >= MIN_MEDIA_SLATE_BYTES) {
                return total
            }
        }
        val contentLength = headers.entries
            .firstOrNull { (k, _) -> (k as? String)?.equals("Content-Length", ignoreCase = true) == true }
            ?.value
            ?.firstNotNullOfOrNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
            ?.trim()
            ?.toLongOrNull()
        return contentLength?.takeIf { it >= MIN_MEDIA_SLATE_BYTES }
    }

    fun detectNoticeFromNetworkResponse(
        resolvedUri: String?,
        responseHeaders: Map<*, List<*>?>
    ): String? {
        if (!resolvedUri.isNullOrBlank() && noticeUrlOrFileRegex.containsMatchIn(resolvedUri)) {
            return "provider notice clip"
        }
        val relevantHeaderValues = responseHeaders.entries
            .filter { (rawKey, _) ->
                val key = rawKey as? String ?: return@filter false
                key.equals("Content-Disposition", ignoreCase = true) ||
                    key.equals("Location", ignoreCase = true) ||
                    key.startsWith("X-", ignoreCase = true)
            }
            .flatMap { (_, values) -> values.orEmpty().mapNotNull { it as? String } }
            .joinToString(" ")
        if (relevantHeaderValues.isNotBlank() &&
            (metadataNoticeRegex.containsMatchIn(relevantHeaderValues) ||
                noticeUrlOrFileRegex.containsMatchIn(relevantHeaderValues))
        ) {
            return "provider notice clip"
        }
        return null
    }

    fun detectNoticeFromDurationAndSize(
        mediaType: String,
        durationMs: Long,
        expectedSizeBytes: Long?,
        actualContentBytes: Long?
    ): String? = detectNoticeFromPlaybackProfile(
        mediaType = mediaType,
        durationMs = durationMs,
        expectedSizeBytes = expectedSizeBytes,
        actualContentBytes = actualContentBytes
    )

    /**
     * Multi-signal runtime detector for provider error/takedown slates (including Comet/ElfHosted
     * static MP4 slates like `Ref: INFRINGING_FILE`, Real-Debrid/Torrentio red-screen clips, etc.)
     * while protecting real movies and short 3–7 minute episodes from false positives.
     */
    fun detectNoticeFromPlaybackProfile(
        mediaType: String,
        durationMs: Long,
        expectedSizeBytes: Long?,
        actualContentBytes: Long?,
        hasVideoTrack: Boolean = false,
        audioTrackCount: Int? = null,
        videoFrameRate: Float? = null,
        videoBitrateBps: Long? = null,
        containerMetadataText: String? = null
    ): String? {
        val isMovieOrEpisode = mediaType.equals("movie", ignoreCase = true) ||
            mediaType.equals("series", ignoreCase = true)
        if (!isMovieOrEpisode) return null

        if (!containerMetadataText.isNullOrBlank() &&
            metadataNoticeRegex.containsMatchIn(containerMetadataText)
        ) {
            return "provider error slate"
        }

        // 1. Unmistakable short placeholder clip (1s..65s) returned for a movie or episode
        if (durationMs in 1_000L..MAX_UNCONDITIONAL_NOTICE_DURATION_MS) {
            val sec = (durationMs / 1_000L).coerceAtLeast(1L)
            return "short notice clip (${sec}s)"
        }

        // 2. Tiny static MP4 file (< 5 MB total) served in place of a movie or TV episode
        //    (only when duration is unknown or <= 5 min so segmented/chunked full-length movies are never flagged)
        if (actualContentBytes != null &&
            actualContentBytes in MIN_MEDIA_SLATE_BYTES..MAX_TINY_SLATE_FILE_BYTES &&
            (durationMs <= 0L || durationMs <= MAX_STATIC_SLATE_DURATION_MS)
        ) {
            val kb = (actualContentBytes / 1024L).coerceAtLeast(1L)
            return "provider error slate (${kb} KB)"
        }

        // 3. Static-image FFmpeg slate encoded at 1–5 FPS (real TV/movies are 23.976–60 FPS)
        if (hasVideoTrack &&
            videoFrameRate != null &&
            videoFrameRate in 0.1f..MAX_STATIC_SLATE_FPS &&
            (durationMs <= 0L || durationMs <= MAX_STATIC_SLATE_DURATION_MS)
        ) {
            return "static error slate (${videoFrameRate.toInt().coerceAtLeast(1)}fps)"
        }

        // 4. Silent / zero-audio video clip <= 3 min (static error slates commonly omit audio)
        if (hasVideoTrack &&
            audioTrackCount == 0 &&
            durationMs in 1_000L..MAX_MISMATCH_NOTICE_DURATION_MS
        ) {
            val sec = (durationMs / 1_000L).coerceAtLeast(1L)
            return "silent notice slate (${sec}s)"
        }

        // 5. Clip <= 3 min whose actual HTTP size (< 20 MB) drastically contradicts expected release (>= 100 MB)
        if (durationMs in 1_000L..MAX_MISMATCH_NOTICE_DURATION_MS &&
            expectedSizeBytes != null && expectedSizeBytes >= MIN_EXPECTED_REAL_RELEASE_BYTES &&
            actualContentBytes != null && actualContentBytes in MIN_MEDIA_SLATE_BYTES..MAX_ACTUAL_NOTICE_BYTES
        ) {
            val sec = (durationMs / 1_000L).coerceAtLeast(1L)
            return "provider notice clip (${sec}s)"
        }

        // 6. Ultra-low implied total bitrate (< 180 kbps) on a <= 5 min clip — signature of a static error slate
        if (durationMs in 1_000L..MAX_STATIC_SLATE_DURATION_MS &&
            actualContentBytes != null && actualContentBytes >= MIN_MEDIA_SLATE_BYTES
        ) {
            val impliedBitrateBps = (actualContentBytes * 8L * 1_000L) / durationMs
            if (impliedBitrateBps < MAX_STATIC_SLATE_AVG_BITRATE_BPS) {
                return "static error slate"
            }
        }

        // 7. Ultra-low reported video track bitrate (< 95 kbps) on a <= 5 min clip
        if (hasVideoTrack &&
            videoBitrateBps != null &&
            videoBitrateBps in 1L..MAX_STATIC_SLATE_VIDEO_BITRATE_BPS &&
            durationMs in 1_000L..MAX_STATIC_SLATE_DURATION_MS
        ) {
            return "static error slate"
        }

        return null
    }
}
