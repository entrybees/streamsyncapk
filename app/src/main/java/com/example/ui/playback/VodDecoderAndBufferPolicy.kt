package com.example.ui.playback

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.upstream.DefaultAllocator

/**
 * Memory-tier tuned VOD buffer budgets + asynchronous MediaCodec queueing +
 * smart Dolby Vision (Profile 7 / Profile 8) -> hardware 4K HDR10 fallback policy.
 */
@OptIn(UnstableApi::class)
object VodDecoderAndBufferPolicy {

    data class VodBufferProfile(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
        val targetBufferBytes: Int,
        val backBufferDurationMs: Int
    )

    private const val MB = 1024 * 1024
    private const val GB = 1024L * 1024L * 1024L

    /**
     * Picks a RAM-safe VOD buffer budget so low-RAM TV sticks (1.5–2 GB Fire TV / Google TV)
     * never hit OS memory thrashing on 24–60 GB 4K streams while keeping a strong cushion for
     * VBR action spikes.
     */
    fun resolveVodBufferProfile(totalRamBytes: Long, isLowRamDevice: Boolean): VodBufferProfile {
        return when {
            isLowRamDevice || totalRamBytes in 1L..(2_600_000_000L) -> VodBufferProfile(
                minBufferMs = 15_000,
                maxBufferMs = 30_000,
                bufferForPlaybackMs = 2_000,
                bufferForPlaybackAfterRebufferMs = 4_000,
                targetBufferBytes = 64 * MB,
                backBufferDurationMs = 5_000
            )
            totalRamBytes in 2_600_000_001L..(5L * GB) -> VodBufferProfile(
                minBufferMs = 20_000,
                maxBufferMs = 40_000,
                bufferForPlaybackMs = 2_000,
                bufferForPlaybackAfterRebufferMs = 4_000,
                targetBufferBytes = 96 * MB,
                backBufferDurationMs = 8_000
            )
            else -> VodBufferProfile(
                minBufferMs = 25_000,
                maxBufferMs = 50_000,
                bufferForPlaybackMs = 2_000,
                bufferForPlaybackAfterRebufferMs = 4_000,
                targetBufferBytes = 128 * MB,
                backBufferDurationMs = 10_000
            )
        }
    }

    fun buildVodLoadControl(context: Context): DefaultLoadControl {
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRam = runCatching {
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem
        }.getOrDefault(0L)
        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val profile = resolveVodBufferProfile(totalRam, isLowRam)

        return DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(/* trimOnReset= */ true, 64 * 1024))
            .setBufferDurationsMs(
                profile.minBufferMs,
                profile.maxBufferMs,
                profile.bufferForPlaybackMs,
                profile.bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(profile.targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(profile.backBufferDurationMs, /* retainBackBufferFromKeyframe= */ true)
            .build()
    }

    /**
     * Creates a VOD [DefaultRenderersFactory] with:
     * - Decoder fallback enabled (uses Media3's built-in async MediaCodec queueing on API 31+
     *   without forcing it on older Fire OS / MediaTek OMX codecs that can deadlock)
     * - Optional hardware HEVC HDR10 decoder selector for hybrid Dolby Vision (Profile 7 / 8)
     *   fallback when a device's vendor DV decoder drops frames or when Prefer HDR10 is enabled.
     */
    fun buildVodRenderersFactory(
        context: Context,
        forceHdr10HevcFallback: Boolean
    ): DefaultRenderersFactory {
        val factory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)

        if (forceHdr10HevcFallback) {
            factory.setMediaCodecSelector(Hdr10FallbackMediaCodecSelector)
        }
        return factory
    }

