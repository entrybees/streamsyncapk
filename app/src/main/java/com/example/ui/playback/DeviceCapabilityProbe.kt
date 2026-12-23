package com.example.ui.playback

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import com.example.data.model.AudioFormatPreference
import com.example.data.model.DeviceHardwareCapabilities

/**
 * Inspects real Android display, HDR, MediaCodec hardware decoder, and AudioManager output
 * capabilities on the current device. Uses safe fallbacks on older SDKs or virtualized test hosts.
 */
object DeviceCapabilityProbe {

    fun probe(context: Context): DeviceHardwareCapabilities {
        val appContext = context.applicationContext
        val displayInfo = probeDisplay(appContext)
        val codecInfo = probeCodecs()
        val audioInfo = probeAudio(appContext)
        val isTv = isTelevisionDevice(appContext)

        // Many built-in 4K Android TV / Google TV sets render the Android UI compositor at 1080p
        // so Display.supportedModes only exposes 1920x1080 while hardware video overlays output
        // native 3840x2160. When HDR/DV or single-mode TV UI is detected alongside a real 4K
        // hardware decoder, promote display resolution to 3840x2160 so 4K streams are not falsely skipped.
        val hasAnyHdr = displayInfo.supportsDolbyVision ||
            displayInfo.supportsHdr10 ||
            displayInfo.supportsHdr10Plus ||
            displayInfo.supportsHlg
        val promoteTo4k = displayInfo.maxHeight < 2160 &&
            codecInfo.supports4kVideoDecode &&
            ((isTv && (hasAnyHdr || displayInfo.modeCount <= 1)) || (hasAnyHdr && displayInfo.supportsDolbyVision))

        val effectiveWidth = if (promoteTo4k) 3840 else displayInfo.maxWidth
        val effectiveHeight = if (promoteTo4k) 2160 else displayInfo.maxHeight

        // Dolby Vision requires BOTH display support AND a Dolby Vision decoder on-device.
        val effectiveDvSupported = displayInfo.supportsDolbyVision && codecInfo.hasDolbyVisionDecoder
        val effectiveDvProfiles = if (effectiveDvSupported) {
            codecInfo.dolbyVisionProfiles
        } else {
            emptyList()
        }

        return DeviceHardwareCapabilities(
            maxDisplayWidth = effectiveWidth,
            maxDisplayHeight = effectiveHeight,
            supportsDolbyVision = effectiveDvSupported,
            supportedDolbyVisionProfiles = effectiveDvProfiles,
            supportsHdr10 = displayInfo.supportsHdr10,
            supportsHdr10Plus = displayInfo.supportsHdr10Plus,
            supportsHlg = displayInfo.supportsHlg,
            supportsHevcHardware = codecInfo.supportsHevcHardware,
            supportsAv1Hardware = codecInfo.supportsAv1Hardware,
            supportsVp9Hardware = codecInfo.supportsVp9Hardware,
            supportedAudioFormats = audioInfo.supportedFormats,
            supportsAudioPassthrough = audioInfo.supportsPassthrough,
            probedAtMs = System.currentTimeMillis()
        ).normalized()
    }

    private fun isTelevisionDevice(context: Context): Boolean {
        val uiMode = runCatching {
            (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        }.getOrNull()
        val hasLeanback = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        }.getOrDefault(false)
        return uiMode == Configuration.UI_MODE_TYPE_TELEVISION || hasLeanback
    }

    private data class DisplayProbeResult(
        val maxWidth: Int,
        val maxHeight: Int,
        val modeCount: Int,
        val supportsDolbyVision: Boolean,
        val supportsHdr10: Boolean,
        val supportsHdr10Plus: Boolean,
        val supportsHlg: Boolean
    )

