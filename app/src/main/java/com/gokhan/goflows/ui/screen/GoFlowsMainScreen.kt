package com.gokhan.goflows.ui.screen

import android.app.Activity
import android.widget.Toast
import android.util.Log
import com.gokhan.goflows.data.auth.GoogleSignInHelper
import com.gokhan.goflows.data.auth.AuthUserManager
import android.app.Application
import com.gokhan.goflows.data.backup.BackupValidation
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.core.content.edit
import com.gokhan.goflows.R
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gokhan.goflows.settings.BalancePrivacy
import com.gokhan.goflows.settings.SettingsPreferences
import com.gokhan.goflows.settings.SettingsUiState
import com.gokhan.goflows.data.accounts.AccountBalances
import com.gokhan.goflows.data.investments.PriceRepository
import com.gokhan.goflows.data.accounts.AccountInfo
import com.gokhan.goflows.data.local.CategoryNameResolver
import com.gokhan.goflows.data.auth.GuestSession
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.ExchangeRateRepository
import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.family.FamilyModels
import com.gokhan.goflows.data.prices.MarketPrices
import com.gokhan.goflows.notifications.GoFlowsNotifications
import com.gokhan.goflows.notifications.ReminderWorker
import com.gokhan.goflows.data.backup.DriveBackup
import com.gokhan.goflows.data.backup.DriveBackupWorker
import com.gokhan.goflows.data.model.TransactionType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gokhan.goflows.data.viewmodel.TransactionViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.UUID
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.voice.VoiceExpenseParser
import com.gokhan.goflows.voice.VoicePriceItem
import com.gokhan.goflows.voice.parseVoicePriceItem
import com.gokhan.goflows.notifications.LaunchRequests
import com.gokhan.goflows.i18n.txtPlural
import com.gokhan.goflows.i18n.Strings
import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoFlowsMainScreen(
    userId: String,
    onLogout: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showCardManagerSheet by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // Hesaplar/Yatırımlar Ayarlar'dan açıldıysa geri, Ayarlar'a dönmeli (ana sayfaya değil).
    var returnToSettings by rememberSaveable { mutableStateOf(false) }
    // Genel Bakış kartından Bütçe sekmesine gelince kaydırılacak bölüm.
    var budgetFocus by remember { mutableStateOf<BudgetSection?>(null) }

    val context = LocalContext.current
    // İşlemler, limitler, birikim ve profil her hesap için ayrı tutulur.
    val prefs = remember(context, userId) { UserDataStore.userPrefs(context, userId) }
    val transactionViewModel: TransactionViewModel = viewModel(
        key = "transactions_$userId",
        factory = TransactionViewModel.factory(context.applicationContext as Application, userId)
    )
    val expenseCategoryGroups by transactionViewModel.expenseCategories.collectAsState()
    val incomeCategoryGroups by transactionViewModel.incomeCategories.collectAsState()
    val frequentExpenseSubCategories by transactionViewModel.frequentExpenseSubCategories.collectAsState()
    val frequentIncomeSubCategories by transactionViewModel.frequentIncomeSubCategories.collectAsState()
    val accountEntities by transactionViewModel.accounts.collectAsState()
    val accounts = remember(accountEntities) { accountEntities.map { AccountUi(it) } }
    val activeAccounts = remember(accounts) { accounts.filterNot { it.isArchived } }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    val assetEntities by transactionViewModel.assets.collectAsState()
    val tradeEntities by transactionViewModel.assetTrades.collectAsState()
    var showInvestments by rememberSaveable { mutableStateOf(false) }
    // Aile bütçesi (ortak alan): Genel Bakış kartından ve Ayarlar'dan açılır.
    var showFamily by rememberSaveable { mutableStateOf(false) }
    var showSavings by rememberSaveable { mutableStateOf(false) }
    var showCardSpending by rememberSaveable { mutableStateOf(false) }
    // Dashboard'dan açılan tek bölüm ekranı (kategori limitleri veya ödemeler).
    var detailSection by rememberSaveable { mutableStateOf<BudgetSection?>(null) }
    val familyState by transactionViewModel.family.state.collectAsState()
    // Transfer düzenleyici: null ise kapalı; açıkken düzenlenen kaydı (yeni transferde null) taşır.
    var transferEditor by remember { mutableStateOf<TransferEditorRequest?>(null) }
    val settingsPrefs = remember(context) { SettingsPreferences(context) }
    val settingsState by settingsPrefs.settings.collectAsState(initial = SettingsUiState())

    var profileEmail by rememberSaveable { mutableStateOf(prefs.getString("profile_email", "") ?: "") }
    var profileName by rememberSaveable { mutableStateOf(prefs.getString("profile_name", null) ?: profileEmail.substringBefore('@')) }
    var profilePhotoPath by rememberSaveable { mutableStateOf(prefs.getString("profile_photo_path", null)) }
    // Google ile açılmış hesapta Google profil fotoğrafı bir kez indirilir; kullanıcının kendi
    // fotoğrafı varsa ona dokunulmaz. İndirilemezse bayrak kalkmaz ve bir sonraki açılışta denenir.
    LaunchedEffect(userId) {
        if (prefs.getBoolean(GoogleProfilePhoto.IMPORTED_KEY, false)) return@LaunchedEffect
        if (profilePhotoPath != null) {
            prefs.edit { putBoolean(GoogleProfilePhoto.IMPORTED_KEY, true) }
            return@LaunchedEffect
        }
        val photoUrl = FirebaseAuth.getInstance().currentUser?.photoUrl?.toString() ?: return@LaunchedEffect
        val saved = GoogleProfilePhoto.download(context, photoUrl)
        if (saved != null) {
            profilePhotoPath = saved
            prefs.edit { putBoolean(GoogleProfilePhoto.IMPORTED_KEY, true) }
        }
    }
    // Yeni kullanıcıda ülke ve para birimi cihaz bölgesinden gelir (desteklenmiyorsa ABD / USD).
    // Bölge sistem yerel ayarından okunur: uygulamaya özel dil seçiliyse (Android 13+) Locale.getDefault()
    // bölgesiz "pl" / "tr" olur ve kullanıcı yanlışlıkla ABD / USD ile başlardı.
    // Uygulamanın indirildiği ülkeyi Play doğrudan vermez; en yakın işaret SIM kartın ülkesi, sonra
    // mobil şebekenin ülkesi, en son sistem bölgesidir (izin gerekmez). Tablet/Wi-Fi cihazda sistem bölgesi kalır.
    val deviceCountry = remember {
        val systemRegion = android.content.res.Resources.getSystem().configuration.locales[0]?.country
        val telephony = context.getSystemService(android.telephony.TelephonyManager::class.java)
        AppCountry.firstLaunchGuess(
            runCatching { telephony?.simCountryIso }.getOrNull(),
            runCatching { telephony?.networkCountryIso }.getOrNull(),
            systemRegion,
            java.util.Locale.getDefault().country
        )
    }
    // Bu kullanıcının bu cihazda kayıtlı bölgesel ayarı yoksa ilk açılışta ülke ve para birimi sorulur.
    // Değer aşağıdaki kayıttan önce okunur; mevcut kullanıcılara soru gelmez.
    // Soru cevaplanmadan uygulama kapanırsa bir sonraki açılışta yine sorulur.
    var needsRegionSetup by rememberSaveable {
        mutableStateOf(
            prefs.getBoolean(REGION_SETUP_PENDING_KEY, false) ||
                (prefs.getString("currency", null) == null && prefs.getString("profile_country", null) == null)
        )
    }
    LaunchedEffect(needsRegionSetup) { prefs.edit { putBoolean(REGION_SETUP_PENDING_KEY, needsRegionSetup) } }
    var currency by rememberSaveable { mutableStateOf(prefs.getString("currency", null) ?: deviceCountry.defaultCurrency.displayLabel) }
    var country by rememberSaveable { mutableStateOf(prefs.getString("profile_country", null) ?: deviceCountry.storageName) }

    LaunchedEffect(profileEmail, profileName, profilePhotoPath, currency, country) {
        prefs.edit {
            putString("profile_email", profileEmail)
            putString("profile_name", profileName)
            if (profilePhotoPath != null) {
                putString("profile_photo_path", profilePhotoPath)
            } else {
                remove("profile_photo_path")
            }
            putString("currency", currency)
            putString("profile_country", country)
        }
    }

    var dashboardCards by rememberSaveable(stateSaver = DashboardCardsSaver) {
        mutableStateOf(
            decodeDashboardCards(prefs.getString(DASHBOARD_CARDS_KEY, null))
                ?: DashboardCardType.entries.map { DashboardCardItem(it) }
        )
    }
    // Kart düzeni her değişiklikte kaydedilir; uygulama yeniden açılınca aynı düzen gelir.
    LaunchedEffect(dashboardCards) {
        prefs.edit { putString(DASHBOARD_CARDS_KEY, encodeDashboardCards(dashboardCards)) }
    }

    // Finansal kayıtlar demo veriden değil, cihazda saklanan gerçek kullanıcı verisinden yüklenir.
    val transactions = remember { mutableStateListOf<TransactionItem>() }
    var roomInitialized by remember { mutableStateOf(false) }

    val categoryLimits = remember(prefs) {
        mutableStateMapOf<TransactionCategory, Double>().apply {
            putAll(decodeCategoryLimits(prefs).filterKeys { it.canHaveLimit })
        }
    }

    var savingsTarget by rememberSaveable { mutableDoubleStateOf(readSavedMoney(prefs, "savings_target", 0.0)) }
    var savingsCurrent by rememberSaveable { mutableDoubleStateOf(readSavedMoney(prefs, "savings_current", 0.0)) }
    // Dönem için toplam harcama sınırı (ana para biriminde); 0 ise yok.
    var monthlyLimit by rememberSaveable { mutableDoubleStateOf(readSavedMoney(prefs, "monthly_limit", 0.0)) }
    val savingsContributions = remember(prefs) {
        mutableStateListOf<SavingsContribution>().apply { addAll(decodeSavingsContributions(prefs)) }
    }

    LaunchedEffect(savingsContributions.toList()) {
        prefs.edit { putString("savings_contributions_json", encodeSavingsContributions(savingsContributions)) }
    }

    // Ana para birimi ve ülke (sayı biçimi) tercihleri; tüm tutar gösterimleri bunlara bağlıdır.
    val mainCurrency = AppCurrency.fromSetting(currency)
    val selectedCountry = AppCountry.fromName(country)
    SideEffect {
        CurrencyPreference.main = mainCurrency
        CurrencyPreference.locale = selectedCountry.locale
    }
    LaunchedEffect(mainCurrency) {
        settingsPrefs.setCurrencySymbol(mainCurrency.symbol)
    }

    // Döviz kurları: önce cihazdaki son kurlar gösterilir; uygulama açıkken günlük yenilenir
    // (yalnızca kurlar bir günden eskiyse indirilir; ekran arka plana geçince döngü durur).
    LaunchedEffect(Unit) { ExchangeRateRepository.loadCached(context) }
    // Japonca/Korece/Çince fiş modeli Play Services'ten ilk kullanımda iner; açılışta indirme başlatılır,
    // böylece ilk fiş Latin modele düşüp Han/Kana/Hangul harfleri kaybolmaz.
    LaunchedEffect(Unit) { prefetchReceiptOcrModel() }
    val ratesLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(ratesLifecycleOwner) {
        ratesLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                ExchangeRateRepository.refresh(context)
                delay(ExchangeRateRepository.AUTO_REFRESH_MILLIS)
            }
        }
    }
    val exchangeRates = ExchangeRateRepository.rates
    // "Bakiyeleri gizle" tüm ekranda formatCurrency üzerinden uygulanır.
    LaunchedEffect(settingsState.hideBalances) {
        BalancePrivacy.hidden = settingsState.hideBalances
    }
    // Çökme raporları: kullanıcı Ayarlar > Gizlilik'ten kapatabilir. Geliştirme
    // derlemelerinden rapor gönderilmez. Rapor tutar ya da işlem içermez.
    LaunchedEffect(settingsState.crashReportsEnabled) {
        val debuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        runCatching {
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                .setCrashlyticsCollectionEnabled(settingsState.crashReportsEnabled && !debuggable)
        }
    }
    // Bütçe dönemi başlangıç günü tüm ay gruplamalarına (yearMonthOf) uygulanır.
    SideEffect { BudgetPeriod.startDay = settingsState.budgetStartDay }

    LaunchedEffect(transactionViewModel) {
        val migratedFromPreferences = decodeTransactions(prefs).map { it.toRoomEntity() }
        val storedTransactions = transactionViewModel.initializeTransactions(
            migratedFromPreferences,
            defaultCurrencyCode = AppCurrency.fromSetting(currency).code
        )
        val loaded = storedTransactions.map { it.toUiItem() }
        transactions.clear()
        // Kayıt bazlı para biriminden önceki sürümlerde tüm tutarlar ana birim kabul ediliyordu
        // ama "TRY" etiketiyle saklanıyordu. Bir kereliğine o zamanki ana birimle etiketlenir.
        if (!prefs.getBoolean(KEY_CURRENCY_PER_TRANSACTION, false)) {
            val legacyMain = AppCurrency.fromSetting(prefs.getString("currency", null)).code
            transactions.addAll(loaded.map { it.copy(currencyCode = legacyMain) })
            // Bayrak, etiketler veritabanına yazıldıktan sonra (aşağıdaki eşitlemede) kaydedilir.
        } else {
            transactions.addAll(loaded)
        }
        roomInitialized = true
    }
    LaunchedEffect(roomInitialized, transactions.toList()) {
        if (roomInitialized) {
            prefs.edit { putString("transactions_json", encodeTransactions(transactions)) }
            transactionViewModel.syncTransactions(transactions.map { it.toRoomEntity() })
            if (!prefs.getBoolean(KEY_CURRENCY_PER_TRANSACTION, false)) {
                prefs.edit { putBoolean(KEY_CURRENCY_PER_TRANSACTION, true) }
            }
        }
    }

    // Hesaplama ve gösterim için ana para birimine çevrilmiş görünüm. Kaydetme/düzenleme
    // her zaman [transactions] içindeki özgün kayıt üzerinden yapılır (bkz. originalOf).
    val displayTransactions = remember(transactions.toList(), mainCurrency, exchangeRates) {
        transactions.map { it.inMainCurrency(mainCurrency, exchangeRates) }
    }
    // Genel Bakış'taki Aile kartı: bu dönemin aile harcaması, ailenin para biriminde.
    // Dönem ailenin ortak başlangıç gününe göredir (eski ailelerde kişisel gün).
    val familyPeriod = familyState.household?.let { familyPeriodOf(it, System.currentTimeMillis()) }
    val familyCardSummary = remember(familyState, exchangeRates, familyPeriod) {
        familyState.household?.let { household ->
            FamilyCardSummary(
                name = household.name,
                memberCount = household.memberUids.size,
                expense = familySummaryOf(familyState, exchangeRates)?.expense ?: 0.0,
                currency = familyCurrencyOf(household)
            )
        }
    }
    val unconvertedCount = displayTransactions.count {
        it.type != TransactionType.TRANSFER &&
            it.originalAmount == null && !it.currencyCode.equals(mainCurrency.code, ignoreCase = true)
    }
    // Hesap bakiyeleri (her hesap kendi biriminde) ve ana birimdeki toplam varlık.
    val accountBalances = remember(accountEntities, transactions.toList(), tradeEntities, exchangeRates) {
        AccountBalances.compute(
            accountEntities.map { AccountInfo(it.id, it.currencyCode, it.openingBalance) },
            // Yatırım alım/satımları yalnızca bakiyeyi etkiler; gelir/gider sayılmaz.
            transactions.map { it.toMovement() } + tradeMovements(tradeEntities, accountEntities),
            exchangeRates
        )
    }
    val (accountsTotal, accountsTotalApproximate) = remember(activeAccounts, accountBalances, mainCurrency, exchangeRates) {
        AccountBalances.total(
            activeAccounts.map { AccountInfo(it.id, it.entity.currencyCode, it.entity.openingBalance) },
            accountBalances,
            mainCurrency.code,
            exchangeRates
        )
    }
    val accountsWithRecords = remember(transactions.toList(), tradeEntities) {
        buildSet {
            tradeEntities.forEach { trade -> trade.accountId?.let { add(it) } }
            transactions.forEach { item ->
                add(item.accountId)
                item.transferToAccountId?.let { add(it) }
            }
        }
    }
    // Yatırım portföyü (ana birimde); fiyatlar PriceRepository durumundan okunur.
    LaunchedEffect(context) { PriceRepository.loadCached(context) }
    LaunchedEffect(assetEntities.map { it.id to it.currencyCode }, mainCurrency) {
        if (assetEntities.isNotEmpty()) {
            PriceRepository.refresh(context, assetEntities.map { it.priceRequest(mainCurrency.code) })
        }
    }
    val portfolio = summarize(computeHoldings(assetEntities, tradeEntities, exchangeRates, mainCurrency.code))

    // ---- Ana para birimi / ülke değişikliği durumu (bildirim izni sırası bunlara bağlı) ----
    var pendingCurrencyChange by remember { mutableStateOf<AppCurrency?>(null) }
    var pendingCountrySuggestion by remember { mutableStateOf<AppCountry?>(null) }

    // ---- Bildirimler ----
    // Açılışta izin penceresi gösterilmez; izin yalnızca Ayarlar'da bildirimler açılınca istenir.
    LaunchedEffect(Unit) {
        GoFlowsNotifications.ensureChannels(context)
        ReminderWorker.schedule(context)
        // Otomatik Drive yedeği oturumdaki kullanıcının ayarını izler (hesap değişince yeniden kurulur).
        DriveBackupWorker.sync(context, DriveBackup.isAutoEnabled(prefs) && DriveBackup.connectedEmail(prefs) != null)
    }
    // Ödeme hatırlatıcıları: veri veya ayar değişince arka plan kontrolünü hemen çalıştır.
    LaunchedEffect(roomInitialized, transactions.toList(), settingsState.paymentRemindersEnabled, settingsState.storyHorizonDays) {
        if (roomInitialized && settingsState.paymentRemindersEnabled) {
            kotlinx.coroutines.delay(1_500) // Room yazımının bitmesini bekle
            ReminderWorker.runNow(context)
        }
    }
    // Bütçe sınırı uyarıları: içinde bulunulan dönemde bir kategori limitinin %80'ine
    // ve %100'üne ulaşıldığında, her eşik için dönemde bir kez bildirim.
    LaunchedEffect(roomInitialized, displayTransactions, categoryLimits.toMap(), monthlyLimit, settingsState.budgetAlertsEnabled, BudgetPeriod.startDay) {
        if (!roomInitialized || !settingsState.budgetAlertsEnabled || (categoryLimits.isEmpty() && monthlyLimit <= 0.0)) return@LaunchedEffect
        val period = yearMonthOf(System.currentTimeMillis())
        val periodTag = "${period.first}-${period.second}"
        val spending = periodSpending(displayTransactions, period)
        val spentByCategory = spending.byCategory
        val notified = prefs.getStringSet(KEY_NOTIFIED_BUDGET_ALERTS, emptySet()).orEmpty()
        val marks = notified.filter { it.contains("|$periodTag|") }.toMutableSet()
        categoryLimits.toMap().forEach { (category, limit) ->
            if (limit <= 0.0) return@forEach
            val spent = spentByCategory[category] ?: 0.0
            val threshold = when {
                spent >= limit -> 100
                spent >= limit * 0.8 -> 80
                else -> return@forEach
            }
            val mark = "${category.name}|$periodTag|$threshold"
            if (mark in marks) return@forEach
            val (title, text) = if (threshold == 100) {
                txt(R.string.limiti_asildi, category.label) to
                    txt(R.string.bu_donem_harcadin_limitin, formatCurrency(spent), formatCurrency(limit))
            } else {
                txt(R.string.limitinin_80_ine_ulastin, category.label) to
                    txt(R.string.kalan_limit, formatCurrency(limit - spent), formatCurrency(limit))
            }
            GoFlowsNotifications.post(context, GoFlowsNotifications.CHANNEL_BUDGET, mark.hashCode(), title, text)
            marks += mark
            if (threshold == 100) marks += "${category.name}|$periodTag|80"
        }
        // Aylık toplam bütçe: aynı %80 ve %100 eşikleri, dönem başına birer kez.
        if (monthlyLimit > 0.0) {
            val totalSpent = spending.total
            val threshold = when {
                totalSpent >= monthlyLimit -> 100
                totalSpent >= monthlyLimit * 0.8 -> 80
                else -> 0
            }
            val mark = "TOTAL|$periodTag|$threshold"
            if (threshold > 0 && mark !in marks) {
                val label = txt(R.string.aylik_toplam_butce)
                val (title, text) = if (threshold == 100) {
                    txt(R.string.limiti_asildi, label) to
                        txt(R.string.bu_donem_harcadin_limitin, formatCurrency(totalSpent), formatCurrency(monthlyLimit))
                } else {
                    txt(R.string.limitinin_80_ine_ulastin, label) to
                        txt(R.string.kalan_limit, formatCurrency(monthlyLimit - totalSpent), formatCurrency(monthlyLimit))
                }
                GoFlowsNotifications.post(context, GoFlowsNotifications.CHANNEL_BUDGET, mark.hashCode(), title, text)
                marks += mark
                if (threshold == 100) marks += "TOTAL|$periodTag|80"
            }
        }
        if (marks != notified) prefs.edit { putStringSet(KEY_NOTIFIED_BUDGET_ALERTS, marks) }
    }

    fun originalOf(item: TransactionItem): TransactionItem =
        transactions.firstOrNull { it.id == item.id } ?: item.copy(
            amount = item.originalAmount ?: item.amount,
            originalAmount = null
        )
    LaunchedEffect(categoryLimits.toMap()) {
        prefs.edit { putString("category_limits_json", encodeCategoryLimits(categoryLimits)) }
    }
    LaunchedEffect(savingsTarget) {
        prefs.edit { putString("savings_target", savingsTarget.toString()) }
    }
    LaunchedEffect(savingsCurrent) {
        prefs.edit { putString("savings_current", savingsCurrent.toString()) }
    }
    LaunchedEffect(monthlyLimit) {
        prefs.edit { putString("monthly_limit", monthlyLimit.toString()) }
    }

    // Firestore ile anlık eşitleme (telefon ↔ web ↔ iOS). Hesap silinirken durdurulur.
    // Misafir oturumunda hesap ve bulut yoktur; senkronizasyon hiç başlamaz.
    var cloudSyncEnabled by remember { mutableStateOf(!GuestSession.isGuestUser(userId)) }
    // Hesap silme yarıda kalınca artırılır: eşitleme baştan (ilk eşitleme gibi) kurulur.
    var cloudSyncGeneration by remember { mutableIntStateOf(0) }
    val autoRecordSync = remember(cloudSyncGeneration) {
        AutoRecordSyncState().apply {
            // Misafirde bulut yoktur; beklenecek sunucu verisi de yoktur. Eskiden bu kapı hiç
            // açılmadığı için misafirde tekrarlayan ödemeler kendiliğinden hiç işlenmiyordu.
            if (GuestSession.isGuestUser(userId)) {
                transactionsReady = true
                cloudDismissed = emptySet()
            }
        }
    }
    // Ailenin dinlenmesi ana ekran açıkken sürer; hesap silme yarıda kalırsa yeni nesille yeniden başlar.
    DisposableEffect(userId, cloudSyncGeneration) {
        transactionViewModel.family.start()
        onDispose { transactionViewModel.family.stop() }
    }
    // Ortak market fiyatları: tarama hakkı ve son paylaşılan fiyatlar ana ekran açıkken dinlenir.
    DisposableEffect(userId, cloudSyncGeneration) {
        transactionViewModel.marketPrices.start()
        onDispose { transactionViewModel.marketPrices.stop() }
    }
    val marketState by transactionViewModel.marketPrices.state.collectAsState()
    var showMarketPrices by rememberSaveable { mutableStateOf(false) }
    var showLabelFlow by rememberSaveable { mutableStateOf(false) }
    var showScanCreditsNone by remember { mutableStateOf(false) }
    // Fiyat paylaşımı onayı bekleyen paylaşım (fiş ya da sesli fiyat; onay ilk seferde bir kez sorulur).
    var pendingPriceShare by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Fişten fiyat paylaşımı onayı kullanıcıya özeldir ve bulutla eşitlenir; null = henüz sorulmadı.
    var sharePrices by remember(prefs) {
        mutableStateOf(if (prefs.contains(SHARE_PRICES_KEY)) prefs.getBoolean(SHARE_PRICES_KEY, false) else null)
    }
    val updateSharePrices: (Boolean) -> Unit = { value ->
        sharePrices = value
        prefs.edit { putBoolean(SHARE_PRICES_KEY, value) }
    }
    // Ürün aramasında ve paylaşılan fiyatlarda kullanılan şehir (kullanıcıya özel, bulutla eşitlenir).
    var priceCity by remember(prefs) { mutableStateOf(MarketPrices.cleanCity(prefs.getString(PRICE_CITY_KEY, null))) }
    val updatePriceCity: (String?) -> Unit = { value ->
        val clean = MarketPrices.cleanCity(value)
        priceCity = clean
        prefs.edit { if (clean == null) remove(PRICE_CITY_KEY) else putString(PRICE_CITY_KEY, clean) }
    }
    val marketCardSummary = remember(marketState) {
        MarketCardSummary(
            balance = if (marketState.creditsLoaded) MarketPrices.balance(marketState.credits, System.currentTimeMillis()) else null
        )
    }
    // İlk açılış sorusu, bulut ayarının sunucudan ilk yanıtı gelene kadar gösterilmez (sorunun hemen
    // kapanmaması için). Çevrimdışıysa 5 sn sonra yine de sorulur.
    var cloudSettingsChecked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(5_000)
        cloudSettingsChecked = true
    }
    // Web'de özel kategorilere konan limitler (yalnız bulut bütçesinde tutulur; ana birim değişince çevrilir).
    val foreignCategoryLimits = remember(cloudSyncGeneration) { mutableStateMapOf<String, Double>() }
    CloudSyncEffects(
        autoRecordSync = autoRecordSync,
        viewModel = transactionViewModel,
        enabled = cloudSyncEnabled,
        generation = cloudSyncGeneration,
        roomInitialized = roomInitialized,
        transactions = transactions,
        categoryLimits = categoryLimits,
        foreignLimits = foreignCategoryLimits,
        savingsTarget = savingsTarget,
        onSavingsTargetChange = { savingsTarget = it },
        savingsCurrent = savingsCurrent,
        onSavingsCurrentChange = { savingsCurrent = it },
        savingsContributions = savingsContributions,
        monthlyLimit = monthlyLimit,
        onMonthlyLimitChange = { monthlyLimit = it },
        currency = currency,
        onCurrencyChange = { currency = it },
        country = country,
        onCountryChange = { country = it },
        settingsPrefs = settingsPrefs,
        settingsState = settingsState,
        sharePrices = sharePrices,
        onSharePricesChange = updateSharePrices,
        priceCity = priceCity,
        onPriceCityChange = updatePriceCity,
        // Bulutta ayar olsa da ilk açılış sorusu sorulur; verilen cevap bulut ayarlarının yerine geçer.
        onSettingsServerSeen = { cloudSettingsChecked = true }
    )

    var editorInitialType by remember { mutableStateOf<TransactionType?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionItem?>(null) }
    val activeType = editingTransaction?.type ?: editorInitialType

    // AI fiş akışından açılan düzenleyicide tür zaten giderdir; üstteki tür seçici gizlenir.
    var editorFromAiFlow by remember { mutableStateOf(false) }

    // Düzenleyici açıkken başka bir menüye geçilmek istenirse burada tutulur:
    // kaydedilmemiş değişiklik varsa önce uyarı gösterilir, sonra geçiş yapılır.
    var pendingTabAfterEditor by remember { mutableStateOf<Int?>(null) }
    var pendingProfileAfterEditor by remember { mutableStateOf(false) }
    // Düzenleyici açıkken ortadaki düğmeye basılırsa: "hub" (dokunma) ya da "income" (uzun basma).
    // Kaydedilmemiş bir şey varsa önce düzenleyici uyarı gösterir, yoksa hemen açılır.
    var pendingAiAfterEditor by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Misafir hesapsızdır: aile ve ortak fiyatlar bulut özellikleridir, bu yüzden kapalıdır.
    val isGuest = GuestSession.isGuestUser(userId)
    fun showGuestLocked() {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(txt(R.string.misafir_modunda_kapali), duration = SnackbarDuration.Short)
        }
    }

    /** Birikime ekler; hedefin kalanını aşmaz. [fromBudget] false ise tutar harcanabilir bütçeden düşmez. */
    fun addToSavings(delta: Double, fromBudget: Boolean) {
        val amountToAdd = if (delta.isFinite() && delta > 0.0) {
            minOf(delta, (savingsTarget - savingsCurrent).coerceAtLeast(0.0))
        } else 0.0
        if (amountToAdd > 0.0) {
            savingsCurrent = (savingsCurrent + amountToAdd).coerceAtMost(savingsTarget)
            savingsContributions.add(SavingsContribution(amount = amountToAdd, fromBudget = fromBudget))
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = txt(R.string.birikim_kumbarasina_eklendi, formatCurrency(amountToAdd)),
                    duration = SnackbarDuration.Short
                )
            }
        }
    }
    // Birikim ekranının harcanabilir tutarı: Bütçe ekranıyla aynı hesap.
    val savingsSafeToSpend = remember(displayTransactions.toList(), savingsContributions.toList()) {
        val period = yearMonthOf(System.currentTimeMillis())
        computeMonthBudgetSnapshot(displayTransactions, savingsContributions, period.first, period.second).safeToSpend
    }

    // ---- Hesap silme (Ayarlar → Hesap → Hesabı sil) ----
    val accountAuth = remember { AuthUserManager() }

    /**
     * Silme yarıda kaldığında: buluttan silinmiş olabilecek koleksiyonlar yerelden de silinmesin diye
     * eşitleme ilk eşitleme gibi yeniden kurulur. İlk eşitlemede hiçbir şey silinmez, yalnızca yerelde
     * olan kayıtlar buluta geri yüklenir; böylece telefondaki veri buluta geri döner.
     */
    fun restoreCloudSyncAfterFailedDeletion() {
        transactionViewModel.resetCloudSyncState()
        cloudSyncGeneration++
        cloudSyncEnabled = true
    }

    /** Yeniden doğrulamadan sonra: buluttaki veri, Firebase kullanıcısı ve bu cihazdaki veri silinir. */
    fun finishAccountDeletion(onResult: (String?) -> Unit) {
        coroutineScope.launch {
            cloudSyncEnabled = false
            // Ekran durumundaki dinleyiciler bir sonraki karede kaldırılır; silme başlamadan önce
            // kaldırılmış olsunlar ki buluttaki silmeler ekrana (ve oradan Room'a) yansımasın.
            repeat(2) { withFrameNanos { } }
            val cloudResult = runCatching { transactionViewModel.deleteCloudData() }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            if (cloudResult.isFailure) {
                Log.w("AccountDeletion", "Bulut verisi silinemedi", cloudResult.exceptionOrNull())
                restoreCloudSyncAfterFailedDeletion()
                onResult(txt(R.string.hesap_silinemedi))
                return@launch
            }
            val authResult = accountAuth.deleteCurrentUser()
            if (authResult.isFailure) {
                // Bulut verisi silindi ama hesap duruyor: telefondaki veri buluta geri yüklenir.
                Log.w("AccountDeletion", "Firebase kullanıcısı silinemedi", authResult.exceptionOrNull())
                restoreCloudSyncAfterFailedDeletion()
                onResult(AuthUserManager.errorMessage(authResult.exceptionOrNull()!!))
                return@launch
            }
            DriveBackupWorker.sync(context, enabled = false)
            UserDataStore.deleteLocalData(context, userId)
            onResult(null)
            Toast.makeText(context, txt(R.string.hesap_silindi), Toast.LENGTH_LONG).show()
            onLogout()
        }
    }

    // Bulut eşitlemesi durduysa (izin hatası, kurallar vb.) kullanıcıya oturum başına bir kez söylenir.
    val cloudSyncError by transactionViewModel.cloud.syncError.collectAsState()
    LaunchedEffect(cloudSyncError) {
        if (cloudSyncError) snackbarHostState.showSnackbar(txt(R.string.bulut_esitleme_hatasi), withDismissAction = true)
    }

    // Tekrarlayan ödemeler günü geldiğinde kendiliğinden işlenir (Ayarlar > Bütçe ayarları).
    // Açılışta ve gün değiştiğinde bir kez bakılır; ayarlar diskteki değerden okunur ki
    // kapatılmış ayar, yükleme anındaki varsayılan yüzünden yanlışlıkla çalışmasın.
    var autoRecordDay by remember { mutableLongStateOf(startOfDayMillis(System.currentTimeMillis())) }
    val autoRecordReady = autoRecordSync.transactionsReady
    val cloudDismissed = autoRecordSync.cloudDismissed
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60 * 60 * 1000L)
            autoRecordDay = startOfDayMillis(System.currentTimeMillis())
        }
    }
    // Bulut verisi (işlemler ve bütün cihazlarda silinen otomatik kayıtlar) gelmeden kayıt üretilmez.
    LaunchedEffect(roomInitialized, settingsState.autoRecordRecurring, autoRecordDay, autoRecordReady, cloudDismissed) {
        if (!roomInitialized || !autoRecordReady || cloudDismissed == null) return@LaunchedEffect
        val saved = settingsPrefs.currentSettings()
        if (!saved.autoRecordRecurring) return@LaunchedEffect
        BudgetPeriod.startDay = saved.budgetStartDay
        val existingIds = transactions.mapTo(HashSet()) { it.id }
        val pending = pendingRecurringOccurrences(
            all = transactions.toList(),
            nowMillis = System.currentTimeMillis(),
            dismissedIds = settingsPrefs.dismissedAutoRecords() + cloudDismissed
        ).filter { it.id !in existingIds }
        if (pending.isEmpty()) return@LaunchedEffect
        transactions.addAll(0, pending.sortedByDescending { it.timestampMillis })
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = txt(R.string.tekrarlayan_otomatik_islendi, pending.size),
            duration = SnackbarDuration.Short
        )
    }

    val accountUsesPassword = remember(userId) { "password" in accountAuth.currentProviders() }
    // Şifre ya da Google yoksa ve Apple ile açılmışsa yeniden doğrulama Apple ile yapılır.
    val accountUsesApple = remember(userId) {
        accountAuth.currentProviders().let { "apple.com" in it && "password" !in it && "google.com" !in it }
    }
    val deleteAccount: (String, (String?) -> Unit) -> Unit = { password, onResult ->
        // Bağlam dil sarmalayıcısı (ContextWrapper) olabilir; asıl Activity'ye inilir.
        var base: android.content.Context? = context
        while (base is android.content.ContextWrapper && base !is Activity) base = base.baseContext
        val activity = base as? Activity
        if (accountUsesApple && activity != null) {
            coroutineScope.launch {
                accountAuth.reauthenticateWithApple(activity)
                    .onSuccess { finishAccountDeletion(onResult) }
                    .onFailure { onResult(if (AuthUserManager.isWebSignInCancelled(it)) null else txt(R.string.apple_giris_basarisiz)) }
            }
        } else if (accountUsesPassword) {
            coroutineScope.launch {
                accountAuth.reauthenticateWithPassword(password)
                    .onSuccess { finishAccountDeletion(onResult) }
                    .onFailure { onResult(AuthUserManager.errorMessage(it)) }
            }
        } else {
            val webClientId = GoogleSignInHelper.webClientId(context)
            if (webClientId == null) {
                onResult(txt(R.string.google_giris_yapilandirilmadi))
            } else {
                coroutineScope.launch {
                    GoogleSignInHelper.requestIdToken(context, webClientId)
                        .onSuccess { token ->
                            accountAuth.reauthenticateWithGoogle(token)
                                .onSuccess { finishAccountDeletion(onResult) }
                                .onFailure { onResult(AuthUserManager.errorMessage(it)) }
                        }
                        .onFailure { onResult(if (it is GoogleSignInHelper.Cancelled) null else txt(R.string.google_giris_basarisiz)) }
                }
            }
        }
    }

    // Fiş tarama ve AI hızlı işlem merkezi akışı
    var showAiInputHub by remember { mutableStateOf(false) }
    var voicePrefillTitle by remember { mutableStateOf<String?>(null) }
    var voicePresetCategory by remember { mutableStateOf<TransactionCategory?>(null) }
    var voicePresetSubCategoryId by remember { mutableStateOf<String?>(null) }
    // Sesli girişte söylenen para birimi (ör. "50 pounds" → GBP); söylenmediyse null ve ana para birimi kullanılır.
    var voicePresetCurrencyCode by remember { mutableStateOf<String?>(null) }
    // Fişten okunan alışveriş tarihi (yeni kayıt bu tarihle açılır); yoksa null ve kayıt şimdiki zamanla açılır.
    var receiptPresetTimestamp by remember { mutableStateOf<Long?>(null) }
    var isProcessingGallery by remember { mutableStateOf(false) }

    var showReceiptScanner by remember { mutableStateOf(false) }
    var scannedPhotoPath by remember { mutableStateOf<String?>(null) }
    var scannedTotalText by remember { mutableStateOf<String?>(null) }
    var presetPaymentMethod by remember { mutableStateOf<PaymentMethod?>(null) }

    // Düzenleyici oturumu: her yeni giriş (ses, fiş, galeri, elle) sayacı artırır ve düzenleyici
    // key(editorSession) ile sıfırdan kurulur. Böylece açık bir taslağın açıklama/tutar/kategori
    // değerleri yeni girişe karışmaz.
    var editorSession by remember { mutableIntStateOf(0) }

    // Sesle söylenen ürün fiyatı ("Migros, süt, 70 TL"): harcama kaydedilince telefondaki kayda eklenir.
    var pendingVoicePrice by remember { mutableStateOf<VoicePriceItem?>(null) }

    /** Önceki taslağı tamamen bırakıp yeni bir kayıt için düzenleyiciyi verilen değerlerle açar. */
    fun openNewDraft(
        type: TransactionType,
        fromAiFlow: Boolean = true,
        photoPath: String? = null,
        totalText: String? = null,
        title: String? = null,
        category: TransactionCategory? = null,
        subCategoryId: String? = null,
        currencyCode: String? = null,
        paymentMethod: PaymentMethod? = null,
        timestampMillis: Long? = null
    ) {
        scannedPhotoPath = photoPath
        scannedTotalText = totalText
        voicePrefillTitle = title
        voicePresetCategory = category
        voicePresetSubCategoryId = subCategoryId
        voicePresetCurrencyCode = currencyCode
        receiptPresetTimestamp = timestampMillis
        presetPaymentMethod = paymentMethod
        pendingVoicePrice = null
        showAiInputHub = false
        editingTransaction = null
        editorFromAiFlow = fromAiFlow
        editorInitialType = type
        editorSession++
    }

    // Bütçe içeriği: sekmede tüm sayfa, dashboard'dan açılan ekranda yalnızca bir bölüm (onlySection).
    val budgetContent: @Composable (BudgetSection?) -> Unit = { only ->
        ButceContent(
                        transactions = displayTransactions,
                        monthlyLimit = monthlyLimit,
                        onUpdateMonthlyLimit = { newLimit ->
                            if (newLimit.isFinite() && newLimit >= 0.0) monthlyLimit = newLimit
                        },
                        categoryLimits = categoryLimits.toMap(),
                        savingsCurrent = savingsCurrent,
                        savingsTarget = savingsTarget,
                        savingsContributions = savingsContributions,
                        onUpdateSavingsTarget = { newTarget ->
                            if (newTarget.isFinite() && newTarget >= 0.0) savingsTarget = newTarget
                        },
                        onUpdateSavingsCurrent = { newCurrent ->
                            if (newCurrent.isFinite() && newCurrent >= 0.0) savingsCurrent = newCurrent
                        },
                        onUpdateCategoryLimit = { cat, newLimit ->
                            if (cat.canHaveLimit) {
                                if (newLimit <= 0.0) {
                                    categoryLimits.remove(cat)
                                } else {
                                    categoryLimits[cat] = newLimit
                                }
                            }
                        },
                        onAddToSavings = { delta, fromBudget -> addToSavings(delta, fromBudget) },
                        onMarkRecurringPaid = { template ->
                            val paidItem = originalOf(template).copy(
                                id = UUID.randomUUID().toString(),
                                timestampMillis = System.currentTimeMillis(),
                                recurringId = recurringKey(template)
                            )
                            transactions.add(0, paidItem)
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = txt(R.string.odendi_olarak_islendi, template.title),
                                    duration = SnackbarDuration.Short
                                )
                            }
                        },
                        focusSection = budgetFocus,
                        onFocusHandled = { budgetFocus = null },
                onlySection = only,
                onQuickAddExpense = { category ->
                    // Tek bölümlük sayfa (Kategori Limitleri) düzenleyicinin üstünde çizilir: önce kapanır.
                    if (only != null) detailSection = null
                    openNewDraft(TransactionType.EXPENSE, fromAiFlow = false, category = category)
                }
        )
    }

    /**
     * Fişten okunan tutar, mağaza (açıklama alanına), para birimi, kategori, alt kategori ve ödeme
     * yöntemiyle taslak açar. Alt kategori yalnızca cihazdaki kategori listesinde varsa seçilir.
     */
    fun openReceiptDraft(capture: ReceiptCapture) {
        val subCategoryId = capture.subCategoryId?.takeIf { id ->
            expenseCategoryGroups.any { group -> group.category.id == capture.category?.id && group.subCategories.any { it.id == id } }
        }
        openNewDraft(
            TransactionType.EXPENSE,
            photoPath = capture.file.absolutePath,
            totalText = capture.totalText,
            title = capture.merchant,
            category = capture.category,
            subCategoryId = subCategoryId,
            currencyCode = capture.currencyCode,
            // Bugünden önceki bir fişse kayıt fişin gününde, şimdiki saatle açılır.
            timestampMillis = capture.purchaseDate?.takeIf { it.isBefore(java.time.LocalDate.now()) }?.let { date ->
                date.atTime(java.time.LocalTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            },
            paymentMethod = capture.paymentMethod
        )
    }

    /** Fiş taramasından önce: hak yoksa bilgi penceresi açılır ve false döner. */
    fun ensureScanCredit(): Boolean {
        if (transactionViewModel.marketPrices.canScan()) return true
        showAiInputHub = false
        showScanCreditsNone = true
        return false
    }

    /** Fişteki ürün fiyatlarını isimsiz olarak ortak listeye ekler (arka planda, yerel kayıtlarla aynı kimlikle). */
    fun shareReceiptPrices(items: List<MarketPrices.LocalPriceItem>) {
        val reports = items.mapNotNull { MarketPrices.reportFromLocal(it, priceCity) }
        transactionViewModel.marketPrices.shareReceipt(reports)
    }

    /**
     * Fiş okundu: bir tarama hakkı harcanır (okuma başarısızsa harcanmaz). Fiş kalemleri telefondaki 1 aylık
     * kayda eklenir. Bilinen bir zincirin fişiyse onay varsa fiyatlar paylaşılır, onay hiç sorulmadıysa bir kez sorulur.
     */
    fun onReceiptScanned(capture: ReceiptCapture) {
        val scan = capture.scan ?: return
        if (scan.totalAmount == null && scan.items.isEmpty()) return
        transactionViewModel.marketPrices.spendScanCredit()
        val chain = scan.chainId
        // Fişte para birimi yazmıyorsa Türkiye zincirlerinde TL kabul edilir.
        val currency = if (chain != null && !scan.currencyDetected && MarketPrices.TR_CHAINS.any { it.first == chain }) "TRY" else scan.currencyCode
        val store = chain?.let { MarketPrices.chainDisplayName(it) }
            ?: capture.merchant?.takeIf { it.isNotBlank() }
            ?: scan.merchantName.takeIf { scan.merchantDetected }.orEmpty()
        val items = MarketPrices.receiptLocalItems(
            lines = scan.items.map {
                MarketPrices.ReceiptLine(it.name, it.priceLabel, it.amount, it.quantity, it.unitPrice, it.isDeposit)
            },
            store = store,
            chain = chain,
            currency = currency,
            observedAt = System.currentTimeMillis()
        )
        val local = transactionViewModel.marketPrices.local
        if (local != null && items.isNotEmpty()) coroutineScope.launch(Dispatchers.IO) { local.add(items) }
        // Havuza yalnızca bilinen zincirin fişi gider.
        if (chain == null || items.isEmpty()) return
        when (sharePrices) {
            true -> shareReceiptPrices(items)
            null -> pendingPriceShare = { shareReceiptPrices(items) }
            false -> Unit
        }
    }

    /**
     * Sesle söylenen ürün fiyatı, harcama kaydedilince: telefondaki kayda eklenir; onay varsa havuza
     * source 'voice' ile gider (hak kazandırmaz), onay hiç sorulmadıysa bir kez sorulur.
     * Kullanıcı tutarı düzenlediyse kaydedilen tutar kullanılır.
     */
    fun recordVoicePrice(item: VoicePriceItem, saved: TransactionItem) {
        if (saved.type != TransactionType.EXPENSE) return
        val price = MarketPrices.normalizePrice(saved.amount) ?: item.price
        val currency = saved.currencyCode.takeIf { Regex("^[A-Z]{3}$").matches(it) } ?: mainCurrency.code
        val now = System.currentTimeMillis()
        val id = MarketPrices.newReportId()
        val localItem = MarketPrices.LocalPriceItem(
            id, item.storeName, item.chainId, item.productName, price, currency, now, MarketPrices.SOURCE_VOICE
        )
        val local = transactionViewModel.marketPrices.local
        if (local != null) coroutineScope.launch(Dispatchers.IO) { local.add(listOf(localItem)) }
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(txt(R.string.voice_price_saved, item.productName), withDismissAction = true)
        }
        val chain = item.chainId ?: MarketPrices.chainKey(null, item.storeName) ?: return
        val report = MarketPrices.buildReport(
            id, item.productName, price, currency, chain, item.storeName, MarketPrices.SOURCE_VOICE, now, priceCity
        ) ?: return
        when (sharePrices) {
            true -> transactionViewModel.marketPrices.shareVoice(report)
            null -> pendingPriceShare = { transactionViewModel.marketPrices.shareVoice(report) }
            false -> Unit
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessingGallery = true
            coroutineScope.launch {
                val result = analyzeReceiptUri(context, uri)
                isProcessingGallery = false
                showAiInputHub = false
                if (result != null) {
                    openReceiptDraft(result)
                    onReceiptScanned(result)
                } else {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(txt(R.string.secilen_fotograf_okunamadi))
                }
            }
        }
    }

    // Sesle giriş: uygulama içi ekran (VoiceInputOverlay) açık mı.
    var showVoiceInput by remember { mutableStateOf(false) }

    /** Söylenen cümleyi ayrıştırır ve gider düzenleyicisini doldurulmuş olarak açar. */
    fun handleSpokenText(spokenText: String) {
        if (spokenText.isBlank()) return
        val parsed = VoiceExpenseParser.parse(spokenText, Strings.locale.toLanguageTag(), mainCurrency.code)
        val category = TransactionCategory.fromId(parsed.categoryId)
        openNewDraft(
            if (parsed.isIncome) TransactionType.INCOME else TransactionType.EXPENSE,
            // Ayrıştırıcı noktalı sabit biçim üretir ("1.125"); düzenleyici tutarı kullanıcının diline göre
            // okuduğu için tutar burada o dilin ondalık ayracıyla ve binlik ayraçsız yazılır.
            totalText = parsed.amountText?.toBigDecimalOrNull()?.let { value ->
                java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols.getInstance(CurrencyPreference.locale))
                    .format(value)
            },
            title = parsed.title,
            category = category,
            subCategoryId = parsed.subCategoryId,
            currencyCode = parsed.currencyCode
        )
        // Market + ürün + fiyat söylendiyse ("Migros, süt, 70 TL") kayıt anında fiyat da saklanır (gelirde değil).
        pendingVoicePrice = if (parsed.isIncome) null
            else parseVoicePriceItem(spokenText, Strings.locale.toLanguageTag(), mainCurrency.code)
    }

    // Yedek yol: cihazda uygulama içi ses tanıma yoksa sistemin (Google) penceresi kullanılır.
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                handleSpokenText(spoken)
            } else {
                // Boş sonuçta sessizce hiçbir şey olmuyordu.
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(txt(R.string.voice_error_no_match))
                }
            }
        }
    }

    // Düzenleyici kapandığında bekleyen menü veya profil geçişini uygula.
    LaunchedEffect(activeType, pendingTabAfterEditor, pendingProfileAfterEditor, pendingAiAfterEditor) {
        if (activeType == null) {
            val aiAction = pendingAiAfterEditor
            if (aiAction != null) {
                pendingAiAfterEditor = null
                if (aiAction == "income") {
                    openNewDraft(TransactionType.INCOME, fromAiFlow = false)
                } else {
                    showAiInputHub = true
                }
            } else if (pendingProfileAfterEditor) {
                showSettings = true
                pendingProfileAfterEditor = false
            } else if (pendingTabAfterEditor != null) {
                selectedTab = pendingTabAfterEditor!!
                pendingTabAfterEditor = null
            }
        }
    }

    fun commitCards(cards: List<DashboardCardItem>) {
        val (visible, hidden) = cards.partition { it.isVisible }
        dashboardCards = fillGaps(visible) + hidden
    }

    fun updateCard(cardId: String, transform: (DashboardCardItem) -> DashboardCardItem) {
        commitCards(dashboardCards.map { if (it.type.id == cardId) transform(it) else it })
    }

    val toggleCardExpand: (String) -> Unit = { id ->
        updateCard(id) { it.copy(isExpanded = !it.isExpanded) }
    }

    val hideCard: (String) -> Unit = { id ->
        updateCard(id) { it.copy(isVisible = false) }
    }

    // Günlük hatırlatıcı bildirimine dokunuldu: üstteki ekranlar kapanır ve yeni gider düzenleyicisi açılır.
    val addExpenseRequested = LaunchRequests.addExpense
    LaunchedEffect(addExpenseRequested) {
        if (addExpenseRequested) {
            LaunchRequests.addExpense = false
            showSettings = false
            showReceiptScanner = false
            showVoiceInput = false
            openNewDraft(TransactionType.EXPENSE)
        }
    }

    // İşlemler listesi ve Genel Bakış "Son işlemler" satırı aynı düzenleyiciyi açar;
    // ekrandaki dönüştürülmüş kopya değil, kaydın özgün hâli düzenlenir.
    fun openTransactionEditor(item: TransactionItem) {
        if (item.type == TransactionType.TRANSFER) {
            transferEditor = TransferEditorRequest(originalOf(item))
        } else {
            editorFromAiFlow = false
            editorInitialType = null
            editingTransaction = originalOf(item)
        }
    }

    val setVisibleCardsOrder: (List<DashboardCardItem>) -> Unit = { reorderedVisible ->
        val hidden = dashboardCards.filterNot { it.isVisible }
        commitCards(reorderedVisible + hidden)
    }

    fun saveTransaction(item: TransactionItem) {
        val safeAmount = normalizeMoney(item.amount) ?: return
        val safeCategory = item.category.takeIf { it.defaultType == item.type }
            ?: fallbackCategory(item.type)
        val isTransfer = item.type == TransactionType.TRANSFER
        // Transferin iki ucu da geçerli ve farklı hesap olmalı; tutar hedef birimde saklanır.
        val safeTransferAmount = if (isTransfer) {
            val target = item.transferToAccountId?.takeIf { it != item.accountId } ?: return
            if (target.isBlank()) return
            normalizeMoney(item.transferToAmount ?: safeAmount) ?: return
        } else null
        val oldRecurringId = transactions.firstOrNull { it.id == item.id }?.recurringId
        val recurrenceToStop = if (!item.isRecurring) {
            (item.recurringId ?: oldRecurringId)?.takeIf { it.isNotBlank() }
        } else null

        // Bir tekrarlayan işlemi kapatınca yalnızca o satırı değil, bağlı planı da sonlandır.
        if (recurrenceToStop != null) {
            transactions.indices.forEach { index ->
                val existing = transactions[index]
                if (existing.recurringId == recurrenceToStop) {
                    transactions[index] = existing.copy(isRecurring = false, recurringId = null)
                }
            }
        }

        val safeItem = item.copy(
            title = item.title.trim(),
            amount = safeAmount,
            originalAmount = null,
            category = safeCategory,
            categoryId = storedCategoryId(item, safeCategory),
            subCategoryId = if (isTransfer) null else item.subCategoryId,
            isRecurring = item.isRecurring && !isTransfer,
            transferToAccountId = if (isTransfer) item.transferToAccountId else null,
            transferToAmount = safeTransferAmount,
            recurringId = if (item.isRecurring && !isTransfer) {
                item.recurringId?.takeIf { it.isNotBlank() } ?: item.id
            } else null
        )
        val existingIndex = transactions.indexOfFirst { it.id == safeItem.id }
        if (existingIndex >= 0) transactions[existingIndex] = safeItem
        else transactions.add(0, safeItem)
    }

    // Kendiliğinden işlenmiş bir tekrarlayan kayıt silinirse aynı gün bir daha eklenmez.
    fun rememberDismissedAutoRecords(removed: List<TransactionItem>) {
        val ids = removed.map { it.id }.filter { it.startsWith(AUTO_RECURRING_PREFIX) }
        if (ids.isEmpty()) return
        coroutineScope.launch { settingsPrefs.addDismissedAutoRecords(ids) }
        // Diğer cihazlar da bilsin: yoksa onlar aynı günü yeniden üretip buluta geri yazar.
        // Misafirin verisi buluta gitmez (hesabı da yoktur).
        if (!isGuest) transactionViewModel.cloud.pushAutoRecordDismissals(ids)
    }

    fun deleteTransactionWithUndo(item: TransactionItem) {
        val index = transactions.indexOfFirst { it.id == item.id }
        if (index < 0) return
        // Geri alındığında gösterim kopyası değil, özgün kayıt geri eklenir.
        val removedItem = transactions.removeAt(index)
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = txt(R.string.silindi, item.displayTitle()),
                actionLabel = txt(R.string.geri_al),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                // Bildirim açıkken aynı kayıt buluttan ya da otomatik tekrardan geri gelmiş olabilir;
                // ikinci kez eklemek listede yinelenen anahtar (çökme) ve çift kayıt demektir.
                if (transactions.none { it.id == removedItem.id }) {
                    transactions.add(index.coerceIn(0, transactions.size), removedItem)
                }
            } else {
                rememberDismissedAutoRecords(listOf(removedItem))
            }
        }
    }

    fun deleteMultipleWithUndo(ids: Set<String>) {
        if (ids.isEmpty()) return
        val removed = transactions.filter { it.id in ids }
        transactions.removeAll { it.id in ids }
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = txtPlural(R.plurals.islem_silindi, removed.size),
                actionLabel = txt(R.string.geri_al),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                val present = transactions.mapTo(HashSet()) { it.id }
                transactions.addAll(0, removed.filter { it.id !in present })
            } else {
                rememberDismissedAutoRecords(removed)
            }
        }
    }

    fun repeatTransactionNow(item: TransactionItem) {
        val copy = originalOf(item).copy(
            id = UUID.randomUUID().toString(),
            timestampMillis = System.currentTimeMillis(),
            isRecurring = false,
            recurringId = null
        )
        transactions.add(0, copy)
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = txt(R.string.bugune_tekrarlandi, item.displayTitle()),
                duration = SnackbarDuration.Short
            )
        }
    }

    // ---- Ana para birimi / ülke değişikliği ----
    fun hasMoneyData(): Boolean =
        transactions.isNotEmpty() || categoryLimits.isNotEmpty() || monthlyLimit > 0.0 ||
            savingsTarget > 0.0 || savingsCurrent > 0.0 || savingsContributions.isNotEmpty() ||
            accountEntities.any { it.openingBalance != 0.0 }

    fun requestMainCurrencyChange(target: AppCurrency) {
        if (target == mainCurrency) return
        // Henüz para verisi yoksa çevrilecek bir şey yoktur; doğrudan geçilir. Boş hesaplar
        // (ör. ilk açılışta oluşan ana hesap) yeni ana birime taşınır.
        if (!hasMoneyData()) {
            // ViewModel kapsamında yazılır: ilk açılış sorusunda dil de değişirse etkinlik hemen yeniden
            // kurulur ve ekranın kapsamı iptal olur; hesap eski birimde kalıyordu.
            accountEntities
                .filter { it.currencyCode.equals(mainCurrency.code, ignoreCase = true) }
                .forEach { account ->
                    transactionViewModel.viewModelScope.launch { transactionViewModel.saveAccount(account.copy(currencyCode = target.code)) }
                }
            currency = target.displayLabel
            return
        }
        pendingCurrencyChange = target
        coroutineScope.launch { ExchangeRateRepository.refresh(context) }
    }

    /**
     * Ana birimi değiştirir. Limitler ve birikim (ana birimde tutulan bütçe ayarları) her zaman
     * çevrilir; [convertRecords] true ise işlemler de bugünkü kurla kalıcı olarak dönüştürülür.
     */
    fun applyMainCurrencyChange(target: AppCurrency, rates: ExchangeRates, convertRecords: Boolean) {
        val from = mainCurrency
        // Limit ve birikim değerleri yuvarlanmadan çevrilir: TL → € → TL gibi gidiş-dönüşlerde
        // kuruş sapması (2.500 → 2.500,08) oluşmaz; ekranda zaten biçimlenerek gösterilir.
        fun convertSetting(value: Double): Double =
            rates.convert(value, from.code, target.code) ?: value

        categoryLimits.keys.toList().forEach { key ->
            categoryLimits[key]?.let { categoryLimits[key] = convertSetting(it) }
        }
        // Web'de özel kategorilere konan limitler de aynı kurla çevrilir (iOS ile aynı).
        foreignCategoryLimits.keys.toList().forEach { key ->
            foreignCategoryLimits[key]?.let { foreignCategoryLimits[key] = convertSetting(it) }
        }
        savingsTarget = convertSetting(savingsTarget)
        savingsCurrent = convertSetting(savingsCurrent)
        monthlyLimit = convertSetting(monthlyLimit)
        savingsContributions.indices.forEach { index ->
            val contribution = savingsContributions[index]
            savingsContributions[index] = contribution.copy(amount = convertSetting(contribution.amount))
        }
        if (convertRecords) {
            // Eski ana birimdeki hesaplar yeni birime geçer; döviz hesapları (ör. € hesabı) ve
            // onlardaki kayıtlar kendi biriminde kalır. Transferde iki uç ayrı ayrı ele alınır.
            val convertedAccounts = accountEntities
                .filter { it.currencyCode.equals(from.code, ignoreCase = true) }
                .map { it.id }
                .toSet()
            accountEntities.filter { it.id in convertedAccounts }.forEach { account ->
                val opening = rates.convert(account.openingBalance, from.code, target.code) ?: account.openingBalance
                coroutineScope.launch {
                    transactionViewModel.saveAccount(
                        account.copy(currencyCode = target.code, openingBalance = roundMoney(opening, target.fractionDigits))
                    )
                }
            }
            transactions.indices.forEach { index ->
                var item = transactions[index]
                if (item.accountId in convertedAccounts && !item.currencyCode.equals(target.code, ignoreCase = true)) {
                    rates.convert(item.amount, item.currencyCode, target.code)?.let { converted ->
                        item = item.copy(amount = roundMoney(converted, target.fractionDigits), currencyCode = target.code)
                    }
                }
                val received = item.transferToAmount
                if (item.type == TransactionType.TRANSFER && item.transferToAccountId in convertedAccounts && received != null) {
                    rates.convert(received, from.code, target.code)?.let { converted ->
                        item = item.copy(transferToAmount = roundMoney(converted, target.fractionDigits))
                    }
                }
                if (item != transactions[index]) transactions[index] = item
            }
            val convertedTrades = tradeEntities.filter { it.accountId in convertedAccounts && it.cashAmount != null }.map { trade ->
                val converted = rates.convert(trade.cashAmount ?: 0.0, from.code, target.code)
                trade.copy(cashAmount = converted?.let { roundMoney(it, target.fractionDigits) } ?: trade.cashAmount)
            }
            if (convertedTrades.isNotEmpty()) coroutineScope.launch { transactionViewModel.saveTrades(convertedTrades) }
        }
        currency = target.displayLabel
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = txt(R.string.ana_para_birimi_olarak, target.displayName(Strings.locale), target.symbol),
                duration = SnackbarDuration.Short
            )
        }
    }

    val activity = context as? Activity
    // Ana sekmelerde geri: Genel Bakış dışındaysa Genel Bakış'a döner; Genel Bakış'taysa uygulama
    // arka plana alınır. Üstteki ekranların (ayarlar, detaylar, editör vb.) kendi geri işleyicileri var.
    BackHandler(enabled = activeType == null && !showCardManagerSheet && !showSettings && !showReceiptScanner && !showAiInputHub && !showAccounts && !showInvestments && !showFamily && !showMarketPrices && !showLabelFlow && !showSavings && !showCardSpending && detailSection == null) {
        if (selectedTab != 0) {
            selectedTab = 0
        } else {
            activity?.moveTaskToBack(true)
        }
    }

    // İşlem satırları hesap adlarını buradan okur (gönderen → alan hesap, hesap etiketi).
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    // Özel kategoriler (kimlik → kayıt): işlem satırları gerçek adı/simgesi için buradan okur.
    val customCategoriesById = remember(expenseCategoryGroups, incomeCategoryGroups) {
        (expenseCategoryGroups + incomeCategoryGroups).map { it.category }.filter { it.isCustom }.associateBy { it.id }
    }
    val subCategoriesById = remember(expenseCategoryGroups, incomeCategoryGroups) {
        (expenseCategoryGroups + incomeCategoryGroups).flatMap { it.subCategories }.associateBy { it.id }
    }
    CompositionLocalProvider(
        LocalAccounts provides accountsById,
        LocalCategoryEntities provides customCategoriesById,
        LocalSubCategories provides subCategoriesById
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = GoFlowsColors.background,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = GoFlowsColors.cardActive,
                        contentColor = GoFlowsColors.textPrimary,
                        actionColor = GoFlowsColors.accent,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            topBar = {
                GoFlowsTopBar(
                    barColor = GoFlowsColors.surface,
                    // İşlem düzenleyici açıkken kategori düzenleme kısayolu gizlenir.
                    showCardEditIcon = selectedTab == 0 && activeType == null,
                    onEditCardsClick = { showCardManagerSheet = true },
                    profileName = profileName,
                    profilePhotoPath = profilePhotoPath,
                    onProfileClick = {
                        if (activeType != null) {
                            pendingProfileAfterEditor = true
                            pendingTabAfterEditor = null
                        } else {
                            showSettings = true
                        }
                    }
                )
            },
            bottomBar = {
                GoFlowsBottomBar(
                    barColor = GoFlowsColors.surface,
                    selectedIndex = selectedTab,
                    onTabSelected = { tab ->
                        // Düzenleyici açıkken sekme değişikliği doğrudan uygulanmaz;
                        // kaydedilmemiş değişiklik varsa düzenleyici uyarı gösterir.
                        if (activeType != null) {
                            pendingProfileAfterEditor = false
                            pendingTabAfterEditor = tab
                        } else {
                            pendingProfileAfterEditor = false
                            selectedTab = tab
                        }
                    },
                    onAiTap = {
                        if (activeType != null) {
                            pendingTabAfterEditor = null
                            pendingProfileAfterEditor = false
                            pendingAiAfterEditor = "hub"
                        } else {
                            showAiInputHub = true
                        }
                    },
                    onAiLongPress = {
                        if (activeType != null) {
                            pendingTabAfterEditor = null
                            pendingProfileAfterEditor = false
                            pendingAiAfterEditor = "income"
                        } else {
                            openNewDraft(TransactionType.INCOME, fromAiFlow = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Dönem başlangıç günü değişince ekranlar yeni dönemle baştan kurulur.
                key(BudgetPeriod.startDay) {
                when (selectedTab) {
                    0 -> GenelBakisContent(
                        cards = dashboardCards,
                        transactions = displayTransactions,
                        unconvertedCount = unconvertedCount,
                        upcomingHorizonDays = settingsState.storyHorizonDays,
                        categoryLimits = categoryLimits.toMap(),
                        savingsCurrent = savingsCurrent,
                        savingsTarget = savingsTarget,
                        savingsContributions = savingsContributions,
                        onToggleExpand = toggleCardExpand,
                        onHideCard = hideCard,
                        onReorderVisibleCards = setVisibleCardsOrder,
                        onSeeAllTransactionsClick = { selectedTab = 1 },
                        onTransactionClick = { item -> openTransactionEditor(item) },
                        onBudgetCardClick = { budgetFocus = BudgetSection.TOP; selectedTab = 2 },
                        accountsTotal = accountsTotal,
                        accountsTotalApproximate = accountsTotalApproximate,
                        accountCount = activeAccounts.size,
                        onAccountsCardClick = { showAccounts = true },
                        portfolio = portfolio,
                        onInvestmentsCardClick = { showInvestments = true },
                        family = familyCardSummary,
                        onFamilyCardClick = { if (isGuest) showGuestLocked() else showFamily = true },
                        onSavingsCardClick = { showSavings = true },
                        onPaymentsCardClick = { detailSection = BudgetSection.RECURRING },
                        onLimitsCardClick = { detailSection = BudgetSection.LIMITS },
                        onCardsCardClick = { showCardSpending = true },
                        market = marketCardSummary,
                        onMarketCardClick = { if (isGuest) showGuestLocked() else showMarketPrices = true }
                    )
                    1 -> IslemlerContent(
                        transactions = displayTransactions,
                        onEditTransaction = { item -> openTransactionEditor(item) },
                        onDeleteTransaction = { item -> deleteTransactionWithUndo(item) },
                        onDeleteMultiple = { ids -> deleteMultipleWithUndo(ids) },
                        onRepeatTransaction = { item -> repeatTransactionNow(item) }
                    )
                    2 -> budgetContent(null)
                    3 -> RaporlarContent(transactions = displayTransactions)
                }
                }
            }

            if (showCardManagerSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showCardManagerSheet = false },
                    containerColor = GoFlowsColors.card,
                    contentColor = GoFlowsColors.textPrimary
                ) {
                    CardManagerSheetContent(
                        cards = dashboardCards,
                        onToggleVisibility = { id ->
                            updateCard(id) { it.copy(isVisible = !it.isVisible) }
                        },
                        onReorder = { reordered -> commitCards(reordered) }
                    )
                }
            }

            if (activeType != null) {
                val isFreshCategoryPreset = editingTransaction != null &&
                        editingTransaction?.amount == 0.0 &&
                        editingTransaction?.title.isNullOrBlank()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(GoFlowsColors.background)
                        .zIndex(999f)
                ) {
                    // Yeni giriş geldiğinde düzenleyicinin bütün iç durumu sıfırlanır.
                    key(editorSession) {
                        TransactionEditorSheet(
                            categoryViewModel = transactionViewModel,
                            initialType = activeType,
                            existingItem = if (isFreshCategoryPreset) null else editingTransaction,
                            presetCategory = voicePresetCategory ?: (if (isFreshCategoryPreset) editingTransaction?.category else null),
                            presetSubCategoryId = voicePresetSubCategoryId ?: (if (isFreshCategoryPreset) editingTransaction?.subCategoryId else null),
                            categoryUsage = transactions.groupingBy { it.category }.eachCount(),
                            currencyCode = mainCurrency.code,
                            accounts = activeAccounts,
                            categoryUsageById = transactions.groupingBy { it.categoryId }.eachCount(),
                            expenseCategoryGroups = expenseCategoryGroups,
                            incomeCategoryGroups = incomeCategoryGroups,
                            frequentExpenseSubCategories = frequentExpenseSubCategories,
                            frequentIncomeSubCategories = frequentIncomeSubCategories,
                            scannedPhotoPath = scannedPhotoPath,
                            scannedTotalText = scannedTotalText,
                            initialTitle = voicePrefillTitle,
                            presetCurrencyCode = voicePresetCurrencyCode,
                            presetTimestampMillis = receiptPresetTimestamp,
                            presetPaymentMethod = presetPaymentMethod,
                            // Yeni kayıtta tür, açıldığı yerden gelir (Gider Ekle / Gelir Ekle / uzun basma);
                            // üstteki Gelir/Gider seçici yalnızca var olan bir kaydı düzenlerken gösterilir.
                            showTypeSelector = !editorFromAiFlow && editingTransaction != null && !isFreshCategoryPreset,
                            pendingExitRequest = pendingTabAfterEditor != null || pendingProfileAfterEditor || pendingAiAfterEditor != null,
                            onCancelPendingExit = {
                                pendingTabAfterEditor = null
                                pendingProfileAfterEditor = false
                                pendingAiAfterEditor = null
                            },
                            onAmountImeDone = {},
                            onCustomCategoryDeleted = { deletedId ->
                                // Silinen özel kategorideki kayıtlar bellekte de "Diğer"e taşınır;
                                // aksi halde sonraki eşitleme var olmayan kategoriyi yazmaya çalışırdı.
                                transactions.indices.forEach { index ->
                                    val existing = transactions[index]
                                    if (existing.categoryId == deletedId) {
                                        val fallback = fallbackCategory(existing.type)
                                        transactions[index] = existing.copy(
                                            category = fallback,
                                            categoryId = fallback.id,
                                            subCategoryId = null
                                        )
                                    }
                                }
                            },
                            onSave = { saved ->
                                saveTransaction(saved)
                                pendingVoicePrice?.let { recordVoicePrice(it, saved) }
                                pendingVoicePrice = null
                                editorInitialType = null
                                editingTransaction = null
                                scannedPhotoPath = null
                                scannedTotalText = null
                                voicePrefillTitle = null
                                voicePresetCategory = null
                                voicePresetSubCategoryId = null
                                voicePresetCurrencyCode = null
                                receiptPresetTimestamp = null
                                presetPaymentMethod = null
                                editorFromAiFlow = false
                            },
                            onDelete = if (!isFreshCategoryPreset && editingTransaction != null) {
                                {
                                    val target = editingTransaction!!
                                    deleteTransactionWithUndo(target)
                                    pendingVoicePrice = null
                                    editorInitialType = null
                                    editingTransaction = null
                                    scannedPhotoPath = null
                                    scannedTotalText = null
                                    voicePrefillTitle = null
                                    voicePresetCategory = null
                                    voicePresetSubCategoryId = null
                                    voicePresetCurrencyCode = null
                                    receiptPresetTimestamp = null
                                    presetPaymentMethod = null
                                    editorFromAiFlow = false
                                }
                            } else null,
                            // "Aileye de ekle": aileye üyeyken yeni gelir/giderin yeni kimlikli bir kopyası aileye
                            // yazılır (aile işlem ekranının kullandığı kaydetme ile). Tekrarlar aileye gitmez.
                            onAlsoAddToFamily = if (familyState.household != null) {
                                { saved: TransactionItem ->
                                    val safeAmount = normalizeMoney(saved.amount)
                                    if (safeAmount != null) {
                                        FamilyModels.familyCopyOf(
                                            personal = saved.copy(
                                                amount = safeAmount,
                                                categoryId = storedCategoryId(saved, saved.category)
                                            ).toRoomEntity(),
                                            newId = UUID.randomUUID().toString(),
                                            createdBy = userId
                                        )?.let { transactionViewModel.family.saveTransaction(it) }
                                    }
                                }
                            } else null,
                            onDismiss = {
                                pendingVoicePrice = null
                                editorInitialType = null
                                editingTransaction = null
                                scannedPhotoPath = null
                                scannedTotalText = null
                                voicePrefillTitle = null
                                voicePresetCategory = null
                                voicePresetSubCategoryId = null
                                voicePresetCurrencyCode = null
                                receiptPresetTimestamp = null
                                presetPaymentMethod = null
                                editorFromAiFlow = false
                            }
                        )
                    }
                }
            }
        }

        // Hesaplar ekranı (tam ekran overlay): bakiyeler, hesap ekleme/düzenleme, transfer.
        if (showAccounts) {
            AccountsScreen(
                accounts = accounts,
                balances = accountBalances,
                total = accountsTotal,
                totalApproximate = accountsTotalApproximate,
                accountsWithRecords = accountsWithRecords,
                nextSortOrder = (accountEntities.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                onBack = {
                    showAccounts = false
                    if (returnToSettings) { returnToSettings = false; showSettings = true }
                },
                onSaveAccount = { entity -> coroutineScope.launch { transactionViewModel.saveAccount(entity) } },
                onDeleteAccount = { account ->
                    coroutineScope.launch {
                        transactionViewModel.deleteAccount(account.id)
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = txt(R.string.silindi, account.displayName),
                            duration = SnackbarDuration.Short
                        )
                    }
                },
                onNewTransfer = { transferEditor = TransferEditorRequest(null) }
            )
        }

        // Aile bütçesi ekranı (tam ekran overlay): ortak işlemler, limitler ve üyeler.
        // Ayarlar'dan da açıldığı için Ayarlar'ın üstünde çizilir (aşağıda).

        // Yatırımlar ekranı (tam ekran overlay): altın, hisse, kripto; fiyatlar otomatik.
        if (showInvestments) {
            InvestmentsScreen(
                assets = assetEntities,
                trades = tradeEntities,
                accounts = accounts,
                rates = exchangeRates,
                country = selectedCountry,
                onBack = {
                    showInvestments = false
                    if (returnToSettings) { returnToSettings = false; showSettings = true }
                },
                onSaveTrade = { asset, trade -> coroutineScope.launch { transactionViewModel.saveTrade(asset, trade) } },
                onDeleteTrade = { trade -> coroutineScope.launch { transactionViewModel.deleteTrade(trade.id) } },
                onDeleteAsset = { asset ->
                    coroutineScope.launch {
                        transactionViewModel.deleteAsset(asset.id)
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(message = txt(R.string.silindi, asset.displayName), duration = SnackbarDuration.Short)
                    }
                }
            )
        }

        transferEditor?.let { request ->
            TransferEditorDialog(
                accounts = accounts,
                existing = request.existing,
                rates = exchangeRates,
                onSave = { item ->
                    saveTransaction(item)
                    transferEditor = null
                },
                onDelete = request.existing?.let { existing ->
                    {
                        deleteTransactionWithUndo(existing)
                        transferEditor = null
                    }
                },
                onDismiss = { transferEditor = null }
            )
        }

        // AI Hızlı İşlem Seçim Ekranı (tam ekran overlay).
        if (showAiInputHub) {
            AiInputHubOverlay(
                isProcessingGallery = isProcessingGallery,
                onDismiss = { showAiInputHub = false },
                onReceiptScan = {
                    showAiInputHub = false
                    if (ensureScanCredit()) showReceiptScanner = true
                },
                onGallerySelect = {
                    if (ensureScanCredit()) {
                        galleryPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                },
                onVoiceInput = {
                    showAiInputHub = false
                    if (isInAppSpeechAvailable(context)) {
                        showVoiceInput = true
                        return@AiInputHubOverlay
                    }
                    runCatching {
                        val languageTag = AppLanguage.speechTag(Strings.locale)
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, txt(R.string.voice_prompt))
                        }
                        voiceLauncher.launch(intent)
                    }.onFailure {
                        // Cihazda ses tanıma uygulaması yoksa sessizce hiçbir şey olmuyordu.
                        android.widget.Toast.makeText(
                            context,
                            txt(R.string.voice_error_generic),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onManualEntry = { openNewDraft(TransactionType.EXPENSE) },
                onIncomeEntry = { openNewDraft(TransactionType.INCOME) }
            )
        }

        // Sesle giriş: Google ses tanıması, sistem penceresi yerine uygulamanın kendi ekranında.
        if (showVoiceInput) {
            VoiceInputOverlay(
                onResult = { spokenText ->
                    showVoiceInput = false
                    handleSpokenText(spokenText)
                },
                onDismiss = { showVoiceInput = false }
            )
        }

        // Fiş tarama kamerası (tam ekran overlay).
        if (showReceiptScanner) {
            // Geri tuşu yalnızca tarama ekranını kapatır (yoksa sistem uygulamayı kapatıyordu).
            // Yedek kameranın kendi BackHandler'ı sonra eklendiği için o açıkken öncelik ondadır.
            BackHandler { showReceiptScanner = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1000f)
            ) {
                ReceiptScanScreen(
                    onClose = { showReceiptScanner = false },
                    onCaptured = { capture ->
                        showReceiptScanner = false
                        openReceiptDraft(capture)
                        onReceiptScanned(capture)
                    },
                    onManualEntry = {
                        showReceiptScanner = false
                        openNewDraft(TransactionType.EXPENSE)
                    }
                )
            }
        }

        // Profil ikonu ile açılan sadeleştirilmiş Ayarlar ekranı (tam ekran overlay).
        if (showSettings) {
            SettingsScreen(
                guestMode = GuestSession.isGuestUser(userId),
                onBack = { showSettings = false },
                userPrefs = prefs,
                profileName = profileName,
                onUpdateProfileName = { profileName = it },
                profileEmail = profileEmail,
                onUpdateProfileEmail = { profileEmail = it },
                profilePhotoPath = profilePhotoPath,
                onUpdateProfilePhoto = { profilePhotoPath = it },
                currency = mainCurrency.displayLabel,
                onUpdateCurrency = { label -> requestMainCurrencyChange(AppCurrency.fromSetting(label)) },
                country = selectedCountry.storageName,
                onUpdateCountry = { name ->
                    val newCountry = AppCountry.fromName(name)
                    country = newCountry.storageName
                    // Ülke değişince o ülkenin para birimine geçmeyi öner (zorunlu değil).
                    if (newCountry.defaultCurrency != mainCurrency) pendingCountrySuggestion = newCountry
                },
                transactions = transactions,
                onCreateBackup = {
                    // Durum ana iş parçacığında kopyalanır; JSON'un büyük kısmı arka planda üretilir.
                    val txSnapshot = transactions.toList()
                    val limitsSnapshot = categoryLimits.toMap()
                    val contribSnapshot = savingsContributions.toList()
                    val accountSnapshot = accountEntities.toList()
                    val assetSnapshot = assetEntities.toList()
                    val tradeSnapshot = tradeEntities.toList()
                    val groups = expenseCategoryGroups + incomeCategoryGroups
                    val target = savingsTarget
                    val current = savingsCurrent
                    val monthly = monthlyLimit
                    val currencyCode = mainCurrency.code
                    kotlinx.coroutines.withContext(Dispatchers.Default) {
                        buildBackupJson(
                            transactions = txSnapshot,
                            categoryLimits = limitsSnapshot,
                            savingsContributions = contribSnapshot,
                            savingsTarget = target,
                            savingsCurrent = current,
                            mainCurrencyCode = currencyCode,
                            accounts = accountSnapshot,
                            assets = assetSnapshot,
                            trades = tradeSnapshot,
                            categoryGroups = groups,
                            monthlyLimit = monthly
                        )
                    }
                },
                onRestoreBackup = restore@{ json ->
                    try {
                        // Önce bütün yedek bellekte ayrıştırılır ve denetlenir; bir sorun varsa mevcut
                        // veriye hiç dokunulmaz. Eskiden bozuk bir dosya bütün işlemleri siliyordu.
                        BackupValidation.problemOf(json)?.let { problem ->
                            Log.w("BackupRestore", "Yedek geri yüklenmedi: $problem")
                            return@restore false
                        }
                        val obj = JSONObject(json)
                        val txRaw = obj.optString("transactions_json", "")
                        val limitsRaw = obj.optString("category_limits_json", "")
                        val contribRaw = obj.optString("savings_contributions_json", "")
                        val restoredTransactions = if (txRaw.isNotBlank()) {
                            decodeTransactionsJson(txRaw) ?: return@restore false
                        } else null
                        val accountsRaw = obj.optString("accounts_json", "")
                        val restoredAccounts = accountsRaw.takeIf { it.isNotBlank() }?.let(::decodeAccounts)
                        val restoredCategories = obj.optString("custom_categories_json", "")
                            .takeIf { it.isNotBlank() }?.let(::decodeCustomCategories)
                        val investmentsRaw = obj.optString("investments_json", "")
                        val restoredInvestments = if (investmentsRaw.isNotBlank()) {
                            decodeInvestments(investmentsRaw) ?: return@restore false
                        } else null
                        val restoredMain = AppCurrency.fromCode(obj.optString("main_currency"))

                        prefs.edit {
                            if (txRaw.isNotBlank()) putString("transactions_json", txRaw)
                            if (limitsRaw.isNotBlank()) putString("category_limits_json", limitsRaw)
                            // Katkı alanı olmayan eski yedekte mevcut katkılar kalmaz; yedeğin durumu geri yüklenir.
                            putString("savings_contributions_json", contribRaw.ifBlank { "[]" })
                            if (obj.has("savings_target")) putString("savings_target", obj.getDouble("savings_target").toString())
                            if (obj.has("savings_current")) putString("savings_current", obj.getDouble("savings_current").toString())
                            if (obj.has("monthly_limit")) putString("monthly_limit", obj.getDouble("monthly_limit").toString())
                        }
                        categoryLimits.clear()
                        categoryLimits.putAll(decodeCategoryLimits(prefs).filterKeys { it.canHaveLimit })
                        savingsContributions.clear()
                        savingsContributions.addAll(decodeSavingsContributions(prefs))
                        savingsTarget = readSavedMoney(prefs, "savings_target", savingsTarget)
                        savingsCurrent = readSavedMoney(prefs, "savings_current", savingsCurrent)
                        monthlyLimit = readSavedMoney(prefs, "monthly_limit", monthlyLimit)
                        restoredMain?.let { currency = it.displayLabel }

                        // Room yazımları tek coroutine'de sırayla yapılır: özel kategoriler işlemlerden
                        // önce yazılmalıdır (yabancı anahtar). İşlem listesi en son değişir; onu Room'a
                        // işlem eşitlemesi yazar. Hesapları olmayan (eski sürüm) yedekte mevcut hesaplar korunur.
                        coroutineScope.launch {
                            try {
                                restoredCategories?.let { (cats, subs) -> transactionViewModel.restoreCustomCategories(cats, subs) }
                                restoredAccounts?.let { transactionViewModel.replaceAccounts(it, (restoredMain ?: mainCurrency).code) }
                                restoredInvestments?.let { (assets, trades) -> transactionViewModel.replaceInvestments(assets, trades) }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w("BackupRestore", "Yedeğin bir kısmı veritabanına yazılamadı", e)
                            }
                            restoredTransactions?.let {
                                transactions.clear()
                                transactions.addAll(it)
                            }
                        }
                        true
                    } catch (e: Exception) {
                        Log.w("BackupRestore", "Yedek geri yüklenemedi", e)
                        false
                    }
                },
                onClearAllData = {
                    // "Tüm işlemleri, limitleri ve birikimleri temizle": birikim hedefi ve
                    // katkılar dahil hiçbir finansal veri geride kalmaz.
                    transactions.clear()
                    categoryLimits.clear()
                    // Web'de özel kategorilere konan limitler de silinir; yoksa bütçe yazımı onları buluta geri yazardı.
                    foreignCategoryLimits.clear()
                    savingsContributions.clear()
                    savingsCurrent = 0.0
                    savingsTarget = 0.0
                    monthlyLimit = 0.0
                    // Hesaplar da sıfırlanır: yalnızca boş ana hesap kalır.
                    coroutineScope.launch { transactionViewModel.replaceAccounts(emptyList(), mainCurrency.code) }
                    coroutineScope.launch { transactionViewModel.replaceInvestments(emptyList(), emptyList()) }
                    prefs.edit { remove(KEY_NOTIFIED_BUDGET_ALERTS) }
                    // Telefonda tutulan 1 aylık fiyat kaydı da silinir.
                    transactionViewModel.marketPrices.local?.clear()
                },
                onNavigateToTab = { tab ->
                    showSettings = false
                    // Ayarlar'daki "Kategori limitlerini düzenle" Bütçe'de limitler bölümüne götürür.
                    if (tab == 2) budgetFocus = BudgetSection.LIMITS
                    selectedTab = tab
                },
                onLogout = onLogout,
                accountUsesPassword = accountUsesPassword,
                accountUsesApple = accountUsesApple,
                onDeleteAccount = deleteAccount,
                onOpenFamily = { showFamily = true },
                onOpenAccounts = { showSettings = false; returnToSettings = true; showAccounts = true },
                onOpenInvestments = { showSettings = false; returnToSettings = true; showInvestments = true },
                sharePrices = sharePrices,
                onSharePricesChange = updateSharePrices,
                priceCity = priceCity,
                onPriceCityChange = updatePriceCity
            )
        }

        // Ortak market fiyatları listesi (Genel Bakış kartından açılır).
        if (showMarketPrices) {
            MarketPricesScreen(
                repository = transactionViewModel.marketPrices,
                city = priceCity,
                onCityChange = updatePriceCity,
                onBack = { showMarketPrices = false },
                onAddLabel = { showLabelFlow = true }
            )
        }

        // Raf etiketi ekleme: fotoğraf → okunan ad ve fiyat → Paylaş.
        if (showLabelFlow) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1002f)
            ) {
                MarketLabelFlow(
                    repository = transactionViewModel.marketPrices,
                    prefs = prefs,
                    fallbackCurrency = mainCurrency.code,
                    city = priceCity,
                    onClose = { showLabelFlow = false },
                    onFinished = { message ->
                        showLabelFlow = false
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(message, withDismissAction = true)
                        }
                    }
                )
            }
        }

        if (showScanCreditsNone) {
            AlertDialog(
                onDismissRequest = { showScanCreditsNone = false },
                containerColor = GoFlowsColors.card,
                title = { Text(txt(R.string.scan_credits_none_title), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
                text = { Text(txt(R.string.scan_credits_none_body), color = GoFlowsColors.textSecondary) },
                confirmButton = {
                    TextButton(onClick = {
                        showScanCreditsNone = false
                        showLabelFlow = true
                    }) { Text(txt(R.string.market_prices_add_label), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showScanCreditsNone = false }) {
                        Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)
                    }
                }
            )
        }

        pendingPriceShare?.let { share ->
            // Dışarı dokunup kapatmak "Paylaşma" sayılır; soru yalnızca bir kez sorulur.
            AlertDialog(
                onDismissRequest = {
                    pendingPriceShare = null
                    updateSharePrices(false)
                },
                containerColor = GoFlowsColors.card,
                title = { Text(txt(R.string.share_prices_ask_title), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
                text = { Text(txt(R.string.share_prices_ask_body), color = GoFlowsColors.textSecondary) },
                confirmButton = {
                    TextButton(onClick = {
                        pendingPriceShare = null
                        updateSharePrices(true)
                        share()
                    }) { Text(txt(R.string.share_prices_ask_yes), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        pendingPriceShare = null
                        updateSharePrices(false)
                    }) { Text(txt(R.string.share_prices_ask_no), color = GoFlowsColors.textSecondary) }
                }
            )
        }

        if (showSavings) {
            SavingsScreen(
                current = savingsCurrent,
                target = savingsTarget,
                contributions = savingsContributions,
                safeToSpend = savingsSafeToSpend,
                onBack = { showSavings = false },
                onUpdateGoal = { newTarget, newCurrent ->
                    if (newTarget.isFinite() && newTarget >= 0.0) savingsTarget = newTarget
                    if (newCurrent.isFinite() && newCurrent >= 0.0) savingsCurrent = newCurrent
                },
                onAddToSavings = { delta, fromBudget -> addToSavings(delta, fromBudget) }
            )
        }

        detailSection?.let { section ->
            DashboardDetailFrame(
                title = if (section == BudgetSection.LIMITS) txt(R.string.kategori_limitleri) else txt(R.string.odemeler),
                onBack = { detailSection = null }
            ) {
                budgetContent(section)
            }
        }

        if (showCardSpending) {
            CreditCardSpendingScreen(
                transactions = displayTransactions,
                onBack = { showCardSpending = false }
            )
        }

        if (showFamily) {
            FamilyScreen(
                repository = transactionViewModel.family,
                myUid = userId,
                myName = profileName.ifBlank { profileEmail.substringBefore('@') },
                defaultCurrency = mainCurrency,
                rates = exchangeRates,
                onBack = { showFamily = false }
            )
        }

        if (needsRegionSetup && cloudSettingsChecked) {
            RegionSetupDialog(
                guessedCountry = deviceCountry,
                initialLanguage = AppLanguage.selected(context),
                onDone = { chosenCountry, chosenCurrency, chosenLanguage ->
                    needsRegionSetup = false
                    // İlk seçimler Ayarlar'daki listelerde en üstte gösterilir.
                    prefs.edit {
                        putString(REGION_SETUP_COUNTRY_KEY, chosenCountry.storageName)
                        putString(REGION_SETUP_CURRENCY_KEY, chosenCurrency.code)
                    }
                    country = chosenCountry.storageName
                    requestMainCurrencyChange(chosenCurrency)
                    // Dil değişimi etkinliği yeniden oluşturur; kayıtlar yazıldıktan sonra yapılır.
                    if (chosenLanguage != AppLanguage.selected(context)) {
                        var host: android.content.Context? = context
                        while (host is android.content.ContextWrapper && host !is android.app.Activity) host = host.baseContext
                        (host as? android.app.Activity)?.let { AppLanguage.apply(it, chosenLanguage) }
                    }
                }
            )
        }

        pendingCountrySuggestion?.let { suggested ->
            CountryCurrencySuggestionDialog(
                country = suggested,
                current = mainCurrency,
                onAccept = {
                    pendingCountrySuggestion = null
                    requestMainCurrencyChange(suggested.defaultCurrency)
                },
                onDismiss = { pendingCountrySuggestion = null }
            )
        }

        pendingCurrencyChange?.let { target ->
            MainCurrencyChangeDialog(
                from = mainCurrency,
                to = target,
                rates = exchangeRates,
                isRefreshing = ExchangeRateRepository.isRefreshing,
                onApply = { convertRecords ->
                    exchangeRates?.let { applyMainCurrencyChange(target, it, convertRecords) }
                    pendingCurrencyChange = null
                },
                onRetry = { coroutineScope.launch { ExchangeRateRepository.refresh(context, force = true) } },
                onDismiss = { pendingCurrencyChange = null }
            )
        }
    }
    }
}

