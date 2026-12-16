package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class MoneyInputTest {

    private val tr = Locale.forLanguageTag("tr-TR")
    private val us = Locale.US

    private fun parseTr(raw: String, allowZero: Boolean = false) = parseMoneyInput(raw, allowZero, tr)
    private fun parseUs(raw: String, allowZero: Boolean = false) = parseMoneyInput(raw, allowZero, us)

    private val br = Locale.forLanguageTag("pt-BR")
    private val pl = Locale.forLanguageTag("pl-PL")
    private val uk = Locale.forLanguageTag("en-GB")

    @Test
    fun `turkish thousand separator is not read as decimal`() {
        assertEquals(1500.0, parseTr("1.500")!!, 0.0)
        assertEquals(12345.0, parseTr("12.345")!!, 0.0)
        assertEquals(250000.0, parseTr("250.000")!!, 0.0)
        assertEquals(1234567.0, parseTr("1.234.567")!!, 0.0)
        assertEquals(1250.0, parseTr("₺1.250")!!, 0.0)
    }

    @Test
    fun `turkish decimal comma and mixed separators`() {
        assertEquals(1.5, parseTr("1,5")!!, 0.0)
        assertEquals(1.5, parseTr("1,500")!!, 0.0)
        assertEquals(1234.56, parseTr("1.234,56")!!, 0.0)
        assertEquals(1250.75, parseTr("1 250,75")!!, 0.0)
    }

    @Test
    fun `dot with one or two digits stays decimal in turkish`() {
        assertEquals(12.5, parseTr("12.5")!!, 0.0)
        assertEquals(12.75, parseTr("12.75")!!, 0.0)
        assertEquals(0.5, parseTr("0.500")!!, 0.0)
        assertEquals(1234.57, parseTr("1234.567")!!, 0.0)
    }

    @Test
    fun `english grouping and decimals`() {
        assertEquals(1500.0, parseUs("1,500")!!, 0.0)
        assertEquals(1.5, parseUs("1.5")!!, 0.0)
        assertEquals(1.5, parseUs("1.500")!!, 0.0)
        assertEquals(1234.56, parseUs("1,234.56")!!, 0.0)
        assertEquals(1234567.0, parseUs("1,234,567")!!, 0.0)
    }

    @Test
    fun `plain numbers and rounding`() {
        assertEquals(42.0, parseTr("42")!!, 0.0)
        assertEquals(0.01, parseTr("0,005")!!, 0.0)
    }

    @Test
    fun `invalid zero and negative input`() {
        assertNull(parseTr(""))
        assertNull(parseTr("   "))
        assertNull(parseTr("abc"))
        assertNull(parseTr("-5"))
        assertNull(parseTr("0"))
        assertEquals(0.0, parseTr("0", allowZero = true)!!, 0.0)
        assertNull(parseTr("-1", allowZero = true))
    }

    @Test
    fun `brazil polish and uk number formats`() {
        assertEquals(1234.56, parseMoneyInput("1.234,56", locale = br)!!, 0.0)
        assertEquals(1500.0, parseMoneyInput("1.500", locale = br)!!, 0.0)
        assertEquals(12.5, parseMoneyInput("12,5", locale = br)!!, 0.0)
        assertEquals(1234.56, parseMoneyInput("1 234,56", locale = pl)!!, 0.0)
        assertEquals(1234.56, parseMoneyInput("1\u00A0234,56", locale = pl)!!, 0.0)
        assertEquals(1234.56, parseMoneyInput("1\u202F234,56", locale = pl)!!, 0.0)
        assertEquals(1234.56, parseMoneyInput("1,234.56", locale = uk)!!, 0.0)
        assertEquals(1500.0, parseMoneyInput("1,500", locale = uk)!!, 0.0)
    }

    @Test
    fun `currency marks of every market are ignored`() {
        assertEquals(1234.56, parseMoneyInput("R$ 1.234,56", locale = br)!!, 0.0)
        assertEquals(45.9, parseMoneyInput("R$45,90", locale = br)!!, 0.0)
        assertEquals(1234.56, parseMoneyInput("1\u00A0234,56\u00A0zł", locale = pl)!!, 0.0)
        assertEquals(100.0, parseMoneyInput("100 PLN", locale = pl)!!, 0.0)
        assertEquals(1234.56, parseMoneyInput("£1,234.56", locale = uk)!!, 0.0)
        assertEquals(12.5, parseMoneyInput("$12.50", locale = us)!!, 0.0)
        assertEquals(150.0, parseTr("150 TL")!!, 0.0)
        assertNull(parseMoneyInput("R$", locale = br))
    }

    @Test
    fun `csv separators follow the country number format`() {
        val brCsv = CsvFormat.forLocale(br)
        assertEquals(';', brCsv.delimiter)
        assertEquals("1234,50", brCsv.amount(1234.5))
        val plCsv = CsvFormat.forLocale(pl)
        assertEquals(';', plCsv.delimiter)
        assertEquals("0,99", plCsv.amount(0.99))
        val usCsv = CsvFormat.forLocale(us)
        assertEquals(',', usCsv.delimiter)
        assertEquals("1234.50", usCsv.amount(1234.5))
        assertEquals("10000000.00", usCsv.amount(1.0E7))
        assertEquals(',', CsvFormat.forLocale(uk).delimiter)
        assertEquals(';', CsvFormat.forLocale(tr).delimiter)
        assertEquals("\"Coffee, milk\"", usCsv.escape("Coffee, milk"))
        assertEquals("Coffee, milk", brCsv.escape("Coffee, milk"))
        assertEquals("\"a;b\"", brCsv.escape("a;b"))
    }
}
