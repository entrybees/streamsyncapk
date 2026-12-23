package com.example.data.remote

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

enum class AddonLibraryCategory(val label: String) {
    ALL("All"),
    CATALOGS("Catalogs"),
    SUBTITLES("Subtitles"),
    FREE_MEDIA("Free & Public Domain"),
    METADATA("Metadata"),
    STREAMS("Streams")
}

data class AddonDirectoryEntry(
    val id: String,
    val name: String,
    val description: String,
    val manifestUrl: String,
    val category: AddonLibraryCategory,
    val logoUrl: String = "",
    val types: List<String> = emptyList(),
    val configureUrl: String = "",
    val requiresConfiguration: Boolean = false,
    val sourceLabel: String = "Starter Library"
) {
    val isConfigurable: Boolean
        get() = configureUrl.isNotBlank() || requiresConfiguration
}

data class CustomAddonDirectory(
    val id: String,
    val name: String,
    val url: String
)

object BuiltInAddonLibrary {
    val starterAddons: List<AddonDirectoryEntry> = listOf(
        AddonDirectoryEntry(
            id = "com.linvo.cinemeta",
            name = "Cinemeta",
            description = "Official catalog and rich metadata for movies and TV series, including cast, ratings, posters, and episode lists.",
            manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
            category = AddonLibraryCategory.METADATA,
            types = listOf("movie", "series"),
            sourceLabel = "Starter Library"
        ),
        AddonDirectoryEntry(
            id = "org.stremio.opensubtitlesv3",
            name = "OpenSubtitles v3",
            description = "Automatic multi-language subtitles for movies and TV series from the OpenSubtitles library.",
            manifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
            category = AddonLibraryCategory.SUBTITLES,
            types = listOf("movie", "series"),
            sourceLabel = "Starter Library"
        ),
        AddonDirectoryEntry(
            id = "org.stremio.watchhub",
            name = "WatchHub",
            description = "Shows official legal streaming options across Netflix, Prime Video, Disney+, Apple TV+, Hulu, and more.",
            manifestUrl = "https://watchhub.strem.io/manifest.json",
            category = AddonLibraryCategory.CATALOGS,
            types = listOf("movie", "series"),
            sourceLabel = "Starter Library"
        ),
        AddonDirectoryEntry(
            id = "org.stremio.publicdomainmovies",
            name = "Public Domain Movies",
            description = "Stream classic movies, silent cinema, and historic documentaries available in the public domain.",
            manifestUrl = "https://v3-publicdomainmovies.strem.io/manifest.json",
            category = AddonLibraryCategory.FREE_MEDIA,
            types = listOf("movie"),
            sourceLabel = "Starter Library"
        ),
        AddonDirectoryEntry(
            id = "anime.kitsu",
            name = "Kitsu Anime",
            description = "Dedicated anime catalog and episode metadata organized by season, popularity, and genre.",
            manifestUrl = "https://anime-kitsu.strem.fun/manifest.json",
            category = AddonLibraryCategory.CATALOGS,
            types = listOf("anime", "series", "movie"),
            sourceLabel = "Starter Library"
        ),
        AddonDirectoryEntry(
            id = "tmdb.catalog",
            name = "The Movie Database (TMDB)",
            description = "Trending, top-rated, and localized movie & series catalogs powered by TMDB. Configure on phone to customize lists.",
            manifestUrl = "https://94c8cb9f702d-tmdb-addon.baby-beamup.club/manifest.json",
            category = AddonLibraryCategory.METADATA,
            types = listOf("movie", "series"),
            configureUrl = "https://94c8cb9f702d-tmdb-addon.baby-beamup.club/configure",
            requiresConfiguration = false,
            sourceLabel = "Starter Library"
        ),
        AddonDirectoryEntry(
            id = "streaming.catalogs",
            name = "Streaming Catalogs",
            description = "Browse curated rows by streaming service (Netflix, Disney+, Max, Prime Video, Apple TV+, Paramount+).",
            manifestUrl = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json",
            category = AddonLibraryCategory.CATALOGS,
            types = listOf("movie", "series"),
            configureUrl = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/configure",
            requiresConfiguration = true,
            sourceLabel = "Starter Library"
        ),
        AddonDirectoryEntry(
            id = "trakt.tv",
            name = "Trakt TV Lists",
            description = "Add popular Trakt community lists, trending charts, and your personal Trakt watchlists as home rows.",
            manifestUrl = "https://2ecbbd610840-trakt.baby-beamup.club/manifest.json",
            category = AddonLibraryCategory.CATALOGS,
            types = listOf("movie", "series"),
            configureUrl = "https://2ecbbd610840-trakt.baby-beamup.club/configure",
            requiresConfiguration = true,
            sourceLabel = "Starter Library"
        )
    )
}

