package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Fiş OCR metin ayrıştırıcısının birim testleri.
 *
 * Özellikle "yanlış tutar" şikâyetini hedefler: alt toplam / KDV satırlarının
 * gerçek toplam sayılmaması ve Türkçe binlik ayracının ("1.234,56") doğru çözülmesi.
 */
class ReceiptOcrParseTest {

    @Test
    fun `genel toplam ara toplam ve kdv satirlarini ezer`() {
        val receipt = """
            MİGROS MARKET
            ARA TOPLAM 400,00
            KDV %20 80,00
            GENEL TOPLAM 480,00
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals(480.0, result.amount!!, 0.001)
    }

    @Test
    fun `turkce binlik ayraci dogru cozulur`() {
        val result = parseReceiptText("MİGROS MARKET\nTOPLAM 1.234,56 TL")

        assertEquals(1234.56, result.amount!!, 0.001)
    }

    @Test
    fun `nokta ile yazilmis ondalik korunur`() {
        val result = parseReceiptText("MİGROS MARKET\nTOPLAM 1234.56")

        assertEquals(1234.56, result.amount!!, 0.001)
    }

    @Test
    fun `tutar bulunamazsa null doner`() {
        val result = parseReceiptText("MİGROS MARKET\nATATÜRK CD. NO 12")

        assertNull(result.amount)
    }

    @Test
    fun `magaza adi basliktan okunur`() {
        val receipt = """
            MİGROS MARKET
            ATATÜRK CD. NO 12 İSTANBUL
            FİŞ NO: 00123
            TOPLAM 250,00
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals("Migros", result.title)
    }

    @Test
    fun `akaryakit fişi kategori olarak tespit edilir`() {
        val result = parseReceiptText("OPET PETROL İSTASYONU\nBENZİN 500,00\nTOPLAM 500,00")

        assertEquals(TransactionCategory.TRANSPORT, result.category)
    }

    @Test
    fun `market fişi kategori olarak tespit edilir`() {
        val result = parseReceiptText("MİGROS MARKET\nGIDA ÜRÜNLERİ\nTOPLAM 300,00")

        assertEquals(TransactionCategory.DINING, result.category)
    }

    @Test
    fun `fatura uzerindeki fis kelimesi kategoriyi faturalara cevirmez`() {
        val result = parseReceiptText("MİGROS MARKET\nFİŞ/FATURA\nTOPLAM 120,00")

        assertEquals(TransactionCategory.DINING, result.category)
    }

    @Test
    fun `gercek fis orneginde toplam dogru okunur`() {
        val receipt = """
            SÜPERMARKET
            TARİH : 01/02/2024
            SAAT : 20:51:41
            FİŞ NO : 0259
            OZMO FUN FIGURLU 23G %01 *13,50
            7-24 NAMET DANA MACA %01 *27,90
            OZMO FUN FIGURLU 23G %01 *13,50
            TADPI PILIC BAGET KG %01 *102,27
            FINISH QUANTUM OZEL %20 *259,00
            25TLFINISH110TL *149,00-
            FINISH QUANTUM OZEL %20 *259,00
            25TLFINISH110TL *149,00-
            ARKO DEGERLI YAGLAR %20 104,50
            25TLFARK050TL *54,50-
            ALISVERIS POSETI 43 %20 *0,25
            TOPKDV *46,60
            TOPLAM *427,42
        """.trimIndent()

        val result = parseReceiptText(receipt)
        assertEquals(427.42, result.amount!!, 0.001)
    }

    @Test
    fun `global english walmart receipt parsed successfully`() {
        val receipt = """
            WALMART SUPERCENTER
            STORE #1234
            DATE 05/12/2024
            MILK $3.99
            BREAD $2.49
            SUBTOTAL $6.48
            TAX $0.52
            TOTAL $7.00
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals("Walmart", result.title)
        assertEquals(7.00, result.amount!!, 0.001)
        assertEquals(TransactionCategory.DINING, result.category)
    }

    @Test
    fun `a101 receipt with TOPLM typo and A1o1 title parsed successfully`() {
        val receipt = """
            A1o1 weni MAGAZACILIK A.S.
            4 X 42,50 SEKER KUP 1000G %1 *170,00
            6 X 32,75 SEKER KUP 1000G %1 *196,50
            7 X 147,50 CAY TIRYAKI 1000G %1 *1.032,50
            ARA TOPLAM *1.399,00
            TOPKDV *13,85
            TOPLM *1.399,00
            KREDİ KARTI *1.399,00
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals("A101", result.title)
        assertEquals(1399.00, result.amount!!, 0.001)
        assertEquals(TransactionCategory.DINING, result.category)
    }

    @Test
    fun `global german aldi receipt parsed successfully`() {
        val receipt = """
            ALDI SÜD
            DATUM: 12.05.2024
            MWST 19% 2.39 EUR
            ZWISCHENSUMME 12.61
            GESAMTBETRAG 15,00 EUR
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals("Aldi", result.title)
        assertEquals(15.00, result.amount!!, 0.001)
    }

    @Test
    fun `global french carrefour receipt parsed successfully`() {
        val receipt = """
            CARREFOUR EXPRESS
            TVA 20% 3.33 EUR
            MONTANT TOTAL 20,00 €
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals("CarrefourSA", result.title)
        assertEquals(20.00, result.amount!!, 0.001)
    }
}
