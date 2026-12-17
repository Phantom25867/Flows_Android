package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/**
 * Türk zincir market fişlerinde mağaza adı, zincir kimliği ve toplamın doğru okunması.
 * Örnekler ÖKC fişlerinin satır düzenini taklit eder ("*" önekli tutarlar, TOPKDV, NAKİT/PARA ÜSTÜ,
 * etiket ve tutarın ayrı satırlara düştüğü OCR çıktısı).
 */
class ReceiptOcrTurkishChainsTest {

    private val analyzer = ReceiptTextAnalyzer(Locale.forLanguageTag("tr-TR"))

    private fun scan(text: String) = analyzer.analyze(text.trimIndent())

    @Test
    fun `BIM fisi adres satirindaki CAD kisaltmasi para birimi sayilmaz`() {
        val result = scan(
            """
            BİM BİRLEŞİK MAĞAZALAR A.Ş.
            ABDURRAHMANGAZİ MAH. EBUZER CAD. NO:10
            SANCAKTEPE/İSTANBUL
            TARİH: 17.12.2026 SAAT: 14:32
            SÜT 1 LT %01 *32,50
            EKMEK %01 *10,00
            YUMURTA 10LU %01 *31,50
            TOPKDV *0,74
            TOPLAM *74,00
            NAKİT *100,00
            PARA ÜSTÜ *26,00
            """
        )
        assertEquals("BİM Market", result.merchantName)
        assertEquals("bim", result.chainId)
        assertEquals("TRY", result.currencyCode)
        assertEquals(74.0, result.totalAmount!!, 0.001)
        assertEquals(listOf("SÜT 1 LT", "EKMEK", "YUMURTA 10LU"), result.items.map { it.priceLabel })
    }

    @Test
    fun `SOK fisinde TOP kisaltmasi toplamdir ve KART satiri urun sayilmaz`() {
        val result = scan(
            """
            ŞOK MARKETLER TİC. A.Ş.
            FİŞ NO:12 17.12.2026
            PEYNİR %10 *145,00
            ZEYTİN %10 *98,50
            TOP *243,50
            KDV %10 *22,14
            KART *243,50
            """
        )
        assertEquals("Şok Market", result.merchantName)
        assertEquals("sok", result.chainId)
        assertEquals(243.5, result.totalAmount!!, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
        // "PEYNİR"deki R güney Afrika randı sanılıp silinmemeli.
        assertEquals(listOf("PEYNİR", "ZEYTİN"), result.items.map { it.name })
    }

    @Test
    fun `Migros fisinde karsilama satiri magaza adi olmaz, binlik ayrac ve indirim dogru`() {
        val result = scan(
            """
            HOŞGELDİNİZ
            MİGROS TİCARET A.Ş.
            DANA KIYMA 1,000 KG *629,90
            ZEYTİNYAĞI 2L *1.049,00
            ARA TOPLAM *1.678,90
            İNDİRİM -50,00
            TOPKDV *161,23
            TOPLAM *1.628,90
            MONEY KART PUAN 16,29
            KREDİ KARTI *1.628,90
            """
        )
        assertEquals("Migros", result.merchantName)
        assertEquals("migros", result.chainId)
        assertEquals(1628.9, result.totalAmount!!, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
        assertEquals(2, result.items.size)
    }

    @Test
    fun `A101 adi rakamli olsa da bulunur, POS slibi urun sayilmaz`() {
        val result = scan(
            """
            A101
            ELMA *56,90
            TOPLAM *56,90
            KREDI KARTI *56,90
            ------ POS ------
            SATIS TUTARI 56,90 TL
            ONAY KODU 123456
            """
        )
        assertEquals("A101", result.merchantName)
        assertEquals("a101", result.chainId)
        assertEquals(56.9, result.totalAmount!!, 0.001)
        assertEquals(listOf("ELMA"), result.items.map { it.name })
    }

    @Test
    fun `etiket ve tutar ayri satirlarda olunca toplam bulunur`() {
        val result = scan(
            """
            A101 YENİ MAĞAZACILIK A.Ş.
            DETERJAN 4KG
            *189,90
            TOPKDV
            *31,65
            TOPLAM
            *189,90
            KREDİ KARTI
            *189,90
            """
        )
        assertEquals("a101", result.chainId)
        assertEquals(189.9, result.totalAmount!!, 0.001)
    }

    @Test
    fun `CarrefourSA genel toplam ve web adresinden zincir`() {
        val result = scan(
            """
            CARREFOURSA
            ÇAY 1000 GR *215,00
            ŞEKER 5 KG *199,95
            TOPLAM KDV *41,49
            GENEL TOPLAM *414,95
            BANKA KARTI 414,95
            """
        )
        assertEquals("CarrefourSA", result.merchantName)
        assertEquals("carrefoursa", result.chainId)
        assertEquals(414.95, result.totalAmount!!, 0.001)

        val footer = scan("HOŞGELDİNİZ\nEKMEK *10,00\nTOPLAM *10,00\nwww.a101.com.tr")
        assertEquals("a101", footer.chainId)
    }

    @Test
    fun `bilinmeyen dukkan adi Turkce harflerle temizlenir, zincir yok`() {
        val result = scan(
            """
            ÖZKAN ŞARKÜTERİ GIDA LTD. ŞTİ.
            KADIKÖY/İSTANBUL
            SUCUK 500 GR *310,00
            TOPLAM *310,00
            NAKİT *310,00
            """
        )
        assertEquals("Özkan Şarküteri Gıda", result.merchantName)
        assertNull(result.chainId)
        assertEquals(310.0, result.totalAmount!!, 0.001)
        assertEquals("SUCUK 500 GR", result.items.single().priceLabel)
    }

    @Test
    fun `genel toplam alt satirda, nakit ve para ustu toplam sayilmaz`() {
        val result = scan(
            """
            HAKMAR
            GENEL TOPLAM
            *1.234,50
            NAKİT
            *1.300,00
            PARA ÜSTÜ
            *65,50
            """
        )
        assertEquals("hakmar", result.chainId)
        assertEquals(1234.5, result.totalAmount!!, 0.001)
    }

    @Test
    fun `fiyat listesi adi miktar ve boyu korur`() {
        assertEquals("YUMURTA 10LU", priceListName("YUMURTA 10LU %01 *31,50"))
        assertEquals("DOMATES", priceListName("DOMATES 1,250 KG X 39,90 *49,88"))
        assertEquals("SU 5 LT", priceListName("SU 5 LT 45,00 TL"))
        assertEquals("ZEYTİNYAĞI 2L", priceListName("ZEYTİNYAĞI 2L *1.049,00"))
    }
}
