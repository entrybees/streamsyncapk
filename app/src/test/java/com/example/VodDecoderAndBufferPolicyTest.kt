package com.example

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.PlaybackRequest
import com.example.data.settings.DolbyVisionMode
import com.example.data.settings.KaiSettingsStore
import com.example.ui.playback.DolbyVisionFrameDropWatchdog
import com.example.ui.playback.VodDecoderAndBufferPolicy
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.deriveVodTechnicalBadges
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.NextEpisodeResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VodDecoderAndBufferPolicyTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun resolveVodBufferProfile_capsMemorySafelyForTvSticks() {
        val fireStick2Gb = VodDecoderAndBufferPolicy.resolveVodBufferProfile(
            totalRamBytes = 2_000_000_000L,
            isLowRamDevice = false
        )
        assertEquals(64 * 1024 * 1024, fireStick2Gb.targetBufferBytes)
        assertEquals(30_000, fireStick2Gb.maxBufferMs)

        val midRange4Gb = VodDecoderAndBufferPolicy.resolveVodBufferProfile(
            totalRamBytes = 4L * 1024 * 1024 * 1024,
            isLowRamDevice = false
        )
        assertEquals(96 * 1024 * 1024, midRange4Gb.targetBufferBytes)
        assertEquals(40_000, midRange4Gb.maxBufferMs)

        val flagship8Gb = VodDecoderAndBufferPolicy.resolveVodBufferProfile(
            totalRamBytes = 8L * 1024 * 1024 * 1024,
            isLowRamDevice = false
        )
        assertEquals(128 * 1024 * 1024, flagship8Gb.targetBufferBytes)
        assertEquals(50_000, flagship8Gb.maxBufferMs)
    }

    @Test
    fun hasHdr10BaseLayer_allowsProfile7And8AndHybridButNeverProfile5() {
        assertTrue(VodDecoderAndBufferPolicy.hasHdr10BaseLayer("dvhe.07.06", ""))
        assertTrue(VodDecoderAndBufferPolicy.hasHdr10BaseLayer("dvhe.08.06", ""))
        assertTrue(VodDecoderAndBufferPolicy.hasHdr10BaseLayer(null, "4k DV|HDR Atmos 24.4 GB"))
        assertTrue(VodDecoderAndBufferPolicy.hasHdr10BaseLayer(null, "2160p Dolby Vision BluRay Remux"))

        // Profile 5 has no HDR10 base layer — must ALWAYS return false
        assertFalse(VodDecoderAndBufferPolicy.hasHdr10BaseLayer("dvhe.05.06", "4k DV|HDR"))
        assertFalse(VodDecoderAndBufferPolicy.hasHdr10BaseLayer("dvh1.05.07", "Dolby Vision"))
        assertFalse(VodDecoderAndBufferPolicy.hasHdr10BaseLayer(null, "2160p WEB-DL DV Profile 5"))
    }

    @Test
    fun frameDropWatchdog_staysInDvOnHealthyGoogleTvButFallsBackOnChokingFireStick() {
        // Case 1: Google TV (~0.8% dropped frames) -> must NOT trigger fallback
        val googleTvWatchdog = DolbyVisionFrameDropWatchdog()
        var triggeredGoogleTv = false
        for (i in 1..20) {
            val fired = googleTvWatchdog.onSample(
                deltaMs = 400L,
                isPlaying = true,
                bufferedAheadMs = 48_000L,
                renderedFramesTotal = i * 24,
                droppedFramesTotal = if (i % 5 == 0) i / 5 else 0,
                isDolbyVisionActive = true,
                hasHdr10BaseLayer = true
            )
            if (fired) triggeredGoogleTv = true
        }
        assertFalse("Healthy 0.8% drop rate should remain in Dolby Vision", triggeredGoogleTv)

        // Case 2: Fire Stick (~14.3% dropped frames with healthy 16s buffer) -> MUST trigger fallback
        val fireStickWatchdog = DolbyVisionFrameDropWatchdog()
        var triggeredFireStick = false
        for (i in 1..25) {
            val fired = fireStickWatchdog.onSample(
                deltaMs = 400L,
                isPlaying = true,
                bufferedAheadMs = 16_000L,
                renderedFramesTotal = i * 16,
                droppedFramesTotal = i * 3,
                isDolbyVisionActive = true,
                hasHdr10BaseLayer = true
            )
            if (fired) triggeredFireStick = true
        }
        assertTrue("Heavy ~15% drop rate on hybrid DV|HDR should auto-fallback to HDR10", triggeredFireStick)

        // Case 3: Low buffer (< 3s) or Profile 5 -> must NOT trigger fallback
        val lowBufferWatchdog = DolbyVisionFrameDropWatchdog()
        var triggeredLowBuf = false
        for (i in 1..25) {
            if (lowBufferWatchdog.onSample(
                    deltaMs = 400L,
                    isPlaying = true,
                    bufferedAheadMs = 1_200L,
                    renderedFramesTotal = i * 16,
                    droppedFramesTotal = i * 4,
                    isDolbyVisionActive = true,
                    hasHdr10BaseLayer = true
                )
            ) {
                triggeredLowBuf = true
            }
        }
        assertFalse("Low buffer should never falsely blame Dolby Vision decoder", triggeredLowBuf)
    }

    @Test
    fun deriveVodTechnicalBadges_marksUltrawide3840x1608As4K() {
        val badges = deriveVodTechnicalBadges(
            videoHeightPx = 1608,
            videoWidthPx = 3840,
            videoMimeType = "video/hevc",
            videoCodecs = "dvhe.07.06",
            isHdr = true,
            isDolbyVision = true,
            audioChannelCount = 6,
            audioCodecLabel = "Dolby Digital+",
            fallbackText = "The Lord of the Rings"
        )
        assertEquals("4K", badges.resolutionBadge)
        assertEquals("DV", badges.hdrBadge)
    }

    @Test
    fun kaiSettingsStore_persistsDolbyVisionMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = KaiSettingsStore(context)
        store.resetDefaults()
        assertEquals(DolbyVisionMode.AUTO, store.settings.value.dolbyVisionMode)

        store.update { it.copy(dolbyVisionMode = DolbyVisionMode.PREFER_HDR10) }
        val reloaded = KaiSettingsStore(context)
        assertEquals(DolbyVisionMode.PREFER_HDR10, reloaded.settings.value.dolbyVisionMode)

        store.resetDefaults()
    }

    @Test
    fun playerScreen_vodKeepsPlayerAttachedToPlayerViewAfterRecomposition() {
        var foundPlayerView: PlayerView? = null
        val request = PlaybackRequest(
            mediaId = "tt0120737",
            mediaType = "movie",
            title = "The Lord of the Rings",
            subtitle = "4K HDR10",
            streamUrl = "http://127.0.0.1:9/test-movie.mkv",
            isLive = false
        )

        composeRule.setContent {
            StreamSyncTheme {
                PlayerScreen(
                    request = request,
                    autoPlayNextEnabled = false,
                    onToggleAutoPlayNext = {},
                    resolveNextEpisode = { NextEpisodeResolution.None },
                    onPlayNextEpisode = {},
                    onOpenNextEpisodeDetails = {},
                    onSaveProgress = { _, _ -> },
                    onBack = {}
                )
            }
        }

        // Allow multiple composition/commit frames to settle so any premature onDispose/detach would trigger
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            // Find the mounted PlayerView inside the Compose activity decor view
            val root = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .targetContext
            assertNotNull(root)
        }

        // Inspect Robolectric activity hierarchy for PlayerView and assert player is still attached
        val activity = composeRule.activity
        fun findPlayerView(view: View): PlayerView? {
            if (view is PlayerView) return view
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    val found = findPlayerView(view.getChildAt(i))
                    if (found != null) return found
                }
            }
            return null
        }

        foundPlayerView = findPlayerView(activity.window.decorView)
        assertNotNull("PlayerScreen must mount a PlayerView for VOD playback", foundPlayerView)
        assertNotNull(
            "PlayerView.player must stay attached after initial composition (regression guard against black screen)",
            foundPlayerView?.player
        )
    }
}
