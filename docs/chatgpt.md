# ChatGPT implementation record

Initial Android implementation: native Android Java host with bundled WebView UI,
multiple named shopping lists, editable product data, direct public HTTPS product
metadata retrieval and encrypted local JSON. AES-256-GCM with PBKDF2-HMAC-SHA256
(600,000 iterations), local atomic writes, password unlock, encrypted export,
public-link download mode, authenticated Android document-provider two-way sync,
hash-based conflict detection and encrypted conflict backup.

Verified in the original source workspace: Java syntax and XML syntax, JVM
cryptography round-trip, wrong-password and tampering rejection, sync decision
logic, JavaScript syntax and mock bridge list/storage behavior. Android SDK and
Gradle were unavailable in that workspace. Android app runtime, actual retailer
imports and Google Drive provider read/write have not yet been verified.

Repository initialization: configured GitHub Actions to test/build the debug APK
and publish versioned releases after a successful build on main. CI deliberately
avoids artifact upload quota and supports a configured runner label. Initial
distribution is debug-signed; stable signing is a follow-up.

Initial GitHub CI run failed in Android SDK setup because the action defaults to a retired `tools` package. ChatGPT replaced that default with explicit platform-tools, Android API 35 and Build Tools 34.0.0 packages and triggered a new run.

The corrected GitHub Actions run completed unit tests, Android compilation and release publication successfully. v1.0.0 includes the debug APK and SHA-256 checksum. Device/provider validation and stable signing remain pending.

## v1.1.0 — browser Share target and linked-price refresh

ChatGPT added an Android ACTION_SEND text/plain target, cold/warm intent handling, title-plus-URL extraction and a bounded in-memory pending share queue. Shared product links wait for password unlock, use the existing import/review flow, and avoid duplicate entries in the active list. Fixed malformed item-list selector option markup.

Added an Update prices action for the active list. Async per-link refresh uses the existing metadata parser; only explicit, same-currency, non-ambiguous prices change. Unavailable and uncertain prices are retained. Progress, cancellation, results, and local persistence are supported. Native share extraction tests and a mock native bridge UI regression test passed locally; actual browser Share and retailer results still require device testing. Version bumped to 1.1.0 (code 2).

GitHub Actions run 50434762595 passed share/price-refresh mock UI tests, Java unit tests and Android compilation, then published the v1.1.0 debug APK and checksum. Real-device browser-share flow, prices and signature-compatible upgrades remain unverified.

## v1.2.0 — Firebase shared lists

ChatGPT implemented optional runtime Firebase configuration from google-services.json, independent email/password accounts, private and shared list distinction, single-use seven-day invitation codes, owner/editor permissions, member revocation, and Firestore item-level synchronisation. The local encrypted database retains shared items and last common snapshots. Three-way transactional reconciliation merges unrelated edits and retains remote values for same-field conflicts with encrypted local backup. Firestore persistence is disabled to avoid plaintext cached shopping data on disk. Cloud data is access-controlled, not end-to-end encrypted. Drive file sync and Firebase are mutually exclusive. Added user setup guide and restrictive security rules with emulator tests. Mock UI regression tests passed; the production project has not been configured by ChatGPT.

CI run 50478001887 passed the mock Android UI, Firestore emulator security rules (outsider denial, one-use invitations, member revocation), Java unit tests and Android build. v1.2.0 debug APK and checksum published. User has downloaded the Firebase Android project configuration; production rules must be published in their console. Real-device and live-project validation remain pending.


## v1.3.0 — Google Drive start-up connection and remembered key

