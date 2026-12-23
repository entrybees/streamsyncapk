package com.example.data.remote

import com.example.data.model.IptvChannel
import com.example.data.model.IptvFavorite
import com.example.data.model.StremioCatalogDef
import com.example.data.model.StremioMetaDetail
import com.example.data.model.StremioMetaPreview
import com.example.ui.viewmodel.IptvCatalogData
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Enforces kid-friendly content filtering across Stremio catalogs, search, AI picks,
 * and IPTV Live TV channels whenever a profile has [com.example.data.model.UserProfile.kidsMode] enabled.
 */
object KidsContentFilter {

    private val preferredKidsGenrePriority = listOf(
        "family",
        "kids",
        "children",
        "children's",
        "animation",
        "cartoon"
    )

    private val alwaysBlockedGenres = setOf(
        "horror",
        "thriller",
        "adult",
        "erotica",
        "xxx",
        "nsfw",
        "18+",
        "slasher",
        "gore",
        "film-noir",
        "war",
        "true crime",
        "dark comedy"
    )

    private val positiveKidsGenres = setOf(
        "family",
        "kids",
        "children",
        "children's",
        "cartoon",
        "cartoons"
    )

    private val matureOnlyGenresWithoutFamily = setOf(
        "crime",
        "drama",
        "mystery",
        "action",
        "sci-fi",
        "science fiction",
        "romance",
        "biography",
        "history",
        "documentary",
        "western"
    )

    private val blockedCertifications = setOf(
        "r",
        "nc-17",
        "nc17",
        "x",
        "xxx",
        "tv-ma",
        "tvma",
        "tv-14",
        "tv14",
        "18+",
        "18",
        "16+",
        "16",
        "15",
        "ma15+",
        "r18+",
        "m",
        "unrated"
    )

    private val kidSafeCertifications = setOf(
        "g",
        "tv-y",
        "tvy",
        "tv-y7",
        "tvy7",
        "tv-y7-fv",
        "tv-g",
        "tvg",
        "u"
    )

    private val matureCatalogPattern = Regex(
        """\b(horror|adult|18\+|xxx|nsfw|erotic|erotica|crime|true crime|thriller|slasher|gore|war|mature)\b""",
        RegexOption.IGNORE_CASE
    )

    private val explicitKidsCatalogPattern = Regex(
        """\b(kids?|family|children|cartoon|cartoons|animation|animated|disney|pixar|nick|nickelodeon|preschool|toddler)\b""",
        RegexOption.IGNORE_CASE
    )

    private val dedicatedKidsCatalogPattern = Regex(
        """\b(kids?|children|cartoon|cartoons|nick|nickelodeon|preschool|toddler)\b""",
        RegexOption.IGNORE_CASE
    )

    private fun normalizeCatalogText(def: StremioCatalogDef): String {
        return "${def.id} ${def.name.orEmpty()}".replace(Regex("[_\\-]+"), " ")
    }

    /**
     * Well-known adult-oriented animated series/movies and mature titles that sometimes appear
     * under broad "Animation" or "Comedy" tags in public catalogs.
     */
    private val blockedTitlePattern = Regex(
        """\b(""" +
            listOf(
                "rick and morty",
                "south park",
                "family guy",
                "american dad",
                "bojack horseman",
                "big mouth",
                "hazbin hotel",
                "helluva boss",
                "invincible",
                "the boys",
                "sausage party",
                "archer",
                "robot chicken",
                "beavis",
                "butt-head",
                "deadpool",
                "attack on titan",
                "chainsaw man",
                "berserk",
                "tokyo ghoul",
                "death note",
                "castlevania",
                "cyberpunk: edgerunners",
                "edgerunners",
                "arcane",
                "blue eye samurai",
                "love, death",
                "smiling friends",
                "harley quinn",
                "velma",
                "futurama",
                "bob's burgers",
                "disenchantment",
                "solar opposites",
                "drawn together",
                "happy tree friends",
                "mr\\. pickles",
                "moral orel",
                "superjail",
                "the boondocks",
                "f is for family",
                "inside job",
                "midnight gospel",
                "primal",
                "vox machina",
                "scavengers reign",
                "ninja kamui",
                "solo leveling",
                "jujutsu kaisen",
                "demon slayer",
                "goblin slayer",
                "vinland saga",
                "hellsing",
                "parasyte",
                "psycho-pass",
                "evangelion",
                "cowboy bebop",
                "samurai champloo",
                "dorohedoro",
                "made in abyss",
                "overlord",
                "kill la kill",
                "akame ga kill",
                "gantz",
                "akira",
                "perfect blue",
                "heavy metal",
                "fritz the cat",
                "elfen lied",
                "devilman",
                "squid game",
                "game of thrones",
                "house of the dragon",
                "breaking bad",
                "better call saul",
                "euphoria",
                "dexter",
                "narcos",
                "the walking dead",
                "the last of us",
                "fallout",
                "stranger things",
                "fifty shades",
                "terrifier",
                "the substance",
                "midsommar",
                "hereditary",
                "nosferatu",
                "sinners",
                "dahmer",
                "hannibal",
                "peaky blinders",
                "the sopranos",
                "true detective",
                "american horror story"
            ).joinToString("|") +
            """)\b""",
        RegexOption.IGNORE_CASE
    )

