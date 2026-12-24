# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Flows is a single-module Android app (`:app`, application id `app.flowsbudget`; Kotlin package and namespace `com.gokhan.goflows`) for tracking personal finances. The product name is **Flows** everywhere users see it (`app_name`, translations, store listings, Drive folder, file names); "GoFlows" survives only in code identifiers and storage names, which must not be renamed: `applicationId` `app.flowsbudget` (a new id is a new Play Store app; it was `com.gokhan.goflows` before the first Play upload), the Kotlin package and namespace, SharedPreferences / DataStore / Room file names (renaming loses users' data) and the Firebase project. It is written in Kotlin with Jetpack Compose and Material 3. It uses Room for transactions and categories, DataStore for settings, Firebase for Auth and Firestore, and CameraX, ML Kit text recognition and the ML Kit document scanner for scanning receipts. Code comments are mainly in Turkish; keep writing them in Turkish. User-facing text is never hard-coded: it goes into string resources with a translation for every supported language (see "Languages (i18n)" below).

Toolchain: AGP 9.x, Kotlin 2.2 with KSP (used for the Room compiler), compile and target SDK 37, min SDK 26, Java 11. Versions are in `gradle/libs.versions.toml`. Some dependencies (Firebase BoM, core-splashscreen, document scanner) are hard-coded in `app/build.gradle.kts`. The Gradle configuration cache and the build cache are both on (`gradle.properties`).

## Commands (Windows / PowerShell)

```powershell
.\gradlew.bat assembleDebug                 # build the debug APK
.\gradlew.bat installDebug                  # install on a connected device or emulator
.\gradlew.bat testDebugUnitTest             # JVM unit tests
.\gradlew.bat testDebugUnitTest --tests "com.gokhan.goflows.ui.screen.ReceiptOcrTest"           # one class
.\gradlew.bat testDebugUnitTest --tests "com.gokhan.goflows.ui.screen.ReceiptOcrTest.*german*"  # one method (wildcard; names use backticks)
.\gradlew.bat connectedDebugAndroidTest     # instrumented tests (needs a device)
.\gradlew.bat lintDebug                     # Android lint (config: app/lint.xml)
```

`app/google-services.json` is required for the build because the `com.google.gms.google-services` plugin is applied. R8 keep rules are in `app/src/main/keepRules/rules.keep`, not in `proguard-rules.pro`.

## Architecture

The code is in a few large files rather than many small layers. Use Grep to navigate instead of reading whole files:

- **The main app UI** is split across files in `ui/screen/`, all in the same package. Shared top-level helpers are `internal` so every file can use them:
  - `GoFlowsMainScreen.kt`: the `GoFlowsMainScreen` composable (all app state, persistence `LaunchedEffect`s, navigation) and the currency-change dialogs
  - `MainModels.kt`: `GoFlowsColors` (the other screens use it too), the UI models (`TransactionItem`, `TransactionCategory`, `DashboardCardType`, etc.), the category icon mapping (`subCategoryIcon`) and the `TransactionItem` ↔ `TransactionEntity` mappers (`toRoomEntity` / `toUiItem`)
  - `Formatting.kt`: `formatCurrency`, `CurrencyPreference` and the amount helpers
  - `PeriodAndDates.kt`: `BudgetPeriod` and the date helpers
  - `BudgetCalculations.kt`: `computeMonthBudgetSnapshot`
  - `LocalPersistence.kt`: the SharedPreferences JSON encoders and decoders
  - `MainChrome.kt`: the top bar, the bottom bar, the AI button and the AI menu
  - `DashboardScreen.kt` (Genel Bakış), `ReportsScreen.kt` (Raporlar), `BudgetScreen.kt` (Bütçe, limits, savings), `TransactionsScreen.kt` (İşlemler) and `TransactionEditor.kt` (the transaction editor and the category pickers)
  
  `DefaultCategoriesSeederTest` reads `MainModels.kt` as text to check the icon mapping; update its path if that mapping moves.
