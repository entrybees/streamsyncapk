package com.example

import com.example.data.model.IptvSource
import com.example.data.remote.BlackoutAuthPhase
import com.example.data.remote.BlackoutBackendException
import com.example.data.remote.BlackoutBackendManager
import com.example.data.remote.IptvClient
import com.example.data.repository.LocalHouseholdRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets.UTF_8
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.DeflaterOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class BlackoutIntegrationUnitTest {

    @Test
    fun normalizeAndValidateBackendUrl_validatesSchemesAndHosts() {
        assertEquals(
            "https://backend.test:8443",
            BlackoutBackendManager.normalizeAndValidateBackendUrl("https://backend.test:8443/").getOrThrow()
        )
        assertEquals(
            "http://127.0.0.1:8080",
            BlackoutBackendManager.normalizeAndValidateBackendUrl("127.0.0.1:8080").getOrThrow()
        )
        assertTrue(BlackoutBackendManager.normalizeAndValidateBackendUrl("").isFailure)
        assertTrue(BlackoutBackendManager.normalizeAndValidateBackendUrl("javascript:alert(1)").isFailure)
        assertTrue(BlackoutBackendManager.normalizeAndValidateBackendUrl("file:///etc/hosts").isFailure)
    }

    @Test
    fun localHouseholdRepository_persistsBlackoutSourceAlongsideExistingTypes() = runBlocking {
        val tempFile = File.createTempFile("streamsync_blackout_repo_test", ".json")
        try {
            val repo1 = LocalHouseholdRepository(tempFile)
            repo1.saveIptvSource(
                userId = "local_device",
                existingId = null,
                name = "Test Blackout",
                sourceType = "blackout",
                serverUrl = "http://127.0.0.1:9999/",
                username = "demo_user",
                password = "demo_password",
                m3uUrl = "",
                epgUrl = "",
                serviceId = "svc_alpha"
            ).getOrThrow()

            repo1.saveIptvSource(
                userId = "local_device",
                existingId = null,
                name = "Standard M3U",
                sourceType = "m3u",
                serverUrl = "",
                username = "",
                password = "",
                m3uUrl = "http://127.0.0.1:9999/list.m3u8",
                epgUrl = ""
            ).getOrThrow()

            // Re-open repository from disk to verify persistence of sourceType & serviceId
            val repo2 = LocalHouseholdRepository(tempFile)
            val sources = repo2.observeIptvSources("local_device").first()
            assertEquals(2, sources.size)

            val blackout = sources.first { it.isBlackout }
            assertEquals("Test Blackout", blackout.name)
            assertEquals("blackout", blackout.sourceType)
            assertEquals("http://127.0.0.1:9999", blackout.serverUrl)
            assertEquals("svc_alpha", blackout.serviceId)
            assertEquals("demo_user", blackout.username)
            assertEquals("demo_password", blackout.password)

            val m3u = sources.first { it.sourceType == "m3u" }
            assertEquals("Standard M3U", m3u.name)
            assertEquals("", m3u.serviceId)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun blackoutEndToEnd_loginChannelsEpgFallbackAndSessionExpiryRecovery() = runBlocking {
        val mockServer = LocalMockBlackoutServer()
        mockServer.start()
        try {
            val manager = BlackoutBackendManager()
            val iptvClient = IptvClient(blackoutManager = manager)

            // 1. Discover services from /api/brand?v=3
            val services = manager.discoverServices(mockServer.baseUrl).getOrThrow()
            assertEquals(2, services.size)
            assertEquals("svc_guide", services[0].id)
            assertTrue(services[0].hasGuideFix)
            assertEquals("svc_empty", services[1].id)
            assertFalse(services[1].hasGuideFix)

            // 2. Verify login succeeds with valid credentials and fails cleanly with bad credentials
            val verified = manager.verifyLogin(
                rawBackendUrl = mockServer.baseUrl,
                serviceId = "svc_guide",
                username = "testuser",
                password = "testpass"
            ).getOrThrow()
            assertEquals("svc_guide", verified.id)

            val badLogin = manager.verifyLogin(
                rawBackendUrl = mockServer.baseUrl,
                serviceId = "svc_guide",
                username = "testuser",
                password = "wrong_password"
            )
            assertTrue(badLogin.isFailure)
            val badEx = badLogin.exceptionOrNull() as? BlackoutBackendException
            assertEquals(BlackoutAuthPhase.INVALID_CREDENTIALS, badEx?.phase)

            // 3. Load Blackout source via IptvClient -> BlackoutServiceSession + XtreamLiveRepository + BlackoutGuideRepository
            val blackoutSource = IptvSource(
                id = "src_blackout_1",
                name = "Mock Blackout TV",
                sourceType = "blackout",
                serverUrl = mockServer.baseUrl,
                serviceId = "svc_guide",
                username = "testuser",
                password = "testpass",
                enabled = true
            )
            val loaded = iptvClient.loadSource(blackoutSource).getOrThrow()
            assertEquals(1, loaded.categories.size)
            assertEquals("News", loaded.categories[0].name)
            assertEquals(3, loaded.channels.size)
            assertTrue(manager.isSessionActive(blackoutSource.id))

            val status = manager.sourceStatuses.value[blackoutSource.id]
            assertEquals(BlackoutAuthPhase.AUTHENTICATED, status?.phase)
            assertEquals(3, status?.channelCount)
            assertTrue(status?.hasGuideFix == true)

            // Channel 101: corrected guide (/api/guide ready=true)
            val ch101 = loaded.channels.first { it.epgChannelId == "101" }
            assertEquals("Evening World News", ch101.nowPlayingTitle)
            assertEquals(2, ch101.programs.size)
            assertTrue(ch101.streamUrl.endsWith("/live/testuser/testpass/101.ts"))
            assertTrue(ch101.fallbackStreamUrl.endsWith("/live/testuser/testpass/101.m3u8"))

            // Channel 102: corrected guide ready=false -> fallback to name-matched guide (/api/epg)
            val ch102 = loaded.channels.first { it.epgChannelId == "102" }
            assertEquals("Fallback Match Show", ch102.nowPlayingTitle)

            // Channel 103: empty guide items -> handled gracefully without crashing
            val ch103 = loaded.channels.first { it.epgChannelId == "103" }
            assertEquals("", ch103.nowPlayingTitle)
            assertTrue(ch103.programs.isEmpty())

            // 4. Simulate expired backend session (server returns HTTP 401 once) and confirm single auto re-auth succeeds
            mockServer.expireNextProxyCall.set(true)
            val passCountBefore = mockServer.passIssueCount.get()
            val refreshedGuide = manager.loadChannelGuide(
                source = blackoutSource,
                streamId = "101",
                channelName = ch101.name,
                forceRefresh = true
            ).getOrThrow()
            assertEquals(2, refreshedGuide.size)
            assertEquals(passCountBefore + 1, mockServer.passIssueCount.get())

            // 5. Clearing session drops in-memory authorization cleanly
            manager.clearSession(blackoutSource.id)
            assertFalse(manager.isSessionActive(blackoutSource.id))
            assertEquals(BlackoutAuthPhase.IDLE, manager.sourceStatuses.value[blackoutSource.id]?.phase)
        } finally {
            mockServer.stop()
        }
    }

    /**
     * Ephemeral loopback HTTP server implementing the Blackout P-256 ECDH + AES-GCM protocol
     * and mock Xtream player_api.php endpoints purely for local JVM unit testing.
     */
    private class LocalMockBlackoutServer {
        private val serverKeyPair: KeyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()

        private val serverPubB64: String = encodeUncompressedPublicKey(serverKeyPair.public as ECPublicKey)
        private val httpServer: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val passIssueCount = AtomicInteger(0)
        val expireNextProxyCall = AtomicBoolean(false)
        @Volatile private var activePass: String = ""

        val baseUrl: String
            get() = "http://127.0.0.1:${httpServer.address.port}"

        fun start() {
            httpServer.createContext("/api/brand") { ex ->
                try {
                    val services = JSONArray()
                        .put(
                            JSONObject()
                                .put("id", "svc_guide")
                                .put("name", "Guide Service")
                                .put("guide_fix", true)
                        )
                        .put(
                            JSONObject()
                                .put("id", "svc_empty")
                                .put("name", "Basic Service")
                                .put("guide_fix", false)
                        )
                    val body = JSONObject()
                        .put("found", true)
                        .put("xk", serverPubB64)
                        .put("services", services)
                        .toString()
                        .toByteArray(UTF_8)
                    ex.responseHeaders.add("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                } catch (t: Throwable) {
                    val msg = t.stackTraceToString().toByteArray(UTF_8)
                    ex.sendResponseHeaders(500, msg.size.toLong())
                    ex.responseBody.use { it.write(msg) }
                }
            }

            httpServer.createContext("/api/x") { ex ->
                val rawReq = ex.requestBody.use { it.readBytes() }.toString(UTF_8)
                val env = JSONObject(rawReq)
                val aesKey = deriveSessionKey(env.getString("k"))
                val nonce = Base64.getDecoder().decode(env.getString("n"))
                val ciphertext = Base64.getDecoder().decode(env.getString("c"))

                val decrypt = Cipher.getInstance("AES/GCM/NoPadding")
                decrypt.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(128, nonce))
                val clearJson = JSONObject(String(decrypt.doFinal(ciphertext), UTF_8))

                val op = clearJson.optString("op")
                val responsePayload: JSONObject = when (op) {
                    "pass" -> {
                        val u = clearJson.optString("u")
                        val p = clearJson.optString("p")
                        if (u != "testuser" || p != "testpass") {
                            ex.sendResponseHeaders(401, -1)
                            ex.close()
                            return@createContext
                        }
                        val nextPass = "ephemeral_pass_${passIssueCount.incrementAndGet()}"
                        activePass = nextPass
                        JSONObject().put("pass", nextPass)
                    }
                    "req" -> {
                        if (expireNextProxyCall.compareAndSet(true, false) ||
                            clearJson.optString("pass") != activePass
                        ) {
                            ex.sendResponseHeaders(401, -1)
                            ex.close()
                            return@createContext
                        }
                        handleProxiedPath(clearJson.optString("path"), clearJson.optString("body"))
                    }
                    else -> JSONObject().put("status", 400).put("body", """{"error":"unknown_op"}""")
                }

                val clearBytes = responsePayload.toString().toByteArray(UTF_8)
                val compressed = ByteArrayOutputStream().use { baos ->
                    DeflaterOutputStream(baos).use { it.write(clearBytes) }
                    baos.toByteArray()
                }
                val respNonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
                val encrypt = Cipher.getInstance("AES/GCM/NoPadding")
                encrypt.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(128, respNonce))
                val respCipher = encrypt.doFinal(compressed)
                val wire = ByteArray(respNonce.size + respCipher.size)
                respNonce.copyInto(wire, 0)
                respCipher.copyInto(wire, respNonce.size)

                ex.responseHeaders.add("X-Z", "1")
                ex.sendResponseHeaders(200, wire.size.toLong())
                ex.responseBody.use { it.write(wire) }
            }

            httpServer.createContext("/player_api.php") { ex ->
                val query = ex.requestURI.query.orEmpty()
                val json = when {
                    query.contains("get_live_categories") -> JSONArray()
                        .put(JSONObject().put("category_id", "10").put("category_name", "News"))
                        .toString()
                    query.contains("get_live_streams") -> JSONArray()
                        .put(JSONObject().put("stream_id", 101).put("name", "Global News HD").put("category_id", "10"))
                        .put(JSONObject().put("stream_id", 102).put("name", "Fallback Channel").put("category_id", "10"))
                        .put(JSONObject().put("stream_id", 103).put("name", "No Guide Channel").put("category_id", "10"))
                        .toString()
                    else -> JSONObject().put("user_info", JSONObject().put("auth", 1)).toString()
                }.toByteArray(UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, json.size.toLong())
                ex.responseBody.use { it.write(json) }
            }

            httpServer.start()
        }

        fun stop() {
            httpServer.stop(0)
        }

        private fun handleProxiedPath(path: String, body: String): JSONObject {
            val now = System.currentTimeMillis()
            return when {
                path == "/api/svc/login" -> {
                    val inner = JSONObject().put("base", baseUrl).toString()
                    JSONObject().put("status", 200).put("body", inner)
                }
                path == "/api/guide" -> {
                    val req = JSONObject(body)
                    val sid = req.optString("sid")
                    val inner = if (sid == "101") {
                        JSONObject()
                            .put("ready", true)
                            .put(
                                "items",
                                JSONArray()
                                    .put(
                                        JSONObject()
                                            .put("title", "Evening World News")
                                            .put("start", now - 600_000L)
                                            .put("end", now + 1_200_000L)
                                            .put("desc", "Top global headlines")
                                    )
                                    .put(
                                        JSONObject()
                                            .put("title", "Late Night Desk")
                                            .put("start", now + 1_200_000L)
                                            .put("end", now + 3_000_000L)
                                            .put("desc", "Overnight report")
                                    )
                            )
                    } else {
                        JSONObject().put("ready", false)
                    }
                    JSONObject().put("status", 200).put("body", inner.toString())
                }
                path.startsWith("/api/epg") -> {
                    val items = if (path.contains("Fallback")) {
                        JSONArray().put(
                            JSONObject()
                                .put("title", "Fallback Match Show")
                                .put("start", now - 300_000L)
                                .put("end", now + 1_500_000L)
                                .put("desc", "Matched by name")
                        )
                    } else {
                        JSONArray()
                    }
                    JSONObject().put("status", 200).put("body", JSONObject().put("items", items).toString())
                }
                else -> JSONObject().put("status", 404).put("body", "{}")
            }
        }

        private fun deriveSessionKey(clientKeyB64: String): SecretKeySpec {
            val clientBytes = Base64.getDecoder().decode(clientKeyB64)
            val params = (serverKeyPair.public as ECPublicKey).params
            val point = ECPoint(
                BigInteger(1, clientBytes.copyOfRange(1, 33)),
                BigInteger(1, clientBytes.copyOfRange(33, 65))
            )
            val clientPublic = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, params))
            val agreement = KeyAgreement.getInstance("ECDH")
            agreement.init(serverKeyPair.private)
            agreement.doPhase(clientPublic, true)
            val shared = agreement.generateSecret()

            val extract = Mac.getInstance("HmacSHA256")
            extract.init(SecretKeySpec("bv-x1".toByteArray(UTF_8), "HmacSHA256"))
            val prk = extract.doFinal(shared)
            val expand = Mac.getInstance("HmacSHA256")
            expand.init(SecretKeySpec(prk, "HmacSHA256"))
            return SecretKeySpec(expand.doFinal(byteArrayOf(1)), "AES")
        }

        private fun encodeUncompressedPublicKey(pub: ECPublicKey): String {
            val encoded = ByteArray(65)
            encoded[0] = 0x04
            putUnsigned32(pub.w.affineX, encoded, 1)
            putUnsigned32(pub.w.affineY, encoded, 33)
            return Base64.getEncoder().encodeToString(encoded)
        }

        private fun putUnsigned32(value: BigInteger, dest: ByteArray, offset: Int) {
            val raw = value.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
            raw.copyInto(dest, offset + 32 - raw.size)
        }
    }
}
