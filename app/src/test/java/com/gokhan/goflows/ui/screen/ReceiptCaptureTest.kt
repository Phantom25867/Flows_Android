package com.gokhan.goflows.ui.screen

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptCaptureTest {
    private val file = File("receipt.jpg")

    private fun scan(
        merchant: String = "MIGROS",
        currency: String = "EUR",
        category: TransactionCategory = TransactionCategory.DINING,
        currencyDetected: Boolean = true,
        merchantDetected: Boolean = true,
        paymentMethodDetected: Boolean = true,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        subCategoryId: String? = null,
        purchaseDate: java.time.LocalDate? = null
    ) = ReceiptScanResult(
        merchantName = merchant,
        currencyCode = currency,
        currencySymbol = "€",
        items = emptyList(),
        totalAmount = 12.5,
        calculatedItemsSum = 0.0,
        taxAmount = 0.0,
        discountAmount = 0.0,
        validationStatus = ValidationStatus.values().first(),
        suggestedCategory = category,
        suggestedSubCategoryId = subCategoryId,
        paymentMethod = paymentMethod,
        purchaseDate = purchaseDate,
        currencyDetected = currencyDetected,
        merchantDetected = merchantDetected,
        paymentMethodDetected = paymentMethodDetected
    )

    @Test
    fun detectedFieldsAreCarried() {
        val c = receiptCaptureOf(file, scan(), "12,50")
        assertEquals("MIGROS", c.merchant)
        assertEquals("EUR", c.currencyCode)
        assertEquals(TransactionCategory.DINING, c.category)
        assertEquals(PaymentMethod.CASH, c.paymentMethod)
        assertEquals("12,50", c.totalText)
    }

    @Test
    fun guessedFieldsAreLeftEmpty() {
        val c = receiptCaptureOf(
            file,
            scan(
                category = TransactionCategory.GENERAL,
                currencyDetected = false,
                merchantDetected = false,
                paymentMethodDetected = false
            ),
            null
        )
        assertNull(c.merchant)
        assertNull(c.currencyCode)
        assertNull(c.category)
        assertNull(c.paymentMethod)
    }

    @Test
    fun unsupportedCurrencyIsDropped() {
        // "TOP" gibi fişte sık geçen bir kelime para birimi sanılmamalı.
        assertNull(receiptCaptureOf(file, scan(currency = "TOP"), null).currencyCode)
    }

    @Test
    fun noScanKeepsOnlyPhotoAndTotal() {
        val c = receiptCaptureOf(file, null, "5")
        assertNull(c.merchant)
        assertEquals("5", c.totalText)
    }

    @Test
    fun subCategoryAndDateAreCarried() {
        val c = receiptCaptureOf(
            file,
            scan(subCategoryId = "exp_dining_groceries", purchaseDate = java.time.LocalDate.of(2026, 12, 20)),
            null
        )
        assertEquals("exp_dining_groceries", c.subCategoryId)
        assertEquals(java.time.LocalDate.of(2026, 12, 20), c.purchaseDate)
    }

    @Test
    fun subCategoryOfAnotherCategoryIsDropped() {
        // Alt kategori kendi kategorisine ait değilse taşınmaz (yanlış eşleşme düzenleyiciyi bozmasın).
        assertNull(receiptCaptureOf(file, scan(subCategoryId = "exp_health_pharmacy_medicine"), null).subCategoryId)
        assertNull(receiptCaptureOf(file, scan(category = TransactionCategory.GENERAL, subCategoryId = "exp_general_uncategorized"), null).subCategoryId)
    }
}
