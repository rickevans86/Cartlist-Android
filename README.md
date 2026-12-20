# Cartlist for Android

A standalone, installable Android project based on the Cartlist shopping-list website. It uses a local WebView UI with a native Android bridge for database encryption, file access, product imports and sync. There is no dependency on the hosted Cartlist site or a hosted database.

Application ID: `com.cartlist.android`. Android 8.0+ (API 26). Platform target/compile API 35.

## Build an APK

This is a **source project**, not a prebuilt APK. Open the project directory (the one containing `settings.gradle`) in Android Studio with JDK 17 and Android SDK Platform 35 installed. The project uses Android Gradle Plugin 8.7.3 and Gradle 8.9.

- Android Studio: use Build > Build Bundle(s) / APK(s) > Build APK(s) after syncing the project. If prompted for Gradle, install/select version 8.9.
- Command line: with Gradle 8.9, JDK 17 and Android SDK configured, use `gradle testDebugUnitTest assembleDebug`.
- Output: `app/build/outputs/apk/debug/app-debug.apk`. A debug build is installable for testing; use a stable release signing key for normal ongoing APK distribution.

The **Build and publish Android APK** GitHub Actions workflow tests and builds on main, then permanently signs the release APK, verifies the pinned signing certificate and uploads the APK and SHA-256 checksum directly to a versioned GitHub Release (no Actions artifact quota required). It does not overwrite an existing release: bump versionCode and versionName for future releases. The default runner is GitHub-hosted Ubuntu; use repository variable CARTLIST_RUNNER_LABEL or a manual workflow runner label such as github-actions-linux to use a compatible self-hosted Linux runner with Android dependency access and the gh CLI. Starting with v1.3.2, publication requires the permanent signing key in GitHub Actions secrets and the pinned certificate fingerprint. See [one-time signing setup and migration](docs/release-signing.md). Older debug APKs may require one backed-up migration; future releases use the same certificate. A Gradle wrapper is not included, so use installed Gradle 8.9 or generate a wrapper locally (`gradle wrapper --gradle-version 8.9`).

## First device: create the encrypted JSON locally

1. Install and open Cartlist.
2. Choose a strong database password of at least ten characters, preferably significantly longer. Record it somewhere safe. There is no password recovery.
3. Tap **Create local database**. This creates `cartlist.encrypted.json` in the app's private internal storage, on the device. No cloud account is needed.
4. Create lists, add items, edit prices, mark items purchased, use quantities, shops and totals. Offline manual entry works without any internet access. Product URL importing needs the internet and public metadata exposed by the retailer.
5. For a portable file, open **Cloud settings > Export encrypted JSON** and use the Android file picker to choose Downloads or Google Drive. The file stays encrypted.

## Connect Google Drive: recommended two-way synchronisation

1. Upload the exported encrypted JSON to Google Drive, if not already saved there.
2. On the first device open **Cloud settings > Connect writable Drive file**. Open the same file via the Drive storage provider in Android's system file picker, using an account that has edit permission. This does not depend on sharing it publicly.
3. Tap **Sync now**. If the local and cloud bytes are the same, Cartlist establishes the first shared version.
4. Share the file privately with each participant as an **Editor** in Google Drive. On a fresh installation, tap **Connect to existing Google Drive database** on the setup screen and choose the shared encrypted file (it may need to be added as a shortcut in My Drive to appear).
5. Enter the original database password, leave **Remember database key on this device** selected if desired, and tap **Connect database**. Cartlist verifies the encrypted file, saves a local copy, and establishes the common sync version without making an empty database. Existing installations can still connect through Storage and review any conflicts.
6. The Storage screen shows the last successful sync. Cartlist checks the cloud file on demand, after successful local edits and approximately once a minute while the app is open and unlocked. It also checks when the app resumes. It never requires cloud access to save locally.

Android's storage access framework is used for authenticated write access. Drive must expose a writable persistent document URI on your device. Some versions/accounts/providers may not support this. Actual Google Drive device-provider behavior must be verified on a device; a public sharing link does not grant the native app authenticated write permissions.

## Optional: public Google Drive link

1. Upload the encrypted JSON from the first device to Drive.
2. In Google Drive, share it as **Anyone with the link – Viewer** (not Editor).
3. Copy the file link.
4. In Cartlist, open **Cloud settings**, paste it in **Public Google Drive link**, then **Connect public link**.
5. Tap **Sync now** and choose **Use cloud version** if prompted.

