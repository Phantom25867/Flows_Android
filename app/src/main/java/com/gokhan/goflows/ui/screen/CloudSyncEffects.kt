package com.gokhan.goflows.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.gokhan.goflows.data.cloud.CloudModels
import com.gokhan.goflows.data.cloud.CloudSyncRepository
import com.gokhan.goflows.data.cloud.CollectionMirror
import com.gokhan.goflows.data.cloud.DocMirror
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.viewmodel.TransactionViewModel
import com.gokhan.goflows.settings.SettingsPreferences
import com.gokhan.goflows.settings.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Bütçe ve ayar yazımları için kısa bekleme: yazarken her tuşta buluta gitmesin. */
private const val CLOUD_PUSH_DEBOUNCE_MS = 800L

/**
 * Ekran durumunda tutulan verilerin Firestore ile eşitlenmesi (telefon ↔ web ↔ iOS):
 * işlemler, bütçe (limitler + birikim), birikim katkıları ve ortak ayarlar. Room'da duran
 * veriler (özel kategoriler, hesaplar, yatırımlar) [TransactionViewModel.startCloudSync] ile eşitlenir.
 *
 * Firestore asıl kaynaktır; buradaki durum ve SharedPreferences yerel kopyadır. Buluttan gelen
 * değişiklik doğrudan ekran durumuna yazılır, mevcut kalıcılık efektleri de onu Room'a ve
 * tercihlere kaydeder. Ayrıntılar: Flows_Web `docs/veri-modeli.md`.
 */
