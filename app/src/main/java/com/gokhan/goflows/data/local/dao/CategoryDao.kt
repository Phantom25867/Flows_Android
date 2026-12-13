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

    // ---- Bulut eşitlemesi ----

    @Upsert
    suspend fun upsertSubCategories(subCategories: List<SubCategoryEntity>)

    @Query("SELECT * FROM categories WHERE isCustom = 1")
    suspend fun getCustomCategories(): List<CategoryEntity>

    @Query("SELECT * FROM subcategories WHERE isCustom = 1")
    suspend fun getCustomSubCategories(): List<SubCategoryEntity>

    @Query("SELECT id FROM categories")
    suspend fun getAllCategoryIds(): List<String>

    @Query("SELECT id FROM subcategories")
    suspend fun getAllSubCategoryIds(): List<String>
}
