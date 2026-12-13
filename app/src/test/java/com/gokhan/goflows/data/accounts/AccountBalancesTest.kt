package com.gokhan.goflows.data.accounts

import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountBalancesTest {
    // 1 USD = 35 TRY = 0,9 EUR
    private val rates = ExchangeRates("USD", mapOf("TRY" to 35.0, "EUR" to 0.9), 0L)

    private val tl = AccountInfo("default", "TRY", 1_000.0)
    private val eur = AccountInfo("eur", "EUR", 0.0)

    @Test
    fun `gelir ve gider acilis bakiyesine eklenir`() {
        val balances = AccountBalances.compute(
            listOf(tl),
            listOf(
                AccountMovement("default", TransactionType.INCOME, 500.0, "TRY"),
                AccountMovement("default", TransactionType.EXPENSE, 200.0, "TRY")
            ),
            rates
        )
        assertEquals(1_300.0, balances.getValue("default").balance, 0.001)
        assertFalse(balances.getValue("default").approximate)
    }

    @Test
    fun `doviz alimi transferi iki hesabi da gunceller ve gider sayilmaz`() {
        val balances = AccountBalances.compute(
            listOf(tl, eur),
            listOf(AccountMovement("default", TransactionType.TRANSFER, 700.0, "TRY", "eur", 18.0)),
            rates
        )
        assertEquals(300.0, balances.getValue("default").balance, 0.001)
        assertEquals(18.0, balances.getValue("eur").balance, 0.001)
    }

    @Test
    fun `hesap birimi disindaki harcama kurla cevrilir`() {
        // TL hesabından 10 USD harcama = 350 TL
        val balances = AccountBalances.compute(
            listOf(tl),
            listOf(AccountMovement("default", TransactionType.EXPENSE, 10.0, "USD")),
            rates
        )
        assertEquals(650.0, balances.getValue("default").balance, 0.001)
    }

    @Test
    fun `kur yoksa bakiye tahmini isaretlenir`() {
        val balances = AccountBalances.compute(
            listOf(tl),
            listOf(AccountMovement("default", TransactionType.EXPENSE, 10.0, "USD")),
            null
        )
        assertTrue(balances.getValue("default").approximate)
    }

    @Test
    fun `hedef tutari olmayan transfer kurla hesaplanir`() {
        val balances = AccountBalances.compute(
            listOf(tl, eur),
            listOf(AccountMovement("default", TransactionType.TRANSFER, 350.0, "TRY", "eur", null)),
            rates
        )
        assertEquals(9.0, balances.getValue("eur").balance, 0.001)
    }

    @Test
    fun `bilinmeyen hesaba ait kayit yok sayilir`() {
        val balances = AccountBalances.compute(
            listOf(tl),
            listOf(AccountMovement("silinmis", TransactionType.INCOME, 99.0, "TRY")),
            rates
        )
        assertEquals(1_000.0, balances.getValue("default").balance, 0.001)
    }

    @Test
    fun `toplam ana para birimine cevrilir`() {
        val accounts = listOf(tl, AccountInfo("eur", "EUR", 90.0))
        val balances = AccountBalances.compute(accounts, emptyList(), rates)
        val (total, approximate) = AccountBalances.total(accounts, balances, "TRY", rates)
        // 1.000 TL + 90 € (= 100 USD = 3.500 TL)
        assertEquals(4_500.0, total, 0.001)
        assertFalse(approximate)
    }

    @Test
    fun `transfer tutari onerisi hedef birime yuvarlanir`() {
        assertEquals(28.57, AccountBalances.suggestTransferAmount(1_111.0, "TRY", "EUR", rates)!!, 0.0001)
        assertEquals(100.0, AccountBalances.suggestTransferAmount(100.0, "TRY", "TRY", null)!!, 0.0)
        assertNull(AccountBalances.suggestTransferAmount(100.0, "TRY", "EUR", null))
    }
}