- **`ui/screen/ReceiptOcr.kt`** handles receipt scanning:
  - pure parsing logic: `ReceiptTextAnalyzer`, `CurrencyDetector`, `parseAmount`, `parseReceiptText` (totals, VAT/KDV, deposits, discounts, currency and locale detection, merchant name, purchase date `extractReceiptDate`, category + built-in subcategory `detectReceiptCategory` / `ReceiptCategoryGuess`). The category comes from the known chain (`KNOWN_MERCHANTS[].guess`), then the merchant name, then the header/footer rows without amounts (`CATEGORY_RULES`), then strong full-text signs (`FULL_TEXT_RULES`: fuel types, table number); item rows never decide it. `KnownMerchant.rowOnlyTokens` count on a receipt only as the whole row ("SOK" is the Turkish street abbreviation). Guessed subcategory ids must exist in `DefaultCategoriesSeeder` (checked by `ReceiptOcrCategoryTest`).
  - Android glue: `ReceiptOcrManager`, `enhanceForOcr`, and the `ReceiptScanScreen` composable
  
  The parsing logic has no Android dependencies, which is why the JVM tests in `app/src/test/.../ui/screen/ReceiptOcr*Test.kt` can test it directly. Keep new parsing code free of Android dependencies so it can still be unit-tested.
- **`ui/screen/SettingsScreen.kt`** is backed by `settings/SettingsPreferences.kt`. `SettingsPreferences` stores everything in the `goflows_settings` DataStore, and `SettingsUiState` holds the matching defaults. The `BalancePrivacy.hidden` global snapshot state makes `formatCurrency` mask amounts.
- **`data/local/`** contains the Room database `GoFlowsDatabase` (per-user file, version 3) with its `categories`, `subcategories`, `transactions`, `accounts`, `assets` and `asset_trades` tables. Schemas are exported to `app/schemas/` (Room Gradle plugin); every version bump needs a `Migration` in `GoFlowsDatabase.ALL_MIGRATIONS` and a case in `androidTest/.../GoFlowsDatabaseMigrationTest`. Run that test by installing both APKs with `adb install -r` and `am instrument`; `connectedDebugAndroidTest` uninstalls the app and wipes emulator data. `DefaultCategoriesSeeder` seeds the built-in categories on startup. A category's `nameKey` is a string-resource name, which `CategoryNameResolver` resolves through `getIdentifier`. Custom categories have no resource, so their `nameKey` is the raw user-entered name. If you add a seeded category or subcategory, also add its key to every `tools/i18n/<lang>.tsv` and run `generate.ps1`.
- **`data/viewmodel/TransactionViewModel.kt`** is the only ViewModel (an `AndroidViewModel` that opens the database itself, with no DI).

### How data is persisted (read this before changing persistence)

State lives in `GoFlowsMainScreen` as Compose state, and `LaunchedEffect` blocks save it:
- Transactions: on first composition, the legacy JSON in the user's SharedPreferences (`transactions_json`) is migrated into Room by `initializeTransactions`. After that, every change to the in-memory list is written to **both** SharedPreferences JSON and Room. The Room write goes through `syncTransactions`, which writes only the rows that changed.
- Category limits, savings target and contributions, and profile fields are saved only in the user's SharedPreferences. A new user starts with no category limits and a savings target of 0.
- Some settings are kept both in the user's SharedPreferences and in the DataStore (currency, language). `LaunchedEffect` bridges in `GoFlowsMainScreen` keep the two copies in sync.
- The Genel Bakış cards and the spending suggestion pager compute their values from user data. They use `computeMonthBudgetSnapshot`, the same calculation as the Bütçe screen. Don't put hard-coded sample amounts back into the dashboard.
- The spending suggestion card (`ui/screen/SpendingSuggestionCard.kt`) shows daily / weekly / monthly bar charts of variable (non-recurring) spending against a dashed suggested limit, and slides right to left on its own every 5 s (an endless pager; manual swipes still work, and it stays still when system animations are off). The limits come from `data/budget/SpendingSuggestions.kt` (pure Kotlin, unit-tested): when a savings goal is set and not yet reached, up to 20 % of the period's income (minus what was already put into savings this period, capped at what is left to the goal) is set aside before the safe daily limit is computed. Web and iOS use the same rules.

