package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/** Tekrar planının beklenen ödeme sayısı planın ilk kaydından hesaplanır, en yeni kayıttan değil. */
class RecurringPlanStartTest {
    private fun at(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day, 12, 0)
    }.timeInMillis

    private fun daily(ts: Long) = TransactionItem(
        title = "Kira", amount = 10.0, type = TransactionType.EXPENSE, category = TransactionCategory.DINING,
        timestampMillis = ts, isRecurring = true, recurringFrequency = RecurringFrequency.DAILY, recurringId = "plan"
    )

    @Test
    fun dailyPlanStartedLastMonthExpectsEveryDayOfThisMonth() {
        val records = listOf(daily(at(2026, 11, 10)), daily(at(2026, 12, 1)), daily(at(2026, 12, 18)))
        val latest = records.maxBy { it.timestampMillis }
        val start = recurringPlanStarts(records).getValue("plan")
        assertEquals(at(2026, 11, 10), start)
        // Eski hesap en yeni kaydı (18 Aralık) başlangıç sayıp 14 öngörüyordu.
        assertEquals(31, expectedOccurrencesInMonth(latest, 2026, Calendar.DECEMBER, start))
        assertEquals(14, expectedOccurrencesInMonth(latest, 2026, Calendar.DECEMBER))
        // Plan başlamadan önceki dönemde ödeme öngörülmez; başladığı ayda başlangıç gününden itibaren sayılır.
        assertEquals(0, expectedOccurrencesInMonth(latest, 2026, Calendar.OCTOBER, start))
        assertEquals(21, expectedOccurrencesInMonth(latest, 2026, Calendar.NOVEMBER, start))
    }
}