This is a download-only mode. If you edit lists locally, Cartlist keeps local changes and indicates that they have not been uploaded. To push changes, connect the writable Drive document via the file picker, or manually export the encrypted file and update the existing Drive file (preserving its link). The public-link download may be blocked by Google Drive's download/login interstitials or access restrictions; use the file picker in that case.

## Sync conflicts and backups

Cartlist compares hashes of the encrypted local/remote file against the last common version. If only one file changed, it can pull or push; if both changed, or the first connection differs, it asks which version to keep. The replaced encrypted file is saved as a conflict backup. You can export this backup in Cloud settings. Export your own copies before resolving if you need to preserve different edits in both versions.

This version is whole-file sync, not a multi-writer transactional database or automatic item-level merge. The document provider cannot guarantee atomic compare-and-swap across devices. Avoid editing on two devices simultaneously; verify the sync status before switching. The file provider may cache uploads and downloads; the app verifies a write as far as the provider exposes it. No background sync occurs when the app is closed or locked.

## Security and data format

The file is a UTF-8 JSON envelope, e.g. fields `format`, `version`, `cipher`, `kdf`, `iterations`, `salt`, `iv`, `ciphertext`. Contents are encrypted/authenticated using AES-256-GCM, a 12-byte random nonce per encryption, 16-byte random password salt and PBKDF2-HMAC-SHA256 with 600,000 iterations. The database key and password are held in process memory while unlocked. With the optional Remember database key setting (selected by default), the password is encrypted with an AES-GCM wrapping key in Android Keystore, and only the encrypted password is stored in private app preferences. This permits automatic offline unlock on subsequent launches; anyone able to open the unlocked phone/app can access the lists. Storage > Forget saved unlock key or pressing Lock removes the remembered credential; pressing Lock also clears the native session. The remembered password is device-only, not in the database or Google Drive, and cannot be recovered after uninstall/Keystore loss. Keep the original password separately. The plaintext list state is held in the app UI memory when unlocked. Android backup is disabled. Local file updates use AtomicFile.

A publicly shared encrypted file can still be downloaded, deleted/replaced by someone with edit access, or subjected to offline password guessing. Use a strong unique password. Public sharing is not necessary when using the authenticated document picker. A secure backup is still recommended.

Product URLs are fetched directly from the device, without using the hosted Cartlist site. Only HTTPS public pages are imported. Some shops require JavaScript, login or block automated reads; manual entry is provided.

CSV export is intentionally plaintext and separate from the encrypted database. It may expose your list contents if shared publicly.

## Verification status

GitHub Actions builds and runs automated JVM and WebView-bridge tests before signing and publishing releases. Actual Android file-picker, Drive-provider and retailer behavior still requires device testing.

## Share from another app and update prices (v1.1.0)

On a product page in your Android browser, tap Share and choose **Cartlist**. Unlock if prompted, review the imported details and shopping list, then Save item. If the website cannot be read, the link remains available for manual entry. Unsaved shared URLs are queued in memory while Cartlist is running.

Tap **Update prices** in the selected shopping list to check its linked products. Cartlist changes only prices with a reliable exact offer and matching currency, preserves existing prices for unsuccessful/ambiguous results, shows progress and a per-product summary, and supports cancellation. Real shop prices still depend on the retailer exposing usable metadata.

## Built-in app updates (v1.6.0)

Cartlist is distributed directly from the public [GitHub Releases](https://github.com/rickevans86/Cartlist-Android/releases) page. The app checks the latest stable release at most once per 24 hours when opened; tap **Updates** to check manually. No account or token is required. Select Download and install to fetch the APK. The app validates the release asset name and size, SHA-256 checksum (and GitHub's digest when provided), package name, version code/name and matching installed signing certificate, then opens Android's installer. On Android 8+, the first update may require allowing Cartlist to install unknown apps; you can revoke this permission afterward. Android asks for final confirmation; the app cannot silently install updates. Updates with a different signer or older version are rejected. Users already on the permanently signed v1.4.0/v1.5.0 can install v1.6.0 directly from GitHub first, then use the updater for future versions. The updater does not send lists or database credentials to GitHub.

## Google Drive only (v1.6.0)

The Firebase account, invitations, dependency and active cloud-sync code have been removed. Locally cached shopping lists previously shared via Firebase are preserved as ordinary local lists; the obsolete account/snapshot metadata is omitted when saving. Firebase project data is not fetched or deleted. If you used Firebase, export a backup and sync any remote-only lists in the previous app before upgrading. Connect a writable encrypted Drive database through Storage for shared-file sync, or use local-only mode. Older versions may still use Firebase if configured; update all participating devices.