### Cloud sync (Firestore) and account deletion

- Firestore is the source of truth; Room, SharedPreferences and Compose state are the local copy. The shared data model and security rules live in the Flows_Web repo (`docs/veri-modeli.md`, `firestore.rules`); keep `data/cloud/CloudModels.kt` (pure Kotlin, unit-tested) in step with them and only add fields.
- `CollectionMirror` / `DocMirror` (pure, tested via `MirrorDiff`) do the two-way sync. On a device's first sync per collection (`cloud_synced_<collection>` in the user's prefs) they wait for a server snapshot, the cloud wins and only local-only records are uploaded; afterwards remote deletes are mirrored. Room data (custom categories, accounts, assets, trades) syncs in `TransactionViewModel.startCloudSync`; screen state (transactions, budget, contributions, shared settings) in `ui/screen/CloudSyncEffects.kt`.
- Assets are written to Room with `upsertAssetsInPlace` (`@Upsert`): `REPLACE` would delete the row and CASCADE its trades. When two devices add the same asset (source + symbol + currency) with different ids, every client keeps the same canonical one (`AssetDedup`: earliest `createdAt`, then smallest id) and moves the duplicate's trades onto it (`InvestmentDao.replaceAsset` / `mergeAssetInto`); a remote delete of an asset that still has a same-key twin moves its trades instead of cascading them. `CollectionMirror` never counts a record it could not apply as known (`MirrorDiff.knownAfterApply`).
- `budget/current` and `settings/preferences` are written field by field (`CloudModels.budgetPatch` with `update`, `settingsPatch` with merge) against the last known cloud value, and `DocMirror` merges a pending local edit with an incoming cloud value per field (`mergeBudget`, `mergeSettings`), so an offline change never overwrites fields another device changed.
- Deleted auto-recorded recurring entries (`auto_…`) are kept in `autoRecordDismissals/{id}` as well as the local DataStore list, so other devices don't recreate them; auto-recording waits until the transactions' server snapshot and that collection have arrived (`AutoRecordSyncState`). Its listener and writes fail quietly, because the collection's rules may not be published yet. A transaction from another device whose custom category has not arrived yet gets a placeholder category (`CloudModels.PLACEHOLDER_NAME`) that is never uploaded and is removed when unused.
- Account deletion (Ayarlar → Hesap → Hesabı sil): re-authenticate (password, Google or Apple; for Apple the access token is revoked just before the user is deleted), stop sync, `CloudSyncRepository.deleteAllUserData` (writes `deletingAt`, deletes every subcollection, then the profile), delete the Firebase user, then `UserDataStore.deleteLocalData`.
- Google sign-in uses `GoogleSignInHelper` (Credential Manager with `GetSignInWithGoogleOption`; the old `GoogleSignIn` API is gone from play-services-auth 22). It needs `default_web_client_id`, which the google-services plugin only generates once SHA-1 fingerprints are added in the Firebase console and `google-services.json` is downloaded again; without it the button shows `google_giris_yapilandirilmadi`.
- Apple sign-in uses Firebase's `apple.com` `OAuthProvider` web flow (`AuthUserManager.signInWithApple`, Custom Tab; `pendingAuthResult` is checked first). It needs the Apple provider enabled in the Firebase console with an Apple Services ID, Team ID, Key ID and private key; a closed tab (`ERROR_WEB_CONTEXT_CANCELED`) stays silent.
- CI: `.github/workflows/android.yml` builds, runs unit tests and lint, and checks that `strings_app.xml` matches the TSVs.

### Currency and country

