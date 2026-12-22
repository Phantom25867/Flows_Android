package com.gokhan.goflows.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.gokhan.goflows.settings.BalancePrivacy
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import com.gokhan.goflows.i18n.Strings

/**
 * Ana para birimi ve sayı biçimi tercihi. Compose durumu olduğu için değiştiğinde
 * tutar gösteren tüm ekranlar yeniden çizilir.
 */
internal object CurrencyPreference {
    /** Toplamlar, bütçe, limitler ve raporlar bu birimde gösterilir. */
    var main by mutableStateOf(AppCurrency.TRY)

    /** Ondalık ve binlik ayıracı ülke tercihinden gelir (Türkiye: 1.234,56 · ABD: 1,234.56). */
    var locale by mutableStateOf(AppCountry.TURKEY.locale)

    val symbol: String get() = main.symbol
}

/** Yalnızca arama anahtarı (searchKey) için: Türkçe I/İ harflerini doğru küçültür. Tarihler Strings.locale kullanır. */
internal val TurkishLocale: Locale = Locale.forLanguageTag("tr-TR")

/** Yüzdeyi arayüz dilinin kuralıyla yazar: tr "%42", en "42%", fr "42 %". */
internal fun formatPercent(value: Int): String =
    java.text.NumberFormat.getPercentInstance(Strings.locale).format(value / 100.0)

/**
 * Tutarı para birimi sembolüyle, seçili ülkenin biçim kurallarına göre yazar
 * (ör. "₺1.234,56", "1.234,56 €", "$1,234.56"). Varsayılan birim ana para birimidir.
 */
internal fun formatCurrency(
    amount: Double,
    showDecimals: Boolean = true,
    currency: AppCurrency = CurrencyPreference.main,
    // Herkese açık fiyatlar (ortak market fiyatları) kişisel bakiye olmadığı için maskelenmez.
    masked: Boolean = BalancePrivacy.hidden
): String {
    // "Bakiyeleri gizle" etkinse tüm tutarlar maskelenir (Ayarlar > Gizlilik ve Kilit).
    if (masked) return "•••••"
    val safeAmount = if (amount.isFinite()) abs(amount) else 0.0
    val digits = if (showDecimals) currency.fractionDigits else 0
    val formatter = (NumberFormat.getCurrencyInstance(CurrencyPreference.locale) as? DecimalFormat)?.apply {
        decimalFormatSymbols = decimalFormatSymbols.apply { currencySymbol = currency.symbol }
        minimumFractionDigits = digits
        maximumFractionDigits = digits
        roundingMode = RoundingMode.HALF_UP
    }
    if (formatter != null) return formatter.format(safeAmount)

    val fallback = NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
        roundingMode = RoundingMode.HALF_UP
    }
    return "${currency.symbol}${fallback.format(safeAmount)}"
}

/** Kaydın kendi para birimindeki tutarını yazar (ör. € ana birimken "₺19.250,00"). */
internal fun formatOriginalCurrency(item: TransactionItem, showDecimals: Boolean = true): String =
    formatCurrency(item.originalAmount ?: item.amount, showDecimals, AppCurrency.fromCode(item.currencyCode) ?: CurrencyPreference.main)

/**
 * Tutar metni üretir.
 * - [stripZeros] true  → sondaki sıfırlar atılır ("1.235,50" → "1235,5")
 * - [stripZeros] false → her zaman 2 ondalık basamak ("1.235,50")
 * - [groupDigits] true → binlik ayracı kullanılır (tr-TR formatı)
 *
 * Hem düzenleme alanları hem arama hem de fiş inceleme ekranı bu tek
 * yardımcıdan beslenir; eski iki ayrı implementasyon birleştirildi.
 */
internal fun formatAmount(
    value: Double,
    stripZeros: Boolean,
    groupDigits: Boolean = false
): String {
    val safeValue = if (value.isFinite()) value else 0.0
    val formatter = NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        roundingMode = RoundingMode.HALF_UP
        maximumFractionDigits = 2
        minimumFractionDigits = if (stripZeros) 0 else 2
        isGroupingUsed = groupDigits
    }
    return formatter.format(safeValue)
}

/**
 * Tutar girişinde Türkçe ve uluslararası ondalık/binlik ayraçlarını güvenli biçimde çözer.
 *
 * - İki ayraç birlikteyse sonda olan ondalıktır ("1.234,56", "1,234.56").
 * - Tek tür ayraç birden çok kez geçiyorsa binliktir ("1.234.567").
 * - Tek ayraç bir kez geçiyorsa: [locale]'in ondalık ayracıysa ondalıktır. Değilse ve
 *   ardından tam 3 rakam, önünde 1–3 rakam varsa binliktir; Türkiye'de "1.500" → 1500,
 *   ABD'de "1,500" → 1500. Aksi hâlde ondalıktır ("12.5" → 12,5).
 */
