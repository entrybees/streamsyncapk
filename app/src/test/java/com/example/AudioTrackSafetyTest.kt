package com.example

import androidx.media3.common.PlaybackException
import com.example.ui.playback.AudioTrackSafety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTrackSafetyTest {

    @Test
    fun formatAudioCodecLabel_mapsTrueHdAndCommonSurroundCodecs() {
        assertEquals("Dolby TrueHD", AudioTrackSafety.formatAudioCodecLabel("audio/true-hd"))
        assertEquals("Dolby Atmos (DD+)", AudioTrackSafety.formatAudioCodecLabel("audio/eac3-joc"))
        assertEquals("Dolby Digital+", AudioTrackSafety.formatAudioCodecLabel("audio/eac3"))
        assertEquals("Dolby Digital", AudioTrackSafety.formatAudioCodecLabel("audio/ac3"))
        assertEquals("DTS-HD", AudioTrackSafety.formatAudioCodecLabel("audio/vnd.dts.hd"))
        assertEquals("AAC", AudioTrackSafety.formatAudioCodecLabel("audio/mp4a-latm"))
    }

    @Test
    fun buildAudioTrackDetail_marksUnsupportedTrueHdClearly() {
        val supported51 = AudioTrackSafety.buildAudioTrackDetail(
            languageDisplay = "English",
            label = "English",
            channelCount = 6,
            sampleMimeType = "audio/eac3",
            isSupported = true
        )
        assertEquals("5.1 • Dolby Digital+", supported51)

        val unsupportedTrueHd = AudioTrackSafety.buildAudioTrackDetail(
            languageDisplay = "English",
            label = "English",
            channelCount = 8,
            sampleMimeType = "audio/true-hd",
            isSupported = false
        )
        assertEquals("7.1 • Dolby TrueHD • Unsupported on this device", unsupportedTrueHd)
    }

    @Test
    fun isAudioOrDecoderErrorCode_matchesAudioAndDecoderErrorsOnly() {
        assertTrue(AudioTrackSafety.isAudioOrDecoderErrorCode(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED))
        assertTrue(AudioTrackSafety.isAudioOrDecoderErrorCode(PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED))
        assertTrue(AudioTrackSafety.isAudioOrDecoderErrorCode(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        assertTrue(AudioTrackSafety.isAudioOrDecoderErrorCode(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED))
        assertFalse(AudioTrackSafety.isAudioOrDecoderErrorCode(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertFalse(AudioTrackSafety.isAudioOrDecoderErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
    }

    @Test
    fun shouldRecoverFromAudioTrackSwitch_recoversOnAudioErrorOrRecentSwitch() {
        // Explicit audio/decoder error after switching to TrueHD -> always recover
        assertTrue(
            AudioTrackSafety.shouldRecoverFromAudioTrackSwitch(
                errorCode = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                hasActiveAudioSwitch = true,
                elapsedSinceSwitchMs = 25_000L
            )
        )

        // Generic renderer error within recovery window right after switching -> recover
        assertTrue(
            AudioTrackSafety.shouldRecoverFromAudioTrackSwitch(
                errorCode = PlaybackException.ERROR_CODE_UNSPECIFIED,
                hasActiveAudioSwitch = true,
                elapsedSinceSwitchMs = 1_500L
            )
        )

        // Unrelated network error long after switch -> do NOT falsely treat as audio switch error
        assertFalse(
            AudioTrackSafety.shouldRecoverFromAudioTrackSwitch(
                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                hasActiveAudioSwitch = true,
                elapsedSinceSwitchMs = 30_000L
            )
        )

        // No active audio switch -> do not recover via switch snapshot
        assertFalse(
            AudioTrackSafety.shouldRecoverFromAudioTrackSwitch(
                errorCode = PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                hasActiveAudioSwitch = false,
                elapsedSinceSwitchMs = 500L
            )
        )
    }
}
