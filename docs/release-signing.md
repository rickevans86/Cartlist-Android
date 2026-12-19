# Permanent Android release signing

Starting with v1.3.2, Cartlist releases must be signed by your permanent signing certificate. The package stays `com.cartlist.android`. The GitHub workflow builds an unsigned release APK, runs tests, signs using repository secrets, verifies the APK and checks its SHA-256 signing certificate against a pinned repository variable. No debug fallback is permitted. A disposable-key test is run in CI but its APK is deleted and never published.

## One-time setup (Windows)

Prerequisites: JDK 17 (keytool) and GitHub CLI (gh) on PATH. On Windows you can install GitHub CLI with `winget install --id GitHub.cli -e` and JDK 17 with `winget install --id EclipseAdoptium.Temurin.17.JDK -e`; reopen PowerShell. Log into GitHub using `gh auth login` with your repository owner account. Clone or update the repository, then from its root run:

```powershell
powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\setup-signing.ps1
```

The script prompts for a new keystore password, generates an RSA signing key in `$HOME\.cartlist-signing\cartlist-release.p12`, sets two repository Actions secrets and pins the public SHA-256 certificate fingerprint. It refuses to replace an existing pinned certificate or create a second key when remote signing settings exist. If uploads were incomplete, rerun with the original keystore and password; use `-RepairSecrets` only to reupload the verified original key. No private key or password is committed. Back up the .p12 to a secure location and record its password in your password manager. GitHub secrets cannot be retrieved as a backup.

Settings:
- **Actions secret** CARTLIST_KEYSTORE_BASE64: base64 of the password-protected PKCS12 file.
- **Actions secret** CARTLIST_KEYSTORE_PASSWORD: password for that file and the fixed `cartlist` alias.
- **Actions variable** CARTLIST_SIGNING_CERT_SHA256: SHA-256 digest of the DER public certificate, not the private file.

Repository settings: https://github.com/rickevans86/Cartlist-Android/settings/secrets/actions

After setup, run `gh workflow run android.yml --repo rickevans86/Cartlist-Android --ref main` or manually run Build and publish Android APK in GitHub Actions. If a build is already running with missing secrets, start a new run after it finishes. The first signed release is v1.3.2, named Cartlist-Android-1.3.2.apk plus checksum. A missing or mismatched signing identity blocks publication.

## One-time migration from old debug APKs

1. In Cartlist export the encrypted JSON database to a safe location outside app-private storage. Confirm that it is accessible and that you know the original database password. Sync to Drive if appropriate; retain a separate copy. Do not uninstall until these checks pass.
2. Download the permanently signed release. Old debug APKs have a different certificate, so Android may require uninstalling the existing app. Uninstalling removes all app-private data, saved key and persisted Drive permissions.
3. Install the signed APK. Use Connect to existing Google Drive database and select your backup or shared file. Enter the database password and enable Remember database key if desired. Verify the lists before discarding the backup.
4. For later releases, download the new signed APK and tap Update. With the same package ID, certificate and a higher versionCode, Android should retain local app data and saved settings. Keep the signing key unchanged. Never uninstall for ordinary upgrades.

Changing or losing the original signing key prevents ordinary in-place updates. Do not use a generated debug key as a replacement. If you have the exact previous signing key, a migration might be avoidable, but earlier releases used ephemeral debug keys and those keys were not retained by this project.

Restrict trusted maintainers and GitHub Actions workflow write access: workflow code on main can use repository secrets. Do not run untrusted code with signing secrets. No key is uploaded as an artifact.
