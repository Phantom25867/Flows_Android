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
    fun `varsayılan saat 21_30 ve seçeneklerin içindedir`() {
        assertEquals("21:30", DailyReminderSchedule.format(DailyReminderSchedule.DEFAULT_MINUTES))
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
}
