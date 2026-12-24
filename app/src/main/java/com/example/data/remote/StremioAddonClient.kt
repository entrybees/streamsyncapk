package com.example.data.remote

import com.example.data.model.ResolvedStream
import com.example.data.model.StremioAddon
import com.example.data.model.StremioCatalogDef
import com.example.data.model.StremioManifestDto
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioMetaPreview
import com.example.data.model.StremioSubtitleItem
import com.example.data.model.StremioSubtitlesResponseDto
import com.example.data.model.StremioVideoEpisode
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class StremioAddonClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    private val manifestAdapter = moshi.adapter(StremioManifestDto::class.java)
    private val subtitlesAdapter = moshi.adapter(StremioSubtitlesResponseDto::class.java)

    suspend fun fetchManifest(rawUrl: String): Result<Pair<String, StremioManifestDto>> =
        withContext(Dispatchers.IO) {
            try {
                val normalizedUrl = normalizeManifestUrl(rawUrl)
                val body = executeGet(normalizedUrl)
                    ?: return@withContext Result.failure(IllegalStateException("Empty response from add-on manifest."))
                val manifest = manifestAdapter.fromJson(body)
                    ?: return@withContext Result.failure(IllegalStateException("Invalid Stremio manifest JSON."))
                if (manifest.id.isBlank() || manifest.name.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Manifest missing required id or name."))
                }
                Result.success(normalizedUrl to manifest)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchCatalogDefinitions(manifestUrl: String): List<StremioCatalogDef> {
        return fetchManifest(manifestUrl).getOrNull()?.second?.catalogs ?: emptyList()
    }

    suspend fun fetchCatalog(
        addon: StremioAddon,
        type: String,
        catalogId: String,
        searchQuery: String = "",
        genre: String = ""
    ): Result<List<StremioMetaPreview>> = withContext(Dispatchers.IO) {
        try {
            val base = addon.baseUrl
            val encodedId = URLEncoder.encode(catalogId, "UTF-8").replace("+", "%20")
            val extras = buildList {
                if (genre.isNotBlank()) {
                    val encodedGenre = URLEncoder.encode(genre.trim(), "UTF-8").replace("+", "%20")
                    add("genre=$encodedGenre")
                }
                if (searchQuery.isNotBlank()) {
                    val encodedQuery = URLEncoder.encode(searchQuery.trim(), "UTF-8").replace("+", "%20")
                    add("search=$encodedQuery")
                }
            }
            val url = if (extras.isEmpty()) {
                "$base/catalog/$type/$encodedId.json"
            } else {
                "$base/catalog/$type/$encodedId/${extras.joinToString("&")}.json"
            }
            val body = executeGet(url) ?: return@withContext Result.success(emptyList())
            Result.success(parseCatalogResponse(body, requestedType = type))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchMeta(
        addons: List<StremioAddon>,
        type: String,
        mediaId: String
    ): Result<StremioMetaDetail?> = withContext(Dispatchers.IO) {
        val isImdbId = mediaId.startsWith("tt", ignoreCase = true)
        val metaAddons = addons.filter {
            it.enabled && (it.resources.isEmpty() || it.resources.contains("meta"))
        }.sortedByDescending { addon ->
            val isCinemeta = addon.addonKey.contains("cinemeta", ignoreCase = true) ||
                addon.baseUrl.contains("cinemeta", ignoreCase = true)
            if (isImdbId) {
                if (isCinemeta) 2 else 1
            } else {
                if (isCinemeta) 0 else 2
            }
        }

        val encodedId = URLEncoder.encode(mediaId, "UTF-8").replace("+", "%20")
        val normalizedType = type.trim().ifBlank { "movie" }
        val isSeriesRequest = normalizedType.equals("series", ignoreCase = true) ||
            normalizedType.equals("tv", ignoreCase = true) ||
            normalizedType.equals("show", ignoreCase = true)

        var lastError: Exception? = null
        var fallbackMeta: StremioMetaDetail? = null
        var queriedPublicCinemeta = false

        for (addon in metaAddons) {
            val base = addon.baseUrl.trimEnd('/')
            if (base.equals(PUBLIC_CINEMETA_BASE_URL, ignoreCase = true)) {
                queriedPublicCinemeta = true
            }
            try {
                val url = "$base/meta/$normalizedType/$encodedId.json"
                val body = executeGet(url) ?: continue
                val parsed = parseMetaResponse(body, requestedType = normalizedType) ?: continue
                if (parsed.name.isBlank()) continue
                val sanitized = if (parsed.videos.isNotEmpty()) {
                    parsed.copy(videos = EpisodeTracker.filterPlayableEpisodes(parsed.videos))
                } else {
                    parsed
                }
                if (!isSeriesRequest || sanitized.videos.isNotEmpty()) {
                    return@withContext Result.success(mergeMetaDetails(primary = sanitized, secondary = fallbackMeta))
                }
                if (fallbackMeta == null) {
                    fallbackMeta = sanitized
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }

        // Safety-net fallback: for IMDb IDs, query public Cinemeta directly if installed add-ons
        // returned no metadata or returned a series without episodes.
        if (isImdbId && !queriedPublicCinemeta && (fallbackMeta == null || (isSeriesRequest && fallbackMeta.videos.isEmpty()))) {
            try {
                val url = "$PUBLIC_CINEMETA_BASE_URL/meta/$normalizedType/$encodedId.json"
                val body = executeGet(url)
                val parsed = body?.let { parseMetaResponse(it, requestedType = normalizedType) }
                if (parsed != null && parsed.name.isNotBlank()) {
                    val sanitized = if (parsed.videos.isNotEmpty()) {
                        parsed.copy(videos = EpisodeTracker.filterPlayableEpisodes(parsed.videos))
                    } else {
                        parsed
                    }
                    if (sanitized.videos.isNotEmpty() || fallbackMeta == null) {
                        return@withContext Result.success(mergeMetaDetails(primary = sanitized, secondary = fallbackMeta))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (lastError == null) lastError = e
            }
        }

        if (fallbackMeta != null) {
            Result.success(fallbackMeta)
        } else if (lastError != null) {
            Result.failure(lastError)
        } else {
            Result.success(null)
        }
    }

    suspend fun fetchStreams(
        addons: List<StremioAddon>,
        type: String,
        videoId: String
    ): List<ResolvedStream> = coroutineScope {
        val streamAddons = addons.filter { it.enabled && it.resources.contains("stream") }
        if (streamAddons.isEmpty()) return@coroutineScope emptyList()

        val encodedId = URLEncoder.encode(videoId, "UTF-8").replace("+", "%20")
        streamAddons.map { addon ->
            async(Dispatchers.IO) {
                try {
                    val url = "${addon.baseUrl}/stream/$type/$encodedId.json"
                    val body = executeGet(url) ?: return@async emptyList()
                    parseStreamResponse(body, addonName = addon.name, videoId = videoId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll().flatten()
    }

    suspend fun fetchSubtitles(
        addons: List<StremioAddon>,
        type: String,
        videoId: String
    ): List<StremioSubtitleItem> = coroutineScope {
        val subAddons = addons.filter { it.enabled && it.resources.contains("subtitles") }
        if (subAddons.isEmpty()) return@coroutineScope emptyList()

        val encodedId = URLEncoder.encode(videoId, "UTF-8").replace("+", "%20")
        subAddons.map { addon ->
            async(Dispatchers.IO) {
                try {
                    val url = "${addon.baseUrl}/subtitles/$type/$encodedId.json"
                    val body = executeGet(url) ?: return@async emptyList()
                    subtitlesAdapter.fromJson(body)?.subtitles ?: emptyList()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll().flatten().filter { it.url.isNotBlank() }
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "StreamSync/1.0 Android")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} from $url")
            }
            return response.body?.string()
        }
    }

    companion object {
        private const val PUBLIC_CINEMETA_BASE_URL = "https://v3-cinemeta.strem.io"

        /**
         * Null-safe and type-tolerant parser for Stremio `/catalog/...json` payloads.
         * Handles explicit JSON `null` values on list fields (such as `"genres": null`),
         * singular `"genre"` aliases, numeric `imdbRating`/`releaseInfo`, and missing `"type"` fields.
         */
        internal fun parseCatalogResponse(
            body: String,
            requestedType: String = "movie"
        ): List<StremioMetaPreview> {
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
            val metasArray = root.optJSONArray("metas") ?: return emptyList()
            val defaultType = requestedType.trim().lowercase().ifBlank { "movie" }
            val results = ArrayList<StremioMetaPreview>(metasArray.length())
            for (i in 0 until metasArray.length()) {
                val obj = metasArray.optJSONObject(i) ?: continue
                val id = obj.optFlexibleString("id") ?: obj.optFlexibleString("imdb_id") ?: continue
                val name = obj.optFlexibleString("name") ?: obj.optFlexibleString("title") ?: continue
                val rawType = obj.optFlexibleString("type")?.lowercase() ?: defaultType
                val normalizedType = if (rawType == "tv" || rawType == "show") "series" else rawType
                val genres = obj.optStringList("genres").ifEmpty { obj.optStringList("genre") }
                results.add(
                    StremioMetaPreview(
                        id = id,
                        type = normalizedType,
                        name = name,
                        poster = obj.optFlexibleString("poster"),
                        background = obj.optFlexibleString("background"),
                        description = obj.optFlexibleString("description") ?: obj.optFlexibleString("overview"),
                        releaseInfo = obj.optFlexibleString("releaseInfo") ?: obj.optFlexibleString("year"),
                        imdbRating = obj.optFlexibleString("imdbRating"),
                        genres = genres,
                        certification = obj.optFlexibleString("certification"),
                        ageRating = obj.optFlexibleString("ageRating")
                    )
                )
            }
            return results
        }

        /**
         * Null-safe and type-tolerant parser for Stremio `/meta/...json` payloads.
         * Prevents Cinemeta/TMDB responses containing `"director": null`, `"cast": null`,
         * `"genres": null`, `"genre": [...]`, or episode `"name"`/`"number"`/`"description"`
         * aliases from failing deserialization and dropping a series' seasons and episodes.
         */
        internal fun parseMetaResponse(
            body: String,
            requestedType: String = "movie"
        ): StremioMetaDetail? {
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val obj = root.optJSONObject("meta") ?: return null
            val id = obj.optFlexibleString("id") ?: obj.optFlexibleString("imdb_id").orEmpty()
            val name = obj.optFlexibleString("name") ?: obj.optFlexibleString("title").orEmpty()
            if (name.isBlank()) return null

            val videos = parseVideoEpisodes(obj.optJSONArray("videos"))
            val rawType = obj.optFlexibleString("type")?.lowercase()
                ?: requestedType.trim().lowercase().ifBlank { "movie" }
            val normalizedType = when {
                rawType == "series" || rawType == "tv" || rawType == "show" -> "series"
                videos.isNotEmpty() && requestedType.equals("series", ignoreCase = true) -> "series"
                else -> rawType
            }

            return StremioMetaDetail(
                id = id,
                type = normalizedType,
                name = name,
                poster = obj.optFlexibleString("poster"),
                background = obj.optFlexibleString("background"),
                logo = obj.optFlexibleString("logo"),
                description = obj.optFlexibleString("description") ?: obj.optFlexibleString("overview"),
                releaseInfo = obj.optFlexibleString("releaseInfo") ?: obj.optFlexibleString("year"),
                runtime = obj.optFlexibleString("runtime"),
                imdbRating = obj.optFlexibleString("imdbRating"),
                genres = obj.optStringList("genres").ifEmpty { obj.optStringList("genre") },
                cast = obj.optStringList("cast"),
                director = obj.optStringList("director"),
                videos = videos,
                certification = obj.optFlexibleString("certification"),
                ageRating = obj.optFlexibleString("ageRating")
            )
        }

        internal fun parseStreamResponse(
            body: String,
            addonName: String,
            videoId: String
        ): List<ResolvedStream> {
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
            val streamsArray = root.optJSONArray("streams") ?: return emptyList()
            val results = ArrayList<ResolvedStream>(streamsArray.length())
            for (i in 0 until streamsArray.length()) {
                val item = streamsArray.optJSONObject(i) ?: continue
                val infoHash = item.optFlexibleString("infoHash")
                val title = item.optFlexibleString("title")
                val name = item.optFlexibleString("name")
                val description = item.optFlexibleString("description")
                val url = item.optFlexibleString("url")
                val externalUrl = item.optFlexibleString("externalUrl")
                val ytId = item.optFlexibleString("ytId")

                val magnet = infoHash?.let { hash ->
                    val dn = URLEncoder.encode(title ?: name ?: videoId, "UTF-8")
                    "magnet:?xt=urn:btih:$hash&dn=$dn"
                }
                val external = externalUrl ?: ytId?.let { "https://www.youtube.com/watch?v=$it" }
                if (url == null && magnet == null && external == null) continue

                val hints = item.optJSONObject("behaviorHints")
                val videoSize = hints?.optFlexibleLong("videoSize")?.takeIf { it > 0L }
                val fileName = hints?.optFlexibleString("filename")
                val bingeGroup = hints?.optFlexibleString("bingeGroup")
                val proxyRequestHeaders = linkedMapOf<String, String>()
                val requestHeadersObj = hints
                    ?.optJSONObject("proxyHeaders")
                    ?.optJSONObject("request")
                if (requestHeadersObj != null) {
                    val keys = requestHeadersObj.keys()
                    while (keys.hasNext()) {
                        val headerKey = keys.next()?.trim().orEmpty()
                        val headerVal = requestHeadersObj.optFlexibleString(headerKey)
                        if (headerKey.isNotEmpty() && !headerVal.isNullOrBlank()) {
                            proxyRequestHeaders[headerKey] = headerVal
                        }
                    }
                }

                results.add(
                    ResolvedStream(
                        addonName = addonName,
                        displayName = name ?: addonName,
                        detailText = title ?: description ?: "Stream from $addonName",
                        playableUrl = url,
                        magnetUri = magnet,
                        externalUrl = external,
                        videoSizeBytes = videoSize,
                        fileName = fileName,
                        bingeGroup = bingeGroup,
                        infoHash = infoHash,
                        requestHeaders = proxyRequestHeaders
                    )
                )
            }
            return results
        }

        private fun parseVideoEpisodes(videosArray: JSONArray?): List<StremioVideoEpisode> {
            if (videosArray == null) return emptyList()
            val list = ArrayList<StremioVideoEpisode>(videosArray.length())
            for (i in 0 until videosArray.length()) {
                val ep = videosArray.optJSONObject(i) ?: continue
                val epId = ep.optFlexibleString("id") ?: continue
                val parsedIds = parseSeasonEpisodeFromId(epId)
                val season = ep.optFlexibleInt("season") ?: parsedIds?.first
                val episodeNum = ep.optFlexibleInt("episode")
                    ?: ep.optFlexibleInt("number")
                    ?: parsedIds?.second
                list.add(
                    StremioVideoEpisode(
                        id = epId,
                        title = ep.optFlexibleString("title") ?: ep.optFlexibleString("name"),
                        season = season,
                        episode = episodeNum,
                        released = ep.optFlexibleString("released") ?: ep.optFlexibleString("firstAired"),
                        overview = ep.optFlexibleString("overview") ?: ep.optFlexibleString("description"),
                        thumbnail = ep.optFlexibleString("thumbnail") ?: ep.optFlexibleString("poster")
                    )
                )
            }
            return list
        }

        private fun parseSeasonEpisodeFromId(videoId: String): Pair<Int, Int>? {
            val parts = videoId.split(":")
            if (parts.size < 3) return null
            val season = parts[parts.size - 2].trim().toIntOrNull() ?: return null
            val episode = parts[parts.size - 1].trim().toIntOrNull() ?: return null
            return season to episode
        }

        private fun mergeMetaDetails(
            primary: StremioMetaDetail,
            secondary: StremioMetaDetail?
        ): StremioMetaDetail {
            if (secondary == null) return primary
            return primary.copy(
                poster = primary.poster ?: secondary.poster,
                background = primary.background ?: secondary.background,
                logo = primary.logo ?: secondary.logo,
                description = primary.description ?: secondary.description,
                releaseInfo = primary.releaseInfo ?: secondary.releaseInfo,
                runtime = primary.runtime ?: secondary.runtime,
                imdbRating = primary.imdbRating ?: secondary.imdbRating,
                genres = primary.genres.ifEmpty { secondary.genres },
                cast = primary.cast.ifEmpty { secondary.cast },
                director = primary.director.ifEmpty { secondary.director },
                videos = primary.videos.ifEmpty { secondary.videos },
                certification = primary.certification ?: secondary.certification,
                ageRating = primary.ageRating ?: secondary.ageRating
            )
        }

        private fun JSONObject.optFlexibleString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            val raw = opt(key) ?: return null
            if (raw === JSONObject.NULL) return null
            return when (raw) {
                is String -> raw.trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                is Number, is Boolean -> raw.toString().trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }

        private fun JSONObject.optFlexibleInt(key: String): Int? {
            if (!has(key) || isNull(key)) return null
            val raw = opt(key) ?: return null
            return when (raw) {
                is Int -> raw
                is Number -> raw.toInt()
                is String -> raw.trim().toIntOrNull()
                else -> null
            }
        }

        private fun JSONObject.optFlexibleLong(key: String): Long? {
            if (!has(key) || isNull(key)) return null
            val raw = opt(key) ?: return null
            return when (raw) {
                is Long -> raw
                is Number -> raw.toLong()
                is String -> raw.trim().toLongOrNull()
                else -> null
            }
        }

        private fun JSONObject.optStringList(key: String): List<String> {
            if (!has(key) || isNull(key)) return emptyList()
            val raw = opt(key) ?: return emptyList()
            if (raw === JSONObject.NULL) return emptyList()
            return when (raw) {
                is JSONArray -> {
                    buildList {
                        for (i in 0 until raw.length()) {
                            val elem = raw.opt(i) ?: continue
                            if (elem === JSONObject.NULL) continue
                            val text = elem.toString().trim()
                            if (text.isNotEmpty() && !text.equals("null", ignoreCase = true)) {
                                add(text)
                            }
                        }
                    }
                }
                is String -> raw.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                else -> emptyList()
            }
        }

        fun normalizeManifestUrl(raw: String): String {
            var trimmed = raw.trim()
            if (trimmed.startsWith("stremio://", ignoreCase = true)) {
                val remainder = trimmed.substring("stremio://".length).trim().trimStart('/')
                trimmed = if (remainder.startsWith("http://", ignoreCase = true) ||
                    remainder.startsWith("https://", ignoreCase = true)
                ) {
                    remainder
                } else {
                    "https://$remainder"
                }
            } else if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed = "https://$trimmed"
            }
            return if (trimmed.endsWith("/manifest.json", ignoreCase = true)) {
                trimmed
            } else {
                trimmed.trimEnd('/') + "/manifest.json"
            }
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
