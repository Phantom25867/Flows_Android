package com.gokhan.goflows.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.gokhan.goflows.data.model.TransactionType
import java.util.Calendar

internal fun recurringKey(item: TransactionItem): String =
    item.recurringId?.takeIf { it.isNotBlank() } ?: item.id

/** Her tekrar planının başlangıcı: planın en eski kaydının zamanı (en yeni kayıt değil). */
internal fun recurringPlanStarts(transactions: List<TransactionItem>): Map<String, Long> =
    transactions.filter { it.isRecurring }
        .groupBy { recurringKey(it) }
        .mapValues { (_, records) -> records.minOf { it.timestampMillis } }

/**
 * Bütçe uyarılarının dönem harcaması. Kategori limitleri Bütçe ekranındaki gibi yalnızca yerleşik
 * kategorilere sayılır (kendi kategorilerin Genel limitine eklenmez); toplam ise aylık sınır kartı
 * gibi tüm giderleri kapsar.
 */
internal data class PeriodSpending(val byCategory: Map<TransactionCategory, Double>, val total: Double)

internal fun periodSpending(transactions: List<TransactionItem>, period: Pair<Int, Int>): PeriodSpending {
    val expenses = transactions.filter { it.type == TransactionType.EXPENSE && yearMonthOf(it.timestampMillis) == period }
    return PeriodSpending(
        byCategory = expenses.filter { !it.isCustomCategory }
            .groupBy { it.category }
            .mapValues { (_, items) -> items.sumOf { it.amount } },
        total = expenses.sumOf { it.amount }
    )
}

/** Bütçe ekranı ile Genel Bakış kartlarının ortak kullandığı aylık bütçe özeti. */
internal data class MonthBudgetSnapshot(
    val income: Double,
    val fixedExpense: Double,
    val variableExpense: Double,
    val unpaidRecurringReserve: Double,
    val unpaidRecurringCount: Int,
    val savingsAllocated: Double,
    val safeToSpend: Double,
    val daysInMonth: Int,
    val elapsedDays: Int,
    val remainingDays: Int,
    val dailySafeLimit: Double
)

internal fun computeMonthBudgetSnapshot(
    transactions: List<TransactionItem>,
    savingsContributions: List<SavingsContribution>,
    year: Int,
    month: Int,
    /** Hesap anı; testlerde (ortak bütçe test verisi) sabit verilir. */
    nowMillis: Long = System.currentTimeMillis()
): MonthBudgetSnapshot {
    val isCurrentMonth = yearMonthOf(nowMillis) == (year to month)
    val monthTransactions = transactions.filter { yearMonthOf(it.timestampMillis) == (year to month) }
    val monthExpenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }

    val income = monthTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val fixedExpense = monthExpenses.filter { it.isRecurring }.sumOf { it.amount }
    val variableExpense = monthExpenses.filter { !it.isRecurring }.sumOf { it.amount }

    // Bu ay henüz ödenmemiş tekrarlayan ödemeler harcanabilir tutardan önceden ayrılır.
    var unpaidCount = 0
    var unpaidReserve = 0.0
    if (isCurrentMonth) {
        val paidCounts = monthExpenses.filter { it.isRecurring }
            .groupingBy { recurringKey(it) }
            .eachCount()
        val planStarts = recurringPlanStarts(transactions)
        transactions
            .filter { it.type == TransactionType.EXPENSE && it.isRecurring }
            .sortedByDescending { it.timestampMillis }
            .distinctBy { recurringKey(it) }
            .forEach { template ->
                val key = recurringKey(template)
                val expected = expectedOccurrencesInMonth(template, year, month, planStarts[key] ?: template.timestampMillis)
                val unpaid = (expected - (paidCounts[key] ?: 0)).coerceAtLeast(0)
                unpaidCount += unpaid
                unpaidReserve += unpaid * template.amount
            }
    }

    // Yalnızca bütçeden düşülen birikimler harcanabilir tutarı azaltır.
    val savingsAllocated = savingsContributions
        .filter { it.fromBudget && yearMonthOf(it.timestampMillis) == (year to month) }
        .sumOf { it.amount }
    val safeToSpend = income - fixedExpense - variableExpense - unpaidReserve - savingsAllocated

    val daysInMonth = periodLengthDays(year, month)
    val elapsedDays = if (isCurrentMonth) dayIndexInPeriod(nowMillis).coerceIn(1, daysInMonth) else daysInMonth
    val remainingDays = if (isCurrentMonth) (daysInMonth - elapsedDays + 1).coerceAtLeast(1) else 1
    val dailySafeLimit = if (isCurrentMonth && safeToSpend > 0.0) safeToSpend / remainingDays else 0.0

    return MonthBudgetSnapshot(
        income = income,
        fixedExpense = fixedExpense,
        variableExpense = variableExpense,
        unpaidRecurringReserve = unpaidReserve,
        unpaidRecurringCount = unpaidCount,
        savingsAllocated = savingsAllocated,
        safeToSpend = safeToSpend,
        daysInMonth = daysInMonth,
        elapsedDays = elapsedDays,
        remainingDays = remainingDays,
        dailySafeLimit = dailySafeLimit
    )
}

/**
 * Bir şablonun seçilen bütçe döneminde kaç kez planlandığını hesaplar. [planStartMillis] planın ilk
 * kaydının zamanıdır; şablon (en yeni kayıt) yalnızca sıklık ve tutar için kullanılır.
 */
internal fun expectedOccurrencesInMonth(
    item: TransactionItem,
    year: Int,
    month: Int,
    planStartMillis: Long = item.timestampMillis
): Int {
    if (!item.isRecurring) return 0

    val dayCount = periodLengthDays(year, month)
    val startCalendar = Calendar.getInstance().apply { timeInMillis = planStartMillis }
    val (startYear, startMonth) = yearMonthOf(planStartMillis)
    val isStartPeriod = year == startYear && month == startMonth

    // Bir tekrar planı oluşturulmadan önceki dönemlere ödeme öngörüsü yazma.
    if (year < startYear || (year == startYear && month < startMonth)) return 0

    val firstEligibleDay = if (isStartPeriod) dayIndexInPeriod(planStartMillis).coerceIn(1, dayCount) else 1
    val periodStart = periodStartMillis(year, month)
    return when (item.recurringFrequency) {
        RecurringFrequency.DAILY -> (dayCount - firstEligibleDay + 1).coerceAtLeast(1)
        RecurringFrequency.WEEKLY -> {
            val scheduledDay = item.recurringDayOfWeek.coerceIn(1, 7)
            val scheduledOccurrences = (firstEligibleDay..dayCount).count { dayIndex ->
                Calendar.getInstance().apply {
                    timeInMillis = periodStart
                    add(Calendar.DAY_OF_YEAR, dayIndex - 1)
                }.get(Calendar.DAY_OF_WEEK) == scheduledDay
            }
            // İlk kayıt, seçilen haftalık gün farklı olsa bile gerçek bir başlangıç ödemesidir.
            val startIsScheduledDay = startCalendar.get(Calendar.DAY_OF_WEEK) == scheduledDay
            (scheduledOccurrences + if (isStartPeriod && !startIsScheduledDay) 1 else 0)
                .coerceAtLeast(1)
        }
        // Oluşturulduğu ayda ilk kayıt zaten gerçekleşmiş ödeme sayılır.
        RecurringFrequency.MONTHLY -> 1
    }
}
