package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Uygulamanın desteklediği dillerdeki fişler: toplam satırı doğru seçilmeli,
 * ara toplam / KDV satırları toplam sayılmamalı.
 */
class ReceiptOcrMultilingualTest {

    @Test
    fun `japonca fiste 合計 secilir 小計 ve 消費税 atlanir`() {
        val receipt = """
            イオン 幕張店
            小計 ¥1,000
            消費税 ¥100
            合計 ¥1,100
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals(1100.0, result.amount!!, 0.001)
        assertEquals("JPY", result.currencyCode)
    }

    @Test
    fun `japonca 合計金額 bitisik yazimda da bulunur`() {
        val result = parseReceiptText("ローソン\n小計 500円\n合計金額 540円")

        assertEquals(540.0, result.amount!!, 0.001)
        assertEquals("JPY", result.currencyCode)
    }

    @Test
    fun `korece fiste 합계 secilir 소계 ve 부가세 atlanir`() {
        val receipt = """
            이마트 성수점
            소계 10,000원
            부가세 1,000원
            합계 11,000원
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals(11000.0, result.amount!!, 0.001)
        assertEquals("KRW", result.currencyCode)
    }

    @Test
    fun `lehce fiste SUMA secilir PTU atlanir`() {
        val receipt = """
            BIEDRONKA
            PTU A 23% 8,60
            SUMA PLN 45,99
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals(45.99, result.amount!!, 0.001)
        assertEquals("PLN", result.currencyCode)
    }

    @Test
    fun `italyanca fiste TOTALE secilir SUBTOTALE ve IVA atlanir`() {
        val receipt = """
            ESSELUNGA
            SUBTOTALE 19,27
            IVA 4,23
            TOTALE COMPLESSIVO 23,50 EUR
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals(23.5, result.amount!!, 0.001)
    }

    @Test
    fun `portekizce fiste VALOR TOTAL secilir`() {
        val receipt = """
            PÃO DE AÇÚCAR
            DESCONTO 2,00
            VALOR TOTAL R$ 87,40
        """.trimIndent()

        val result = parseReceiptText(receipt)

        assertEquals(87.4, result.amount!!, 0.001)
        assertEquals("BRL", result.currencyCode)
    }

    private val brazil = ReceiptTextAnalyzer(Locale.forLanguageTag("pt-BR"))
    private val poland = ReceiptTextAnalyzer(Locale.forLanguageTag("pl-PL"))
    private val italy = ReceiptTextAnalyzer(Locale.forLanguageTag("it-IT"))

    @Test
    fun `italya documento commerciale fisinde contante ve resto toplam sayilmaz`() {
        val receipt = """
            ESSELUNGA S.P.A.
            PARTITA IVA 01255720169
            DOCUMENTO COMMERCIALE
            DESCRIZIONE IVA PREZZO(€)
            LATTE INTERO 4,00% 1,29
            PANE 4,00% 2,50
            DETERSIVO 22,00% 5,99
            TOTALE COMPLESSIVO 9,78
            DI CUI IVA 1,23
            PAGAMENTO CONTANTE 20,00
            RESTO 10,22
            IMPORTO PAGATO 9,78
        """.trimIndent()

        val result = italy.analyze(receipt)

        assertEquals(9.78, result.amount!!, 0.001)
        assertEquals("EUR", result.currencyCode)
        assertEquals(1.23, result.taxAmount, 0.001)
        assertEquals(PaymentMethod.CASH, result.paymentMethod)
        assertEquals("Esselunga", result.merchantName)
        assertEquals(listOf(1.29, 2.5, 5.99), result.items.map { it.amount })
    }

    @Test
    fun `italya fisinde bancomat banka karti ve noktali binlik okunur`() {
        val receipt = """
            CONAD SUPERSTORE
            TELEVISORE 1.234,56
            TOTALE COMPLESSIVO 1.234,56
            PAGAMENTO ELETTRONICO 1.234,56
            BANCOMAT
        """.trimIndent()

        val result = italy.analyze(receipt)

        assertEquals(1234.56, result.amount!!, 0.001)
        assertEquals(PaymentMethod.DEBIT_CARD, result.paymentMethod)
        assertEquals("Conad", result.merchantName)
        assertEquals(listOf(1234.56), result.items.map { it.amount })
    }

    @Test
    fun `carta igienica urun olarak kalir ve srl sirket eki atilir`() {
        val receipt = """
            ALIMENTARI ROSSI SRL
            CARTA IGIENICA 3,49
            ACQUA 0,99
            TOTALE 4,48
        """.trimIndent()

        val result = italy.analyze(receipt)

        assertEquals(4.48, result.amount!!, 0.001)
        assertEquals(listOf(3.49, 0.99), result.items.map { it.amount })
        assertEquals("Alimentari Rossi", result.merchantName)
    }

    @Test
    fun `turkiye disindaki carrefour fisi CarrefourSA olarak adlandirilmaz`() {
        assertEquals("Carrefour", italy.analyze("CARREFOUR MARKET\nACQUA 0,99\nTOTALE 0,99").merchantName)
        assertEquals(
            "CarrefourSA",
            ReceiptTextAnalyzer(Locale.forLanguageTag("tr-TR")).analyze("CARREFOURSA\nEKMEK 15,00\nTOPLAM 15,00").merchantName
        )
    }


