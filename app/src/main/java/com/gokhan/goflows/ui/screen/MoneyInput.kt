package com.gokhan.goflows.ui.screen

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Tutar alanlarının ortak giriş kuralları.
 *
 * Alanın gerçek değeri (ham metin) yalnızca rakam ve en fazla bir ondalık ayırıcı içerir: "500000,5".
 * Binlik ayırıcılar ekranda [MoneyVisualTransformation] ile gösterilir ("500.000,5"); böylece imleç
 * kaymaz ve kayıtlı değer hiçbir zaman "1.250" gibi binlik mi ondalık mı belli olmayan bir metne dönmez.
 * Ayırıcılar ülke tercihinden (CurrencyPreference.locale), ondalık hane sayısı para biriminden gelir
 * (TRY/USD/EUR 2, JPY/KRW 0). Android bağımlılığı yoktur; JVM testleriyle sınanır.
 */
internal object MoneyInput {

    fun decimalSeparator(locale: Locale): Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator

    fun groupingSeparator(locale: Locale): Char = DecimalFormatSymbols.getInstance(locale).groupingSeparator

    /**
     * Kullanıcının yazdığını ham metne çevirir. Klavyede hangisi varsa, ilk yazılan "," ya da "."
     * ondalık ayırıcı sayılır (binlikler otomatik eklendiği için elle yazılmasına gerek yoktur);
     * sonraki ayırıcılar ve ondalık sınırını aşan haneler yok sayılır. Baştaki gereksiz sıfırlar atılır.
     */
    fun sanitize(input: String, fractionDigits: Int, locale: Locale, maxIntegerDigits: Int = 12): String {
        val decimalSep = decimalSeparator(locale)
        val integer = StringBuilder()
        val fraction = StringBuilder()
        var hasSeparator = false
        for (c in input) {
            when {
                c.isDigit() && !hasSeparator -> if (integer.length < maxIntegerDigits) integer.append(c)
                c.isDigit() -> if (fraction.length < fractionDigits) fraction.append(c)
                (c == '.' || c == ',') && !hasSeparator && fractionDigits > 0 -> hasSeparator = true
            }
        }
        var intPart = integer.toString().trimStart('0')
        if (intPart.isEmpty() && (integer.isNotEmpty() || hasSeparator)) intPart = "0"
        return if (hasSeparator) "$intPart$decimalSep$fraction" else intPart
    }

    /** Alandan çıkıldığında ondalık kısmı tamamlar: "500000" → "500000,00", "12,5" → "12,50". */
    fun finalize(raw: String, fractionDigits: Int, locale: Locale): String {
        if (raw.isBlank()) return raw
        val value = parseMoneyInput(raw, allowZero = true) ?: return raw
        return toRaw(value, fractionDigits, locale)
    }

    /** Kayıtlı tutarı düzenleme alanının ham metnine çevirir (binliksiz, sabit ondalıklı). */
    fun toRaw(value: Double, fractionDigits: Int, locale: Locale): String {
        val plain = BigDecimal.valueOf(if (value.isFinite()) value else 0.0)
            .setScale(fractionDigits, RoundingMode.HALF_UP)
            .toPlainString()
        return if (fractionDigits > 0) plain.replace('.', decimalSeparator(locale)) else plain
    }

    /** Ham metni gösterim metnine çevirir: "500000,5" → "500.000,5" (tr) / "500,000.5" (en-US). */
    fun format(raw: String, locale: Locale): String = transform(raw, locale).first

    internal fun transform(raw: String, locale: Locale): Pair<String, IntArray> {
        val decimalSep = decimalSeparator(locale)
        val grouping = groupingSeparator(locale)
        val sepIndex = raw.indexOfFirst { it == '.' || it == ',' }
        val intEnd = if (sepIndex >= 0) sepIndex else raw.length
        // Ham metin beklenmedik karakter içeriyorsa (eski veri) olduğu gibi gösterilir.
        if (raw.substring(0, intEnd).any { !it.isDigit() }) return raw to IntArray(raw.length + 1) { it }

        val out = StringBuilder()
        val map = IntArray(raw.length + 1)
        for (i in 0 until intEnd) {
            val remaining = intEnd - i
            if (i > 0 && remaining % 3 == 0) out.append(grouping)
            map[i] = out.length
            out.append(raw[i])
        }
        for (i in intEnd until raw.length) {
            map[i] = out.length
            out.append(if (i == sepIndex) decimalSep else raw[i])
        }
        map[raw.length] = out.length
        return out.toString() to map
    }

    /** Yazılmamış kuruş haneleri: "500000" → ",00", "12,5" → "0" (JPY/KRW için boş). */
    fun missingFraction(raw: String, fractionDigits: Int, locale: Locale): String {
        if (raw.isEmpty() || fractionDigits <= 0) return ""
        val sepIndex = raw.indexOfFirst { it == '.' || it == ',' }
        return if (sepIndex < 0) decimalSeparator(locale) + "0".repeat(fractionDigits)
        else "0".repeat((fractionDigits - (raw.length - sepIndex - 1)).coerceAtLeast(0))
    }
}

/**
 * Ham tutar metnine binlik ayırıcı ekleyen görsel dönüşüm; imleç konumu eşlenir.
 * [hintColor] verilirse henüz yazılmamış kuruş haneleri soluk renkte gösterilir ("500.000,00").
 */
internal class MoneyVisualTransformation(
    private val locale: Locale,
    private val fractionDigits: Int = 2,
    private val hintColor: Color? = null
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val (formatted, map) = MoneyInput.transform(text.text, locale)
        val hint = if (hintColor != null) MoneyInput.missingFraction(text.text, fractionDigits, locale) else ""
        val display = buildAnnotatedString {
            append(formatted)
            if (hint.isNotEmpty() && hintColor != null) withStyle(SpanStyle(color = hintColor)) { append(hint) }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = map[offset.coerceIn(0, map.size - 1)]
            override fun transformedToOriginal(offset: Int): Int {
                // Gösterimdeki konumdan önceki en büyük ham konum (ipucu haneleri ham metnin sonuna eşlenir).
                var result = 0
                for (i in map.indices) if (map[i] <= offset) result = i
                return result
            }
        }
        return TransformedText(display, mapping)
    }

    override fun equals(other: Any?): Boolean =
        other is MoneyVisualTransformation && other.locale == locale && other.fractionDigits == fractionDigits && other.hintColor == hintColor

    override fun hashCode(): Int = (locale.hashCode() * 31 + fractionDigits) * 31 + hintColor.hashCode()
}