@Composable
internal fun CloudSyncEffects(
    viewModel: TransactionViewModel,
    /** Hesap silinirken false yapılır: dinleyiciler durur, hiçbir şey buluta yazılmaz. */
    enabled: Boolean,
    /** Değişince yansılar baştan kurulur (hesap silme yarıda kaldığında ilk eşitleme yeniden yapılır). */
    generation: Int,
    roomInitialized: Boolean,
    transactions: SnapshotStateList<TransactionItem>,
    categoryLimits: SnapshotStateMap<TransactionCategory, Double>,
    /**
     * Telefonda limit konamayan (özel ya da bilinmeyen) kategorilerin buluttaki limitleri (kimlik → tutar).
     * Ekrana alınmazlar ama buluta yazılan bütçede korunurlar; yoksa telefon web'de konan bu limitleri
     * silerdi. Ana ekranda tutulur, çünkü ana para birimi değişince yerleşik limitlerle birlikte çevrilir.
     * Değişmesi bütçe yazımını tetikler. [generation] değişince yeni (boş) bir harita verilmelidir.
     */
    foreignLimits: SnapshotStateMap<String, Double>,
    savingsTarget: Double,
    onSavingsTargetChange: (Double) -> Unit,
    savingsCurrent: Double,
    onSavingsCurrentChange: (Double) -> Unit,
    savingsContributions: SnapshotStateList<SavingsContribution>,
    monthlyLimit: Double,
    onMonthlyLimitChange: (Double) -> Unit,
    currency: String,
    onCurrencyChange: (String) -> Unit,
    country: String,
    onCountryChange: (String) -> Unit,
    settingsPrefs: SettingsPreferences,
    settingsState: SettingsUiState,
    /** Fişten fiyat paylaşımı onayı (kullanıcıya özel); null = henüz sorulmadı. */
    sharePrices: Boolean? = null,
    onSharePricesChange: (Boolean) -> Unit = {},
    /** Ürün aramasında ve paylaşılan fiyatlarda kullanılan şehir (kullanıcıya özel); null = tüm şehirler. */
    priceCity: String? = null,
    onPriceCityChange: (String?) -> Unit = {},
    /** Ayar belgesinin ilk sunucu yanıtı geldiğinde (belge olsun olmasın) bir kez çağrılır. */
    onSettingsServerSeen: () -> Unit = {},
    /** Otomatik tekrar kaydının bulut verisini beklemesi için (bkz. [AutoRecordSyncState]). */
    autoRecordSync: AutoRecordSyncState? = null
) {
    val scope = rememberCoroutineScope()
    val cloud = viewModel.cloud

    // Geri çağrılar uzun yaşar; her zaman en güncel değeri okusunlar.
    val latestTarget by rememberUpdatedState(savingsTarget)
    val latestCurrent by rememberUpdatedState(savingsCurrent)
    val latestCurrency by rememberUpdatedState(currency)
    val latestCountry by rememberUpdatedState(country)
    val latestSettings by rememberUpdatedState(settingsState)
    val setTarget by rememberUpdatedState(onSavingsTargetChange)
    val setCurrent by rememberUpdatedState(onSavingsCurrentChange)
    val latestMonthlyLimit by rememberUpdatedState(monthlyLimit)
    val setMonthlyLimit by rememberUpdatedState(onMonthlyLimitChange)
    val setCurrency by rememberUpdatedState(onCurrencyChange)
    val setCountry by rememberUpdatedState(onCountryChange)
    val settingsSeen by rememberUpdatedState(onSettingsServerSeen)
    val latestSharePrices by rememberUpdatedState(sharePrices)
    val setSharePrices by rememberUpdatedState(onSharePricesChange)
    val latestPriceCity by rememberUpdatedState(priceCity)
    val setPriceCity by rememberUpdatedState(onPriceCityChange)
    // Ayar belgesinin ilk sunucu yanıtı görüldü mü (yerel yazımdan önceki hâli gösterir).
    var settingsServerSeen by remember(viewModel, generation) { mutableStateOf(false) }
    var dismissalsServerSeen by remember(viewModel, generation) { mutableStateOf(false) }

    fun localBudget() = CloudModels.Budget(
        categoryLimits = foreignLimits.toMap() + categoryLimits.toMap().mapKeys { it.key.id },
        savingsTarget = latestTarget,
        savingsCurrent = latestCurrent,
        monthlyLimit = latestMonthlyLimit
    )

    fun localContributions() = savingsContributions.map {
        CloudModels.Contribution(it.id, it.amount, it.timestampMillis, it.fromBudget)
    }

    fun localSettings() = CloudModels.SharedSettings(
        mainCurrency = AppCurrency.fromSetting(latestCurrency).code,
        country = AppCountry.fromName(latestCountry).localeTag,
        budgetStartDay = latestSettings.budgetStartDay,
        storyHorizonDays = latestSettings.storyHorizonDays,
        budgetAlertsEnabled = latestSettings.budgetAlertsEnabled,
        paymentRemindersEnabled = latestSettings.paymentRemindersEnabled,
        sharePrices = latestSharePrices,
        city = latestPriceCity
    )

    val transactionMirror = remember(viewModel, generation) {
        CollectionMirror<TransactionEntity>(
            label = CloudSyncRepository.TRANSACTIONS,
            scope = scope,
            dispatcher = Dispatchers.Main.immediate,
            idOf = { it.id },
            same = CloudModels::sameInCloud,
            alreadySynced = viewModel.isCloudSynced(CloudSyncRepository.TRANSACTIONS),
            onFirstSyncDone = { viewModel.markCloudSynced(CloudSyncRepository.TRANSACTIONS) },
            readLocal = { transactions.map { it.toRoomEntity() } },
            applyLocal = { upserts, deletes ->
                val byId = transactions.associateBy { it.id }
                // Fiş görseli bu cihaza özeldir; bulut kaydı gelince yerel yol korunur.
                val incoming = upserts.map { e -> e.copy(receiptUri = byId[e.id]?.receiptUri).toUiItem() }
                val replaced = incoming.map { it.id }.toSet() + deletes
                val merged = transactions.filter { it.id !in replaced } + incoming
                transactions.clear()
                transactions.addAll(merged.sortedByDescending { it.timestampMillis })
                emptySet()
            },
            push = { upserts, deletes ->
                cloud.pushChanges(
                    CloudSyncRepository.TRANSACTIONS,
                    upserts.associate { it.id to CloudModels.transactionToMap(it) },
                    deletes
                )
            },
            onApplied = { fromCache -> if (!fromCache) autoRecordSync?.transactionsReady = true }
        )
    }

    val contributionMirror = remember(viewModel, generation) {
        CollectionMirror<CloudModels.Contribution>(
            label = CloudSyncRepository.CONTRIBUTIONS,
            scope = scope,
            dispatcher = Dispatchers.Main.immediate,
            idOf = { it.id },
            same = { a, b -> CloudModels.contributionToMap(a) == CloudModels.contributionToMap(b) },
            alreadySynced = viewModel.isCloudSynced(CloudSyncRepository.CONTRIBUTIONS),
            onFirstSyncDone = { viewModel.markCloudSynced(CloudSyncRepository.CONTRIBUTIONS) },
            readLocal = { localContributions() },
            applyLocal = { upserts, deletes ->
                val replaced = upserts.map { it.id }.toSet() + deletes
                // Bulut kaydı bayrağı taşıyorsa o geçerlidir. Taşımıyorsa (eski veri / eski sürüm) aynı kimlikli
                // yerel kaydın bayrağı korunur; yerel kayıt değişmiş sayılır ve bayrak sonra buluta yazılır.
                val localFlags = savingsContributions.associate { it.id to it.fromBudget }
                val merged = savingsContributions.filter { it.id !in replaced } +
                    upserts.map {
                        SavingsContribution(
                            id = it.id,
                            amount = it.amount,
                            timestampMillis = it.timestampMillis,
                            fromBudget = it.fromBudget ?: localFlags[it.id] ?: true
                        )
                    }
                savingsContributions.clear()
                savingsContributions.addAll(merged.sortedBy { it.timestampMillis })
                emptySet()
            },
            push = { upserts, deletes ->
                cloud.pushChanges(
                    CloudSyncRepository.CONTRIBUTIONS,
                    upserts.associate { it.id to CloudModels.contributionToMap(it) },
                    deletes
                )
            }
        )
    }

    val budgetMirror = remember(viewModel, generation) {
        DocMirror<CloudModels.Budget>(
            alreadySynced = viewModel.isCloudSynced(CloudSyncRepository.BUDGET),
            readLocal = { localBudget() },
            isEmpty = { it.isEmpty },
            applyLocal = { remote ->
                // Telefonda limit konamayan (özel ya da bilinmeyen) kategorilerin limitleri atlanır.
                val limits = remote.categoryLimits.mapNotNull { (id, amount) ->
                    TransactionCategory.fromId(id)?.takeIf { it.canHaveLimit }?.let { it to amount }
                }.toMap()
                val foreign = remote.categoryLimits.filterKeys { id -> TransactionCategory.fromId(id)?.canHaveLimit != true }
                if (foreignLimits.toMap() != foreign) {
                    foreignLimits.clear()
                    foreignLimits.putAll(foreign)
                }
                if (categoryLimits.toMap() != limits) {
                    categoryLimits.clear()
                    categoryLimits.putAll(limits)
                }
                setTarget(remote.savingsTarget)
                setCurrent(remote.savingsCurrent)
                setMonthlyLimit(remote.monthlyLimit)
            },
            push = { previous, value -> cloud.pushBudget(previous, value) },
            onFirstSyncDone = { viewModel.markCloudSynced(CloudSyncRepository.BUDGET) },
            // Henüz yazılmamış yerel düzenleme (800 ms bekleme ya da çevrimdışı) gelen bulut değeriyle ezilmez.
            merge = CloudModels::mergeBudget
        )
    }

    val settingsMirror = remember(viewModel, generation) {
        DocMirror<CloudModels.SharedSettings>(
            alreadySynced = viewModel.isCloudSynced(CloudSyncRepository.SETTINGS),
            readLocal = { localSettings() },
            isEmpty = { false },
            applyLocal = { remote ->
                // Ana birim başka cihazda değiştiyse limitler ve birikim orada zaten çevrilmiştir;
                // burada yalnızca gösterim birimi güncellenir.
                AppCurrency.fromCode(remote.mainCurrency)?.let { setCurrency(it.displayLabel) }
                AppCountry.entries.firstOrNull { it.localeTag == remote.country }?.let { setCountry(it.storageName) }
                remote.sharePrices?.let { if (it != latestSharePrices) setSharePrices(it) }
                if (remote.city != latestPriceCity) setPriceCity(remote.city)
                val local = latestSettings
                scope.launch {
                    if (local.budgetStartDay != remote.budgetStartDay) settingsPrefs.setBudgetStartDay(remote.budgetStartDay)
                    if (local.storyHorizonDays != remote.storyHorizonDays) settingsPrefs.setStoryHorizonDays(remote.storyHorizonDays)
                    if (local.budgetAlertsEnabled != remote.budgetAlertsEnabled) settingsPrefs.setBudgetAlertsEnabled(remote.budgetAlertsEnabled)
                    if (local.paymentRemindersEnabled != remote.paymentRemindersEnabled) settingsPrefs.setPaymentRemindersEnabled(remote.paymentRemindersEnabled)
                }
            },
            push = { previous, value -> cloud.pushSettings(previous, value) },
            onFirstSyncDone = { viewModel.markCloudSynced(CloudSyncRepository.SETTINGS) },
            merge = CloudModels::mergeSettings
        )
    }

    // Dinleyiciler, yerel veri yüklendikten sonra başlar (yoksa boş liste buluttakini silerdi).
    val active = roomInitialized && enabled
    DisposableEffect(viewModel, active, generation) {
        if (!active) return@DisposableEffect onDispose { }
        viewModel.startCloudSync()
        val registrations = listOf(
            cloud.listen(
                CloudSyncRepository.TRANSACTIONS,
                { id, data -> CloudModels.transactionFromMap(id, data) },
                transactionMirror::onRemote
            ),
            cloud.listen(CloudSyncRepository.CONTRIBUTIONS, CloudModels::contributionFromMap, contributionMirror::onRemote),
            cloud.listenBudget { remote, fromCache -> budgetMirror.onRemote(remote, fromCache) },
            cloud.listenSettings { raw, fromCache ->
                if (!fromCache && !settingsServerSeen) {
                    settingsServerSeen = true
                    settingsSeen()
                }
                settingsMirror.onRemote(raw?.let { CloudModels.settingsFromMap(it, localSettings()) }, fromCache)
            },
            cloud.listenAutoRecordDismissals { ids, fromCache ->
                val gate = autoRecordSync ?: return@listenAutoRecordDismissals
                val firstServer = !fromCache && !dismissalsServerSeen
                if (fromCache && gate.cloudDismissed == null) return@listenAutoRecordDismissals
                if (!fromCache) dismissalsServerSeen = true
                gate.cloudDismissed = ids
                if (firstServer) scope.launch {
                    // Bu sürümden önce yalnızca bu cihazda hatırlanan silmeler bir kez buluta taşınır;
                    // saklama süresi dolanlar temizlenir.
                    val today = todayStamp()
                    val local = settingsPrefs.dismissedAutoRecords()
                    val upload = local.filter { it !in ids } - CloudModels.staleDismissals(local, today).toSet()
                    if (upload.isNotEmpty()) cloud.pushAutoRecordDismissals(upload)
                    val stale = CloudModels.staleDismissals(ids, today)
                    if (stale.isNotEmpty()) cloud.deleteAutoRecordDismissals(stale)
                }
            }
        )
        onDispose {
            registrations.forEach { it.remove() }
            // Çıkışta ViewModel yaşamaya devam ediyor; dinleyiciler durmazsa aynı hesapla tekrar
            // girildiğinde startCloudSync erken döner ve hesaplar/kategoriler/yatırımlar eşitlenmez.
            viewModel.stopCloudSync()
        }
    }

    // Yerel değişiklikleri buluta yaz. İşlemler ve katkılar hemen; bütçe ve ayarlar kısa bir beklemeyle.
    LaunchedEffect(active, generation, transactions.toList()) {
        if (active) transactionMirror.onLocal(transactions.map { it.toRoomEntity() })
    }
    LaunchedEffect(active, generation, savingsContributions.toList()) {
        if (active) contributionMirror.onLocal(localContributions())
    }
    LaunchedEffect(active, generation, categoryLimits.toMap(), foreignLimits.toMap(), savingsTarget, savingsCurrent, monthlyLimit) {
        if (!active) return@LaunchedEffect
        delay(CLOUD_PUSH_DEBOUNCE_MS)
        budgetMirror.onLocal(localBudget())
    }
    LaunchedEffect(active, generation, currency, country, settingsState, sharePrices, priceCity) {
        if (!active) return@LaunchedEffect
        delay(CLOUD_PUSH_DEBOUNCE_MS)
        settingsMirror.onLocal(localSettings())
    }
}

/**
 * Otomatik tekrar kaydı ([pendingRecurringOccurrences]) bulut verisi gelmeden çalışmasın diye:
 * işlemlerin sunucu görüntüsü uygulanmadan ve silinen otomatik kayıtlar okunmadan kayıt üretilmez.
 * Yoksa başka cihazda silinmiş bir kayıt, bu cihazın eski verisinden yeniden üretilip buluta geri
 * yazılırdı.
 */
@Stable
internal class AutoRecordSyncState {
    /** Bu oturumda işlemlerin sunucu görüntüsü yerele uygulandı. */
    var transactionsReady by mutableStateOf(false)

    /** Bütün cihazlarda silinen otomatik kayıtlar; null = henüz okunmadı. */
    var cloudDismissed by mutableStateOf<Set<String>?>(null)
}

/** Bugünün gün damgası (yyyyMMdd), otomatik kayıt kimlikleriyle aynı biçimde. */
private fun todayStamp(): Int {
    val c = java.util.GregorianCalendar()
    return c.get(java.util.Calendar.YEAR) * 10000 + (c.get(java.util.Calendar.MONTH) + 1) * 100 + c.get(java.util.Calendar.DAY_OF_MONTH)
}
