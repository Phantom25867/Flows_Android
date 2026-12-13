package com.gokhan.goflows.data.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gokhan.goflows.data.local.DefaultCategoriesSeeder
import com.gokhan.goflows.data.local.GoFlowsDatabase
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
