package com.example

import com.example.data.model.PlaybackRequest
import com.example.data.model.StremioAddon
import com.example.data.remote.StremioAddonClient
import com.example.data.repository.HouseholdRepository
import com.example.data.repository.LocalHouseholdRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StreamSyncUnitTest {
    @Test
    fun normalizeManifestUrl_handlesStremioAndPlainSchemes() {
        assertEquals(
            "https://v3-cinemeta.strem.io/manifest.json",
            StremioAddonClient.normalizeManifestUrl("stremio://v3-cinemeta.strem.io/manifest.json")
        )
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            StremioAddonClient.normalizeManifestUrl("torrentio.strem.fun")
        )
        assertEquals(
            "http://192.168.1.50:7000/manifest.json",
            StremioAddonClient.normalizeManifestUrl("http://192.168.1.50:7000/")
        )
    }

    @Test
    fun sanitizeDocId_producesRulesSafeIdentifiers() {
        val sanitized = HouseholdRepository.sanitizeDocId("tt1234567:1:2")
        assertTrue(sanitized.matches(Regex("^[a-zA-Z0-9_\\-]+$")))
        assertEquals("tt1234567_1_2", sanitized)
    }

    @Test
    fun sha256Hex_hashesPinsConsistently() {
        val h1 = HouseholdRepository.sha256Hex("1234")
        val h2 = HouseholdRepository.sha256Hex("1234")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
    }

    @Test
    fun addonVisibility_scopesCorrectlyPerProfile() {
        val globalAddon = StremioAddon(id = "a1", enabled = true, assignedProfileIds = emptyList())
        assertTrue(globalAddon.isVisibleForProfile("prof_mike"))
        assertTrue(globalAddon.isVisibleForProfile("prof_sarah"))

        val scopedAddon = StremioAddon(id = "a2", enabled = true, assignedProfileIds = listOf("prof_mike"))
        assertTrue(scopedAddon.isVisibleForProfile("prof_mike"))
        assertFalse(scopedAddon.isVisibleForProfile("prof_sarah"))
    }

    @Test
    fun localHouseholdRepository_persistsProfilesAddonsHistoryAndIptvAcrossInstances() = runTest {
        val tempFile = File.createTempFile("streamsync_local_test", ".json")
        try {
            val repo1 = LocalHouseholdRepository(tempFile)
            repo1.ensureHouseholdInitialized("local_device", "Local Household", "").getOrThrow()

            val seededAddons = repo1.observeAddons("local_device").first()
            assertEquals(2, seededAddons.size)
            assertTrue(seededAddons.any { it.name == "Cinemeta" && it.enabled })
            assertTrue(seededAddons.any { it.isBuiltInBlackoutOriginals && it.enabled })

            val profId = repo1.saveProfile(
                userId = "local_device",
                existingProfileId = null,
                name = "Mike",
                avatarColorHex = "#38BDF8",
                avatarIcon = "movie",
                rawPin = "1234",
                clearPin = false,
                existingPinHash = "",
                kidsMode = false
            ).getOrThrow()

            repo1.upsertWatchHistory(
                userId = "local_device",
                profileId = profId,
                request = PlaybackRequest(
                    mediaId = "tt0133093",
                    mediaType = "movie",
                    title = "The Matrix",
                    streamUrl = "https://example.com/stream.mp4"
                ),
                positionMs = 120_000L,
                durationMs = 300_000L
            ).getOrThrow()

            repo1.saveIptvSource(
                userId = "local_device",
                existingId = null,
                name = "Living Room IPTV",
                sourceType = "m3u",
                serverUrl = "",
                username = "",
                password = "",
                m3uUrl = "https://example.com/playlist.m3u8",
                epgUrl = ""
            ).getOrThrow()

            repo1.saveIptvSource(
                userId = "local_device",
                existingId = null,
                name = "Web Player",
                sourceType = "web",
                serverUrl = "portal.example.com/#/login",
                username = "",
                password = "",
                m3uUrl = "",
                epgUrl = ""
            ).getOrThrow()

            // Re-open from disk to verify persistence
            val repo2 = LocalHouseholdRepository(tempFile)
            val profiles = repo2.observeProfiles("local_device").first()
            assertEquals(1, profiles.size)
            assertEquals("Mike", profiles.first().name)
            assertTrue(profiles.first().hasPin)

            val history = repo2.observeWatchHistory("local_device", profId).first()
            assertEquals(1, history.size)
            assertEquals("The Matrix", history.first().title)

            val sources = repo2.observeIptvSources("local_device").first()
            assertEquals(2, sources.size)
            val webSource = sources.first { it.isWebPortal }
            assertEquals("Web Player", webSource.name)
            assertEquals("https://portal.example.com/#/login", webSource.serverUrl)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun webPortalUrlValidator_normalizesAndBlocksUnsafeSchemes() {
        val normalized = com.example.data.remote.WebPortalUrlValidator
            .normalizeAndValidate("portal.example.com/#/login")
            .getOrThrow()
        assertEquals("https://portal.example.com/#/login", normalized)

        val hostPort = com.example.data.remote.WebPortalUrlValidator
            .normalizeAndValidate("portal.example.com:8080/tv")
            .getOrThrow()
        assertEquals("https://portal.example.com:8080/tv", hostPort)

        assertTrue(com.example.data.remote.WebPortalUrlValidator.normalizeAndValidate("javascript:alert(1)").isFailure)
        assertTrue(com.example.data.remote.WebPortalUrlValidator.normalizeAndValidate("file:///etc/hosts").isFailure)
        assertTrue(com.example.data.remote.WebPortalUrlValidator.normalizeAndValidate("data:text/html,hi").isFailure)
        assertTrue(com.example.data.remote.WebPortalUrlValidator.normalizeAndValidate("content://provider/data").isFailure)
        assertFalse(com.example.data.remote.WebPortalUrlValidator.isSafeWebNavigationUrl("javascript:void(0)"))
        assertTrue(com.example.data.remote.WebPortalUrlValidator.isSafeWebNavigationUrl("https://portal.example.com/#/home"))
    }

    @Test
    fun episodeTracker_findsNextEpisodeAcrossSeasonsAndIgnoresUnaired() {
        val nowMs = com.example.data.remote.EpisodeTracker.parseReleaseEpochMs("2026-05-15T00:00:00.000Z")!!
        val episodes = listOf(
            com.example.data.model.StremioVideoEpisode(id = "tt1:1:1", title = "Pilot", season = 1, episode = 1, released = "2025-01-10T00:00:00.000Z"),
            com.example.data.model.StremioVideoEpisode(id = "tt1:1:2", title = "Finale", season = 1, episode = 2, released = "2025-01-17T00:00:00.000Z"),
            com.example.data.model.StremioVideoEpisode(id = "tt1:2:1", title = "Season 2 Premiere", season = 2, episode = 1, released = "2026-05-10T00:00:00.000Z"),
            com.example.data.model.StremioVideoEpisode(id = "tt1:2:2", title = "Future Episode", season = 2, episode = 2, released = "2026-06-01T00:00:00.000Z")
        )

        val acrossSeason = com.example.data.remote.EpisodeTracker.findNextEpisode(
            videos = episodes,
            currentEpisodeId = "tt1:1:2",
            currentSeason = 1,
            currentEpisode = 2,
            nowEpochMs = nowMs
        )
        assertEquals("tt1:2:1", acrossSeason?.id)

        // Caught up on latest aired episode -> unaired future episode should not be returned
        val caughtUp = com.example.data.remote.EpisodeTracker.findNextEpisode(
            videos = episodes,
            currentEpisodeId = "tt1:2:1",
            currentSeason = 2,
            currentEpisode = 1,
            nowEpochMs = nowMs
        )
        assertEquals(null, caughtUp)
    }

    @Test
    fun episodeTracker_alertsWhenNewEpisodeDropsForFinishedShow() {
        val nowMs = com.example.data.remote.EpisodeTracker.parseReleaseEpochMs("2026-05-15T00:00:00.000Z")!!
        val meta = com.example.data.model.StremioMetaDetail(
            id = "tt1",
            type = "series",
            name = "Dark Matter",
            videos = listOf(
                com.example.data.model.StremioVideoEpisode(id = "tt1:1:8", title = "Ep 8", season = 1, episode = 8, released = "2026-05-01T00:00:00.000Z"),
                com.example.data.model.StremioVideoEpisode(id = "tt1:1:9", title = "Ep 9", season = 1, episode = 9, released = "2026-05-14T00:00:00.000Z")
            )
        )
        val finishedHistory = com.example.data.model.WatchHistoryEntry(
            id = "tt1",
            mediaId = "tt1",
            mediaType = "series",
            title = "Dark Matter",
            episodeId = "tt1:1:8",
            seasonNumber = 1,
            episodeNumber = 8,
            positionMs = 2_800_000L,
            durationMs = 3_000_000L
        )
        val alert = com.example.data.remote.EpisodeTracker.detectNewEpisodeForHistory(finishedHistory, meta, nowMs)
        assertEquals("tt1:1:9", alert?.nextEpisode?.id)
        assertEquals(1, alert?.newEpisodeCount)
    }

    @Test
    fun watchedStatus_tracksCompletedMoviesAndEpisodesAcrossSeasons() = runTest {
        val tempFile = File.createTempFile("streamsync_watched_test", ".json")
        try {
            val repo = LocalHouseholdRepository(tempFile)
            val profId = repo.saveProfile(
                userId = "local_device",
                existingProfileId = null,
                name = "Viewer",
                avatarColorHex = "#10B981",
                avatarIcon = "movie",
                rawPin = "",
                clearPin = false,
                existingPinHash = "",
                kidsMode = false
            ).getOrThrow()

            // Watch episode 1 to 90% -> auto-marked watched
            repo.upsertWatchHistory(
                userId = "local_device",
                profileId = profId,
                request = PlaybackRequest(
                    mediaId = "tt0903747",
                    mediaType = "series",
                    title = "Breaking Bad",
                    subtitle = "Pilot",
                    streamUrl = "https://example.com/s1e1.mp4",
                    episodeId = "tt0903747:1:1",
                    seasonNumber = 1,
                    episodeNumber = 1
                ),
                positionMs = 2_700_000L,
                durationMs = 3_000_000L
            ).getOrThrow()

            // Start episode 2 at 10% -> ep 1 stays watched, ep 2 not yet watched
            repo.upsertWatchHistory(
                userId = "local_device",
                profileId = profId,
                request = PlaybackRequest(
                    mediaId = "tt0903747",
                    mediaType = "series",
                    title = "Breaking Bad",
                    subtitle = "Cat's in the Bag...",
                    streamUrl = "https://example.com/s1e2.mp4",
                    episodeId = "tt0903747:1:2",
                    seasonNumber = 1,
                    episodeNumber = 2
                ),
                positionMs = 300_000L,
                durationMs = 3_000_000L
            ).getOrThrow()

            val seriesHistory = repo.observeWatchHistory("local_device", profId).first().first()
            assertTrue(seriesHistory.isEpisodeWatched("tt0903747:1:1"))
            assertFalse(seriesHistory.isEpisodeWatched("tt0903747:1:2"))

            // Manually mark episode 2 watched, then unmark episode 1
            repo.toggleWatchedStatus(
                userId = "local_device",
                profileId = profId,
                mediaId = "tt0903747",
                mediaType = "series",
                title = "Breaking Bad",
                posterUrl = "",
                backdropUrl = "",
                episodeId = "tt0903747:1:2",
                episodeTitle = "Cat's in the Bag...",
                seasonNumber = 1,
                episodeNumber = 2,
                markAsWatched = true
            ).getOrThrow()
            repo.toggleWatchedStatus(
                userId = "local_device",
                profileId = profId,
                mediaId = "tt0903747",
                mediaType = "series",
                title = "Breaking Bad",
                posterUrl = "",
                backdropUrl = "",
                episodeId = "tt0903747:1:1",
                episodeTitle = "Pilot",
                seasonNumber = 1,
                episodeNumber = 1,
                markAsWatched = false
            ).getOrThrow()

            val updatedSeries = repo.observeWatchHistory("local_device", profId).first().first()
            assertFalse(updatedSeries.isEpisodeWatched("tt0903747:1:1"))
            assertTrue(updatedSeries.isEpisodeWatched("tt0903747:1:2"))

            // Manually mark a movie watched and then unmark it
            repo.toggleWatchedStatus(
                userId = "local_device",
                profileId = profId,
                mediaId = "tt0133093",
                mediaType = "movie",
                title = "The Matrix",
                posterUrl = "",
                backdropUrl = "",
                episodeId = "",
                episodeTitle = "",
                seasonNumber = 0,
                episodeNumber = 0,
                markAsWatched = true
            ).getOrThrow()
            val movieWatched = repo.observeWatchHistory("local_device", profId).first()
                .first { it.mediaId == "tt0133093" }
            assertTrue(movieWatched.isMovieWatched)

            repo.toggleWatchedStatus(
                userId = "local_device",
                profileId = profId,
                mediaId = "tt0133093",
                mediaType = "movie",
                title = "The Matrix",
                posterUrl = "",
                backdropUrl = "",
                episodeId = "",
                episodeTitle = "",
                seasonNumber = 0,
                episodeNumber = 0,
                markAsWatched = false
            ).getOrThrow()
            val movieUnwatched = repo.observeWatchHistory("local_device", profId).first()
                .first { it.mediaId == "tt0133093" }
            assertFalse(movieUnwatched.isMovieWatched)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun kidsContentFilter_allowsFamilyTitlesAndBlocksMatureOrAdultAnimation() {
        val filter = com.example.data.remote.KidsContentFilter

        // Kid-friendly movies & shows pass
        val toyStory = com.example.data.model.StremioMetaPreview(
            id = "tt0114709",
            type = "movie",
            name = "Toy Story",
            genres = listOf("Animation", "Adventure", "Comedy", "Family")
        )
        val insideOut = com.example.data.model.StremioMetaPreview(
            id = "tt2096673",
            type = "movie",
            name = "Inside Out",
            genres = listOf("Animation", "Adventure", "Comedy", "Drama", "Family")
        )
        val zootopia = com.example.data.model.StremioMetaPreview(
            id = "tt2948356",
            type = "movie",
            name = "Zootopia",
            genres = listOf("Animation", "Adventure", "Comedy", "Crime", "Family")
        )
        val bluey = com.example.data.model.StremioMetaPreview(
            id = "tt7678620",
            type = "series",
            name = "Bluey",
            genres = listOf("Animation", "Family")
        )
        assertTrue(filter.isKidFriendlyMedia(toyStory))
        assertTrue(filter.isKidFriendlyMedia(insideOut))
        assertTrue(filter.isKidFriendlyMedia(zootopia))
        assertTrue(filter.isKidFriendlyMedia(bluey))

        // Mature movies, horror, R-rated, and adult animation are blocked
        val rickAndMorty = com.example.data.model.StremioMetaPreview(
            id = "tt2861424",
            type = "series",
            name = "Rick and Morty",
            genres = listOf("Animation", "Adventure", "Comedy", "Sci-Fi")
        )
        val attackOnTitan = com.example.data.model.StremioMetaPreview(
            id = "tt2560140",
            type = "series",
            name = "Attack on Titan",
            genres = listOf("Animation", "Action", "Adventure", "Drama")
        )
        val horrorMovie = com.example.data.model.StremioMetaPreview(
            id = "tt0000001",
            type = "movie",
            name = "Haunted House",
            genres = listOf("Horror", "Thriller", "Family")
        )
        val rRatedComedy = com.example.data.model.StremioMetaPreview(
            id = "tt0000002",
            type = "movie",
            name = "Wild Night Out",
            genres = listOf("Comedy", "Family"),
            certification = "R"
        )
        val uncategorizedAdult = com.example.data.model.StremioMetaPreview(
            id = "tt0000003",
            type = "movie",
            name = "Generic Drama",
            genres = listOf("Drama")
        )
        assertFalse(filter.isKidFriendlyMedia(rickAndMorty))
        assertFalse(filter.isKidFriendlyMedia(attackOnTitan))
        assertFalse(filter.isKidFriendlyMedia(horrorMovie))
        assertFalse(filter.isKidFriendlyMedia(rRatedComedy))
        assertFalse(filter.isKidFriendlyMedia(uncategorizedAdult))

        // Preferred genre selection from Cinemeta-like options
        val pickedGenres = filter.preferredKidsGenres(
            listOf("Action", "Animation", "Crime", "Drama", "Family", "Horror")
        )
        assertEquals(listOf("Family", "Animation"), pickedGenres)
    }

    @Test
    fun kidsContentFilter_filtersLiveTvChannelsToKidFriendlyOnly() {
        val filter = com.example.data.remote.KidsContentFilter
        val channels = listOf(
            com.example.data.model.IptvChannel(
                channelKey = "c1", sourceId = "s1", sourceName = "IPTV",
                name = "Disney Junior HD", streamUrl = "http://x/1", logoUrl = "", groupTitle = "US | Kids"
            ),
            com.example.data.model.IptvChannel(
                channelKey = "c2", sourceId = "s1", sourceName = "IPTV",
                name = "Cartoon Network", streamUrl = "http://x/2", logoUrl = "", groupTitle = "Entertainment"
            ),
            com.example.data.model.IptvChannel(
                channelKey = "c3", sourceId = "s1", sourceName = "IPTV",
                name = "UFC Fight Pass", streamUrl = "http://x/3", logoUrl = "", groupTitle = "Sports"
            ),
            com.example.data.model.IptvChannel(
                channelKey = "c4", sourceId = "s1", sourceName = "IPTV",
                name = "Adult 18+ Channel", streamUrl = "http://x/4", logoUrl = "", groupTitle = "Kids & Adult"
            )
        )
        val catalog = com.example.ui.viewmodel.IptvCatalogData(
            categories = listOf(
                com.example.data.model.IptvCategory("1", "US | Kids"),
                com.example.data.model.IptvCategory("2", "Entertainment"),
                com.example.data.model.IptvCategory("3", "Sports"),
                com.example.data.model.IptvCategory("4", "Kids & Adult")
            ),
            channels = channels
        )

        val filtered = filter.filterIptvCatalog(catalog)
        assertEquals(listOf("c1", "c2"), filtered.channels.map { it.channelKey })
        assertEquals(listOf("US | Kids", "Entertainment"), filtered.categories.map { it.name })
    }

    @Test
    fun kidsContentFilter_searchEnrichesGenrelessMoviesAndSeriesAndBlocksMature() = runTest {
        val filter = com.example.data.remote.KidsContentFilter
        // Simulates Cinemeta search response where previews have empty genres
        val rawSearchResults = listOf(
            com.example.data.model.StremioMetaPreview(id = "tt2294629", type = "movie", name = "Frozen", genres = emptyList()),
            com.example.data.model.StremioMetaPreview(id = "tt1323045", type = "movie", name = "Frozen", genres = emptyList()),
            com.example.data.model.StremioMetaPreview(id = "tt1431045", type = "movie", name = "Deadpool", genres = emptyList()),
            com.example.data.model.StremioMetaPreview(id = "tt0241527", type = "movie", name = "Harry Potter", genres = emptyList()),
            com.example.data.model.StremioMetaPreview(id = "tt7678620", type = "series", name = "Bluey", genres = emptyList()),
            com.example.data.model.StremioMetaPreview(id = "tt3121722", type = "series", name = "PAW Patrol", genres = emptyList()),
            com.example.data.model.StremioMetaPreview(id = "tt0903747", type = "series", name = "Breaking Bad", genres = emptyList())
        )

        val fetchedIds = mutableListOf<String>()
        val metaMap = mapOf(
            "tt2294629" to com.example.data.model.StremioMetaDetail(
                id = "tt2294629",
                type = "movie",
                name = "Frozen",
                genres = listOf("Animation", "Adventure", "Comedy", "Family", "Fantasy")
            ),
            "tt1323045" to com.example.data.model.StremioMetaDetail(
                id = "tt1323045",
                type = "movie",
                name = "Frozen",
                genres = listOf("Drama", "Thriller")
            ),
            "tt0241527" to com.example.data.model.StremioMetaDetail(
                id = "tt0241527",
                type = "movie",
                name = "Harry Potter",
                description = "An orphaned boy learns his parents were murdered by a dark wizard.",
                genres = listOf("Adventure", "Family", "Fantasy")
            ),
            "tt7678620" to com.example.data.model.StremioMetaDetail(
                id = "tt7678620",
                type = "series",
                name = "Bluey",
                genres = listOf("Animation", "Family"),
                certification = "TV-Y"
            ),
            "tt3121722" to com.example.data.model.StremioMetaDetail(
                id = "tt3121722",
                type = "series",
                name = "PAW Patrol",
                genres = listOf("Animation", "Action", "Adventure"),
                certification = "TV-Y"
            )
        )

        val results = filter.filterKidsSearchResults(rawSearchResults) { _, id ->
            fetchedIds.add(id)
            metaMap[id]
        }

        val returnedIds = results.map { it.id }.toSet()
        assertTrue("Kid-friendly movie Frozen should appear", returnedIds.contains("tt2294629"))
        assertTrue("Family movie Harry Potter should appear", returnedIds.contains("tt0241527"))
        assertTrue("Kid-friendly TV show Bluey should appear", returnedIds.contains("tt7678620"))
        assertTrue("TV-Y rated PAW Patrol should appear", returnedIds.contains("tt3121722"))
        assertFalse("Thriller Frozen (2010) must be blocked", returnedIds.contains("tt1323045"))
        assertFalse("Deadpool must be blocked", returnedIds.contains("tt1431045"))
        assertFalse("Breaking Bad must be blocked", returnedIds.contains("tt0903747"))
        assertFalse("Blocked title Deadpool should skip meta fetch", fetchedIds.contains("tt1431045"))
        assertFalse("Blocked title Breaking Bad should skip meta fetch", fetchedIds.contains("tt0903747"))
    }

    @Test
    fun planHomeCatalogs_includesAllStreamingServicesBeyondThreeAndEnforcesBounds() {
        val streamingAddon = com.example.data.model.StremioAddon(
            id = "streaming_catalogs",
            name = "Streaming Catalogs",
            manifestUrl = "https://catalogs.example/manifest.json"
        )
        val serviceNames = listOf("Netflix", "Hulu", "Paramount+", "Disney+", "Max", "Apple TV+")
        val defs = buildList {
            serviceNames.forEach { svc ->
                val slug = svc.lowercase().replace("+", "plus").replace(" ", "")
                add(com.example.data.model.StremioCatalogDef(type = "movie", id = "${slug}_movies", name = svc))
                add(com.example.data.model.StremioCatalogDef(type = "series", id = "${slug}_series", name = svc))
            }
            // Search-only catalog with isRequired = true must be skipped
            add(
                com.example.data.model.StremioCatalogDef(
                    type = "movie",
                    id = "search_only",
                    name = "Search Only",
                    extra = listOf(com.example.data.model.StremioExtraDef(name = "search", isRequired = true))
                )
            )
        }

        val planned = com.example.ui.viewmodel.planHomeCatalogs(listOf(streamingAddon to defs))
        assertEquals(12, planned.size)
        assertTrue(planned.any { it.def.id == "paramountplus_movies" })
        assertTrue(planned.any { it.def.id == "appletvplus_series" })
        assertFalse(planned.any { it.def.id == "search_only" })

        // Verify total safety bound is enforced even with many catalogs
        val hugeDefs = (1..50).map { idx ->
            com.example.data.model.StremioCatalogDef(type = "movie", id = "cat_$idx", name = "Catalog $idx")
        }
        val capped = com.example.ui.viewmodel.planHomeCatalogs(listOf(streamingAddon to hugeDefs))
        assertEquals(com.example.ui.viewmodel.MAX_CATALOGS_PER_ADDON, capped.size)
    }
}
