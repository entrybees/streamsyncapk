package com.example.data.model

data class StremioManifestDto(
    val id: String = "",
    val version: String = "1.0.0",
    val name: String = "",
    val description: String = "",
    val logo: String? = null,
    val types: List<String> = emptyList(),
    val resources: List<Any> = emptyList(),
    val catalogs: List<StremioCatalogDef> = emptyList(),
    val idPrefixes: List<String>? = null
) {
    fun extractedResourceNames(): List<String> {
        return resources.mapNotNull { item ->
            when (item) {
                is String -> item
                is Map<*, *> -> item["name"] as? String
                else -> null
            }
        }.distinct()
    }
}

data class StremioCatalogDef(
    val type: String = "movie",
    val id: String = "",
    val name: String? = null,
    val extra: List<StremioExtraDef> = emptyList(),
    val extraSupported: List<String> = emptyList()
) {
    fun supportsSearch(): Boolean =
        extra.any { it.name.equals("search", ignoreCase = true) } ||
            extraSupported.any { it.equals("search", ignoreCase = true) }
}

data class StremioExtraDef(
    val name: String = "",
    val isRequired: Boolean = false,
    val options: List<String>? = null
)

data class StremioCatalogResponseDto(
    val metas: List<StremioMetaPreview> = emptyList()
)

data class StremioMetaPreview(
    val id: String = "",
    val type: String = "movie",
    val name: String = "",
    val poster: String? = null,
    val background: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
    val certification: String? = null,
    val ageRating: String? = null
)

data class StremioMetaResponseDto(
    val meta: StremioMetaDetail? = null
)

data class StremioMetaDetail(
    val id: String = "",
    val type: String = "movie",
    val name: String = "",
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val runtime: String? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val director: List<String> = emptyList(),
    val videos: List<StremioVideoEpisode> = emptyList(),
    val certification: String? = null,
    val ageRating: String? = null
)

data class StremioVideoEpisode(
    val id: String = "",
    val title: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val released: String? = null,
    val overview: String? = null,
    val thumbnail: String? = null
)

data class StremioStreamResponseDto(
    val streams: List<StremioStreamItem> = emptyList()
)

data class StremioStreamBehaviorHints(
    val videoSize: Long? = null,
    val filename: String? = null,
    val bingeGroup: String? = null,
    val notWebReady: Boolean? = null
)

data class StremioStreamItem(
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val url: String? = null,
    val externalUrl: String? = null,
    val ytId: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val behaviorHints: StremioStreamBehaviorHints? = null
)

data class ResolvedStream(
    val addonName: String,
    val displayName: String,
    val detailText: String,
    val playableUrl: String?,
    val magnetUri: String?,
    val externalUrl: String?,
    val videoSizeBytes: Long? = null,
    val fileName: String? = null,
    val bingeGroup: String? = null,
    val infoHash: String? = null,
    val requestHeaders: Map<String, String> = emptyMap()
) {
    val canPlayBuiltIn: Boolean
        get() = !playableUrl.isNullOrBlank() &&
            (playableUrl.startsWith("http://", ignoreCase = true) ||
                playableUrl.startsWith("https://", ignoreCase = true))
}

data class StremioSubtitlesResponseDto(
    val subtitles: List<StremioSubtitleItem> = emptyList()
)

data class StremioSubtitleItem(
    val id: String = "",
    val url: String = "",
    val lang: String = "und"
)

data class CatalogRow(
    val key: String,
    val title: String,
    val addonName: String,
    val mediaType: String,
    val items: List<StremioMetaPreview>
)

data class IptvCategory(
    val id: String,
    val name: String
)

data class IptvChannel(
    val channelKey: String,
    val sourceId: String,
    val sourceName: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String,
    val groupTitle: String,
    val epgChannelId: String = "",
    val nowPlayingTitle: String = "",
    val nextPlayingTitle: String = "",
    val channelNumber: Int = 0,
    val nowPlayingDescription: String = "",
    val nowStartMs: Long = 0L,
    val nowEndMs: Long = 0L,
    val programs: List<IptvProgram> = emptyList(),
    val fallbackStreamUrl: String = ""
) {
    fun currentProgram(nowMs: Long = System.currentTimeMillis()): IptvProgram? {
        return programs.firstOrNull { it.startTimeMs <= nowMs && it.endTimeMs > nowMs }
            ?: programs.firstOrNull { it.endTimeMs > nowMs }
    }

    fun nextProgram(nowMs: Long = System.currentTimeMillis()): IptvProgram? {
        val current = currentProgram(nowMs) ?: return null
        return programs.firstOrNull { it.startTimeMs >= current.endTimeMs }
            ?: programs.dropWhile { it != current }.drop(1).firstOrNull()
    }

    fun liveProgressFraction(nowMs: Long = System.currentTimeMillis()): Float? {
        val prog = currentProgram(nowMs)
        val start = prog?.startTimeMs?.takeIf { it > 0L } ?: nowStartMs
        val end = prog?.endTimeMs?.takeIf { it > 0L } ?: nowEndMs
        if (start <= 0L || end <= start) return null
        return ((nowMs - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    }
}

data class IptvProgram(
    val title: String,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 0L,
    val description: String = ""
)

data class NewEpisodeAlert(
    val mediaId: String,
    val seriesTitle: String,
    val posterUrl: String,
    val backdropUrl: String,
    val nextEpisode: StremioVideoEpisode,
    val newEpisodeCount: Int = 1,
    val releasedDateLabel: String = ""
)

data class PlaybackRequest(
    val mediaId: String,
    val mediaType: String,
    val title: String,
    val subtitle: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val streamUrl: String,
    val isLive: Boolean = false,
    val episodeId: String = "",
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val resumePositionMs: Long = 0L,
    val subtitleTracks: List<StremioSubtitleItem> = emptyList(),
    val seriesEpisodes: List<StremioVideoEpisode> = emptyList(),
    val preferredAddonName: String = "",
    val fallbackStreamUrl: String = "",
    val fallbackCandidates: List<AutoPlayPlaybackCandidate> = emptyList(),
    val selectionExplanation: String = "",
    val autoFallbackEnabled: Boolean = true,
    val durationHintMinutes: Int? = null,
    val requestHeaders: Map<String, String> = emptyMap()
)
