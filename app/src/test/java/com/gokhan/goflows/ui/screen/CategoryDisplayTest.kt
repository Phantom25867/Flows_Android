package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CategoryDisplayTest {
    private val coffee = CategoryEntity(
        id = "custom_coffee", type = TransactionType.EXPENSE, nameKey = "Kahve",
        iconName = "coffee", colorHex = "#8D6E63", isCustom = true, sortOrder = 99
    )
    private val custom = mapOf(coffee.id to coffee)

    private fun item(categoryId: String) = TransactionItem(
        title = "x", amount = 10.0, type = TransactionType.EXPENSE,
        category = TransactionCategory.GENERAL, categoryId = categoryId
    )

    @Test
    fun customCategoryKeepsItsOwnName() {
        assertEquals("Kahve", categoryLabelOf(item("custom_coffee"), custom))
        assertEquals("Kahve", categoryDisplayOf(item("custom_coffee"), custom).label)
        assertEquals("custom_coffee", categoryDisplayOf(item("custom_coffee"), custom).id)
    }

    @Test
    fun customCategoriesAreGroupedSeparatelyFromOther() {
        // Genel kategorinin adı uygulama metinlerinden gelir; burada yalnızca kimliklere bakılır.
        val a = categoryDisplayOf(item("custom_coffee"), custom)
        assertNotEquals(TransactionCategory.GENERAL.id, a.id)
    }
}
