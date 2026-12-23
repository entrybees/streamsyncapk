package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioVideoEpisode
import com.example.data.remote.EpisodeTracker
import com.example.ui.components.LocalIsTv
import com.example.ui.screens.MediaDetailScreen
import com.example.ui.theme.StreamSyncTheme
import com.example.ui.viewmodel.MediaDetailUiModel
import com.example.ui.viewmodel.UiState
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
class SeasonFilterTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `filterPlayableEpisodes strips Season 0 specials and sorts regular seasons cleanly`() {
        val raw = listOf(
            StremioVideoEpisode(id = "tt1:0:1", title = "Special Trailer", season = 0, episode = 1),
            StremioVideoEpisode(id = "tt1:0:2", title = "Behind the Scenes", season = 0, episode = 2),
            StremioVideoEpisode(id = "tt1:2:1", title = "Season 2 Premiere", season = 2, episode = 1),
            StremioVideoEpisode(id = "tt1:1:2", title = "Episode Two", season = 1, episode = 2),
            StremioVideoEpisode(id = "tt1:1:1", title = "Pilot", season = 1, episode = 1)
        )

        val filtered = EpisodeTracker.filterPlayableEpisodes(raw)
        assertEquals(listOf("tt1:1:1", "tt1:1:2", "tt1:2:1"), filtered.map { it.id })
        assertFalse(filtered.any { it.season == 0 })
    }

    @Test
    fun `filterPlayableEpisodes excludes Season 0 even when only Season 0 exists`() {
        val specialsOnly = listOf(
            StremioVideoEpisode(id = "tt2:0:1", title = "Unaired Pilot", season = 0, episode = 1),
            StremioVideoEpisode(id = "tt2:0:2", title = "Recap Special", season = 0, episode = 2)
        )

        val filtered = EpisodeTracker.filterPlayableEpisodes(specialsOnly)
        assertTrue("Season 0-only series should not expose unplayable Season 0 entries", filtered.isEmpty())
    }

    @Test
    fun `filterPlayableEpisodes preserves season-less videos when no numbered seasons exist`() {
        val seasonless = listOf(
            StremioVideoEpisode(id = "custom:2", title = "Part 2", season = null, episode = 2),
            StremioVideoEpisode(id = "custom:1", title = "Part 1", season = null, episode = 1)
        )

        val filtered = EpisodeTracker.filterPlayableEpisodes(seasonless)
        assertEquals(listOf("custom:1", "custom:2"), filtered.map { it.id })
    }

    @Test
    fun `MediaDetailScreen hides Season 0 chip and displays Season 1 and Season 2 on TV`() {
        val metaWithSeasonZero = StremioMetaDetail(
            id = "tt0903747",
            type = "series",
            name = "Test Series",
            videos = listOf(
                StremioVideoEpisode(id = "tt0903747:0:1", title = "DVD Extra", season = 0, episode = 1),
                StremioVideoEpisode(id = "tt0903747:1:1", title = "Pilot", season = 1, episode = 1),
                StremioVideoEpisode(id = "tt0903747:1:2", title = "Second Episode", season = 1, episode = 2),
                StremioVideoEpisode(id = "tt0903747:2:1", title = "Season Two Opener", season = 2, episode = 1)
            )
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    MediaDetailScreen(
                        detailState = UiState.Success(
                            MediaDetailUiModel(
                                meta = metaWithSeasonZero,
                                streams = emptyList(),
                                subtitles = emptyList(),
                                isLoadingStreams = false,
                                selectedEpisodeId = "tt0903747:1:1"
                            )
                        ),
                        inWatchlist = false,
                        historyEntry = null,
                        onBack = {},
                        onToggleWatchlist = { _, _, _, _, _ -> },
                        onToggleWatched = { _, _, _, _, _, _, _, _, _, _ -> },
                        onSelectEpisode = {},
                        onPlayStream = {},
                        onGoToAddons = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()

        assertTrue(
            "Season 0 chip must NOT appear in TV MediaDetailScreen",
            composeRule.onAllNodes(hasTestTag("tv_season_chip_0")).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Season 0 label must NOT appear anywhere in MediaDetailScreen",
            composeRule.onAllNodes(hasText("Season 0")).fetchSemanticsNodes().isEmpty()
        )
        assertEquals(
            "Season 1 chip should be rendered",
            1,
            composeRule.onAllNodes(hasTestTag("tv_season_chip_1")).fetchSemanticsNodes().size
        )
        assertEquals(
            "Season 2 chip should be rendered",
            1,
            composeRule.onAllNodes(hasTestTag("tv_season_chip_2")).fetchSemanticsNodes().size
        )
    }

    @Test
    fun `parseMetaResponse handles Cinemeta MobLand null director and episode field aliases without dropping series`() {
        val mobLandJson = """
            {
              "meta": {
                "id": "tt31510819",
                "type": "series",
                "name": "MobLand",
                "poster": "https://images.metahub.space/poster/medium/tt31510819/img",
                "background": "https://images.metahub.space/background/medium/tt31510819/img",
                "releaseInfo": 2025,
                "imdbRating": 8.4,
                "runtime": 50,
                "director": null,
                "cast": ["Tom Hardy", "Pierce Brosnan", "Helen Mirren", null],
                "genre": ["Crime", "Drama"],
                "genres": null,
                "videos": [
                  {
                    "id": "tt31510819:1:1",
                    "name": "Stick or Twist",
                    "season": 1,
                    "number": 1,
                    "firstAired": "2025-03-30T00:00:00.000Z",
                    "description": "Harry Da Souza is called upon to make a problem disappear."
                  },
                  {
                    "id": "tt31510819:1:2",
                    "title": "Jigsaw Puzzle",
                    "season": "1",
                    "episode": "2",
                    "released": "2025-04-06T00:00:00.000Z",
                    "overview": "Harry deals with the fallout."
                  },
                  {
                    "id": "tt31510819:1:3",
                    "name": "Plan B"
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = com.example.data.remote.StremioAddonClient.parseMetaResponse(mobLandJson, requestedType = "series")
        assertTrue("Expected MobLand meta to parse even with director: null and genres: null", parsed != null)
        assertEquals("MobLand", parsed!!.name)
        assertEquals("series", parsed.type)
        assertEquals("2025", parsed.releaseInfo)
        assertEquals("8.4", parsed.imdbRating)
        assertEquals(listOf("Crime", "Drama"), parsed.genres)
        assertEquals(listOf("Tom Hardy", "Pierce Brosnan", "Helen Mirren"), parsed.cast)
        assertTrue(parsed.director.isEmpty())
        assertEquals(3, parsed.videos.size)
        assertEquals("Stick or Twist", parsed.videos[0].title)
        assertEquals(1, parsed.videos[0].season)
        assertEquals(1, parsed.videos[0].episode)
        assertEquals("Jigsaw Puzzle", parsed.videos[1].title)
        assertEquals(1, parsed.videos[1].season)
        assertEquals(2, parsed.videos[1].episode)
        assertEquals("Plan B", parsed.videos[2].title)
        assertEquals(1, parsed.videos[2].season)
        assertEquals(3, parsed.videos[2].episode)
    }

    @Test
    fun `parseCatalogResponse tolerates null genres, numeric year, and omitted type on series catalogs`() {
        val catalogJson = """
            {
              "metas": [
                {
                  "id": "tt31510819",
                  "name": "MobLand",
                  "releaseInfo": 2025,
                  "imdbRating": 8.4,
                  "genres": null
                }
              ]
            }
        """.trimIndent()

        val items = com.example.data.remote.StremioAddonClient.parseCatalogResponse(catalogJson, requestedType = "series")
        assertEquals(1, items.size)
        assertEquals("tt31510819", items[0].id)
        assertEquals("series", items[0].type)
        assertEquals("MobLand", items[0].name)
        assertEquals("2025", items[0].releaseInfo)
        assertEquals("8.4", items[0].imdbRating)
        assertTrue(items[0].genres.isEmpty())
    }
}