internal fun parseMoneyInput(
    raw: String,
    allowZero: Boolean = false,
    locale: Locale = CurrencyPreference.locale
): Double? {
    val cleaned = stripNumberSpacing(MONEY_INPUT_CURRENCY_MARKS.replace(raw.trim(), ""))
    if (cleaned.isEmpty()) return null
    val value = normalizeSeparators(cleaned, locale).toBigDecimalOrNull() ?: return null
    if (value < BigDecimal.ZERO || (!allowZero && value.signum() == 0)) return null
    val rounded = value.setScale(2, RoundingMode.HALF_UP)
    return rounded.toDouble().takeIf { it.isFinite() && (allowZero || it > 0.0) }
}

/**
 * Tutar alanına yazılan ya da yapıştırılan para birimi işaretleri ("R$ 45,90", "12,50 zł", "£12",
 * "100 PLN"); eskiden yalnızca "₺" atılıyor, diğerlerinde tutar geçersiz sayılıyordu.
 * Uzun işaretler önce denenir ki "R$" içindeki "$" ayrı kalmasın.
 */
private val MONEY_INPUT_CURRENCY_MARKS: Regex = run {
    val marks = (AppCurrency.entries.flatMap { listOf(it.symbol, it.code) } + listOf("TL", "zl"))
        .filter { it.isNotBlank() }
        .distinct()
        .sortedByDescending { it.length }
    Regex(marks.joinToString("|") { Regex.escape(it) } + "|\\p{Sc}", RegexOption.IGNORE_CASE)
}

/**
 * Binlik ayracı olarak kullanılan boşluk ve kesme işaretlerini atar: normal ve bölünmez boşluk
 * (sv, pl, cs), dar bölünmez boşluk (fr), ince boşluk, "'" ve "’" (İsviçre: 60’000.00).
 */
internal fun stripNumberSpacing(text: String): String =
    text.filterNot { it == ' ' || it == '\u00A0' || it == '\u202F' || it == '\u2009' || it == '\u2007' || it == '\'' || it == '\u2019' }

/**
 * "1.234,56", "1,234.56", "60.000" gibi metni nokta ondalıklı sade sayıya çevirir ("1234.56").
 *
 * - İki ayraç birlikteyse sonda olan ondalıktır.
 * - Tek tür ayraç birden çok kez geçiyorsa binliktir ("1.234.567").
 * - Tek ayraç bir kez geçiyorsa: [locale]'in ondalık ayracıysa ondalıktır. Değilse ve ardından
 *   tam 3 rakam, önünde 1–3 rakam varsa binliktir (Türkiye "60.000" → 60000, ABD "1,500" → 1500).
 */
internal fun normalizeSeparators(cleaned: String, locale: Locale): String {
    val hasComma = cleaned.contains(',')
    val hasDot = cleaned.contains('.')
    return when {
        hasComma && hasDot -> {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        }
        hasComma || hasDot -> {
            val separator = if (hasComma) ',' else '.'
            val decimalSeparator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
            val integerPart = cleaned.substringBefore(separator)
            val fractionPart = cleaned.substringAfterLast(separator)
            val isGrouping = cleaned.count { it == separator } > 1 ||
                (separator != decimalSeparator &&
                    fractionPart.length == 3 && fractionPart.all(Char::isDigit) &&
                    GROUPED_INTEGER_PART.matches(integerPart))
            if (isGrouping) cleaned.replace(separator.toString(), "") else cleaned.replace(separator, '.')
        }
        else -> cleaned
    }
}

/**
 * Birim fiyat girişi: tutar alanları gibi ülkenin binlik ayracını tanır. Eskiden "60.000"
 * (Türkiye) ya da "1,500" (ABD) yazılan fiyat 60 ve 1,5 olarak kaydediliyordu.
 */
internal fun parsePriceInput(raw: String, locale: Locale = CurrencyPreference.locale): Double? {
    val cleaned = stripNumberSpacing(raw.trim())
    if (cleaned.isEmpty()) return null
    val value = normalizeSeparators(cleaned, locale).toBigDecimalOrNull() ?: return null
    if (value <= BigDecimal.ZERO) return null
    return value.setScale(8, RoundingMode.HALF_UP).toDouble().takeIf { it.isFinite() && it > 0.0 }
}

/**
 * Yatırım miktarı girişi (adet, gram, kripto): tutar alanlarıyla aynı yerel ayar kuralı, 8 ondalığa kadar.
 * Eskiden yalnız virgül/nokta değişimi yapılıyordu; Türkiye'de "1.000" gram 1 olarak kaydediliyordu.
 */
