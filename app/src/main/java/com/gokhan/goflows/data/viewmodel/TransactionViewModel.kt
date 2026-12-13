package com.gokhan.goflows.data.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gokhan.goflows.data.cloud.CloudSyncRepository
import com.gokhan.goflows.data.local.DefaultCategoriesSeeder
import com.gokhan.goflows.data.local.GoFlowsDatabase
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import kotlinx.coroutines.Dispatchers
import com.google.firebase.firestore.ListenerRegistration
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

    /** Firestore eşitlemesi (telefon ↔ web). Kategoriler burada, diğer veriler ekranda eşitlenir. */
    val cloud = CloudSyncRepository(userId)
    private var categoryListeners: List<ListenerRegistration> = emptyList()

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

    suspend fun initializeTransactions(legacyTransactions: List<TransactionEntity>): List<TransactionEntity> =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                DefaultCategoriesSeeder.seed(categoryDao)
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
        val category = CategoryEntity(
            id = id,
            type = type,
            nameKey = name.trim(),
            iconName = iconName,
            colorHex = colorHex,
            isCustom = true,
            sortOrder = categoryDao.nextCategorySortOrder(type)
        )
        categoryDao.insertCustomCategory(category)
        cloud.pushCategories(listOf(category), emptyList())
        id
    }

    suspend fun createCustomSubCategory(
        parentCategoryId: String,
        name: String,
        iconName: String
    ) = withContext(Dispatchers.IO) {
        val id = "custom_sub_${UUID.randomUUID().toString().replace("-", "")}"
        val subCategory = SubCategoryEntity(
            id = id,
            parentCategoryId = parentCategoryId,
            nameKey = name.trim(),
            iconName = iconName,
            isCustom = true,
            sortOrder = categoryDao.nextSubCategorySortOrder(parentCategoryId)
        )
        categoryDao.insertCustomSubCategory(subCategory)
        cloud.pushCategories(emptyList(), listOf(subCategory))
        id
    }

    suspend fun replaceTransactions(transactions: List<TransactionEntity>) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                ensureReferencedCategories(transactions)
                transactionDao.replaceAll(transactions)
                lastSynced = transactions.associateBy { it.id }
            }
        }

    suspend fun saveTransaction(transaction: TransactionEntity) =
        withContext(Dispatchers.IO) {
            transactionDao.upsert(transaction)
        }

    suspend fun observeTransactionCount(): Int = withContext(Dispatchers.IO) {
        transactionDao.getTransactionCount()
    }

    // ---- Bulut eşitlemesi: kategoriler ----

    /** Bu cihazdaki özel kategorileri buluta yükler (ilk eşitlemede). */
    suspend fun uploadLocalCategories() = withContext(Dispatchers.IO) {
        cloud.pushCategories(categoryDao.getCustomCategories(), categoryDao.getCustomSubCategories())
    }

    /** Diğer cihazlarda eklenen özel kategorileri canlı dinleyip Room'a yazar. */
    fun startCategorySync() {
        if (categoryListeners.isNotEmpty()) return
        categoryListeners = cloud.listenCategories { categories, subCategories ->
            viewModelScope.launch(Dispatchers.IO) {
                syncMutex.withLock {
                    if (categories.isNotEmpty()) categoryDao.upsertCategories(categories)
                    // Üst kategorisi bu cihazda henüz olmayan alt kategoriler bir sonraki görüntüde yazılır.
                    val knownParents = categoryDao.getAllCategoryIds().toSet()
                    val writable = subCategories.filter { it.parentCategoryId in knownParents }
                    if (writable.isNotEmpty()) categoryDao.upsertSubCategories(writable)
                }
            }
        }
    }

    /**
     * Başka cihazdan gelen bir işlem, bu cihaza henüz ulaşmamış özel bir kategoriye bağlı olabilir.
     * Yabancı anahtar hatası olmasın diye geçici bir kayıt açılır; gerçek ad ve renk kategori
     * dinleyicisinden gelince üzerine yazılır.
     */
    private suspend fun ensureReferencedCategories(upserts: List<TransactionEntity>) {
        val categoryIds = categoryDao.getAllCategoryIds().toSet()
        val missingCategories = upserts.filter { it.categoryId !in categoryIds }
            .distinctBy { it.categoryId }
            .map {
                CategoryEntity(
                    id = it.categoryId, type = it.type, nameKey = "…", iconName = "category",
                    colorHex = "#FF84918D", isCustom = true, sortOrder = 999
                )
            }
        if (missingCategories.isNotEmpty()) categoryDao.upsertCategories(missingCategories)
        val subIds = categoryDao.getAllSubCategoryIds().toSet()
        val missingSubs = upserts.filter { it.subCategoryId != null && it.subCategoryId !in subIds }
            .distinctBy { it.subCategoryId }
            .map {
                SubCategoryEntity(
                    id = it.subCategoryId!!, parentCategoryId = it.categoryId, nameKey = "…",
                    iconName = "category", isCustom = true, sortOrder = 999
                )
            }
        if (missingSubs.isNotEmpty()) categoryDao.upsertSubCategories(missingSubs)
    }

    override fun onCleared() {
        categoryListeners.forEach { it.remove() }
        categoryListeners = emptyList()
        super.onCleared()
    }

    companion object {
        /** Kullanıcıya özel veritabanını açan ViewModel fabrikası. */
        fun factory(application: Application, userId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { TransactionViewModel(application, userId) }
            }
    }
}
