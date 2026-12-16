package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.cloud.CloudModels
import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MonthlyLimitTest {
    private fun tx(amount: Double, type: TransactionType = TransactionType.EXPENSE) = TransactionItem(
        title = "x", amount = amount, type = type,
        category = if (type == TransactionType.INCOME) TransactionCategory.SALARY else TransactionCategory.DINING
    )

    @Test
    fun onlyExpensesCountAndDailyShareIsSplitOverRemainingDays() {
        val s = monthlyLimitStatus(listOf(tx(300.0), tx(1000.0, TransactionType.INCOME), tx(200.0)), 1000.0, 10, true)
        assertEquals(500.0, s.spent, 0.001)
        assertEquals(500.0, s.remaining, 0.001)
        assertEquals(50.0, s.dailyAllowance!!, 0.001)
    }

    @Test
    fun noDailyShareWhenOverOrPastPeriod() {
        assertNull(monthlyLimitStatus(listOf(tx(1200.0)), 1000.0, 5, true).dailyAllowance)
        assertNull(monthlyLimitStatus(listOf(tx(100.0)), 1000.0, 5, false).dailyAllowance)
    }

    @Test
    fun cloudKeepsTheLimitAndOmitsItWhenUnset() {
        val withLimit = CloudModels.budgetToMap(CloudModels.Budget(emptyMap(), 0.0, 0.0, monthlyLimit = 25000.0))
        assertEquals(25000.0, CloudModels.budgetFromMap(withLimit).monthlyLimit, 0.001)
        val without = CloudModels.budgetToMap(CloudModels.Budget(emptyMap(), 0.0, 0.0))
        assertFalse(without.containsKey("monthlyLimit"))
        assertEquals(0.0, CloudModels.budgetFromMap(without).monthlyLimit, 0.001)
    }
}