internal fun parseQuantityInput(raw: String, locale: Locale = CurrencyPreference.locale): Double? =
    parsePriceInput(raw, locale)

/** Binlik ayraçtan önceki ilk grup: 1–3 rakam, sıfırla başlamaz ("1", "12", "123"). */
private val GROUPED_INTEGER_PART = Regex("^[1-9][0-9]{0,2}$")

internal fun normalizeMoney(value: Double): Double? {
    if (!value.isFinite() || value <= 0.0) return null
    return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
        .toDouble().takeIf { it.isFinite() && it > 0.0 }
}

internal fun formatSignedCurrency(amount: Double, type: TransactionType, showDecimals: Boolean = true): String {
    val prefix = if (type == TransactionType.INCOME) "+" else "-"
    return "$prefix${formatCurrency(amount, showDecimals)}"
}

internal fun formatNetCurrency(net: Double): String {
    val prefix = when {
        net > 0.0 -> "+"
        net < 0.0 -> "-"
        else -> ""
    }
    return "$prefix${formatCurrency(net, showDecimals = true)}"
}

/**
 * CSV dışa aktarımının ayraçları ülkenin sayı biçimine göre seçilir: ondalık ayracı virgül olan
 * ülkelerde (Türkiye, Brezilya, Polonya) Excel alanları ";" ile ayırır, nokta olanlarda (ABD,
 * Birleşik Krallık) "," ile. Eskiden her ülkede ";" ve ondalık virgül yazılıyordu; ABD/İngiltere
 * Excel'inde tüm satır tek sütuna düşüyor, tutarlar metin sayılıyordu.
 */
internal data class CsvFormat(val delimiter: Char, val decimalSeparator: Char) {
    /** Bilimsel gösterim ("1.0E7") olmadan, ülkenin ondalık ayracıyla, binlik ayracı olmadan yazar. */
    fun amount(value: Double): String =
        BigDecimal.valueOf(if (value.isFinite()) value else 0.0)
            .setScale(2, RoundingMode.HALF_UP)
            .toPlainString()
            .replace('.', decimalSeparator)

    /** Ayraç, tırnak ya da satır sonu içeren alanı tırnak içine alır. */
    fun escape(value: String): String =
        if (value.any { it == delimiter || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    companion object {
        fun forLocale(locale: Locale): CsvFormat {
            val decimal = DecimalFormatSymbols.getInstance(locale).decimalSeparator
            return if (decimal == ',') CsvFormat(';', ',') else CsvFormat(',', '.')
        }
    }
}

/** Limit, birikim ve açılış bakiyesi alanlarına yazılacak tutar: binlik ayraçlı, gereksiz sıfırlar atılmış ("60.000", "1.250,5"). */
internal fun formatAmountForInput(value: Double): String =
    formatAmount(value, stripZeros = true, groupDigits = true)

/**
 * İşlem tutarı alanının metni: binlik ayraçlı ve para biriminin ondalık basamağıyla
 * (Türkiye "60.000,00", ABD "60,000.00", JPY "60.000"). Eskiden binlik ayracı atılıyordu;
 * kullanıcı "60.000,00" yazıp alandan çıkınca "60000,00" görüyordu.
 */
internal fun formatMoneyInput(value: Double, currency: AppCurrency = CurrencyPreference.main): String {
    val digits = currency.fractionDigits
    return NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        roundingMode = RoundingMode.HALF_UP
        minimumFractionDigits = digits
        maximumFractionDigits = digits
        isGroupingUsed = true
    }.format(if (value.isFinite()) value else 0.0)
}

/** Tutarı para biriminin ondalık basamağına yuvarlar (JPY/KRW tam sayı, diğerleri 2 basamak). */
internal fun roundToCurrency(value: Double, currency: AppCurrency): Double =
    if (!value.isFinite()) 0.0
    else BigDecimal.valueOf(value).setScale(currency.fractionDigits, RoundingMode.HALF_UP).toDouble()

/**
- Arama ve başlık eşleştirme anahtarı: Türkçe'ye uygun küçük harfe çevirir (İ/I sorunu olmaz)
- ve Türkçe karakterleri sadeleştirir ("Doğalgaz" -> "dogalgaz").
 */
internal fun String.searchKey(): String =
    lowercase(TurkishLocale)
        .replace('ı', 'i')
        .replace('ş', 's')
        .replace('ğ', 'g')
        .replace('ü', 'u')
        .replace('ö', 'o')
        .replace('ç', 'c')
        .trim()
