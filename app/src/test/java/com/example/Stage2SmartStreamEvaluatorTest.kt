package com.example

import com.example.data.model.AudioFormatPreference
import com.example.data.model.AutoPlayConfig
import com.example.data.model.DeviceHardwareCapabilities
import com.example.data.model.RemuxPolicy
import com.example.data.model.ResolutionCap
import com.example.data.model.ResolvedStream
import com.example.data.model.UnknownLanguagePolicy
import com.example.data.model.VideoFormatPreference
import com.example.ui.playback.NetworkSpeedEstimator
import com.example.ui.playback.SmartStreamEvaluator
import com.example.ui.playback.SpeedTestResult
import com.example.ui.playback.StreamMetadataParser
import com.example.ui.playback.StreamSkipCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage2SmartStreamEvaluatorTest {

    private val highEndDvTv = DeviceHardwareCapabilities(
        maxDisplayWidth = 3840,
        maxDisplayHeight = 2160,
        supportsDolbyVision = true,
        supportedDolbyVisionProfiles = listOf(5, 8),
        supportsHdr10 = true,
        supportsHdr10Plus = true,
        supportsHlg = true,
        supportsHevcHardware = true,
        supportsAv1Hardware = true,
        supportsVp9Hardware = true,
        supportedAudioFormats = listOf(
            AudioFormatPreference.DOLBY_ATMOS.name,
            AudioFormatPreference.DOLBY_TRUEHD.name,
            AudioFormatPreference.DTS_HD_MA.name,
            AudioFormatPreference.EAC3.name,
            AudioFormatPreference.AC3.name,
            AudioFormatPreference.DTS.name,
            AudioFormatPreference.AAC.name
        ),
        supportsAudioPassthrough = true
    )

    private val bedroom1080pTv = DeviceHardwareCapabilities(
        maxDisplayWidth = 1920,
        maxDisplayHeight = 1080,
        supportsDolbyVision = false,
        supportedDolbyVisionProfiles = emptyList(),
        supportsHdr10 = false,
        supportsHdr10Plus = false,
        supportsHlg = false,
        supportsHevcHardware = true,
        supportsAv1Hardware = false,
        supportsVp9Hardware = true,
        supportedAudioFormats = listOf(
            AudioFormatPreference.EAC3.name,
            AudioFormatPreference.AC3.name,
            AudioFormatPreference.AAC.name
        ),
        supportsAudioPassthrough = false
    )

    private fun stream(
        name: String,
        detail: String,
        url: String = "https://rd.example.com/${name.hashCode()}_${detail.hashCode()}.mkv",
        sizeGb: Double? = null,
        fileName: String? = null
    ): ResolvedStream = ResolvedStream(
        addonName = "Torrentio",
        displayName = name,
        detailText = detail,
        playableUrl = url,
        magnetUri = null,
        externalUrl = null,
        videoSizeBytes = sizeGb?.let { (it * 1_073_741_824.0).toLong() },
        fileName = fileName
    )

    @Test
    fun excludedRussianAudio_isStrictlyRejectedEvenWithSuperior4KDolbyVision() {
        val russian4kDv = stream(
            name = "Torrentio RD+\n4K DV",
            detail = "Dune.2024.2160p.DV.Atmos.mkv\n🇷🇺 💾 16.0 GB ⚙️ RD+",
            sizeGb = 16.0
        )
        val english1080p = stream(
            name = "Torrentio RD+\n1080p",
            detail = "Dune.2024.1080p.WEB-DL.DDP5.1.mkv\n🇬🇧 💾 5.2 GB ⚙️ RD+",
            sizeGb = 5.2
        )

        val config = AutoPlayConfig(
            preferredAudioLanguages = listOf("en"),
            excludedAudioLanguages = listOf("ru")
        )
        val result = SmartStreamEvaluator.evaluate(
            streams = listOf(russian4kDv, english1080p),
            config = config,
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 150,
            measuredSpeedMbps = 200.0
        )

        assertNotNull(result.bestCandidate)
        assertEquals(english1080p.playableUrl, result.bestCandidate?.stream?.playableUrl)
        val rusDecision = result.decisionFor(russian4kDv)
        assertFalse(rusDecision!!.eligible)
        assertEquals(StreamSkipCategory.AUDIO_LANGUAGE_EXCLUDED, rusDecision.skipCategory)
        assertTrue(rusDecision.reasonSummary.contains("Russian", ignoreCase = true))
    }

    @Test
    fun multiAudioStream_withEnglishAndRussianIsAllowedWhileRussianOnlyIsRejected() {
        val rusOnly = stream(
            name = "Torrentio RD+ 4K",
            detail = "Movie.2024.2160p.HEVC.RUS.mkv\n🇷🇺 💾 10.0 GB ⚙️ RD+",
            sizeGb = 10.0
        )
        val multiEngRus = stream(
            name = "Torrentio RD+ 4K",
            detail = "Movie.2024.2160p.HEVC.Multi.mkv\n🇬🇧/🇷🇺 💾 11.0 GB ⚙️ RD+",
            sizeGb = 11.0
        )
        val config = AutoPlayConfig(
            preferredAudioLanguages = listOf("en"),
            excludedAudioLanguages = listOf("ru")
        )
        val result = SmartStreamEvaluator.evaluate(
            streams = listOf(rusOnly, multiEngRus),
            config = config,
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 200.0
        )

        assertFalse(result.decisionFor(rusOnly)!!.eligible)
        assertTrue(result.decisionFor(multiEngRus)!!.eligible)
        assertEquals(multiEngRus.playableUrl, result.bestCandidate?.stream?.playableUrl)
    }

    @Test
    fun unknownAudioLanguagePolicy_respectsAllowAndSkip() {
        val untagged = stream(
            name = "Torrentio RD+ 1080p",
            detail = "Mystery.Movie.2024.1080p.WEB-DL.x265.mkv\n💾 4.1 GB ⚙️ RD+",
            sizeGb = 4.1
        )

        val allowResult = SmartStreamEvaluator.evaluate(
            streams = listOf(untagged),
            config = AutoPlayConfig(unknownAudioLanguagePolicy = UnknownLanguagePolicy.ALLOW.name),
            hardware = highEndDvTv,
            isEpisode = false,
            measuredSpeedMbps = 150.0
        )
        assertNotNull(allowResult.bestCandidate)

        val skipResult = SmartStreamEvaluator.evaluate(
            streams = listOf(untagged),
            config = AutoPlayConfig(unknownAudioLanguagePolicy = UnknownLanguagePolicy.SKIP.name),
            hardware = highEndDvTv,
            isEpisode = false,
            measuredSpeedMbps = 150.0
        )
        assertNull(skipResult.bestCandidate)
        assertEquals(StreamSkipCategory.UNKNOWN_AUDIO_LANGUAGE, skipResult.decisionFor(untagged)?.skipCategory)
    }

    @Test
    fun hardFileSizeLimit_separatesMovieAndEpisodeAndNeverOverridesForQuality() {
        val big4kDv = stream(
            name = "Torrentio RD+ 4K DV Atmos",
            detail = "Epic.2024.2160p.DV.Atmos.ENG.mkv\n💾 28.5 GB ⚙️ RD+",
            sizeGb = 28.5
        )
        val small1080p = stream(
            name = "Torrentio RD+ 1080p",
            detail = "Epic.2024.1080p.WEB-DL.ENG.mkv\n💾 4.8 GB ⚙️ RD+",
            sizeGb = 4.8
        )

        // Movie limit = 15 GB -> 28.5 GB 4K DV MUST be rejected
        val movieConfig = AutoPlayConfig(maxMovieSizeGb = 15.0, maxEpisodeSizeGb = 3.0)
        val movieResult = SmartStreamEvaluator.evaluate(
            streams = listOf(big4kDv, small1080p),
            config = movieConfig,
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 140,
            measuredSpeedMbps = 500.0
        )
        assertEquals(small1080p.playableUrl, movieResult.bestCandidate?.stream?.playableUrl)
        assertEquals(StreamSkipCategory.FILE_SIZE_LIMIT, movieResult.decisionFor(big4kDv)?.skipCategory)

        // Episode limit = 3 GB -> even 4.8 GB MUST be rejected for TV episode
        val episodeResult = SmartStreamEvaluator.evaluate(
            streams = listOf(big4kDv, small1080p),
            config = movieConfig,
            hardware = highEndDvTv,
            isEpisode = true,
            durationMinutes = 45,
            measuredSpeedMbps = 500.0
        )
        assertNull(episodeResult.bestCandidate)
        assertTrue(episodeResult.noEligibleReasonSummary.contains("max episode size"))
    }

    @Test
    fun remuxPolicies_excludeAllowAndPrioritizeWhileRespectingSizeLimits() {
        val remux22Gb = stream(
            name = "Torrentio RD+ 4K Remux",
            detail = "Film.2024.2160p.UHD.BluRay.REMUX.DV.Atmos.ENG.mkv\n💾 22.0 GB ⚙️ RD+",
            sizeGb = 22.0
        )
        val webDl14Gb = stream(
            name = "Torrentio RD+ 4K DV",
            detail = "Film.2024.2160p.WEB-DL.DV.Atmos.ENG.mkv\n💾 14.0 GB ⚙️ RD+",
            sizeGb = 14.0
        )

        // 1. EXCLUDE -> Remux rejected
        val excludeRes = SmartStreamEvaluator.evaluate(
            streams = listOf(remux22Gb, webDl14Gb),
            config = AutoPlayConfig(maxMovieSizeGb = 50.0, remuxPolicy = RemuxPolicy.EXCLUDE.name),
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 300.0
        )
        assertFalse(excludeRes.decisionFor(remux22Gb)!!.eligible)
        assertEquals(StreamSkipCategory.REMUX_EXCLUDED, excludeRes.decisionFor(remux22Gb)?.skipCategory)
        assertEquals(webDl14Gb.playableUrl, excludeRes.bestCandidate?.stream?.playableUrl)

        // 2. PRIORITIZE_WHEN_SUITABLE within 50 GB limit -> Remux wins
        val prioritizeRes = SmartStreamEvaluator.evaluate(
            streams = listOf(remux22Gb, webDl14Gb),
            config = AutoPlayConfig(maxMovieSizeGb = 50.0, remuxPolicy = RemuxPolicy.PRIORITIZE_WHEN_SUITABLE.name),
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 300.0
        )
        assertEquals(remux22Gb.playableUrl, prioritizeRes.bestCandidate?.stream?.playableUrl)

        // 3. PRIORITIZE_WHEN_SUITABLE with 18 GB size limit -> Remux STILL rejected by hard size limit!
        val cappedRes = SmartStreamEvaluator.evaluate(
            streams = listOf(remux22Gb, webDl14Gb),
            config = AutoPlayConfig(maxMovieSizeGb = 18.0, remuxPolicy = RemuxPolicy.PRIORITIZE_WHEN_SUITABLE.name),
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 300.0
        )
        assertFalse(cappedRes.decisionFor(remux22Gb)!!.eligible)
        assertEquals(webDl14Gb.playableUrl, cappedRes.bestCandidate?.stream?.playableUrl)
    }

    @Test
    fun networkSustainability_rejectsHighBitrateStreamExceedingSustainedSpeed() {
        // 54 GB over 120 min = ~64.4 Mbps average bitrate; x1.35 headroom = ~87 Mbps required
        val heavy4k = stream(
            name = "Torrentio RD+ 4K",
            detail = "Movie.2024.2160p.HDR10.ENG.mkv\n💾 54.0 GB ⚙️ RD+",
            sizeGb = 54.0
        )
        // 6 GB over 120 min = ~7.15 Mbps average bitrate; x1.35 headroom = ~9.7 Mbps required
        val light1080p = stream(
            name = "Torrentio RD+ 1080p",
            detail = "Movie.2024.1080p.ENG.mkv\n💾 6.0 GB ⚙️ RD+",
            sizeGb = 6.0
        )

        // Device measured 40 Mbps with 25% safety margin -> 30 Mbps sustainable
        val res = SmartStreamEvaluator.evaluate(
            streams = listOf(heavy4k, light1080p),
            config = AutoPlayConfig(maxMovieSizeGb = 100.0, networkSafetyMarginPercent = 25),
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 40.0
        )

        assertFalse(res.decisionFor(heavy4k)!!.eligible)
        assertEquals(StreamSkipCategory.NETWORK_INSUFFICIENT, res.decisionFor(heavy4k)?.skipCategory)
        assertEquals(light1080p.playableUrl, res.bestCandidate?.stream?.playableUrl)
    }

    @Test
    fun dolbyVisionAndHardwareCompatibility_prefersDvOnDvTvAndRejectsIncompatibleDvProfile() {
        val dvP8 = stream(
            name = "Torrentio RD+ 4K DV P8",
            detail = "Film.2024.2160p.DV.Profile.8.HEVC.ENG.mkv\n💾 16.0 GB ⚙️ RD+",
            sizeGb = 16.0
        )
        val dvP7Only = stream(
            name = "Torrentio RD+ 4K DV P7 FEL",
            detail = "Film.2024.2160p.DV.Profile.7.FEL.HEVC.ENG.mkv\n💾 18.0 GB ⚙️ RD+",
            sizeGb = 18.0
        )
        val hdr10Only = stream(
            name = "Torrentio RD+ 4K HDR10",
            detail = "Film.2024.2160p.HDR10.HEVC.ENG.mkv\n💾 16.0 GB ⚙️ RD+",
            sizeGb = 16.0
        )
        val sdr1080p = stream(
            name = "Torrentio RD+ 1080p SDR",
            detail = "Film.2024.1080p.x264.ENG.mkv\n💾 4.0 GB ⚙️ RD+",
            sizeGb = 4.0
        )

        // On DV-capable TV supporting P5 & P8: DV P8 wins over HDR10; P7-only rejected!
        val dvTvRes = SmartStreamEvaluator.evaluate(
            streams = listOf(hdr10Only, dvP7Only, dvP8),
            config = AutoPlayConfig(videoFormatPriority = VideoFormatPreference.DEFAULT_ORDER),
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 250.0
        )
        assertEquals(dvP8.playableUrl, dvTvRes.bestCandidate?.stream?.playableUrl)
        assertFalse(dvTvRes.decisionFor(dvP7Only)!!.eligible)
        assertEquals(StreamSkipCategory.VIDEO_FORMAT_UNSUPPORTED, dvTvRes.decisionFor(dvP7Only)?.skipCategory)

        // On 1080p non-DV bedroom TV: 4K streams rejected, 1080p SDR wins
        val bedroomRes = SmartStreamEvaluator.evaluate(
            streams = listOf(dvP8, hdr10Only, sdr1080p),
            config = AutoPlayConfig(maxResolution = ResolutionCap.UHD_4K.name),
            hardware = bedroom1080pTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 100.0
        )
        assertEquals(sdr1080p.playableUrl, bedroomRes.bestCandidate?.stream?.playableUrl)
        assertEquals(StreamSkipCategory.RESOLUTION_UNSUPPORTED, bedroomRes.decisionFor(dvP8)?.skipCategory)
    }

    @Test
    fun audioCompatibilityAndRealDebridCaching_rejectsUnsupportedTrueHdAndUncachedDebrid() {
        val trueHdOnly = stream(
            name = "Torrentio RD+ 1080p TrueHD",
            detail = "Movie.2024.1080p.TrueHD.7.1.ENG.mkv\n💾 6.0 GB ⚙️ RD+",
            sizeGb = 6.0
        )
        val uncachedRd = stream(
            name = "Torrentio [RD download] 1080p",
            detail = "Movie.2024.1080p.DDP5.1.ENG.mkv\n💾 5.0 GB ⚙️ [RD download]",
            sizeGb = 5.0
        )
        val cachedEac3 = stream(
            name = "Torrentio RD+ 1080p",
            detail = "Movie.2024.1080p.DDP5.1.ENG.mkv\n💾 5.0 GB ⚙️ RD+",
            sizeGb = 5.0
        )

        val res = SmartStreamEvaluator.evaluate(
            streams = listOf(trueHdOnly, uncachedRd, cachedEac3),
            config = AutoPlayConfig(),
            hardware = bedroom1080pTv,
            isEpisode = false,
            durationMinutes = 110,
            measuredSpeedMbps = 100.0
        )

        assertEquals(StreamSkipCategory.AUDIO_FORMAT_UNSUPPORTED, res.decisionFor(trueHdOnly)?.skipCategory)
        assertEquals(StreamSkipCategory.UNCACHED_DEBRID, res.decisionFor(uncachedRd)?.skipCategory)
        assertEquals(cachedEac3.playableUrl, res.bestCandidate?.stream?.playableUrl)
    }

    @Test
    fun networkSpeedEstimator_appliesEwmaCapAndSafetyMargin() {
        val first = NetworkSpeedEstimator.recordPassiveSample(0.0, 100.0)
        assertEquals(85.0, first, 0.01)

        // Single huge burst spike is clamped to 1.75x previous before EWMA smoothing
        val smoothed = NetworkSpeedEstimator.recordPassiveSample(first, 900.0)
        assertTrue("Burst spike must be smoothed conservatively", smoothed < 120.0)

        val effective = NetworkSpeedEstimator.computeEffectiveSustainableMbps(
            measuredSpeedMbps = 120.0,
            linkSpeedHintMbps = 50.0,
            config = AutoPlayConfig(networkBandwidthCapMbps = 80.0, networkSafetyMarginPercent = 25)
        )
        assertEquals(60.0, effective, 0.01)

        assertEquals(142, StreamMetadataParser.parseRuntimeMinutes("2h 22m"))
        assertEquals(52, StreamMetadataParser.parseRuntimeMinutes("52 min"))
    }

    @Test
    fun fourKPrioritization_prefers4kOver1080pEvenWhen1080pHasRicherTagsOrUnmeasuredLinkHint() {
        val sparse4kHdr = stream(
            name = "Torrentio RD+\n4K",
            detail = "Movie.2024.2160p.HDR10.WEB-DL.mkv\n💾 16.5 GB ⚙️ RD+",
            sizeGb = 16.5
        )
        val verbose1080pAtmos = stream(
            name = "Torrentio RD+\n1080p",
            detail = "Movie.2024.1080p.HDR10.WEB-DL.DDP5.1.Atmos.ENG.mkv\n🇬🇧 💾 3.8 GB ⚙️ RD+",
            sizeGb = 3.8
        )
        // Even with unmeasured speed (0.0) and a low Android linkSpeedHint stub (15 Mbps),
        // 4K must NOT be falsely rejected or outscored by 1080p!
        val res = SmartStreamEvaluator.evaluate(
            streams = listOf(verbose1080pAtmos, sparse4kHdr),
            config = AutoPlayConfig(maxResolution = ResolutionCap.UHD_4K.name, maxMovieSizeGb = 25.0),
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 120,
            measuredSpeedMbps = 0.0,
            linkSpeedHintMbps = 15.0
        )
        assertNotNull(res.bestCandidate)
        assertEquals(sparse4kHdr.playableUrl, res.bestCandidate?.stream?.playableUrl)

        // 4K SDR also beats 1080p SDR with verbose Atmos/ENG tags on a 4K TV
        val sparse4kSdr = stream(
            name = "Torrentio RD+ 4K",
            detail = "Classic.2024.3840x2160.WEB-DL.mkv\n💾 12.0 GB ⚙️ RD+",
            sizeGb = 12.0
        )
        val verbose1080pSdr = stream(
            name = "Torrentio RD+ 1080p",
            detail = "Classic.2024.1080p.DDP5.1.Atmos.ENG.mkv\n🇬🇧 💾 3.2 GB ⚙️ RD+",
            sizeGb = 3.2
        )
        val sdrRes = SmartStreamEvaluator.evaluate(
            streams = listOf(verbose1080pSdr, sparse4kSdr),
            config = AutoPlayConfig(maxResolution = ResolutionCap.UHD_4K.name, maxMovieSizeGb = 25.0),
            hardware = highEndDvTv,
            isEpisode = false,
            durationMinutes = 115,
            measuredSpeedMbps = 150.0
        )
        assertEquals(sparse4kSdr.playableUrl, sdrRes.bestCandidate?.stream?.playableUrl)
    }

    @Test
    fun passivePlaybackSamples_neverDragDownEstablishedSpeed() {
        var measured = 260.0
        val lowPlaybackSamples = listOf(4.2, 6.5, 8.0, 5.1, 12.0, 3.8, 9.4, 7.2, 6.0, 11.5)
        repeat(2) {
            for (sample in lowPlaybackSamples) {
                measured = NetworkSpeedEstimator.recordPassiveSample(measured, sample)
            }
        }
        assertEquals(260.0, measured, 0.001)

        // Higher burst throughput can still smoothly raise an underestimate
        val raised = NetworkSpeedEstimator.recordPassiveSample(measured, 360.0)
        assertTrue("Expected higher passive burst to smoothly raise estimate", raised > 260.0 && raised < 360.0)
    }

    @Test
    fun autoSpeedRefresh_retriesOnAbnormalDipAndPreservesHealthySpeedOnTransientFailure() = runBlocking {
        val now = 1_700_000_000_000L
        assertTrue(NetworkSpeedEstimator.shouldAutoRefreshSpeed(0.0, 0L, now))
        assertFalse(NetworkSpeedEstimator.shouldAutoRefreshSpeed(250.0, now - 2L * 3_600_000L, now))
        assertTrue(
            NetworkSpeedEstimator.shouldAutoRefreshSpeed(
                250.0,
                now - NetworkSpeedEstimator.AUTO_REFRESH_INTERVAL_MS - 1_000L,
                now
            )
        )

        // Abnormal >10x dip triggers confirmation retry and takes the healthy confirmed speed
        var confirmationCount = 0
        val dipResult = SpeedTestResult(22.0, 16.5, 38L, "Cloudflare CDN")
        val recovered = NetworkSpeedEstimator.resolveAutoSpeedTestUpdate(
            previousMbps = 250.0,
            firstResult = dipResult,
            runConfirmationProbe = {
                confirmationCount += 1
                SpeedTestResult(240.0, 180.0, 18L, "Cloudflare CDN")
            }
        )
        assertEquals(1, confirmationCount)
        assertNotNull(recovered)
        assertEquals(240.0, recovered!!.measuredMbps, 0.01)

        // If confirmation probe fails transiently, return null so healthy 250 Mbps is preserved
        val failedConfirm = NetworkSpeedEstimator.resolveAutoSpeedTestUpdate(
            previousMbps = 250.0,
            firstResult = dipResult,
            runConfirmationProbe = {
                SpeedTestResult(0.0, 0.0, 0L, "Unavailable", errorMessage = "Timeout")
            }
        )
        assertNull(failedConfirm)
    }
}
