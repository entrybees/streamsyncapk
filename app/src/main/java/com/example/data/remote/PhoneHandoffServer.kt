package com.example.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

data class PhoneConfigureTarget(
    val addonName: String,
    val configureUrl: String
)

sealed interface PhoneHandoffPayload {
    data class InstallAddon(val manifestUrl: String) : PhoneHandoffPayload
    data class AddDirectory(val name: String, val directoryUrl: String) : PhoneHandoffPayload
    data class SaveIptvM3u(
        val name: String,
        val m3uUrl: String,
        val epgUrl: String
    ) : PhoneHandoffPayload
    data class SaveIptvXtream(
        val name: String,
        val serverUrl: String,
        val username: String,
        val password: String
    ) : PhoneHandoffPayload
    data class SaveIptvBlackout(
        val name: String,
        val serverUrl: String,
        val serviceId: String,
        val username: String,
        val password: String
    ) : PhoneHandoffPayload
}

data class PhoneHandoffSession(
    val hostIp: String,
    val port: Int,
    val token: String
) {
    val qrUrl: String
        get() = "http://$hostIp:$port/?token=$token"
    val displayUrl: String
        get() = "http://$hostIp:$port"
}

/**
 * Lightweight, ephemeral local Wi-Fi HTTP server used for Phone-to-TV QR code handoff.
 * Runs only while the QR dialog is open, authenticates requests via a per-session random token,
 * and shuts down its socket immediately on [stop].
 */
