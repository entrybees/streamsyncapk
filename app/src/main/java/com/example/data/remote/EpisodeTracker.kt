package com.example.data.remote

import com.example.data.model.NewEpisodeAlert
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioVideoEpisode
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchlistEntry
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin helper for episode ordering, release-date parsing, next-episode resolution,
 * and detecting newly aired episodes for shows a profile watches or saves.
 */
object EpisodeTracker {

    private const val COMPLETION_THRESHOLD = 0.85f
    private const val RECENT_WATCHLIST_WINDOW_MS = 14L * 24L * 60L * 60L * 1000L
    private const val FINALE_KEEP_WINDOW_MS = 30L * 24L * 60L * 60L * 1000L
    private const val ACTIVE_SEASON_MAX_GAP_MS = 60L * 24L * 60L * 60L * 1000L
    private const val SAME_DROP_WINDOW_MS = 24L * 60L * 60L * 1000L

    fun parseReleaseEpochMs(released: String?): Long? {
        val raw = released?.trim().orEmpty()
        if (raw.isEmpty()) return null

        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(raw)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }

        // Fallback: extract leading yyyy-MM-dd prefix if present
        if (raw.length >= 10) {
            val datePrefix = raw.substring(0, 10)
            return runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(datePrefix)?.time
            }.getOrNull()
        }
        return null
    }

    fun isEpisodeReleased(released: String?, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val epoch = parseReleaseEpochMs(released) ?: return true
        return epoch <= nowEpochMs
    }

    /**
     * Filters out Season 0 ("Specials" / bonus metadata entries from Cinemeta/TMDB that rarely
     * have playable stream links) and sorts episodes cleanly by season and episode number.
     * Falls back to season-less (`season == null`) videos only when a title has no numbered seasons.
     */
    fun filterPlayableEpisodes(videos: List<StremioVideoEpisode>): List<StremioVideoEpisode> {
        if (videos.isEmpty()) return emptyList()
        val regularSeasons = videos.filter { (it.season ?: 0) > 0 }
        val pool = regularSeasons.ifEmpty {
            videos.filter { it.season == null }
        }
        return pool
            .sortedWith(compareBy({ it.season ?: 1 }, { it.episode ?: Int.MAX_VALUE }, { it.id }))
            .distinctBy { it.id }
    }

    fun sortAiredEpisodes(
        videos: List<StremioVideoEpisode>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<StremioVideoEpisode> {
        val playable = filterPlayableEpisodes(videos)
        val regulars = playable.filter { (it.season ?: 0) > 0 && (it.episode ?: 0) > 0 }
        val pool = regulars.ifEmpty { playable }
        return pool
            .filter { isEpisodeReleased(it.released, nowEpochMs) }
            .sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }, { it.id }))
    }

    fun findNextEpisode(
        videos: List<StremioVideoEpisode>,
        currentEpisodeId: String,
        currentSeason: Int,
        currentEpisode: Int,
        nowEpochMs: Long = System.currentTimeMillis()
    ): StremioVideoEpisode? {
        val sorted = sortAiredEpisodes(videos, nowEpochMs)
        if (sorted.isEmpty()) return null

        val idxById = if (currentEpisodeId.isNotBlank()) {
            sorted.indexOfFirst { it.id == currentEpisodeId }
        } else {
            -1
        }
        if (idxById >= 0) {
            return sorted.getOrNull(idxById + 1)
        }

        if (currentSeason > 0 && currentEpisode > 0) {
            return sorted.firstOrNull { ep ->
                val s = ep.season ?: 0
                val e = ep.episode ?: 0
                s > currentSeason || (s == currentSeason && e > currentEpisode)
            }
        }
        return null
    }

    /**
     * Resolves the next episode to continue watching for a series in watch history
     * (used by Continue Watching "Up Next" auto-advance, including mid-season binges
     * on older completed seasons).
     */
    fun detectNewEpisodeForHistory(
        history: WatchHistoryEntry,
        meta: StremioMetaDetail,
        nowEpochMs: Long = System.currentTimeMillis()
    ): NewEpisodeAlert? {
        if (history.mediaType != "series") return null
        val sorted = sortAiredEpisodes(meta.videos, nowEpochMs)
        if (sorted.isEmpty()) return null

        val lastSeason = history.seasonNumber.toInt()
        val lastEpisode = history.episodeNumber.toInt()
        if (lastSeason <= 0 || lastEpisode <= 0) return null

        val newerEpisodes = sorted.filter { ep ->
            val s = ep.season ?: 0
            val e = ep.episode ?: 0
            (s > lastSeason || (s == lastSeason && e > lastEpisode)) &&
                !history.isEpisodeWatched(ep.id)
        }
        if (newerEpisodes.isEmpty()) return null

        val nextEp = newerEpisodes.first()
        val lastWatchedMs = history.updatedAt?.toDate()?.time ?: 0L
        val nextReleasedMs = parseReleaseEpochMs(nextEp.released)
        val finishedLastEp = history.durationMs <= 0L ||
            history.progressFraction >= COMPLETION_THRESHOLD ||
            history.isEpisodeWatched(history.episodeId)
        val droppedSinceWatched = nextReleasedMs != null && lastWatchedMs > 0L && nextReleasedMs > lastWatchedMs

        if (!finishedLastEp && !droppedSinceWatched) return null

        return NewEpisodeAlert(
            mediaId = history.mediaId,
            seriesTitle = meta.name.ifBlank { history.title },
            posterUrl = meta.poster?.takeIf { it.isNotBlank() } ?: history.posterUrl,
            backdropUrl = meta.background?.takeIf { it.isNotBlank() } ?: history.backdropUrl,
            nextEpisode = nextEp,
            newEpisodeCount = newerEpisodes.size,
            releasedDateLabel = formatShortDate(nextEp.released)
        )
    }

    /**
     * Strictly detects genuinely new episodes for a series saved in the user's Library:
     * - Only inspects the show's **latest aired season** (never older backlog seasons like S1 E5
     *   when Season 4 is already out).
     * - Clears immediately once the user has watched the latest aired episode.
     * - Keeps the latest episode pinned in "New Episodes Ready" across the entire gap until the
     *   **next** new episode airs (up to 60 days during active season breaks), or for 30 days
     *   after a season finale when no upcoming episode is scheduled yet.
     * - For same-day multi-episode or full-season drops, starts at the first unwatched episode
     *   in that drop with a `(+N)` count so the user doesn't jump straight to the finale.
     */
    fun detectLibraryNewEpisode(
        entry: WatchlistEntry,
        meta: StremioMetaDetail,
        history: WatchHistoryEntry? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): NewEpisodeAlert? {
        if (!entry.mediaType.equals("series", ignoreCase = true)) return null
        val playable = filterPlayableEpisodes(meta.videos)
        val regulars = playable.filter { (it.season ?: 0) > 0 && (it.episode ?: 0) > 0 }
        val pool = regulars.ifEmpty { playable }
        if (pool.isEmpty()) return null

        val aired = pool
            .filter { ep ->
                val epoch = parseReleaseEpochMs(ep.released)
                epoch != null && epoch <= nowEpochMs
            }
            .sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }, { it.id }))
        if (aired.isEmpty()) return null

        val latestSeason = aired.maxOf { it.season ?: 1 }
        val latestSeasonAired = aired.filter { (it.season ?: 1) == latestSeason }
        val latestEp = latestSeasonAired.lastOrNull() ?: return null
        val latestEpNum = latestEp.episode ?: 0
        val latestReleasedMs = parseReleaseEpochMs(latestEp.released) ?: return null
        val ageMs = nowEpochMs - latestReleasedMs
        if (ageMs < 0L) return null

        // If the user already watched the latest aired episode, clear it from New Episodes Ready
        if (isEpisodeAlreadyWatchedByUser(latestEp, latestSeason, latestEpNum, history)) {
            return null
        }

        // Check whether another episode is scheduled to air after this one (active season cadence)
        val hasScheduledNextEpisode = pool.any { ep ->
            val releaseMs = parseReleaseEpochMs(ep.released) ?: return@any false
            if (releaseMs <= nowEpochMs) return@any false
            val s = ep.season ?: 0
            val e = ep.episode ?: 0
            s > latestSeason || (s == latestSeason && e > latestEpNum)
        }

        val maxRetentionMs = if (hasScheduledNextEpisode) {
            ACTIVE_SEASON_MAX_GAP_MS
        } else {
            FINALE_KEEP_WINDOW_MS
        }
        if (ageMs > maxRetentionMs) return null

        // For same-day multi-episode/season drops, surface the earliest unwatched episode in the drop
        val sameDropUnwatched = latestSeasonAired.filter { ep ->
            val epMs = parseReleaseEpochMs(ep.released) ?: return@filter false
            val inSameDrop = kotlin.math.abs(latestReleasedMs - epMs) <= SAME_DROP_WINDOW_MS
            inSameDrop && !isEpisodeAlreadyWatchedByUser(ep, latestSeason, ep.episode ?: 0, history)
        }
        val targetEpisode = sameDropUnwatched.firstOrNull() ?: latestEp
        val dropCount = sameDropUnwatched.size.coerceAtLeast(1)

        return NewEpisodeAlert(
            mediaId = entry.mediaId,
            seriesTitle = meta.name.ifBlank { entry.title },
            posterUrl = meta.poster?.takeIf { it.isNotBlank() } ?: entry.posterUrl,
            backdropUrl = meta.background?.takeIf { it.isNotBlank() }
                ?: history?.backdropUrl.orEmpty(),
            nextEpisode = targetEpisode,
            newEpisodeCount = dropCount,
            releasedDateLabel = formatShortDate(targetEpisode.released)
        )
    }

    private fun isEpisodeAlreadyWatchedByUser(
        ep: StremioVideoEpisode,
        season: Int,
        episode: Int,
        history: WatchHistoryEntry?
    ): Boolean {
        if (history == null) return false
        if (history.isEpisodeWatched(ep.id)) return true
        val histSeason = history.seasonNumber.toInt()
        val histEp = history.episodeNumber.toInt()
        if (histSeason > season) return true
        if (histSeason == season && histEp > episode) return true
        if (histSeason == season && histEp == episode &&
            (history.completed || history.progressFraction >= COMPLETION_THRESHOLD)
        ) {
            return true
        }
        return false
    }

    /**
     * Backwards-compatible delegate to [detectLibraryNewEpisode].
     */
    fun detectRecentReleaseForWatchlist(
        entry: WatchlistEntry,
        meta: StremioMetaDetail,
        nowEpochMs: Long = System.currentTimeMillis()
    ): NewEpisodeAlert? = detectLibraryNewEpisode(entry, meta, history = null, nowEpochMs = nowEpochMs)

    fun formatShortDate(released: String?): String {
        val epoch = parseReleaseEpochMs(released) ?: return ""
        return runCatching {
            SimpleDateFormat("MMM d", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(epoch)
        }.getOrDefault("")
    }
}
