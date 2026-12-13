package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test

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
