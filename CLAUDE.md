# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

GoFlows is a single-module Android app (`:app`, package `com.gokhan.goflows`) for tracking personal finances. It is written in Kotlin with Jetpack Compose and Material 3. It uses Room for transactions and categories, DataStore for settings, Firebase for Auth and Firestore, and CameraX, ML Kit text recognition and the ML Kit document scanner for scanning receipts. The UI is mainly in Turkish, and so are most code comments. Keep user-facing strings and comments in Turkish unless told otherwise.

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

The code is mostly in a few very large files rather than many small layers. Use Grep to navigate instead of reading whole files:

- **`ui/screen/GoFlowsMainScreen.kt` (~350 KB)** holds almost the whole app UI: the dashboard, transactions, reports, budgets and limits, savings, the transaction editor, the category pickers, and the formatting helpers (`formatCurrency`, `CurrencyPreference`). It also defines the UI models (`TransactionItem`, `TransactionCategory`, `DashboardCardType`, etc.) and the `TransactionItem` ↔ `TransactionEntity` mappers (`toRoomEntity` / `toUiItem`). `GoFlowsColors` is defined here too, and the other screens use it.
- **`ui/screen/ReceiptOcr.kt`** handles receipt scanning:
  - pure parsing logic: `ReceiptTextAnalyzer`, `CurrencyDetector`, `parseAmount`, `parseReceiptText` (totals, VAT/KDV, deposits, discounts, currency and locale detection, merchant name)
  - Android glue: `ReceiptOcrManager`, `enhanceForOcr`, and the `ReceiptScanScreen` composable
  
  The parsing logic has no Android dependencies, which is why the JVM tests in `app/src/test/.../ui/screen/ReceiptOcr*Test.kt` can test it directly. Keep new parsing code free of Android dependencies so it can still be unit-tested.
- **`ui/screen/SettingsScreen.kt`** is backed by `settings/SettingsPreferences.kt`. `SettingsPreferences` stores everything in the `goflows_settings` DataStore, and `SettingsUiState` holds the matching defaults. The `BalancePrivacy.hidden` global snapshot state makes `formatCurrency` mask amounts.
- **`data/local/`** contains the Room database `GoFlowsDatabase` (`goflows.db`, version 1, `exportSchema = false`, no migrations yet) with its `categories`, `subcategories` and `transactions` tables. `DefaultCategoriesSeeder` seeds the built-in categories on startup. A category's `nameKey` is a string-resource name, which `CategoryNameResolver` resolves through `getIdentifier`. Custom categories have no resource, so their `nameKey` is the raw user-entered name. If you add a seeded category or subcategory, also add its key to `res/values/strings.xml`.
- **`data/viewmodel/TransactionViewModel.kt`** is the only ViewModel (an `AndroidViewModel` that opens the database itself, with no DI).

### How data is persisted (read this before changing persistence)

State lives in `GoFlowsMainScreen` as Compose state, and `LaunchedEffect` blocks save it:
- Transactions: on first composition, the legacy JSON in the user's SharedPreferences (`transactions_json`) is migrated into Room by `initializeTransactions`. After that, every change to the in-memory list is written to **both** SharedPreferences JSON and Room. The Room write goes through `syncTransactions`, which writes only the rows that changed.
- Category limits, savings target and contributions, and profile fields are saved only in the user's SharedPreferences. A new user starts with no category limits and a savings target of 0.
- Some settings are kept both in the user's SharedPreferences and in the DataStore (currency, language, left-handed mode). `LaunchedEffect` bridges in `GoFlowsMainScreen` keep the two copies in sync.
- The Genel Bakış cards and the spending suggestion pager compute their values from user data. They use `computeMonthBudgetSnapshot`, the same calculation as the Bütçe screen. Don't put hard-coded sample amounts back into the dashboard.

### Currency and country

