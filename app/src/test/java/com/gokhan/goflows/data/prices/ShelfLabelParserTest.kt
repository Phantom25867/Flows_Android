package com.gokhan.goflows.data.prices

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ShelfLabelParserTest {

    /** Satır kurucu: x, y sol üst köşe; h yazı yüksekliği. */
    private fun line(text: String, x: Int, y: Int, h: Int, w: Int = text.length * h / 2) =
        LabelLine(text, x, y, x + w, y + h)

    @Test
    fun `biggest decimal price wins over unit price and barcode`() {
        val label = parseShelfLabel(
            listOf(
                line("PINAR SÜT 1 LT", 20, 20, 30),
                line("YARIM YAĞLI", 20, 55, 28),
                line("32,50 TL", 40, 120, 90),
                line("1 LT FİYATI: 32,50 TL", 20, 230, 18),
                line("8690504012345", 20, 260, 16),
                line("17.12.2026", 300, 260, 16)
            )
        )!!
        assertEquals(32.5, label.price, 0.0)
        assertEquals("PINAR SÜT 1 LT YARIM YAĞLI", label.productName)
    }

    @Test
    fun `unit price line is ignored even when it is larger`() {
        val label = parseShelfLabel(
            listOf(
                line("DANA KIYMA", 10, 10, 30),
                line("KG FİYATI 649,90", 10, 60, 50),
                line("₺324,95", 10, 130, 45)
            )
        )!!
        assertEquals(324.95, label.price, 0.0)
        assertEquals("DANA KIYMA", label.productName)
    }

    @Test
    fun `thousands separator and lira sign`() {
        val label = parseShelfLabel(
            listOf(
                line("ZEYTİNYAĞI 5 LT", 10, 10, 26),
                line("₺1.049,90", 10, 60, 80)
            )
        )!!
        assertEquals(1049.90, label.price, 0.001)
        assertEquals("ZEYTİNYAĞI 5 LT", label.productName)
    }

    @Test
    fun `dot decimal price`() {
        assertEquals(32.5, parseShelfLabel(listOf(line("Ekmek", 0, 0, 20), line("32.50 TL", 0, 40, 60)))!!.price, 0.0)
    }

    @Test
    fun `big integer with small cents on its upper right`() {
        val label = parseShelfLabel(
            listOf(
                line("ÜLKER ÇİKOLATALI GOFRET", 10, 10, 22),
                line("36 GR", 10, 36, 18),
                line("12", 40, 80, 100, w = 90),
                line("50", 135, 85, 40, w = 40),
                line("TL", 135, 140, 30, w = 30)
            )
        )!!
        assertEquals(12.5, label.price, 0.0)
        assertEquals("ÜLKER ÇİKOLATALI GOFRET", label.productName)
    }

    @Test
    fun `small number far away is not cents`() {
        val label = parseShelfLabel(
            listOf(
                line("Makarna", 10, 10, 22),
                line("12", 40, 80, 100, w = 90),
                line("50", 600, 400, 40, w = 40)
            )
        )
        assertNull(label)
    }

    @Test
    fun `cents read on the same line`() {
        val label = parseShelfLabel(listOf(line("Pirinç 1 KG", 0, 0, 20), line("44 90", 0, 40, 70)))!!
        assertEquals(44.9, label.price, 0.0)
    }

    @Test
    fun `no price means unreadable`() {
        assertNull(parseShelfLabel(listOf(line("PINAR SÜT", 0, 0, 30), line("8690504012345", 0, 40, 20))))
        assertNull(parseShelfLabel(emptyList()))
        assertNull(parseShelfLabel(listOf(line("17.12.2026", 0, 0, 40))))
    }

    @Test
    fun `chain logo and boilerplate are not the product name`() {
        val label = parseShelfLabel(
            listOf(
                line("BİM", 10, 0, 20),
                line("Raf Etiketi", 60, 0, 12),
                line("Domates Salçası 830 g", 10, 30, 24),
                line("Menşei: Türkiye", 10, 60, 12),
                line("54,75", 10, 90, 70)
            )
        )
        assertNotNull(label)
        assertEquals("Domates Salçası 830 g", label!!.productName)
        assertEquals(54.75, label.price, 0.0)
    }

    @Test
    fun `refined oil is a product name`() {
        val label = parseShelfLabel(listOf(line("RAFİNE AYÇİÇEK YAĞI 2 L", 0, 0, 22), line("189,90", 0, 40, 70)))!!
        assertEquals("RAFİNE AYÇİÇEK YAĞI 2 L", label.productName)
    }

    @Test
    fun `missing name gives empty name with price`() {
        val label = parseShelfLabel(listOf(line("29,95", 0, 0, 70)))!!
        assertEquals("", label.productName)
        assertEquals(29.95, label.price, 0.0)
    }
}
