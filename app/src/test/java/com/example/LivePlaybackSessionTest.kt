package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.playback.LivePlaybackSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LivePlaybackSessionTest {

    @Test
    fun `deactivating session on Back releases player and blocks trailing preview restarts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val session = LivePlaybackSession(context)

        try {
            // 1. Pinned live channel launches with session active
            session.setSessionActive(true)
            val player = session.ensurePlaying(
                channelKey = "pinned_espn",
                streamUrl = "https://example.com/live/espn.m3u8",
                title = "ESPN"
            )
            assertNotNull("Expected ExoPlayer to be created while session is active", player)
            assertTrue("Expected session to own an active player", session.hasActivePlayer)
            assertEquals("pinned_espn", session.activeChannelKey.value)

            // 2. User presses Back to return to Home -> session deactivated synchronously
            session.setSessionActive(false)
            assertFalse("Session should be inactive after exiting to Home", session.isSessionActive)
            assertFalse("ExoPlayer must be released immediately on Back", session.hasActivePlayer)
            assertNull("Active channel key should be cleared on Back", session.activeChannelKey.value)
            assertFalse("Playing state should be false on Back", session.isPlaying.value)

            // 3. Trailing guide preview ensurePlaying() during exit transition must be ignored
            val zombiePlayer = session.ensurePlaying(
                channelKey = "pinned_espn",
                streamUrl = "https://example.com/live/espn.m3u8",
                title = "ESPN"
            )
            assertNull("Inactive session must never resurrect a background ExoPlayer", zombiePlayer)
            assertFalse("Player must remain released after ignored trailing call", session.hasActivePlayer)

            // 4. Re-entering Live TV reactivates playback cleanly
            session.setSessionActive(true)
            val reopenedPlayer = session.ensurePlaying(
                channelKey = "pinned_cnn",
                streamUrl = "https://example.com/live/cnn.m3u8",
                title = "CNN"
            )
            assertNotNull("Expected playback to work again once session is reactivated", reopenedPlayer)
            assertTrue(session.hasActivePlayer)
            assertEquals("pinned_cnn", session.activeChannelKey.value)
        } finally {
            session.stopAndRelease()
        }
    }
}
