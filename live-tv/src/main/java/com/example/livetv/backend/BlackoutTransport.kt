package com.example.livetv.backend

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.net.URI
import java.nio.charset.StandardCharsets.UTF_8
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.concurrent.TimeUnit
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Client-side implementation of the protocol observed in the Blackout Vault APK.
 * Use only with a backend you own or are explicitly authorized to access.
 * Compatibility mode mirrors the original APK's cleartext HTTP transport.
 * HTTP is unsafe on untrusted networks: the bootstrap key can be substituted by a
 * network attacker, which can undermine the subsequent AES-GCM channel.
 */
class BlackoutTransport(
    private val baseUrl: String,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    @Volatile private var aesKey: SecretKeySpec? = null
    @Volatile private var clientPublicKeyB64: String? = null

    init {
        val uri = URI(baseUrl)
        require(
            uri.scheme.equals("https", ignoreCase = true) ||
                uri.scheme.equals("http", ignoreCase = true)
        ) {
            "Backend URL must use HTTP or HTTPS"
        }
        require(uri.host != null) { "Invalid backend URL" }
    }

    /** Fetch /api/brand?v=3 and establish a fresh P-256 ECDH channel from its xk field. */
    fun bootstrap(): JSONObject {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/api/brand?v=3")
            .get()
            .build()
        val brand = executeJson(request)
        val xk = brand.optString("xk")
        require(xk.isNotBlank()) { "Backend response did not contain xk" }
        establishChannel(xk)
        if (!brand.optBoolean("found", true)) {
            throw IllegalStateException("Backend has not provisioned this application")
        }
        return brand
    }

    /** Perform the app's encrypted `op=pass` exchange using credentials supplied by the caller. */
    fun requestServicePass(serviceId: String, username: String, password: String): String {
        require(serviceId.isNotBlank() && username.isNotBlank() && password.isNotBlank())
        val response = encryptedPost(
            JSONObject()
                .put("op", "pass")
                .put("svc", serviceId)
                .put("u", username)
                .put("p", password)
        )
        return response.optString("pass").also {
            require(it.isNotBlank()) { "Backend did not issue a service pass" }
        }
    }

    /** Proxy an authorized backend API request through /api/x. `path` is relative to baseUrl. */
    fun proxyRequest(method: String, path: String, servicePass: String, body: String? = null): JSONObject {
        require(path.startsWith("/api/")) { "Only backend /api/ paths are accepted" }
        require(!path.startsWith("/api/x") && !path.startsWith("/api/brand"))
        val payload = JSONObject()
            .put("op", "req")
            .put("m", method.uppercase())
            .put("path", path)
            .put("pass", servicePass)
        if (body != null) payload.put("body", body)
        return encryptedPost(payload)
    }

    @Synchronized
    private fun establishChannel(serverKeyB64: String) {
        val serverBytes = decodeBase64(serverKeyB64)
        require(serverBytes.size == 65 && serverBytes[0] == 0x04.toByte()) {
            "Invalid uncompressed P-256 public key"
        }
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        val clientPublic = pair.public as ECPublicKey
        val params = clientPublic.params
        val point = ECPoint(
            BigInteger(1, serverBytes.copyOfRange(1, 33)),
            BigInteger(1, serverBytes.copyOfRange(33, 65))
        )
        val serverPublic = KeyFactory.getInstance("EC")
            .generatePublic(ECPublicKeySpec(point, params))

        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(pair.private)
        agreement.doPhase(serverPublic, true)
        val sharedSecret = agreement.generateSecret()

        // Exact one-block HMAC derivation observed in the client: HMAC("bv-x1", Z),
        // then HMAC(PRK, 0x01). This is not a general-purpose HKDF implementation.
        val extract = Mac.getInstance("HmacSHA256")
        extract.init(SecretKeySpec("bv-x1".toByteArray(UTF_8), "HmacSHA256"))
        val prk = extract.doFinal(sharedSecret)
        val expand = Mac.getInstance("HmacSHA256")
        expand.init(SecretKeySpec(prk, "HmacSHA256"))
        val key = expand.doFinal(byteArrayOf(1))
        aesKey = SecretKeySpec(key, "AES")

        val encodedPoint = ByteArray(65)
        encodedPoint[0] = 0x04
        putUnsigned32(clientPublic.w.affineX, encodedPoint, 1)
        putUnsigned32(clientPublic.w.affineY, encodedPoint, 33)
        clientPublicKeyB64 = encodeBase64NoWrap(encodedPoint)
    }

    private fun encryptedPost(payload: JSONObject): JSONObject {
        val key = aesKey ?: error("Call bootstrap() before encrypted requests")
        val clientPub = clientPublicKeyB64 ?: error("Missing client public key")
        payload.put("z", true)
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val encrypt = Cipher.getInstance("AES/GCM/NoPadding")
        encrypt.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
        val ciphertextAndTag = encrypt.doFinal(payload.toString().toByteArray(UTF_8))
        val envelope = JSONObject()
            .put("k", clientPub)
            .put("n", encodeBase64NoWrap(nonce))
            .put("c", encodeBase64NoWrap(ciphertextAndTag))

        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/api/x")
            .post(envelope.toString().toRequestBody(jsonMediaType))
            .header("User-Agent", "BlackoutVault-App/2.37 (Android)")
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code != 200) throw IllegalStateException("Encrypted API HTTP ${response.code}")
            val wire = response.body?.bytes() ?: error("Empty encrypted response")
            require(wire.size >= 12 + 16) { "Encrypted response is too short" }
            val decrypt = Cipher.getInstance("AES/GCM/NoPadding")
            decrypt.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, wire, 0, 12))
            var clear = decrypt.doFinal(wire, 12, wire.size - 12)
            if (response.header("X-Z") == "1") {
                clear = InflaterInputStream(ByteArrayInputStream(clear)).use { it.readBytes() }
            }
            return JSONObject(String(clear, UTF_8))
        }
    }

    private fun executeJson(request: Request): JSONObject = http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code} from backend bootstrap")
        JSONObject(response.body?.string() ?: error("Empty backend response"))
    }

    private fun putUnsigned32(value: BigInteger, destination: ByteArray, offset: Int) {
        val raw = value.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        raw.copyInto(destination, offset + 32 - raw.size)
    }

    private fun decodeBase64(input: String): ByteArray {
        return try {
            Base64.decode(input, Base64.DEFAULT)
        } catch (_: RuntimeException) {
            java.util.Base64.getMimeDecoder().decode(input)
        }
    }

    private fun encodeBase64NoWrap(bytes: ByteArray): String {
        return try {
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: RuntimeException) {
            java.util.Base64.getEncoder().encodeToString(bytes)
        }
    }
}
