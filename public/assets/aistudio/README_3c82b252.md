# Live TV integration starter (Kotlin / Android / Media3)

This is a standalone starter module based on the client-side behavior reconstructed from the supplied Blackout Vault APK. It is not an official SDK and is not guaranteed to be compatible with every backend deployment.

## Security and authorization

- Use only with a backend you own or are explicitly authorized to access.
- `BlackoutTransport` supports the original APK's cleartext HTTP transport for protocol compatibility.
- Default base URL matches the supplied APK: `http://thetexan.blackoutvault.bid`. Override it for an authorized deployment or test server.
- **Security warning:** HTTP does not authenticate the `/api/brand?v=3` bootstrap key. A network attacker may replace the ECDH public key and undermine the encrypted channel. Do not use this mode on untrusted networks or with valuable credentials. Prefer HTTPS with valid certificate verification.
- No backend host, private key, app signing secret, service credential, or issued pass is embedded.
- `BlackoutServiceSession` keeps the issued pass in memory and exposes no bypass or token-forging path.
- The backend must provision your application and issue valid service authorization.

## Add to an Android project

1. Copy this directory into your project as a Gradle library module, for example `:live-tv`.
2. Include it in `settings.gradle.kts` and configure the Android/Kotlin plugin versions to match your project.
3. Change the namespace/package if needed.
4. Keep your existing Media3 player instance and call `Media3LivePlayback.play(player, url, title)` after the user selects a channel.
5. Supply service URL and credentials from your existing secure account store to `XtreamLiveRepository`.

Dependencies used by the module:

- OkHttp 4.12.0
- Media3 1.5.1 (align versions with the host app)
- Android `org.json`

## Standard Xtream live TV

```kotlin
val repo = XtreamLiveRepository(serverUrl, username, password)
val categories = repo.categories()
val channels = repo.channels()
val urls = repo.liveUrls(channels.first())
Media3LivePlayback.play(exoPlayer, urls.first(), channels.first().name)
```

If you want fallback between `.ts` and `.m3u8`, attempt the first URL and switch to the second only after a playback error. Avoid immediately switching on every transient network error.

## Authorized Blackout-compatible backend

```kotlin
val transport = BlackoutTransport("https://your-authorized-backend.example")
val brand = transport.bootstrap() // GET /api/brand?v=3; performs P-256 ECDH from xk
val session = BlackoutServiceSession(transport)
session.authenticate(serviceId, username, password) // encrypted op=pass; backend issues pass
val result = session.authorizedRequest("GET", "/api/your-authorized-endpoint")
```

`BlackoutGuideRepository` models the observed guide calls. Pass the backend-issued service pass into both guide methods; the APK wraps these requests with the same pass in the encrypted request envelope. The APK's `/api/guide` POST includes `svc`, `u`, `p`, `sid`, and `n`; it is only used for service IDs marked `guide_fix`. The fallback `/api/epg?name=...&n=...` is name-based. Both are sent through `/api/x` in this implementation, so the authorized server must support that routing behavior.

## Protocol details implemented

- Server bootstrap key `xk`: Base64 uncompressed P-256 point (65 bytes, `0x04` prefix).
- Client generates ephemeral `secp256r1` key pair and sends its uncompressed public point as Base64.
- ECDH shared secret, followed by the observed two-stage HMAC-SHA256 derivation (`HMAC("bv-x1", sharedSecret)`, then `HMAC(PRK, 0x01)`) to obtain a 32-byte AES key.
- AES/GCM/NoPadding, 12-byte random nonce, 128-bit tag.
- Request envelope `{k,n,c}`; encrypted JSON includes `z:true`.
- Response wire format: 12-byte nonce followed by GCM ciphertext+tag; `X-Z: 1` indicates zlib/deflate decompression.

This reproduces the observed client-side wire format, not the server implementation. The protocol as observed has no separate signature over the bootstrap public key. HTTPS certificate validation is therefore mandatory; do not disable it or accept user-installed certificates blindly in production. For a new system, prefer a documented, versioned protocol with authenticated key establishment.

## Known integration work remaining

- Align Gradle/AGP/Kotlin/Media3 versions with the host app.
- Add your UI, channel filtering, logo loading, category selection, EPG timeline, channel zapping and playback error handling.
- Confirm the exact authorized backend API contract and response timestamps in a test environment.
- Add certificate pinning only if you can safely maintain pin rotation and backup pins.
- Add tests against a mock server; never use production credentials in tests.