ChatGPT added a first-run choice between creating an encrypted local database and joining an existing writable Drive file via the Android document picker. A joining device verifies the supplied password and writes an encrypted local copy before establishing a common sync baseline; invalid passwords do not create a database. Optional remembered password is wrapped using Android Keystore AES-GCM and private preferences, enabling offline automatic unlock on restart. Explicit Lock and Storage > Forget saved unlock key clear it. Storage shows the last successful sync. Existing Firebase and public-link download-only options remain. No credentials are committed. Whole-file Drive conflict handling remains in use; no closed-app background sync or transactional merge. Mock UI tests including first-run join, wrong-password retry, and saved unlock passed; real Android Keystore/Drive behavior requires device testing.

GitHub Actions run 50479968570 passed the UI regressions, Firebase emulator rules, JVM tests and Android compilation; published the v1.3.0 debug APK and SHA-256 checksum. Release assets verified. Real device and provider validation pending.


## v1.3.1 — BCF price import fix

ChatGPT inspected both reported BCF pages in a browser on 2026-12-20. Their Product/Offer data uses a priceSpecification array (chair AUD 49.99, gazebo AUD 99.99 current and AUD 299.99 StrikethroughPrice). ProductImporter now accepts object and array price specifications, excludes non-current/member/per-unit specs, rejects distinct ambiguous active prices, preserves direct offer prices and labels BCF as the shop. Added JVM end-to-end parser fixtures based on the observed markup, including both products, ambiguous prices, member and old prices, and ordinary offers. Price import and Update prices share the parser. CI pending; actual Android HTTP fetch behavior remains unverified.

CI run 50548454487 passed UI regressions, Firebase emulator rules, JVM BCF parser tests and Android compilation. v1.3.1 APK and checksum published and verified. Android on-device BCF HTTP fetch still requires user testing.


## v1.3.2 — permanent release signing

ChatGPT configured the main workflow to assemble an unsigned release APK, verify signing with a disposable CI key (never published), sign with a stable PKCS12 key from GitHub Actions secrets, verify signature and pinned certificate SHA-256, and publish only that signed APK. Missing/mismatched keys block publication. Added Windows owner setup script and migration guide; keytool disposable local generation/export, YAML parsing and Bash syntax checked. GitHub connector cannot set secrets and local GitHub CLI is unauthenticated; owner must generate/retain the actual key and upload secrets using the script. Actual signed release and real-device upgrade pending.

Run 50554827273 passed UI, emulator, JVM, unsigned release APK compilation and disposable-key signing including wrong-fingerprint rejection. Production signing step failed; release publication skipped, as expected before owner provisions credentials. No signed release was published.


## v1.4.0 — Club Price

ChatGPT added optional clubPrice on items, BCF membership price-spec extraction plus explicit Club Price label in scoped product header, separate normal and club-eligible totals, editable club price, CSV and price refresh. Only reliable matching-currency prices update; ambiguous or incomplete club data retains earlier value, verified missing offer clears it. Existing encrypted data requires no migration, new field optional; Firebase supports optional field and updated rules (deploy rules before club-price sync). Tested mock UI for club-only refresh, ambiguity retention, editing and offer end. JVM fixtures are based on visible BCF product price/labels and synthetic structured markup, not a raw live HTTP capture; actual Android fetch needs testing. CI pending. Permanent release-signing requirements unchanged.

CI run 50556973084 passed UI regression tests, Firebase emulator rules, Android JVM tests and release APK build, and disposable signing tests. Production signing failed; release publication was skipped. No v1.4.0 APK published. Live BCF device validation is still pending.


## Temporary v1.4.0 preview

At owner's request ChatGPT built a side-by-side debug-signed preview on branch `preview/v1.4.0` (app ID `com.cartlist.android.preview`, label Cartlist Preview). UI/JVM tests, build, preview package ID and APK signature verification passed. Run 50559191327 failed only on Actions artifact storage quota; run 50559385400 published a separate non-latest prerelease with verified APK and checksum assets. Main production signing and normal app ID are unchanged. Import a copy of the encrypted backup; preview has separate application storage and credentials. Firebase may need a separate Android app configuration. Live BCF/device validation still pending.

Preview: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.4.0-preview
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50559385400


