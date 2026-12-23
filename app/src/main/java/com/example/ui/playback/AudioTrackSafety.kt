package com.example.ui.playback

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi

data class AudioSwitchSnapshot(
    val previousParams: TrackSelectionParameters,
    val targetTrackId: String,
    val targetTrackLabel: String,
    val resumePositionMs: Long,
    val wasPlaying: Boolean,
    val switchedAtMs: Long
)

/**
 * Helpers for presenting audio codecs cleanly and recovering seamlessly if a user selects
 * an audio track (such as Dolby TrueHD or DTS-HD) that the current TV/receiver cannot decode
 * or pass through.
 */
object AudioTrackSafety {
    const val DEFAULT_RECOVERY_WINDOW_MS = 12_000L

    fun formatAudioCodecLabel(sampleMimeType: String?, codecs: String? = null): String {
        val mime = sampleMimeType?.lowercase().orEmpty()
        val codecHint = codecs?.lowercase().orEmpty()
        return when {
            mime == "audio/true-hd" || codecHint.contains("mlpa") || codecHint.contains("truehd") ->
                "Dolby TrueHD"
            mime == "audio/eac3-joc" || codecHint.contains("ec+3") ->
                "Dolby Atmos (DD+)"
            mime == "audio/eac3" || codecHint.contains("ec-3") ->
                "Dolby Digital+"
            mime == "audio/ac3" || codecHint.contains("ac-3") ->
                "Dolby Digital"
            mime == "audio/ac4" || codecHint.contains("ac-4") ->
                "Dolby AC-4"
            mime == "audio/vnd.dts.hd" || mime == "audio/vnd.dts.hd;profile=lbr" || codecHint.contains("dtsh") ->
                "DTS-HD"
            mime == "audio/vnd.dts.uhd" || codecHint.contains("dtsx") ->
                "DTS:X"
            mime == "audio/vnd.dts" || codecHint.contains("dtsc") ->
                "DTS"
            mime == "audio/mp4a-latm" ->
                "AAC"
            mime == "audio/opus" ->
                "Opus"
            mime == "audio/flac" ->
                "FLAC"
            mime == "audio/mpeg" ->
                "MP3"
            mime == "audio/raw" ->
                "PCM"
            mime.isNotBlank() ->
                mime.substringAfter("/").uppercase()
            else -> ""
        }
    }

    fun formatChannelLayout(channelCount: Int): String = when (channelCount) {
        8 -> "7.1"
        6 -> "5.1"
        2 -> "Stereo"
        1 -> "Mono"
        else -> if (channelCount > 0) "${channelCount}ch" else ""
    }

    fun buildAudioTrackDetail(
        languageDisplay: String,
        label: String,
        channelCount: Int,
        sampleMimeType: String?,
        isSupported: Boolean,
        codecs: String? = null
    ): String {
        val channels = formatChannelLayout(channelCount)
        val codecLabel = formatAudioCodecLabel(sampleMimeType, codecs)
        val parts = mutableListOf<String>()
        if (languageDisplay.isNotBlank() && !languageDisplay.equals(label, ignoreCase = true)) {
            parts += languageDisplay
        }
        if (channels.isNotBlank() && !label.contains(channels, ignoreCase = true)) {
            parts += channels
        }
        if (codecLabel.isNotBlank() && !label.contains(codecLabel, ignoreCase = true)) {
            parts += codecLabel
        }
        if (!isSupported) {
            parts += "Unsupported on this device"
        }
        return parts.joinToString(" • ")
    }

    @OptIn(UnstableApi::class)
    fun isAudioOrDecoderErrorCode(errorCode: Int): Boolean {
        return when (errorCode) {
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> true
            else -> false
        }
    }

    fun shouldRecoverFromAudioTrackSwitch(
        errorCode: Int,
        hasActiveAudioSwitch: Boolean,
        elapsedSinceSwitchMs: Long,
        maxRecoveryWindowMs: Long = DEFAULT_RECOVERY_WINDOW_MS
    ): Boolean {
        if (!hasActiveAudioSwitch) return false
        if (isAudioOrDecoderErrorCode(errorCode)) return true
        return elapsedSinceSwitchMs in 0L..maxRecoveryWindowMs
    }
}
