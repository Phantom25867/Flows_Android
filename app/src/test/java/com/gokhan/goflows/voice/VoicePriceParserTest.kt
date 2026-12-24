package com.gokhan.goflows.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoicePriceParserTest {

    @Test
    fun `spec ornegi virgullu`() {
        val r = parseVoicePriceItem("Migros, süt, 70 TL", "tr-TR")!!
        assertEquals("Migros", r.storeName)
        assertEquals("migros", r.chainId)
        assertEquals("Süt", r.productName)
        assertEquals(70.0, r.price, 0.0)
        assertEquals("TRY", r.currencyCode)
    }

    @Test
    fun `spec ornegi cumle`() {
        val r = parseVoicePriceItem("Migros'tan süt aldım 70 lira", "tr-TR")!!
        assertEquals("Migros", r.storeName)
        assertEquals("migros", r.chainId)
        assertEquals("Süt", r.productName)
        assertEquals(70.0, r.price, 0.0)
    }

    @Test
    fun `urun yoksa null`() {
        assertNull(parseVoicePriceItem("70 TL market", "tr-TR"))
        assertNull(parseVoicePriceItem("Migros 70 TL", "tr-TR"))
    }

    @Test
    fun `market yoksa null`() {
        assertNull(parseVoicePriceItem("süt 70 TL", "tr-TR"))
    }

    @Test
    fun `tutar yoksa null`() {
        assertNull(parseVoicePriceItem("Migros, süt", "tr-TR"))
        assertNull(parseVoicePriceItem("", "tr-TR"))
    }

    @Test
    fun `bilinmeyen market virgulle ayrilmis ilk parca`() {
        val r = parseVoicePriceItem("köşe bakkal, ekmek, 10 lira", "tr-TR")!!
        assertEquals("Köşe Bakkal", r.storeName)
        assertNull(r.chainId)
        assertEquals("Ekmek", r.productName)
        assertEquals(10.0, r.price, 0.0)
    }

    @Test
    fun `kurus ve miktar urun adinda kalir`() {
        val r = parseVoicePriceItem("BİM'den 2 litre süt 45,50 TL", "tr-TR")!!
        assertEquals("bim", r.chainId)
        assertEquals("BİM", r.storeName)
        assertEquals("2 Litre Süt", r.productName)
        assertEquals(45.5, r.price, 0.0)
    }

    @Test
    fun `zincirin market kelimesi urun adina girmez`() {
        val r = parseVoicePriceItem("Şok Market'ten yumurta 95 lira", "tr-TR")!!
        assertEquals("sok", r.chainId)
        assertEquals("Yumurta", r.productName)
    }

    @Test
    fun `tam genislikli ve rakamli bin tutar urun adina karismaz`() {
        // Tutar aralıkları hazırlanmış metne göredir; ürün adı o metinden çıkarılır.
        val r = parseVoicePriceItem("Migros, süt, ７０ TL", "tr-TR")!!
        assertEquals(70.0, r.price, 0.0)
        assertEquals("Süt", r.productName)
        val big = parseVoicePriceItem("Migros, televizyon, 2 bin 500 lira", "tr-TR")!!
        assertEquals(2500.0, big.price, 0.0)
        assertEquals("Televizyon", big.productName)
    }

    @Test
    fun `ingilizce`() {
        val r = parseVoicePriceItem("Lidl, bread, 2.49 euros", "en-US")!!
        assertEquals("lidl", r.chainId)
        assertEquals("Bread", r.productName)
        assertEquals(2.49, r.price, 0.0)
        assertEquals("EUR", r.currencyCode)
    }
}
