package com.gokhan.goflows.data.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gokhan.goflows.data.local.DefaultCategoriesSeeder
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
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
    /** Kategorisi bulunamayan kayıt için türüne uygun yerleşik kategori. */
    private fun fallbackCategoryId(type: TransactionType): String = when (type) {
        TransactionType.INCOME -> "inc_other"
        TransactionType.TRANSFER -> "transfer"
        else -> "exp_general"
    }

    suspend fun syncTransactions(transactions: List<TransactionEntity>) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                // Var olmayan kategori/alt kategori kimliği (ör. silinmiş özel kategori, eski yedek)
                // yabancı anahtar hatasıyla tüm yazımı düşürüp uygulamayı çökertiyordu; kayıt da
                // Room'a hiç girmediği için yeniden açılışta kayboluyordu. Yazmadan önce düzeltilir.
                val categoryIds = categoryDao.allCategoryIds().toHashSet()
                val subCategoryIds = categoryDao.allSubCategoryIds().toHashSet()
                val target = transactions.map { entity ->
                    val safeCategory = entity.categoryId.takeIf { it in categoryIds }
                        ?: fallbackCategoryId(entity.type).takeIf { it in categoryIds }
                        ?: entity.categoryId
                    val safeSub = entity.subCategoryId?.takeIf { it in subCategoryIds }
                    if (safeCategory == entity.categoryId && safeSub == entity.subCategoryId) entity
                    else entity.copy(categoryId = safeCategory, subCategoryId = safeSub)
                }.associateBy { it.id }
                val upserts = target.values.filter { lastSynced[it.id] != it }
                val deletedIds = lastSynced.keys.filter { it !in target }
                if (upserts.isNotEmpty() || deletedIds.isNotEmpty()) {
                    transactionDao.applyChanges(upserts, deletedIds)
                }
                lastSynced = target
            }
        }

    suspend fun createCustomCategory(
        type: TransactionType,
        name: String,
        iconName: String,
        colorHex: String
    ): String = withContext(Dispatchers.IO) {
        val id = "custom_${type.name.lowercase()}_${UUID.randomUUID().toString().replace("-", "")}"
        categoryDao.insertCustomCategory(
            CategoryEntity(
                id = id,
                type = type,
                nameKey = name.trim(),
                iconName = iconName,
                colorHex = colorHex,
                isCustom = true,
                sortOrder = categoryDao.nextCategorySortOrder(type)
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
                nameKey = name.trim(),
                iconName = iconName,
                isCustom = true,
                sortOrder = categoryDao.nextSubCategorySortOrder(parentCategoryId)
            )
        )
        id
    }

    suspend fun replaceTransactions(transactions: List<TransactionEntity>) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                transactionDao.replaceAll(transactions)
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

    suspend fun saveAssets(assets: List<AssetEntity>) = withContext(Dispatchers.IO) { investmentDao.upsertAssets(assets) }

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

    companion object {
        /** Kullanıcıya özel veritabanını açan ViewModel fabrikası. */
        fun factory(application: Application, userId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { TransactionViewModel(application, userId) }
            }
    }
}