- `data/currency/CurrencyModels.kt` (pure Kotlin, unit-tested) defines `AppCurrency`, `AppCountry` (country → number-format locale + default currency) and `ExchangeRates.convert` (cross rates via the base). `ExchangeRateRepository` fetches daily rates from open.er-api.com (no key; attribution "ExchangeRate-API"), caches them in the `goflows_rates` prefs and refreshes when older than 12 h.
- Every transaction keeps its own `currencyCode`; its `amount` is in that currency. The main currency (`currency` pref, parsed with `AppCurrency.fromSetting`) is only for totals. `GoFlowsMainScreen` builds `displayTransactions` (amounts converted to the main currency, original in the transient `originalAmount`) and passes it to every screen. Write paths must go through `originalOf(item)` so a converted display copy is never saved.
- Category limits, savings target/current and contributions are stored in the main currency. Changing the main currency (`requestMainCurrencyChange` → `MainCurrencyChangeDialog`) always converts them, and optionally converts all transactions permanently.
- `CurrencyPreference.main` / `.locale` drive `formatCurrency`; `formatOriginalCurrency` shows a record in its own currency.

### Budget period, upcoming payments and notifications

- `BudgetPeriod.startDay` (global Compose state, from the `budgetStartDay` setting) shifts every month grouping: `yearMonthOf(millis)` returns the *budget period* a timestamp belongs to, and `periodLengthDays` / `dayIndexInPeriod` / `formatPeriodRange` back the Bütçe, İşlemler and Raporlar screens. The tab content sits in `key(BudgetPeriod.startDay)`, so a change rebuilds it.
- `data/reminders/UpcomingPayments.kt` (pure Kotlin, unit-tested) computes due recurring expenses within `storyHorizonDays` ("Yaklaşan Ödemeler" setting). The dashboard Ödemeler card and `notifications/ReminderWorker` (WorkManager, every 6 h plus `runNow` after data changes) both use it.
- Budget alerts (80 % / 100 % of a category limit) are posted from a `LaunchedEffect` in `GoFlowsMainScreen`; already-sent alerts and reminders are remembered in the user's prefs (`notified_budget_alerts`, `notified_payment_reminders`). Channels and posting live in `notifications/GoFlowsNotifications.kt`; the toggles are `budgetAlertsEnabled` / `paymentRemindersEnabled` in `SettingsPreferences`.

### Auth and app entry

- `data/auth/AuthUserManager.kt` wraps Firebase Auth (email/password sign-in and registration, password reset) and writes `users/{uid}` documents to Firestore. `ui/screen/LoginScreen.kt` uses it.
- `MainActivity` (`com.gokhan.goflows.MainActivity`) installs the system splash screen and runs the `GoFlowsApp` stage machine: `Splash` → `Login` → `Main`. If Firebase already has a signed-in user, the app skips `Login` and goes straight to `Main`. Logout returns to `Login`. `GoFlowsMainScreen(userId, onLogout)` sits inside `key(userId)`, so switching accounts rebuilds all of its state.

### Per-user local data

`data/local/UserDataStore.kt` keeps each Firebase user's local data separate. Each user gets their own SharedPreferences (`goflows_prefs_<uid>`) and their own Room file (`goflows_<uid>.db`). `GoFlowsDatabase.getInstance(context, userId)` and `TransactionViewModel.factory(application, userId)` take the uid. Older builds stored this data in the shared `goflows_prefs` and `goflows.db`. `claimLegacyDataIfNeeded` moves that legacy data, once, to the first user who signs in, and the move must run before the database is opened. The `goflows_settings` DataStore (currency, language, etc.) stays shared across the device.

## Lint

`app/lint.xml` adds a project-wide opt-in for `androidx.camera.core.ExperimentalGetImage`. Kotlin's `@OptIn` does not satisfy lint's `UnsafeOptInUsageError` check for `ImageProxy.getImage()`.

## Git kuralı

Her değişiklikten sonra git add ile ilgili dosyaları ekle, commit at ve git push yap. .idea/, .kotlin/ ve local.properties commit'e girmesin.

## Dil" başlığı altında "Kullanıcıyla konuşurken Türkçe yanıt ver."
