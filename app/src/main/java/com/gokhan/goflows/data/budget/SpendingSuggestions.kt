package com.gokhan.goflows.data.budget

import java.util.Calendar

/**
 * Ana ekrandaki harcama önerisi kartının hesabı: birikim hedefine göre ayarlanmış günlük, haftalık
 * ve dönemlik limitler ile çubuk grafiklerin verisi. Android bağımlılığı yoktur; JVM testleriyle
 * test edilir. Web (`src/lib/suggestion.ts`) ve iOS (`Domain/SpendingSuggestion.swift`) aynı kuralları uygular.
 */

/** Grafikteki bir çubuk: [startMillis, endMillis) aralığındaki değişken harcamalar. */
data class SpendingBar(
    val startMillis: Long,
    val endMillis: Long,
    val spent: Double,
    /** Bugünü içeren çubuk. */
    val isCurrent: Boolean
)

/** Öneri satırında birikim hedefi için gösterilecek durum. */
enum class SavingsGoalNote { NO_GOAL, GOAL_REACHED, RESERVED, ALREADY_SAVED }

data class SpendingSuggestion(
    /** Bu dönem birikim hedefi için harcanabilir tutardan ayrıca ayrılan pay. */
    val savingsReserve: Double,
    val goalNote: SavingsGoalNote,
    /** Dönem sonuna kadar harcanabilir tutar (birikim payı düşülmüş, en az 0). */
    val spendable: Double,
    val dailyLimit: Double,
    /** Önümüzdeki min(7, kalan gün) için harcanabilir tutar. */
    val weeklyLimit: Double,
    /** Haftalık çubukların çizgisi: tam bir hafta için öneri (günlük × 7). */
    val weekReference: Double,
    /** Aylık çubukların çizgisi: dönemin değişken harcama bütçesi (harcanan + kalan). */
    val periodBudget: Double,
    val days: List<SpendingBar>,
    val weeks: List<SpendingBar>,
    val months: List<SpendingBar>
)

object SpendingSuggestions {
    /** Birikim hedefi varken dönem gelirinin en çok bu kadarı birikime ayrılır (50/30/20 kuralının birikim payı). */
    const val SAVINGS_SHARE = 0.20
    const val DAY_BARS = 7
    const val WEEK_BARS = 5
    const val MONTH_BARS = 6

    /**
     * Birikim hedefi için bu dönem ek olarak ayrılacak tutar: gelirin %20'si, bu dönem kumbaraya
     * zaten konan katkılar düşülerek; hedefe kalan tutarı aşmaz.
     */
    fun savingsReserve(income: Double, savingsAllocated: Double, savingsTarget: Double, savingsCurrent: Double): Double {
        if (savingsTarget <= 0.0 || income <= 0.0) return 0.0
        val leftToGoal = savingsTarget - savingsCurrent
        if (leftToGoal <= 0.0) return 0.0
        return minOf(income * SAVINGS_SHARE - savingsAllocated, leftToGoal).coerceAtLeast(0.0)
    }

    fun goalNote(savingsTarget: Double, savingsCurrent: Double, reserve: Double): SavingsGoalNote = when {
        savingsTarget <= 0.0 -> SavingsGoalNote.NO_GOAL
        savingsCurrent >= savingsTarget -> SavingsGoalNote.GOAL_REACHED
        reserve > 0.0 -> SavingsGoalNote.RESERVED
        else -> SavingsGoalNote.ALREADY_SAVED
    }

    /**
     * @param variableExpenses değişken (tekrarlamayan) giderler: zaman ve ana para birimindeki tutar.
     * @param safeToSpend bütçe özetindeki harcanabilir tutar (gelir − giderler − ödenmemiş tekrarlar − bu dönemki birikim).
     * @param periodStartOf bir anın ait olduğu bütçe döneminin başlangıcı (00:00).
     */
    fun compute(
        variableExpenses: List<Pair<Long, Double>>,
        income: Double,
        safeToSpend: Double,
        variableExpense: Double,
        savingsAllocated: Double,
        remainingDays: Int,
        savingsTarget: Double,
        savingsCurrent: Double,
        nowMillis: Long,
        periodStartOf: (Long) -> Long
    ): SpendingSuggestion {
        val rawReserve = savingsReserve(income, savingsAllocated, savingsTarget, savingsCurrent)
        // Harcanabilir tutardan fazlası ayrılamaz.
        val reserve = minOf(rawReserve, safeToSpend.coerceAtLeast(0.0))
        val days = remainingDays.coerceAtLeast(1)
        val spendable = (safeToSpend - reserve).coerceAtLeast(0.0)
        val daily = if (income > 0.0) spendable / days else 0.0
        val periodBudget = if (income > 0.0) (variableExpense + safeToSpend - reserve).coerceAtLeast(0.0) else 0.0

        val todayStart = startOfDay(nowMillis)
        val tomorrowStart = addDays(todayStart, 1)
        val dayBars = (DAY_BARS - 1 downTo 0).map { back ->
            val start = addDays(todayStart, -back)
            bar(variableExpenses, start, addDays(start, 1), back == 0)
        }
        val weekBars = (WEEK_BARS - 1 downTo 0).map { back ->
            val end = addDays(tomorrowStart, -7 * back)
            bar(variableExpenses, addDays(end, -7), end, back == 0)
        }
        val periodStarts = ArrayList<Long>(MONTH_BARS)
        var start = periodStartOf(nowMillis)
        repeat(MONTH_BARS) {
            periodStarts.add(0, start)
            start = periodStartOf(addDays(start, -1))
        }
        val monthBars = periodStarts.mapIndexed { i, s ->
            val end = if (i + 1 < periodStarts.size) periodStarts[i + 1] else Long.MAX_VALUE
            bar(variableExpenses, s, end, i == periodStarts.lastIndex)
        }

        return SpendingSuggestion(
            savingsReserve = reserve,
            goalNote = goalNote(savingsTarget, savingsCurrent, rawReserve),
            spendable = if (income > 0.0) spendable else 0.0,
            dailyLimit = daily,
            weeklyLimit = daily * minOf(7, days),
            weekReference = daily * 7,
            periodBudget = periodBudget,
            days = dayBars,
            weeks = weekBars,
            months = monthBars
        )
    }

    private fun bar(expenses: List<Pair<Long, Double>>, start: Long, end: Long, isCurrent: Boolean) = SpendingBar(
        startMillis = start,
        endMillis = end,
        spent = expenses.filter { it.first in start until end }.sumOf { it.second },
        isCurrent = isCurrent
    )

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Yaz saati geçişlerinde de doğru gün sınırı için takvimle gün ekler. */
    private fun addDays(dayStart: Long, days: Int): Long = Calendar.getInstance().apply {
        timeInMillis = dayStart
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis
}
