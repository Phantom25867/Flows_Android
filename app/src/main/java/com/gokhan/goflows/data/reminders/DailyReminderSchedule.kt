package com.gokhan.goflows.data.reminders

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Günlük hatırlatıcının saat kuralları. Android bağımlılığı yoktur; JVM testleriyle denenir.
 *
 * Saatler gün içindeki dakika olarak tutulur (ör. 21:30 = 1290). Seçilebilir saatler
 * 19:00–23:30 arasında 15 dakikalık adımlarla sınırlıdır. Gönderim cihazdaki yerel iştir
 * (`notifications/DailyReminderWorker`); burada saat seçenekleri, biçimlendirme, bir sonraki çalışma
 * zamanı ve "vakti geldi mi / bugün zaten gönderildi mi / kayıt var mı" kararları vardır.
 */
object DailyReminderSchedule {

    const val MIN_MINUTES = 19 * 60
    const val MAX_MINUTES = 23 * 60 + 30
    const val STEP_MINUTES = 15
    const val DEFAULT_MINUTES = 21 * 60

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
     * Bugün kullanıcının kendi girdiği bir kayıt var mı? Kendiliğinden işlenen tekrarlayan kayıtlar
     * ([autoPrefix] ile başlayan kimlikler, ör. "auto_<plan>_<gün>") sayılmaz; o gün otomatik bir
     * fatura işlendi diye "bugün kayıt girdin" denmez. Gelir, gider ve transfer kullanıcı girişi sayılır.
     */
    fun hasUserRecordOnDay(records: List<Pair<String, Long>>, today: String, zone: ZoneId, autoPrefix: String = "auto_"): Boolean =
        records.any { (id, timestamp) -> !id.startsWith(autoPrefix) && localDay(timestamp, zone) == today }

    /**
     * İş, seçilen saatten en çok bu kadar dakika önce çalışırsa da "vakti gelmiş" sayılır
     * (saat ayarı oynamaları için küçük pay; WorkManager işi hiçbir zaman erken çalıştırmaz).
     */
    const val DUE_TOLERANCE_MINUTES = 2

    /**
     * [fromMillis] anından SONRAKİ ilk "seçilen saat" anı (verilen saat diliminde, yerel saatle).
     * Yaz saati boşluğuna denk gelirse java.time saati ileri kaydırır.
     */
    fun nextTriggerMillis(fromMillis: Long, targetMinutes: Int, zone: ZoneId): Long {
        val minutes = normalize(targetMinutes)
        val from = Instant.ofEpochMilli(fromMillis).atZone(zone)
        val time = LocalTime.of(minutes / 60, minutes % 60)
        var candidate = ZonedDateTime.of(from.toLocalDate(), time, zone)
        if (!candidate.toInstant().isAfter(from.toInstant())) {
            candidate = ZonedDateTime.of(from.toLocalDate().plusDays(1), time, zone)
        }
        return candidate.toInstant().toEpochMilli()
    }

    /**
     * Şu an, bugünün hatırlatıcısını göstermek için uygun mu? Yerel saat seçilen saate gelmiş
     * (küçük pay ile) olmalı. Gece yarısından sonra gecikmeli çalışan bir iş yeni günün
     * hatırlatıcısını sabahtan göstermez; saat dilimi değişip iş erken çalışırsa da gösterilmez.
     */
    fun isDue(nowMillis: Long, targetMinutes: Int, zone: ZoneId): Boolean {
        val local = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalTime()
        val nowMinutes = local.hour * 60 + local.minute
        return nowMinutes >= normalize(targetMinutes) - DUE_TOLERANCE_MINUTES
    }
}
