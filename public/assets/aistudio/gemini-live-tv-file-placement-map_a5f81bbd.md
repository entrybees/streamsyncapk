# Gemini File Placement Map — Blackout Vault Live TV Integration

Use this map together with the individual Kotlin files from `blackout-live-tv-http-compat.zip`.
The ZIP's internal root folder is `bv-live-integration/`. Do **not** copy that root folder literally into the Kotlin package tree.

## 1. Target folder layout

For a typical Android project with an `app` module and a new library module named `live-tv`, create this structure:

```text
YourAndroidProject/
├── settings.gradle.kts
├── build.gradle.kts                  # existing root file; do not replace blindly
├── app/
│   ├── build.gradle.kts              # existing app file; merge dependency only
│   └── src/main/
│       ├── AndroidManifest.xml       # existing manifest; merge required config only
│       └── java/                     # your existing app source
│
└── live-tv/
    ├── build.gradle.kts              # use the supplied module Gradle file as a starting point
    └── src/main/
        └── java/
            └── com/
                └── example/
                    └── livetv/
                        ├── data/
                        │   ├── XtreamLiveModels.kt
                        │   └── XtreamLiveRepository.kt
                        ├── backend/
                        │   ├── BlackoutTransport.kt
                        │   ├── BlackoutServiceSession.kt
                        │   └── BlackoutGuideRepository.kt
                        └── playback/
                            └── Media3LivePlayback.kt
```

**Important:** `com.example.livetv` is only the placeholder package used by the supplied files. Gemini must inspect your app's real namespace/package and either preserve this package consistently or rename the package declarations and folders consistently. Do not guess your package name.

## 2. Exact source-file placement

| Supplied file | Destination inside `live-tv` | Responsibility |
|---|---|---|
| `XtreamLiveModels.kt` | `src/main/java/com/example/livetv/data/` | Channel/category data models |
| `XtreamLiveRepository.kt` | `src/main/java/com/example/livetv/data/` | Standard Xtream categories, channels and stream URL construction |
| `BlackoutTransport.kt` | `src/main/java/com/example/livetv/backend/` | Backend bootstrap, P-256 ECDH, HMAC-SHA256, AES-GCM request/response transport |
| `BlackoutServiceSession.kt` | `src/main/java/com/example/livetv/backend/` | Holds backend-issued service authorization and sends authorized requests |
| `BlackoutGuideRepository.kt` | `src/main/java/com/example/livetv/backend/` | Blackout-compatible guide endpoint adapter |
| `Media3LivePlayback.kt` | `src/main/java/com/example/livetv/playback/` | Hands a stream URL to an existing Media3 `ExoPlayer` |

Also supplied:
- `build.gradle.kts`: place at `live-tv/build.gradle.kts`, then align plugin/dependency versions with the host project.
- `README.md`: reference documentation; it does not belong in the Kotlin source tree.
- `ANDROID-CLEARTEXT-CONFIG.xml.txt`: instructions/snippet only; do not place this `.txt` file in `res/xml`. If cleartext compatibility is explicitly required, create a real `res/xml/network_security_config.xml` from the snippet and reference it from the manifest. Prefer HTTPS.

## 3. Gradle wiring

Gemini must inspect the project's existing Gradle setup before editing.

### `settings.gradle.kts`
Add the module include, preserving all existing settings:

```kotlin
include(":live-tv")
```

### `app/build.gradle.kts`
Add a project dependency inside the existing `dependencies` block:

```kotlin
implementation(project(":live-tv"))
```

Do not replace the app's Gradle file. Keep its existing plugins, SDK levels, flavors, signing setup and dependencies.

### `live-tv/build.gradle.kts`
Use the supplied module Gradle file as a starting point. Gemini must reconcile its Android Gradle Plugin, Kotlin, OkHttp and Media3 versions with the versions already used by the app. Avoid duplicate or conflicting Media3 versions; ideally use the same Media3 version as the app.

## 4. How the app should call the module

The intended flow is:

```text
Existing app service/account selection
             |
             v
Existing service URL + authorized account credentials
             |
             v
XtreamLiveRepository
    | categories()
    | channels()
    | liveUrls(channel)
             |
             v
Your existing Live TV screen / ViewModel
             |
             v
User selects a channel
             |
             v
Media3LivePlayback.play(existingExoPlayer, streamUrl, channelName)
```

For the proprietary backend path, keep it separate:

```text
Authorized backend base URL
          |
          v
BlackoutTransport.bootstrap()
          |
          v
BlackoutServiceSession.authenticate(...)
          |
          v
Backend-issued service pass
          |
          v
BlackoutGuideRepository / authorized backend requests
```

The backend transport is **not** required for ordinary Xtream channel listing and stream playback unless the service's configuration or authorization actually depends on that backend.

## 5. Integration constraints Gemini must follow

1. Inspect the existing project first. Identify namespace, package names, Gradle/AGP/Kotlin versions, min/target SDK, Media3 version, current player owner, navigation and service credential model.
2. Do not invent app classes, package names, endpoint response fields or API behavior.
3. Do not overwrite the existing player. `Media3LivePlayback` is a helper that receives the app's existing `ExoPlayer` instance.
4. Do not place credentials in source code, logs, BuildConfig constants, or committed configuration. Use the app's existing secure credential store.
5. Do not silently enable global cleartext traffic. Prefer HTTPS. If authorized compatibility testing requires HTTP, scope the exception to the specific host with Android Network Security Config and explain the risk.
6. Keep the Blackout backend transport separate from the standard Xtream repository.
7. Treat the supplied Blackout classes as a protocol-oriented starter, not a verified SDK. Confirm backend response formats against an authorized test environment.
8. Before implementing UI, show how the new repository and playback helper will connect to the app's actual architecture.
9. Work in small steps. After each step, list exact files changed and wait for confirmation.
10. Compile after integration and fix errors using the project's actual dependency versions.

## 6. Copy/paste prompt for Gemini

I am providing individual Kotlin files, not a complete project folder. Use the accompanying "Gemini File Placement Map" to understand where every file belongs.

First inspect my existing Android project. Do not start coding until you identify the actual app namespace/package, Gradle setup, Media3 version, current ExoPlayer owner, navigation structure, and service/account model.

Then:
- Propose the exact destination paths for each supplied file using my real package name.
- Tell me which directories to create.
- Tell me which Gradle files need a small merge, not wholesale replacement.
- Tell me whether the HTTP network security configuration is needed. Prefer HTTPS; never enable cleartext globally without explaining the security consequences.
- Integrate the standard Xtream live channel path first.
- Connect playback to my existing ExoPlayer instance.
- Add the Blackout-compatible backend and guide adapter only where my authorized backend integration requires them.
- Do not invent missing backend behavior or bypass authentication/subscription controls.
- Return only the next small set of complete files/edits at a time, with exact paths and instructions. Wait for my confirmation before proceeding.
