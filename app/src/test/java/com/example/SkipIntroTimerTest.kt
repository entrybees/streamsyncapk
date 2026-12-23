package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.example.data.settings.KaiSettingsStore
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFilterChip
import com.example.ui.theme.StreamSyncTheme
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkipIntroTimerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("streamsync_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `KaiSettingsStore defaults persists clamps and resets skipIntroDisplaySeconds`() {
        val store = KaiSettingsStore(context)
        assertEquals(15, store.settings.value.skipIntroDisplaySeconds)

        // Persist 10s
        store.update { it.copy(skipIntroDisplaySeconds = 10) }
        assertEquals(10, KaiSettingsStore(context).settings.value.skipIntroDisplaySeconds)

        // Persist Full (0)
        store.update { it.copy(skipIntroDisplaySeconds = 0) }
        assertEquals(0, KaiSettingsStore(context).settings.value.skipIntroDisplaySeconds)

        // Persist 45s
        store.update { it.copy(skipIntroDisplaySeconds = 45) }
        assertEquals(45, KaiSettingsStore(context).settings.value.skipIntroDisplaySeconds)

        // Values between 1 and 9 clamp up to minimum 10s
        context.getSharedPreferences("streamsync_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("kai_skip_intro_display_sec", 4)
            .commit()
        assertEquals(10, KaiSettingsStore(context).settings.value.skipIntroDisplaySeconds)

        // Values above 120 clamp down to 120s
        context.getSharedPreferences("streamsync_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("kai_skip_intro_display_sec", 999)
            .commit()
        assertEquals(120, KaiSettingsStore(context).settings.value.skipIntroDisplaySeconds)

        // Reset defaults restores 15s
        store.resetDefaults()
        assertEquals(15, KaiSettingsStore(context).settings.value.skipIntroDisplaySeconds)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `TvFilterChip selects Skip Intro timer via TV remote OK button`() {
        val chipFocusRequester = FocusRequester()
        var selectedTimer by mutableIntStateOf(15)

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    TvFilterChip(
                        label = "10s",
                        selected = selectedTimer == 10,
                        onClick = { selectedTimer = 10 },
                        modifier = Modifier
                            .focusRequester(chipFocusRequester)
                            .testTag("skip_intro_timer_10")
                    )
                }
            }
        }

        composeRule.runOnIdle { chipFocusRequester.requestFocus() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("skip_intro_timer_10")
            .assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.waitForIdle()

        assertEquals("Pressing OK on TvFilterChip should update timer to 10s", 10, selectedTimer)
    }

    @Test
    fun `Skip Intro pill auto-hides after configured timer while playing`() {
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            StreamSyncTheme {
                var skipIntroTimedOut by remember { mutableStateOf(false) }
                val inSkipIntroWindow = true
                val isPlaying = true
                val displaySec = 10

                LaunchedEffect(inSkipIntroWindow, skipIntroTimedOut, isPlaying, displaySec) {
                    if (inSkipIntroWindow && !skipIntroTimedOut && isPlaying && displaySec > 0) {
                        delay(displaySec * 1_000L)
                        skipIntroTimedOut = true
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (inSkipIntroWindow && !skipIntroTimedOut) {
                        TvActionPill(
                            text = "Skip Intro (+85s)",
                            icon = Icons.Default.FastForward,
                            primary = true,
                            onClick = {},
                            modifier = Modifier.testTag("player_skip_intro_button")
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(9_000L)
        composeRule.waitForIdle()
        assertEquals(
            "Skip Intro pill should still be visible at 9s of a 10s timer",
            1,
            composeRule.onAllNodes(hasTestTag("player_skip_intro_button")).fetchSemanticsNodes().size
        )

        composeRule.mainClock.advanceTimeBy(1_500L)
        composeRule.waitForIdle()
        assertTrue(
            "Skip Intro pill should auto-hide after 10s timer elapses",
            composeRule.onAllNodes(hasTestTag("player_skip_intro_button")).fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `Skip Intro pill stays visible when timer is set to Full (0)`() {
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            StreamSyncTheme {
                var skipIntroTimedOut by remember { mutableStateOf(false) }
                val inSkipIntroWindow = true
                val isPlaying = true
                val displaySec = 0

                LaunchedEffect(inSkipIntroWindow, skipIntroTimedOut, isPlaying, displaySec) {
                    if (inSkipIntroWindow && !skipIntroTimedOut && isPlaying && displaySec > 0) {
                        delay(displaySec * 1_000L)
                        skipIntroTimedOut = true
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (inSkipIntroWindow && !skipIntroTimedOut) {
                        TvActionPill(
                            text = "Skip Intro (+85s)",
                            icon = Icons.Default.FastForward,
                            primary = true,
                            onClick = {},
                            modifier = Modifier.testTag("player_skip_intro_button")
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(60_000L)
        composeRule.waitForIdle()
        assertEquals(
            "Skip Intro pill should remain visible when timer is Full (0)",
            1,
            composeRule.onAllNodes(hasTestTag("player_skip_intro_button")).fetchSemanticsNodes().size
        )
    }
}
