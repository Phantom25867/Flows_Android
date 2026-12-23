package com.gokhan.goflows.data.currency

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyModelsTest {

    // 1 USD = 0.92 EUR = 34.5 TRY
    private val rates = ExchangeRates(
        base = "USD",
        rates = mapOf("EUR" to 0.92, "TRY" to 34.5, "USD" to 1.0),
        updatedAtMillis = 0L
    )

    @Test
    fun `ayni para biriminde tutar degismez`() {
        assertEquals(19250.0, rates.convert(19250.0, "TRY", "TRY")!!, 0.0)
    }

    @Test
    fun `baz para biriminden cevirir`() {
        assertEquals(34.5, rates.convert(1.0, "USD", "TRY")!!, 1e-9)
    }

    @Test
    fun `capraz kurla TRY'den EUR'ya cevirir`() {
        // 34.5 TRY = 1 USD = 0.92 EUR
        assertEquals(0.92, rates.convert(34.5, "TRY", "EUR")!!, 1e-9)
    }

    @Test
    fun `bilinmeyen para biriminde null doner`() {
        assertNull(rates.convert(10.0, "TRY", "GBP"))
        assertFalse(rates.canConvert("TRY", "GBP"))
        assertTrue(rates.canConvert("TRY", "EUR"))
    }

    @Test
    fun `eski ayar metninden para birimini cozer`() {
        assertEquals(AppCurrency.EUR, AppCurrency.fromSetting("€ Euro (EUR)"))
        assertEquals(AppCurrency.TRY, AppCurrency.fromSetting("₺ Türk Lirası (TRY)"))
        assertEquals(AppCurrency.USD, AppCurrency.fromSetting("USD"))
        assertEquals(AppCurrency.TRY, AppCurrency.fromSetting(null))
        assertEquals(AppCurrency.TRY, AppCurrency.fromSetting("bilinmeyen"))
    }

    @Test
    fun `ulke varsayilan para birimi ve bilinmeyen ulke`() {
        assertEquals(AppCurrency.EUR, AppCountry.fromName("Almanya").defaultCurrency)
        assertEquals(AppCountry.TURKEY, AppCountry.fromName("Atlantis"))
    }

    @Test
    fun `hedef pazarlarin bolgeden ulke para birimi ve sayi bicimi`() {
        val expected = mapOf(
            "BR" to Triple(AppCountry.BRAZIL, AppCurrency.BRL, "pt-BR"),
            "PL" to Triple(AppCountry.POLAND, AppCurrency.PLN, "pl-PL"),
            "GB" to Triple(AppCountry.UK, AppCurrency.GBP, "en-GB"),
            "US" to Triple(AppCountry.USA, AppCurrency.USD, "en-US"),
            "TR" to Triple(AppCountry.TURKEY, AppCurrency.TRY, "tr-TR"),
            "AR" to Triple(AppCountry.ARGENTINA, AppCurrency.ARS, "es-AR"),
            "ID" to Triple(AppCountry.INDONESIA, AppCurrency.IDR, "id-ID"),
            "MO" to Triple(AppCountry.MACAU, AppCurrency.MOP, "zh-MO"),
            "BG" to Triple(AppCountry.BULGARIA, AppCurrency.EUR, "bg-BG"),
            "AE" to Triple(AppCountry.UAE, AppCurrency.AED, "en-AE")
        )
        expected.forEach { (region, value) ->
            val (country, currency, tag) = value
            assertEquals(country, AppCountry.deviceDefault(region))
            assertEquals(country, AppCountry.fromRegion(region.lowercase()))
            assertEquals(currency, country.defaultCurrency)
            assertEquals(tag, country.locale.toLanguageTag())
        }
        // Bölgesiz yerel ayar (uygulamaya özel dil "pl") ABD'ye düşer; bu yüzden ekran sistem bölgesini verir.
        assertEquals(AppCountry.USA, AppCountry.deviceDefault(""))
        assertEquals(AppCountry.USA, AppCountry.deviceDefault(null))
    }

    @Test
    fun `secim listesi en cok kullanilandan en aza siralidir`() {
        // Web (CURRENCIES) ve iOS (AppCurrency.byUsage) ile aynı sıra.
        assertEquals(
            listOf(
                "USD", "EUR", "JPY", "GBP", "CNY", "CHF", "AUD", "CAD", "HKD", "SGD",
                "INR", "KRW", "SEK", "MXN", "NZD", "NOK", "TWD", "BRL", "ZAR", "PLN",
                "DKK", "THB", "ILS", "IDR", "AED", "TRY", "HUF", "CLP", "SAR", "PHP",
                "MYR", "COP", "PEN", "ARS", "CZK", "RON", "KZT", "UAH", "MOP", "GEL",
                "AZN"
            ),
            AppCurrency.byUsage.map { it.code }
        )
        // Her para birimi listede bir kez yer alır; yeni eklenen unutulmaz.
        assertEquals(AppCurrency.entries.toSet(), AppCurrency.byUsage.toSet())
        assertEquals(AppCurrency.entries.size, AppCurrency.byUsage.size)
    }

    @Test
    fun `ilk acilista ulke SIM sonra sebeke sonra sistem bolgesinden tahmin edilir`() {
        assertEquals(AppCountry.GERMANY, AppCountry.firstLaunchGuess("de", "tr", "US"))
        assertEquals(AppCountry.TURKEY, AppCountry.firstLaunchGuess("", "tr", "US"))
        assertEquals(AppCountry.TURKEY, AppCountry.firstLaunchGuess(null, null, "TR"))
        // Desteklenmeyen SIM ülkesi atlanır.
        assertEquals(AppCountry.JAPAN, AppCountry.firstLaunchGuess("zz", null, "JP"))
        assertEquals(AppCountry.USA, AppCountry.firstLaunchGuess(null, "", null))
    }

    @Test
    fun `ilk secim listede en uste alinir kalani sirasini korur`() {
        val order = AppCurrency.pickerOrder(AppCurrency.TRY)
        assertEquals(AppCurrency.TRY, order.first())
        assertEquals(AppCurrency.byUsage.filter { it != AppCurrency.TRY }, order.drop(1))
        assertEquals(AppCurrency.byUsage, AppCurrency.pickerOrder(null))
        assertEquals(listOf(3, 1, 2), listOf(1, 2, 3).pinnedFirst(3))
        assertEquals(listOf(1, 2, 3), listOf(1, 2, 3).pinnedFirst(9))
        assertEquals(AppCountry.TURKEY, AppCountry.fromStorageOrNull(AppCountry.TURKEY.storageName))
        assertEquals(null, AppCountry.fromStorageOrNull("Narnia"))
    }

    @Test
    fun `her ulkenin bolge kodu tektir ve para birimi listededir`() {
        val regions = AppCountry.entries.map { it.locale.country }
        assertEquals(regions.size, regions.toSet().size)
        AppCountry.entries.forEach { country ->
            assertTrue(country.name, country.locale.country.length == 2)
            assertTrue(country.name, country.defaultCurrency in AppCurrency.byUsage)
            // Firestore kuralı ülke etiketini en çok 8 karakterle sınırlar.
            assertTrue(country.name, country.localeTag.length <= 8)
        }
    }

    @Test
    fun `yeni para birimlerinin ondalik basamagi`() {
        assertEquals(0, AppCurrency.IDR.fractionDigits)
        assertEquals(0, AppCurrency.CLP.fractionDigits)
        assertEquals(0, AppCurrency.COP.fractionDigits)
        assertEquals(2, AppCurrency.THB.fractionDigits)
    }
}
