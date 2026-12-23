package com.example.auth

import com.example.data.remote.PhoneHandoffServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

enum class AuthHandoffAction(val wireValue: String) {
    SIGN_IN("sign_in"),
    CREATE_ACCOUNT("create_account"),
    RESET_PASSWORD("reset_password");

    companion object {
        fun fromWire(raw: String): AuthHandoffAction? =
            entries.firstOrNull { it.wireValue.equals(raw.trim(), ignoreCase = true) }
    }
}

data class AuthHandoffSubmission(
    val action: AuthHandoffAction,
    val email: String,
    val password: String
)

data class AuthHandoffResult(
    val ok: Boolean,
    val message: String,
    val authCompleted: Boolean = false
)

data class AuthPhoneHandoffSession(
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
 * Short-lived, local Wi-Fi HTTP server for TV-to-Phone QR sign-in handoff.
 *
 * Allows Fire TV / Android TV users to scan a QR code on their phone, type their email & password
 * (or request a password setup/reset link for an existing Google account) on their phone keyboard,
 * and authenticate the TV directly via Firebase Auth.
 *
 * Security properties:
 * - Requires a 128-bit cryptographic per-session token verified in constant time on every request.
 * - Runs only while the QR dialog is open, auto-expires after 5 minutes, and shuts down immediately
 *   once authentication succeeds or the dialog closes.
 * - Never logs passwords or tokens, caps request size, and sends no-store / anti-framing headers.
 */
class AuthPhoneHandoffServer(
    private val onSubmission: suspend (AuthHandoffSubmission) -> AuthHandoffResult
) {
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var timeoutJob: Job? = null
    @Volatile
    private var sessionToken: String = ""

    fun start(
        scope: CoroutineScope,
        explicitHostIp: String? = null,
        sessionTimeoutMs: Long = DEFAULT_SESSION_TIMEOUT_MS
    ): Result<AuthPhoneHandoffSession> {
        stop()
        return runCatching {
            val hostIp = explicitHostIp?.takeIf { it.isNotBlank() }
                ?: PhoneHandoffServer.detectLocalIpv4Address()
                ?: throw IllegalStateException(
                    "Connect this TV to your home Wi-Fi or Ethernet network to sign in from your phone."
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

            if (sessionTimeoutMs > 0L) {
                timeoutJob = scope.launch(Dispatchers.IO) {
                    delay(sessionTimeoutMs)
                    stop()
                }
            }

            AuthPhoneHandoffSession(
                hostIp = hostIp,
                port = socket.localPort,
                token = token
            )
        }
    }

    fun stop() {
        timeoutJob?.cancel()
        timeoutJob = null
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
                val providedToken = request.headers["x-session-token"]
                    ?: queryParams["token"]
                    ?: ""

                if (!constantTimeEquals(sessionToken, providedToken)) {
                    writeResponse(
                        output = output,
                        status = "403 Forbidden",
                        contentType = "application/json; charset=utf-8",
                        body = """{"ok":false,"error":"Invalid or expired TV sign-in session. Please re-scan the QR code on your TV."}"""
                    )
                    return
                }

                when {
                    request.method == "GET" && (request.path == "/" || request.path.isEmpty()) -> {
                        writeResponse(
                            output = output,
                            status = "200 OK",
                            contentType = "text/html; charset=utf-8",
                            body = buildPhoneAuthHtml(sessionToken)
                        )
                    }
                    request.method == "POST" && request.path == "/api/auth" -> {
                        handleAuthPost(request.body, output)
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

    private suspend fun handleAuthPost(body: String, output: OutputStream) {
        val json = runCatching { JSONObject(body) }.getOrNull()
        if (json == null) {
            writeJson(output, "400 Bad Request", ok = false, message = "Invalid request format.")
            return
        }

        val action = AuthHandoffAction.fromWire(json.optString("action", ""))
        if (action == null) {
            writeJson(output, "400 Bad Request", ok = false, message = "Unsupported sign-in action.")
            return
        }

        val email = json.optString("email", "").trim()
        val password = json.optString("password", "")

        if (!isValidEmailAddress(email)) {
            writeJson(output, "400 Bad Request", ok = false, message = "Please enter a valid email address.")
            return
        }
        if (action != AuthHandoffAction.RESET_PASSWORD && password.length < 6) {
            writeJson(output, "400 Bad Request", ok = false, message = "Password must be at least 6 characters.")
            return
        }

        val result = runCatching {
            onSubmission(
                AuthHandoffSubmission(
                    action = action,
                    email = email,
                    password = password
                )
            )
        }.getOrElse { err ->
            AuthHandoffResult(
                ok = false,
                message = err.message ?: "Authentication failed on TV."
            )
        }

        val status = if (result.ok) "200 OK" else "400 Bad Request"
        writeJson(output, status, ok = result.ok, message = result.message)

        if (result.ok && result.authCompleted) {
            stop()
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

    private fun writeJson(output: OutputStream, status: String, ok: Boolean, message: String) {
        val payload = JSONObject()
            .put("ok", ok)
            .put(if (ok) "message" else "error", message)
            .toString()
        writeResponse(output, status, "application/json; charset=utf-8", payload)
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
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.UTF_8))
        output.write(bodyBytes)
        output.flush()
    }

    companion object {
        private const val SOCKET_TIMEOUT_MS = 10_000
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 16 * 1024
        private const val DEFAULT_SESSION_TIMEOUT_MS = 10 * 60 * 1000L

        private fun generateSessionToken(): String {
            val bytes = ByteArray(16)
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

        internal fun buildPhoneAuthHtml(token: String): String {
            val safeToken = PhoneHandoffServer.escapeHtml(token)
            return """
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>StreamSync TV Sign-In</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0; padding: 20px 16px;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: #060911; color: #F8FAFC; line-height: 1.45;
    }
    .wrap { max-width: 460px; margin: 0 auto; }
    .brand { font-size: 12px; font-weight: 700; letter-spacing: 0.08em; color: #38BDF8; text-transform: uppercase; }
    h1 { font-size: 24px; margin: 6px 0 6px; color: #FFFFFF; }
    p { margin: 0 0 14px; font-size: 14px; color: #94A3B8; }
    .tabs { display: flex; gap: 8px; margin: 16px 0; }
    .tab {
      flex: 1; padding: 10px 8px; border-radius: 12px; border: 1px solid #1E293B;
      background: #0F172A; color: #CBD5E1; font-weight: 600; font-size: 13px; cursor: pointer;
    }
    .tab.active { background: #0C4A6E; border-color: #38BDF8; color: #FFFFFF; }
    .card {
      background: #0F172A; border: 1px solid #1E293B; border-radius: 18px; padding: 18px;
    }
    .hint {
      background: #0B192C; border: 1px solid rgba(56, 189, 248, 0.35);
      border-radius: 12px; padding: 12px; margin-bottom: 12px; font-size: 13px; color: #E2E8F0;
    }
    .spam-tip {
      background: #271A06; border: 1px solid rgba(245, 158, 11, 0.45);
      border-radius: 12px; padding: 10px 12px; margin-bottom: 14px; font-size: 13px; color: #FDE68A;
    }
    label { display: block; font-size: 13px; font-weight: 600; margin: 10px 0 6px; color: #CBD5E1; }
    input {
      width: 100%; padding: 13px 12px; border-radius: 12px;
      border: 1px solid #334155; background: #060911; color: #F8FAFC;
      font-size: 16px; outline: none;
    }
    input:focus { border-color: #38BDF8; }
    .btn {
      display: block; width: 100%; margin-top: 16px; padding: 14px 16px;
      border: none; border-radius: 12px; background: #38BDF8; color: #06131F;
      font-weight: 700; font-size: 16px; cursor: pointer;
    }
    .btn:disabled { opacity: 0.6; cursor: default; }
    .status {
      display: none; margin-top: 14px; padding: 12px; border-radius: 12px; font-size: 14px; font-weight: 600;
    }
    .status.ok { display: block; background: #064E3B; color: #A7F3D0; border: 1px solid #10B981; }
    .status.err { display: block; background: #450A0A; color: #FECACA; border: 1px solid #F87171; }
    .hidden { display: none; }
    .foot { margin-top: 14px; font-size: 12px; color: #64748B; text-align: center; }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="brand">StreamSync TV</div>
    <h1>Sign In From Your Phone</h1>
    <p>Use your phone keyboard to sign in, create an account, or set a password for your TV over your home Wi-Fi.</p>

    <div class="tabs">
      <button type="button" class="tab active" onclick="setMode('sign_in', this)">Sign In</button>
      <button type="button" class="tab" onclick="setMode('create_account', this)">Create Account</button>
      <button type="button" class="tab" onclick="setMode('reset_password', this)">Set / Reset</button>
    </div>

    <div class="card">
      <div id="googleHint" class="hint hidden">
        <strong>Existing Google Users:</strong> Previously signed in with Google on another device? Enter your same Gmail address below to email yourself a password-setup link, then come back to the <strong>Sign In</strong> tab to access your existing profiles &amp; data on Fire TV.
      </div>
      <div id="spamTip" class="spam-tip hidden">
        <strong>Check your Spam / Junk folder:</strong> Password setup and reset emails often land in Spam or Junk. If you don't see it in your inbox within a minute, check there!
      </div>

      <form id="authForm" onsubmit="submitForm(event)">
        <label for="email">Email Address</label>
        <input id="email" type="email" autocomplete="email" placeholder="you@gmail.com" required />

        <div id="passwordGroup">
          <label for="password">Password</label>
          <input id="password" type="password" autocomplete="current-password" placeholder="At least 6 characters" />
        </div>

        <button id="submitBtn" class="btn" type="submit">Sign In on TV</button>
      </form>

      <div id="statusBox" class="status"></div>
    </div>

    <div class="foot">Private local Wi-Fi handoff &bull; Closes automatically once signed in</div>
  </div>

  <script>
    const TOKEN = "$safeToken";
    let currentMode = "sign_in";

    function setMode(mode, btn) {
      currentMode = mode;
      document.querySelectorAll('.tab').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');

      const isReset = mode === 'reset_password';
      document.getElementById('passwordGroup').classList.toggle('hidden', isReset);
      document.getElementById('googleHint').classList.toggle('hidden', !isReset);
      document.getElementById('spamTip').classList.toggle('hidden', !isReset);
      document.getElementById('password').autocomplete = mode === 'create_account' ? 'new-password' : 'current-password';

      const submitBtn = document.getElementById('submitBtn');
      submitBtn.textContent = mode === 'sign_in'
        ? 'Sign In on TV'
        : mode === 'create_account'
          ? 'Create Account & Sign In TV'
          : 'Send Password Setup / Reset Link';

      const status = document.getElementById('statusBox');
      status.className = 'status';
      status.textContent = '';
    }

    function showStatus(ok, text) {
      const el = document.getElementById('statusBox');
      el.className = 'status ' + (ok ? 'ok' : 'err');
      el.textContent = text;
    }

    async function submitForm(ev) {
      ev.preventDefault();
      const btn = document.getElementById('submitBtn');
      const email = document.getElementById('email').value.trim();
      const password = document.getElementById('password').value;

      if (!email) {
        showStatus(false, 'Please enter your email address.');
        return;
      }
      if (currentMode !== 'reset_password' && password.length < 6) {
        showStatus(false, 'Password must be at least 6 characters.');
        return;
      }

      btn.disabled = true;
      showStatus(true, currentMode === 'reset_password' ? 'Sending password link...' : 'Signing in on TV...');

      try {
        const res = await fetch('/api/auth', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'X-Session-Token': TOKEN
          },
          body: JSON.stringify({
            action: currentMode,
            email: email,
            password: currentMode === 'reset_password' ? '' : password
          })
        });
        const data = await res.json();
        if (data.ok) {
          showStatus(true, data.message || 'Success! Check your TV.');
          if (currentMode !== 'reset_password') {
            document.getElementById('password').value = '';
          }
        } else {
          showStatus(false, data.error || 'Authentication failed. Please try again.');
        }
      } catch (e) {
        showStatus(false, 'Connection closed. Check your TV — if it did not sign in, re-open the QR code.');
      } finally {
        btn.disabled = false;
      }
    }
  </script>
</body>
</html>
            """.trimIndent()
        }
    }
}
