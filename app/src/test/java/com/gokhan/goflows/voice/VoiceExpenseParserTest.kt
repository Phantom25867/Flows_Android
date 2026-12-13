package com.gokhan.goflows.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceExpenseParserTest {

    @Test
    fun `turkce market cumlesi`() {
        val r = VoiceExpenseParser.parse("150 lira market alışverişi", "tr-TR")
        assertEquals("150", r.amountText)
        assertEquals("exp_dining_groceries", r.subCategoryId)
        assertEquals("exp_dining", r.categoryId)
    }

    @Test
    fun `marka adi basliga yazilir`() {
        val r = VoiceExpenseParser.parse("Migros'ta 320 lira", "tr-TR")
        assertEquals("exp_dining_groceries", r.subCategoryId)
        assertEquals("Migros", r.title)
    }

    @Test
    fun `kisa kelime baska kelimenin icinde eslesmez`() {
        // "su" (Türkçe su faturası) "sushi" içinde eşleşmemeli.
        val r = VoiceExpenseParser.parse("sushi 400", "tr-TR")
        assertNull(r.subCategoryId)
    }

    @Test
    fun `ingilizce kahve`() {
        val r = VoiceExpenseParser.parse("spent 4.50 on coffee", "en-US")
        assertEquals("4.50", r.amountText)
        assertEquals("exp_dining_cafes", r.subCategoryId)
        assertEquals("Coffee", r.title)
    }

    @Test
    fun `almanca tanken`() {
        val r = VoiceExpenseParser.parse("60 Euro tanken", "de-DE")
        assertEquals("exp_transport_fuel_ev_charging", r.subCategoryId)
    }

    @Test
    fun `fransizca loyer`() {
        val r = VoiceExpenseParser.parse("loyer 850 euros", "fr-FR")
        assertEquals("exp_housing_rent_mortgage", r.subCategoryId)
    }

    @Test
    fun `lehce apteka`() {
        val r = VoiceExpenseParser.parse("apteka 35 złotych", "pl-PL")
        assertEquals("exp_health_pharmacy_medicine", r.subCategoryId)
    }

    @Test
    fun `japonca bosluksuz cumle`() {
        val r = VoiceExpenseParser.parse("コーヒー500円", "ja-JP")
        assertEquals("500", r.amountText)
        assertEquals("exp_dining_cafes", r.subCategoryId)
    }

    @Test
    fun `korece taksi`() {
        val r = VoiceExpenseParser.parse("택시 12000원", "ko-KR")
        assertEquals("exp_transport_taxi_rideshare", r.subCategoryId)
    }

    @Test
    fun `baska dilin anahtar kelimesi karismaz`() {
        // "gas" İngilizcede yakıttır; Almancada ısınma faturasıdır.
        assertEquals("exp_transport_fuel_ev_charging", VoiceExpenseParser.parse("gas 40", "en-US").subCategoryId)
        assertEquals("exp_housing_gas_heating", VoiceExpenseParser.parse("Gas 40 Euro", "de-DE").subCategoryId)
    }
}
