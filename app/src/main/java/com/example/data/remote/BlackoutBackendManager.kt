package com.example.data.remote

import com.example.data.model.IptvCategory
import com.example.data.model.IptvChannel
import com.example.data.model.IptvProgram
import com.example.data.model.IptvSource
import com.example.livetv.backend.BlackoutGuideRepository
import com.example.livetv.backend.BlackoutServiceSession
import com.example.livetv.backend.BlackoutTransport
import com.example.livetv.backend.GuideProgram
import com.example.livetv.data.XtreamLiveRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class BlackoutServiceInfo(
    val id: String,
    val name: String,
    val directServerUrl: String = "",
    val hasGuideFix: Boolean = false
)

enum class BlackoutAuthPhase {
    IDLE,
    CONNECTING,
    AUTHENTICATED,
    SESSION_EXPIRED,
    INVALID_CREDENTIALS,
    ERROR
}

data class BlackoutSourceStatus(
    val sourceId: String,
    val serviceId: String = "",
    val serviceName: String = "",
    val phase: BlackoutAuthPhase = BlackoutAuthPhase.IDLE,
    val message: String = "",
    val hasGuideFix: Boolean = false,
    val channelCount: Int = 0
)

class BlackoutBackendException(
    val phase: BlackoutAuthPhase,
    override val message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

/**
 * Coordinates authorized Blackout backend sessions, service discovery, Xtream channel loading,
 * and BlackoutGuideRepository EPG lookups.
 *
 * Security invariants:
 * - No hardcoded backend URLs, credentials, encryption keys, or passes.
 * - Backend-issued passes are held strictly in memory via [BlackoutServiceSession].
 */
class BlackoutBackendManager(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    private data class ActiveSessionContext(
        val configSignature: String,
        val backendBaseUrl: String,
        val transport: BlackoutTransport,
        val session: BlackoutServiceSession,
        val guideRepository: BlackoutGuideRepository,
        val serviceInfo: BlackoutServiceInfo,
        val resolvedXtreamBaseUrl: String
    )

    private data class CachedGuideEntry(
        val programs: List<IptvProgram>,
        val fetchedAtMs: Long
    )

    private val activeContexts = ConcurrentHashMap<String, ActiveSessionContext>()
    private val guideCache = ConcurrentHashMap<String, CachedGuideEntry>()

    private val _sourceStatuses = MutableStateFlow<Map<String, BlackoutSourceStatus>>(emptyMap())
    val sourceStatuses: StateFlow<Map<String, BlackoutSourceStatus>> = _sourceStatuses.asStateFlow()

    /** Fetch available services from the user-supplied Blackout backend via `/api/brand?v=3`. */
    suspend fun discoverServices(rawBackendUrl: String): Result<List<BlackoutServiceInfo>> =
        withContext(Dispatchers.IO) {
            try {
                val baseUrl = normalizeAndValidateBackendUrl(rawBackendUrl).getOrThrow()
                val transport = BlackoutTransport(baseUrl = baseUrl, http = httpClient)
                val brand = transport.bootstrap()
                val services = parseBrandServices(brand)
                if (services.isEmpty()) {
                    Result.failure(
                        BlackoutBackendException(
                            phase = BlackoutAuthPhase.ERROR,
                            message = "Connected to backend, but no services were returned in brand config."
                        )
                    )
                } else {
                    Result.success(services)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(classifyException(e))
            }
        }

    /** Verify Blackout backend bootstrap + encrypted `op=pass` authorization without persisting tokens. */
    suspend fun verifyLogin(
        rawBackendUrl: String,
        serviceId: String,
        username: String,
        password: String
    ): Result<BlackoutServiceInfo> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = normalizeAndValidateBackendUrl(rawBackendUrl).getOrThrow()
            val cleanServiceId = serviceId.trim()
            val cleanUser = username.trim()
            val cleanPass = password.trim()
            require(cleanServiceId.isNotEmpty()) { "Service ID is required." }
            require(cleanUser.isNotEmpty() && cleanPass.isNotEmpty()) { "Username and password are required." }

            val transport = BlackoutTransport(baseUrl = baseUrl, http = httpClient)
            val brand = transport.bootstrap()
            val services = parseBrandServices(brand)
            val matchedService = resolveServiceInfo(services, cleanServiceId)
            val session = BlackoutServiceSession(transport)
            try {
                try {
                    session.authenticate(cleanServiceId, cleanUser, cleanPass)
                } catch (e: Exception) {
                    throw classifyAuthFailure(e)
                }
                Result.success(matchedService)
            } finally {
                session.clear()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(classifyException(e))
        }
    }

    /**
     * Authenticates (or reuses an active in-memory session for) a Blackout [IptvSource],
     * resolves its Xtream live endpoint, loads channels via [XtreamLiveRepository],
     * and prefetches initial EPG entries via [BlackoutGuideRepository].
     */
    suspend fun loadSource(
        source: IptvSource,
        forceReauth: Boolean = false
    ): Result<IptvSourceLoadResult> = withContext(Dispatchers.IO) {
        val cleanServiceId = source.serviceId.trim()
        val cleanUser = source.username.trim()
        val cleanPass = source.password.trim()
        if (cleanServiceId.isEmpty()) {
            val err = BlackoutBackendException(
                phase = BlackoutAuthPhase.ERROR,
                message = "Missing Blackout Service ID. Edit this source and choose a service."
            )
            updateStatus(source.id, cleanServiceId, "", BlackoutAuthPhase.ERROR, err.message)
            return@withContext Result.failure(err)
        }
        if (cleanUser.isEmpty() || cleanPass.isEmpty()) {
            val err = BlackoutBackendException(
                phase = BlackoutAuthPhase.INVALID_CREDENTIALS,
                message = "Username and password are required for Blackout login."
            )
            updateStatus(source.id, cleanServiceId, "", BlackoutAuthPhase.INVALID_CREDENTIALS, err.message)
            return@withContext Result.failure(err)
        }

        val baseUrl = normalizeAndValidateBackendUrl(source.serverUrl).getOrElse { err ->
            val msg = err.localizedMessage ?: "Invalid Blackout backend URL."
            updateStatus(source.id, cleanServiceId, "", BlackoutAuthPhase.ERROR, msg)
            return@withContext Result.failure(BlackoutBackendException(BlackoutAuthPhase.ERROR, msg, err))
        }

        updateStatus(source.id, cleanServiceId, "", BlackoutAuthPhase.CONNECTING, "Authorizing with Blackout backend…")

        try {
            val ctx = getOrEstablishSession(
                source = source,
                backendBaseUrl = baseUrl,
                serviceId = cleanServiceId,
                username = cleanUser,
                password = cleanPass,
                forceReauth = forceReauth
            )

            // Connect the authorized Blackout service to the existing XtreamLiveRepository
            val xtreamRepo = XtreamLiveRepository(
                serverUrl = ctx.resolvedXtreamBaseUrl,
                username = cleanUser,
                password = cleanPass,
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
                val classified = classifyException(e)
                updateStatus(
                    sourceId = source.id,
                    serviceId = cleanServiceId,
                    serviceName = ctx.serviceInfo.name,
                    phase = classified.phase,
                    message = classified.message,
                    hasGuideFix = ctx.serviceInfo.hasGuideFix
                )
                return@withContext Result.failure(classified)
            }

            // Prefetch Blackout guide data for an initial batch of channels without blocking on failures
            val prefetchedGuides = prefetchInitialGuides(
                source = source,
                context = ctx,
                channels = repoChannels.take(INITIAL_EPG_PREFETCH_COUNT)
            )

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

                val channelPrograms = prefetchedGuides[streamId].orEmpty()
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

            updateStatus(
                sourceId = source.id,
                serviceId = cleanServiceId,
                serviceName = ctx.serviceInfo.name,
                phase = BlackoutAuthPhase.AUTHENTICATED,
                message = "Authorized • ${channels.size} channels",
                hasGuideFix = ctx.serviceInfo.hasGuideFix,
                channelCount = channels.size
            )

            Result.success(IptvSourceLoadResult(categories = categories, channels = channels))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val classified = classifyException(e)
            if (classified.phase == BlackoutAuthPhase.INVALID_CREDENTIALS ||
                classified.phase == BlackoutAuthPhase.SESSION_EXPIRED
            ) {
                activeContexts.remove(source.id)?.session?.clear()
            }
            updateStatus(source.id, cleanServiceId, "", classified.phase, classified.message)
            Result.failure(classified)
        }
    }

    /**
     * Loads EPG programs for a specific Blackout channel using [BlackoutGuideRepository].
     * Automatically attempts a single re-authentication if the backend session expired.
     * Returns an empty list cleanly if no guide data exists for that channel.
     */
    suspend fun loadChannelGuide(
        source: IptvSource,
        streamId: String,
        channelName: String,
        limit: Int = DEFAULT_EPG_LIMIT,
        forceRefresh: Boolean = false
    ): Result<List<IptvProgram>> = withContext(Dispatchers.IO) {
        if (!source.isBlackout || streamId.isBlank()) {
            return@withContext Result.success(emptyList())
        }
        val cacheKey = "${source.id}:$streamId"
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = guideCache[cacheKey]
            if (cached != null) {
                val ttl = if (cached.programs.isEmpty()) EMPTY_EPG_CACHE_TTL_MS else EPG_CACHE_TTL_MS
                if (nowMs - cached.fetchedAtMs < ttl) {
                    return@withContext Result.success(cached.programs)
                }
            }
        }

        val cleanServiceId = source.serviceId.trim()
        val cleanUser = source.username.trim()
        val cleanPass = source.password.trim()
        val baseUrl = normalizeAndValidateBackendUrl(source.serverUrl).getOrElse { err ->
            return@withContext Result.failure(classifyException(err))
        }

        try {
            val ctx = getOrEstablishSession(
                source = source,
                backendBaseUrl = baseUrl,
                serviceId = cleanServiceId,
                username = cleanUser,
                password = cleanPass,
                forceReauth = false
            )
            val programs = fetchGuideWithSessionRetry(
                source = source,
                initialContext = ctx,
                streamId = streamId,
                channelName = channelName,
                limit = limit
            )
            guideCache[cacheKey] = CachedGuideEntry(programs, System.currentTimeMillis())
            Result.success(programs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val classified = classifyException(e)
            if (classified.phase == BlackoutAuthPhase.SESSION_EXPIRED ||
                classified.phase == BlackoutAuthPhase.INVALID_CREDENTIALS
            ) {
                updateStatus(source.id, cleanServiceId, "", classified.phase, classified.message)
            }
            Result.failure(classified)
        }
    }

    fun isSessionActive(sourceId: String): Boolean =
        activeContexts[sourceId]?.session?.isAuthenticated == true

    fun clearSession(sourceId: String) {
        activeContexts.remove(sourceId)?.session?.clear()
        guideCache.keys.removeIf { it.startsWith("$sourceId:") }
        _sourceStatuses.update { current ->
            val prev = current[sourceId]
            if (prev == null) current
            else current + (
                sourceId to prev.copy(
                    phase = BlackoutAuthPhase.IDLE,
                    message = "Session signed out"
                )
            )
        }
    }

    fun clearAllSessions() {
        activeContexts.values.forEach { it.session.clear() }
        activeContexts.clear()
        guideCache.clear()
        _sourceStatuses.value = emptyMap()
    }

    private suspend fun prefetchInitialGuides(
        source: IptvSource,
        context: ActiveSessionContext,
        channels: List<com.example.livetv.data.LiveChannel>
    ): Map<String, List<IptvProgram>> = coroutineScope {
        if (channels.isEmpty()) return@coroutineScope emptyMap()
        val results = channels.map { ch ->
            async(Dispatchers.IO) {
                val programs = runCatching {
                    fetchGuideOnce(context, source, ch.id.trim(), ch.name.trim(), DEFAULT_EPG_LIMIT)
                }.getOrDefault(emptyList())
                val cacheKey = "${source.id}:${ch.id.trim()}"
                guideCache[cacheKey] = CachedGuideEntry(programs, System.currentTimeMillis())
                ch.id.trim() to programs
            }
        }.awaitAll()
        results.toMap()
    }

    private fun fetchGuideWithSessionRetry(
        source: IptvSource,
        initialContext: ActiveSessionContext,
        streamId: String,
        channelName: String,
        limit: Int
    ): List<IptvProgram> {
        return try {
            fetchGuideOnce(initialContext, source, streamId, channelName, limit)
        } catch (e: Exception) {
            if (!isSessionAuthError(e)) throw e
            // Session expired — clear and re-authenticate once
            activeContexts.remove(source.id)?.session?.clear()
            val refreshed = getOrEstablishSession(
                source = source,
                backendBaseUrl = initialContext.backendBaseUrl,
                serviceId = source.serviceId.trim(),
                username = source.username.trim(),
                password = source.password.trim(),
                forceReauth = true
            )
            try {
                fetchGuideOnce(refreshed, source, streamId, channelName, limit)
            } catch (retryErr: Exception) {
                if (isSessionAuthError(retryErr)) {
                    activeContexts.remove(source.id)?.session?.clear()
                    throw BlackoutBackendException(
                        phase = BlackoutAuthPhase.SESSION_EXPIRED,
                        message = "Blackout session expired. Please reconnect or check your login.",
                        cause = retryErr
                    )
                }
                throw retryErr
            }
        }
    }

    private fun fetchGuideOnce(
        ctx: ActiveSessionContext,
        source: IptvSource,
        streamId: String,
        channelName: String,
        limit: Int
    ): List<IptvProgram> {
        val pass = ctx.session.requireServicePass()
        val corrected: List<GuideProgram>? = ctx.guideRepository.getCorrectedGuide(
            serviceId = ctx.serviceInfo.id,
            username = source.username.trim(),
            password = source.password.trim(),
            streamId = streamId,
            limit = limit,
            servicePass = pass,
            serviceHasGuideFix = ctx.serviceInfo.hasGuideFix
        )
        val rawPrograms = when {
            !corrected.isNullOrEmpty() -> corrected
            channelName.isNotBlank() -> ctx.guideRepository.getNameMatchedGuide(
                channelName = channelName,
                limit = limit,
                servicePass = pass
            )
            else -> emptyList()
        }
        return rawPrograms.map { gp ->
            IptvProgram(
                title = gp.title,
                startTimeMs = gp.startMillis,
                endTimeMs = gp.endMillis,
                description = gp.description
            )
        }
    }

    private fun getOrEstablishSession(
        source: IptvSource,
        backendBaseUrl: String,
        serviceId: String,
        username: String,
        password: String,
        forceReauth: Boolean
    ): ActiveSessionContext {
        val sig = "$backendBaseUrl|$serviceId|$username|${password.hashCode()}"
        val existing = activeContexts[source.id]
        if (!forceReauth && existing != null && existing.configSignature == sig && existing.session.isAuthenticated) {
            return existing
        }

        existing?.session?.clear()
        val transport = BlackoutTransport(baseUrl = backendBaseUrl, http = httpClient)
        val brand = transport.bootstrap()
        val services = parseBrandServices(brand)
        val serviceInfo = resolveServiceInfo(services, serviceId)

        val session = BlackoutServiceSession(transport)
        try {
            session.authenticate(serviceInfo.id, username, password)
        } catch (e: Exception) {
            session.clear()
            throw classifyAuthFailure(e)
        }

        val resolvedXtreamBase = resolveXtreamServerUrl(
            backendBaseUrl = backendBaseUrl,
            serviceInfo = serviceInfo,
            session = session,
            username = username,
            password = password
        )

        val ctx = ActiveSessionContext(
            configSignature = sig,
            backendBaseUrl = backendBaseUrl,
            transport = transport,
            session = session,
            guideRepository = BlackoutGuideRepository(transport),
            serviceInfo = serviceInfo,
            resolvedXtreamBaseUrl = resolvedXtreamBase
        )
        activeContexts[source.id] = ctx
        return ctx
    }

    private fun resolveXtreamServerUrl(
        backendBaseUrl: String,
        serviceInfo: BlackoutServiceInfo,
        session: BlackoutServiceSession,
        username: String,
        password: String
    ): String {
        if (serviceInfo.directServerUrl.startsWith("http://", ignoreCase = true) ||
            serviceInfo.directServerUrl.startsWith("https://", ignoreCase = true)
        ) {
            return serviceInfo.directServerUrl.trimEnd('/')
        }

        val loginBody = JSONObject()
            .put("svc", serviceInfo.id)
            .put("u", username)
            .put("p", password)
            .toString()

        // Prefer encrypted proxy through BlackoutServiceSession
        val proxyResponse = runCatching {
            session.authorizedRequest("POST", "/api/svc/login", loginBody)
        }
        proxyResponse.onSuccess { envelope ->
            val extracted = extractBaseUrlOrThrow(envelope)
            if (!extracted.isNullOrBlank()) return extracted
        }.onFailure { err ->
            if (err is BlackoutBackendException) throw err
            if (isSessionAuthError(err)) {
                throw BlackoutBackendException(
                    phase = BlackoutAuthPhase.SESSION_EXPIRED,
                    message = "Blackout authorization rejected. Please verify your credentials.",
                    cause = err
                )
            }
        }

        // Direct fallback to /api/svc/login on the same backend host if proxy did not return base URL
        val directRequest = Request.Builder()
            .url("${backendBaseUrl.trimEnd('/')}/api/svc/login")
            .post(loginBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(directRequest).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty()
            if (res.code == 401 || res.code == 403) {
                throw BlackoutBackendException(
                    phase = BlackoutAuthPhase.INVALID_CREDENTIALS,
                    message = "Invalid username or password for service ${serviceInfo.name}."
                )
            }
            if (bodyStr.isNotBlank()) {
                val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                if (json != null) {
                    val extracted = extractBaseUrlOrThrow(json)
                    if (!extracted.isNullOrBlank()) return extracted
                }
            }
        }

        throw BlackoutBackendException(
            phase = BlackoutAuthPhase.ERROR,
            message = "Authorized with Blackout, but could not resolve the live stream server for service '${serviceInfo.id}'."
        )
    }

    private fun extractBaseUrlOrThrow(json: JSONObject): String? {
        val inner = json.optString("body").takeIf { it.trimStart().startsWith("{") }
            ?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: json

        val status = json.optInt("status", 200)
        if (status == 401 || status == 403) {
            throw BlackoutBackendException(
                phase = BlackoutAuthPhase.SESSION_EXPIRED,
                message = "Blackout session expired or unauthorized (HTTP $status)."
            )
        }

        val err = inner.optString("error").trim().lowercase()
        when {
            err == "wrong" || err.contains("invalid") || err.contains("auth") -> {
                throw BlackoutBackendException(
                    phase = BlackoutAuthPhase.INVALID_CREDENTIALS,
                    message = "Invalid username or password, or account has expired."
                )
            }
            err == "expired" -> {
                throw BlackoutBackendException(
                    phase = BlackoutAuthPhase.SESSION_EXPIRED,
                    message = "Account or session has expired."
                )
            }
            err == "busy" -> {
                throw BlackoutBackendException(
                    phase = BlackoutAuthPhase.ERROR,
                    message = "Backend is rate-limiting login attempts. Wait a moment and retry."
                )
            }
            err.isNotBlank() -> {
                throw BlackoutBackendException(
                    phase = BlackoutAuthPhase.ERROR,
                    message = "Blackout backend error: $err"
                )
            }
        }

        val candidate = inner.optString("base")
            .ifBlank { inner.optString("srv") }
            .ifBlank { inner.optString("url") }
            .ifBlank { inner.optString("server_url") }
            .trim()
            .trimEnd('/')

        return if (candidate.startsWith("http://", ignoreCase = true) ||
            candidate.startsWith("https://", ignoreCase = true)
        ) {
            candidate
        } else {
            null
        }
    }

    private fun resolveServiceInfo(
        services: List<BlackoutServiceInfo>,
        requestedServiceId: String
    ): BlackoutServiceInfo {
        if (services.isEmpty()) {
            return BlackoutServiceInfo(id = requestedServiceId, name = requestedServiceId)
        }
        return services.firstOrNull { it.id.equals(requestedServiceId, ignoreCase = true) }
            ?: throw BlackoutBackendException(
                phase = BlackoutAuthPhase.ERROR,
                message = "Service '$requestedServiceId' was not found on this Blackout backend."
            )
    }

    private fun updateStatus(
        sourceId: String,
        serviceId: String,
        serviceName: String,
        phase: BlackoutAuthPhase,
        message: String,
        hasGuideFix: Boolean = false,
        channelCount: Int = 0
    ) {
        if (sourceId.isBlank()) return
        _sourceStatuses.update { current ->
            current + (
                sourceId to BlackoutSourceStatus(
                    sourceId = sourceId,
                    serviceId = serviceId,
                    serviceName = serviceName.ifBlank { serviceId },
                    phase = phase,
                    message = message,
                    hasGuideFix = hasGuideFix,
                    channelCount = channelCount
                )
            )
        }
    }

    private fun classifyAuthFailure(e: Exception): BlackoutBackendException {
        if (e is BlackoutBackendException) return e
        val msg = e.localizedMessage.orEmpty()
        return when {
            msg.contains("HTTP 401") || msg.contains("HTTP 403") ||
                msg.contains("service pass", ignoreCase = true) -> {
                BlackoutBackendException(
                    phase = BlackoutAuthPhase.INVALID_CREDENTIALS,
                    message = "Invalid Blackout credentials or unauthorized service.",
                    cause = e
                )
            }
            else -> classifyException(e)
        }
    }

    private fun classifyException(e: Throwable): BlackoutBackendException {
        if (e is BlackoutBackendException) return e
        val msg = e.localizedMessage.orEmpty()
        return when {
            msg.contains("not provisioned", ignoreCase = true) ->
                BlackoutBackendException(BlackoutAuthPhase.ERROR, "Blackout backend has not provisioned this app.", e)
            msg.contains("HTTP 401") || msg.contains("HTTP 403") ->
                BlackoutBackendException(BlackoutAuthPhase.SESSION_EXPIRED, "Blackout authorization failed ($msg).", e)
            msg.contains("did not contain xk", ignoreCase = true) ->
                BlackoutBackendException(BlackoutAuthPhase.ERROR, "Server did not return a valid Blackout bootstrap key.", e)
            else ->
                BlackoutBackendException(BlackoutAuthPhase.ERROR, msg.ifBlank { "Unable to reach Blackout backend." }, e)
        }
    }

    private fun isSessionAuthError(e: Throwable): Boolean {
        val msg = e.localizedMessage.orEmpty()
        return msg.contains("HTTP 401") ||
            msg.contains("HTTP 403") ||
            msg.contains("Authenticate this service first", ignoreCase = true) ||
            msg.contains("expired", ignoreCase = true)
    }

    companion object {
        private const val INITIAL_EPG_PREFETCH_COUNT = 12
        private const val DEFAULT_EPG_LIMIT = 10
        private const val EPG_CACHE_TTL_MS = 30 * 60 * 1000L
        private const val EMPTY_EPG_CACHE_TTL_MS = 3 * 60 * 1000L

        fun normalizeAndValidateBackendUrl(rawUrl: String): Result<String> {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("Backend URL is required."))
            }
            val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
            return runCatching {
                val uri = URI(withScheme)
                val scheme = uri.scheme?.lowercase().orEmpty()
                require(scheme == "http" || scheme == "https") {
                    "Backend URL must start with http:// or https://"
                }
                require(!uri.host.isNullOrBlank()) {
                    "Backend URL must include a valid host."
                }
                withScheme.trimEnd('/')
            }
        }

        fun parseBrandServices(brand: JSONObject): List<BlackoutServiceInfo> {
            val arr: JSONArray = brand.optJSONArray("services")
                ?: brand.optJSONObject("brand")?.optJSONArray("services")
                ?: brand.optJSONObject("data")?.optJSONArray("services")
                ?: return emptyList()

            val result = mutableListOf<BlackoutServiceInfo>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                    .ifBlank { obj.optString("svc") }
                    .ifBlank { obj.optString("service_id") }
                    .trim()
                if (id.isBlank()) continue
                val name = obj.optString("name")
                    .ifBlank { obj.optString("label") }
                    .ifBlank { obj.optString("title") }
                    .ifBlank { id }
                    .trim()
                val directSrv = obj.optString("srv")
                    .ifBlank { obj.optString("url") }
                    .ifBlank { obj.optString("base") }
                    .trim()
                val guideFix = obj.optBoolean("guide_fix", false) ||
                    obj.optInt("guide_fix", 0) == 1 ||
                    obj.optBoolean("guideFix", false)
                result.add(
                    BlackoutServiceInfo(
                        id = id,
                        name = name,
                        directServerUrl = directSrv,
                        hasGuideFix = guideFix
                    )
                )
            }
            return result
        }
    }
}