    private fun probeDisplay(context: Context): DisplayProbeResult {
        val dm = runCatching {
            context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        }.getOrNull()
        val display = runCatching {
            dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: dm?.displays?.firstOrNull()
        }.getOrNull()

        var maxW = context.resources.displayMetrics.widthPixels.coerceAtLeast(320)
        var maxH = context.resources.displayMetrics.heightPixels.coerceAtLeast(240)
        var modeCount = 0
        var supportsDv = false
        var supportsHdr10 = false
        var supportsHdr10Plus = false
        var supportsHlg = false

        if (display != null) {
            runCatching {
                display.mode?.let { activeMode ->
                    if (activeMode.physicalWidth * activeMode.physicalHeight >= maxW * maxH) {
                        maxW = activeMode.physicalWidth
                        maxH = activeMode.physicalHeight
                    }
                }
                val modes = display.supportedModes.orEmpty()
                modeCount = modes.size
                modes.forEach { mode ->
                    if (mode.physicalWidth * mode.physicalHeight >= maxW * maxH) {
                        maxW = mode.physicalWidth
                        maxH = mode.physicalHeight
                    }
                }
            }
            // Ensure landscape-canonical width >= height for resolution comparisons (e.g. 3840x2160)
            if (maxH > maxW) {
                val tmp = maxW
                maxW = maxH
                maxH = tmp
            }

            runCatching {
                @Suppress("DEPRECATION")
                val hdrTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    display.mode?.supportedHdrTypes?.takeIf { it.isNotEmpty() }
                        ?: display.hdrCapabilities?.supportedHdrTypes
                } else {
                    display.hdrCapabilities?.supportedHdrTypes
                }
                hdrTypes?.forEach { type ->
                    when (type) {
                        Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> supportsDv = true
                        Display.HdrCapabilities.HDR_TYPE_HDR10 -> supportsHdr10 = true
                        Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> supportsHdr10Plus = true
                        Display.HdrCapabilities.HDR_TYPE_HLG -> supportsHlg = true
                    }
                }
            }
        }

