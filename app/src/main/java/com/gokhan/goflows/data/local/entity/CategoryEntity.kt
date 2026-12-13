package com.gokhan.goflows.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.gokhan.goflows.data.model.TransactionType

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val type: TransactionType,
    val nameKey: String,
    val iconName: String,
    val colorHex: String,
    val isCustom: Boolean = false,
    val sortOrder: Int
)

@Entity(
    tableName = "subcategories",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentCategoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("parentCategoryId")]
)
data class SubCategoryEntity(
    @PrimaryKey val id: String,
    val parentCategoryId: String,
    val nameKey: String,
    val iconName: String,
    val isCustom: Boolean = false,
    val sortOrder: Int
)