    /**
     * MediaCodecSelector that bypasses vendor Dolby Vision decoders (`video/dolby-vision`) and
     * routes the stream to the device's hardware HEVC 10-bit decoder so hybrid Profile 7/8
     * `DV|HDR` MKVs play cleanly as 4K HDR10.
     */
    private object Hdr10FallbackMediaCodecSelector : MediaCodecSelector {
        override fun getDecoderInfos(
            mimeType: String,
            requiresSecureDecoder: Boolean,
            requiresTunnelingDecoder: Boolean
        ): MutableList<MediaCodecInfo> {
            if (mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)) {
                val hevcDecoders = runCatching {
                    MediaCodecUtil.getDecoderInfos(
                        MimeTypes.VIDEO_H265,
                        requiresSecureDecoder,
                        requiresTunnelingDecoder
                    )
                }.getOrDefault(emptyList())
                if (hevcDecoders.isNotEmpty()) {
                    // Prefer hardware HEVC decoders first so we never accidentally pick CPU HEVC
                    val hwFirst = hevcDecoders.sortedByDescending { it.hardwareAccelerated }
                    return hwFirst.toMutableList()
                }
            }
            return MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
        }
    }

    /**
     * Returns true ONLY when the Dolby Vision stream is known (or strongly indicated by hybrid
     * `DV|HDR` metadata) to contain an HDR10-compatible 10-bit HEVC base layer.
     *
     * Explicitly returns `false` for Dolby Vision Profile 5 (`dvhe.05` / `dvh1.05`), which uses
     * IPTPQc2 color space without an HDR10 base layer and would render green/purple if stripped.
     */
    fun hasHdr10BaseLayer(videoCodecs: String?, streamMetadataHint: String = ""): Boolean {
        val codecLower = videoCodecs.orEmpty().trim().lowercase()
        if (codecLower.isNotEmpty()) {
            // Profile 5 has NO HDR10 base layer — never strip Dolby Vision on Profile 5
            if (codecLower.startsWith("dvhe.05") || codecLower.startsWith("dvh1.05")) {
                return false
            }
            // Profile 7 (Blu-ray dual-layer) and Profile 8 (cross-compatible HDR10/HLG base layer)
            if (codecLower.startsWith("dvhe.07") ||
                codecLower.startsWith("dvh1.07") ||
                codecLower.startsWith("dvav.07") ||
                codecLower.startsWith("dvhe.08") ||
                codecLower.startsWith("dvh1.08")
            ) {
                return true
            }
        }
        val upper = streamMetadataHint.uppercase()
        if (Regex("\\b(PROFILE\\s*5|P5|DV5)\\b").containsMatchIn(upper)) {
            return false
        }
        val mentionsDv = upper.contains("DOLBY VISION") ||
            Regex("\\b(DV|DOVI)\\b").containsMatchIn(upper) ||
            codecLower.startsWith("dvhe") ||
            codecLower.startsWith("dvh1")
        if (!mentionsDv) return false

        val mentionsHybridHdr = upper.contains("DV|HDR") ||
            upper.contains("HDR|DV") ||
            upper.contains("DV.HDR") ||
            upper.contains("HDR.DV") ||
            upper.contains("HDR10") ||
            upper.contains("REMUX") ||
            upper.contains("BLURAY") ||
            upper.contains("BLU-RAY") ||
            upper.contains("PROFILE 7") ||
            upper.contains("PROFILE 8") ||
            Regex("\\bHDR\\b").containsMatchIn(upper)
        return mentionsHybridHdr
    }

    /**
     * Returns true when [decoderName] or [videoMimeType] indicates playback is currently routed
     * through a Dolby Vision decoder.
     */
    fun isUsingDolbyVisionDecoder(decoderName: String?, videoMimeType: String?): Boolean {
        val dec = decoderName.orEmpty().lowercase()
        if (dec.contains("dolby_vision") || dec.contains("dolbyvision") || dec.contains("dvhe") || dec.contains("dovi")) {
            return true
        }
        return videoMimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)
    }
}

/**
 * Monitors rendered vs. dropped video frames while playing a Dolby Vision stream with a healthy
 * buffer. Ignores initial startup/seek warm-up frames and triggers an automatic HDR10 fallback
 * only when the Dolby Vision decoder sustains heavy frame drops (e.g. >= 6% over >= 120 frames).
 */
class DolbyVisionFrameDropWatchdog(
    private val warmupDurationMs: Long = 2_500L,
    private val minSampleFrames: Int = 120,
    private val minDroppedFrames: Int = 10,
    private val dropRatioThreshold: Double = 0.06
) {
    private var playingWarmupMs: Long = 0L
    private var baselineCaptured: Boolean = false
    private var baseRendered: Int = 0
    private var baseDropped: Int = 0
    private var triggered: Boolean = false

    fun reset() {
        playingWarmupMs = 0L
        baselineCaptured = false
        baseRendered = 0
        baseDropped = 0
        triggered = false
    }

    /**
     * Feeds a periodic playback sample. Returns `true` exactly once when sustained heavy frame
     * drops warrant switching from the Dolby Vision decoder to hardware 4K HDR10.
     */
    fun onSample(
        deltaMs: Long,
        isPlaying: Boolean,
        bufferedAheadMs: Long,
        renderedFramesTotal: Int,
        droppedFramesTotal: Int,
        isDolbyVisionActive: Boolean,
        hasHdr10BaseLayer: Boolean
    ): Boolean {
        if (triggered || !isDolbyVisionActive || !hasHdr10BaseLayer) return false
        if (!isPlaying || bufferedAheadMs < 3_000L) return false

        if (playingWarmupMs < warmupDurationMs) {
            playingWarmupMs += deltaMs.coerceAtLeast(0L)
            return false
        }

        if (!baselineCaptured) {
            baselineCaptured = true
            baseRendered = renderedFramesTotal
            baseDropped = droppedFramesTotal
            return false
        }

        // Handle decoder counter resets cleanly
        if (renderedFramesTotal < baseRendered || droppedFramesTotal < baseDropped) {
            baseRendered = renderedFramesTotal
            baseDropped = droppedFramesTotal
            return false
        }

        val deltaRendered = renderedFramesTotal - baseRendered
        val deltaDropped = droppedFramesTotal - baseDropped
        val totalDelta = deltaRendered + deltaDropped
        if (totalDelta < minSampleFrames) return false

        val dropRatio = deltaDropped.toDouble() / totalDelta.toDouble()
        if (deltaDropped >= minDroppedFrames && dropRatio >= dropRatioThreshold) {
            triggered = true
            return true
        }

        // Slide baseline periodically when healthy so a future action scene gets a fresh window
        if (totalDelta >= minSampleFrames * 2) {
            baseRendered = renderedFramesTotal
            baseDropped = droppedFramesTotal
        }
        return false
    }
}
