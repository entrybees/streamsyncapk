package com.example.ui.playback

import com.example.data.model.AudioFormatPreference
import com.example.data.model.AutoPlayConfig
import com.example.data.model.AutoPlayPlaybackCandidate
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.RemuxPolicy
import com.example.data.model.ResolutionCap
import com.example.data.model.ResolvedStream
import com.example.data.model.UnknownLanguagePolicy
import com.example.data.model.VideoFormatPreference
import com.example.data.model.autoPlayLanguageLabel
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class StreamSkipCategory {
    NONE,
    NOT_PLAYABLE,
    FILE_SIZE_LIMIT,
    REMUX_EXCLUDED,
    AUDIO_LANGUAGE_EXCLUDED,
    UNKNOWN_AUDIO_LANGUAGE,
    RESOLUTION_UNSUPPORTED,
    VIDEO_FORMAT_UNSUPPORTED,
    CODEC_UNSUPPORTED,
    AUDIO_FORMAT_UNSUPPORTED,
    NETWORK_INSUFFICIENT,
    UNCACHED_DEBRID,
    NOTICE_OR_TAKEDOWN
}

data class StreamDecision(
    val stream: ResolvedStream,
    val parsed: ParsedStreamInfo,
    val eligible: Boolean,
    val score: Double,
    val effectiveVideoFormat: VideoFormatPreference,
    val effectiveAudioFormat: AudioFormatPreference,
    val estimatedBitrateMbps: Double?,
    val requiredSpeedMbps: Double?,
    val skipCategory: StreamSkipCategory = StreamSkipCategory.NONE,
    val reasonSummary: String
)

data class StreamEvaluationResult(
    val bestCandidate: StreamDecision?,
    val rankedEligible: List<StreamDecision>,
    val allDecisions: List<StreamDecision>,
    val effectiveSustainableMbps: Double,
    val noEligibleReasonSummary: String
) {
    fun decisionFor(stream: ResolvedStream): StreamDecision? =
        allDecisions.firstOrNull { it.stream === stream }
            ?: allDecisions.firstOrNull {
                it.stream.playableUrl != null &&
                    it.stream.playableUrl == stream.playableUrl &&
                    it.stream.displayName == stream.displayName &&
                    it.stream.detailText == stream.detailText
            }

    fun toFallbackCandidates(maxCandidates: Int = 8): List<AutoPlayPlaybackCandidate> =
        rankedEligible.take(maxCandidates).mapNotNull { decision ->
            val url = decision.stream.playableUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            AutoPlayPlaybackCandidate(
                streamUrl = url,
                addonName = decision.stream.addonName,
                displayName = decision.stream.displayName,
                detailText = decision.stream.detailText,
                selectionSummary = decision.reasonSummary,
                videoSizeBytes = decision.parsed.sizeBytes,
                audioFormatHint = decision.effectiveAudioFormat.shortBadge,
                videoFormatHint = decision.effectiveVideoFormat.shortBadge,
                requestHeaders = decision.stream.requestHeaders
            )
        }
}

/**
 * Pure, deterministic two-phase Smart AutoPlay stream evaluator.
 *
 * Phase 1 applies strict hard eligibility gates (file-size caps, remux exclusion, audio language
 * exclusion, unknown-language policy, hardware/codec/DV/audio compatibility, network sustainability,
 * and Real-Debrid cache readiness). Hard gates are NEVER overridden by quality scores.
 *
 * Phase 2 ranks eligible candidates by ordered video format preference, resolution, audio language
 * preference, audio format preference, Real-Debrid instant availability, remux priority, and
 * bitrate headroom efficiency.
 */
object SmartStreamEvaluator {

    private const val DEFAULT_MOVIE_DURATION_MIN = 115
    private const val DEFAULT_EPISODE_DURATION_MIN = 45