class PhoneHandoffServer(
    private val configureTarget: PhoneConfigureTarget? = null,
    private val onDiscoverBlackoutServices: (suspend (backendUrl: String) -> Result<List<BlackoutServiceInfo>>)? = null,
    private val onPayloadReceived: (PhoneHandoffPayload) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var sessionToken: String = ""

    fun start(
        scope: CoroutineScope,
        explicitHostIp: String? = null
    ): Result<PhoneHandoffSession> {
        stop()
        return runCatching {
            val hostIp = explicitHostIp?.takeIf { it.isNotBlank() }
                ?: detectLocalIpv4Address()
                ?: throw IllegalStateException(
                    "Connect this device to your home Wi-Fi or Ethernet network to use Phone QR setup."
                )
            val token = generateSessionToken()
            val socket = if (explicitHostIp == "127.0.0.1") {
                ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            } else {
                ServerSocket(0)
            }
            socket.reuseAddress = true

            sessionToken = token
            serverSocket = socket

            acceptJob = scope.launch(Dispatchers.IO) {
                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            }

            PhoneHandoffSession(
                hostIp = hostIp,
                port = socket.localPort,
                token = token
            )
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        sessionToken = ""
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = SOCKET_TIMEOUT_MS
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()

                val request = readHttpRequest(input) ?: return
                val queryParams = parseQueryParams(request.queryString)
                val providedToken = queryParams["token"]
                    ?: request.headers["x-session-token"]
                    ?: ""

                if (!constantTimeEquals(sessionToken, providedToken)) {
                    writeResponse(
                        output = output,
                        status = "403 Forbidden",
                        contentType = "application/json; charset=utf-8",
                        body = """{"ok":false,"error":"Invalid or expired TV session token. Please re-scan the QR code."}"""
                    )
                    return
                }

                when {
                    request.method == "GET" && (request.path == "/" || request.path.isEmpty()) -> {
                        writeResponse(
                            output = output,
                            status = "200 OK",
                            contentType = "text/html; charset=utf-8",
                            body = buildMobileHtmlPage(sessionToken, configureTarget)
                        )
                    }
                    request.method == "POST" && request.path == "/api/addon" -> {
                        handleAddonPost(request.body, output)
                    }
                    request.method == "POST" && request.path == "/api/directory" -> {
                        handleDirectoryPost(request.body, output)
                    }
                    request.method == "POST" && request.path == "/api/iptv" -> {
                        handleIptvPost(request.body, output)
                    }
                    request.method == "POST" && request.path == "/api/blackout/services" -> {
                        handleBlackoutServicesPost(request.body, output)
                    }
                    else -> {
                        writeResponse(
                            output = output,
                            status = "404 Not Found",
                            contentType = "application/json; charset=utf-8",
                            body = """{"ok":false,"error":"Not found"}"""
                        )
                    }
                }
            }
        }
    }

    private fun handleAddonPost(body: String, output: OutputStream) {
        val json = runCatching { JSONObject(body) }.getOrNull()
        val rawUrl = json?.optString("url").orEmpty().trim()
        val normalized = StremioDeepLinkParser.extractFromWebOrStremioUrl(rawUrl)
            ?: AddonDirectoryParser.validateHttpOrStremioUrl(rawUrl)
                ?.let { StremioAddonClient.normalizeManifestUrl(it) }
        if (normalized == null) {
            writeJsonError(output, "Enter a valid https://, stremio://, or Stremio Web add-on URL.")
            return
        }
        onPayloadReceived(PhoneHandoffPayload.InstallAddon(normalized))
        writeJsonOk(output, "Sent add-on to TV! Installing now.")
    }

    private fun handleDirectoryPost(body: String, output: OutputStream) {
        val json = runCatching { JSONObject(body) }.getOrNull()
        val rawUrl = json?.optString("url").orEmpty().trim()
        val name = json?.optString("name").orEmpty().trim().take(60)
        val normalized = AddonDirectoryParser.normalizeDirectoryUrl(rawUrl)
        if (normalized == null) {
            writeJsonError(output, "Enter a valid http:// or https:// add-on directory JSON URL.")
            return
        }
        onPayloadReceived(PhoneHandoffPayload.AddDirectory(name = name, directoryUrl = normalized))
        writeJsonOk(output, "Sent custom directory to TV!")
    }

    private fun handleIptvPost(body: String, output: OutputStream) {
        val json = runCatching { JSONObject(body) }.getOrNull()
        if (json == null) {
            writeJsonError(output, "Invalid request body.")
            return
        }
        val mode = json.optString("mode").trim().lowercase()
        val name = json.optString("name").trim().take(60).ifBlank { "Phone IPTV" }
        when (mode) {
            "m3u" -> {
                val m3uUrl = AddonDirectoryParser.normalizeDirectoryUrl(json.optString("m3uUrl"))
                if (m3uUrl == null) {
                    writeJsonError(output, "Enter a valid M3U playlist URL.")
                    return
                }
                val epgRaw = json.optString("epgUrl").trim()
                val epgUrl = if (epgRaw.isNotEmpty()) {
                    AddonDirectoryParser.normalizeDirectoryUrl(epgRaw) ?: ""
                } else {
                    ""
                }
                onPayloadReceived(
                    PhoneHandoffPayload.SaveIptvM3u(
                        name = name,
                        m3uUrl = m3uUrl,
                        epgUrl = epgUrl
                    )
                )
                writeJsonOk(output, "Sent M3U playlist to TV!")
            }
            "xtream" -> {
                val serverUrl = AddonDirectoryParser.normalizeDirectoryUrl(json.optString("serverUrl"))
                val username = json.optString("username").trim()
                val password = json.optString("password").trim()
                if (serverUrl == null || username.isBlank() || password.isBlank()) {
                    writeJsonError(output, "Server URL, username, and password are all required.")
                    return
                }
                onPayloadReceived(
                    PhoneHandoffPayload.SaveIptvXtream(
                        name = name,
                        serverUrl = serverUrl,
                        username = username,
                        password = password
                    )
                )
                writeJsonOk(output, "Sent Xtream login to TV!")
            }
            "blackout" -> {
                val validatedUrl = BlackoutBackendManager
                    .normalizeAndValidateBackendUrl(json.optString("serverUrl"))
                    .getOrNull()
                val serviceId = json.optString("serviceId").trim()
                val username = json.optString("username").trim()
                val password = json.optString("password").trim()
                if (validatedUrl == null || serviceId.isBlank() || username.isBlank() || password.isBlank()) {
                    writeJsonError(
                        output,
                        "Blackout Backend URL, Service ID, username, and password are all required."
                    )
                    return
                }
                val resolvedName = json.optString("name").trim().take(60)
                    .ifBlank { serviceId.take(60) }
                onPayloadReceived(
                    PhoneHandoffPayload.SaveIptvBlackout(
                        name = resolvedName,
                        serverUrl = validatedUrl,
                        serviceId = serviceId,
                        username = username,
                        password = password
                    )
                )
                writeJsonOk(output, "Sent Blackout IPTV login to TV!")
            }
            else -> writeJsonError(output, "Unsupported IPTV source mode.")
        }
    }

    private suspend fun handleBlackoutServicesPost(body: String, output: OutputStream) {
        val discover = onDiscoverBlackoutServices
        if (discover == null) {
            writeJsonError(output, "Blackout service lookup is unavailable. Enter your Service ID manually.")
            return
        }
        val json = runCatching { JSONObject(body) }.getOrNull()
        val rawUrl = json?.optString("serverUrl").orEmpty().trim()
        val validatedUrl = BlackoutBackendManager.normalizeAndValidateBackendUrl(rawUrl)
            .getOrElse { err ->
                writeJsonError(output, err.localizedMessage ?: "Enter a valid Blackout Backend URL.")
                return
            }
        val result = discover(validatedUrl)
        result.onSuccess { services ->
            val arr = JSONArray()
            services.forEach { svc ->
                arr.put(
                    JSONObject()
                        .put("id", svc.id)
                        .put("name", svc.name)
                        .put("hasGuideFix", svc.hasGuideFix)
                )
            }
            val payload = JSONObject()
                .put("ok", true)
                .put("services", arr)
                .toString()
            writeResponse(output, "200 OK", "application/json; charset=utf-8", payload)
        }.onFailure { err ->
            writeJsonError(output, err.localizedMessage ?: "Could not load services from backend.")
        }
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val queryString: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): ParsedHttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        while (headerBytes.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        val headerText = headerBytes.toString(StandardCharsets.UTF_8.name())
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null

        val method = parts[0].uppercase()
        val fullTarget = parts[1]
        val qIndex = fullTarget.indexOf('?')
        val path = if (qIndex >= 0) fullTarget.substring(0, qIndex) else fullTarget
        val queryString = if (qIndex >= 0) fullTarget.substring(qIndex + 1) else ""

        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] =
                    line.substring(colon + 1).trim()
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
        val body = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var totalRead = 0
            while (totalRead < contentLength) {
                val read = input.read(buf, totalRead, contentLength - totalRead)
                if (read <= 0) break
                totalRead += read
            }
            String(buf, 0, totalRead, StandardCharsets.UTF_8)
        } else {
            ""
        }

        return ParsedHttpRequest(method, path, queryString, headers, body)
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val key = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
            val value = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
            if (key.isNotEmpty()) key to value else null
        }.toMap()
    }

    private fun writeJsonOk(output: OutputStream, message: String) {
        val payload = JSONObject().put("ok", true).put("message", message).toString()
        writeResponse(output, "200 OK", "application/json; charset=utf-8", payload)
    }

    private fun writeJsonError(output: OutputStream, message: String) {
        val payload = JSONObject().put("ok", false).put("error", message).toString()
        writeResponse(output, "400 Bad Request", "application/json; charset=utf-8", payload)
    }

    private fun writeResponse(
        output: OutputStream,
        status: String,
        contentType: String,
        body: String
    ) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.UTF_8))
        output.write(bodyBytes)
        output.flush()
    }

    companion object {
        private const val SOCKET_TIMEOUT_MS = 15_000
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 64 * 1024

        fun detectLocalIpv4Address(): String? {
            return runCatching {
                val candidates = mutableListOf<Pair<Int, String>>()
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                while (interfaces.hasMoreElements()) {
                    val iface = interfaces.nextElement()
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val name = iface.name.orEmpty().lowercase()
                    val priority = when {
                        name.startsWith("wlan") || name.startsWith("eth") -> 0
                        name.startsWith("en") -> 1
                        else -> 2
                    }
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                            val ip = addr.hostAddress.orEmpty()
                            if (ip.isNotBlank()) {
                                val siteBonus = if (addr.isSiteLocalAddress) 0 else 10
                                candidates.add((priority + siteBonus) to ip)
                            }
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            }.getOrNull()
        }

        private fun generateSessionToken(): String {
            val bytes = ByteArray(8)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        private fun constantTimeEquals(expected: String, actual: String): Boolean {
            if (expected.isEmpty() || actual.isEmpty()) return false
            return MessageDigest.isEqual(
                expected.toByteArray(StandardCharsets.UTF_8),
                actual.toByteArray(StandardCharsets.UTF_8)
            )
        }

        internal fun escapeHtml(input: String): String {
            return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;")
        }

        private fun buildMobileHtmlPage(
            token: String,
            configureTarget: PhoneConfigureTarget?
        ): String {
            val safeToken = escapeHtml(token)
            val safeConfigUrl = configureTarget?.configureUrl
                ?.let { AddonDirectoryParser.validateHttpOrStremioUrl(it) }
                ?.let { escapeHtml(it) }
            val safeConfigName = configureTarget?.addonName?.let { escapeHtml(it) }

            val configBanner = if (!safeConfigUrl.isNullOrBlank() && !safeConfigName.isNullOrBlank()) {
                """
                <div class="card highlight">
                  <div class="badge">STEP 1 &bull; CONFIGURE ADD-ON</div>
                  <h2>Configure $safeConfigName</h2>
                  <p class="muted">1. Tap the button below to pick your options on your phone.<br>
                  2. Copy the generated manifest or stremio:// link.<br>
                  3. Return here, paste it below, and tap <strong>Send to TV</strong>.</p>
                  <a class="btn secondary" href="$safeConfigUrl" target="_blank" rel="noopener noreferrer">Open $safeConfigName Config Page</a>
                </div>
                """.trimIndent()
            } else {
                ""
            }

            return """
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>StreamSync TV Setup</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0; padding: 18px;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: #070B14; color: #F1F5F9;
      line-height: 1.45;
    }
    .wrap { max-width: 520px; margin: 0 auto; }
    h1 { font-size: 22px; margin: 0 0 4px; color: #38BDF8; }
    h2 { font-size: 16px; margin: 4px 0 8px; }
    p { margin: 0 0 12px; font-size: 14px; }
    .muted { color: #94A3B8; }
    .tabs { display: flex; gap: 8px; margin: 16px 0; }
    .tab {
      flex: 1; padding: 10px 8px; border-radius: 12px; border: 1px solid #1E293B;
      background: #111827; color: #CBD5E1; font-weight: 600; font-size: 13px; cursor: pointer;
    }
    .tab.active { background: #0C4A6E; border-color: #38BDF8; color: #FFFFFF; }
    .card {
      background: #111827; border: 1px solid #1E293B; border-radius: 16px;
      padding: 16px; margin-bottom: 14px;
    }
    .card.highlight { border-color: #38BDF8; background: #0B192C; }
    .badge {
      display: inline-block; font-size: 11px; font-weight: 700; letter-spacing: 0.04em;
      color: #38BDF8; margin-bottom: 6px;
    }
    label { display: block; font-size: 13px; font-weight: 600; margin: 10px 0 6px; color: #CBD5E1; }
    input, select {
      width: 100%; padding: 12px; border-radius: 10px;
      border: 1px solid #334155; background: #070B14; color: #F8FAFC;
      font-size: 15px; outline: none;
    }
    input:focus, select:focus { border-color: #38BDF8; }
    .btn {
      display: block; width: 100%; text-align: center; text-decoration: none;
      margin-top: 14px; padding: 13px 16px; border: none; border-radius: 12px;
      background: #38BDF8; color: #06131F; font-weight: 700; font-size: 15px; cursor: pointer;
    }
    .btn.secondary { background: #1E293B; color: #38BDF8; border: 1px solid #38BDF8; }
    .status {
      display: none; margin-top: 12px; padding: 12px; border-radius: 12px; font-size: 14px; font-weight: 600;
    }
    .status.ok { display: block; background: #064E3B; color: #A7F3D0; border: 1px solid #10B981; }
    .status.err { display: block; background: #450A0A; color: #FECACA; border: 1px solid #F87171; }
    .hidden { display: none; }
  </style>
</head>
<body>
  <div class="wrap">
    <h1>StreamSync TV Setup</h1>
    <p class="muted">Send add-ons, custom directories, or IPTV playlists straight to your TV over Wi-Fi.</p>
    $configBanner
    <div class="tabs">
      <button class="tab active" onclick="showTab('addon', this)">Add-on URL</button>
      <button class="tab" onclick="showTab('directory', this)">Directory</button>
      <button class="tab" onclick="showTab('iptv', this)">IPTV</button>
    </div>

    <div id="panel-addon" class="card">
      <h2>Install Stremio Add-on</h2>
      <p class="muted">Paste any <code>stremio://...</code>, <code>https://.../manifest.json</code>, or Stremio Web install link.</p>
      <label for="addonUrl">Add-on Manifest or Install Link</label>
      <input id="addonUrl" type="url" placeholder="stremio://... or https://example.com/manifest.json" autocomplete="off" />
      <button class="btn secondary" type="button" onclick="pasteAddonUrl()">Paste from Clipboard</button>
      <button class="btn" type="button" onclick="sendAddon()">Send to TV</button>
      <div id="status-addon" class="status"></div>
      <div class="card highlight" style="margin-top:14px;margin-bottom:0;padding:12px;">
        <div class="badge">TIP &bull; ONE-TAP SYNC</div>
        <p class="muted" style="margin:0;font-size:13px;">Have StreamSync installed on this Android phone? Tap <strong>Install</strong> on any Stremio add-on configure page in your browser—StreamSync opens automatically and syncs it to your TVs.</p>
      </div>
    </div>

    <div id="panel-directory" class="card hidden">
      <h2>Load Custom Add-on Directory</h2>
      <p class="muted">Paste a URL to any Stremio add-on collection JSON to browse it inside your TV Add-on Library.</p>
      <label for="dirName">Directory Label (Optional)</label>
      <input id="dirName" type="text" placeholder="e.g. Community Add-ons" />
      <label for="dirUrl">Directory JSON URL</label>
      <input id="dirUrl" type="url" placeholder="https://example.com/addons.json" autocomplete="off" />
      <button class="btn" onclick="sendDirectory()">Load Directory on TV</button>
      <div id="status-directory" class="status"></div>
    </div>

    <div id="panel-iptv" class="card hidden">
      <h2>Add IPTV Source</h2>
      <label for="iptvMode">Source Type</label>
      <select id="iptvMode" onchange="toggleIptvMode()">
        <option value="m3u">M3U Playlist URL</option>
        <option value="xtream">Xtream Codes Login</option>
        <option value="blackout">Blackout IPTV</option>
      </select>
      <label for="iptvName">Source Name</label>
      <input id="iptvName" type="text" placeholder="e.g. Living Room IPTV" />
      <div id="iptv-m3u-fields">
        <label for="m3uUrl">M3U Playlist URL</label>
        <input id="m3uUrl" type="url" placeholder="https://provider.com/playlist.m3u8" />
        <label for="epgUrl">XMLTV EPG URL (Optional)</label>
        <input id="epgUrl" type="url" placeholder="https://provider.com/epg.xml" />
      </div>
      <div id="iptv-xtream-fields" class="hidden">
        <label for="xtreamServer">Server URL</label>
        <input id="xtreamServer" type="url" placeholder="http://provider.com:8080" />
        <label for="xtreamUser">Username</label>
        <input id="xtreamUser" type="text" autocomplete="off" />
        <label for="xtreamPass">Password</label>
        <input id="xtreamPass" type="password" autocomplete="off" />
      </div>
      <div id="iptv-blackout-fields" class="hidden">
        <label>Blackout Backend Presets</label>
        <button class="btn secondary" type="button" style="margin-top:4px;padding:10px 12px;font-size:13px;" onclick="selectBlackoutPreset('http://thetexan.blackoutvault.bid')">The Texan (http://thetexan.blackoutvault.bid)</button>
        <label for="blackoutServer">Blackout Backend URL</label>
        <input id="blackoutServer" type="url" placeholder="http://thetexan.blackoutvault.bid" autocomplete="off" />
        <button id="loadBlackoutBtn" class="btn secondary" type="button" onclick="loadBlackoutServices()">Load Services</button>
        <div id="blackout-service-picker" class="hidden">
          <label for="blackoutServiceSelect">Select Blackout Service</label>
          <select id="blackoutServiceSelect" onchange="onBlackoutServicePicked()"></select>
        </div>
        <label for="blackoutServiceId">Service ID</label>
        <input id="blackoutServiceId" type="text" placeholder="Tap Load Services or type Service ID" autocomplete="off" />
        <label for="blackoutUser">Username</label>
        <input id="blackoutUser" type="text" autocomplete="off" />
        <label for="blackoutPass">Password</label>
        <input id="blackoutPass" type="password" autocomplete="off" />
      </div>
      <button class="btn" type="button" onclick="sendIptv()">Save to TV</button>
      <div id="status-iptv" class="status"></div>
    </div>
  </div>
  <script>
    const TOKEN = "$safeToken";
    function showTab(id, btn) {
      ['addon', 'directory', 'iptv'].forEach(t => {
        document.getElementById('panel-' + t).classList.toggle('hidden', t !== id);
      });
      document.querySelectorAll('.tab').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
    }
    function toggleIptvMode() {
      const m = document.getElementById('iptvMode').value;
      document.getElementById('iptv-m3u-fields').classList.toggle('hidden', m !== 'm3u');
      document.getElementById('iptv-xtream-fields').classList.toggle('hidden', m !== 'xtream');
      document.getElementById('iptv-blackout-fields').classList.toggle('hidden', m !== 'blackout');
    }
    function selectBlackoutPreset(url) {
      document.getElementById('blackoutServer').value = url;
      loadBlackoutServices();
    }
    let blackoutServicesCache = [];
    async function loadBlackoutServices() {
      const serverUrl = document.getElementById('blackoutServer').value.trim();
      if (!serverUrl) {
        setStatus('iptv', false, 'Enter or choose a Blackout Backend URL first.');
        return;
      }
      const btn = document.getElementById('loadBlackoutBtn');
      btn.disabled = true;
      btn.textContent = 'Loading Services...';
      try {
        const res = await fetch('/api/blackout/services?token=' + encodeURIComponent(TOKEN), {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'X-Session-Token': TOKEN },
          body: JSON.stringify({ serverUrl: serverUrl })
        });
        const data = await res.json();
        if (!data.ok) {
          setStatus('iptv', false, data.error || 'Could not load Blackout services.');
          return;
        }
        blackoutServicesCache = data.services || [];
        const picker = document.getElementById('blackout-service-picker');
        const sel = document.getElementById('blackoutServiceSelect');
        sel.innerHTML = '';
        if (blackoutServicesCache.length === 0) {
          picker.classList.add('hidden');
          setStatus('iptv', false, 'No services returned by this backend. You can enter a Service ID manually.');
          return;
        }
        const placeholder = document.createElement('option');
        placeholder.value = '';
        placeholder.textContent = '-- Pick a service --';
        sel.appendChild(placeholder);
        blackoutServicesCache.forEach(svc => {
          const opt = document.createElement('option');
          opt.value = svc.id;
          opt.textContent = svc.hasGuideFix ? (svc.name + ' (EPG+)') : svc.name;
          sel.appendChild(opt);
        });
        picker.classList.remove('hidden');
        if (blackoutServicesCache.length === 1) {
          sel.value = blackoutServicesCache[0].id;
          onBlackoutServicePicked();
        }
        setStatus('iptv', true, 'Loaded ' + blackoutServicesCache.length + ' service(s). Pick yours below.');
      } catch (e) {
        setStatus('iptv', false, 'Connection lost. Make sure the QR screen is still open on your TV.');
      } finally {
        btn.disabled = false;
        btn.textContent = 'Load Services';
      }
    }
    function onBlackoutServicePicked() {
      const sel = document.getElementById('blackoutServiceSelect');
      const id = sel.value;
      if (!id) return;
      document.getElementById('blackoutServiceId').value = id;
      const match = blackoutServicesCache.find(s => s.id === id);
      const nameInput = document.getElementById('iptvName');
      if (match && (!nameInput.value.trim() || blackoutServicesCache.some(s => s.name === nameInput.value.trim()))) {
        nameInput.value = match.name;
      }
    }
    function setStatus(id, ok, msg) {
      const el = document.getElementById('status-' + id);
      el.className = 'status ' + (ok ? 'ok' : 'err');
      el.textContent = msg;
    }
    async function postJson(endpoint, payload, statusId, clearIds) {
      try {
        const res = await fetch(endpoint + '?token=' + encodeURIComponent(TOKEN), {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'X-Session-Token': TOKEN },
          body: JSON.stringify(payload)
        });
        const data = await res.json();
        if (data.ok) {
          setStatus(statusId, true, data.message || 'Sent to TV!');
          (clearIds || []).forEach(cid => { document.getElementById(cid).value = ''; });
        } else {
          setStatus(statusId, false, data.error || 'Could not send to TV.');
        }
      } catch (e) {
        setStatus(statusId, false, 'Connection lost. Make sure the QR screen is still open on your TV.');
      }
    }
    async function pasteAddonUrl() {
      try {
        if (!navigator.clipboard || !navigator.clipboard.readText) {
          setStatus('addon', false, 'Long-press the text box above and tap Paste.');
          return;
        }
        const text = (await navigator.clipboard.readText() || '').trim();
        if (!text) {
          setStatus('addon', false, 'Clipboard is empty.');
          return;
        }
        document.getElementById('addonUrl').value = text;
        setStatus('addon', true, 'Pasted! Tap Send to TV to install.');
      } catch (e) {
        setStatus('addon', false, 'Long-press the text box above and tap Paste.');
      }
    }
    function sendAddon() {
      postJson('/api/addon', { url: document.getElementById('addonUrl').value }, 'addon', ['addonUrl']);
    }
    function sendDirectory() {
      postJson('/api/directory', {
        name: document.getElementById('dirName').value,
        url: document.getElementById('dirUrl').value
      }, 'directory', ['dirName', 'dirUrl']);
    }
    function sendIptv() {
      const mode = document.getElementById('iptvMode').value;
      let payload;
      if (mode === 'm3u') {
        payload = {
          mode: 'm3u',
          name: document.getElementById('iptvName').value,
          m3uUrl: document.getElementById('m3uUrl').value,
          epgUrl: document.getElementById('epgUrl').value
        };
      } else if (mode === 'xtream') {
        payload = {
          mode: 'xtream',
          name: document.getElementById('iptvName').value,
          serverUrl: document.getElementById('xtreamServer').value,
          username: document.getElementById('xtreamUser').value,
          password: document.getElementById('xtreamPass').value
        };
      } else {
        payload = {
          mode: 'blackout',
          name: document.getElementById('iptvName').value,
          serverUrl: document.getElementById('blackoutServer').value,
          serviceId: document.getElementById('blackoutServiceId').value,
          username: document.getElementById('blackoutUser').value,
          password: document.getElementById('blackoutPass').value
        };
      }
      postJson('/api/iptv', payload, 'iptv', []);
    }
  </script>
</body>
</html>
            """.trimIndent()
        }
    }
}