    private val matureDescriptionPattern = Regex(
        """\b(""" +
            listOf(
                "serial killer",
                "homicide",
                "cartel",
                "drug lord",
                "drug dealer",
                "prostitute",
                "stripper",
                "strip club",
                "brothel",
                "nudity",
                "explicit",
                "erotic",
                "sexual",
                "rape",
                "torture",
                "bloodshed",
                "slaughter",
                "massacre",
                "suicide",
                "methamphetamine",
                "cocaine",
                "heroin",
                "mafia",
                "gangster",
                "mobster",
                "hitman",
                "cannibal",
                "dismember",
                "gore",
                "porn",
                "nsfw",
                "profanity",
                "psychopath",
                "sadistic",
                "exorcism",
                "demonic",
                "bloodthirsty",
                "overdose",
                "r-rated",
                "nc-17"
            ).joinToString("|") +
            """)\b""",
        RegexOption.IGNORE_CASE
    )

    private val violentDescriptionPattern = Regex(
        """\b(murder|murderer|murdered|assassin)\b""",
        RegexOption.IGNORE_CASE
    )

    private val blockedChannelPattern = Regex(
        """\b(18\+|xxx|adult|adults|porn|erotic|erotica|playboy|hustler|brazzers|vivid|penthouse|after dark|nsfw|horror|true crime|crime|ufc|mma|boxing|casino|poker|gambling|news|politics|fox news|cnn|msnbc)\b""",
        RegexOption.IGNORE_CASE
    )

