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
| Stable release signing and upgrade validation | Pending | Unassigned |

Next: install the published v1.1.0 debug APK, test offline creation,
export, two-device sync, conflicts and Drive file picker write permission. Do not
claim that real Google Drive syncing has passed before testing both devices.
 

Release: https://github.com/rickevans86/Cartlist-Android/releases/tag/v1.1.0
CI: https://github.com/rickevans86/Cartlist-Android/actions/runs/50434762595

| Firebase shared lists and account invitations | Implemented; CI build/rules tests pending; user project must be configured | ChatGPT |
| Firebase live two-device sync | Pending user Firebase configuration and device tests | Unassigned |

Firebase setup instructions: docs/firebase-setup.md. Rules: firestore.rules.
