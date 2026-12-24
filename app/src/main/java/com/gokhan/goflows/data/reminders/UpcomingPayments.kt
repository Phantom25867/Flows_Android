package com.gokhan.goflows.data.reminders

import java.util.Calendar

/**
 * Tekrarlayan gider hesabı için gereken asgari kayıt bilgisi. Hem arayüzdeki
 * TransactionItem'dan hem de Room'daki TransactionEntity'den üretilebilir; böylece
 * aynı hesap ana ekranda ve arka plandaki bildirim kontrolünde kullanılır.
 * Android bağımlılığı yoktur; JVM birim testleriyle test edilir.
 */
data class RecurringRecord(
    val key: String,
    val title: String,
    val amount: Double,
    val currencyCode: String,
    /** "DAILY", "WEEKLY" veya "MONTHLY" */
    val frequency: String,
    /** Calendar.DAY_OF_WEEK değeri (1 = Pazar … 7 = Cumartesi) */
    val dayOfWeek: Int,
    /** Ayın günü (1-31; kısa aylarda ayın son gününe çekilir) */
    val dayOfMonth: Int,
    val timestampMillis: Long,
    /** Yerleşik kategori kimliği; başlık boşsa gösterilecek kategori adını bulmak için. */
    val categoryId: String = ""
)

data class UpcomingPayment(
    val key: String,
    val title: String,
    val amount: Double,
    val currencyCode: String,
    val dueMillis: Long,
    /** 0 = bugün, 1 = yarın … */
    val daysLeft: Int,
    val categoryId: String = ""
)

object UpcomingPayments {

    /**
     * Bugünden itibaren [horizonDays] gün içinde vadesi gelen ve henüz ödenmemiş
     * tekrarlayan giderleri döndürür (her ödeme planı için en yakın vade, tarihe göre sıralı).
     *
     * Ödendi sayma kuralı: aylık planlarda vadenin bütçe döneminde (başlangıç günü [budgetStartDay]),
     * haftalıklarda vadeden önceki 7 gün içinde, günlüklerde aynı gün aynı plana ait bir kayıt varsa.
     * Dönem, bütçe hesabıyla aynı olmalı ki "Yaklaşan ödemeler" ile bütçe rezervi çelişmesin.
     */
    fun compute(
        records: List<RecurringRecord>,
        horizonDays: Int,
        nowMillis: Long = System.currentTimeMillis(),
        budgetStartDay: Int = 1
    ): List<UpcomingPayment> {
        val today = startOfDay(nowMillis)
        val horizon = horizonDays.coerceIn(0, 60)

        return records.groupBy { it.key }.mapNotNull { (key, group) ->
            val template = group.maxByOrNull { it.timestampMillis } ?: return@mapNotNull null
            val firstDay = startOfDay(group.minOf { it.timestampMillis })
            val paidDays = group.map { startOfDay(it.timestampMillis) }

            (0..horizon).asSequence()
                .map { offset -> addDays(today, offset) to offset }
                .filter { (day, _) -> day >= firstDay && isScheduled(template, day) }
                .firstOrNull { (day, _) -> !isPaid(template.frequency, day, paidDays, budgetStartDay) }
                ?.let { (day, offset) ->
                    UpcomingPayment(
                        key = key,
                        title = template.title,
                        categoryId = template.categoryId,
                        amount = template.amount,
                        currencyCode = template.currencyCode,
                        dueMillis = day,
                        daysLeft = offset
                    )
                }
        }.sortedBy { it.dueMillis }
    }

    private fun isScheduled(record: RecurringRecord, day: Long): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = day }
        return when (record.frequency) {
            "DAILY" -> true
            "WEEKLY" -> cal.get(Calendar.DAY_OF_WEEK) == record.dayOfWeek.coerceIn(1, 7)
            else -> {
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.get(Calendar.DAY_OF_MONTH) == record.dayOfMonth.coerceIn(1, 31).coerceAtMost(lastDay)
            }
        }
    }

    private fun isPaid(frequency: String, due: Long, paidDays: List<Long>, budgetStartDay: Int): Boolean = when (frequency) {
        "DAILY" -> paidDays.any { it == due }
        "WEEKLY" -> {
            val windowStart = addDays(due, -6)
            paidDays.any { it in windowStart..due }
        }
        else -> {
            val duePeriod = periodKey(due, budgetStartDay)
            paidDays.any { paid -> periodKey(paid, budgetStartDay) == duePeriod }
        }
    }

    /** Bütçe dönemi anahtarı: başlangıç gününden önceki günler bir önceki döneme aittir (bkz. periodYearMonthOf). */
    private fun periodKey(millis: Long, budgetStartDay: Int): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val monthIndex = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
        return if (cal.get(Calendar.DAY_OF_MONTH) < budgetStartDay.coerceIn(1, 28)) monthIndex - 1 else monthIndex
    }

    fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun addDays(dayStart: Long, days: Int): Long = Calendar.getInstance().apply {
        timeInMillis = dayStart
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis
}
