package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Calendar

class PeriodSpendingTest {
    @Before
    fun resetPeriod() {
        BudgetPeriod.startDay = 1
    }

    private fun at(y: Int, m: Int, d: Int): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis

    private fun tx(
        amount: Double,
        category: TransactionCategory = TransactionCategory.GENERAL,
        categoryId: String = category.id,
        type: TransactionType = TransactionType.EXPENSE,
        time: Long = at(2026, 3, 10)
    ) = TransactionItem(
        title = "x", amount = amount, type = type, category = category,
        categoryId = categoryId, timestampMillis = time
    )

    @Test
    fun customCategoriesDoNotCountTowardGeneralLimitButCountInTotal() {
        val s = periodSpending(
            listOf(
                tx(100.0),
                tx(250.0, categoryId = "custom_coffee"),
                tx(40.0, TransactionCategory.DINING)
            ),
            yearMonthOf(at(2026, 3, 10))
        )
        assertEquals(100.0, s.byCategory[TransactionCategory.GENERAL]!!, 0.001)
        assertEquals(40.0, s.byCategory[TransactionCategory.DINING]!!, 0.001)
        assertEquals(390.0, s.total, 0.001)
    }

    @Test
    fun onlyExpensesOfThePeriodCount() {
        val s = periodSpending(
            listOf(
                tx(100.0, TransactionCategory.DINING),
                tx(900.0, TransactionCategory.SALARY, type = TransactionType.INCOME),
                tx(70.0, TransactionCategory.DINING, time = at(2026, 2, 27))
            ),
            yearMonthOf(at(2026, 3, 10))
        )
        assertEquals(100.0, s.byCategory[TransactionCategory.DINING]!!, 0.001)
        assertNull(s.byCategory[TransactionCategory.SALARY])
        assertEquals(100.0, s.total, 0.001)
    }
}