    fun evaluate(
        streams: List<ResolvedStream>,
        config: AutoPlayConfig,
        hardware: DeviceHardwareCapabilities,
        isEpisode: Boolean,
        durationMinutes: Int? = null,
        measuredSpeedMbps: Double = 0.0,
        linkSpeedHintMbps: Double = 0.0
    ): StreamEvaluationResult {
        val safeConfig = config.normalized()
        val safeHardware = hardware.normalized()
        val sustainableMbps = NetworkSpeedEstimator.computeEffectiveSustainableMbps(
            measuredSpeedMbps = measuredSpeedMbps,
            linkSpeedHintMbps = linkSpeedHintMbps,
            config = safeConfig
        )
        // Only enforce hard network rejections against real measured speed or an explicit user
        // bandwidth cap; Android's ConnectivityManager linkDownstreamBandwidthKbps frequently
        // returns synthetic 10-30 Mbps placeholders on Android TV Wi-Fi/Ethernet.
        val hardNetworkBudgetMbps = if (measuredSpeedMbps > 0.0 || safeConfig.networkBandwidthCapMbps > 0.0) {
            NetworkSpeedEstimator.computeEffectiveSustainableMbps(
                measuredSpeedMbps = measuredSpeedMbps,
                linkSpeedHintMbps = 0.0,
                config = safeConfig
            )
        } else {
            0.0
        }
        val effectiveDurationMin = (durationMinutes?.takeIf { it in 5..600 })
            ?: if (isEpisode) DEFAULT_EPISODE_DURATION_MIN else DEFAULT_MOVIE_DURATION_MIN
        val durationSec = effectiveDurationMin * 60.0

        val decisions = streams.map { stream ->
            evaluateSingle(
                stream = stream,
                config = safeConfig,
                hardware = safeHardware,
                isEpisode = isEpisode,
                durationSec = durationSec,
                effectiveSustainableMbps = sustainableMbps,
                hardNetworkBudgetMbps = hardNetworkBudgetMbps
            )
        }

        val rankedEligible = decisions
            .filter { it.eligible }
            .sortedWith(
                compareByDescending<StreamDecision> { it.score }
                    .thenByDescending { it.parsed.resolutionHeight }
                    .thenByDescending { it.parsed.isRealDebridCached }
                    .thenBy { it.parsed.sizeBytes ?: Long.MAX_VALUE }
            )

        val noEligibleSummary = if (rankedEligible.isEmpty()) {
            buildNoEligibleSummary(decisions, isEpisode)
        } else {
            ""
        }

        return StreamEvaluationResult(
            bestCandidate = rankedEligible.firstOrNull(),
            rankedEligible = rankedEligible,
            allDecisions = decisions,
            effectiveSustainableMbps = sustainableMbps,
            noEligibleReasonSummary = noEligibleSummary
        )
    }

    private fun evaluateSingle(
        stream: ResolvedStream,
        config: AutoPlayConfig,
        hardware: DeviceHardwareCapabilities,
        isEpisode: Boolean,
        durationSec: Double,
        effectiveSustainableMbps: Double,
        hardNetworkBudgetMbps: Double
    ): StreamDecision {
        val parsed = StreamMetadataParser.parse(stream)

        // 1. Built-in playable URL gate
        if (!stream.canPlayBuiltIn) {
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.NOT_PLAYABLE,
                reason = "Skipped: External or uncached torrent link"
            )
        }