/**
 * Parses user-supplied Stremio add-on directory / collection JSON payloads in either:
 * 1) Official Stremio collection format: `[{ "transportUrl": "...", "manifest": { ... } }]`
 * 2) Wrapped or flat registry format: `{ "addons": [...] }` / `[{ "name", "manifestUrl" / "url", ... }]`
 */
object AddonDirectoryParser {

    fun validateHttpOrStremioUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase()
        val normalized = when {
            lower.startsWith("stremio://") -> "https://" + trimmed.substring("stremio://".length)
            lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
            else -> return null
        }
        return runCatching {
            val uri = URI(normalized)
            val scheme = uri.scheme?.lowercase()
            if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
                normalized
            } else {
                null
            }
        }.getOrNull()
    }

    fun normalizeDirectoryUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        return validateHttpOrStremioUrl(withScheme)
    }

    fun deriveConfigureUrl(manifestUrl: String, explicitConfigureUrl: String? = null): String {
        val explicit = explicitConfigureUrl?.let { validateHttpOrStremioUrl(it) }
        if (!explicit.isNullOrBlank()) return explicit
        return if (manifestUrl.endsWith("/manifest.json", ignoreCase = true)) {
            manifestUrl.dropLast("/manifest.json".length) + "/configure"
        } else {
            manifestUrl.trimEnd('/') + "/configure"
        }
    }

    fun parseDirectoryJson(rawJson: String, sourceLabel: String): List<AddonDirectoryEntry> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()

        val array: JSONArray = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                root.optJSONArray("addons")
                    ?: root.optJSONArray("items")
                    ?: root.optJSONArray("collection")
                    ?: root.optJSONArray("data")
                    ?: return emptyList()
            }
            else -> return emptyList()
        }

        val parsed = mutableListOf<AddonDirectoryEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseEntry(obj, sourceLabel)?.let { parsed.add(it) }
        }
        return parsed.distinctBy { it.manifestUrl.lowercase() }
    }

    private fun parseEntry(obj: JSONObject, sourceLabel: String): AddonDirectoryEntry? {
        val manifestObj = obj.optJSONObject("manifest")
        val rawUrl = obj.optString("transportUrl").ifBlank {
            obj.optString("manifestUrl").ifBlank {
                obj.optString("url")
            }
        }
        val validatedUrl = validateHttpOrStremioUrl(rawUrl) ?: return null
        val normalizedManifestUrl = StremioAddonClient.normalizeManifestUrl(validatedUrl)

        val id = manifestObj?.optString("id").orEmpty()
            .ifBlank { obj.optString("id") }
            .ifBlank { normalizedManifestUrl }
        val name = manifestObj?.optString("name").orEmpty()
            .ifBlank { obj.optString("name") }
            .ifBlank { return null }
        val description = manifestObj?.optString("description").orEmpty()
            .ifBlank { obj.optString("description") }
            .ifBlank { "Community Stremio add-on" }
        val logo = manifestObj?.optString("logo").orEmpty()
            .ifBlank { obj.optString("logo") }
            .let { if (validateHttpOrStremioUrl(it) != null) it else "" }

        val types = extractStringList(manifestObj?.optJSONArray("types") ?: obj.optJSONArray("types"))
        val resources = extractResourceNames(manifestObj?.optJSONArray("resources") ?: obj.optJSONArray("resources"))

        val behaviorHints = manifestObj?.optJSONObject("behaviorHints") ?: obj.optJSONObject("behaviorHints")
        val configurable = behaviorHints?.optBoolean("configurable", false) == true ||
            obj.optBoolean("configurable", false)
        val configRequired = behaviorHints?.optBoolean("configurationRequired", false) == true ||
            obj.optBoolean("configurationRequired", false)
        val explicitConfigUrl = obj.optString("configureUrl").ifBlank {
            manifestObj?.optString("configureUrl").orEmpty()
        }
        val configureUrl = if (configurable || configRequired || explicitConfigUrl.isNotBlank()) {
            deriveConfigureUrl(normalizedManifestUrl, explicitConfigUrl.takeIf { it.isNotBlank() })
        } else {
            ""
        }

        val explicitCategory = obj.optString("category").trim().lowercase()
        val category = inferCategory(explicitCategory, resources, name, description)

        return AddonDirectoryEntry(
            id = id,
            name = name,
            description = description,
            manifestUrl = normalizedManifestUrl,
            category = category,
            logoUrl = logo,
            types = types,
            configureUrl = configureUrl,
            requiresConfiguration = configRequired,
            sourceLabel = sourceLabel
        )
    }

    private fun extractStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    private fun extractResourceNames(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.opt(i)
                when (item) {
                    is String -> if (item.isNotBlank()) add(item.trim().lowercase())
                    is JSONObject -> {
                        val n = item.optString("name").trim().lowercase()
                        if (n.isNotEmpty()) add(n)
                    }
                }
            }
        }
    }

    private fun inferCategory(
        explicitCategory: String,
        resources: List<String>,
        name: String,
        description: String
    ): AddonLibraryCategory {
        val hint = "$explicitCategory $name $description".lowercase()
        return when {
            explicitCategory.contains("subtitle") || resources.contains("subtitles") -> AddonLibraryCategory.SUBTITLES
            explicitCategory.contains("free") || hint.contains("public domain") -> AddonLibraryCategory.FREE_MEDIA
            explicitCategory.contains("stream") || resources.contains("stream") -> AddonLibraryCategory.STREAMS
            explicitCategory.contains("meta") || (resources.contains("meta") && !resources.contains("catalog")) -> AddonLibraryCategory.METADATA
            else -> AddonLibraryCategory.CATALOGS
        }
    }
}

class CustomAddonDirectoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadDirectories(): List<CustomAddonDirectory> {
        val raw = prefs.getString(KEY_DIRECTORIES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    val url = obj.optString("url").trim()
                    if (id.isNotEmpty() && name.isNotEmpty() && url.isNotEmpty()) {
                        add(CustomAddonDirectory(id = id, name = name, url = url))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addDirectory(name: String, rawUrl: String): Result<List<CustomAddonDirectory>> {
        val normalized = AddonDirectoryParser.normalizeDirectoryUrl(rawUrl)
            ?: return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// directory JSON URL."))
        val label = name.trim().ifBlank {
            runCatching { URI(normalized).host.orEmpty().removePrefix("www.") }.getOrDefault("Custom Directory")
                .ifBlank { "Custom Directory" }
        }
        val current = loadDirectories().toMutableList()
        current.removeAll { it.url.equals(normalized, ignoreCase = true) }
        current.add(
            CustomAddonDirectory(
                id = "dir_${normalized.hashCode().toUInt()}",
                name = label,
                url = normalized
            )
        )
        persist(current)
        return Result.success(current)
    }

    fun removeDirectory(id: String): List<CustomAddonDirectory> {
        val next = loadDirectories().filterNot { it.id == id }
        persist(next)
        return next
    }

    private fun persist(list: List<CustomAddonDirectory>) {
        val arr = JSONArray()
        list.forEach { dir ->
            arr.put(
                JSONObject()
                    .put("id", dir.id)
                    .put("name", dir.name)
                    .put("url", dir.url)
            )
        }
        prefs.edit().putString(KEY_DIRECTORIES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "streamsync_addon_directories"
        private const val KEY_DIRECTORIES = "custom_directories_json"
    }
}

class AddonDirectoryClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchDirectory(directory: CustomAddonDirectory): Result<List<AddonDirectoryEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(directory.url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "StreamSync/1.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Directory server returned HTTP ${response.code}.")
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val entries = AddonDirectoryParser.parseDirectoryJson(body, directory.name)
                    if (entries.isEmpty()) {
                        Result.failure(IllegalStateException("No valid Stremio add-ons found in this directory JSON."))
                    } else {
                        Result.success(entries)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
