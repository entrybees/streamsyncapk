package com.example.data.remote

import android.util.Xml
import com.example.data.model.IptvCategory
import com.example.data.model.IptvChannel
import com.example.data.model.IptvProgram
import com.example.data.model.IptvSource
import com.example.livetv.data.XtreamLiveRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

data class IptvSourceLoadResult(
    val categories: List<IptvCategory>,
    val channels: List<IptvChannel>
)

class IptvClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
    val blackoutManager: BlackoutBackendManager = BlackoutBackendManager(httpClient)
) {
    suspend fun loadSource(source: IptvSource): Result<IptvSourceLoadResult> =
        withContext(Dispatchers.IO) {
            try {
                when {
                    source.isBlackout -> blackoutManager.loadSource(source)
                    source.sourceType == "m3u" -> loadM3u(source)
                    else -> loadXtream(source)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun loadXtream(source: IptvSource): Result<IptvSourceLoadResult> {
        val rawBaseUrl = normalizeBaseUrl(source.serverUrl)
        val rawUser = source.username.trim()
        val rawPass = source.password.trim()
        val user = URLEncoder.encode(rawUser, "UTF-8")
        val pass = URLEncoder.encode(rawPass, "UTF-8")

        val resolvedBaseUrl = resolveXtreamBaseUrl(rawBaseUrl, rawUser, rawPass).getOrElse { err ->
            return Result.failure(err)
        }

        val xtreamRepo = XtreamLiveRepository(
            serverUrl = resolvedBaseUrl,
            username = rawUser,
            password = rawPass,
            http = httpClient
        )

        val categoriesMap = mutableMapOf<String, String>()
        val categories = mutableListOf<IptvCategory>()

        val repoCategories = runCatching { xtreamRepo.categories() }.getOrDefault(emptyList())
        for (cat in repoCategories) {
            val id = cat.id.trim()
            val name = cat.name.trim().ifBlank { "General" }
            if (id.isNotBlank()) {
                categoriesMap[id] = name
                categories.add(IptvCategory(id = id, name = name))
            }
        }

        val repoChannels = try {
            xtreamRepo.channels()
        } catch (e: Exception) {
            return Result.failure(
                IllegalStateException(e.localizedMessage ?: "Xtream login failed or invalid server response.", e)
            )
        }

        val effectiveEpgUrl = source.epgUrl.trim().ifBlank {
            "$resolvedBaseUrl/xmltv.php?username=$user&password=$pass"
        }
        val epgMap = runCatching { loadXmltvSchedule(effectiveEpgUrl) }.getOrDefault(emptyMap())

        val nowMs = System.currentTimeMillis()
        val channels = mutableListOf<IptvChannel>()
        for ((idx, liveCh) in repoChannels.withIndex()) {
            val streamId = liveCh.id.trim()
            if (streamId.isBlank() || streamId == "0") continue
            val name = liveCh.name.trim().ifBlank { "Channel $streamId" }
            val catId = liveCh.categoryId.orEmpty().trim()
            val groupTitle = categoriesMap[catId] ?: "Live TV"
            val logo = liveCh.iconUrl.orEmpty()
            val liveUrls = xtreamRepo.liveUrls(liveCh)
            val primaryUrl = liveUrls.firstOrNull().orEmpty()
            val fallbackUrl = liveUrls.getOrNull(1).orEmpty()
            val channelPrograms = epgMap[streamId]
                ?: epgMap[name]
                ?: emptyList()
            val nowProg = channelPrograms.firstOrNull { it.startTimeMs <= nowMs && it.endTimeMs > nowMs }
                ?: channelPrograms.firstOrNull()
            val nextProg = nowProg?.let { cur ->
                channelPrograms.firstOrNull { it.startTimeMs >= cur.endTimeMs }
            } ?: channelPrograms.getOrNull(1)

            channels.add(
                IptvChannel(
                    channelKey = "${source.id}_$streamId",
                    sourceId = source.id,
                    sourceName = source.name,
                    name = name,
                    streamUrl = primaryUrl,
                    logoUrl = logo,
                    groupTitle = groupTitle,
                    epgChannelId = streamId,
                    nowPlayingTitle = nowProg?.title.orEmpty(),
                    nextPlayingTitle = nextProg?.title.orEmpty(),
                    channelNumber = idx + 1,
                    nowPlayingDescription = nowProg?.description.orEmpty(),
                    nowStartMs = nowProg?.startTimeMs ?: 0L,
                    nowEndMs = nowProg?.endTimeMs ?: 0L,
                    programs = channelPrograms,
                    fallbackStreamUrl = fallbackUrl
                )
            )
        }

        if (categories.isEmpty() && channels.isNotEmpty()) {
            channels.map { it.groupTitle }.distinct().forEach { group ->
                categories.add(IptvCategory(id = group, name = group))
            }
        }

        return Result.success(IptvSourceLoadResult(categories = categories, channels = channels))
    }

    /**
     * Checks if [baseUrl] is a direct Xtream Codes server (`player_api.php`).
     * If `player_api.php` returns 404, attempts Portal Hub resolution (discovering services from the
     * portal config and posting credentials to `/api/svc/login` to obtain the real Xtream `base` URL).
     */
    private fun resolveXtreamBaseUrl(baseUrl: String, username: String, password: String): Result<String> {
        val userEnc = URLEncoder.encode(username, "UTF-8")
        val passEnc = URLEncoder.encode(password, "UTF-8")
        val directUrl = "$baseUrl/player_api.php?username=$userEnc&password=$passEnc"

        val directProbe = executeGetWithStatus(directUrl)
        if (directProbe.code in 200..299 && directProbe.body.trimStart().startsWith("{")) {
            val authObj = runCatching { JSONObject(directProbe.body).optJSONObject("user_info") }.getOrNull()
            if (authObj != null && authObj.optString("auth") == "0") {
                return Result.failure(IllegalStateException("Username or password is incorrect, or account expired."))
            }
            return Result.success(baseUrl)
        }

        if (directProbe.code != 404) {
            return Result.failure(IllegalStateException("HTTP ${directProbe.code} from IPTV server"))
        }

        // Portal Hub fallback: discover service definitions on the portal host
        val services = discoverPortalServices(baseUrl)
        var lastError: String? = null

        for (svc in services) {
            if (svc.directSrv.startsWith("http://", ignoreCase = true) ||
                svc.directSrv.startsWith("https://", ignoreCase = true)
            ) {
                val candidate = svc.directSrv.trimEnd('/')
                val probe = executeGetWithStatus("$candidate/player_api.php?username=$userEnc&password=$passEnc")
                if (probe.code in 200..299 && isAuthorizedXtreamResponse(probe.body)) {
                    return Result.success(candidate)
                }
            } else {
                val loginResult = loginViaPortalHub(baseUrl, svc.id, username, password)
                if (loginResult.resolvedBase != null) {
                    return Result.success(loginResult.resolvedBase)
                }
                if (!loginResult.errorMessage.isNullOrBlank()) {
                    lastError = loginResult.errorMessage
                }
            }
        }

        // Fallback attempt if portal didn't expose a public services list at standard paths
        if (services.isEmpty()) {
            val directHub = loginViaPortalHub(baseUrl, "", username, password)
            if (directHub.resolvedBase != null) {
                return Result.success(directHub.resolvedBase)
            }
            if (!directHub.errorMessage.isNullOrBlank()) {
                lastError = directHub.errorMessage
            }
        }

        return Result.failure(
            IllegalStateException(
                lastError ?: "Portal returned 404 for player_api.php and no matching IPTV service could be resolved."
            )
        )
    }

    private data class PortalServiceDef(val id: String, val directSrv: String)
    private data class PortalLoginResult(val resolvedBase: String?, val errorMessage: String?)
    private data class HttpStatusBody(val code: Int, val body: String)

    private fun discoverPortalServices(portalBaseUrl: String): List<PortalServiceDef> {
        val candidatePaths = listOf(
            "/api/brand",
            "/api/config",
            "/api/bootstrap",
            "/api/boot",
            "/api/init",
            "/api/app",
            "/api/services",
            "/brand.json",
            "/config.json"
        )
        for (path in candidatePaths) {
            val res = runCatching { executeGetWithStatus("$portalBaseUrl$path") }.getOrNull() ?: continue
            if (res.code !in 200..299 || res.body.isBlank()) continue
            val parsed = parsePortalServicesJson(res.body)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    private fun loginViaPortalHub(
        portalBaseUrl: String,
        serviceId: String,
        username: String,
        password: String
    ): PortalLoginResult {
        val payload = JSONObject()
            .put("svc", serviceId)
            .put("u", username)
            .put("p", password)
            .toString()
        val res = runCatching { executePostJson("$portalBaseUrl/api/svc/login", payload) }.getOrNull()
            ?: return PortalLoginResult(null, null)
        if (res.body.isBlank()) {
            return PortalLoginResult(null, if (res.code >= 400) "HTTP ${res.code} from portal login" else null)
        }
        return runCatching {
            val json = JSONObject(res.body)
            val err = json.optString("error")
            when (err) {
                "wrong" -> PortalLoginResult(null, "Username or password is incorrect, or the account has expired.")
                "busy" -> PortalLoginResult(null, "Too many login attempts. Wait a few minutes and try again.")
                "" -> {
                    val base = json.optString("base").trim().trimEnd('/')
                    if (base.startsWith("http://", ignoreCase = true) || base.startsWith("https://", ignoreCase = true)) {
                        PortalLoginResult(base, null)
                    } else {
                        PortalLoginResult(null, null)
                    }
                }
                else -> PortalLoginResult(null, err)
            }
        }.getOrDefault(PortalLoginResult(null, null))
    }

    private fun isAuthorizedXtreamResponse(body: String): Boolean {
        return runCatching {
            val obj = JSONObject(body)
            val userInfo = obj.optJSONObject("user_info") ?: return@runCatching false
            userInfo.optString("auth") == "1"
        }.getOrDefault(false)
    }

    private fun parseJsonObjectList(raw: String): List<JSONObject> {
        val trimmed = raw.trimStart()
        val list = mutableListOf<JSONObject>()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let(list::add)
            }
        } else if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                obj.optJSONObject(key)?.let(list::add)
            }
        }
        return list
    }

    private fun parsePortalServicesJson(raw: String): List<PortalServiceDef> {
        return runCatching {
            val trimmed = raw.trimStart()
            val arr = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val root = JSONObject(trimmed)
                    root.optJSONArray("services")
                        ?: root.optJSONObject("brand")?.optJSONArray("services")
                        ?: root.optJSONObject("data")?.optJSONArray("services")
                }
                else -> null
            } ?: return emptyList()

            val result = mutableListOf<PortalServiceDef>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("id").ifBlank { item.optString("svc") }
                val srv = item.optString("srv").ifBlank { item.optString("url") }
                if (id.isNotBlank() || srv.isNotBlank()) {
                    result.add(PortalServiceDef(id = id, directSrv = srv))
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun loadM3u(source: IptvSource): Result<IptvSourceLoadResult> {
        val m3uUrl = normalizeStreamOrPlaylistUrl(source.m3uUrl)
        val content = executeGet(m3uUrl)
            ?: return Result.failure(IllegalStateException("Empty M3U playlist response."))

        val epgMap = if (source.epgUrl.isNotBlank()) {
            runCatching { loadXmltvSchedule(source.epgUrl) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val nowMs = System.currentTimeMillis()
        val channels = mutableListOf<IptvChannel>()
        val groups = linkedSetOf<String>()
        var pendingName = ""
        var pendingLogo = ""
        var pendingGroup = "Live TV"
        var pendingEpgId = ""
        var pendingChNo = 0
        var index = 0

        BufferedReader(StringReader(content)).use { reader ->
            var line: String? = reader.readLine()
            while (line != null) {
                val trimmed = line.trim()
                if (trimmed.startsWith("#EXTINF:", ignoreCase = true)) {
                    pendingLogo = extractAttr(trimmed, "tvg-logo")
                    pendingGroup = extractAttr(trimmed, "group-title").ifBlank { "Live TV" }
                    pendingEpgId = extractAttr(trimmed, "tvg-id")
                    pendingChNo = extractAttr(trimmed, "tvg-chno").toIntOrNull() ?: 0
                    val commaIdx = trimmed.lastIndexOf(',')
                    pendingName = if (commaIdx >= 0 && commaIdx + 1 < trimmed.length) {
                        trimmed.substring(commaIdx + 1).trim()
                    } else {
                        extractAttr(trimmed, "tvg-name").ifBlank { "Channel ${index + 1}" }
                    }
                } else if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                    index++
                    val channelName = pendingName.ifBlank { "Channel $index" }
                    val group = pendingGroup.ifBlank { "Live TV" }
                    groups.add(group)
                    val programs = epgMap[pendingEpgId].orEmpty()
                    val nowProg = programs.firstOrNull { it.startTimeMs <= nowMs && it.endTimeMs > nowMs }
                        ?: programs.firstOrNull()
                    val nextProg = nowProg?.let { cur ->
                        programs.firstOrNull { it.startTimeMs >= cur.endTimeMs }
                    } ?: programs.getOrNull(1)
                    channels.add(
                        IptvChannel(
                            channelKey = "${source.id}_${index}_${channelName.hashCode().toUInt()}",
                            sourceId = source.id,
                            sourceName = source.name,
                            name = channelName,
                            streamUrl = trimmed,
                            logoUrl = pendingLogo,
                            groupTitle = group,
                            epgChannelId = pendingEpgId,
                            nowPlayingTitle = nowProg?.title.orEmpty(),
                            nextPlayingTitle = nextProg?.title.orEmpty(),
                            channelNumber = if (pendingChNo > 0) pendingChNo else index,
                            nowPlayingDescription = nowProg?.description.orEmpty(),
                            nowStartMs = nowProg?.startTimeMs ?: 0L,
                            nowEndMs = nowProg?.endTimeMs ?: 0L,
                            programs = programs
                        )
                    )
                    pendingName = ""
                    pendingLogo = ""
                    pendingGroup = "Live TV"
                    pendingEpgId = ""
                    pendingChNo = 0
                }
                line = reader.readLine()
            }
        }

        val categories = groups.map { IptvCategory(id = it, name = it) }
        return Result.success(IptvSourceLoadResult(categories = categories, channels = channels))
    }

    /**
     * Stream-parses an XMLTV EPG feed directly from the HTTP response reader to avoid OOM on large guides,
     * keeping up to 16 programmes per channel within a 14-hour window around "now" for the TiviMate EPG Grid.
     */
    private fun loadXmltvSchedule(epgUrl: String): Map<String, List<IptvProgram>> {
        val request = Request.Builder()
            .url(normalizeStreamOrPlaylistUrl(epgUrl))
            .header("User-Agent", "StreamSync/1.0 Android")
            .build()

        val nowMs = System.currentTimeMillis()
        val windowStartMs = nowMs - 2 * 60 * 60 * 1000L
        val windowEndMs = nowMs + 12 * 60 * 60 * 1000L
        val result = mutableMapOf<String, MutableList<IptvProgram>>()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyMap()
            val body = response.body ?: return emptyMap()
            // Cap stream parsing to 20MB so huge provider XMLTV dumps stay snappy on TV boxes
            val contentLength = body.contentLength()
            if (contentLength > 20L * 1024L * 1024L) {
                return emptyMap()
            }
            val parser = Xml.newPullParser()
            parser.setInput(body.charStream())

            var eventType = parser.eventType
            var currentChannel = ""
            var currentStart = 0L
            var currentStop = 0L
            val titleBuilder = StringBuilder()
            val descBuilder = StringBuilder()
            var inProgramme = false
            var currentTag = ""

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.orEmpty()
                        if (currentTag == "programme") {
                            inProgramme = true
                            currentChannel = parser.getAttributeValue(null, "channel").orEmpty()
                            currentStart = parseXmltvTime(parser.getAttributeValue(null, "start"))
                            currentStop = parseXmltvTime(parser.getAttributeValue(null, "stop"))
                            titleBuilder.setLength(0)
                            descBuilder.setLength(0)
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inProgramme) {
                            when (currentTag) {
                                "title" -> titleBuilder.append(parser.text.orEmpty())
                                "desc" -> if (descBuilder.length < 320) descBuilder.append(parser.text.orEmpty())
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "programme" && inProgramme) {
                            inProgramme = false
                            val title = titleBuilder.toString().trim()
                            if (currentChannel.isNotBlank() &&
                                title.isNotBlank() &&
                                currentStop >= windowStartMs &&
                                currentStart <= windowEndMs
                            ) {
                                val list = result.getOrPut(currentChannel) { mutableListOf() }
                                if (list.size < 16) {
                                    list.add(
                                        IptvProgram(
                                            title = title,
                                            startTimeMs = currentStart,
                                            endTimeMs = currentStop,
                                            description = descBuilder.toString().trim()
                                        )
                                    )
                                }
                            }
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        }

        result.values.forEach { programs ->
            programs.sortBy { it.startTimeMs }
        }
        return result
    }

    private fun parseXmltvTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val clean = raw.trim()
        val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                val parsed = sdf.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun extractAttr(line: String, attrName: String): String {
        val regex = Regex("""$attrName\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "StreamSync/1.0 Android")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} from IPTV server")
            }
            return response.body?.string()
        }
    }

    private fun executeGetWithStatus(url: String): HttpStatusBody {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "StreamSync/1.0 Android")
            .build()
        httpClient.newCall(request).execute().use { response ->
            return HttpStatusBody(
                code = response.code,
                body = response.body?.string().orEmpty()
            )
        }
    }

    private fun executePostJson(url: String, jsonBody: String): HttpStatusBody {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "StreamSync/1.0 Android")
            .post(jsonBody.toRequestBody(mediaType))
            .build()
        httpClient.newCall(request).execute().use { response ->
            return HttpStatusBody(
                code = response.code,
                body = response.body?.string().orEmpty()
            )
        }
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun normalizeStreamOrPlaylistUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }
}
