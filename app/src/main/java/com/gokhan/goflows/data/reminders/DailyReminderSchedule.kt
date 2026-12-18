package com.gokhan.goflows.data.reminders

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Günlük hatırlatıcının saat kuralları. Android bağımlılığı yoktur; JVM testleriyle denenir.
 *
 * Saatler gün içindeki dakika olarak tutulur (ör. 21:30 = 1290). Seçilebilir saatler
 * 19:00–23:30 arasında 15 dakikalık adımlarla sınırlıdır. Bildirim cihazda zamanlanır (WorkManager,
 * iOS'taki yerel bildirim gibi); burada saat seçenekleri, biçimlendirme, bir sonraki çalışmaya kalan süre
 * ve "bugün zaten gönderildi mi / kayıt var mı" kararı vardır.
 */
object DailyReminderSchedule {

    const val MIN_MINUTES = 19 * 60
    const val MAX_MINUTES = 23 * 60 + 30
    const val STEP_MINUTES = 15
    const val DEFAULT_MINUTES = 21 * 60 + 30

    /** Seçilebilir tüm saatler (dakika olarak), artan sırada. */
    val options: List<Int> = (MIN_MINUTES..MAX_MINUTES step STEP_MINUTES).toList()

    /** Kayıtlı ya da gelen bir değeri geçerli bir seçeneğe getirir (aralık dışı veya adım dışıysa aşağı yuvarlar). */
    fun normalize(minutes: Int): Int {
        val clamped = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        return MIN_MINUTES + ((clamped - MIN_MINUTES) / STEP_MINUTES) * STEP_MINUTES
    }

    /** 1290 → "21:30". */
    fun format(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

    /** Bir zaman damgasının verilen saat dilimindeki yerel günü (yyyy-MM-dd). Son gönderim tarihi ve kayıt kontrolü için. */
    fun localDay(epochMillis: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toString()

    /**
     * Bildirim gösterilmeli mi? Hatırlatıcı açık olmalı, bugün zaten gönderilmemiş olmalı
     * ve bugün kayıt girilmemiş olmalı. Kayıt varsa bildirim atlanır.
     */
    fun shouldSend(enabled: Boolean, lastSentDay: String?, today: String, hasRecordToday: Boolean): Boolean =
        enabled && lastSentDay != today && !hasRecordToday

    /**
     * [nowMillis] anından sonra seçilen saatin ([minutes]) ilk gelişine kalan süre (milisaniye).
     * Saat bugün geçtiyse (ya da tam şu ansa) ertesi güne kurulur. Yaz saati geçişlerinde de doğru gün kullanılır.
     */
    fun delayUntilNext(nowMillis: Long, minutes: Int, zone: ZoneId): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val time = LocalTime.of(minutes / 60, minutes % 60)
        var next = now.toLocalDate().atTime(time).atZone(zone)
        if (!next.isAfter(now)) next = now.toLocalDate().plusDays(1).atTime(time).atZone(zone)
        return next.toInstant().toEpochMilli() - nowMillis
    }

    /** Geç kalan iş (Doze vb.) gece yarısından sonra çalışırsa bildirim gösterilmez; yalnızca seçilen saatten sonra gösterilir. */
    fun isWithinWindow(nowMillis: Long, minutes: Int, zone: ZoneId): Boolean {
        val local = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalTime()
        return local.hour * 60 + local.minute >= minutes - EARLY_TOLERANCE_MINUTES
    }

    /** WorkManager işi birkaç dakika erken başlarsa bildirim yine gösterilir. */
    const val EARLY_TOLERANCE_MINUTES = 15
}
