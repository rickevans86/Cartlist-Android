# Configure Firebase for Cartlist Android

Cartlist 1.2.0 uses your own Firebase project for optional shared shopping lists. Existing personal lists remain stored locally, encrypted with the original database password. A cloud account password is separate from this password.

## 1. Firebase console

1. Open https://console.firebase.google.com/ and select the Cartlist project.
2. In Project settings > Your apps, register the Android app with package name `com.cartlist.android`. Download `google-services.json` (no SHA fingerprint is needed for email/password auth).
3. In Build > Authentication > Sign-in method, enable **Email/Password**.
4. In Build > Firestore Database, create the default database in **production mode**. Choose a location appropriate for your household; the location cannot generally be changed later.
5. Open Firestore Database > Rules. Replace the default rules with the entire contents of the repository's [firestore.rules](../firestore.rules), then click **Publish**. Do not enable test mode or use an allow-all rule. The rules restrict access to members, owner-only invitations/removal, single-use codes with expiry, and valid product writes.
6. No server/service-account key is needed. Keep your Firebase console account and any service account credentials private. The Android configuration file is intended for the client, but only distribute it to your intended users.

Alternatively, if you use the Firebase CLI, run `firebase login` and then `firebase deploy --only firestore:rules --project YOUR_PROJECT_ID` from this repository. Review the selected project before deployment. Only the project owner/admin should deploy rules.

## 2. Cartlist app

1. Export a backup of your encrypted JSON before installing this update. Debug signing keys can vary between builds; an uninstall may be required if Android rejects the upgrade.
2. Install Cartlist 1.2.0. Unlock or create the encrypted local database.
3. In Storage, choose **Use local-only mode** if Drive file sync was previously enabled. Drive whole-file sync and Firebase shared-list sync are intentionally mutually exclusive.
4. Open **Sharing > Choose configuration file**, and select the downloaded `google-services.json` in Android's file picker.
5. Enter an email/password and choose **Create account**, or sign in with an existing account. Other participants must configure the same project and create their own accounts. They do not need your local database password.
6. Select a personal list, open Sharing, and tap **Share selected list**. Confirm the upload. The list is now a shared list. Wait for the status to indicate synchronisation.
7. Tap **Create one-use invitation code** and copy the code. Send it privately to the collaborator. It expires after seven days or when first redeemed. Create a new code for each person.
8. The collaborator opens Sharing, enters the code and taps **Join shared list**. Owner and editor can edit products and prices; the owner can remove members. An owner cannot delete an entire shared list in this version. Previously downloaded copies cannot be remotely erased.

## Sync and privacy

- Firebase is opt-in. Private lists are never intentionally uploaded.
- Shared list metadata and individual product documents are stored in Firestore using authenticated membership rules. They are encrypted locally and by the provider at rest, **not end-to-end encrypted**; the Firebase project administrator may access cloud data.
- Local updates are written to the encrypted JSON, along with the last common snapshot. A failed request leaves them pending. When reconnected, transactions reconcile updates per product field. Disjoint edits merge; if both change one field differently, keep the cloud value and make an encrypted backup of the preceding local state.
- Snapshot listeners request sync while the app is open and unlocked, with a periodic retry. Background/closed-app sync is not supported in this version.
- A removed collaborator loses cloud access. The existing encrypted offline copy is retained as a separate local list when the removal is detected. Owner/editor roles are implemented; read-only invitations are not yet supported.
- Disconnect account preserves local copies and stops Firebase sync; unsynced changes are not uploaded on disconnect. It does not delete cloud lists.
- Avoid sharing sensitive information in shopping lists. Firebase free-tier quotas and usage apply. Review usage in the Firebase console.
- Do not commit project configuration, private data, keys, or passwords to the repository.

## Validation

The CI workflow tests the merge engine, mock Android UI, and Firestore rules against the Firebase emulator before building/publishing the APK. Actual production access, device sign-in, invitation redemption and multi-device sync must be verified against your Firebase project after publishing the rules.
