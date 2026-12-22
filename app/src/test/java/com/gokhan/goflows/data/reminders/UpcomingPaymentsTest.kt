package com.gokhan.goflows.data.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class UpcomingPaymentsTest {

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, 0)
        }.timeInMillis

    private fun monthly(key: String, dayOfMonth: Int, paidAt: Long, amount: Double = 1000.0) = RecurringRecord(
        key = key, title = key, amount = amount, currencyCode = "TRY",
        frequency = "MONTHLY", dayOfWeek = 1, dayOfMonth = dayOfMonth, timestampMillis = paidAt
    )

    @Test
    fun `aylik odeme ufuk icindeyse ve bu ay odenmediyse listelenir`() {
        // Kira her ayın 15'i; son ödeme Kasım'da. Bugün 13 Aralık, ufuk 7 gün.
        val now = millis(2026, Calendar.DECEMBER, 13)
        val result = UpcomingPayments.compute(listOf(monthly("kira", 15, millis(2026, Calendar.NOVEMBER, 15))), 7, now)
        assertEquals(1, result.size)
        assertEquals(2, result.first().daysLeft)
    }

    @Test
    fun `odeme donemi bütçe baslangic gunune gore sayilir`() {
        // Bütçe dönemi 15'inde başlıyor: 14 Şubat ödemesi Ocak dönemine ait, 20 Şubat vadesi Şubat dönemine.
        val now = millis(2026, Calendar.FEBRUARY, 16)
        val records = listOf(monthly("kira", 20, millis(2026, Calendar.FEBRUARY, 14)))
        assertTrue(UpcomingPayments.compute(records, 7, now, budgetStartDay = 15).isNotEmpty())
        assertEquals(0, UpcomingPayments.compute(records, 7, now, budgetStartDay = 1).size)
    }

    @Test
    fun `bu ay odenmis aylik odeme listelenmez`() {
        val now = millis(2026, Calendar.DECEMBER, 13)
        val records = listOf(
            monthly("kira", 15, millis(2026, Calendar.NOVEMBER, 15)),
            monthly("kira", 15, millis(2026, Calendar.DECEMBER, 12))
        )
        assertTrue(UpcomingPayments.compute(records, 7, now).isEmpty())
    }

    @Test
    fun `ufuk disindaki odeme listelenmez`() {
        val now = millis(2026, Calendar.DECEMBER, 1)
        val records = listOf(monthly("fatura", 20, millis(2026, Calendar.NOVEMBER, 20)))
        assertTrue(UpcomingPayments.compute(records, 7, now).isEmpty())
        assertEquals(1, UpcomingPayments.compute(records, 30, now).size)
    }

    @Test
    fun `kisa ayda 31 gunlu odeme ayin son gunune cekilir`() {
        // Şubat 2027'de 31'i yok; ödeme 28 Şubat'ta görünmeli.
        val now = millis(2027, Calendar.FEBRUARY, 25)
        val result = UpcomingPayments.compute(listOf(monthly("abonelik", 31, millis(2027, Calendar.JANUARY, 31))), 7, now)
        assertEquals(1, result.size)
        assertEquals(3, result.first().daysLeft)
    }

    @Test
    fun `haftalik odeme son 7 gun icinde odendiyse listelenmez`() {
        val now = millis(2026, Calendar.DECEMBER, 13) // Pazar
        val weekly = RecurringRecord(
            key = "spor", title = "Spor", amount = 200.0, currencyCode = "TRY",
            frequency = "WEEKLY", dayOfWeek = Calendar.TUESDAY, dayOfMonth = 1,
            timestampMillis = millis(2026, Calendar.DECEMBER, 1)
        )
        val result = UpcomingPayments.compute(listOf(weekly), 7, now)
        assertEquals(1, result.size)
        assertEquals(2, result.first().daysLeft) // 15 Aralık Salı

        val paidThisWeek = weekly.copy(timestampMillis = millis(2026, Calendar.DECEMBER, 14))
        assertTrue(UpcomingPayments.compute(listOf(weekly, paidThisWeek), 7, now).isEmpty())
    }

    @Test
    fun `sonuclar vadeye gore siralanir`() {
        val now = millis(2026, Calendar.DECEMBER, 10)
        val records = listOf(
            monthly("b", 16, millis(2026, Calendar.NOVEMBER, 16)),
            monthly("a", 12, millis(2026, Calendar.NOVEMBER, 12))
        )
        assertEquals(listOf("a", "b"), UpcomingPayments.compute(records, 7, now).map { it.key })
    }
}