        return DisplayProbeResult(
            maxWidth = maxW,
            maxHeight = maxH,
            modeCount = modeCount,
            supportsDolbyVision = supportsDv,
            supportsHdr10 = supportsHdr10 || supportsHdr10Plus,
            supportsHdr10Plus = supportsHdr10Plus,
            supportsHlg = supportsHlg
        )
    }

    private data class CodecProbeResult(
        val supportsHevcHardware: Boolean,
        val supportsAv1Hardware: Boolean,
        val supportsVp9Hardware: Boolean,
        val supports4kVideoDecode: Boolean,
        val hasDolbyVisionDecoder: Boolean,
        val dolbyVisionProfiles: List<Int>
    )

    private fun probeCodecs(): CodecProbeResult {
        var hevcHw = false
        var av1Hw = false
        var vp9Hw = false
        var supports4kDecode = false
        var dvDecoder = false
        val dvProfiles = mutableSetOf<Int>()

        runCatching {
            val codecInfos = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            for (info in codecInfos) {
                if (info.isEncoder) continue
                val isHardware = isHardwareAcceleratedDecoder(info)
                for (type in info.supportedTypes) {
                    when {
                        type.equals("video/hevc", ignoreCase = true) -> {
                            if (isHardware) {
                                hevcHw = true
                                if (supports4kSize(info, type)) supports4kDecode = true
                            }
                        }
                        type.equals("video/av01", ignoreCase = true) -> {
                            if (isHardware) {
                                av1Hw = true
                                if (supports4kSize(info, type)) supports4kDecode = true
                            }
                        }
                        type.equals("video/x-vnd.on2.vp9", ignoreCase = true) -> {
                            if (isHardware) {
                                vp9Hw = true
                                if (supports4kSize(info, type)) supports4kDecode = true
                            }
                        }
                        type.equals("video/dolby-vision", ignoreCase = true) -> {
                            dvDecoder = true
                            if (isHardware && supports4kSize(info, type)) supports4kDecode = true
                            runCatching {
                                val caps = info.getCapabilitiesForType(type)
                                caps.profileLevels?.forEach { pl ->
                                    mapDolbyVisionProfileConstant(pl.profile)?.let { dvProfiles.add(it) }
                                }
                            }
                        }
                    }
                }
            }
        }

        return CodecProbeResult(
            supportsHevcHardware = hevcHw,
            supportsAv1Hardware = av1Hw,
            supportsVp9Hardware = vp9Hw,
            supports4kVideoDecode = supports4kDecode,
            hasDolbyVisionDecoder = dvDecoder,
            dolbyVisionProfiles = dvProfiles.sorted()
        )
    }

    private fun supports4kSize(info: MediaCodecInfo, mimeType: String): Boolean {
        return runCatching {
            val videoCaps = info.getCapabilitiesForType(mimeType)?.videoCapabilities ?: return@runCatching false
            videoCaps.isSizeSupported(3840, 2160) ||
                (videoCaps.supportedWidths.upper >= 3840 && videoCaps.supportedHeights.upper >= 2160)
        }.getOrDefault(false)
    }

    private fun isHardwareAcceleratedDecoder(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return info.isHardwareAccelerated && !info.isSoftwareOnly
        }
        val lower = info.name.lowercase()
        return !lower.startsWith("omx.google.") &&
            !lower.startsWith("c2.android.") &&
            !lower.contains(".sw.") &&
            !lower.contains("software")
    }

    internal fun mapDolbyVisionProfileConstant(profile: Int): Int? = when (profile) {
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvavPer -> 0
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvavPen -> 1
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDer -> 2
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDen -> 3
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDtr -> 4
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheStn -> 5
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDth -> 6
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDtb -> 7
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheSt -> 8
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvavSe -> 9
        else -> null
    }

    private data class AudioProbeResult(
        val supportedFormats: List<String>,
        val supportsPassthrough: Boolean
    )

    private fun probeAudio(context: Context): AudioProbeResult {
        val supported = linkedSetOf(AudioFormatPreference.AAC.name)
        var passthrough = false

        // Check software/hardware audio decoders via MediaCodecList
        runCatching {
            val codecInfos = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            for (info in codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    when (type.lowercase()) {
                        "audio/ac3" -> supported.add(AudioFormatPreference.AC3.name)
                        "audio/eac3" -> supported.add(AudioFormatPreference.EAC3.name)
                        "audio/eac3-joc" -> {
                            supported.add(AudioFormatPreference.EAC3.name)
                            supported.add(AudioFormatPreference.DOLBY_ATMOS.name)
                        }
                        "audio/true-hd" -> supported.add(AudioFormatPreference.DOLBY_TRUEHD.name)
                        "audio/vnd.dts" -> supported.add(AudioFormatPreference.DTS.name)
                        "audio/vnd.dts.hd" -> supported.add(AudioFormatPreference.DTS_HD_MA.name)
                    }
                }
            }
        }

        // Inspect active audio output endpoints (HDMI, ARC/eARC, S/PDIF, TV speakers)
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
            for (device in outputs) {
                val isDigitalSink = device.type == AudioDeviceInfo.TYPE_HDMI ||
                    device.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        device.type == AudioDeviceInfo.TYPE_HDMI_EARC) ||
                    device.type == AudioDeviceInfo.TYPE_LINE_DIGITAL
                val encodings = device.encodings
                for (enc in encodings) {
                    when (enc) {
                        AudioFormat.ENCODING_AC3 -> {
                            supported.add(AudioFormatPreference.AC3.name)
                            if (isDigitalSink) passthrough = true
                        }
                        AudioFormat.ENCODING_E_AC3 -> {
                            supported.add(AudioFormatPreference.EAC3.name)
                            if (isDigitalSink) passthrough = true
                        }
                        AudioFormat.ENCODING_E_AC3_JOC -> {
                            supported.add(AudioFormatPreference.EAC3.name)
                            supported.add(AudioFormatPreference.DOLBY_ATMOS.name)
                            if (isDigitalSink) passthrough = true
                        }
                        AudioFormat.ENCODING_DOLBY_TRUEHD -> {
                            supported.add(AudioFormatPreference.DOLBY_TRUEHD.name)
                            supported.add(AudioFormatPreference.DOLBY_ATMOS.name)
                            if (isDigitalSink) passthrough = true
                        }
                        AudioFormat.ENCODING_DTS -> {
                            supported.add(AudioFormatPreference.DTS.name)
                            if (isDigitalSink) passthrough = true
                        }
                        AudioFormat.ENCODING_DTS_HD -> {
                            supported.add(AudioFormatPreference.DTS.name)
                            supported.add(AudioFormatPreference.DTS_HD_MA.name)
                            if (isDigitalSink) passthrough = true
                        }
                        else -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                                enc == AudioFormat.ENCODING_DTS_UHD_P1
                            ) {
                                supported.add(AudioFormatPreference.DTS_HD_MA.name)
                                if (isDigitalSink) passthrough = true
                            }
                        }
                    }
                }
            }
        }

        // Ensure baseline AC3/E-AC3 decoding is never accidentally hidden on Android TV/modern devices
        // where ExoPlayer/platform codecs exist, while keeping lossless formats strictly gated.
        if (AudioFormatPreference.AC3.name !in supported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            supported.add(AudioFormatPreference.AC3.name)
        }

        return AudioProbeResult(
            supportedFormats = supported.toList(),
            supportsPassthrough = passthrough
        )
    }
}