Owner confirmed the two release signing secrets and public certificate variable were entered manually. ChatGPT requested a fresh main build to validate the configured permanent signing identity. No signing credentials committed; validation and release publication pending.

CI run 50560270436 passed UI, Firebase emulator, JVM/build and disposable signing. Production signing failed before signing because CARTLIST_SIGNING_CERT_SHA256 was absent from repository Actions variables; owner must add the public certificate fingerprint as a repository variable (not a secret or environment variable) and retry. No production APK published. Existing preview remains available.


## v1.4.0 — permanent signed production release published

Owner added missing repository certificate variable. ChatGPT retried run 50560270436 (attempt 2, job 156011065089); UI, Firebase emulator, JVM tests, release build and disposable signing tests passed. Production signing and certificate verification passed, matching the owner's configured public SHA-256 fingerprint; v1.4.0 release and checksum assets verified uploaded, not a prerelease. No credentials committed. Old debug-signed installs may require a one-time migration after exporting encrypted data and confirming its password. Real-device update across two permanently signed releases and live BCF extraction, Drive/provider validation still pending. Firebase users must deploy updated rules before syncing club price.

Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.4.0
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50560270436


## v1.5.0 — retail and sale prices, Australian retailers

ChatGPT added optional retailPrice comparison amount while price remains the currently payable public price; clubPrice remains optional member-only sale price. Item rows show Retail Price and Sale Price where a comparison is present and Sale Price (club) for member-only discounts, estimated totals use the current public price with separate retail and club-sale estimates, editing/refresh/CSV preserve both. Structured StrikethroughPrice/ListPrice and explicit currency-matched compare-price metadata are accepted only when unambiguous and greater than current price; credit/instalment/promotional amounts are not parsed. Supercheap Auto tool kit 697978 live DOM showed JSON-LD 399.00 StrikethroughPrice and 198.00 current; regression fixture uses those values. Normalized retailer names for BCF, Supercheap Auto, Anaconda, Repco, Bunnings, Kmart, BIG W, Target, JB Hi-Fi, Officeworks, Harvey Norman, Woolworths, Coles; generic structured-price parsing and synthetic fixtures are included for the additional retailers, but no claim of live extraction on all sites. Local UI regression passed; full CI pending. Existing databases remain readable; Firebase users must deploy updated rules before syncing retailPrice. Permanent signing identity unchanged.


CI 50562895426 passed UI, Firebase emulator, JVM importer tests, APK build, disposable signing and permanent signing. v1.5.0 production release and checksum assets verified uploaded. Live Android extraction on the additional retailers and actual in-place upgrade remain pending; Supercheap Auto JSON-LD observed in browser. Firebase rules need deployment if used.
Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.5.0
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50562895426


## v1.6.0 — Drive-only sync and built-in GitHub updater

ChatGPT removed active Firebase UI, Java bridge, SDK dependencies, rules/config, account sync and related CI tests. Locally cached previously shared lists preserve IDs, names and items and become ordinary local lists; obsolete account and shared flags are stripped on save, no Firebase project data deleted or accessed. Google Drive writable file / public-link read-only modes and local storage remain. Public repo confirmed. Native updater checks latest stable GitHub release (manual Updates button and once-per-day foreground auto-check), validates exact asset names/URLs, HTTPS redirect hosts, bounded size, SHA-256 checksum and GitHub digest where present, APK package/version and signer equality with installed app, and hands off to Android installer with explicit user confirmation and one-time per-source permission if needed. Does not send lists/passwords or silently install. Permanent signing unchanged, versionCode 9. Local UI and Drive mock tests passed including legacy cache migration and updater button; pure release descriptor validation tests added; CI pending, real device install from v1.6.0 to later version still pending. Old Firebase remote-only data should be synced/exported in the previous version if applicable before upgrading.


