# Shared AI progress

| Task | Status | Contributor |
| --- | --- | --- |
| Android local-first Cartlist project | Implemented | ChatGPT |
| Multiple lists and URL product importing | Implemented | ChatGPT |
| Encrypted JSON, password unlock, export | Implemented | ChatGPT |
| Google Drive public read-only and SAF write mode | Implemented; device validation pending | ChatGPT |
| Sync decision, encrypted conflict backups | Implemented; provider validation pending | ChatGPT |
| GitHub CI and APK release workflow | Passed; v1.0.0 APK and checksum published | ChatGPT |
| Android device and real Drive end-to-end testing | Pending | Unassigned |
| Android Share target and linked-price refresh | Passed CI; v1.1.0 published; real-device testing pending | ChatGPT |
| Stable release signing and upgrade validation | Permanent signing configured and verified in v1.4.0; real upgrade pending | ChatGPT |

Next: install the published v1.2.0 debug APK, test offline creation,
export, two-device sync, conflicts and Drive file picker write permission. Do not
claim that real Google Drive syncing has passed before testing both devices.
 

Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.2.0
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50478001887

| Firebase shared lists and account invitations | CI passed; v1.2.0 published; user project must be configured | ChatGPT |
| Firebase live two-device sync | Pending user Firebase configuration and device tests | Unassigned |

Firebase setup instructions: docs/firebase-setup.md. Rules: firestore.rules.


| Google Drive first-run connection and device-only remembered unlock | CI tests and Android build passed; v1.3.0 published; provider testing pending | ChatGPT |

Next for v1.3.0: install on two Android devices, connect a writable shared Drive file directly at setup, verify wrong-password retry, restart/offline auto-unlock and Lock/Forget behavior. Verify two-way sync and existing conflicts.

Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.3.0
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50479968570


| BCF sale-price importer (chair 737304, gazebo 736388) | CI passed; v1.3.1 published; Android live BCF fetch pending | ChatGPT |

Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.3.1
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50548454487


v1.3.2: permanent signing required, no debug fallback. Owner must run scripts/setup-signing.ps1 and trigger main build; disposable signing test passed in CI; actual signed release and real two-release upgrade remain to be verified. See docs/release-signing.md.

CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50554827273 — tests, release build and disposable signing passed; production signing failed and publication skipped pending repository signing secrets.


| Optional BCF Club Price, club-price totals and refresh | CI tests and permanent signing passed; v1.4.0 published | ChatGPT |

v1.4.0: production APK signing configured and verified. Google Drive databases remain compatible; Firebase users must deploy updated Firestore rules before syncing items with club prices. Live retailer extraction/device testing pending.

CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50556973084 — release build and disposable-key tests passed; permanent signing failed; publication skipped.

| Temporary side-by-side v1.4.0 preview APK | Tests, build and signature passed; separate non-latest prerelease published; device testing pending | ChatGPT |

Preview: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.4.0-preview — permanent production signing not affected.


Owner confirmed the two release signing secrets and public certificate variable were entered manually. ChatGPT requested a fresh main build to validate the configured permanent signing identity. No signing credentials committed; validation and release publication pending.

CI run 50560270436 passed UI, Firebase emulator, JVM/build and disposable signing. Production signing failed before signing because CARTLIST_SIGNING_CERT_SHA256 was absent from repository Actions variables; owner must add the public certificate fingerprint as a repository variable (not a secret or environment variable) and retry. No production APK published. Existing preview remains available.

| Permanent v1.4.0 APK | Published and signature verified; real-device upgrade pending | ChatGPT |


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