        // 2. Real-Debrid uncached placeholder protection
        if (parsed.isRealDebridUncached) {
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.UNCACHED_DEBRID,
                reason = "Skipped: Not cached on Real-Debrid"
            )
        }

        // 2b. Explicit provider takedown / "infringing file" notice clip protection
        if (VodNoticeClipDetector.isExplicitNoticeMetadata(
                displayName = stream.displayName,
                detailText = stream.detailText,
                fileName = stream.fileName,
                playableUrl = stream.playableUrl
            )
        ) {
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.NOTICE_OR_TAKEDOWN,
                reason = "Skipped: Provider takedown or notice clip"
            )
        }

        // 3. Hard file-size limit (NEVER overridden by quality)
        val maxSizeGb = if (isEpisode) config.maxEpisodeSizeGb else config.maxMovieSizeGb
        val sizeGb = parsed.sizeGb
        if (maxSizeGb > 0.0 && sizeGb != null && sizeGb > maxSizeGb) {
            val typeWord = if (isEpisode) "episode" else "movie"
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.FILE_SIZE_LIMIT,
                reason = "Skipped: Exceeds max $typeWord size (${formatGb(sizeGb)} > ${formatGb(maxSizeGb)})"
            )
        }

        // 4. Remux exclusion policy
        val remuxPolicy = RemuxPolicy.fromName(config.remuxPolicy)
        if (parsed.isRemux && remuxPolicy == RemuxPolicy.EXCLUDE) {
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.REMUX_EXCLUDED,
                reason = "Skipped: Remux excluded"
            )
        }

        // 5. Audio language hard exclusion & unknown-language gate
        val excludedSet = config.excludedAudioLanguages.map { it.lowercase(Locale.US) }.toSet()
        val detectedLangs = parsed.detectedAudioLanguages
        if (detectedLangs.isNotEmpty()) {
            val allowedDetected = detectedLangs.filterNot { it in excludedSet }
            val excludedDetected = detectedLangs.filter { it in excludedSet }
            if (excludedDetected.isNotEmpty() && allowedDetected.isEmpty()) {
                val langLabel = autoPlayLanguageLabel(excludedDetected.first())
                return reject(
                    stream = stream,
                    parsed = parsed,
                    category = StreamSkipCategory.AUDIO_LANGUAGE_EXCLUDED,
                    reason = "Skipped: $langLabel audio excluded"
                )
            }
        } else {
            val unknownPolicy = UnknownLanguagePolicy.fromName(config.unknownAudioLanguagePolicy)
            if (unknownPolicy == UnknownLanguagePolicy.SKIP) {
                return reject(
                    stream = stream,
                    parsed = parsed,
                    category = StreamSkipCategory.UNKNOWN_AUDIO_LANGUAGE,
                    reason = "Skipped: Unknown audio language"
                )
            }
        }

        // 6. Resolution cap & display hardware check
        val userMaxHeight = ResolutionCap.fromName(config.maxResolution).maxHeightPx
        val displayMaxHeight = hardware.maxDisplayHeight.coerceAtLeast(480)
        val effectiveMaxHeight = min(userMaxHeight, displayMaxHeight)
        if (parsed.resolutionHeight > 0 && parsed.resolutionHeight > effectiveMaxHeight) {
            val reason = if (userMaxHeight < displayMaxHeight) {
                "Skipped: ${parsed.resolutionHeight}p exceeds ${userMaxHeight}p cap"
            } else {
                "Skipped: ${parsed.resolutionHeight}p unsupported on ${hardware.maxResolutionLabel} display"
            }
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.RESOLUTION_UNSUPPORTED,
                reason = reason
            )
        }

        // 7. Hardware video codec check
        if (parsed.videoCodec == StreamVideoCodec.AV1 && !hardware.supportsAv1Hardware) {
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.CODEC_UNSUPPORTED,
                reason = "Skipped: AV1 hardware decode unsupported"
            )
        }
        if (parsed.videoCodec == StreamVideoCodec.HEVC &&
            !hardware.supportsHevcHardware &&
            parsed.resolutionHeight >= 2160
        ) {
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.CODEC_UNSUPPORTED,
                reason = "Skipped: 4K HEVC hardware decode unsupported"
            )
        }

        // 8. Dolby Vision & HDR compatibility check (never blindly assume DV works)
        val effectiveVideoFormat: VideoFormatPreference = when (parsed.videoFormat) {
            VideoFormatPreference.DOLBY_VISION -> {
                if (!hardware.supportsDolbyVision) {
                    if (parsed.isHybridDolbyVisionHdr10 && hardware.supportsHdr10) {
                        VideoFormatPreference.HDR10
                    } else {
                        return reject(
                            stream = stream,
                            parsed = parsed,
                            category = StreamSkipCategory.VIDEO_FORMAT_UNSUPPORTED,
                            reason = "Skipped: Dolby Vision unsupported on this device"
                        )
                    }
                } else {
                    val profile = parsed.dolbyVisionProfileHint
                    val supportedProfiles = hardware.supportedDolbyVisionProfiles
                    if (profile != null && supportedProfiles.isNotEmpty() && profile !in supportedProfiles) {
                        if (parsed.isHybridDolbyVisionHdr10 && hardware.supportsHdr10) {
                            VideoFormatPreference.HDR10
                        } else {
                            return reject(
                                stream = stream,
                                parsed = parsed,
                                category = StreamSkipCategory.VIDEO_FORMAT_UNSUPPORTED,
                                reason = "Skipped: Unsupported Dolby Vision profile (P$profile)"
                            )
                        }
                    } else {
                        VideoFormatPreference.DOLBY_VISION
                    }
                }
            }
            VideoFormatPreference.HDR10_PLUS -> {
                when {
                    hardware.supportsHdr10Plus -> VideoFormatPreference.HDR10_PLUS
                    hardware.supportsHdr10 -> VideoFormatPreference.HDR10
                    else -> VideoFormatPreference.SDR
                }
            }
            VideoFormatPreference.HDR10 -> {
                if (hardware.supportsHdr10) VideoFormatPreference.HDR10 else VideoFormatPreference.SDR
            }
            VideoFormatPreference.HLG -> {
                if (hardware.supportsHlg || hardware.supportsHdr10) VideoFormatPreference.HLG
                else VideoFormatPreference.SDR
            }
            VideoFormatPreference.SDR -> VideoFormatPreference.SDR
        }

        // 9. Audio codec & passthrough compatibility check
        val supportedAudioSet = hardware.supportedAudioFormats.toSet()
        val effectiveAudioFormat: AudioFormatPreference = when (parsed.audioFormat) {
            AudioFormatPreference.DOLBY_TRUEHD -> {
                val ok = AudioFormatPreference.DOLBY_TRUEHD.name in supportedAudioSet
                if (ok) {
                    AudioFormatPreference.DOLBY_TRUEHD
                } else if (parsed.hasLossyCoreFallback && AudioFormatPreference.AC3.name in supportedAudioSet) {
                    AudioFormatPreference.AC3
                } else {
                    return reject(
                        stream = stream,
                        parsed = parsed,
                        category = StreamSkipCategory.AUDIO_FORMAT_UNSUPPORTED,
                        reason = "Skipped: TrueHD audio unsupported on this device"
                    )
                }
            }
            AudioFormatPreference.DTS_HD_MA -> {
                val ok = AudioFormatPreference.DTS_HD_MA.name in supportedAudioSet
                if (ok) {
                    AudioFormatPreference.DTS_HD_MA
                } else if (AudioFormatPreference.DTS.name in supportedAudioSet) {
                    AudioFormatPreference.DTS
                } else if (parsed.hasLossyCoreFallback && AudioFormatPreference.AC3.name in supportedAudioSet) {
                    AudioFormatPreference.AC3
                } else {
                    return reject(
                        stream = stream,
                        parsed = parsed,
                        category = StreamSkipCategory.AUDIO_FORMAT_UNSUPPORTED,
                        reason = "Skipped: DTS-HD MA audio unsupported on this device"
                    )
                }
            }
            AudioFormatPreference.DOLBY_ATMOS -> {
                val atmosOk = AudioFormatPreference.DOLBY_ATMOS.name in supportedAudioSet
                val trueHdOk = AudioFormatPreference.DOLBY_TRUEHD.name in supportedAudioSet
                val eac3Ok = AudioFormatPreference.EAC3.name in supportedAudioSet
                when {
                    parsed.isTrueHdAtmos && trueHdOk -> AudioFormatPreference.DOLBY_ATMOS
                    parsed.isTrueHdAtmos && parsed.hasLossyCoreFallback && eac3Ok -> AudioFormatPreference.EAC3
                    parsed.isTrueHdAtmos -> {
                        return reject(
                            stream = stream,
                            parsed = parsed,
                            category = StreamSkipCategory.AUDIO_FORMAT_UNSUPPORTED,
                            reason = "Skipped: TrueHD Atmos unsupported on this device"
                        )
                    }
                    atmosOk -> AudioFormatPreference.DOLBY_ATMOS
                    eac3Ok -> AudioFormatPreference.EAC3
                    else -> AudioFormatPreference.AAC
                }
            }
            AudioFormatPreference.DTS -> {
                if (AudioFormatPreference.DTS.name in supportedAudioSet) {
                    AudioFormatPreference.DTS
                } else if (parsed.hasLossyCoreFallback && AudioFormatPreference.AC3.name in supportedAudioSet) {
                    AudioFormatPreference.AC3
                } else {
                    return reject(
                        stream = stream,
                        parsed = parsed,
                        category = StreamSkipCategory.AUDIO_FORMAT_UNSUPPORTED,
                        reason = "Skipped: DTS audio unsupported on this device"
                    )
                }
            }
            AudioFormatPreference.EAC3 -> {
                if (AudioFormatPreference.EAC3.name in supportedAudioSet) AudioFormatPreference.EAC3
                else AudioFormatPreference.AC3
            }
            AudioFormatPreference.AC3 -> AudioFormatPreference.AC3
            AudioFormatPreference.AAC -> AudioFormatPreference.AAC
        }

        // 10. Network bitrate sustainability gate (enforced on measured speed or explicit user cap)
        val estimatedBitrateMbps = estimateBitrateMbps(parsed, durationSec)
        val requiredSpeedMbps = estimatedBitrateMbps * config.bitrateHeadroomMultiplier
        if (hardNetworkBudgetMbps > 0.0 && requiredSpeedMbps > hardNetworkBudgetMbps) {
            return reject(
                stream = stream,
                parsed = parsed,
                category = StreamSkipCategory.NETWORK_INSUFFICIENT,
                reason = "Skipped: Network speed insufficient (needs ${requiredSpeedMbps.roundToInt()} Mbps, sustained ${hardNetworkBudgetMbps.roundToInt()} Mbps)",
                estimatedBitrateMbps = estimatedBitrateMbps,
                requiredSpeedMbps = requiredSpeedMbps
            )
        }

        // === Phase 2: Weighted Preference Scoring ===
        var score = 100.0

        // A. Resolution preference (strong primary tier up to device/user cap so 4K clearly beats 1080p)
        score += when {
            parsed.resolutionHeight >= 2160 -> 120.0
            parsed.resolutionHeight >= 1440 -> 75.0
            parsed.resolutionHeight >= 1080 -> 45.0
            parsed.resolutionHeight >= 720 -> 20.0
            parsed.resolutionHeight >= 480 -> 6.0
            else -> 10.0
        }

        // B. Video format preference order (within resolution tier: e.g., 4K DV > 4K HDR10+ > 4K HDR10 > 4K SDR)
        val videoPriority = config.videoFormatPriority
        val videoRank = videoPriority.indexOf(effectiveVideoFormat.name).takeIf { it >= 0 } ?: videoPriority.size
        score += (videoPriority.size - videoRank) * 28.0
        // Slight preference for native DV over hybrid fallback when DV is top-ranked and supported
        if (effectiveVideoFormat == VideoFormatPreference.DOLBY_VISION) {
            score += 6.0
        }

        // C. Audio language preference order (prioritizes preferred language without letting 1080p steal from 4K)
        val preferredLangs = config.preferredAudioLanguages.map { it.lowercase(Locale.US) }
        val allowedDetected = detectedLangs.filterNot { it in excludedSet }
        val bestLangRank = allowedDetected
            .mapNotNull { lang -> preferredLangs.indexOf(lang).takeIf { it >= 0 } }
            .minOrNull()
        score += when {
            bestLangRank != null -> (preferredLangs.size - bestLangRank + 1) * 10.0
            detectedLangs.isEmpty() -> 6.0 // unspecified English-default release
            else -> 2.0
        }

        // D. Audio format preference order (ranks audio quality within resolution tier)
        val audioPriority = config.audioFormatPriority
        val audioRank = audioPriority.indexOf(effectiveAudioFormat.name).takeIf { it >= 0 } ?: audioPriority.size
        score += (audioPriority.size - audioRank) * 6.0

        // E. Real-Debrid instant/cached readiness
        if (parsed.isRealDebridCached) {
            score += 30.0
        }

        // F. Remux policy prioritization
        if (parsed.isRemux && remuxPolicy == RemuxPolicy.PRIORITIZE_WHEN_SUITABLE) {
            score += 24.0
        }

        // G. Gentle network headroom comfort & predictability (kept small so 1080p doesn't outscore 4K)
        if (effectiveSustainableMbps > 0.0) {
            val headroomRatio = effectiveSustainableMbps / requiredSpeedMbps.coerceAtLeast(1.0)
            score += min(headroomRatio, 2.0) * 2.0
        }
        if (parsed.sizeBytes != null) {
            score += 3.0 // known size is more predictable
        }
        if (parsed.container == "mp4" || parsed.container == "mkv") {
            score += 2.0
        }

        val summary = buildSelectedReason(
            parsed = parsed,
            effectiveVideo = effectiveVideoFormat,
            effectiveAudio = effectiveAudioFormat,
            preferredLangCode = bestLangRank?.let { preferredLangs[it] } ?: allowedDetected.firstOrNull()
        )

        return StreamDecision(
            stream = stream,
            parsed = parsed,
            eligible = true,
            score = score,
            effectiveVideoFormat = effectiveVideoFormat,
            effectiveAudioFormat = effectiveAudioFormat,
            estimatedBitrateMbps = estimatedBitrateMbps,
            requiredSpeedMbps = requiredSpeedMbps,
            skipCategory = StreamSkipCategory.NONE,
            reasonSummary = summary
        )
    }

    private fun estimateBitrateMbps(parsed: ParsedStreamInfo, durationSec: Double): Double {
        if (parsed.sizeBytes != null && parsed.sizeBytes > 0L && durationSec > 0.0) {
            val mbps = (parsed.sizeBytes.toDouble() * 8.0) / (durationSec * 1_000_000.0)
            if (mbps.isFinite() && mbps > 0.2) return mbps
        }
        return when {
            parsed.resolutionHeight >= 2160 && parsed.isRemux -> 65.0
            parsed.resolutionHeight >= 2160 -> 20.0
            parsed.resolutionHeight >= 1080 && parsed.isRemux -> 28.0
            parsed.resolutionHeight >= 1080 -> 8.5
            parsed.resolutionHeight >= 720 -> 4.0
            else -> 2.5
        }
    }

    private fun reject(
        stream: ResolvedStream,
        parsed: ParsedStreamInfo,
        category: StreamSkipCategory,
        reason: String,
        estimatedBitrateMbps: Double? = null,
        requiredSpeedMbps: Double? = null
    ): StreamDecision = StreamDecision(
        stream = stream,
        parsed = parsed,
        eligible = false,
        score = -1.0,
        effectiveVideoFormat = parsed.videoFormat,
        effectiveAudioFormat = parsed.audioFormat,
        estimatedBitrateMbps = estimatedBitrateMbps,
        requiredSpeedMbps = requiredSpeedMbps,
        skipCategory = category,
        reasonSummary = reason
    )

    private fun buildSelectedReason(
        parsed: ParsedStreamInfo,
        effectiveVideo: VideoFormatPreference,
        effectiveAudio: AudioFormatPreference,
        preferredLangCode: String?
    ): String {
        val parts = buildList {
            if (parsed.resolutionHeight >= 2160) add("4K")
            else if (parsed.resolutionHeight > 0) add("${parsed.resolutionHeight}p")
            add(effectiveVideo.label)
            if (parsed.isRemux) add("Remux")
            add(effectiveAudio.shortBadge)
            if (preferredLangCode != null) add("${autoPlayLanguageLabel(preferredLangCode)} audio")
            if (parsed.isRealDebridCached) add("RD+")
            parsed.sizeGb?.let { add(formatGb(it)) }
        }
        return "Selected: ${parts.joinToString(" • ")}"
    }

    private fun buildNoEligibleSummary(
        decisions: List<StreamDecision>,
        isEpisode: Boolean
    ): String {
        if (decisions.isEmpty()) return "No streams returned by your enabled add-ons."
        val grouped = decisions.groupBy { it.skipCategory }
        val reasons = buildList {
            grouped[StreamSkipCategory.FILE_SIZE_LIMIT]?.let {
                val kind = if (isEpisode) "episode" else "movie"
                add("${it.size} exceeded max $kind size")
            }
            grouped[StreamSkipCategory.AUDIO_LANGUAGE_EXCLUDED]?.let {
                add("${it.size} had excluded audio language")
            }
            grouped[StreamSkipCategory.UNKNOWN_AUDIO_LANGUAGE]?.let {
                add("${it.size} had unknown audio language")
            }
            grouped[StreamSkipCategory.NETWORK_INSUFFICIENT]?.let {
                add("${it.size} exceeded sustainable network speed")
            }
            grouped[StreamSkipCategory.REMUX_EXCLUDED]?.let {
                add("${it.size} excluded remux")
            }
            grouped[StreamSkipCategory.VIDEO_FORMAT_UNSUPPORTED]?.let {
                add("${it.size} unsupported HDR/Dolby Vision")
            }
            grouped[StreamSkipCategory.RESOLUTION_UNSUPPORTED]?.let {
                add("${it.size} exceeded device/cap resolution")
            }
            grouped[StreamSkipCategory.CODEC_UNSUPPORTED]?.let {
                add("${it.size} unsupported video codec")
            }
            grouped[StreamSkipCategory.AUDIO_FORMAT_UNSUPPORTED]?.let {
                add("${it.size} unsupported audio format")
            }
            grouped[StreamSkipCategory.UNCACHED_DEBRID]?.let {
                add("${it.size} not cached on Real-Debrid")
            }
            grouped[StreamSkipCategory.NOTICE_OR_TAKEDOWN]?.let {
                add("${it.size} flagged as provider takedown/notice clips")
            }
            grouped[StreamSkipCategory.NOT_PLAYABLE]?.let {
                add("${it.size} not directly playable")
            }
        }
        return if (reasons.isEmpty()) {
            "No eligible streams matched this device's AutoPlay rules. Select a stream manually below."
        } else {
            "No eligible AutoPlay stream: ${reasons.joinToString(", ")}. You can still pick one manually below."
        }
    }

    private fun formatGb(gb: Double): String =
        if (gb >= 10.0) String.format(Locale.US, "%.1f GB", gb)
        else String.format(Locale.US, "%.2f GB", gb)
}
