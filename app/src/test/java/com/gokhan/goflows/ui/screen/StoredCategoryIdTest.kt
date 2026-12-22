package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

class StoredCategoryIdTest {
    private fun item(type: TransactionType, category: TransactionCategory, categoryId: String) =
        TransactionItem(title = "x", amount = 10.0, type = type, category = category, categoryId = categoryId)

    @Test
    fun blankIdFallsBackToBuiltInCategory() {
        // Fişten kategorisiz gelen kayıt: kimlik boş, Firestore boş kimliği reddeder.
        val scanned = item(TransactionType.EXPENSE, TransactionCategory.GENERAL, "")
        assertEquals(TransactionCategory.GENERAL.id, storedCategoryId(scanned, TransactionCategory.GENERAL))
        val blank = item(TransactionType.INCOME, TransactionCategory.SALARY, "  ")
        assertEquals(TransactionCategory.SALARY.id, storedCategoryId(blank, TransactionCategory.SALARY))
    }

    @Test
    fun chosenIdIsKept() {
        val custom = item(TransactionType.EXPENSE, TransactionCategory.GENERAL, "custom_coffee")
        assertEquals("custom_coffee", storedCategoryId(custom, TransactionCategory.GENERAL))
        val dining = item(TransactionType.EXPENSE, TransactionCategory.DINING, TransactionCategory.DINING.id)
        assertEquals(TransactionCategory.DINING.id, storedCategoryId(dining, TransactionCategory.DINING))
    }

    @Test
    fun transferAlwaysUsesTransferCategory() {
        val transfer = item(TransactionType.TRANSFER, TransactionCategory.TRANSFER, "")
        assertEquals(TransactionCategory.TRANSFER.id, storedCategoryId(transfer, TransactionCategory.TRANSFER))
    }
}
