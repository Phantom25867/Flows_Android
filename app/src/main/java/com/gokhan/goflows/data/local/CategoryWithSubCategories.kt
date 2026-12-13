package com.gokhan.goflows.data.local

import androidx.room.Embedded
import androidx.room.Relation
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity

data class CategoryWithSubCategories(
    @Embedded val category: CategoryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "parentCategoryId"
    )
    val subCategories: List<SubCategoryEntity>
)
