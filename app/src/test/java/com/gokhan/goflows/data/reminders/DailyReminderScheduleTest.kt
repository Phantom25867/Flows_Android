package com.gokhan.goflows.data.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class DailyReminderScheduleTest {

    @Test
    fun `seçenekler 19_00 ile 23_30 arasında 15 dakikalık adımlardır`() {
        assertEquals(19 * 60, DailyReminderSchedule.options.first())
        assertEquals(23 * 60 + 30, DailyReminderSchedule.options.last())
        assertEquals(19, DailyReminderSchedule.options.size)
        assertTrue(DailyReminderSchedule.options.zipWithNext().all { (a, b) -> b - a == 15 })
    }

    @Test
    fun `varsayılan saat 21_00 ve seçeneklerin içindedir`() {
        assertEquals("21:00", DailyReminderSchedule.format(DailyReminderSchedule.DEFAULT_MINUTES))
        assertTrue(DailyReminderSchedule.DEFAULT_MINUTES in DailyReminderSchedule.options)
    }

    @Test
    fun `normalize aralık dışını sınıra çeker ve adım dışını aşağı yuvarlar`() {
        assertEquals(19 * 60, DailyReminderSchedule.normalize(0))
        assertEquals(23 * 60 + 30, DailyReminderSchedule.normalize(24 * 60))
        assertEquals(21 * 60 + 15, DailyReminderSchedule.normalize(21 * 60 + 20))
        assertEquals(21 * 60 + 30, DailyReminderSchedule.normalize(21 * 60 + 30))
    }

    @Test
    fun `format saatleri iki haneli yazar`() {
        assertEquals("19:00", DailyReminderSchedule.format(19 * 60))
        assertEquals("23:30", DailyReminderSchedule.format(23 * 60 + 30))
    }

    @Test
    fun `localDay saat dilimine göre gün verir`() {
        // 2026-12-16 22:30 UTC, İstanbul'da (UTC+3) zaten 17 Aralık'tır.
        val millis = java.time.Instant.parse("2026-12-16T22:30:00Z").toEpochMilli()
        assertEquals("2026-12-16", DailyReminderSchedule.localDay(millis, ZoneId.of("UTC")))
        assertEquals("2026-12-17", DailyReminderSchedule.localDay(millis, ZoneId.of("Europe/Istanbul")))
    }

    @Test
    fun `hatırlatıcı açıksa ve bugün gönderilmemiş ve kayıt yoksa gönderilir`() {
        assertTrue(DailyReminderSchedule.shouldSend(true, null, "2026-12-16", false))
        assertTrue(DailyReminderSchedule.shouldSend(true, "2026-12-15", "2026-12-16", false))
    }

    @Test
    fun `kapalıysa gönderilmez`() {
        assertFalse(DailyReminderSchedule.shouldSend(false, null, "2026-12-16", false))
    }

    @Test
    fun `aynı gün ikinci kez gönderilmez`() {
        assertFalse(DailyReminderSchedule.shouldSend(true, "2026-12-16", "2026-12-16", false))
    }

    @Test
    fun `o gün kayıt varsa atlanır`() {
        assertFalse(DailyReminderSchedule.shouldSend(true, null, "2026-12-16", true))
    }

    private val istanbul = ZoneId.of("Europe/Istanbul")
    private fun at(text: String, zone: ZoneId = istanbul): Long =
        java.time.LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `sonraki çalışma saat gelmediyse bugün geçtiyse yarındır`() {
        val target = 21 * 60 + 30
        assertEquals(at("2026-12-16T21:30"), DailyReminderSchedule.nextTriggerMillis(at("2026-12-16T10:00"), target, istanbul))
        assertEquals(at("2026-12-17T21:30"), DailyReminderSchedule.nextTriggerMillis(at("2026-12-16T21:30"), target, istanbul))
        assertEquals(at("2026-12-17T21:30"), DailyReminderSchedule.nextTriggerMillis(at("2026-12-16T22:00"), target, istanbul))
    }

    @Test
    fun `sonraki çalışma ay ve yıl sonunu geçer`() {
        val target = 19 * 60
        assertEquals(at("2027-01-01T19:00"), DailyReminderSchedule.nextTriggerMillis(at("2026-12-31T20:00"), target, istanbul))
    }

    @Test
    fun `sonraki çalışma yerel saate göre hesaplanır`() {
        val ny = ZoneId.of("America/New_York")
        val target = 20 * 60
        assertEquals(at("2026-12-16T20:00", ny), DailyReminderSchedule.nextTriggerMillis(at("2026-12-16T08:00", ny), target, ny))
    }

    @Test
    fun `vakti geldi mi küçük pay ile seçilen saatten sonra doğrudur`() {
        val target = 21 * 60 + 30
        assertFalse(DailyReminderSchedule.isDue(at("2026-12-16T21:00"), target, istanbul))
        assertTrue(DailyReminderSchedule.isDue(at("2026-12-16T21:29"), target, istanbul))
        assertTrue(DailyReminderSchedule.isDue(at("2026-12-16T21:30"), target, istanbul))
        assertTrue(DailyReminderSchedule.isDue(at("2026-12-16T23:59"), target, istanbul))
    }

    @Test
    fun `gece yarısından sonra gecikmeli çalışan iş göstermez`() {
        assertFalse(DailyReminderSchedule.isDue(at("2026-12-17T00:20"), 21 * 60 + 30, istanbul))
    }

    @Test
    fun `kendiliğinden işlenen tekrarlayan kayıt bugün kayıt girildi sayılmaz`() {
        val today = DailyReminderSchedule.localDay(at("2026-12-16T12:00"), istanbul)
        val autoOnly = listOf("auto_kira_20261216" to at("2026-12-16T00:05"))
        assertFalse(DailyReminderSchedule.hasUserRecordOnDay(autoOnly, today, istanbul))
        val userToday = autoOnly + ("abc-123" to at("2026-12-16T13:10"))
        assertTrue(DailyReminderSchedule.hasUserRecordOnDay(userToday, today, istanbul))
        val userYesterday = listOf("abc-123" to at("2026-12-15T23:50"))
        assertFalse(DailyReminderSchedule.hasUserRecordOnDay(userYesterday, today, istanbul))
    }

    @Test
    fun `varsayılan 21_00 için bir sonraki çalışma aynı akşamdır`() {
        val target = DailyReminderSchedule.DEFAULT_MINUTES
        assertEquals(at("2026-12-16T21:00"), DailyReminderSchedule.nextTriggerMillis(at("2026-12-16T20:59"), target, istanbul))
        assertEquals(at("2026-12-17T21:00"), DailyReminderSchedule.nextTriggerMillis(at("2026-12-16T21:00"), target, istanbul))
    }
}