    private val positiveKidsChannelPattern = Regex(
        """\b(kids?|children|child|family|cartoon|cartoons|toon|toons|disney|nick|nickelodeon|nick jr|nicktoons|teennick|pbs kids|boomerang|cocomelon|cbeebies|cbbc|treehouse|ytv|teletoon|discovery family|universal kids|sprout|junior|minimax|jimjam|duck tv|baby tv|babytv|pixar|dreamworks|pokemon|lego|sesame|bluey|animal planet|nat geo wild|cartoon network|cartoonito|moonbug|toddler|preschool|tiny pop|pop max)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Picks kid-friendly genres supported by a Stremio catalog's `genre` extra options.
     * Preserves the exact option strings exposed by the add-on manifest.
     */
    fun preferredKidsGenres(availableOptions: List<String>?): List<String> {
        if (availableOptions.isNullOrEmpty()) {
            return listOf("Family", "Animation")
        }
        val byLower = availableOptions.associateBy { it.trim().lowercase() }
        val matched = preferredKidsGenrePriority.mapNotNull { key -> byLower[key] }.distinct()
        return matched.take(2)
    }

    fun isExplicitKidsCatalog(def: StremioCatalogDef): Boolean {
        val text = normalizeCatalogText(def)
        if (matureCatalogPattern.containsMatchIn(text)) return false
        return explicitKidsCatalogPattern.containsMatchIn(text)
    }

    fun isDedicatedKidsCatalog(def: StremioCatalogDef): Boolean {
        val text = normalizeCatalogText(def)
        if (matureCatalogPattern.containsMatchIn(text)) return false
        return dedicatedKidsCatalogPattern.containsMatchIn(text)
    }

    fun isKidsFriendlyCatalog(def: StremioCatalogDef): Boolean {
        val text = normalizeCatalogText(def)
        return !matureCatalogPattern.containsMatchIn(text)
    }

    fun isFamilyOrKidsGenre(genre: String): Boolean {
        return genre.trim().lowercase() in positiveKidsGenres
    }

    fun isKidFriendlyMedia(
        item: StremioMetaPreview,
        fromExplicitFamilyCatalog: Boolean = false,
        fromDedicatedKidsCatalog: Boolean = false
    ): Boolean {
        return evaluateMedia(
            name = item.name,
            description = item.description,
            genres = item.genres,
            certification = item.certification ?: item.ageRating,
            fromExplicitFamilyCatalog = fromExplicitFamilyCatalog || fromDedicatedKidsCatalog,
            fromDedicatedKidsCatalog = fromDedicatedKidsCatalog
        )
    }

    fun isKidFriendlyDetail(meta: StremioMetaDetail): Boolean {
        return evaluateMedia(
            name = meta.name,
            description = meta.description,
            genres = meta.genres,
            certification = meta.certification ?: meta.ageRating,
            fromExplicitFamilyCatalog = false
        )
    }

    /**
     * Fast preliminary safety check for lightweight search results that omit genre metadata
     * (such as Cinemeta's search endpoint). Returns true when the preview has no genres yet
     * and has not already been disqualified by rating, blocked title, or mature description.
     */
    fun needsMetadataCheckForKids(item: StremioMetaPreview): Boolean {
        val cert = (item.certification ?: item.ageRating)?.trim()?.lowercase().orEmpty()
        if (cert.isNotEmpty() && cert in blockedCertifications) return false
        if (blockedTitlePattern.containsMatchIn(item.name)) return false
        val desc = item.description.orEmpty()
        if (desc.isNotBlank() && matureDescriptionPattern.containsMatchIn(desc)) return false
        return item.genres.isEmpty()
    }

    /**
     * Filters search candidates for Kids Mode, enriching metadata-incomplete previews (such as
     * Cinemeta search results that omit `genres` and `certification`) in parallel via [fetchMeta].
     * Interleaves candidates across media types (movies & TV series) so both are evaluated.
     */
    suspend fun filterKidsSearchResults(
        candidates: List<StremioMetaPreview>,
        maxEnrichCount: Int = 20,
        fetchMeta: suspend (type: String, id: String) -> StremioMetaDetail?
    ): List<StremioMetaPreview> = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope emptyList()

        val byType = candidates.groupBy { it.type }.values.toList()
        val maxBucket = byType.maxOfOrNull { it.size } ?: 0
        val interleaved = buildList(candidates.size) {
            for (i in 0 until maxBucket) {
                for (bucket in byType) {
                    if (i < bucket.size) add(bucket[i])
                }
            }
        }

        val directSafe = mutableListOf<StremioMetaPreview>()
        val toEnrich = mutableListOf<StremioMetaPreview>()

        for (item in interleaved) {
            if (item.genres.isNotEmpty()) {
                if (isKidFriendlyMedia(item)) {
                    directSafe.add(item)
                }
            } else if (needsMetadataCheckForKids(item) && toEnrich.size < maxEnrichCount) {
                toEnrich.add(item)
            }
        }

        if (toEnrich.isEmpty()) {
            return@coroutineScope directSafe.distinctBy { "${it.type}:${it.id}" }
        }

        val enrichedSafe = toEnrich.map { preview ->
            async {
                val detail = runCatching { fetchMeta(preview.type, preview.id) }.getOrNull()
                    ?: return@async null
                if (!isKidFriendlyDetail(detail)) return@async null
                preview.copy(
                    poster = preview.poster?.takeIf { it.isNotBlank() } ?: detail.poster,
                    background = preview.background?.takeIf { it.isNotBlank() } ?: detail.background,
                    description = preview.description?.takeIf { it.isNotBlank() } ?: detail.description,
                    releaseInfo = preview.releaseInfo?.takeIf { it.isNotBlank() } ?: detail.releaseInfo,
                    imdbRating = preview.imdbRating?.takeIf { it.isNotBlank() } ?: detail.imdbRating,
                    genres = detail.genres,
                    certification = detail.certification ?: preview.certification,
                    ageRating = detail.ageRating ?: preview.ageRating
                )
            }
        }.awaitAll().filterNotNull()

        (directSafe + enrichedSafe).distinctBy { "${it.type}:${it.id}" }
    }

    private fun evaluateMedia(
        name: String,
        description: String?,
        genres: List<String>,
        certification: String?,
        fromExplicitFamilyCatalog: Boolean,
        fromDedicatedKidsCatalog: Boolean = false
    ): Boolean {
        val cert = certification?.trim()?.lowercase().orEmpty()
        if (cert.isNotEmpty() && cert in blockedCertifications) {
            return false
        }

        if (blockedTitlePattern.containsMatchIn(name)) {
            return false
        }

        val desc = description.orEmpty()
        if (desc.isNotBlank() && matureDescriptionPattern.containsMatchIn(desc)) {
            return false
        }

        val rawGenres = genres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        // Split TMDB compound TV genres like "Action & Adventure" or "Sci-Fi & Fantasy"
        val normalizedGenres = rawGenres.flatMap { token ->
            if (token.contains("&") || token.contains("/")) {
                listOf(token) + token.split("&", "/").map { it.trim() }.filter { it.isNotEmpty() }
            } else {
                listOf(token)
            }
        }.distinct()

        if (normalizedGenres.any { it in alwaysBlockedGenres }) {
            return false
        }

        val hasFamilyOrKids = normalizedGenres.any { it in positiveKidsGenres }
        val hasAnimation = normalizedGenres.any { it == "animation" || it == "animated" }
        val hasKidSafeCert = cert.isNotEmpty() && cert in kidSafeCertifications
        val hasLightGenre = normalizedGenres.any {
            it in setOf("comedy", "adventure", "fantasy", "musical", "music", "short")
        }

        if (!hasFamilyOrKids && !hasKidSafeCert && desc.isNotBlank() && violentDescriptionPattern.containsMatchIn(desc)) {
            return false
        }

        if (hasKidSafeCert) {
            return true
        }

        if (hasFamilyOrKids) {
            // Allow Family/Kids titles even with light adventure/drama/comedy;
            // only reject Crime when paired with neither Animation nor Comedy.
            val hasCrime = normalizedGenres.contains("crime")
            if (hasCrime && !hasAnimation && !normalizedGenres.contains("comedy")) {
                return false
            }
            return true
        }

        // Dedicated/explicit Kids catalogs must STILL prove each title is genuinely kid-friendly
        // (via Kids/Family genre, kid-safe certification, or pure kid-safe Animation) so that
        // misconfigured external catalogs returning adult shows (e.g., Drama, Crime, Reality,
        // Action/Sci-Fi, or adult Comedy) can NEVER leak into Kids Mode.
        if (hasAnimation) {
            val hasMatureCompanion = normalizedGenres.any { it in matureOnlyGenresWithoutFamily }
            if (hasMatureCompanion) return false
            if (hasLightGenre) return true
            // Allow solo "Animation" (e.g., animated kids movie with only ["Animation"])
            // when coming from a dedicated Kids catalog.
            return fromDedicatedKidsCatalog && normalizedGenres.all { it == "animation" || it == "animated" }
        }

        // Only allow completely untagged items (no genres returned at all) when from an explicit
        // Family/Kids catalog and after passing certification, blocked-title, and description checks.
        if (fromExplicitFamilyCatalog && normalizedGenres.isEmpty()) {
            return true
        }

        return false
    }

    fun isKidFriendlyChannel(channel: IptvChannel): Boolean {
        return evaluateChannelText(
            name = channel.name,
            groupTitle = channel.groupTitle,
            nowPlaying = channel.nowPlayingTitle
        )
    }

    fun isKidFriendlyFavorite(favorite: IptvFavorite): Boolean {
        return evaluateChannelText(
            name = favorite.channelName,
            groupTitle = favorite.groupTitle,
            nowPlaying = ""
        )
    }

    private fun evaluateChannelText(
        name: String,
        groupTitle: String,
        nowPlaying: String
    ): Boolean {
        val combined = "$groupTitle $name $nowPlaying"
        if (blockedChannelPattern.containsMatchIn(combined)) {
            return false
        }
        return positiveKidsChannelPattern.containsMatchIn("$groupTitle $name")
    }

    fun filterIptvCatalog(data: IptvCatalogData): IptvCatalogData {
        val kidsChannels = data.channels.filter { isKidFriendlyChannel(it) }
        val allowedGroups = kidsChannels.map { it.groupTitle }.toSet()
        val kidsCategories = data.categories.filter { allowedGroups.contains(it.name) }
        return data.copy(
            categories = kidsCategories,
            channels = kidsChannels
        )
    }
}