- `data/currency/CurrencyModels.kt` (pure Kotlin, unit-tested) defines `AppCurrency` (41) and `AppCountry` (61; country → number-format locale + default currency). New entries go at the end of the enum (stored order), and `AppCurrency.byUsage` holds the picker order; keep both in step with Flows_iOS and Flows_Web. Arabic and Hebrew countries use an English locale tag (`en-AE`, `en-SA`, `en-IL`) so amounts stay in Latin digits. The same file has `ExchangeRates.convert` (cross rates via the base). `ExchangeRateRepository` fetches daily rates from open.er-api.com (no key; attribution "ExchangeRate-API"), caches them in the `goflows_rates` prefs and refreshes when older than 12 h.
- Every transaction keeps its own `currencyCode`; its `amount` is in that currency. The main currency (`currency` pref, parsed with `AppCurrency.fromSetting`) is only for totals. `GoFlowsMainScreen` builds `displayTransactions` (amounts converted to the main currency, original in the transient `originalAmount`) and passes it to every screen. Write paths must go through `originalOf(item)` so a converted display copy is never saved.
- Category limits, savings target/current and contributions are stored in the main currency. Changing the main currency (`requestMainCurrencyChange` → `MainCurrencyChangeDialog`) always converts them, and optionally converts all transactions permanently.
- `CurrencyPreference.main` / `.locale` drive `formatCurrency`; `formatOriginalCurrency` shows a record in its own currency.

### Accounts and transfers

