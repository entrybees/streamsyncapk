package com.example.ui.playback

import android.content.Context
import android.os.StatFs
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ceil
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

data class LiveTimeshiftUiState(
    val enabled: Boolean = false,
    val isActive: Boolean = false,
    val isBehindLive: Boolean = false,
    val behindLiveMs: Long = 0L,
    val bufferedDurationMs: Long = 0L,
    val playbackPositionInBufferMs: Long = 0L,
    val maxDurationMs: Long = 0L,
    val statusNote: String? = null
)

data class TimeshiftSnapshot(
    val isActive: Boolean,
    val bufferedDurationMs: Long,
    val bufferedBytes: Long,
    val maxDurationMs: Long,
    val maxBytes: Long,
    val segmentCount: Int,
    val mediaSequence: Long,
    val lastSegmentAddedAtMs: Long = 0L
)

/**
 * Single-connection local rolling disk Timeshift proxy (`127.0.0.1`) for Fullscreen Live TV.
 *
 * Reads the upstream IPTV channel ONCE (MPEG-TS or unencrypted live HLS `.m3u8`), stores
 * capped rolling `.ts` segments in `cacheDir/live_timeshift/`, and serves a live sliding-window
 * HLS playlist (`http://127.0.0.1:<port>/live.m3u8`) to ExoPlayer so users can pause for several
 * minutes, rewind, fast-forward, and jump back to live without opening a second IPTV connection.
 *
 * Automatically enforces Fire TV storage guardrails (`MIN_FREE_STORAGE_BYTES`) and deletes all
 * temporary buffer files on channel switch, exit, or stop.
 */
