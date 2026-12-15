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
}
