package com.gokhan.goflows.data.budget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SpendingSuggestionsTest {

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, 0)
        }.timeInMillis

    /** Takvim ayı dönemleri (başlangıç günü 1). */
    private val calendarMonthStart: (Long) -> Long = { t ->
        Calendar.getInstance().apply {
            timeInMillis = t
            val y = get(Calendar.YEAR)
            val m = get(Calendar.MONTH)
            clear()
            set(y, m, 1)
        }.timeInMillis
    }

    private fun compute(
        expenses: List<Pair<Long, Double>> = emptyList(),
        income: Double = 30_000.0,
        safeToSpend: Double = 20_000.0,
        variableExpense: Double = 5_000.0,
        savingsAllocated: Double = 0.0,
        remainingDays: Int = 10,
        target: Double = 0.0,
        current: Double = 0.0,
        now: Long = millis(2026, Calendar.DECEMBER, 17)
    ) = SpendingSuggestions.compute(
        expenses, income, safeToSpend, variableExpense, savingsAllocated, remainingDays,
        target, current, now, calendarMonthStart
    )

    @Test
    fun `hedef yoksa limitler harcanabilir tutardan cikar`() {
        val s = compute()
        assertEquals(SavingsGoalNote.NO_GOAL, s.goalNote)
        assertEquals(0.0, s.savingsReserve, 0.001)
        assertEquals(2_000.0, s.dailyLimit, 0.001)
        assertEquals(14_000.0, s.weeklyLimit, 0.001)
        assertEquals(25_000.0, s.periodBudget, 0.001)
    }

    @Test
    fun `birikim hedefi gelirin yuzde yirmisini ayirir`() {
        // 30.000 gelirin %20'si = 6.000; hedefe 50.000 kaldı.
        val s = compute(target = 60_000.0, current = 10_000.0)
        assertEquals(SavingsGoalNote.RESERVED, s.goalNote)
        assertEquals(6_000.0, s.savingsReserve, 0.001)
        assertEquals(1_400.0, s.dailyLimit, 0.001)
        assertEquals(9_800.0, s.weekReference, 0.001)
        assertEquals(19_000.0, s.periodBudget, 0.001)
    }

    @Test
    fun `bu donem kumbaraya konan katki ve hedefe kalan tutar payi sinirlar`() {
        // Payın 4.000'i zaten kondu; 2.000 kalır.
        assertEquals(2_000.0, SpendingSuggestions.savingsReserve(30_000.0, 4_000.0, 60_000.0, 10_000.0), 0.001)
        // Hedefe yalnızca 1.500 kaldı.
        assertEquals(1_500.0, SpendingSuggestions.savingsReserve(30_000.0, 0.0, 11_500.0, 10_000.0), 0.001)
        // Pay tamamen ayrıldıysa not buna göre değişir.
        assertEquals(SavingsGoalNote.ALREADY_SAVED, compute(savingsAllocated = 6_000.0, target = 60_000.0, current = 10_000.0).goalNote)
        assertEquals(SavingsGoalNote.GOAL_REACHED, compute(target = 5_000.0, current = 5_000.0).goalNote)
    }

    @Test
    fun `ayrilan pay harcanabilir tutari asamaz`() {
        val s = compute(safeToSpend = 1_000.0, target = 60_000.0)
        assertEquals(1_000.0, s.savingsReserve, 0.001)
        assertEquals(0.0, s.spendable, 0.001)
        assertEquals(0.0, s.dailyLimit, 0.001)
    }

    @Test
    fun `gelir yoksa oneri sifirdir`() {
        val s = compute(income = 0.0, safeToSpend = -2_000.0, target = 10_000.0)
        assertEquals(0.0, s.dailyLimit, 0.001)
        assertEquals(0.0, s.periodBudget, 0.001)
    }

    @Test
    fun `cubuklar gunlere haftalara ve donemlere dagilir`() {
        val now = millis(2026, Calendar.DECEMBER, 17, 15)
        val expenses = listOf(
            millis(2026, Calendar.DECEMBER, 17, 9) to 100.0,   // bugün
            millis(2026, Calendar.DECEMBER, 16) to 50.0,       // dün
            millis(2026, Calendar.DECEMBER, 10) to 70.0,       // geçen hafta
            millis(2026, Calendar.NOVEMBER, 3) to 400.0,       // geçen ay
            millis(2026, Calendar.MAY, 3) to 999.0             // 6 dönemden eski
        )
        val s = compute(expenses = expenses, now = now)

        assertEquals(7, s.days.size)
        assertEquals(100.0, s.days.last().spent, 0.001)
        assertTrue(s.days.last().isCurrent)
        assertEquals(50.0, s.days[5].spent, 0.001)
        assertEquals(150.0, s.days.sumOf { it.spent }, 0.001)

        assertEquals(5, s.weeks.size)
        assertEquals(150.0, s.weeks.last().spent, 0.001)
        assertEquals(70.0, s.weeks[3].spent, 0.001)

        assertEquals(6, s.months.size)
        assertEquals(220.0, s.months.last().spent, 0.001)
        assertEquals(400.0, s.months[4].spent, 0.001)
        assertEquals(millis(2026, Calendar.JULY, 1, 0), s.months.first().startMillis)
        assertEquals(620.0, s.months.sumOf { it.spent }, 0.001)
    }
}