internal class LiveTimeshiftProxy(
    private val cacheRootDir: File,
    private val maxMinutes: Int,
    private val availableStorageBytesProvider: () -> Long = { queryAvailableStorageBytes(cacheRootDir) },
    private val httpClient: OkHttpClient = defaultTimeshiftHttpClient()
) {
    sealed interface StartResult {
        data class Ready(val localPlaylistUrl: String) : StartResult
        data object InsufficientStorage : StartResult
        data object UnsupportedStream : StartResult
        data class UpstreamFailed(val reason: String) : StartResult
    }

    private val running = AtomicBoolean(false)
    private val readyLatch = CountDownLatch(1)
    private val terminalResult = AtomicReference<StartResult?>(null)

    private val sessionDir = File(cacheRootDir, "ts_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
    private val maxDurationMs: Long = maxMinutes.coerceIn(1, 30) * 60_000L
    private var effectiveMaxBytes: Long = 0L

    private val segmentsLock = Any()
    private val segments = ArrayDeque<MpegTsTimeshiftSegmenter.SegmentMeta>()
    private var totalDurationMs: Long = 0L
    private var totalBytes: Long = 0L
    private var mediaSequence: Long = 0L
    private var discontinuitySequence: Long = 0L
    private var maxObservedTargetDurationSec: Int = 6
    private var lastSegmentAddedAtMs: Long = 0L

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var activeCall: Call? = null
    private var acceptExecutor: ExecutorService? = null
    private var clientExecutor: ExecutorService? = null
    private var ingestExecutor: ExecutorService? = null

    fun start(upstreamUrl: String, readyTimeoutMs: Long = 7_500L): StartResult {
        val budgetBytes = computeEffectiveByteBudget(
            maxMinutes = maxMinutes,
            availableBytes = availableStorageBytesProvider()
        )
        if (budgetBytes < MIN_USABLE_BUDGET_BYTES) {
            return StartResult.InsufficientStorage
        }
        effectiveMaxBytes = budgetBytes
        if (!running.compareAndSet(false, true)) {
            return terminalResult.get() ?: StartResult.UpstreamFailed("Timeshift already started")
        }

        cleanupStaleSessions(cacheRootDir, excludeDir = sessionDir)
        if (!sessionDir.exists()) sessionDir.mkdirs()

        val boundSocket = runCatching {
            ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        }.getOrElse { err ->
            stop()
            return StartResult.UpstreamFailed(err.localizedMessage ?: "Failed to bind local loopback")
        }
        serverSocket = boundSocket
        val port = boundSocket.localPort
        val localPlaylistUrl = "http://127.0.0.1:$port/live.m3u8"

        acceptExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "StreamSync-TimeshiftAccept").apply { isDaemon = true }
        }
        clientExecutor = Executors.newCachedThreadPool { r ->
            Thread(r, "StreamSync-TimeshiftHttp").apply { isDaemon = true }
        }
        ingestExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "StreamSync-TimeshiftIngest").apply { isDaemon = true }
        }

        acceptExecutor?.execute { runAcceptLoop(boundSocket) }
        ingestExecutor?.execute { runIngestLoop(upstreamUrl, localPlaylistUrl) }

        val completed = runCatching {
            readyLatch.await(readyTimeoutMs, TimeUnit.MILLISECONDS)
        }.getOrDefault(false)

        val result = terminalResult.get()
        return when {
            result is StartResult.Ready -> result
            result != null -> {
                stop()
                result
            }
            !completed -> {
                stop()
                StartResult.UpstreamFailed("Timed out waiting for live stream buffer")
            }
            else -> {
                stop()
                StartResult.UpstreamFailed("Timeshift stopped before ready")
            }
        }
    }

    fun snapshot(): TimeshiftSnapshot = synchronized(segmentsLock) {
        TimeshiftSnapshot(
            isActive = running.get() && segments.isNotEmpty(),
            bufferedDurationMs = totalDurationMs,
            bufferedBytes = totalBytes,
            maxDurationMs = maxDurationMs,
            maxBytes = effectiveMaxBytes,
            segmentCount = segments.size,
            mediaSequence = mediaSequence,
            lastSegmentAddedAtMs = lastSegmentAddedAtMs
        )
    }

    internal fun renderPlaylist(): String = synchronized(segmentsLock) {
        val targetDurSec = maxObservedTargetDurationSec.coerceIn(4, 15)
        buildString {
            append("#EXTM3U\n")
            append("#EXT-X-VERSION:3\n")
            append("#EXT-X-ALLOW-CACHE:YES\n")
            append("#EXT-X-TARGETDURATION:").append(targetDurSec).append('\n')
            append("#EXT-X-MEDIA-SEQUENCE:").append(mediaSequence).append('\n')
            if (discontinuitySequence > 0L || segments.any { it.hasDiscontinuityBefore }) {
                append("#EXT-X-DISCONTINUITY-SEQUENCE:").append(discontinuitySequence).append('\n')
            }
            for (seg in segments) {
                if (seg.hasDiscontinuityBefore) {
                    append("#EXT-X-DISCONTINUITY\n")
                }
                val sec = String.format(Locale.US, "%.3f", seg.durationMs / 1_000.0)
                append("#EXTINF:").append(sec).append(",\n")
                append(seg.fileName).append('\n')
            }
        }
    }

    internal fun addSegmentAndEvict(meta: MpegTsTimeshiftSegmenter.SegmentMeta, localPlaylistUrl: String?) {
        val toDelete = mutableListOf<File>()
        synchronized(segmentsLock) {
            if (segments.isEmpty()) {
                mediaSequence = meta.sequence
            }
            segments.addLast(meta)
            totalDurationMs += meta.durationMs
            totalBytes += meta.sizeBytes
            lastSegmentAddedAtMs = System.currentTimeMillis()
            val segTargetSec = ceil(meta.durationMs / 1_000.0).toInt().coerceIn(2, 15)
            if (segTargetSec > maxObservedTargetDurationSec) {
                maxObservedTargetDurationSec = segTargetSec
            }

            // Enforce both duration and byte caps while keeping at least 3 recent segments
            while (segments.size > 3 && (totalDurationMs > maxDurationMs || totalBytes > effectiveMaxBytes)) {
                val evicted = segments.removeFirst()
                if (evicted.hasDiscontinuityBefore) {
                    discontinuitySequence++
                }
                totalDurationMs = (totalDurationMs - evicted.durationMs).coerceAtLeast(0L)
                totalBytes = (totalBytes - evicted.sizeBytes).coerceAtLeast(0L)
                mediaSequence = segments.firstOrNull()?.sequence ?: (evicted.sequence + 1L)
                toDelete.add(evicted.file)
            }
        }
        toDelete.forEach { file -> runCatching { file.delete() } }

        if (localPlaylistUrl != null && terminalResult.compareAndSet(null, StartResult.Ready(localPlaylistUrl))) {
            readyLatch.countDown()
        }
    }

    fun stop() {
        running.set(false)
        readyLatch.countDown()
        runCatching { activeCall?.cancel() }
        activeCall = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptExecutor?.shutdownNow()
        acceptExecutor = null
        ingestExecutor?.shutdownNow()
        ingestExecutor = null
        clientExecutor?.shutdownNow()
        clientExecutor = null

        val filesToDelete = synchronized(segmentsLock) {
            val copy = segments.map { it.file }
            segments.clear()
            totalDurationMs = 0L
            totalBytes = 0L
            copy
        }
        filesToDelete.forEach { runCatching { it.delete() } }
        runCatching { sessionDir.deleteRecursively() }
    }

    private fun signalFailure(result: StartResult) {
        if (terminalResult.compareAndSet(null, result)) {
            readyLatch.countDown()
        }
    }

    private fun runIngestLoop(upstreamUrl: String, localPlaylistUrl: String) {
        try {
            val request = Request.Builder()
                .url(upstreamUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "*/*")
                .build()
            val call = httpClient.newCall(request)
            activeCall = call
            val response = call.execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    signalFailure(StartResult.UpstreamFailed("HTTP ${resp.code}"))
                    return
                }
                val body = resp.body
                if (body == null) {
                    signalFailure(StartResult.UpstreamFailed("Empty response body"))
                    return
                }
                val finalUrl = resp.request.url.toString()
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                val isHlsByHeaderOrUrl = contentType.contains("mpegurl") ||
                    finalUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)

                val input = BufferedInputStream(body.byteStream(), 32 * 1024)
                val probe = ByteArray(4096)
                var probeLen = 0
                while (probeLen < 1024 && running.get()) {
                    val read = input.read(probe, probeLen, probe.size - probeLen)
                    if (read <= 0) break
                    probeLen += read
                    if (isHlsByHeaderOrUrl && probeLen >= 7) break
                    if (probeLen >= MpegTsTimeshiftSegmenter.TS_PACKET_SIZE * 3) break
                }

                if (!running.get() || probeLen <= 0) {
                    signalFailure(StartResult.UpstreamFailed("Stream closed immediately"))
                    return
                }

                val probeHeaderText = String(probe, 0, minOf(probeLen, 512), Charsets.UTF_8).trimStart()
                if (isHlsByHeaderOrUrl || probeHeaderText.startsWith("#EXTM3U")) {
                    // Read remainder of initial playlist text
                    val rest = input.readBytes()
                    val fullPlaylist = buildString {
                        append(String(probe, 0, probeLen, Charsets.UTF_8))
                        if (rest.isNotEmpty()) append(String(rest, Charsets.UTF_8))
                    }
                    ingestUpstreamHls(finalUrl, fullPlaylist, localPlaylistUrl)
                    return
                }

                if (!MpegTsTimeshiftSegmenter.looksLikeMpegTs(probe, probeLen)) {
                    signalFailure(StartResult.UnsupportedStream)
                    return
                }

                val segmenter = MpegTsTimeshiftSegmenter(
                    outputDir = sessionDir,
                    onSegmentReady = { meta -> addSegmentAndEvict(meta, localPlaylistUrl) }
                )
                try {
                    segmenter.feed(probe, probeLen)
                    val buffer = ByteArray(32 * 1024)
                    while (running.get()) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read > 0) {
                            segmenter.feed(buffer, read)
                        }
                    }
                } finally {
                    segmenter.close()
                }
            }
        } catch (e: Exception) {
            if (running.get()) {
                signalFailure(StartResult.UpstreamFailed(e.localizedMessage ?: "Upstream stream error"))
            }
        } finally {
            if (terminalResult.get() == null) {
                signalFailure(StartResult.UpstreamFailed("Upstream ended before buffer ready"))
            }
        }
    }

    private fun ingestUpstreamHls(
        initialPlaylistUrl: String,
        initialPlaylistText: String,
        localPlaylistUrl: String
    ) {
        var mediaPlaylistUrl = initialPlaylistUrl
        var currentText = initialPlaylistText

        // If master playlist, pick highest-bandwidth variant
        if (currentText.contains("#EXT-X-STREAM-INF")) {
            val variantUrl = pickBestHlsVariantUrl(mediaPlaylistUrl, currentText)
            if (variantUrl == null) {
                signalFailure(StartResult.UnsupportedStream)
                return
            }
            mediaPlaylistUrl = variantUrl
            currentText = fetchText(mediaPlaylistUrl) ?: run {
                signalFailure(StartResult.UpstreamFailed("Failed to load HLS variant playlist"))
                return
            }
        }

        // Bail cleanly to direct ExoPlayer for encrypted, fMP4, or non-live VOD playlists
        if (!isSupportedLiveTsHlsPlaylist(currentText)) {
            signalFailure(StartResult.UnsupportedStream)
            return
        }

        val seenUrls = LinkedHashSet<String>()
        var nextSeq = 0L
        var consecutiveErrors = 0
        var nextSegmentNeedsDiscontinuity = false

        while (running.get()) {
            val parsed = parseMediaHlsPlaylist(mediaPlaylistUrl, currentText)
            if (!isSupportedLiveTsHlsPlaylist(currentText)) {
                signalFailure(StartResult.UnsupportedStream)
                return
            }

            // On the very first poll, only pull the last 2 segments so startup is fast & close to live
            val candidateSegments = if (nextSeq == 0L && parsed.segments.size > 2) {
                parsed.segments.takeLast(2)
            } else {
                parsed.segments
            }

            for (seg in candidateSegments) {
                if (!running.get()) return
                if (!seenUrls.add(seg.url)) continue
                if (seenUrls.size > 256) {
                    val iter = seenUrls.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }

                val seq = nextSeq
                val fileName = "seg_$seq.ts"
                val targetFile = File(sessionDir, fileName)
                val downloadedBytes = downloadToFile(seg.url, targetFile)
                if (downloadedBytes > 0L) {
                    val markDiscontinuity = seq > 0L && (seg.hasDiscontinuityBefore || nextSegmentNeedsDiscontinuity)
                    nextSegmentNeedsDiscontinuity = false
                    nextSeq++
                    addSegmentAndEvict(
                        MpegTsTimeshiftSegmenter.SegmentMeta(
                            sequence = seq,
                            fileName = fileName,
                            file = targetFile,
                            durationMs = seg.durationMs.coerceIn(500L, 15_000L),
                            sizeBytes = downloadedBytes,
                            hasDiscontinuityBefore = markDiscontinuity
                        ),
                        localPlaylistUrl
                    )
                } else {
                    if (nextSeq > 0L) {
                        nextSegmentNeedsDiscontinuity = true
                    }
                    runCatching { targetFile.delete() }
                }
            }

            val pollDelayMs = (parsed.targetDurationMs / 2L).coerceIn(1_500L, 4_000L)
            try {
                Thread.sleep(pollDelayMs)
            } catch (_: InterruptedException) {
                return
            }
            if (!running.get()) return

            val refreshed = fetchText(mediaPlaylistUrl)
            if (refreshed != null) {
                currentText = refreshed
                consecutiveErrors = 0
            } else {
                consecutiveErrors++
                if (consecutiveErrors >= 5) {
                    signalFailure(StartResult.UpstreamFailed("Lost connection to live HLS playlist"))
                    return
                }
            }
        }
    }

    private fun fetchText(url: String): String? {
        return runCatching {
            val call = httpClient.newCall(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
            )
            activeCall = call
            call.execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        }.getOrNull()
    }

    private fun downloadToFile(url: String, targetFile: File): Long {
        return runCatching {
            val call = httpClient.newCall(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
            )
            activeCall = call
            call.execute().use { resp ->
                if (!resp.isSuccessful) return 0L
                val stream = resp.body?.byteStream() ?: return 0L
                val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
                var bytes = 0L
                FileOutputStream(tempFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (running.get()) {
                        val n = stream.read(buf)
                        if (n < 0) break
                        if (n > 0) {
                            out.write(buf, 0, n)
                            bytes += n
                        }
                    }
                    out.flush()
                }
                if (bytes > 0L && running.get()) {
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    bytes
                } else {
                    tempFile.delete()
                    0L
                }
            }
        }.getOrDefault(0L)
    }

    private fun runAcceptLoop(server: ServerSocket) {
        while (running.get() && !server.isClosed) {
            try {
                val client = server.accept()
                clientExecutor?.execute { handleClient(client) }
            } catch (_: Exception) {
                if (!running.get() || server.isClosed) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 10_000
                val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val rawPath = parts[1].substringBefore('?')

                // Drain headers
                while (true) {
                    val line = reader.readLine()
                    if (line.isNullOrEmpty()) break
                }

                val out = BufferedOutputStream(client.getOutputStream())
                when {
                    rawPath == "/live.m3u8" -> {
                        val body = renderPlaylist().toByteArray(Charsets.UTF_8)
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: application/vnd.apple.mpegurl\r\n")
                            append("Content-Length: ").append(body.size).append("\r\n")
                            append("Cache-Control: no-cache, no-store\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.US_ASCII))
                        if (method != "HEAD") {
                            out.write(body)
                        }
                        out.flush()
                    }
                    rawPath.startsWith("/seg_") && rawPath.endsWith(".ts") -> {
                        val requestedName = rawPath.removePrefix("/")
                        val segFile = synchronized(segmentsLock) {
                            segments.firstOrNull { it.fileName == requestedName }?.file
                        }
                        if (segFile == null || !segFile.exists()) {
                            writeSimpleResponse(out, 404, "Not Found")
                            return
                        }
                        val length = segFile.length()
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: video/mp2t\r\n")
                            append("Content-Length: ").append(length).append("\r\n")
                            append("Cache-Control: no-cache\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.US_ASCII))
                        if (method != "HEAD") {
                            FileInputStream(segFile).use { fis ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    val n = fis.read(buf)
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                }
                            }
                        }
                        out.flush()
                    }
                    else -> writeSimpleResponse(out, 404, "Not Found")
                }
            }
        }
    }

    private fun writeSimpleResponse(out: BufferedOutputStream, code: Int, text: String) {
        val body = text.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $code $text\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    internal data class ParsedHlsSegment(
        val url: String,
        val durationMs: Long,
        val hasDiscontinuityBefore: Boolean = false
    )
    internal data class ParsedHlsPlaylist(val targetDurationMs: Long, val segments: List<ParsedHlsSegment>)

    companion object {
        private const val USER_AGENT = "StreamSync/1.0 Android"
        const val MIN_FREE_STORAGE_BYTES = 200L * 1024L * 1024L // Keep at least 200 MB free on Fire TV
        const val MIN_USABLE_BUDGET_BYTES = 24L * 1024L * 1024L

        fun cacheDirectory(context: Context): File = File(context.applicationContext.cacheDir, "live_timeshift")

        fun cleanupAllCachedBuffers(context: Context) {
            cleanupStaleSessions(cacheDirectory(context), excludeDir = null)
        }

        internal fun cleanupStaleSessions(rootDir: File, excludeDir: File?) {
            if (!rootDir.exists()) return
            rootDir.listFiles()?.forEach { child ->
                if (excludeDir == null || child.absolutePath != excludeDir.absolutePath) {
                    runCatching { child.deleteRecursively() }
                }
            }
        }

        internal fun computeEffectiveByteBudget(maxMinutes: Int, availableBytes: Long): Long {
            val desiredMaxBytes = when {
                maxMinutes <= 0 -> 0L
                maxMinutes <= 5 -> 150L * 1024L * 1024L
                maxMinutes <= 10 -> 300L * 1024L * 1024L
                else -> 550L * 1024L * 1024L
            }
            if (desiredMaxBytes <= 0L) return 0L
            val safeHeadroom = (availableBytes - MIN_FREE_STORAGE_BYTES).coerceAtLeast(0L)
            return minOf(desiredMaxBytes, safeHeadroom)
        }

        private fun queryAvailableStorageBytes(dir: File): Long {
            return runCatching {
                val target = if (dir.exists()) dir else (dir.parentFile ?: dir)
                if (!target.exists()) target.mkdirs()
                StatFs(target.absolutePath).availableBytes
            }.getOrDefault(0L)
        }

        internal fun isSupportedLiveTsHlsPlaylist(text: String): Boolean {
            if (!text.contains("#EXTM3U")) return false
            if (text.contains("#EXT-X-ENDLIST")) return false
            if (text.contains("#EXT-X-KEY") && !text.contains("METHOD=NONE")) return false
            if (text.contains("#EXT-X-MAP")) return false
            return true
        }

        internal fun pickBestHlsVariantUrl(baseUrl: String, masterText: String): String? {
            val lines = masterText.lines().map { it.trim() }
            var bestBandwidth = -1L
            var bestUri: String? = null
            var pendingBandwidth: Long? = null
            for (line in lines) {
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val match = Regex("BANDWIDTH=(\\d+)").find(line)
                    pendingBandwidth = match?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                } else if (pendingBandwidth != null && line.isNotBlank() && !line.startsWith("#")) {
                    if (pendingBandwidth > bestBandwidth) {
                        bestBandwidth = pendingBandwidth
                        bestUri = resolveRelativeUrl(baseUrl, line)
                    }
                    pendingBandwidth = null
                }
            }
            return bestUri
        }

        internal fun parseMediaHlsPlaylist(baseUrl: String, playlistText: String): ParsedHlsPlaylist {
            val lines = playlistText.lines().map { it.trim() }
            var targetDurationSec = 4L
            var pendingDurationMs: Long? = null
            var pendingDiscontinuity = false
            val segments = mutableListOf<ParsedHlsSegment>()
            for (line in lines) {
                when {
                    line.startsWith("#EXT-X-TARGETDURATION:") -> {
                        targetDurationSec = line.substringAfter(':').trim().toLongOrNull()?.coerceIn(1L, 30L) ?: 4L
                    }
                    line == "#EXT-X-DISCONTINUITY" -> {
                        pendingDiscontinuity = true
                    }
                    line.startsWith("#EXTINF:") -> {
                        val raw = line.substringAfter(':').substringBefore(',').trim()
                        val sec = raw.toDoubleOrNull() ?: targetDurationSec.toDouble()
                        pendingDurationMs = (sec * 1_000.0).toLong().coerceIn(500L, 20_000L)
                    }
                    pendingDurationMs != null && line.isNotBlank() && !line.startsWith("#") -> {
                        val resolved = resolveRelativeUrl(baseUrl, line)
                        if (resolved != null) {
                            segments.add(
                                ParsedHlsSegment(
                                    url = resolved,
                                    durationMs = pendingDurationMs,
                                    hasDiscontinuityBefore = pendingDiscontinuity
                                )
                            )
                        }
                        pendingDurationMs = null
                        pendingDiscontinuity = false
                    }
                }
            }
            return ParsedHlsPlaylist(
                targetDurationMs = targetDurationSec * 1_000L,
                segments = segments
            )
        }

        internal fun resolveRelativeUrl(baseUrl: String, relative: String): String? {
            return runCatching {
                URI(baseUrl).resolve(relative).toString()
            }.getOrNull()
        }

        private fun defaultTimeshiftHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