// -----------------------------------------------------------------------------
// ANA PARA BİRİMİ VE ÜLKE DEĞİŞİKLİĞİ
// -----------------------------------------------------------------------------

internal fun formatRate(value: Double): String =
    NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 4
        roundingMode = RoundingMode.HALF_UP
    }.format(value)

@Composable
internal fun CountryCurrencySuggestionDialog(
    country: AppCountry,
    current: AppCurrency,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val suggested = country.defaultCurrency
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = { Text(txt(R.string.para_birimi_de_degissin), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Text(
                txt(R.string.icin_yaygin_para_birimi, country.displayName(Strings.locale), suggested.displayName(Strings.locale), suggested.symbol) +
                    txt(R.string.ana_para_birimini_yapmak, suggested.symbol) +
                    txt(R.string.istersen_ile_devam_edebilirsin, current.displayName(Strings.locale), country.displayName(Strings.locale)),
                color = GoFlowsColors.textSecondary,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onAccept) {
                Text(txt(R.string.kullan, suggested.symbol), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.ile_devam_et, current.symbol), color = GoFlowsColors.textSecondary)
            }
        }
    )
}

/**
 * Ana para birimi değişikliği onayı. Profesyonel finans uygulamalarındaki gibi iki yol sunar:
 * kayıtlar kendi birimlerinde kalır ve kurla çevrilerek gösterilir (önerilen) ya da
 * tüm kayıtlar bugünkü kurla kalıcı olarak yeni birime dönüştürülür.
 */
