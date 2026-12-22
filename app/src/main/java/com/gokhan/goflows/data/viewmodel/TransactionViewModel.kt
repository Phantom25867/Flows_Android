package com.gokhan.goflows.data.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.content.edit
import com.gokhan.goflows.data.cloud.AssetDedup
import com.gokhan.goflows.data.cloud.CloudModels
import com.gokhan.goflows.data.cloud.CloudSyncRepository
import com.gokhan.goflows.data.cloud.CollectionMirror
import com.gokhan.goflows.data.family.FamilyRepository
import com.gokhan.goflows.data.prices.LocalPriceStore
import com.gokhan.goflows.data.prices.MarketPriceRepository
import com.gokhan.goflows.data.local.DefaultCategoriesSeeder
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.data.accounts.AccountBalances
import com.gokhan.goflows.data.accounts.AccountType
import com.gokhan.goflows.data.local.GoFlowsDatabase
import com.gokhan.goflows.data.local.entity.AccountEntity
import com.gokhan.goflows.data.local.entity.AssetEntity
import com.gokhan.goflows.data.local.entity.AssetTradeEntity
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

class TransactionViewModel(
    application: Application,
    userId: String
) : AndroidViewModel(application) {
    private val database = GoFlowsDatabase.getInstance(application, userId)
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val accountDao = database.accountDao()
    private val investmentDao = database.investmentDao()
    private val userPrefs = UserDataStore.userPrefs(application, userId)

    /**
     * Firestore eşitlemesi (telefon ↔ web ↔ iOS). Room'da duran veriler (özel kategoriler, hesaplar,
     * yatırımlar) burada; ekran durumunda duranlar (işlemler, bütçe, katkılar, ayarlar)
     * [com.gokhan.goflows.ui.screen.CloudSyncEffects] içinde eşitlenir.
     */
    val cloud = CloudSyncRepository(userId)

    /** Aile bütçesi (ortak alan). Dinleme ana ekran açıkken [FamilyRepository.start] ile başlar. */
    val family = FamilyRepository(userId, userPrefs)

    /** Ortak market fiyatları, fiş tarama hakkı ve telefondaki 1 aylık fiyat kaydı. Dinleme ana ekran açıkken başlar. */
    val marketPrices = MarketPriceRepository(userId, LocalPriceStore(userPrefs))
    private var cloudListeners: List<ListenerRegistration> = emptyList()
    private val cloudJobs = mutableListOf<Job>()

    /** Yatırım varlıkları ve alım/satım işlemleri. */
    val assets = investmentDao.observeAssets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val assetTrades = investmentDao.observeTrades().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Hesaplar (arşivlenenler dahil); sıralama kullanıcının belirlediği sıradır. */
    val accounts = accountDao
        .observeAccounts()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val expenseCategories = categoryDao
        .observeCategoriesWithSubCategories(TransactionType.EXPENSE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val incomeCategories = categoryDao
        .observeCategoriesWithSubCategories(TransactionType.INCOME)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val frequentExpenseSubCategories = categoryDao
        .observeFrequentSubCategories(TransactionType.EXPENSE, 8)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val frequentIncomeSubCategories = categoryDao
        .observeFrequentSubCategories(TransactionType.INCOME, 8)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Veritabanına en son yazılan durum; syncTransactions yalnızca farkı yazmak için kullanır.
    private val syncMutex = Mutex()
    private var lastSynced: Map<String, TransactionEntity> = emptyMap()

    /**
     * Kategorileri tohumlar, eski kayıtları taşır ve hiç hesap yoksa varsayılan hesabı
     * [defaultCurrencyCode] biriminde oluşturur (mevcut işlemlerin hepsi bu hesaba bağlıdır).
     */
    suspend fun initializeTransactions(
        legacyTransactions: List<TransactionEntity>,
        defaultCurrencyCode: String
    ): List<TransactionEntity> =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                DefaultCategoriesSeeder.seed(categoryDao)
                if (accountDao.count() == 0) {
                    accountDao.upsert(defaultAccount(defaultCurrencyCode))
                }
                if (transactionDao.getTransactionCount() == 0 && legacyTransactions.isNotEmpty()) {
                    transactionDao.upsertAll(legacyTransactions)
                }
                transactionDao.getAllTransactions().also { stored ->
                    lastSynced = stored.associateBy { it.id }
                }
            }
        }

    /**
     * Bellekteki işlem listesini veritabanına eşitler: yalnızca eklenen/değişen satırlar yazılır,
     * listede olmayanlar silinir. Mutex, art arda gelen eşitlemelerin sırasını korur.
     */
    suspend fun syncTransactions(transactions: List<TransactionEntity>) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                val target = transactions.associateBy { it.id }
                val upserts = target.values.filter { lastSynced[it.id] != it }
                val deletedIds = lastSynced.keys.filter { it !in target }
                if (upserts.isNotEmpty() || deletedIds.isNotEmpty()) {
                    ensureReferencedCategories(upserts)
                    transactionDao.applyChanges(upserts, deletedIds)
                    removeUnusedPlaceholders()
                }
                lastSynced = target
            }
        }

    suspend fun createCustomCategory(
        type: TransactionType,
        name: String,
        iconName: String,
        colorHex: String = ""
    ): String = withContext(Dispatchers.IO) {
        val id = "custom_${type.name.lowercase()}_${UUID.randomUUID().toString().replace("-", "")}"
        val sortOrder = categoryDao.nextCategorySortOrder(type)
        categoryDao.insertCustomCategory(
            CategoryEntity(
                id = id,
                type = type,
                nameKey = CloudModels.safeCustomName(name.trim()),
                iconName = iconName,
                // Renk verilmezse, uygulamanın yumuşak paletinden sırayla seçilir; böylece özel
                // kategoriler birbirinden ve "Diğer"den (gri) ayırt edilir.
                colorHex = colorHex.ifBlank { CUSTOM_CATEGORY_COLORS[Math.floorMod(sortOrder, CUSTOM_CATEGORY_COLORS.size)] },
                isCustom = true,
                sortOrder = sortOrder
            )
        )
        id
    }

    suspend fun createCustomSubCategory(
        parentCategoryId: String,
        name: String,
        iconName: String
    ) = withContext(Dispatchers.IO) {
        val id = "custom_sub_${UUID.randomUUID().toString().replace("-", "")}"
        categoryDao.insertCustomSubCategory(
            SubCategoryEntity(
                id = id,
                parentCategoryId = parentCategoryId,
                nameKey = CloudModels.safeCustomName(name.trim()),
                iconName = iconName,
                isCustom = true,
                sortOrder = categoryDao.nextSubCategorySortOrder(parentCategoryId)
            )
        )
        id
    }

    suspend fun updateCustomCategory(id: String, name: String, iconName: String) =
        withContext(Dispatchers.IO) { categoryDao.updateCustomCategory(id, CloudModels.safeCustomName(name.trim()), iconName) }

    suspend fun updateCustomSubCategory(id: String, name: String, iconName: String) =
        withContext(Dispatchers.IO) { categoryDao.updateCustomSubCategory(id, CloudModels.safeCustomName(name.trim()), iconName) }

    /** Özel kategoriyi siler; kayıtları türüne uygun "Diğer" kategorisine taşır. */
    suspend fun deleteCustomCategory(id: String, type: TransactionType) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val fallback = if (type == TransactionType.INCOME) "inc_other" else "exp_general"
            categoryDao.deleteCustomCategory(id, fallback)
        }
    }

    suspend fun deleteCustomSubCategory(id: String) =
        withContext(Dispatchers.IO) { categoryDao.deleteCustomSubCategory(id) }

    /** Yedeğe konacak özel kategoriler ve alt kategorileri. */
    suspend fun customCategories(): Pair<List<CategoryEntity>, List<SubCategoryEntity>> =
        withContext(Dispatchers.IO) { categoryDao.getCustomCategories() to categoryDao.getCustomSubCategories() }

    suspend fun restoreCustomCategories(categories: List<CategoryEntity>, subCategories: List<SubCategoryEntity>) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                // Yedekteki "…" adlı kategori geçici sanılıp silinmesin (bkz. CloudModels.safeCustomName).
                categoryDao.restoreCustomCategories(
                    categories.map { it.copy(nameKey = CloudModels.safeCustomName(it.nameKey)) },
                    subCategories.map { it.copy(nameKey = CloudModels.safeCustomName(it.nameKey)) }
                )
            }
        }

    suspend fun replaceTransactions(transactions: List<TransactionEntity>) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                ensureReferencedCategories(transactions)
                transactionDao.replaceAll(transactions)
                removeUnusedPlaceholders()
                lastSynced = transactions.associateBy { it.id }
            }
        }

    suspend fun saveTransaction(transaction: TransactionEntity) =
        withContext(Dispatchers.IO) {
            transactionDao.upsert(transaction)
        }

    suspend fun saveAccount(account: AccountEntity) = withContext(Dispatchers.IO) {
        accountDao.upsert(account)
    }

    suspend fun nextAccountSortOrder(): Int = withContext(Dispatchers.IO) { accountDao.nextSortOrder() }

    /** Varsayılan hesap silinemez; diğerleri yalnızca kaydı yoksa silinir (arayüz bunu denetler). */
    suspend fun deleteAccount(id: String) = withContext(Dispatchers.IO) {
        if (id != AccountBalances.DEFAULT_ACCOUNT_ID) accountDao.delete(id)
    }

    /** Yedekten geri yükleme ve "tüm verileri sil" için: hesap listesini topluca değiştirir. */
    suspend fun replaceAccounts(accounts: List<AccountEntity>, defaultCurrencyCode: String) =
        withContext(Dispatchers.IO) {
            val withDefault = if (accounts.any { it.id == AccountBalances.DEFAULT_ACCOUNT_ID }) accounts
            else listOf(defaultAccount(defaultCurrencyCode)) + accounts
            accountDao.replaceAll(withDefault)
        }

    /**
     * Alım/satım kaydeder. [asset] yeni bir varlıksa önce o yazılır; aynı kaynak+sembol+birimde
     * varlık zaten varsa işlem ona bağlanır. Kaydedilen işlemin varlık kimliğini döndürür.
     */
    suspend fun saveTrade(asset: AssetEntity, trade: AssetTradeEntity): String = withContext(Dispatchers.IO) {
        val existing = investmentDao.findAsset(asset.source, asset.symbol, asset.currencyCode)
        val target = when {
            existing != null -> existing
            else -> asset.copy(sortOrder = investmentDao.nextSortOrder())
        }
        investmentDao.saveTrade(if (existing == null) target else null, trade.copy(assetId = target.id))
        target.id
    }

    suspend fun deleteTrade(id: String) = withContext(Dispatchers.IO) { investmentDao.deleteTrade(id) }

    /** Varlığı ve tüm işlemlerini siler (CASCADE). */
    suspend fun deleteAsset(id: String) = withContext(Dispatchers.IO) { investmentDao.deleteAsset(id) }

    suspend fun replaceInvestments(assets: List<AssetEntity>, trades: List<AssetTradeEntity>) =
        withContext(Dispatchers.IO) { investmentDao.replaceAll(assets, trades) }

    suspend fun saveTrades(trades: List<AssetTradeEntity>) = withContext(Dispatchers.IO) { investmentDao.upsertTrades(trades) }

    private fun defaultAccount(currencyCode: String) = AccountEntity(
        id = AccountBalances.DEFAULT_ACCOUNT_ID,
        name = "",
        type = AccountType.BANK.name,
        currencyCode = currencyCode,
        openingBalance = 0.0,
        colorHex = "#10B981",
        sortOrder = 0,
        isArchived = false,
        createdAt = System.currentTimeMillis()
    )

    suspend fun observeTransactionCount(): Int = withContext(Dispatchers.IO) {
        transactionDao.getTransactionCount()
    }

    // ---- Bulut eşitlemesi ----

    /** Bu cihazda [collection] için ilk eşitleme (bulutla birleştirme) yapıldı mı? */
    fun isCloudSynced(collection: String): Boolean = userPrefs.getBoolean(cloudSyncedKey(collection), false)

    fun markCloudSynced(collection: String) {
        userPrefs.edit { putBoolean(cloudSyncedKey(collection), true) }
        if (!userPrefs.getBoolean(KEY_CLOUD_MIGRATED, false)) {
            userPrefs.edit { putBoolean(KEY_CLOUD_MIGRATED, true) }
            cloud.markMigrated()
        }
    }

    /** Room'daki verilerin bulut dinleyicilerini başlatır (bir kez). */
    fun startCloudSync() {
        if (cloudListeners.isNotEmpty()) return
        // Çıkış yapıp aynı hesapla tekrar girildiğinde eski hata uyarısı kalmasın.
        cloud.clearSyncError()

        lateinit var subMirror: CollectionMirror<SubCategoryEntity>
        lateinit var tradeMirror: CollectionMirror<AssetTradeEntity>

        val categoryMirror = roomMirror<CategoryEntity>(
            collection = CloudSyncRepository.CATEGORIES,
            idOf = { it.id },
            toMap = CloudModels::categoryToMap,
            readLocal = { categoryDao.getCustomCategories().filter { it.nameKey != CloudModels.PLACEHOLDER_NAME } },
            applyLocal = { upserts, deletes ->
                syncMutex.withLock {
                    if (upserts.isNotEmpty()) categoryDao.upsertCategories(upserts.map { it.copy(isCustom = true) })
                    deletes.forEach { id ->
                        val type = categoryDao.getCategory(id)?.type ?: return@forEach
                        categoryDao.deleteCustomCategory(id, if (type == TransactionType.INCOME) "inc_other" else "exp_general")
                    }
                }
                subMirror.retry()
                emptySet()
            }
        )
        subMirror = roomMirror<SubCategoryEntity>(
            collection = CloudSyncRepository.SUBCATEGORIES,
            idOf = { it.id },
            toMap = CloudModels::subCategoryToMap,
            readLocal = { categoryDao.getCustomSubCategories().filter { it.nameKey != CloudModels.PLACEHOLDER_NAME } },
            applyLocal = { upserts, deletes ->
                syncMutex.withLock {
                    // Üst kategorisi henüz gelmemiş alt kategori atlanır; kategori gelince yeniden denenir.
                    val parents = categoryDao.getAllCategoryIds().toSet()
                    val (ready, waiting) = upserts.partition { it.parentCategoryId in parents }
                    if (ready.isNotEmpty()) categoryDao.upsertSubCategories(ready.map { it.copy(isCustom = true) })
                    deletes.forEach { categoryDao.deleteCustomSubCategory(it) }
                    waiting.map { it.id }.toSet()
                }
            }
        )
        val accountMirror = roomMirror<AccountEntity>(
            collection = CloudSyncRepository.ACCOUNTS,
            idOf = { it.id },
            toMap = CloudModels::accountToMap,
            readLocal = { accountDao.getAccounts() },
            applyLocal = { upserts, deletes ->
                if (upserts.isNotEmpty()) accountDao.upsertAll(upserts)
                deletes.filter { it != AccountBalances.DEFAULT_ACCOUNT_ID }.forEach { accountDao.delete(it) }
                emptySet()
            }
        )
        val assetMirror = roomMirror<AssetEntity>(
            collection = CloudSyncRepository.ASSETS,
            idOf = { it.id },
            toMap = CloudModels::assetToMap,
            readLocal = { investmentDao.getAssets() },
            applyLocal = { upserts, deletes -> applyCloudAssets(upserts, deletes).also { tradeMirror.retry() } }
        )
        tradeMirror = roomMirror<AssetTradeEntity>(
            collection = CloudSyncRepository.TRADES,
            idOf = { it.id },
            toMap = CloudModels::tradeToMap,
            readLocal = { investmentDao.getTrades() },
            applyLocal = { upserts, deletes ->
                val assetIds = investmentDao.getAssets().map { it.id }.toSet()
                // Kopya varlığa bağlı gelen alım/satım asıl varlığa taşınır. Yerel hali buluttakinden
                // farklı kaldığı için ayna onu buluta da asıl varlık kimliğiyle yazar.
                val remapped = upserts.map { t ->
                    val canonical = assetAliases[t.assetId]
                    if (t.assetId !in assetIds && canonical != null && canonical in assetIds) t.copy(assetId = canonical) else t
                }
                val (ready, waiting) = remapped.partition { it.assetId in assetIds }
                if (ready.isNotEmpty()) investmentDao.upsertTrades(ready)
                deletes.forEach { investmentDao.deleteTrade(it) }
                waiting.map { it.id }.toSet()
            }
        )

        // Yerel değişiklikler (Room akışları) buluta gider.
        observeLocal(categoryDao.observeCustomCategories()) { list ->
            categoryMirror.onLocal(list.filter { it.nameKey != CloudModels.PLACEHOLDER_NAME })
        }
        observeLocal(categoryDao.observeCustomSubCategories()) { list ->
            subMirror.onLocal(list.filter { it.nameKey != CloudModels.PLACEHOLDER_NAME })
        }
        observeLocal(accountDao.observeAccounts()) { accountMirror.onLocal(it) }
        observeLocal(investmentDao.observeAssets()) { assetMirror.onLocal(it) }
        observeLocal(investmentDao.observeTrades()) { tradeMirror.onLocal(it) }

        cloudListeners = listOf(
            cloud.listen(CloudSyncRepository.CATEGORIES, CloudModels::categoryFromMap, categoryMirror::onRemote),
            cloud.listen(CloudSyncRepository.SUBCATEGORIES, CloudModels::subCategoryFromMap, subMirror::onRemote),
            cloud.listen(CloudSyncRepository.ACCOUNTS, CloudModels::accountFromMap, accountMirror::onRemote),
            cloud.listen(CloudSyncRepository.ASSETS, CloudModels::assetFromMap, assetMirror::onRemote),
            cloud.listen(CloudSyncRepository.TRADES, CloudModels::tradeFromMap, tradeMirror::onRemote)
        )
    }

    /** Kopya varlık kimliği → asıl varlık kimliği (bkz. [AssetDedup]); bu oturumda görülenler. */
    private val assetAliases = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Buluttan gelen varlıkları uygular; uygulanamayanların kimliklerini döndürür.
     *
     * Aynı kaynak + sembol + birimde iki kimlik varsa (iki cihaz aynı varlığı ayrı ayrı eklediyse)
     * bütün cihazlar aynı asılı seçer ([AssetDedup]). Kopya buluttan geliyorsa atlanır, alım/satımları
     * asıla taşınır; kopya bu cihazdaysa asıl onun yerine geçer ve kopyanın alım/satımları taşınır
     * (ayna ardından kopyayı buluttan siler, taşınan işlemleri yazar). Buluttan silinen bir varlığın
     * yerinde aynı anahtarlı başka varlık varsa işlemleri silinmez, ona taşınır: silinen bir kopyadır.
     *
     * Önceden aynı partide gelen iki kopyanın ikincisi tekil kısıta takılıp sessizce yazılmıyor ama
     * yazılmış sayılıyordu; sonraki yerel farkta buluttan silinip diğer cihazlarda alım/satımlarını
     * da sildiriyordu. Artık yerelde gerçekten bulunmayan hiçbir kayıt yazılmış sayılmaz.
     */
    private suspend fun applyCloudAssets(upserts: List<AssetEntity>, deletes: List<String>): Set<String> {
        val local = investmentDao.getAssets()
        fun key(a: AssetEntity) = AssetDedup.Key(a.source, a.symbol, a.currencyCode)
        val candidates = (local.associateBy { it.id } + upserts.associateBy { it.id }).values
        val aliases = AssetDedup.aliases(candidates, { it.id }, ::key, { it.createdAt })
        assetAliases.putAll(aliases)

        val skipped = mutableSetOf<String>()
        val ready = mutableListOf<AssetEntity>()
        for (asset in upserts) {
            if (asset.id in aliases) {
                skipped += asset.id
                continue
            }
            val localDuplicate = local.firstOrNull { it.id != asset.id && key(it) == key(asset) }
            if (localDuplicate != null) investmentDao.replaceAsset(localDuplicate.id, asset) else ready += asset
        }
        if (ready.isNotEmpty()) investmentDao.upsertAssetsInPlace(ready)

        for (id in deletes) {
            val current = investmentDao.getAssets()
            val gone = current.firstOrNull { it.id == id } ?: continue
            val survivor = current.firstOrNull { it.id != id && key(it) == key(gone) }
            if (survivor != null) investmentDao.mergeAssetInto(id, survivor.id) else investmentDao.deleteAsset(id)
        }

        val present = investmentDao.getAssets().map { it.id }.toSet()
        skipped += upserts.filter { it.id !in present }.map { it.id }
        return skipped
    }

    /**
     * Hesap silme yarıda kaldığında: bütün koleksiyonlar bu cihazda "ilk eşitleme yapılmadı" sayılır.
     * Sonraki eşitleme buluttan hiçbir şeyi yerelde silmez, yalnızca yerelde olanları buluta geri yükler.
     */
    fun resetCloudSyncState() {
        stopCloudSync()
        userPrefs.edit {
            CloudSyncRepository.ALL_COLLECTIONS.forEach { remove(cloudSyncedKey(it)) }
        }
        cloud.clearDeletionMark()
    }

    /** Dinleyicileri durdurur (çıkışta ve hesap silinirken). */
    fun stopCloudSync() {
        cloudListeners.forEach { it.remove() }
        cloudListeners = emptyList()
        cloudJobs.forEach { it.cancel() }
        cloudJobs.clear()
    }

    /**
     * Hesap silme: eşitlemeyi durdurur, Firestore'daki bütün veriyi siler. Hata fırlatırsa
     * hiçbir yerel veri silinmemiştir; kullanıcı tekrar deneyebilir.
     */
    suspend fun deleteCloudData() = withContext(Dispatchers.IO) {
        stopCloudSync()
        marketPrices.stop()
        // Kişisel veriden önce aileden çıkılır (tek üyeyse aile silinir, yöneticiyse yöneticilik devredilir).
        family.leaveAllForAccountDeletion()
        cloud.deleteAllUserData()
    }

    private fun <T> observeLocal(flow: Flow<List<T>>, onEach: (List<T>) -> Unit) {
        cloudJobs += viewModelScope.launch { flow.collect { onEach(it) } }
    }

    private fun <T> roomMirror(
        collection: String,
        idOf: (T) -> String,
        toMap: (T) -> Map<String, Any?>,
        readLocal: suspend () -> List<T>,
        applyLocal: suspend (List<T>, List<String>) -> Set<String>
    ) = CollectionMirror(
        label = collection,
        scope = viewModelScope,
        dispatcher = Dispatchers.IO,
        idOf = idOf,
        // Buluta giden biçimde karşılaştırılır; yuvarlanan alanlar yazım döngüsü yaratmaz.
        same = { a, b -> toMap(a) == toMap(b) },
        alreadySynced = isCloudSynced(collection),
        onFirstSyncDone = { markCloudSynced(collection) },
        readLocal = readLocal,
        applyLocal = applyLocal,
        push = { upserts, deletes ->
            cloud.pushChanges(collection, upserts.associate { idOf(it) to toMap(it) }, deletes)
        }
    )

    /**
     * Başka cihazdan gelen bir işlem, bu cihaza henüz ulaşmamış özel bir kategoriye bağlı olabilir.
     * Yabancı anahtar hatası olmasın diye geçici bir kayıt açılır; gerçek ad ve renk kategori
     * dinleyicisinden gelince üzerine yazılır. Geçici kayıtlar buluta yazılmaz.
     */
    private suspend fun ensureReferencedCategories(upserts: Collection<TransactionEntity>) {
        if (upserts.isEmpty()) return
        val categoryIds = categoryDao.getAllCategoryIds().toSet()
        val missingCategories = upserts.filter { it.categoryId !in categoryIds }
            .distinctBy { it.categoryId }
            .map {
                CategoryEntity(
                    id = it.categoryId, type = it.type, nameKey = CloudModels.PLACEHOLDER_NAME, iconName = "category",
                    colorHex = "#FF84918D", isCustom = true, sortOrder = 999
                )
            }
        if (missingCategories.isNotEmpty()) categoryDao.upsertCategories(missingCategories)
        val subIds = categoryDao.getAllSubCategoryIds().toSet()
        val missingSubs = upserts.filter { it.subCategoryId != null && it.subCategoryId !in subIds }
            .distinctBy { it.subCategoryId }
            .map {
                SubCategoryEntity(
                    id = it.subCategoryId!!, parentCategoryId = it.categoryId, nameKey = CloudModels.PLACEHOLDER_NAME,
                    iconName = "category", isCustom = true, sortOrder = 999
                )
            }
        if (missingSubs.isNotEmpty()) categoryDao.upsertSubCategories(missingSubs)
    }

    private suspend fun removeUnusedPlaceholders() {
        categoryDao.deleteUnusedPlaceholderSubCategories(CloudModels.PLACEHOLDER_NAME)
        categoryDao.deleteUnusedPlaceholderCategories(CloudModels.PLACEHOLDER_NAME)
    }

    override fun onCleared() {
        stopCloudSync()
        family.stop()
        marketPrices.stop()
        super.onCleared()
    }

    companion object {
        private const val KEY_CLOUD_MIGRATED = "cloud_migrated_v1"
        private fun cloudSyncedKey(collection: String) = "cloud_synced_$collection"

        /** Kullanıcıya özel veritabanını açan ViewModel fabrikası. */
        fun factory(application: Application, userId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { TransactionViewModel(application, userId) }
            }
    }
}

/** Özel kategoriler için tema ile uyumlu, yumuşak tonlu renk paleti. */
private val CUSTOM_CATEGORY_COLORS = listOf(
    "#5FA8A0", "#C98B5E", "#7C93C9", "#B5799B",
    "#8BAA5E", "#C9A24E", "#6FA3C7", "#B98374"
)
