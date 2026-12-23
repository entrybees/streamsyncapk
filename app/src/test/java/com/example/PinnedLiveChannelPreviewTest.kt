package com.example

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogRow
import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.model.IptvProgram
import com.example.data.model.StremioMetaPreview
import com.example.data.model.UserProfile
import com.example.data.settings.LiveChannelPreviewStore
import com.example.ui.components.LocalIsTv
import com.example.ui.components.computeTvLiveChannelCardWidthDp
import com.example.ui.components.resolvePinnedLiveSubtitle
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.UiState
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PinnedLiveChannelPreviewTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        LiveChannelPreviewStore.clearForTests()
    }

    @Test
    fun previewStore_rejectsBlackFrameAndPersistsRealFrameAcrossReloads() {
        val tempDir = createTempDirectory("live_preview_test").toFile()
        try {
            val blackBitmap = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply {
                eraseColor(AndroidColor.BLACK)
            }
            assertFalse(
                "Pure black shutter frames must be rejected",
                LiveChannelPreviewStore.saveBitmapSnapshot(
                    dir = tempDir,
                    channelKey = "cnn_hd",
                    streamUrl = "https://example.com/cnn.m3u8",
                    bitmap = blackBitmap
                )
            )
            blackBitmap.recycle()

            val broadcastBitmap = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply {
                eraseColor(AndroidColor.rgb(42, 118, 196))
            }
            val saved = LiveChannelPreviewStore.saveBitmapSnapshot(
                dir = tempDir,
                channelKey = "cnn_hd",
                streamUrl = "https://example.com/cnn.m3u8",
                bitmap = broadcastBitmap,
                capturedAtMs = 1_700_000_000_000L
            )
            broadcastBitmap.recycle()
            assertTrue("Non-black TV frame should save cleanly", saved)

            // Simulate app restart reload from disk
            LiveChannelPreviewStore.clearForTests()
            LiveChannelPreviewStore.loadFromDisk(tempDir)
            val loaded = LiveChannelPreviewStore.snapshots.value

            val byKey = LiveChannelPreviewStore.resolveSnapshot(loaded, "cnn_hd")
            assertNotNull("Reloaded snapshot should resolve by channelKey", byKey)
            assertTrue(File(byKey!!.filePath).exists())

            val byUrl = LiveChannelPreviewStore.resolveSnapshot(
                loaded,
                channelKey = "different_key",
                streamUrl = "https://example.com/cnn.m3u8"
            )
            assertNotNull("Reloaded snapshot should also fall back to matching streamUrl", byUrl)
            assertEquals(1_700_000_000_000L, byUrl!!.capturedAtMs)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pinnedLiveChannelSizingAndSubtitle_matchSleekTvProportionsAndEpg() {
        assertEquals(146f, computeTvLiveChannelCardWidthDp(72.dp).value, 0.5f)
        assertEquals(168.2f, computeTvLiveChannelCardWidthDp(84.1.dp).value, 0.5f)
        assertEquals(184f, computeTvLiveChannelCardWidthDp(99.3.dp).value, 0.5f)

        val fav = IptvFavorite(
            id = "f1",
            channelKey = "nfl_net",
            channelName = "NFL Network",
            groupTitle = "Sports"
        )
        val now = 1_700_000_500_000L
        val liveWithEpg = IptvChannel(
            channelKey = "nfl_net",
            sourceId = "s1",
            sourceName = "IPTV",
            name = "NFL Network",
            streamUrl = "https://example.com/nfl.m3u8",
            logoUrl = "",
            groupTitle = "Sports",
            programs = listOf(
                IptvProgram(
                    title = "Packers vs Lions • Live",
                    startTimeMs = now - 600_000L,
                    endTimeMs = now + 1_200_000L
                )
            )
        )
        assertEquals("Packers vs Lions • Live", resolvePinnedLiveSubtitle(fav, liveWithEpg, now))
        assertEquals("Live • Sports", resolvePinnedLiveSubtitle(fav, null, now))
    }

    @Test
    fun tvHomeScreen_renders16by9PinnedLiveCardAbovePopularMoviesWithoutClipping() {
        val favorite = IptvFavorite(
            id = "fav_cnn",
            channelKey = "cnn_live",
            channelName = "CNN Newsroom",
            groupTitle = "News",
            streamUrl = "https://example.com/cnn.m3u8"
        )
        val catalog = listOf(
            CatalogRow(
                key = "popular",
                title = "Popular Movies",
                mediaType = "movie",
                addonName = "Cinemeta",
                items = listOf(
                    StremioMetaPreview(
                        id = "tt8881",
                        type = "movie",
                        name = "Mad Max: Fury Road",
                        releaseInfo = "2015",
                        imdbRating = "8.1"
                    )
                )
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    Box(modifier = Modifier.size(width = 904.dp, height = 540.dp)) {
                        HomeScreen(
                            activeProfile = UserProfile(id = "p1", name = "Mike"),
                            watchHistoryState = UiState.Success(emptyList()),
                            watchlistState = UiState.Success(emptyList()),
                            iptvFavoritesState = UiState.Success(listOf(favorite)),
                            catalogsState = UiState.Success(catalog),
                            newEpisodeAlerts = emptyList(),
                            onOpenMedia = { _, _, _, _, _ -> },
                            onToggleWatchlist = { _, _, _, _, _, _ -> },
                            onRemoveWatchHistory = {},
                            onPlayLiveChannel = {},
                            onRefreshCatalogs = {},
                            onGoToLiveTv = {}
                        )
                    }
                }
            }
        }

        val liveCardNode = composeRule.onNodeWithTag("pinned_live_card_cnn_live")
        liveCardNode.assertIsDisplayed()
        val liveBounds = liveCardNode.getUnclippedBoundsInRoot()
        val cardWidth = (liveBounds.right - liveBounds.left).value
        val cardHeight = (liveBounds.bottom - liveBounds.top).value
        assertEquals(16f / 9f, cardWidth / cardHeight, 0.08f)

        val movieBounds = composeRule.onNodeWithTag("catalog_card_tt8881").getUnclippedBoundsInRoot()
        assertTrue(
            "Popular Movies row (${movieBounds.bottom}) should fit cleanly beneath Pinned Live Channels in 540dp TV viewport",
            movieBounds.bottom <= 540.dp
        )
    }
}