@Composable
internal fun MainCurrencyChangeDialog(
    from: AppCurrency,
    to: AppCurrency,
    rates: ExchangeRates?,
    isRefreshing: Boolean,
    onApply: (convertRecords: Boolean) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val canConvert = rates?.canConvert(from.code, to.code) == true
    var convertRecords by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = {
            Text(
                txt(R.string.ana_para_birimi_2, from.symbol, to.symbol),
                color = GoFlowsColors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!canConvert) {
                    Text(
                        if (isRefreshing) txt(R.string.guncel_doviz_kurlari_aliniyor)
                        else txt(R.string.mevcut_tutarlari_cevirmek_icin),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 14.sp
                    )
                    if (isRefreshing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = GoFlowsColors.accent)
                    }
                } else {
                    val rate = rates!!.convert(1.0, to.code, from.code) ?: 0.0
                    Text(
                        txt(R.string.guncel_kur_1, to.symbol, formatRate(rate), from.symbol),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    CurrencyChangeOption(
                        selected = !convertRecords,
                        title = txt(R.string.kayitlari_oldugu_gibi_koru),
                        description = txt(R.string.eski_islemlerin_olarak_kalir, from.symbol, to.symbol, to.symbol),
                        onClick = { convertRecords = false }
                    )
                    CurrencyChangeOption(
                        selected = convertRecords,
                        title = txt(R.string.tum_kayitlari_ya_cevir, to.symbol),
                        description = txt(R.string.butun_islemler_bugunku_kurla, to.symbol),
                        onClick = { convertRecords = true }
                    )
                    Text(
                        txt(R.string.kategori_limitlerin_ve_birikim, to.symbol),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            if (canConvert) {
                TextButton(onClick = { onApply(convertRecords) }) {
                    Text(txt(R.string.uygula), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onRetry, enabled = !isRefreshing) {
                    Text(txt(R.string.tekrar_dene), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
            }
        }
    )
}

@Composable
internal fun CurrencyChangeOption(
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                1.dp,
                if (selected) GoFlowsColors.accent else GoFlowsColors.divider,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = GoFlowsColors.accent)
        )
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = GoFlowsColors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(Modifier.height(3.dp))
            Text(description, color = GoFlowsColors.textSecondary, fontSize = 12.sp)
        }
    }
}

// ReceiptOcr.kt içinde aynı adlı, farklı yuvarlama yapan özel bir fonksiyon olduğu için dosyaya özel kalır.
private fun roundMoney(value: Double, fractionDigits: Int = 2): Double =
    BigDecimal.valueOf(value).setScale(fractionDigits, RoundingMode.HALF_UP).toDouble()