- `data/accounts/Accounts.kt` (pure Kotlin, unit-tested): `AccountType`, `AccountBalances.compute` (opening balance ± income/expense/transfers, converted into each account's currency) and `total` (net worth in the main currency).
- Accounts live in the Room `accounts` table (`AccountEntity`, `AccountDao`, `TransactionViewModel.accounts`). The account with id `default` is created on first start in the main currency, cannot be deleted or archived, and its blank name shows as "Main account". Every older transaction belongs to it. Accounts with records can only be archived. Accounts are included in the JSON backup (`accounts_json`).
- A transfer is a `TransactionType.TRANSFER` row: `accountId` and `amount`/`currencyCode` on the sending side, `transferToAccountId` and `transferToAmount` (in the target account's currency) on the receiving side, category `TransactionCategory.TRANSFER` (hidden seeded category `transfer`). Transfers are never income or expense: totals, budgets, limits and reports filter on `INCOME`/`EXPENSE`, so keep that pattern and never treat "not income" as expense.
- UI: `ui/screen/AccountsScreen.kt` (accounts screen, account editor, `TransferEditorDialog`, `AccountPickerField`, `LocalAccounts`); the dashboard `ACCOUNTS` card opens it. Changing the main currency with "convert records" converts only the accounts that were in the old main currency, together with their records.

### Investments (gold, stocks, crypto)

- `data/investments/Investments.kt` and `PriceParsers.kt` (pure Kotlin, unit-tested): `Position.of` (average-cost method; a sell realizes profit), `MetalCatalog` (country-dependent gold/silver products), `StockMarkets` (Yahoo suffix per `AppCountry`, used to rank search results), `InvestmentValuation` and the JSON parsers for every price source.
- `PriceRepository` fetches prices from keyless sources and caches them in the `goflows_prices` prefs (15 min): altinkaynak.com `/public/Gold` (Turkey; Turkish number format, `Alis` = valuation, `Satis` = suggested buy price), gold-api.com (troy ounce; falls back to USD + exchange rate when a currency is unsupported), CoinGecko (crypto, searched by id) and Yahoo Finance `chart`/`search` (stocks, funds; GBp/ZAc are converted to GBP/ZAR). Yahoo is unofficial and its terms restrict commercial use, so keep it behind `PriceSource.YAHOO` so it can be swapped. Requests carry only symbols and currency codes, never user data.
- Room tables `assets` (unique `source` + `symbol` + `currencyCode`; a gold asset stores the catalog id as `symbol`, its name is resolved from string resources) and `asset_trades` (CASCADE on delete). A trade is in the asset's currency; with `accountId` set, `cashAmount` (in the account's currency) moves money out of or into that account through `tradeMovements`. Trades never count as income or expense.
- UI: `ui/screen/InvestmentsScreen.kt` (portfolio, add dialog with metal list / stock search / crypto search, `TradeEditorDialog`, `AssetDetailDialog`); the dashboard `INVESTMENTS` card opens it. Investments are in the JSON backup (`investments_json`).
- Dialogs with text fields use `KeyboardAwareDialog` (same slots as `AlertDialog`): it follows the IME animation with `imePadding` and shrinks only the content, so the buttons stay above the keyboard.

### Budget period, upcoming payments and notifications

- `BudgetPeriod.startDay` (global Compose state, from the `budgetStartDay` setting) shifts every month grouping: `yearMonthOf(millis)` returns the *budget period* a timestamp belongs to, and `periodLengthDays` / `dayIndexInPeriod` / `formatPeriodRange` back the Bütçe, İşlemler and Raporlar screens. The tab content sits in `key(BudgetPeriod.startDay)`, so a change rebuilds it.
- `data/reminders/UpcomingPayments.kt` (pure Kotlin, unit-tested) computes due recurring expenses within `storyHorizonDays` ("Yaklaşan Ödemeler" setting). The dashboard Ödemeler card and `notifications/ReminderWorker` (WorkManager, every 6 h plus `runNow` after data changes) both use it.
- The daily reminder (Ayarlar → Bildirimler, 19:00–23:30, on by default at 21:00; skipped when the user entered a record that day, auto-recorded `auto_…` entries don't count) runs on the device: `notifications/DailyReminderWorker` is a one-time WorkManager job that re-enqueues itself for the next day (`DailyReminderSchedule.nextTriggerMillis` / `isDue`, pure and unit-tested) and shows the notification through `DailyReminder.handle`. `MainActivity` calls `DailyReminderWorker.sync` on start and whenever the switch or time changes; A `setAndAllowWhileIdle` alarm (`DailyReminderAlarm`, no exact-alarm permission) makes it arrive on time in Doze; the WorkManager job stays as the fallback and `DailyReminder.handle` is locked and marks the day, so it shows once. `ReminderTimeChangeReceiver` re-schedules both on time-zone or clock changes and re-arms the alarm after reboot or an app update. Tapping it opens the new-expense editor (`GoFlowsNotifications.ACTION_ADD_EXPENSE` → `LaunchRequests`). Android 13+ notification permission is asked once on the first main-screen entry (`NotificationPermissionOnce`). The old FCM path (`DailyReminderService`) is harmless and kept.
- `testdata/budget-fixtures.json` is the budget test data shared with Flows_Web and Flows_iOS (same content in every repo; Android is the reference). `BudgetFixturesTest` reads the copy in `app/src/test/resources` and checks that it matches `testdata/`; update both together.
- Budget alerts (80 % / 100 % of a category limit) are posted from a `LaunchedEffect` in `GoFlowsMainScreen`; already-sent alerts and reminders are remembered in the user's prefs (`notified_budget_alerts`, `notified_payment_reminders`). Channels and posting live in `notifications/GoFlowsNotifications.kt`; the toggles are `budgetAlertsEnabled` / `paymentRemindersEnabled` in `SettingsPreferences`.

### Auth and app entry

- `data/auth/AuthUserManager.kt` wraps Firebase Auth (email/password sign-in and registration, password reset) and writes `users/{uid}` documents to Firestore. `ui/screen/LoginScreen.kt` uses it.
- `MainActivity` (`com.gokhan.goflows.MainActivity`) installs the system splash screen and runs the `GoFlowsApp` stage machine: `Splash` → `Login` → `Main`. If Firebase already has a signed-in user, the app skips `Login` and goes straight to `Main`. Logout returns to `Login`. `GoFlowsMainScreen(userId, onLogout)` sits inside `key(userId)`, so switching accounts rebuilds all of its state.

### Languages (i18n)

The app ships in 13 languages: English (default, `values/`), Turkish (`values-tr/`), German, French, Spanish, Portuguese (`values-pt/`, written for Brazil), Italian, Polish, Japanese, Korean, Simplified Chinese (`values-b+zh+Hans/`, tsv `zh-Hans`), Traditional Chinese (`values-b+zh+Hant/`, tsv `zh-Hant`) and Dutch (`values-nl/`). `AppLanguage.fromTag` splits Chinese by script, then region (zh-TW/HK/MO → Traditional); `AppLanguage.speechTag` gives the speech recognizer a region tag (zh-CN, zh-TW, zh-HK) because script-only tags are often not recognized. `zh-Hant.tsv` was produced from `zh-Hans.tsv` with OpenCC (s2twp, Taiwan wording) and then corrected by hand, so edit both when a Chinese text changes. `res/xml/locales_config.xml` and `localeFilters` in `app/build.gradle.kts` list them.

- `i18n/AppLanguage.kt`: `AppLanguage` is the in-app language choice (or SYSTEM). On API 33+ it is the system per-app locale (`LocaleManager`); below that it is stored in the `goflows_device` prefs and applied through `MainActivity.attachBaseContext`. A change recreates the activity.
- `txt(R.string.x, args)` / `txtPlural(R.plurals.x, count, args)` resolve strings anywhere, including outside Compose (workers, notifications, enum labels). `Strings.bind(activity)` runs in `MainActivity.onCreate`; background code calls `Strings.ensure(context)` first. Enum labels hold a `@StringRes` and resolve it in a getter, never at class load.
- Dates use `formatLocalized(skeleton, millis)` (best pattern for `Strings.locale`); percentages use `formatPercent`. Currency and country names come from `java.util.Currency` / `Locale` display names. Stored settings keep their old storage strings (`AppCurrency.storageName`, `AppCountry.storageName`).
- **Translations live in `tools/i18n/<lang>.tsv`** (`key<TAB>text`; plural forms as `key#one`, `key#few`, `key#many`, `key#other`). `tr.tsv` defines the key set. After editing, run `powershell -File tools\i18n\generate.ps1`. It regenerates every `strings_app.xml` and fails on missing or extra keys and on placeholder mismatches. Do not edit `strings_app.xml` by hand. Without PowerShell (Linux), compile `tools/i18n/I18nTool.java` with `javac` and run `java -cp <classes> I18nTool xml tools/i18n/<lang>.tsv app/src/main/res/<values-folder>/strings_app.xml tools/i18n/tr.tsv` for each of the thirteen languages; the folders are listed in `generate.ps1` (and in the CI step in `.github/workflows/android.yml`). A new user-facing string needs a key in all thirteen TSVs. Chinese and Japanese/Korean have only `#other` plural forms.
- `voice/VoiceExpenseParser.kt` (pure Kotlin, unit-tested) parses spoken expenses with keyword tables per language. Receipt parsing has keywords for all supported languages. `ReceiptScript.choose` picks the ML Kit model (Latin, or Japanese / Korean / Chinese from Play Services, downloaded on first use, with Latin as fallback) from the UI language, the country setting and the main currency.
- New users get the country and currency of the device region (`AppCountry.deviceDefault()`; USA / USD if it is unsupported).
- Play Store listings are in `fastlane/metadata/android/<locale>/`.

### Themes and app lock

- `ui/theme/AppThemes.kt`: `ThemeMode` (SYSTEM / LIGHT / DARK) and 10 `AppTheme`s (EMERALD is the default; its dark palette is the original design), each with a dark and a light `ThemePalette`. `ThemeState` (Compose snapshot state, stored in the `goflows_device` prefs, so per device and not in backups) gives the active palette; `MainActivity` loads it before the first frame and follows it for the system bars and window background.
- Screens never hard-code UI colors: use `GoFlowsColors` (`background`, `surface`, `card`, `cardActive`, `divider`, `textPrimary`, `textSecondary`, `accent`, `onAccent`). `green` / `red` / `orange` / `blue` mean income / expense / warning / info in every theme, so use `accent` for brand chrome (buttons, selection, focus) and `green` only for income or "good" values. Text on `accent` is `onAccent`; text on income/expense fills is white. For a fixed accent (gold, account types) use `themed(dark, light)` so it stays readable on light backgrounds. Do not cache a theme color in `remember {}`. Camera and photo viewers stay black/white on purpose.
- `security/AppLock.kt`: optional app lock (Ayarlar → Gizlilik) with `androidx.biometric` (`BIOMETRIC_WEAK or DEVICE_CREDENTIAL`). It locks on a cold start and after 60 s in the background (shorter trips to the gallery or camera do not lock); `AppLockScreen` covers the main screen without discarding its state. `MainActivity` is a `FragmentActivity` for `BiometricPrompt`, and `Theme.GoFlows` has an AppCompat parent because the Android 8 fingerprint dialog needs it.

### Backups (file, email, Google Drive)

- The JSON backup comes from `onCreateBackup` in `GoFlowsMainScreen`; Ayarlar → Hesap → Yedekleme ve Dışa Aktarma shares it as a file, emails it to the profile address (`emailTextFile`, mail apps only through a `mailto:` selector; the manifest `<queries>` lists `SENDTO mailto`) or uploads it to Google Drive.
- `data/backup/DriveApi.kt` (pure Kotlin, unit-tested) talks to Drive REST v3 with the `drive.file` scope only: backups go to a visible `Flows` folder (a folder from the old name `GoFlows` is renamed on first use, so older backups stay listed), and the app can see only the files it created. `DriveBackup.kt` gets the access token through `Identity.getAuthorizationClient` (play-services-auth) before every call and never stores it; the connected account email and the last Drive backup time live in the user's own prefs.
- The backup JSON is built in one place, `ui/screen/BackupJson.kt`: `buildBackupJson` (from screen state) and `buildBackupJsonFromStorage` (from the user's prefs and Room, for background work). Web and iOS read this format, so only add fields.
- Automatic Drive backup (Ayarlar → Hesap → Yedekleme, switch `drive_auto_backup` in the user's prefs): `data/backup/DriveBackupWorker` runs once a day while charging and on an unmetered network, skips if the last backup is under 20 h old, and gets the token silently (`DriveBackup.authorizeSilently`, pinned to the connected account). If Google needs consent again it sets `drive_auto_needs_consent` and Ayarlar shows a warning; a manual Drive backup renews it. Automatic files are named `Flows-auto-…json` (older `GoFlows-auto-…` files count too) and only those are pruned to the newest `DriveBackup.AUTO_KEEP` (7); manual backups are never deleted. `GoFlowsMainScreen` calls `DriveBackupWorker.sync` on start, so switching accounts re-schedules or cancels it. Android's own cloud backup (`data_extraction_rules.xml`, end-to-end encrypted only) stays on until transactions sync to the cloud.
- Drive needs setup in the Google Cloud project `flowsbudget`: enable the Google Drive API, configure the OAuth consent screen, and add an Android OAuth client for `app.flowsbudget` with the SHA-1 of every signing key (debug, upload and Play app signing). Without it, connecting shows `drive_baglanti_hatasi` and logs the cause under the `DriveBackup` tag.

### Per-user local data

`data/local/UserDataStore.kt` keeps each Firebase user's local data separate. Each user gets their own SharedPreferences (`goflows_prefs_<uid>`) and their own Room file (`goflows_<uid>.db`). `GoFlowsDatabase.getInstance(context, userId)` and `TransactionViewModel.factory(application, userId)` take the uid. Older builds stored this data in the shared `goflows_prefs` and `goflows.db`. `claimLegacyDataIfNeeded` moves that legacy data, once, to the first user who signs in, and the move must run before the database is opened. The `goflows_settings` DataStore (currency, language, etc.) stays shared across the device.

## Lint

`app/lint.xml` adds a project-wide opt-in for `androidx.camera.core.ExperimentalGetImage`. Kotlin's `@OptIn` does not satisfy lint's `UnsafeOptInUsageError` check for `ImageProxy.getImage()`.

## Git kuralı

Her değişiklikten sonra git add ile ilgili dosyaları ekle, commit at ve git push yap. .idea/, .kotlin/ ve local.properties commit'e girmesin.

## Dil

Kullanıcıyla konuşurken Türkçe yanıt ver.
