package com.example

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.example.ui.components.LocalIsTv
import com.example.ui.components.TvActionPill
import com.example.ui.theme.StreamSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkipIntroFocusTest {

    @get:Rule
    val composeRule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `pressing OK on focused Skip Intro pill skips forward instead of toggling play pause`() {
        var skippedDeltaMs = 0L
        var playPauseToggled = false
        var playPauseFocusRequested = false
        val skipIntroRequester = FocusRequester()

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    var controlsVisible by remember { mutableStateOf(true) }
                    var hasHudFocus by remember { mutableStateOf(false) }
                    var isSkipIntroFocused by remember { mutableStateOf(false) }
                    var dismissed by remember { mutableStateOf(false) }
                    var posMs by remember { mutableLongStateOf(10_000L) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusable()
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown &&
                                    (keyEvent.key == Key.DirectionCenter || keyEvent.key == Key.Enter)
                                ) {
                                    if (isSkipIntroFocused) {
                                        return@onPreviewKeyEvent false
                                    }
                                    if (!controlsVisible || !hasHudFocus) {
                                        playPauseToggled = true
                                        playPauseFocusRequested = true
                                        return@onPreviewKeyEvent true
                                    }
                                }
                                false
                            }
                    ) {
                        // Simulated HUD box (sibling of Skip Intro pill)
                        Box(
                            modifier = Modifier
                                .onFocusChanged { hasHudFocus = it.hasFocus }
                        )

                        if (!dismissed) {
                            TvActionPill(
                                text = "Skip Intro (+85s)",
                                icon = Icons.Default.FastForward,
                                primary = true,
                                onClick = {
                                    skippedDeltaMs = 85_000L
                                    posMs += 85_000L
                                    dismissed = true
                                    isSkipIntroFocused = false
                                },
                                modifier = Modifier
                                    .focusRequester(skipIntroRequester)
                                    .onFocusChanged { isSkipIntroFocused = it.isFocused || it.hasFocus }
                                    .testTag("player_skip_intro_button")
                            )
                        }
                    }
                }
            }
        }

        composeRule.runOnIdle {
            skipIntroRequester.requestFocus()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("player_skip_intro_button")
            .assertIsFocused()
            .performKeyInput {
                pressKey(Key.DirectionCenter)
            }
        composeRule.waitForIdle()

        assertEquals("Skip Intro should jump forward 85s", 85_000L, skippedDeltaMs)
        assertFalse("Pressing OK on Skip Intro must NOT toggle Play/Pause", playPauseToggled)
        assertFalse("Pressing OK on Skip Intro must NOT move focus to Play/Pause", playPauseFocusRequested)
        assertTrue(
            "Skip Intro pill should dismiss after skipping",
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("player_skip_intro_button"))
                .fetchSemanticsNodes().isEmpty()
        )
    }
}
