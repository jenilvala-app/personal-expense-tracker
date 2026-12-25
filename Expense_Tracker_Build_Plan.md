# Personal Expense Tracker: Build Plan

## 0. Rules for the AI agent (Antigravity)

1. Read this whole file before writing code.
2. Build **one phase at a time**. Stop after each phase and wait for the owner to say "next".
3. After each phase, explain in simple English what was built and how to test it on an Android phone.
4. The owner's design file is in this project folder from the start. Read it before Phase 1 and follow it for every screen in every phase. Do not invent your own design. If you cannot find the file, or it does not cover a screen, ask the owner. Keep screen code separate from logic.
5. Do not add features that are not in this file. Ask first.
6. Do not break earlier phases. Run tests before saying a phase is done.
7. Never put passwords, keys or keystore files in Git.
8. If a package or Google setup step has changed, check the official docs and tell the owner.

---

## 1. Problem and goal

People buy many small things every day and forget to write them down. They do not know how much money they have left or where it went. Many apps lose all data when the app is deleted.

**Goal:** a simple Android app, made for India, that:

- adds a spend in a few seconds
- shows how much money is in **UPI** and in **Cash**
- shows spending for day, week, month, year and any date range
- keeps data safe with Google login, even after the app is deleted
- also works without login (Guest), with a clear warning
- works without internet

**Entries are added only by the user, by hand.** The app must never read SMS or notifications, and never connect to bank, UPI or any other apps. Do not ask for these permissions. The only outside connection is Google login and Drive backup, and only if the user chooses it.

**This app is first for Android users.** No iPhone app or shared accounts in version 1.

---

## 2. Words used

| Word | Meaning |
|---|---|
| Account | Where money is kept: `UPI` or `Cash` |
| Credit (CR) | Money coming in (salary, pocket money, gift) |
| Debit (DR) | Money spent |
| Transfer | Money moved between UPI and Cash (ATM withdrawal). Not a spend |
| Opening balance | Money you already have when you start the app |
| Guest | Using the app without login |

---

## 3. Tech choices

| Need | Choice |
|---|---|
| App | Flutter (Dart), Android first |
| Local database | SQLite using `drift` |
| Google login | `google_sign_in` (version 7.2 or newer) |
| Cloud save | Google Drive API, hidden **app data folder** |
| Drive packages | `googleapis`, `extension_google_sign_in_as_googleapis_auth` |
| Reminder | `flutter_local_notifications` |
| Charts | `fl_chart` |
| Export | `csv`, `share_plus` |
| Dates and money format | `intl` |

No own server is needed.

**Important for `google_sign_in` 7.x:** old examples on the internet will not work. Use `GoogleSignIn.instance`, call `initialize()` once, use `authenticate()` to log in, then ask for the Drive permission through `authorizationClient`.

---

## 4. Screens

1. **Welcome:** "Continue with Google" and "Use as Guest"
2. **First setup:** enter money now in UPI and in Cash
3. **Home:** UPI balance, Cash balance, total, spent today, recent entries, Add button
4. **Add / Edit entry**
5. **History:** all entries, search and filter
6. **Reports:** Day, Week, Month, Year, Custom
7. **Categories**
8. **Settings:** account, backup, reminder, export, delete data

---

## 5. Data model

All money is saved as a **whole number of paise** (₹10.50 = `1050`). Never use decimal (`double`) for money.

### `transactions`

| Field | Type | Note |
|---|---|---|
| id | text (UUID) | unique on every phone |
| type | text | `credit`, `debit`, `transfer`, `opening` |
| amount_paise | integer | more than 0; `opening` may be 0 |
| account | text | `upi` or `cash` |
| to_account | text, optional | only for `transfer` |
| category_id | text, optional | required for `debit` |
| note | text, optional | for example "tea" |
| date_time | datetime | when money moved; user can change it |
| created_at | datetime | |
| updated_at | datetime | used for sync |
| deleted | boolean | mark as deleted, do not remove at once |

### `categories`

| Field | Type |
|---|---|
| id | text |
| name | text |
| updated_at | datetime |
| deleted | boolean |

Default categories: Tea and Snacks, Food, Travel, Petrol, Grocery, Recharge and Bills, Study, Shopping, Health, Fun, Other. Default categories use **fixed IDs**, so two phones do not create copies.

---

## 6. Money rules

- **Account balance** = opening + credit + transfer in − debit − transfer out
- **Total money** = UPI balance + Cash balance
- **Total spent** = only `debit` entries. Transfer and opening are **not** spend.
- Balances are always calculated from entries. Do not store them separately.
- **Day:** 12:00 AM to 11:59 PM, phone's local time
- **Week:** Monday to Sunday
- **Month:** 1st to last day
- **Year:** January to December (calendar year)
- **Custom:** both start date and end date are included
- Show money in Indian format: `₹1,23,456.00`
- If a spend makes a balance go below zero, show a warning but allow saving.

---

## 7. Phases

### Phase 1: Project setup

**Build**
- New Flutter project with a fixed package name (ask the owner; it is hard to change later)
- Folders: `data/`, `domain/`, `features/`, `services/`, `ui/`
- Read the design file and set up its colors, fonts and common widgets as one shared theme
- Empty screens from section 4 with navigation, following the design file
- Git with a correct `.gitignore`

