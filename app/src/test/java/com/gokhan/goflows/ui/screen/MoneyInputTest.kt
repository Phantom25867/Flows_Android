package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** Tutar alanlarında binlik ayırıcı, ondalık ve kuruş tamamlama kuralları (TRY, USD, EUR, JPY). */
class MoneyInputTest {

    private val tr = Locale.forLanguageTag("tr-TR")
    private val us = Locale.forLanguageTag("en-US")
    private val de = Locale.forLanguageTag("de-DE")
    private val fr = Locale.forLanguageTag("fr-FR")
    private val ch = Locale.forLanguageTag("de-CH")
    private val jp = Locale.forLanguageTag("ja-JP")

    /** Kullanıcının tuşa tek tek basmasını taklit eder. */
    private fun type(keys: String, digits: Int, locale: Locale): String =
        keys.fold("") { acc, c -> MoneyInput.sanitize(acc + c, digits, locale) }

    // --- Türk lirası (tr-TR: 1.234,56) ---

    @Test
    fun `try binlikler yazarken eklenir`() {
        val raw = type("500000", 2, tr)
        assertEquals("500000", raw)
        assertEquals("500.000", MoneyInput.format(raw, tr))
        assertEquals(",00", MoneyInput.missingFraction(raw, 2, tr))
    }

    @Test
    fun `try alandan cikinca kurus tamamlanir`() {
        val raw = MoneyInput.finalize(type("500000", 2, tr), 2, tr)
        assertEquals("500000,00", raw)
        assertEquals("500.000,00", MoneyInput.format(raw, tr))
        assertEquals(500000.0, parseMoneyInput(raw)!!, 0.0)
    }

    @Test
    fun `try nokta da virgul de ondalik olur`() {
        assertEquals("1250,5", type("1250.5", 2, tr))
        assertEquals("1250,5", type("1250,5", 2, tr))
        assertEquals("1.250,5", MoneyInput.format("1250,5", tr))
        assertEquals("1.250,50", MoneyInput.format(MoneyInput.finalize("1250,5", 2, tr), tr))
        assertEquals("0", MoneyInput.missingFraction("1250,5", 2, tr))
    }

    @Test
    fun `try ondalik iki haneyle sinirli ve ikinci ayirici yok sayilir`() {
        assertEquals("12,34", type("12,345", 2, tr))
        assertEquals("12,34", type("12,3,4", 2, tr))
        assertEquals(12.34, parseMoneyInput(type("12,345", 2, tr))!!, 0.0)
    }

    @Test
    fun `bastaki sifirlar ve yalniz ayirici`() {
        assertEquals("5", type("005", 2, tr))
        assertEquals("0,5", type(",5", 2, tr))
        assertEquals("0,05", type("0,05", 2, tr))
        assertEquals("", type("abc", 2, tr))
    }

    @Test
    fun `milyonlar dogru gruplanir`() {
        assertEquals("1.200.000,00", MoneyInput.format("1200000,00", tr))
        assertEquals("12.345.678", MoneyInput.format("12345678", tr))
        assertEquals("100", MoneyInput.format("100", tr))
        assertEquals("1.000", MoneyInput.format("1000", tr))
    }

    // --- ABD doları (en-US: 1,234.56) ---

    @Test
    fun `usd abd bicimi`() {
        val raw = type("500000", 2, us)
        assertEquals("500,000", MoneyInput.format(raw, us))
        assertEquals(".00", MoneyInput.missingFraction(raw, 2, us))
        val done = MoneyInput.finalize(raw, 2, us)
        assertEquals("500000.00", done)
        assertEquals("500,000.00", MoneyInput.format(done, us))
        assertEquals(500000.0, parseMoneyInput(done)!!, 0.0)
    }

    @Test
    fun `usd virgulle yazilan ondalik noktaya doner`() {
        val raw = type("1250,75", 2, us)
        assertEquals("1250.75", raw)
        assertEquals("1,250.75", MoneyInput.format(raw, us))
        assertEquals(1250.75, parseMoneyInput(raw)!!, 0.0)
    }

    // --- Euro (de-DE: 1.234,56 · fr-FR: 1 234,56) ---

    @Test
    fun `eur almanya ve fransa bicimi`() {
        val raw = MoneyInput.finalize(type("1234567,8", 2, de), 2, de)
        assertEquals("1.234.567,80", MoneyInput.format(raw, de))
        assertEquals(1234567.8, parseMoneyInput(raw)!!, 0.0)

        val frRaw = MoneyInput.finalize(type("1234567,8", 2, fr), 2, fr)
        val grouping = MoneyInput.groupingSeparator(fr)
        assertEquals("1${grouping}234${grouping}567,80", MoneyInput.format(frRaw, fr))
        assertEquals(1234567.8, parseMoneyInput(frRaw)!!, 0.0)
    }

    @Test
    fun `isvicre bicimi`() {
        val raw = MoneyInput.finalize(type("25000", 2, ch), 2, ch)
        assertEquals("25000.00", raw)
        assertEquals("25${MoneyInput.groupingSeparator(ch)}000.00", MoneyInput.format(raw, ch))
    }

    // --- Japon yeni: kuruş yok ---

    @Test
    fun `jpy ondalik kabul etmez, elle yazilan binlik yok sayilir`() {
        val raw = type("1,250,050", 0, jp)
        assertEquals("1250050", raw)
        assertEquals("1,250,050", MoneyInput.format(raw, jp))
        assertEquals("", MoneyInput.missingFraction(raw, 0, jp))
        assertEquals("1250050", MoneyInput.finalize(raw, 0, jp))
    }

    @Test
    fun `para birimi try den jpy ye gecince kurus atilir`() {
        assertEquals("501", MoneyInput.finalize("500,50", 0, tr))
        assertEquals("500,00", MoneyInput.finalize("500", 2, tr))
    }

    @Test
    fun `kayitli tutar ham metne doner`() {
        assertEquals("1250,50", MoneyInput.toRaw(1250.5, 2, tr))
        assertEquals("1250.50", MoneyInput.toRaw(1250.5, 2, us))
        assertEquals("1250", MoneyInput.toRaw(1250.0, 0, jp))
    }

    @Test
    fun `imlec eslemesi`() {
        // "1234567" → "1.234.567": ham 1. konum ayırıcıdan sonraya (2), ham 2. konum 3'e düşer.
        val (formatted, map) = MoneyInput.transform("1234567", tr)
        assertEquals("1.234.567", formatted)
        assertEquals(0, map[0])
        assertEquals(2, map[1])
        assertEquals(3, map[2])
        assertEquals(formatted.length, map[7])
    }
}
