package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.R
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.util.Calendar
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.Strings

/**
 * Bütçe dönemi başlangıç günü (Ayarlar → Bütçe Dönem Başlangıcı, 1-28).
 * Örn. 15 seçiliyse "Aralık" dönemi 15 Aralık – 14 Ocak arasını kapsar.
 * Tüm ay gruplamaları [yearMonthOf] üzerinden bu kurala uyar.
 */
internal object BudgetPeriod {
    var startDay by mutableIntStateOf(1)
}

/** Bir anın ait olduğu bütçe dönemi (yıl, ay). Başlangıç günü 1 ise takvim ayıyla aynıdır. */
internal fun yearMonthOf(millis: Long): Pair<Int, Int> = periodYearMonthOf(millis, BudgetPeriod.startDay)

/**
 * Verilen başlangıç gününe göre bir anın ait olduğu dönem (yıl, ay). Kişisel dönem [yearMonthOf];
 * ailenin ortak dönemi (ailenin `periodStartDay` günü) bununla hesaplanır.
 */
internal fun periodYearMonthOf(millis: Long, startDay: Int): Pair<Int, Int> {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH)
    return if (cal.get(Calendar.DAY_OF_MONTH) < startDay.coerceIn(1, 28)) {
        shiftYearMonth(year, month, -1)
    } else {
        year to month
    }
}

/** Dönemin ilk gününün başlangıcı (00:00). */
internal fun periodStartMillis(year: Int, month: Int): Long =
    Calendar.getInstance().apply {
        clear()
        set(year, month, BudgetPeriod.startDay.coerceIn(1, 28))
    }.timeInMillis

/** Dönemin gün sayısı (başlangıç gününden bir sonraki dönemin başlangıcına kadar). */
internal fun periodLengthDays(year: Int, month: Int): Int {
    val (nextYear, nextMonth) = shiftYearMonth(year, month, 1)
    val days = (periodStartMillis(nextYear, nextMonth) - periodStartMillis(year, month)) / 86_400_000.0
    return Math.round(days).toInt().coerceAtLeast(1)
}

/** Bir anın kendi dönemi içindeki gün sırası (1'den başlar). */
internal fun dayIndexInPeriod(millis: Long): Int {
    val (year, month) = yearMonthOf(millis)
    val days = (startOfDayMillis(millis) - periodStartMillis(year, month)) / 86_400_000.0
    return Math.round(days).toInt() + 1
}

/** Başlangıç günü 1 değilse dönemin tarih aralığı, ör. "15 Ara – 14 Oca"; aksi halde null. */
internal fun formatPeriodRange(year: Int, month: Int): String? {
    if (BudgetPeriod.startDay <= 1) return null
    val start = Calendar.getInstance().apply { timeInMillis = periodStartMillis(year, month) }
    val (nextYear, nextMonth) = shiftYearMonth(year, month, 1)
    val end = Calendar.getInstance().apply {
        timeInMillis = periodStartMillis(nextYear, nextMonth)
        add(Calendar.DAY_OF_YEAR, -1)
    }
    return "${start.get(Calendar.DAY_OF_MONTH)} ${formatShortMonth(start.get(Calendar.MONTH))} – " +
        "${end.get(Calendar.DAY_OF_MONTH)} ${formatShortMonth(end.get(Calendar.MONTH))}"
}

/** Ayın günü taşmasına (29-31) takılmadan yıl/ay kaydırır. */
internal fun shiftYearMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
    val total = year * 12 + month + delta
    return Math.floorDiv(total, 12) to Math.floorMod(total, 12)
}

internal fun startOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/** Arayüz dilinin yerel kurallarına göre tarih biçimi ("Aralık 2026", "December 2026", "2026年12月"). */
internal fun formatLocalized(skeleton: String, millis: Long): String {
    val locale = Strings.locale
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)
    return java.text.SimpleDateFormat(pattern, locale).format(java.util.Date(millis))
}

internal fun monthMillis(year: Int, month: Int): Long =
    Calendar.getInstance().apply {
        clear()
        set(year, month.coerceIn(0, 11), 1, 12, 0)
    }.timeInMillis

internal fun formatMonthYearTitle(year: Int, month: Int): String =
    formatLocalized("MMMMy", monthMillis(year, month)).replaceFirstChar { it.titlecase(Strings.locale) }

internal fun formatShortMonth(month: Int): String =
    java.text.SimpleDateFormat("LLL", Strings.locale).format(java.util.Date(monthMillis(2000, month)))
        .replaceFirstChar { it.titlecase(Strings.locale) }

/** Calendar.DAY_OF_WEEK (1 = Pazar) için arayüz dilinde tam gün adı. */
internal fun weekdayName(calendarDayOfWeek: Int): String =
    java.text.DateFormatSymbols.getInstance(Strings.locale).weekdays[calendarDayOfWeek.coerceIn(1, 7)]
        .replaceFirstChar { it.titlecase(Strings.locale) }

internal fun formatDayGroupHeader(dayStartMillis: Long): Pair<String, String> {
    val todayStart = startOfDayMillis(System.currentTimeMillis())
    val yesterdayStart = Calendar.getInstance().apply {
        timeInMillis = todayStart
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis

    val cal = Calendar.getInstance().apply { timeInMillis = dayStartMillis }
    val weekday = weekdayName(cal.get(Calendar.DAY_OF_WEEK))
    val dayMonth = formatLocalized("dMMM", dayStartMillis)

    val primary = when (dayStartMillis) {
        todayStart -> txt(R.string.bugun)
        yesterdayStart -> txt(R.string.dun)
        else -> dayMonth
    }
    val secondary = if (dayStartMillis == todayStart || dayStartMillis == yesterdayStart) {
        formatLocalized("dMMMEEEE", dayStartMillis)
    } else {
        weekday
    }
    return primary to secondary
}

internal fun formatTimeHHmm(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val hour = cal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val minute = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
    return "$hour:$minute"
}

// -----------------------------------------------------------------------------
// KART DİZİLİM KURALLARI
// -----------------------------------------------------------------------------
