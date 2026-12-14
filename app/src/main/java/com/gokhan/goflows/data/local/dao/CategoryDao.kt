package com.gokhan.goflows.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.gokhan.goflows.data.local.CategoryWithSubCategories
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.model.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Transaction
    @Query("SELECT * FROM categories WHERE type = :type ORDER BY sortOrder")
    fun observeCategoriesWithSubCategories(type: TransactionType): Flow<List<CategoryWithSubCategories>>

    @Query("SELECT * FROM categories WHERE id = :categoryId LIMIT 1")
    suspend fun getCategory(categoryId: String): CategoryEntity?

    @Query("SELECT * FROM subcategories WHERE parentCategoryId = :categoryId ORDER BY sortOrder")
    suspend fun getSubCategories(categoryId: String): List<SubCategoryEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories WHERE type = :type")
    suspend fun nextCategorySortOrder(type: TransactionType): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM subcategories WHERE parentCategoryId = :categoryId")
    suspend fun nextSubCategorySortOrder(categoryId: String): Int

    @Query(
        """
        SELECT subcategories.*
        FROM subcategories
        INNER JOIN transactions ON transactions.subCategoryId = subcategories.id
        WHERE transactions.type = :type
        GROUP BY subcategories.id
        ORDER BY COUNT(transactions.id) DESC, subcategories.sortOrder ASC
        LIMIT :limit
        """
    )
    fun observeFrequentSubCategories(type: TransactionType, limit: Int): Flow<List<SubCategoryEntity>>

    @Upsert
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubCategories(subCategories: List<SubCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomSubCategory(subCategory: SubCategoryEntity)

    @Query("SELECT * FROM categories WHERE isCustom = 1 ORDER BY sortOrder")
    suspend fun getCustomCategories(): List<CategoryEntity>

    @Query("SELECT * FROM subcategories WHERE isCustom = 1 ORDER BY parentCategoryId, sortOrder")
    suspend fun getCustomSubCategories(): List<SubCategoryEntity>

    @Query("UPDATE categories SET nameKey = :name, iconName = :iconName WHERE id = :id AND isCustom = 1")
    suspend fun updateCustomCategory(id: String, name: String, iconName: String)

    @Query("UPDATE subcategories SET nameKey = :name, iconName = :iconName WHERE id = :id AND isCustom = 1")
    suspend fun updateCustomSubCategory(id: String, name: String, iconName: String)

    /** Silinecek özel kategorideki işlemleri, kategori satırı silinmeden önce "Diğer"e taşır. */
    @Query("UPDATE transactions SET categoryId = :fallbackId, subCategoryId = NULL WHERE categoryId = :id")
    suspend fun reassignTransactions(id: String, fallbackId: String)

    @Query("DELETE FROM categories WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomCategoryRow(id: String)

    /** Alt kategori silinince ona bağlı işlemlerin alt kategorisi boşalır (SET_NULL). */
    @Query("DELETE FROM subcategories WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomSubCategory(id: String)

    /** İşlemleri taşıma ve kategoriyi silme tek veritabanı işleminde yapılır. */
    @Transaction
    suspend fun deleteCustomCategory(id: String, fallbackId: String) {
        reassignTransactions(id, fallbackId)
        deleteCustomCategoryRow(id)
    }

    /** Yedekten dönerken özel kategoriler yoksa eklenir; var olanlara dokunulmaz. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCustomCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCustomSubCategories(subCategories: List<SubCategoryEntity>)

    @Transaction
    suspend fun restoreCustomCategories(
        categories: List<CategoryEntity>,
        subCategories: List<SubCategoryEntity>
    ) {
        insertCustomCategories(categories)
        insertCustomSubCategories(subCategories)
    }

    // ---- Bulut eşitlemesi ----

    @Query("SELECT * FROM categories WHERE isCustom = 1 ORDER BY sortOrder")
    fun observeCustomCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM subcategories WHERE isCustom = 1 ORDER BY parentCategoryId, sortOrder")
    fun observeCustomSubCategories(): Flow<List<SubCategoryEntity>>

    @Upsert
    suspend fun upsertSubCategories(subCategories: List<SubCategoryEntity>)

    @Query("SELECT id FROM categories")
    suspend fun getAllCategoryIds(): List<String>

    @Query("SELECT id FROM subcategories")
    suspend fun getAllSubCategoryIds(): List<String>

    /** Hiçbir kayıt kullanmayan geçici (buluttan gerçeği gelmemiş) alt kategorileri siler. */
    @Query(
        "DELETE FROM subcategories WHERE isCustom = 1 AND nameKey = :placeholder " +
            "AND id NOT IN (SELECT subCategoryId FROM transactions WHERE subCategoryId IS NOT NULL)"
    )
    suspend fun deleteUnusedPlaceholderSubCategories(placeholder: String)

    /** Hiçbir kayıt kullanmayan geçici kategorileri siler. */
    @Query(
        "DELETE FROM categories WHERE isCustom = 1 AND nameKey = :placeholder " +
            "AND id NOT IN (SELECT categoryId FROM transactions) " +
            "AND id NOT IN (SELECT parentCategoryId FROM subcategories WHERE nameKey != :placeholder)"
    )
    suspend fun deleteUnusedPlaceholderCategories(placeholder: String)
}