    @Test
    fun `brezilya nfce fisinde Lei 12741 RON sanilmaz ve odenecek tutar secilir`() {
        val receipt = """
            MERCADINHO SAO JOSE LTDA
            CNPJ: 12.345.678/0001-90 IE: 123456789
            R. AUGUSTA, 1500 - SAO PAULO - SP
            001 ARROZ 5KG 24,90
            002 OLEO SOJA 900ML 7,99
            003 CARNE MOIDA 1KG 39,90
            Qtde. total de itens 3
            Valor total R$ 72,79
            Descontos R$ 2,79
            Valor a Pagar R$ 70,00
            FORMA PAGAMENTO VALOR PAGO
            Dinheiro 100,00
            Troco R$ 30,00
            Tributos Totais Incidentes (Lei Federal 12.741/2012) R$ 15,30
        """.trimIndent()

        val result = brazil.analyze(receipt)

        assertEquals(70.0, result.amount!!, 0.001)
        assertEquals("BRL", result.currencyCode)
        assertTrue(result.currencyDetected)
        assertEquals(PaymentMethod.CASH, result.paymentMethod)
        assertEquals(listOf(24.9, 7.99, 39.9), result.items.map { it.amount })
    }

    @Test
    fun `brezilya fisinde CNPJ tutar sayilmaz ve R adres kisaltmasi ZAR olmaz`() {
        val receipt = """
            LOJA DO ZE
            CNPJ 12.345.678/0001-90
            R. DAS FLORES 12
            CAMISETA 49,90
            BERMUDA 79,90
            Lei 12.741/2012
        """.trimIndent()

        val result = brazil.analyze(receipt)

        assertEquals(129.8, result.amount!!, 0.001)
        assertEquals("BRL", result.currencyCode)
        assertFalse(result.currencyDetected)
    }

    @Test
    fun `polonya paragonunda SUMA PLN secilir PTU ve reszta atlanir`() {
        val receipt = """
            BIEDRONKA
            NIP 779-10-11-327
            PARAGON FISKALNY
            Chleb 1 x 4,99 4,99 C
            Mleko 2 x 3,49 6,98 C
            Piwo 1 x 5,99 5,99 A
            SPRZEDAŻ OPODATKOWANA A 5,99
            PTU A 23% 1,12
            SPRZEDAŻ OPODATKOWANA C 11,97
            PTU C 5% 0,57
            SUMA PTU 1,69
            SUMA PLN 17,96
            Gotówka 50,00
            Reszta 32,04
        """.trimIndent()

        val result = poland.analyze(receipt)

        assertEquals(17.96, result.amount!!, 0.001)
        assertEquals("PLN", result.currencyCode)
        assertEquals(1.69, result.taxAmount, 0.001)
        assertEquals(PaymentMethod.CASH, result.paymentMethod)
        assertEquals(listOf(4.99, 6.98, 5.99), result.items.map { it.amount })
    }

    @Test
    fun `polonya paragonunda bosluklu binlik ve DO ZAPLATY okunur`() {
        val result = poland.analyze("LIDL\nMasło 7,49 C\nSer 1 234,50 C\nDO ZAPŁATY 1 241,99 zł\nKarta 1 241,99")

        assertEquals(1241.99, result.amount!!, 0.001)
        assertEquals("PLN", result.currencyCode)
    }

    @Test
    fun `abd fisindeki TRY ve ALL kelimeleri para birimi sayilmaz`() {
        val result = ReceiptTextAnalyzer(Locale.US).analyze(
            "BURGER PLACE\nCHEESEBURGER 8.99\nFRIES 3.49\nTOTAL 12.48\nTRY OUR APP AND SAVE ON ALL ORDERS"
        )

        assertEquals(12.48, result.amount!!, 0.001)
        assertEquals("USD", result.currencyCode)
        assertFalse(result.currencyDetected)
    }

    @Test
    fun `tutara bitisik LEI ve TRY hala taninir`() {
        assertEquals("RON", ReceiptTextAnalyzer(Locale.US).analyze("MEGA IMAGE\nPAINE 4,50\nTOTAL LEI 4,50").currencyCode)
        assertEquals("TRY", ReceiptTextAnalyzer(Locale.US).analyze("MIGROS\nEKMEK 15,00\nTOPLAM TRY 15,00").currencyCode)
    }

    @Test
    fun `yazi sistemi once arayuz dilinden secilir`() {
        assertEquals(ReceiptScript.JAPANESE, ReceiptScript.choose("ja", "US"))
        assertEquals(ReceiptScript.KOREAN, ReceiptScript.choose("ko", "TR"))
        assertEquals(ReceiptScript.CHINESE, ReceiptScript.choose("zh-TW", null))
    }

    @Test
    fun `yazi sistemi ulke ve para biriminden de secilir`() {
        assertEquals(ReceiptScript.JAPANESE, ReceiptScript.choose("tr", "JP"))
        assertEquals(ReceiptScript.KOREAN, ReceiptScript.choose("en", "US", "KRW"))
        assertEquals(ReceiptScript.CHINESE, ReceiptScript.choose("en", "HK"))
        assertEquals(ReceiptScript.LATIN, ReceiptScript.choose("de", "DE", "EUR"))
        assertEquals(ReceiptScript.LATIN, ReceiptScript.choose(null, null))
    }
}
