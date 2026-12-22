package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

class SavingsBudgetTest {
    private val now = System.currentTimeMillis()
    private val period = yearMonthOf(now)

    private val income = TransactionItem(
        title = "maaş", amount = 1000.0, type = TransactionType.INCOME,
        category = TransactionCategory.SALARY
    )

    @Test
    fun onlyBudgetFundedSavingsReduceSafeToSpend() {
        val contributions = listOf(
            SavingsContribution(amount = 100.0, fromBudget = true),
            SavingsContribution(amount = 200.0, fromBudget = false)
        )
        val snapshot = computeMonthBudgetSnapshot(listOf(income), contributions, period.first, period.second)
        assertEquals(900.0, snapshot.safeToSpend, 0.001)
    }

    @Test
    fun legacyContributionsDefaultToBudgetFunded() {
        assertEquals(true, SavingsContribution(amount = 50.0).fromBudget)
    }

    @Test
    fun suggestedBoostIsCappedByRemainingGoalAndSafeAmount() {
        assertEquals(0.0, savingsSuggestedBoost(0.0, 0.0, 1000.0), 0.001)
        assertEquals(120.0, savingsSuggestedBoost(120.0, 0.0, 1000.0), 0.001)
        assertEquals(30.0, savingsSuggestedBoost(5000.0, 970.0, 1000.0), 0.001)
    }
}