**Done when:** the app opens on a real Android phone and every screen can be reached.

### Phase 2: Database and money logic

**Build**
- Tables from section 5 and default categories
- Code to add, edit, delete and list entries
- Balance and total functions from section 6
- Unit tests

**Done when:** this test passes. Opening UPI ₹1,000 and Cash ₹500. Credit ₹2,000 to UPI. Transfer ₹300 from UPI to Cash. Spend ₹50 cash. Result: UPI ₹2,700, Cash ₹750, total ₹3,450, spent ₹50.

### Phase 3: Fast entry and Home

**Build**
- First setup screen for UPI and Cash money
- Home screen
- Add screen: number keyboard opens first; choose Spend, Money In or Transfer
- Category as tap buttons; note is optional
- Date and time set to now, can be changed (for forgotten spends)
- Last used account is already selected
- Edit, delete with **Undo**

**Done when:** a small spend can be saved in under 5 seconds, and data stays after closing the app.

### Phase 4: History and reports

**Build**
- History grouped by date, with search by note
- Filters: account, category, type
- Reports tabs: Day, Week, Month, Year, Custom
- Previous and next buttons
- Each report shows: total spent, total money in, spent by UPI, spent by Cash, spent by category, daily average
- Compare with the previous period ("₹200 more than last week")
- One simple chart

**Done when:** report totals match a hand calculation, including entries at 11:59 PM, 12:00 AM, and on the first and last day of a month.

### Phase 5: Google login and Guest

**Build**
- Welcome screen with both choices
- Guest choice shows this warning, with **OK, use as Guest** and **Login with Google**:

> **Warning:** You are using the app as a Guest. Your data is saved only on this phone. If you delete the app, clear app data, or lose your phone, **your data is gone forever.**

- Show a small "Guest: not backed up" line on Home
- Turn off Android auto backup (`android:allowBackup="false"`) so the app behaves as the warning says
- Google login asks only for the scope `https://www.googleapis.com/auth/drive.appdata`
- A Guest can log in later without losing entries
- Settings shows the logged-in email and a Log out button

**Done when:** both ways work, and a Guest who logs in keeps all old entries.

### Phase 6: Save to Google Drive and restore

**Build**
- One file, `expense_backup.json`, in Drive `appDataFolder`
- File contains: `schema_version`, `updated_at`, all categories, all entries (also deleted ones)
- Sync steps:
  1. Download the Drive file, if it exists
  2. Merge by `id`; the newer `updated_at` wins
  3. Save the result on the phone
  4. Upload the result
- Sync after login, when the app opens, a short time after a change, and on **Back up now**
- With no internet, keep working and sync later
- Show "Last backup: date and time" and any error
- Never replace a Drive file with empty data from a new install. Always download first.
- If the file is damaged or from a newer version, stop and show a message. Do not overwrite it.
- Log out: warn if something is not backed up. Then clear local data, so another person's account does not get it.

**Done when:** (1) add entries, wait for backup, delete the app, install again, log in: all data is back. (2) Entries added on two phones both remain. (3) An entry deleted on one phone does not come back.

### Phase 7: Reminder, export and safety

**Build**
- Daily reminder "Did you write today's spending?" at a time the user picks (default 9:00 PM), can be turned off
- Ask notification permission only when the reminder is turned on
- Add, rename and delete categories (old entries keep their category)
- Export to CSV for any date range
- Delete all my data: phone and Drive, with two confirmations
- Optional app lock using fingerprint or phone PIN (`local_auth`)

**Done when:** the reminder arrives, the CSV opens in a spreadsheet, and delete removes data from both places.

### Phase 8: Design check, test and release

**Build**
- Compare every screen with the design file and fix differences
- Test: no internet, big amounts, 5,000 entries, date change, small screen, login cancelled
- App icon, app name, privacy policy page
- Signed release APK and AAB
- Add the release SHA-1 in Google Cloud (and the Play signing SHA-1 if published on Play Store)

**Done when:** the release build (not only debug) can log in, back up and restore.

---

## 8. Steps the owner must do (the AI cannot do these)

Do these before Phase 5.

1. Open Google Cloud Console and create a project.
2. Enable **Google Drive API**.
3. Set up the OAuth consent screen: app name, support email.
4. Add the scope `drive.appdata`.
5. While in "Testing" mode, add your own email as a test user.
6. Create an **Android** OAuth client with your package name and SHA-1 (Antigravity can show you the command to get SHA-1).
7. Create a **Web** OAuth client. Put its client ID in the app as `serverClientId`. Without this, Android login fails.
8. Before giving the app to other people, move the consent screen to "Production".

If login shows "cancelled" though you did not cancel, check the package name, SHA-1 and Web client ID.

---

## 9. Important limits of Drive backup

- The backup is hidden. You will not see it as a normal file in Drive.
- Deleting the app **from the phone** does not delete the backup.
- Removing the app's data **from Google Drive settings** does delete it.
- Changes made without internet are not backed up until the next sync.
- You must log in with the **same email** to get the data back.

---

## 10. Final checklist

- [ ] Add spend, money in and transfer
- [ ] UPI, Cash and total balance are correct
- [ ] Day, week, month, year and custom reports
- [ ] Guest warning
- [ ] Google login
- [ ] Data returns after reinstall
- [ ] Works offline
- [ ] Reminder and CSV export