CI 50565931954 passed UI and Drive regressions, JVM parser and update release validation tests, Android APK build, disposable signing and permanent signing. v1.6.0 verified as latest stable GitHub release with APK and SHA-256 assets uploaded. Installer and true in-app upgrade to a subsequent version are not device-tested; Google Drive provider end-to-end validation pending.
Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.6.0
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50565931954


## v1.6.1 — Android system bar overlap hotfix

ChatGPT addressed the reported Samsung screenshot showing the Cartlist toolbar under the status bar and scrolling content under the navigation bar. The previous listener padded the WebView itself, which did not reliably constrain the HTML viewport. A native FrameLayout now applies system-bar, display-cutout and IME insets to its own padding so the WebView is measured within safe bounds; it consumes the applied insets to avoid double spacing. Android 30+ uses dynamic insets and light system-bar icons over Cartlist green; earlier versions retain normal decor fitting. Explicit adjustResize supports keyboard use. Version 1.6.1 (code 10), same application ID and permanent signing; no database, Drive, product import or updater changes. CI pending; verify top toolbar touch targets, three-button and gesture navigation, keyboard and landscape on a real device. The user's prior screenshot is the reproduction; no Android device/emulator is available in the editing environment.

CI 50608489513 (job 156159222641) passed UI/Drive regression tests, JVM tests, Android APK compilation, disposable signing and permanent signing. Latest stable v1.6.1 release verified with APK and SHA-256 assets uploaded. Device verification of safe-area layout and actual in-app upgrade remains pending.
Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.6.1
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50608489513


## v1.6.2 — Anaconda full and Club price import

ChatGPT inspected the supplied Dune 4WD Kids Directors Camping Chair product page (BP90040808-multicoloured), confirming full AUD 89.99 and Club AUD 49.99. The live DOM has no Product JSON-LD; its named HTML microdata Offer has a direct price plus nested priceSpecification elements, including validForMemberTier. Added a narrowly scoped Anaconda microdata adapter for that observed structure, separating public price from membership price and ignoring an equal strikethrough price. It feeds the existing importer and linked-price refresh, preserving membership-only semantics. Conflicting offer blocks, duplicate metadata fields and nonmatching membership currencies are rejected as uncertain. Added reduced regression fixtures based on live markup including unrelated promotional prices and distinct retail comparisons. Version 1.6.2 (code 11), signing and storage unchanged. Actual Android HTTP response and on-device refresh still require testing; CI pending.

CI 51759887168 (job 160012369308) passed UI/Drive regression tests, JVM importer tests, Android compilation, disposable signing and permanent signing; latest stable v1.6.2 APK and checksum verified uploaded. Live Android fetch and refresh remain pending.
Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.6.2
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/51759887168


## v1.6.3 — Repco Boxing Day public sale and Auto Club labels

ChatGPT inspected the supplied Repco Oricom RVSL01 Smart RV Leveller (A5757905) on 26 Dec 2026. Live page showed AUD 149.25 public sale, 199 full price. Product JSON-LD retained 199 while Open Graph price was 149.25; product price markup had price__dollars has-promo and savings spans. A Repco-specific adapter now requires the matching product heading/SKU, scoped price spans, consistent AUD metadata and agreement with the structured offer before overriding the old public price. Conflicting unverified prices are not imported/refreshed. Explicit Auto Club/Member labels can populate membership-only prices, with synthetic tests based on indexed older Repco text (not a live member-offer HTML capture). Fixtures cover the observed sale, unrelated prices, conflicting metadata/price blocks and incorrect SKU. Version 1.6.3 (code 12); signing, storage and updater unchanged. Live Android HTTP and refresh remain unverified; CI pending.

CI 51851436844 (job 160304991566) passed UI/Drive regressions, JVM importer tests, Android compilation, disposable and permanent signing. Latest stable v1.6.3 verified with APK and SHA-256 assets uploaded. Actual Android fetch and refresh remain pending.
Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.6.3
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/51851436844
