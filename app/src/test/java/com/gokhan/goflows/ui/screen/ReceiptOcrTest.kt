package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ReceiptOcrTest {

    private val analyzer = ReceiptTextAnalyzer(Locale.US)

    @Test
    fun `turkish receipt reaches exact match despite kdv trap`() {
        val receipt = """
            MİGROS MARKET
            Armut 20,00 TL
            Elma 55,00 TL
            Süt 60,00 TL
            TOPLAM KDV 6,34
            GENEL TOPLAM *135,00
        """.trimIndent()

        val result = analyzer.analyze(receipt)

        assertEquals("TRY", result.currencyCode)
        assertEquals(135.0, result.totalAmount ?: 0.0, 0.001)
        assertEquals(135.0, result.calculatedItemsSum, 0.001)
        assertEquals(6.34, result.taxAmount, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
        assertEquals(3, result.items.size)
        assertTrue(result.items.any { it.name.contains("Armut", ignoreCase = true) })
        assertEquals("Migros", result.merchantName)
    }

    @Test
    fun `german receipt applies deposit and trailing minus discount`() {
        val receipt = """
            ALDI SÜD
            Milch 1.250,50 €
            PFAND 0,25
            RABATT 5,00-
            ZU ZAHLEN 1.245,75 €
        """.trimIndent()

        val result = analyzer.analyze(receipt)

        assertEquals("EUR", result.currencyCode)
        assertEquals(1_245.75, result.totalAmount ?: 0.0, 0.001)
        assertEquals(5.00, result.discountAmount, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
        assertTrue(result.items.any { it.isDeposit && it.name.contains("PFAND", ignoreCase = true) })
    }

    @Test
    fun `french receipt supports space grouping and total ttc`() {
        val receipt = """
            CARREFOUR EXPRESS
            Lait 1 250,50 EUR
            TOTAL TTC 1 250,50 EUR
        """.trimIndent()

        val result = analyzer.analyze(receipt)

        assertEquals("EUR", result.currencyCode)
        assertEquals(1_250.50, result.totalAmount ?: 0.0, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
        assertEquals("CarrefourSA", result.merchantName)
    }

    @Test
    fun `african currencies use their own fraction digits`() {
        val xof = analyzer.analyze(
            """
                MARCHE CENTRAL
                Riz 15 000 FCFA
                TOTAL 15 000 FCFA
            """.trimIndent()
        )
        assertEquals("XOF", xof.currencyCode)
        assertEquals(15_000.0, xof.totalAmount ?: 0.0, 0.001)
        assertEquals(0, CurrencyInfoResolverTestHelper.fractionDigits("XOF"))

        val ngn = analyzer.analyze(
            """
                SHOPRITE
                Garri ₦4,500.00
                TOTAL ₦4,500.00
            """.trimIndent()
        )
        assertEquals("NGN", ngn.currencyCode)
        assertEquals(4_500.0, ngn.totalAmount ?: 0.0, 0.001)

        val kes = analyzer.analyze(
            """
                NAKUMATT
                Ugali KES 1,200
                TOTAL KES 1,200
            """.trimIndent()
        )
        assertEquals("KES", kes.currencyCode)
        assertEquals(1_200.0, kes.totalAmount ?: 0.0, 0.001)

        val zar = analyzer.analyze(
            """
                WOOLWORTHS
                Milk R 349.90
                TOTAL R 349.90
            """.trimIndent()
        )
        assertEquals("ZAR", zar.currencyCode)
        assertEquals(349.90, zar.totalAmount ?: 0.0, 0.001)

        val tnd = analyzer.analyze(
            """
                CARREFOUR TUNISIE
                Huile 4,500 TND
                TOTAL 4,500 TND
            """.trimIndent()
        )
        assertEquals("TND", tnd.currencyCode)
        assertEquals(4.500, tnd.totalAmount ?: 0.0, 0.001)
        assertEquals(3, CurrencyInfoResolverTestHelper.fractionDigits("TND"))
    }

    @Test
    fun `us receipt validates subtotal plus tax equals total`() {
        val receipt = """
            WALMART SUPERCENTER
            Milk $3.99
            Bread $2.49
            SUBTOTAL $6.48
            TAX $0.52
            TOTAL $7.00
        """.trimIndent()

        val result = analyzer.analyze(receipt)

        assertEquals("USD", result.currencyCode)
        assertEquals(6.48, result.calculatedItemsSum, 0.001)
        assertEquals(0.52, result.taxAmount, 0.001)
        assertEquals(7.00, result.totalAmount ?: 0.0, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
        assertEquals("Walmart", result.merchantName)
    }

    @Test
    fun `multiline product name merges with quantity row`() {
        val receipt = """
            MİGROS MARKET
            DANA KIYMA
            0,500 KG x 480,00  240,00
            GENEL TOPLAM 240,00
        """.trimIndent()

        val result = analyzer.analyze(receipt)

        assertEquals(1, result.items.size)
        val item = result.items.single()
        assertEquals("DANA KIYMA", item.name)
        assertEquals(240.00, item.amount, 0.001)
        assertEquals(0.500, item.quantity ?: 0.0, 0.001)
        assertEquals(480.00, item.unitPrice ?: 0.0, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
        assertEquals(240.00, result.totalAmount ?: 0.0, 0.001)
    }

    @Test
    fun `subset sum ignores an extra price-like line`() {
        val receipt = """
            MİGROS MARKET
            Ekmek 10,00 TL
            Süt 20,00 TL
            Kalem 999,00 TL
            TOPLAM 30,00 TL
        """.trimIndent()

        val result = analyzer.analyze(receipt)

        assertEquals(30.00, result.totalAmount ?: 0.0, 0.001)
        assertEquals(ValidationStatus.TOTAL_FOUND_PARTIAL_ITEMS, result.validationStatus)
    }

    @Test
    fun `ocr character confusion is repaired before final validation`() {
        val receipt = """
            MİGROS MARKET
            Ekmek 1O,00 TL
            Süt 20,00 TL
            TOPLAM 30,00 TL
        """.trimIndent()

        val result = analyzer.analyze(receipt)

        assertEquals(30.00, result.totalAmount ?: 0.0, 0.001)
        assertEquals(30.00, result.calculatedItemsSum, 0.001)
        assertEquals(ValidationStatus.EXACT_MATCH, result.validationStatus)
    }

    @Test
    fun `currency fallback follows the active locale`() {
        val result = ReceiptTextAnalyzer(Locale.forLanguageTag("tr-TR")).analyze("MİGROS MARKET\nTOPLAM 120,00")

        assertEquals("TRY", result.currencyCode)
        assertNotNull(result.totalAmount)
        assertEquals(120.00, result.totalAmount ?: 0.0, 0.001)
    }
}

private object CurrencyInfoResolverTestHelper {
    fun fractionDigits(code: String): Int =
        java.util.Currency.getInstance(code).defaultFractionDigits
}
