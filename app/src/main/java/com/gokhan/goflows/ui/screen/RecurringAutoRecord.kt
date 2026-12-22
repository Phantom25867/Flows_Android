package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.model.TransactionType
import java.util.Calendar

/**
 * Tekrarlayan kayıtların otomatik işlenmesi.
 *
 * Her tekrar planı (aynı [recurringKey]'e sahip kayıtlar) için bu bütçe döneminde bugüne
 * kadar gelmiş ödeme günleri bulunur. O günlerin sayısı dönemde zaten kayıtlı olan
 * (elle "ödendi" işaretlenenler dahil) kayıtlardan fazlaysa eksikler eklenir.
 *
 * Kimlikler gün bazında sabittir ("auto_<plan>_<yyyyMMdd>"): iki cihaz aynı günü
 * birbirinden habersiz eklese de bulutta tek kayıt olur. Kullanıcının sildiği otomatik
 * kayıtlar [dismissedIds] ile bir daha eklenmez. Bu liste bulutta da tutulur
 * (`autoRecordDismissals`), böylece bir cihazda silinen kayıt başka cihazda yeniden üretilmez;
 * üretim de bulut verisi gelene kadar bekler (bkz. [AutoRecordSyncState]).
 */
internal const val AUTO_RECURRING_PREFIX = "auto_"

internal fun pendingRecurringOccurrences(
    all: List<TransactionItem>,
    nowMillis: Long,
    dismissedIds: Set<String> = emptySet()
): List<TransactionItem> {
    val period = yearMonthOf(nowMillis)
    val today = startOfDayMillis(nowMillis)
    val periodStart = periodStartMillis(period.first, period.second)
    val periodDays = periodLengthDays(period.first, period.second)
    val result = mutableListOf<TransactionItem>()

    all.filter { it.isRecurring && it.type != TransactionType.TRANSFER }
        .groupBy { recurringKey(it) }
        .forEach { (key, records) ->
            val template = records.maxBy { it.timestampMillis }
            val planStart = startOfDayMillis(records.minOf { it.timestampMillis })
            val inPeriod = records.filter { yearMonthOf(it.timestampMillis) == period }
            val dueDays = dueDaysInPeriod(template, planStart, periodStart, periodDays, today)
            var missing = dueDays.size - inPeriod.size
            if (missing <= 0) return@forEach
            val recordedDays = inPeriod.mapTo(HashSet()) { startOfDayMillis(it.timestampMillis) }
            for (day in dueDays.sortedDescending()) {
                if (missing <= 0) break
                if (day in recordedDays) continue
                val id = AUTO_RECURRING_PREFIX + key + "_" + dayStamp(day)
                missing--
                if (id in dismissedIds) continue
                result += template.copy(
                    id = id,
                    timestampMillis = day + timeOfDay(template.timestampMillis),
                    recurringId = key,
                    isAiScanned = false,
                    receiptUri = null,
                    originalAmount = null
                )
            }
        }
    return result
}

/** Planın bu dönemde bugüne (dahil) kadar gelmiş ödeme günleri (gün başı). */
internal fun dueDaysInPeriod(
    template: TransactionItem,
    planStart: Long,
    periodStart: Long,
    periodDays: Int,
    today: Long
): List<Long> {
    val days = (0 until periodDays).map { index ->
        Calendar.getInstance().apply {
            timeInMillis = periodStart
            add(Calendar.DAY_OF_YEAR, index)
        }.timeInMillis
    }.filter { it in planStart..today }
    if (days.isEmpty()) return emptyList()

    // Planın başladığı gün her zaman ilk ödemedir (kaydın kendisi).
    val startsThisPeriod = planStart >= periodStart
    val scheduled = when (template.recurringFrequency) {
        RecurringFrequency.DAILY -> days
        RecurringFrequency.WEEKLY -> {
            val dow = template.recurringDayOfWeek.coerceIn(1, 7)
            days.filter { Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.DAY_OF_WEEK) == dow }
        }
        RecurringFrequency.MONTHLY -> {
            if (startsThisPeriod) {
                emptyList()
            } else {
                days.filter { day ->
                    val cal = Calendar.getInstance().apply { timeInMillis = day }
                    val wanted = template.recurringDayOfMonth.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                    cal.get(Calendar.DAY_OF_MONTH) == wanted
                }.take(1)
            }
        }
    }
    return if (startsThisPeriod && planStart !in scheduled) listOf(planStart) + scheduled else scheduled
}

private fun dayStamp(day: Long): String {
    // Kimlik iOS ve web ile aynı olmalı: cihaz takvimi (ör. Tayca'da Budist) ve rakam biçimi
    // (ör. Arapça rakamlar) ne olursa olsun Miladi yıl ve ASCII rakam kullanılır.
    val c = java.util.GregorianCalendar().apply { timeInMillis = day }
    return String.format(java.util.Locale.ROOT, "%04d%02d%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

private fun timeOfDay(millis: Long): Long = millis - startOfDayMillis(millis)
