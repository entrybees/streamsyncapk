# StreamSync Sideload / Fire TV Release Setup

This guide walks you through setting up permanent APK signing and automated GitHub Releases for **StreamSync Sideload** (Amazon Fire TV / Firestick, Android TV, and Android phones).

---

## Step 1: Generate Your Permanent `.jks` Signing Keystore (One-Time)

> **Important:** Generate this keystore **once** and back it up safely (for example, in a password manager or encrypted cloud backup). **Never commit the `.jks` file to Git.** Android only allows installing newer APKs over an existing installation when every release is signed with the exact same key.

Run this command on your computer (requires Java `keytool`, included with Android Studio / JDK 17+):

```bash
keytool -genkeypair -v \
  -keystore streamsync-release.jks \
  -storetype JKS \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias upload
```

When prompted:
- Choose a strong **Keystore Password** (you will save this as `KEYSTORE_PASSWORD`).
- Press **Enter** to reuse the same password for the key password (or choose a separate **Key Password** for `KEY_PASSWORD`).
- Fill in your name/organization prompts (or press Enter through optional fields) and type `yes` to confirm.

---

## Step 2: Base64-Encode the Keystore

Convert `streamsync-release.jks` into a single-line Base64 string so GitHub Actions can decode it securely at build time:

**macOS:**
```bash
base64 -i streamsync-release.jks | tr -d '\n' | pbcopy
```
*(Copied directly to your clipboard.)*

**Linux:**
```bash
base64 -w 0 streamsync-release.jks > keystore.b64
cat keystore.b64
```
*(Delete `keystore.b64` after pasting into GitHub Secrets.)*

**Windows (PowerShell):**
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("streamsync-release.jks")) | Set-Clipboard
```
*(Copied directly to your clipboard.)*

---

## Step 3: Add the GitHub Repository Secrets

In your GitHub repository:
1. Open **Settings → Secrets and variables → Actions**.
2. Click **New repository secret** and add these secrets:

| Secret Name | Value |
| :--- | :--- |
| `KEYSTORE_BASE64` | The single-line Base64 string from Step 2 |
| `KEYSTORE_PASSWORD` | The keystore password you chose in Step 1 |
| `KEY_ALIAS` | `upload` *(or whatever `-alias` you used in Step 1)* |
| `KEY_PASSWORD` | The key password from Step 1 (same as `KEYSTORE_PASSWORD` if you pressed Enter) |
| `GOOGLE_SERVICES_JSON` | Paste the full contents of your downloaded `google-services.json` *(needed when AI Studio omits `app/google-services.json` from GitHub sync or to keep it out of a public repo)* |

---

## Step 4: Configure In-App GitHub Update Checks

Open `app/src/main/java/com/example/update/UpdateConfig.kt` and set `GITHUB_UPDATE_REPO` to your repository slug:

```kotlin
object UpdateConfig {
    const val GITHUB_UPDATE_REPO: String = "your-username/streamsync-sideload"
}
```

Once set, StreamSync automatically checks `https://api.github.com/repos/{owner}/{repo}/releases/latest` once per launch and whenever you tap **Check for Updates** in **Settings → Account & Sources**.

---

## Step 5: One-Time Firebase Console Check (Shared Project)

Because this fork shares your existing Firebase project (`gen-lang-client-0444090368`) and Firestore database (`ai-studio-android-0f625593-cdf0-491f-ba33-100eb4db7fc1`):

1. **Enable Email/Password Sign-In:** In **Firebase Console → Authentication → Sign-in method**, make sure **Email/Password** is enabled.
   - Existing family members who previously signed in with Google can tap **Forgot / Set Password (Existing Google Users)** on Fire TV, enter their same Gmail address, set a password from the reset link, and immediately sign in to access their existing profiles, add-ons, IPTV sources, and watch history.
2. **(Optional) Register Your Sideload App + Keystore SHA-1 for "Continue with Google":**
   *(Email/Password sign-in, Phone QR sign-in, and Firestore sync already work immediately with zero SHA-1 registration. Only do this if you also want the optional "Continue with Google" button to work on sideloaded Google TV / Android devices.)*
   1. Print your release keystore's **SHA-1** (and **SHA-256**) fingerprint:
      ```bash
      keytool -list -v -keystore streamsync-release.jks -alias upload
      ```
      Copy the line starting with `SHA1:` (e.g. `AA:BB:CC:...`).
   2. Open **Firebase Console** → select project **`gen-lang-client-0444090368`** → click the **gear icon → Project Settings**.
   3. Scroll down to **Your apps** → click **Add app → Android**.
   4. Enter Android package name: **`com.aistudio.streamsync.mvdwrq`** (app nickname e.g. `StreamSync Sideload`), paste your **`SHA1:`** fingerprint into the signing certificate field, and click **Register app**.
      - *(Optional: also add your `SHA-256` fingerprint under that app's **SHA certificate fingerprints** section.)*
   5. Click **Download `google-services.json`** and replace `app/google-services.json` in this repo (Firebase automatically includes both your Play Store app `com.aistudio.streamsync.vqrmkp` and your Sideload app `com.aistudio.streamsync.mvdwrq` inside the same downloaded file).
   6. Commit and tag a new release — **"Continue with Google"** will now authorize on sideloaded Google TV and Android devices signed with `streamsync-release.jks`.

---

## Step 6: Tag and Publish a Release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` (for example, `versionCode = 50` and `versionName = "50.0"`), then commit and push to `main`:
   ```bash
   git add app/build.gradle.kts
   git commit -m "Bump version to 50.0"
   git push origin main
   ```
2. Create and push a matching `v*` tag:
   ```bash
   git tag v50.0
   git push origin v50.0
   ```
3. GitHub Actions (`.github/workflows/release-apk.yml`) will automatically:
   - Decode your keystore in a temporary runner directory,
   - Build the signed APK (`./gradlew :app:assembleRelease`),
   - Attach **`StreamSync-v50.0.apk`** (with SHA-256 checksum) to a new GitHub Release.

You can also trigger a build manually anytime from the GitHub **Actions → Build & Publish Signed Release APK → Run workflow** button.
