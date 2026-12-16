package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.model.TransactionType
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecurringAutoRecordTest {
    @Before
    fun resetPeriod() {
        BudgetPeriod.startDay = 1
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 10) =
        Calendar.getInstance().apply { clear(); set(y, m, d, h, 0) }.timeInMillis

    private fun rent(ts: Long, id: String = "rent") = TransactionItem(
        id = id, title = "Kira", amount = 1000.0, type = TransactionType.EXPENSE,
        category = TransactionCategory.HOUSING, timestampMillis = ts, isRecurring = true,
        recurringFrequency = RecurringFrequency.MONTHLY, recurringDayOfMonth = 5, recurringId = "rent"
    )

    @Test
    fun monthlyPaymentIsRecordedOnItsDay() {
        val plan = rent(at(2026, Calendar.OCTOBER, 5))
        val out = pendingRecurringOccurrences(listOf(plan), at(2026, Calendar.DECEMBER, 16))
        assertEquals(1, out.size)
        assertEquals("auto_rent_20261205", out[0].id)
        assertEquals(at(2026, Calendar.DECEMBER, 5), out[0].timestampMillis)
        assertEquals("rent", out[0].recurringId)
    }

    @Test
    fun notBeforeTheDueDay() {
        val plan = rent(at(2026, Calendar.OCTOBER, 5))
        assertTrue(pendingRecurringOccurrences(listOf(plan), at(2026, Calendar.DECEMBER, 4)).isEmpty())
    }

    @Test
    fun alreadyPaidThisMonthIsNotRecordedAgain() {
        val plan = rent(at(2026, Calendar.OCTOBER, 5))
        val paidByHand = rent(at(2026, Calendar.DECEMBER, 7), id = "manual")
        assertTrue(pendingRecurringOccurrences(listOf(plan, paidByHand), at(2026, Calendar.DECEMBER, 16)).isEmpty())
    }

    @Test
    fun firstMonthCountsThePlanItself() {
        val plan = rent(at(2026, Calendar.DECEMBER, 2))
        assertTrue(pendingRecurringOccurrences(listOf(plan), at(2026, Calendar.DECEMBER, 16)).isEmpty())
    }

    @Test
    fun deletedAutoRecordStaysDeleted() {
        val plan = rent(at(2026, Calendar.OCTOBER, 5))
        val out = pendingRecurringOccurrences(listOf(plan), at(2026, Calendar.DECEMBER, 16), setOf("auto_rent_20261205"))
        assertTrue(out.isEmpty())
    }

    @Test
    fun weeklyFillsEachPassedWeekday() {
        // 1 Aralık 2026 Salı. Plan Pazartesi günleri; 16 Aralık'a kadar 7 ve 14 Aralık.
        val plan = TransactionItem(
            id = "gym", title = "Spor", amount = 50.0, type = TransactionType.EXPENSE,
            category = TransactionCategory.HEALTH, timestampMillis = at(2026, Calendar.NOVEMBER, 2),
            isRecurring = true, recurringFrequency = RecurringFrequency.WEEKLY,
            recurringDayOfWeek = Calendar.MONDAY, recurringId = "gym"
        )
        val out = pendingRecurringOccurrences(listOf(plan), at(2026, Calendar.DECEMBER, 16))
        assertEquals(setOf("auto_gym_20261207", "auto_gym_20261214"), out.map { it.id }.toSet())
    }

    @Test
    fun stoppedPlanIsIgnored() {
        val plan = rent(at(2026, Calendar.OCTOBER, 5)).copy(isRecurring = false, recurringId = null)
        assertTrue(pendingRecurringOccurrences(listOf(plan), at(2026, Calendar.DECEMBER, 16)).isEmpty())
    }
}
