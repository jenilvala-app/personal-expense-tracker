# Privacy Policy — Personal Expense Tracker

**Last updated:** December 25, 2026

Personal Expense Tracker is an offline-first Android app designed to help you record your UPI and Cash spending manually.

## Data we collect

- **No automatic collection:** This app **never** reads your SMS messages, notifications, contacts, location, or bank/UPI apps.
- **No analytics, ads, or tracking:** The app does not include advertising SDKs, analytics trackers, or third-party data brokers.
- **No developer server:** We do not operate any backend server and cannot see, read, or sell your financial entries.

## Where your data is stored

- **Guest mode:** All entries and categories are stored **only** on your phone in a local SQLite database. Android cloud auto-backup is turned off (`android:allowBackup="false"`). If you uninstall the app, clear app data, or lose your phone, your local data cannot be recovered.
- **Optional Google login & Drive backup:** If you choose to sign in with Google, the app requests **only** the `https://www.googleapis.com/auth/drive.appdata` permission. Your backup file (`expense_backup.json`) is stored inside your **own** private, hidden Google Drive App Data folder. The app cannot read or modify any other files in your Google Drive.

## Permissions used

- `INTERNET` — used solely for optional Google sign-in and syncing your backup file to your own Google Drive App Data folder.
- `POST_NOTIFICATIONS` — requested **only** if you turn on the optional daily spending reminder.
- `RECEIVE_BOOT_COMPLETED` — used solely to reschedule the daily reminder after a phone restart (when enabled).
- Biometric / screen lock — handled entirely by Android's system `BiometricPrompt` if you turn on optional App Lock; biometric data never leaves your device.

## Exporting and deleting your data

- You can export your entries to a CSV file at any time from **Settings → Export CSV**.
- You can permanently delete all entries and categories from both your phone and Google Drive using **Settings → Delete all data** (two confirmations).
- You can also revoke this app's access or remove its hidden App Data directly from your Google Account / Google Drive settings.

## Contact

For questions about this privacy policy, contact the app developer at the support email listed on the app's Google Auth consent screen or store listing.
