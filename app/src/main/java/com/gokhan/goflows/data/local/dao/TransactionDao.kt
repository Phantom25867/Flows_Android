package com.gokhan.goflows.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.gokhan.goflows.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getTransactionCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Transaction
    suspend fun replaceAll(transactions: List<TransactionEntity>) {
        deleteAll()
        if (transactions.isNotEmpty()) upsertAll(transactions)
    }

    /** Yalnızca değişen kayıtları yazar ve silinenleri kaldırır; tek bir veritabanı işleminde. */
    @Transaction
    suspend fun applyChanges(upserts: List<TransactionEntity>, deletedIds: List<String>) {
        // Eski SQLite sürümlerinde (API 26) sorgu başına 999 parametre sınırı var.
        deletedIds.chunked(500).forEach { deleteByIds(it) }
        if (upserts.isNotEmpty()) upsertAll(upserts)
    }
}
