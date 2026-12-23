package com.gokhan.goflows.ui.screen

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.util.Currency
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt
import android.util.Log
import kotlinx.coroutines.CancellationException

// -----------------------------------------------------------------------------
// GENEL VERİ MODELLERİ
// -----------------------------------------------------------------------------

/** ML Kit'in tek bir metin satırından ürettiği, koordinat taşıyan saf veri modeli. */
data class OcrLine(
    val text: String,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/** Aynı yatay hizadaki OCR satır parçalarının birleştirilmiş hâli. */
data class OcrRow(val cells: List<OcrLine>) {
    val text: String = cells.joinToString(separator = " ") { it.text.trim() }.trim()
    val left: Int = cells.minOfOrNull { it.left } ?: 0
    val top: Int = cells.minOfOrNull { it.top } ?: 0
    val right: Int = cells.maxOfOrNull { it.right } ?: 0
    val bottom: Int = cells.maxOfOrNull { it.bottom } ?: 0
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerY: Float get() = (top + bottom) / 2f
}

/** Fiş üzerindeki tek bir kalem. */
data class ReceiptItem(
    val name: String,
    val amount: Double,
    val quantity: Double? = null,
    val unitPrice: Double? = null,
    val isDeposit: Boolean = false,
    /** Ortak fiyat listesi için boy/miktar bilgisini koruyan ad ("SÜT 1 LT", "YUMURTA 10LU"). */
    val priceLabel: String? = null
)

/** Eski API ile uyumluluk için korunan kalem modeli. */
data class ReceiptLineItem(
    val name: String,
    val amount: Double
)

data class ReceiptVerification(
    val lineItems: List<ReceiptLineItem>,
    val itemsSum: Double,
    val detectedTotal: Double?,
    val isVerified: Boolean,
    val difference: Double
)

enum class ValidationStatus {
    EXACT_MATCH,
    TOTAL_FOUND_PARTIAL_ITEMS,
    NEEDS_REVIEW
}

data class CurrencyInfo(
    val code: String,
    val symbol: String,
    val fractionDigits: Int,
    /** false: fişte para birimi bulunamadı, cihaz/uygulama varsayılanı kullanıldı. */
    val detected: Boolean = true
)

data class MoneyToken(
    val value: Double,
    val signedValue: Double,
    val start: Int,
    val end: Int,
    val rightX: Float,
    val explicitCurrency: Boolean
)

data class TotalCandidate(
    val amount: Double,
    val row: OcrRow,
    val score: Float
)

data class ItemExtraction(
    val items: List<ReceiptItem>,
    val negativeDiscount: Double
)

data class ReceiptResolution(
    val totalAmount: Double?,
    val calculatedItemsSum: Double,
    val validationStatus: ValidationStatus,
    val items: List<ReceiptItem>
)

data class ReceiptScanResult(
    val merchantName: String,
    val currencyCode: String,
    val currencySymbol: String,
    val items: List<ReceiptItem>,
    val totalAmount: Double?,
    val calculatedItemsSum: Double,
    val taxAmount: Double,
    val discountAmount: Double,
    val validationStatus: ValidationStatus,
    val suggestedCategory: TransactionCategory,
    val paymentMethod: PaymentMethod = PaymentMethod.CREDIT_CARD,
    val rawText: String = "",
    val currencyDetected: Boolean = true,
    /** false: mağaza adı okunamadı, [merchantName] kategori adıdır. */
    val merchantDetected: Boolean = true,
    /** false: ödeme yöntemi fişte yazmıyor, [paymentMethod] varsayılandır. */
    val paymentMethodDetected: Boolean = true,
    /** Bilinen market zincirinin kimliği ("bim", "a101"…); ortak fiyat listesinde kullanılır. Bilinmiyorsa null. */
    val chainId: String? = null
) {
    /** GoFlows ana ekranının mevcut sözleşmesiyle uyumluluk alanları. */
    val title: String get() = merchantName
    val amount: Double? get() = totalAmount
    val category: TransactionCategory get() = suggestedCategory
    val verification: ReceiptVerification
        get() = ReceiptVerification(
            lineItems = items.map { ReceiptLineItem(it.name, it.amount) },
            itemsSum = calculatedItemsSum,
            detectedTotal = totalAmount,
            isVerified = validationStatus == ValidationStatus.EXACT_MATCH,
            difference = totalAmount?.minus(calculatedItemsSum) ?: 0.0
        )
}

sealed interface ReceiptAnalysisOutcome {
    data class Success(val bitmap: Bitmap, val result: ReceiptScanResult) : ReceiptAnalysisOutcome
    data class Failure(val message: String) : ReceiptAnalysisOutcome
}

// -----------------------------------------------------------------------------
// YAZI SİSTEMİ SEÇİMİ
// -----------------------------------------------------------------------------

/**
 * Fiş için kullanılacak ML Kit metin tanıma modeli. Japonca ve Korece modeller Latin
 * harflerini de okur; Çince model Latin + Han karakterlerini okur.
 */
enum class ReceiptScript {
    LATIN, JAPANESE, KOREAN, CHINESE;

    companion object {
        private val CHINESE_REGIONS = setOf("CN", "TW", "HK", "MO")

        /**
         * Önce arayüz dili, sonra ülke / para birimi belirleyicidir: Türkçe arayüzlü ama
         * Japonya'da yaşayan bir kullanıcının fişi de Japonca modelle okunur.
         */
        fun choose(language: String?, region: String?, currencyCode: String? = null): ReceiptScript {
            when (language?.substringBefore('-')?.lowercase(Locale.ROOT)) {
                "ja" -> return JAPANESE
                "ko" -> return KOREAN
                "zh" -> return CHINESE
            }
            val upperRegion = region?.uppercase(Locale.ROOT)
            return when {
                upperRegion == "JP" || currencyCode == "JPY" -> JAPANESE
                upperRegion == "KR" || currencyCode == "KRW" -> KOREAN
                upperRegion in CHINESE_REGIONS || currencyCode in setOf("CNY", "TWD", "HKD", "MOP") -> CHINESE
                else -> LATIN
            }
        }
    }
}

// -----------------------------------------------------------------------------
// PARA BİRİMİ TANIMA
// -----------------------------------------------------------------------------

/** ISO 4217 kodlarını, yaygın sembolleri ve yerel para birimini çözer. */
object CurrencyDetector {

    private val SYMBOL_ALIASES: List<Pair<String, String>> = listOf(
        "FCFA" to "XOF",
        "CFA" to "XOF",
        "GH₵" to "GHS",
        "Mex$" to "MXN",
        "MX$" to "MXN",
        "US$" to "USD",
        "AU$" to "AUD",
        "CN¥" to "CNY",
        "RMB" to "CNY",
        "ΕΥΡΩ" to "EUR",
        "Rs." to "INR",
        "Rs" to "INR",
        "￥" to "JPY",
        "元" to "CNY",
        "R$" to "BRL",
        "CA$" to "CAD",
        "C$" to "CAD",
        "A$" to "AUD",
        "NZ$" to "NZD",
        "HK$" to "HKD",
        "S$" to "SGD",
        "NT$" to "TWD",
        "KSh" to "KES",
        "Ksh" to "KES",
        "₺" to "TRY",
        "円" to "JPY",
        "원" to "KRW",
        "TL" to "TRY",
        "€" to "EUR",
        "£" to "GBP",
        "¥" to "JPY",
        "₩" to "KRW",
        "₹" to "INR",
        "₽" to "RUB",
        "₴" to "UAH",
        "₦" to "NGN",
        "₵" to "GHS",
        "₨" to "PKR",
        "₱" to "PHP",
        "฿" to "THB",
        "₪" to "ILS",
        "₫" to "VND",
        "Rp" to "IDR",
        "RM" to "MYR",
        "zł" to "PLN",
        "Kč" to "CZK",
        "Ft" to "HUF",
        "лв" to "BGN",
        "₡" to "CRC",
        "₲" to "PYG",
        "₸" to "KZT",
        "₼" to "AZN",
        "₾" to "GEL",
        "₭" to "LAK",
        "៛" to "KHR",
        "₮" to "MNT",
        "؋" to "AFN",
        "৳" to "BDT",
        "﷼" to "SAR",
        "د.إ" to "AED",
        "lei" to "RON",
        "CHF" to "CHF",
        "Fr." to "CHF",
        "DH" to "MAD",
        "R" to "ZAR",
        "$" to "USD",
        "kr" to "SEK"
    ).sortedByDescending { it.first.length }

    /**
     * Gündelik kelimeyle ya da kısaltmayla çakışan işaretler: Brezilya fişlerindeki "Lei 12.741/2012"
     * (kanun) RON, adres kısaltması "R. Augusta" ZAR, ABD fişlerindeki "TRY OUR APP" / "ALL ITEMS"
     * TRY / ALL sanılıyordu. Bunlar yalnızca bir tutara bitişikse ("45,90 LEI", "TRY 150,00") ve
     * diğer tüm işaretlerden sonra denenir.
     */
    private val WEAK_MARKERS = setOf(
        "LEI", "R", "ALL", "TOP", "CUP", "PEN", "BOB", "MOP", "SOS", "MAD", "TRY", "BAM", "GEL", "RS", "RS."
    )

    /**
     * Artık kullanılmayan ya da fon/maden kodları: fiş metnindeki kelimelerle çakışırlar. Macar
     * fişlerinde aksanı düşen "ÁFA" (KDV) eski Afgan parası AFA, İsviçre fişlerindeki vergi numarası
     * "CHE-123.456.789 MWST" WIR fonu CHE sanılıyordu.
     */
    private val IGNORED_ISO_CODES = setOf(
        "ADP", "AFA", "ATS", "AYM", "AZM", "BEF", "BGL", "BOV", "BYB", "BYR", "CHE", "CHW", "CLF",
        "COU", "CSD", "CUC", "CYP", "DEM", "EEK", "ESP", "FIM", "FRF", "GHC", "GRD", "GWP", "HRK",
        "IEP", "ITL", "LTL", "LUF", "LVL", "MGF", "MRO", "MTL", "MXV", "MZM", "NLG", "PTE", "ROL",
        "RUR", "SDD", "SIT", "SKK", "SLL", "SRG", "STD", "TMM", "TPE", "TRL", "USN", "USS", "UYI",
        "VEB", "VEF", "XAD", "XAG", "XAU", "XBA", "XBB", "XBC", "XBD", "XDR", "XFO", "XFU", "XPD",
        "XPT", "XSU", "XTS", "XUA", "XXX", "YUM", "ZMK", "ZWD", "ZWL", "ZWN", "ZWR"
    )

    // Arjantin, Şili ve Kolombiya fişlerinde "$" yerel pesonun işaretidir.
    private val DOLLAR_CODES = setOf("USD", "CAD", "AUD", "NZD", "HKD", "SGD", "MXN", "TWD", "ARS", "CLP", "COP")
    private val KRONE_CODES = setOf("SEK", "NOK", "DKK", "ISK")

    fun detect(text: String, locale: Locale = Locale.getDefault()): CurrencyInfo {
        val normalized = normalizeForMatch(text)

        val isoCodes = Currency.getAvailableCurrencies()
            .map { it.currencyCode }
            .sortedByDescending { it.length }

        for (code in isoCodes) {
            if (code in WEAK_MARKERS || code in IGNORED_ISO_CODES) continue
            if (containsToken(normalized, code) && !onlyAsAbbreviation(normalized, code)) {
                return fromCode(code, locale, null)
            }
        }

        for ((alias, code) in SYMBOL_ALIASES) {
            if (alias.uppercase(Locale.ROOT) in WEAK_MARKERS) continue
            if (!containsToken(normalized, alias)) continue
            val upperAlias = alias.uppercase(Locale.ROOT)
            when (upperAlias) {
                "$" -> {
                    val local = localeCurrency(locale)
                    return if (local != null && local.currencyCode in DOLLAR_CODES) {
                        fromCurrency(local, locale, "$")
                    } else {
                        fromCode("USD", locale, "$")
                    }
                }
                "KR" -> {
                    val local = localeCurrency(locale)
                    return if (local != null && local.currencyCode in KRONE_CODES) {
                        fromCurrency(local, locale, alias)
                    } else {
                        fromCode("SEK", locale, alias)
                    }
                }
                "¥", "￥" -> {
                    val local = localeCurrency(locale)
                    return if (local != null && local.currencyCode in setOf("JPY", "CNY")) {
                        fromCurrency(local, locale, alias)
                    } else {
                        fromCode("JPY", locale, alias)
                    }
                }
                // "元" Çin, Tayvan ve Hong Kong fişlerinde yerel paranın birimidir.
                "元" -> {
                    val local = localeCurrency(locale)
                    return if (local != null && local.currencyCode in setOf("CNY", "TWD", "HKD", "MOP")) {
                        fromCurrency(local, locale, alias)
                    } else {
                        fromCode("CNY", locale, alias)
                    }
                }
                else -> return fromCode(code, locale, alias)
            }
        }

        // Zayıf işaretler en son ve yalnızca bir tutara bitişikse.
        for (marker in WEAK_MARKERS) {
            if (!isNextToAmount(normalized, marker)) continue
            val code = if (marker in isoCodes) marker else SYMBOL_ALIASES.first { it.first.uppercase(Locale.ROOT) == marker }.second
            val symbol = SYMBOL_ALIASES.firstOrNull { it.first.uppercase(Locale.ROOT) == marker }?.first
            return fromCode(code, locale, symbol)
        }

        val fallback = localeCurrency(locale) ?: Currency.getInstance("USD")
        return fromCurrency(fallback, locale, fallback.getSymbol(locale)).copy(detected = false)
    }

    private fun fromCode(code: String, locale: Locale, symbolOverride: String?): CurrencyInfo {
        val currency = runCatching { Currency.getInstance(code) }.getOrNull()
            ?: return fromCurrency(Currency.getInstance("USD"), locale, symbolOverride ?: "$")
        return fromCurrency(currency, locale, symbolOverride)
    }

    private fun fromCurrency(currency: Currency, locale: Locale, symbolOverride: String?): CurrencyInfo {
        val digits = currency.defaultFractionDigits.let { if (it < 0) 2 else it }
        val symbol = symbolOverride ?: runCatching { currency.getSymbol(locale) }.getOrDefault(currency.currencyCode)
        return CurrencyInfo(currency.currencyCode, symbol, digits)
    }

    private fun localeCurrency(locale: Locale): Currency? =
        runCatching { Currency.getInstance(locale) }.getOrNull()

    /**
     * Kod yalnızca noktalı kısaltma olarak mı geçiyor? Türk fişlerinin adres satırındaki
     * "EBUZER CAD. NO:10" (cadde) Kanada doları sanılıyordu.
     */
    private fun onlyAsAbbreviation(normalizedText: String, code: String): Boolean {
        val any = Regex("""(?<!\p{L})${Regex.escape(code)}(?!\p{L})""").findAll(normalizedText).toList()
        if (any.isEmpty()) return false
        return any.all { match -> normalizedText.getOrNull(match.range.last + 1) == '.' }
    }

    /** [marker] ondalıklı bir tutarın hemen önünde ("LEI 45,90") ya da arkasında ("45,90 LEI") mı? */
    private fun isNextToAmount(normalizedText: String, marker: String): Boolean {
        val token = Regex.escape(marker)
        // Aynı satırda olmalı: satır sonunu aşan boşluk sayılmaz ("79,90\nLei 12.741/2012").
        val after = Regex("""(?<!\p{L})$token(?!\p{L})[ \t:.]*\d+(?:[.,' ]\d{3})*[.,]\d{1,2}(?!\d)""")
        val before = Regex("""(?<!\d)\d+(?:[.,' ]\d{3})*[.,]\d{1,2}[ \t]*$token(?!\p{L})""")
        return after.containsMatchIn(normalizedText) || before.containsMatchIn(normalizedText)
    }
}

// -----------------------------------------------------------------------------
// ORTAK METİN / SAYI YARDIMCILARI
// -----------------------------------------------------------------------------

// İlk seçenek Hint "lakh" gruplamasıdır ("1,23,456.00").
private val NUMBER_TOKEN = Regex(
    """(?<![\d])(?:\d{1,2}(?:,\d{2})+,\d{3}(?:\.\d{1,2})?|\d{1,3}(?:[.,'’ ]\d{3})+(?:[.,]\d{1,3})?|\d+[.,]\d{1,3}|\d+)(?![\d])"""
)

private val DATE_OR_TIME = Regex(
    """(?<!\d)(?:\d{1,4}[./-]\d{1,2}[./-]\d{1,4}|\d{1,2}:\d{2}(?::\d{2})?)(?!\d)"""
)

private val AMBIGUOUS_NUMERIC_TOKEN = Regex(
    """(?<![A-Za-z0-9])(?=[A-Za-z0-9.,]*\d)[0-9OoSsBbIl|.,]+(?![A-Za-z0-9])"""
)

private val AMBIGUOUS_DIGIT_REPAIR: Map<Char, Char> = mapOf(
    'O' to '0',
    'o' to '0',
    'S' to '5',
    's' to '5',
    'B' to '8',
    'b' to '8',
    'I' to '1',
    'l' to '1',
    '|' to '1'
)

private val UNIT_WORDS = setOf(
    "X", "×", "ADET", "AD", "KG", "GR", "G", "STK", "PC", "PCS", "PCE",
    "L", "LT", "ML", "CL", "MG", "KGM", "M", "M2", "PK", "PAKET", "KUTU"
)

private val NOISE_PREVIOUS_WORDS = setOf(
    "FIS", "FIŞ", "NO", "NR", "TARIH", "TARİH", "DATE", "SAAT", "TIME",
    "TEL", "PHONE", "VKN", "TCKN", "MERSIS", "MERSİS", "STORE", "MAGAZA",
    "MAĞAZA", "KASA", "POS", "BARKOD", "BARCODE", "REF", "FATURA", "INVOICE",
    // Brezilya (CNPJ/CPF/IE ve kupon sayaçları) ve Polonya (NIP/REGON) vergi numaraları
    "CNPJ", "CPF", "IE", "COO", "CCF", "NIP", "REGON",
    // Diğer ülkelerin şirket / vergi numaraları
    "ABN", "ACN", "GSTIN", "UEN", "SIRET", "SIREN", "CIF", "NIF", "NIPC", "RFC", "IČO", "ICO",
    "DIČ", "DIC", "CVR", "AFM", "ΑΦΜ", "VÖEN", "VOEN", "UID", "ORGNR", "KVK", "TUNNUS", "ADÓSZÁM", "ADOSZAM"
)

private val CURRENCY_MARKER_TOKENS = listOf(
    "₺", "€", "£", "$", "¥", "₩", "₹", "₽", "₴", "₦", "₵", "₨", "₱", "฿",
    "₪", "₫", "₡", "₲", "₸", "₼", "₾", "₭", "៛", "₮", "؋", "৳", "﷼", "د.إ",
    "FCFA", "CFA", "GH₵", "Mex$", "R$", "CA$", "C$", "A$", "NZ$", "HK$", "S$",
    "NT$", "KSh", "Ksh", "TL", "Rp", "RM", "zł", "Kč", "Ft", "лв", "lei", "CHF",
    "Fr.", "DH", "R", "kr",
    "TRY", "EUR", "USD", "GBP", "CHF", "XOF", "XAF", "XPF", "NGN", "KES", "ZAR",
    "MAD", "EGP", "GHS", "JPY", "KRW", "INR", "RUB", "UAH", "PLN", "CZK", "SEK",
    "NOK", "DKK", "BRL", "MXN", "AUD", "CAD", "NZD", "HKD", "SGD", "SAR", "AED",
    "MX$", "US$", "AU$", "CN¥", "RMB", "Rs.", "Rs", "￥", "円", "元", "원", "ΕΥΡΩ",
    "ILS", "PHP", "THB", "IDR", "MYR", "VND", "RON", "HUF", "BGN", "TND", "KWD",
    "BHD", "OMR", "JOD", "PKR", "LKR", "NPR", "BDT", "TWD", "CNY", "ARS", "CLP",
    "COP", "PEN", "UYU", "CRC", "PYG", "KZT", "AZN", "GEL", "MNT", "AFN", "KHR",
    "LAK", "MMK", "ETB", "TZS", "UGX", "XCD", "BBD", "JMD", "TTD", "DOP", "HTG",
    "CUP", "BOB", "VES", "GYD", "SRD"
).sortedByDescending { it.length }

private val CURRENCY_MARKER_PATTERN = CURRENCY_MARKER_TOKENS.joinToString("|") { Regex.escape(it) }

// \p{L}: Türkçe harfler de harf sayılır; yoksa "PEYNİR 145,00"daki "R" para birimi (ZAR) sanılır.
private val CURRENCY_PREFIX_REGEX = Regex(
    """(?i)(?<!\p{L})(?:$CURRENCY_MARKER_PATTERN)\s*$"""
)

private val CURRENCY_SUFFIX_REGEX = Regex(
    """(?i)^\s*(?:$CURRENCY_MARKER_PATTERN)(?!\p{L})"""
)

private fun normalizeForMatch(value: String): String =
    value.uppercase(Locale.ROOT).replace('İ', 'I').replace('ı', 'I')

private fun containsToken(haystack: String, token: String): Boolean {
    val text = normalizeForMatch(haystack)
    val needle = normalizeForMatch(token)
    if (needle.isEmpty()) return false

    var index = text.indexOf(needle)
    while (index >= 0) {
        val beforeOk = index == 0 || !text[index - 1].isLetter()
        val afterIndex = index + needle.length
        val afterOk = afterIndex >= text.length || !text[afterIndex].isLetter()
        if (beforeOk && afterOk) return true
        index = text.indexOf(needle, index + 1)
    }
    return false
}

/** Binlik ayırıcı olarak kullanılan bölünmez / dar / ince boşluklar (fr, cs, sv, fi…). */
private val SPACE_VARIANTS = Regex("[\u00A0\u2007\u2009\u202F]")

/**
 * Önde yazılan KDV oranı ("KDV %20 209,00"): oran ile tutar boşluklu binlik gibi birleşip
 * "20 209,00" okunuyor ve "%" yüzünden tamamen atlanıyordu. Sayıdan sonra gelen yüzde
 * ("DPH 21 % 2 100,00") maskelenmez.
 */
private val LEADING_PERCENT = Regex("""(?<!\d)(?<!\d )%\s?\d{1,2}(?:[.,]\d{1,2})?(?!\d)""")

private fun maskNoise(text: String): String {
    val withoutNbsp = SPACE_VARIANTS.replace(text, " ")
    val withoutRates = LEADING_PERCENT.replace(withoutNbsp) { match -> " ".repeat(match.value.length) }
    return DATE_OR_TIME.replace(withoutRates) { match -> " ".repeat(match.value.length) }
}

/**
 * Tutarı ondalık basamağa yuvarlar. HALF_UP kullanılır (uygulamanın geri kalanı gibi); Kotlin'in
 * `round` fonksiyonu yarı değerleri çift sayıya yuvarlar ve 0,125 gibi tutarları 0,12 yapardı.
 */
private fun roundMoney(value: Double, fractionDigits: Int): Double {
    if (!value.isFinite()) return 0.0
    val digits = fractionDigits.coerceIn(0, 4)
    return java.math.BigDecimal.valueOf(value).setScale(digits, RoundingMode.HALF_UP).toDouble()
}

/** Para biriminin ondalık basamak sayısına göre binlik/ondalık ayırıcıyı çözer. */
fun parseAmount(raw: String, fractionDigits: Int): Double? {
    var token = SPACE_VARIANTS.replace(raw.trim(), "")
        .replace(" ", "")
        .replace("'", "")
        .replace("’", "")

    if (token.isEmpty()) return null

    if (token.endsWith(".-") || token.endsWith(",-")) {
        token = token.dropLast(2)
    }
    token = token.trim('.', ',')

    if (token.isEmpty()) return null
    if (token.any { !it.isDigit() && it != '.' && it != ',' }) return null

    val lastDot = token.lastIndexOf('.')
    val lastComma = token.lastIndexOf(',')
    val separatorIndex = when {
        lastDot >= 0 && lastComma >= 0 -> max(lastDot, lastComma)
        lastDot >= 0 -> lastDot
        lastComma >= 0 -> lastComma
        else -> -1
    }

    if (separatorIndex < 0) {
        return token.toDoubleOrNull()
    }

    val separator = token[separatorIndex]
    val occurrences = token.count { it == separator }
    val digitsAfter = token.length - separatorIndex - 1
    val digits = fractionDigits.coerceIn(0, 4)

    val useAsDecimal = when {
        lastDot >= 0 && lastComma >= 0 -> true
        occurrences > 1 -> false
        digits <= 0 -> digitsAfter != 3
        digitsAfter == digits -> true
        digitsAfter == 3 && digits < 3 -> false
        digitsAfter == 3 && digits > 3 -> false
        digitsAfter in 1..digits -> true
        else -> false
    }

    val normalized = if (useAsDecimal) {
        val integerPart = token.substring(0, separatorIndex).replace(".", "").replace(",", "")
        val fractionPart = token.substring(separatorIndex + 1).replace(".", "").replace(",", "")
        "$integerPart.$fractionPart"
    } else {
        token.replace(".", "").replace(",", "")
    }

    val value = normalized.toDoubleOrNull() ?: return null
    return value.takeIf { it.isFinite() }
}

private fun parseLooseDecimal(raw: String): Double? =
    raw.replace(" ", "")
        .replace("\u00A0", "")
        .replace(',', '.')
        .toDoubleOrNull()

private fun previousWordBefore(text: String, startIndex: Int): String {
    var index = startIndex - 1
    while (index >= 0 && (text[index].isWhitespace() || text[index] in "*#:;.-")) index--
    val end = index + 1
    while (index >= 0 && (text[index].isLetter() || text[index] == 'İ')) index--
    if (end <= index + 1) return ""
    return normalizeForMatch(text.substring(index + 1, end))
}

private fun nextWordAfter(text: String, endIndex: Int): String {
    var index = endIndex
    while (index < text.length && (text[index].isWhitespace() || text[index] in "*#:;")) index++
    val start = index
    while (index < text.length && (text[index].isLetter() || text[index] == '×')) index++
    if (index <= start) return ""
    return normalizeForMatch(text.substring(start, index))
}

private fun nextNonSpaceChar(text: String, endIndex: Int): Char? {
    var index = endIndex
    while (index < text.length && text[index].isWhitespace()) index++
    return text.getOrNull(index)
}

private fun hasCurrencyMarker(text: String, start: Int, end: Int): Boolean {
    val before = text.substring(max(0, start - 14), start)
    val after = text.substring(end, min(text.length, end + 14))
    return CURRENCY_PREFIX_REGEX.containsMatchIn(before) || CURRENCY_SUFFIX_REGEX.containsMatchIn(after)
}

private fun detectSign(text: String, start: Int, end: Int): Int {
    var beforeIndex = start - 1
    while (beforeIndex >= 0 && text[beforeIndex].isWhitespace()) beforeIndex--
    if (beforeIndex >= 0) {
        val before = text[beforeIndex]
        if (before == '-' || before == '−') return -1
        if (before == '(') return -1
    }

    var afterIndex = end
    while (afterIndex < text.length && text[afterIndex].isWhitespace()) afterIndex++
    if (afterIndex < text.length) {
        val after = text[afterIndex]
        if (after == '-' || after == '−' || after == ')') return -1
    }
    return 1
}

private fun extractMoneyTokens(
    row: OcrRow,
    currency: CurrencyInfo,
    allowPlainIntegers: Boolean
): List<MoneyToken> {
    val tokens = mutableListOf<MoneyToken>()

    for (cell in row.cells) {
        val text = maskNoise(cell.text)
        if (text.isBlank()) continue

        for (match in NUMBER_TOKEN.findAll(text)) {
            val raw = match.value.trim()
            if (raw.isEmpty()) continue

            val start = match.range.first
            val end = match.range.last + 1

            val charBefore = text.getOrNull(start - 1)
            val charAfter = nextNonSpaceChar(text, end)
            if (charBefore == '%' || charAfter == '%') continue

            val previousWord = previousWordBefore(text, start)
            if (previousWord in NOISE_PREVIOUS_WORDS) continue

            val nextWord = nextWordAfter(text, end)
            if (nextWord in UNIT_WORDS) continue

            val explicit = hasCurrencyMarker(text, start, end)
            val hasSeparator = raw.any { it == '.' || it == ',' || it == '\'' || it == '’' || it == ' ' }
            val isPlainInteger = !hasSeparator

            if (isPlainInteger && raw.length > 6) continue
            if (isPlainInteger && !explicit && !allowPlainIntegers) continue

            val value = parseAmount(raw, currency.fractionDigits) ?: continue
            if (!value.isFinite() || abs(value) > 1_000_000_000.0) continue

            val sign = detectSign(text, start, end)
            val rightX = cell.left + ((end.toFloat()) / max(1, cell.text.length)) * cell.width

            tokens += MoneyToken(
                value = value,
                signedValue = if (sign < 0) -value else value,
                start = start,
                end = end,
                rightX = rightX,
                explicitCurrency = explicit
            )
        }
    }

    return tokens
}

// -----------------------------------------------------------------------------
// ANAHTAR KELİMELER
// -----------------------------------------------------------------------------

private val TOTAL_POSITIVE_KEYWORDS = listOf(
    "GENEL TOPLAM", "GENEL TPLM", "TOPLAM TUTAR", "TOPLAM ÖDEME", "TOPLAM ODEME",
    "ÖDENECEK TUTAR", "ODENECEK TUTAR", "ÖDENEN TUTAR", "ODENEN TUTAR",
    "ÖDENECEK", "ODENECEK", "ÖDENEN", "ODENEN", "TOPLAMI", "TOPLEM", "TOPLM",
    "TPLM", "TOPLAM", "SUMME", "GESAMTBETRAG", "GESAMT", "ENDSUMME", "ZU ZAHLEN",
    "TOTAL TTC", "TOTAL DUE", "TOTAL AMOUNT", "TOTAL PAID", "AMOUNT DUE",
    "BALANCE DUE", "GRAND TOTAL", "MONTANT TOTAL", "TOTAL A PAGAR", "NET A PAYER",
    "TOTALE COMPLESSIVO", "TOTAL", "TOTALE", "IMPORTE TOTAL", "IMPORTE", "VALOR TOTAL", "VALOR A PAGAR", "TOTAL A PAGAR", "DO ZAPŁATY", "DO ZAPLATY", "RAZEM", "SUMA", "合計", "お会計", "お買上計", "합계", "총액", "결제금액", "받을금액",
    // en (fatura), de, fr, nl, it, es
    "INVOICE TOTAL", "TOTAL PAYABLE", "AMOUNT PAYABLE", "NET PAYABLE", "RECHNUNGSBETRAG", "ZAHLBETRAG",
    "GESAMTSUMME", "ENDBETRAG", "MONTANT TTC", "A PAYER", "MONTANT DU", "TOTAAL", "TE BETALEN",
    "TOTAALBEDRAG", "EINDTOTAAL", "TOTALE FATTURA", "TOTALE DOCUMENTO", "TOTALE DA PAGARE",
    "TOTAL FACTURA", "TOTAL COMPRA", "NALEŻNOŚĆ",
    // cs, hu, ro, el (Yunan harfli ve Latin harfli yazım)
    "CELKEM", "K ÚHRADĚ", "K PLATBĚ", "FIZETENDŐ", "ÖSSZESEN", "VÉGÖSSZEG", "DE PLATĂ",
    "ΣΥΝΟΛΟ", "ΓΕΝΙΚΟ ΣΥΝΟΛΟ", "ΠΛΗΡΩΤΕΟ", "SYNOLO", "SINOLO", "PLIROTEO",
    // sv, nb, da, fi
    "TOTALT", "ATT BETALA", "SUMMA", "SUM", "Å BETALE", "I ALT", "AT BETALE",
    "YHTEENSÄ", "MAKSETTAVA", "LOPPUSUMMA",
    // zh (basitleştirilmiş ve geleneksel), ja ve ko faturaları
    "合计", "总计", "總計", "应付", "應付", "应收", "應收", "实付", "實付", "总金额", "總金額",
    "請求金額", "お支払金額", "청구금액", "총합계",
    // az
    "CƏMİ", "YEKUN", "ÖDƏNİLƏCƏK"
)

private val TOTAL_HARD_MASK_KEYWORDS = listOf(
    "TOPLAM KDV", "TOPKDV", "TOP KDV", "ARA TOPLAM", "SUBTOTAL", "SUB-TOTAL",
    "SUB TOTAL", "ZWISCHENSUMME", "SOUS-TOTAL", "SOUS TOTAL", "MATRAH",
    "KDV", "VAT", "SALES TAX", "TAX", "MWST", "TVA", "IVA", "GST", "HST", "PST",
    "NETTO", "BRUTTO", "HT", "PARA ÜSTÜ", "PARA USTU", "CHANGE", "RÜCKGELD",
    "RUCKGELD", "RENDU", "NAKİT", "NAKIT", "CASH", "KREDİ KARTI", "KREDI KARTI",
    "CREDIT CARD", "DEBIT CARD", "BANKA KARTI", "VISA", "MASTERCARD", "AMEX",
    "CARD", "TAX ID", "VKN", "TCKN", "PTU", "SUBTOTALE", "PODSUMA",
    // pt-BR: para üstü, ödeme şekilleri, ürün adedi satırı ("Qtd. total de itens 3"), vergi bilgisi
    "TROCO", "DINHEIRO", "CARTÃO", "CARTAO", "PIX", "QTD", "QTDE", "QUANTIDADE", "TRIBUTOS",
    // pl: para üstü, ödeme şekilleri, KDV matrahı ("Sprzedaż opodatkowana A")
    "RESZTA", "GOTÓWKA", "GOTOWKA", "KARTA", "SPRZEDAŻ", "SPRZEDAZ",
    // it: para üstü ("RESTO"), ödeme şekilleri ve ödenen tutar satırı; asıl toplam TOTALE COMPLESSIVO'dur
    "RESTO", "CONTANTE", "CONTANTI", "PAGAMENTO", "IMPORTO PAGATO", "BANCOMAT", "CARTA DI CREDITO", "CARTA DI DEBITO", "NON RISCOSSO", "小計", "消費税", "内税", "外税", "お預り", "お釣り", "소계", "부가세", "거스름돈",
    // Diğer dillerde vergi, matrah ve ara toplam satırları ("Totaal excl. BTW", "MOMS I ALT", "Nettó összesen")
    "SUBTOTAAL", "BTW", "EXCL", "EXKL", "MOMS", "MVA", "ALV", "VEROTON", "DPH", "ZÁKLAD", "MEZISOUČET",
    "ÁFA", "RÉSZÖSSZESEN", "ΦΠΑ", "FPA", "ΜΕΡΙΚΟ ΣΥΝΟΛΟ", "ΚΑΘΑΡΗ", "ƏDV", "CGST", "SGST", "IGST",
    "UTGST", "CESS", "NET TOTAL", "TAXABLE", "IMPONIBILE", "IMPONIBLE", "MELLANSUMMA", "DELSUM",
    "VÄLISUMMA", "小计", "対象", "税额", "稅額", "税金", "增值税", "공급가액", "과세",
    // Adet satırı ("Total Qty: 2", "Total items 3") ve indirim toplamı ("Total savings")
    "QTY", "TOTAL ITEMS", "SAVINGS", "YOU SAVED",
    // Ödeme şekli ve para üstü satırları
    "DEBIT", "PIN", "WISSELGELD", "CONTANT", "BANCONTACT", "CB", "ESPECES", "CARTE BANCAIRE", "PAIEMENT",
    "EFECTIVO", "CAMBIO", "TARJETA", "ENTREGADO", "MULTIBANCO", "NUMERARIO", "KORT", "BANKKORT",
    "KONTANT", "VÄXEL", "VEKSEL", "DANKORT", "BYTTEPENGE", "KORTTI", "PANKKIKORTTI", "KÄTEINEN",
    "VAIHTORAHA", "PLATBA", "HOTOVOST", "VRÁCENO", "KÉSZPÉNZ", "KÁRTYA", "BANKKÁRTYA", "VISSZAJÁRÓ",
    "NUMERAR", "REST", "ΜΕΤΡΗΤΑ", "ΚΑΡΤΑ", "ΡΕΣΤΑ", "EFTPOS", "NETS", "PAYNOW", "TENDERED", "UPI",
    "TWINT", "KARTE", "GEG.", "GEGEBEN", "BAR EUR", "BAR CHF", "BARGELD", "EC-KARTE", "GIROCARD",
    "KARTENZAHLUNG", "NAĞD", "NAĞDSIZ", "QALIQ", "现金", "現金", "实收", "實收", "找零", "找贖", "微信",
    "支付宝", "八達通", "OCTOPUS", "信用卡", "刷卡", "카드", "현금", "승인"
)

private val TAX_KEYWORDS = listOf(
    "TOPLAM KDV", "TOPKDV", "TOP KDV", "KDV", "VAT", "SALES TAX", "TAX", "MWST",
    "TVA", "IVA", "GST", "HST", "PST", "UST", "PTU", "TRIBUTOS", "消費税", "内税", "外税", "부가세",
    "BTW", "MOMS", "MVA", "ALV", "DPH", "ÁFA", "ΦΠΑ", "FPA", "ƏDV", "CGST", "SGST", "IGST", "UTGST",
    "CESS", "IEPS", "税额", "稅額", "税金", "增值税"
)

private val SUBTOTAL_KEYWORDS = listOf(
    "ARA TOPLAM", "SUBTOTAL", "SUB-TOTAL", "SUB TOTAL", "ZWISCHENSUMME",
    "SOUS-TOTAL", "SOUS TOTAL", "SUBTOTALE", "PODSUMA",
    "SPRZEDAŻ OPODATKOWANA", "SPRZEDAZ OPODATKOWANA", "SPRZEDAŻ OPOD", "SPRZEDAZ OPOD", "小計", "소계",
    "SUBTOTAAL", "NETTOBETRAG", "NETTOSUMME", "IMPONIBILE", "BASE IMPONIBLE", "BASE TRIBUTÁVEL",
    "MEZISOUČET", "ZÁKLAD DANĚ", "RÉSZÖSSZESEN", "NETTÓ ÖSSZESEN", "ΜΕΡΙΚΟ ΣΥΝΟΛΟ", "ΚΑΘΑΡΗ ΑΞΙΑ",
    "MELLANSUMMA", "DELSUM", "VÄLISUMMA", "VEROTON", "TAXABLE VALUE", "TAXABLE AMOUNT", "NET TOTAL",
    "TOTAL HT", "MONTANT HT", "TOTAL FĂRĂ TVA", "WARTOŚĆ NETTO", "EXCL", "EXKL", "EXCLUDING",
    "小计", "対象", "공급가액", "과세물품"
)

private val DISCOUNT_KEYWORDS = listOf(
    "İNDİRİM", "INDIRIM", "DISCOUNT", "RABATT", "REMISE", "REBATE",
    "PROMOSYON", "CASHBACK", "DESCUENTO", "SCONTO", "DESCONTO", "DESCONTOS", "RABAT", "OPUST", "値引", "割引", "할인",
    "KORTING", "ALENNUS", "SLEVA", "KEDVEZMÉNY", "REDUCERE", "ΕΚΠΤΩΣΗ", "AHORRO", "SAVINGS", "YOU SAVED",
    "优惠", "優惠", "折扣", "ENDİRİM"
)

private val PAYMENT_KEYWORDS = listOf(
    "NAKİT", "NAKIT", "CASH", "KREDİ KARTI", "KREDI KARTI", "CREDIT CARD",
    // tr: tek başına "KART" ödeme satırı ve fişin altına eklenen POS slibi
    "KART", "SATIŞ TUTARI", "SATIS TUTARI", "ONAY KODU", "PROVİZYON", "PROVIZYON",
    "DEBIT CARD", "BANKA KARTI", "VISA", "MASTERCARD", "AMEX", "PARA ÜSTÜ",
    "PARA USTU", "CHANGE", "RÜCKGELD", "RUCKGELD", "RENDU", "CARD",
    "DINHEIRO", "TROCO", "CARTÃO", "CARTAO", "PIX", "GOTÓWKA", "GOTOWKA", "RESZTA", "KARTA",
    "RESTO", "CONTANTE", "CONTANTI", "PAGAMENTO", "IMPORTO PAGATO", "BANCOMAT", "CARTA DI CREDITO", "CARTA DI DEBITO", "NON RISCOSSO",
    "お預り", "お釣り", "クレジット", "DEBIT", "PIN", "WISSELGELD", "CONTANT", "BANCONTACT", "CB", "ESPECES",
    "CARTE BANCAIRE", "PAIEMENT", "EFECTIVO", "CAMBIO", "TARJETA", "ENTREGADO", "MULTIBANCO", "NUMERARIO",
    "MB WAY", "KORT", "BANKKORT", "KONTANT", "VÄXEL", "VEKSEL", "DANKORT", "BYTTEPENGE", "KORTTI",
    "PANKKIKORTTI", "KÄTEINEN", "VAIHTORAHA", "PLATBA", "HOTOVOST", "VRÁCENO", "KÉSZPÉNZ", "KÁRTYA",
    "BANKKÁRTYA", "VISSZAJÁRÓ", "NUMERAR", "REST", "ΜΕΤΡΗΤΑ", "ΚΑΡΤΑ", "ΡΕΣΤΑ", "EFTPOS", "NETS",
    "PAYNOW", "TENDERED", "UPI", "TWINT", "KARTE", "GEG.", "GEGEBEN", "BAR EUR", "BAR CHF", "BARGELD",
    "EC-KARTE", "GIROCARD", "KARTENZAHLUNG", "NAĞD", "NAĞDSIZ", "QALIQ", "现金", "現金", "实收", "實收",
    "找零", "找贖", "微信", "支付宝", "八達通", "OCTOPUS", "信用卡", "刷卡", "카드", "현금", "승인"
)

private val DEPOSIT_KEYWORDS = listOf(
    "PFAND", "LEERGUT", "CONSIGNE", "DEPOZİTO", "DEPOZITO", "DEPOSIT",
    "STATIEGELD", "PANT", "PANTTI", "ZÁLOHA", "BETÉTDÍJ", "KAUCJA", "SGR", "CRV"
)

private val HEADER_KEYWORDS = listOf(
    "RECEIPT", "INVOICE", "FİŞ", "FIS", "TARİH", "TARIH", "DATE", "SAAT", "TIME",
    "MERSİS", "MERSIS", "VKN", "TCKN", "TEL", "PHONE", "CASHIER", "KASİYER",
    "KASIYER", "STORE", "MAĞAZA", "MAGAZA", "ADDRESS", "ADRES", "WELCOME",
    "THANK YOU", "WWW", "HTTP", "FATURA NO", "CNPJ", "CPF", "CUPOM", "NIP", "REGON", "PARAGON",
    "PARTITA IVA", "CODICE FISCALE", "DOCUMENTO COMMERCIALE", "SCONTRINO",
    // tr: karşılama ve kapanış yazıları, fiş türü, vergi ve ÖKC bilgileri
    "HOŞGELDİNİZ", "HOSGELDINIZ", "HOŞ GELDİNİZ", "HOS GELDINIZ", "İYİ GÜNLER", "IYI GUNLER",
    "TEŞEKKÜR", "TESEKKUR", "TEŞEKKÜRLER", "TESEKKURLER", "SATIŞ FİŞİ", "SATIS FISI", "BİLGİ FİŞİ", "BILGI FISI",
    "E-ARŞİV", "E-ARSIV", "Z NO", "EKÜ", "EKU", "V.D", "V.NO", "VERGİ DAİRESİ", "VERGI DAIRESI",
    // sadakat programı satırları ürün değildir ("MONEY KART PUAN 16,29")
    "PUAN", "MONEY", "PARAF", "BONUS",
    // Fatura ve fiş başlıkları
    "RECHNUNG", "RECHNUNGSNUMMER", "RECHNUNGSDATUM", "KUNDENNUMMER", "FACTURE", "FACTUUR", "FACTUURNUMMER",
    "FATTURA", "FACTURA", "FAKTURA", "SZÁMLA", "FACTURĂ", "LASKU", "ΤΙΜΟΛΟΓΙΟ", "ΑΠΟΔΕΙΞΗ", "BON FISCAL",
    "ÚČTENKA", "KVITTO", "KVITTERING", "KUITTI", "請求書", "领收", "发票", "發票", "영수증", "거래명세서",
    "收银员", "收銀員", "QƏBZ"
)

/**
 * Şirket / vergi numarası satırları ("VAT No: GB 220 4302 31", "Org.nr NO 912 345 678 MVA",
 * "SIRET 123 456 789 00012"): ürün, vergi tutarı ya da toplam değildir. Numara boşluklu
 * binlik gibi okunup KDV tutarı ya da ürün fiyatı sanılıyordu.
 */
private val TAX_ID_KEYWORDS = listOf(
    "ABN", "ACN", "GSTIN", "GST NO", "GST REG", "VAT NO", "VAT REG", "TVA BE", "TVA INTRA", "N° TVA",
    "SIRET", "SIREN", "BTW NR", "BTW-NR", "KVK", "UID", "UST-ID", "UST-IDNR", "STEUERNUMMER", "STEUER-NR",
    // Rumence "CUI" yalnız numarayla aranır: İtalyanca "DI CUI IVA" (KDV'nin payı) vergi satırıdır.
    "MWST-NR", "PARTITA IVA", "P.IVA", "CIF", "NIF", "NIPC", "CUI:", "CUI RO", "C.U.I", "COD FISCAL", "RFC", "IČO", "DIČ",
    "ADÓSZÁM", "ORG.NR", "ORGNR", "ORG NR", "FORETAKSREGISTERET", "MVA-NR", "CVR", "SE-NR", "Y-TUNNUS",
    "ΑΦΜ", "AFM", "ΔΟΥ", "VÖEN", "TAX ID", "UEN", "登録番号", "사업자번호", "사업자등록번호",
    "统一社会信用代码", "税号", "統一編號"
)

/** Yuvarlama satırları ("Rundung", "Öresavrundning", "Kerekítés"): ürün değildir. */
private val ROUNDING_KEYWORDS = listOf(
    "ROUNDING", "RUNDUNG", "AFRONDING", "AFRUNDING", "ÖRESAVRUNDNING", "ÖRESUTJÄMNING", "AVRUNDING",
    "PYÖRISTYS", "ZAOKROUHLENÍ", "KEREKÍTÉS", "ARRONDI", "ARREDONDAMENTO", "ARROTONDAMENTO",
    "REDONDEO", "端数"
)

private val PERCENT_REGEX = Regex("""%\s*\d{1,2}""")

// \b aksanlı harfi kelime sınırı sayar ("MLÉKO" → "ÉKO"); harf/rakam bakışı kullanılır.
private val UNIT_TOKEN_REGEX = Regex(
    """(?i)(?<![\p{L}\p{N}])(?:ADET|AD|KG|GR|G|STK|PC|PCS|PCE|L|LT|ML|CL|MG|KGM|M2|PK|PAKET|KUTU)(?![\p{L}\p{N}])"""
)

private val LONE_X_REGEX = Regex("""(?i)(?<![A-Za-z])[x×](?![A-Za-z])""")

private val CURRENCY_NAME_REGEX = Regex(
    """(?i)(?<!\p{L})(?:$CURRENCY_MARKER_PATTERN)(?!\p{L})"""
)

private val QUANTITY_VALUE_REGEX = Regex(
    """(?i)(?<![\d])(\d+(?:[.,]\d+)?)\s*(?:[x×]|ADET\b|AD\b|KG\b|GR\b|STK\b|PC\b|PCS\b|PCE\b|L\b|LT\b|ML\b|CL\b|MG\b|KGM\b)"""
)

/** Bilinen mağaza: OCR'nin karıştırdığı yazımlar, görünen ad ve (marketse) ortak fiyat listesindeki zincir kimliği. */
private data class KnownMerchant(val tokens: List<String>, val name: String, val chainId: String? = null)

private val KNOWN_MERCHANTS: List<KnownMerchant> = listOf(
    KnownMerchant(listOf("ŞOK", "SOK", "S0K", "ŞOK MARKETLER", "SOK MARKETLER"), "Şok Market", "sok"),
    KnownMerchant(listOf("BİM", "BIM", "B1M", "BİRLEŞİK MAĞAZALAR", "BIRLESIK MAGAZALAR"), "BİM Market", "bim"),
    KnownMerchant(listOf("A1O1", "A101", "4101", "A 101", "YENİ MAĞAZACILIK", "YENI MAGAZACILIK"), "A101", "a101"),
    // Macrocenter Migros'a ait ama fiyatları ayrıdır.
    KnownMerchant(listOf("MACROCENTER", "MACRO CENTER"), "Macrocenter", "macrocenter"),
    KnownMerchant(listOf("MİGROS", "MIGROS", "M1GROS", "41R0S", "MİGROS JET", "MIGROS JET"), "Migros", "migros"),
    // CarrefourSA yalnızca Türkiye'deki ortaklıktır; diğer ülkelerin fişlerinde "CARREFOUR" yazar.
    KnownMerchant(listOf("CARREFOURSA", "CARREFOUR SA", "CARREFOUR SABANCI"), "CarrefourSA", "carrefoursa"),
    KnownMerchant(listOf("CARREFOUR"), "Carrefour", "carrefour"),
    KnownMerchant(listOf("ESSELUNGA"), "Esselunga", "esselunga"),
    KnownMerchant(listOf("CONAD"), "Conad", "conad"),
    KnownMerchant(listOf("EUROSPIN"), "Eurospin", "eurospin"),
    KnownMerchant(listOf("IPERCOOP", "COOP"), "Coop", "coop"),
    KnownMerchant(listOf("FİLE MARKET", "FILE MARKET", "FİLE", "FILE"), "File Market", "file"),
    KnownMerchant(listOf("TARIM KREDİ", "TARIM KREDI"), "Tarım Kredi", "tarim-kredi"),
    KnownMerchant(listOf("HAKMAR"), "Hakmar", "hakmar"),
    KnownMerchant(listOf("BİZİM TOPTAN", "BIZIM TOPTAN"), "Bizim Toptan", "bizim-toptan"),
    KnownMerchant(listOf("METRO GROSMARKET", "METRO GROSMARKET"), "Metro", "metro"),
    KnownMerchant(listOf("ONUR MARKET"), "Onur Market", "onur"),
    KnownMerchant(listOf("MOPAŞ", "MOPAS"), "Mopaş", "mopas"),
    KnownMerchant(listOf("OPET"), "Opet"),
    KnownMerchant(listOf("SHELL"), "Shell"),
    KnownMerchant(listOf("PETROL OFİSİ", "PETROL OFISI"), "Petrol Ofisi"),
    KnownMerchant(listOf("WALMART"), "Walmart", "walmart"),
    KnownMerchant(listOf("TARGET"), "Target", "target"),
    KnownMerchant(listOf("TESCO"), "Tesco", "tesco"),
    KnownMerchant(listOf("ALDI"), "Aldi", "aldi"),
    KnownMerchant(listOf("LIDL"), "Lidl", "lidl"),
    KnownMerchant(listOf("COSTCO"), "Costco", "costco"),
    KnownMerchant(listOf("STARBUCKS"), "Starbucks"),
    KnownMerchant(listOf("BURGER KING"), "Burger King"),
    KnownMerchant(listOf("MCDONALD"), "McDonald's"),
    KnownMerchant(listOf("KFC"), "KFC"),
    KnownMerchant(listOf("DOMINO"), "Domino's"),
    KnownMerchant(listOf("DECATHLON"), "Decathlon"),
    KnownMerchant(listOf("TRENDYOL"), "Trendyol"),
    KnownMerchant(listOf("HEPSİBURADA", "HEPSIBURADA"), "Hepsiburada"),
    KnownMerchant(listOf("GETİR", "GETIR"), "Getir"),
    KnownMerchant(listOf("YEMEKSEPETİ", "YEMEKSEPETI"), "Yemeksepeti"),
    // Diğer ülkelerin büyük zincirleri: ilk satır tüzel unvan, büyük harfli logo ya da şube adı
    // olduğunda ad buradan gelir. Ortak fiyat listesi yalnızca Türkiye zincirleri için kurulu
    // olduğundan bunlara zincir kimliği verilmez.
    KnownMerchant(listOf("ALBERT HEIJN"), "Albert Heijn"),
    KnownMerchant(listOf("ALBERT ČESKÁ REPUBLIKA", "ALBERT CESKA REPUBLIKA", "ALBERT HYPERMARKET", "ALBERT SUPERMARKET"), "Albert"),
    KnownMerchant(listOf("REWE"), "REWE"),
    KnownMerchant(listOf("EDEKA"), "EDEKA"),
    KnownMerchant(listOf("KAUFLAND"), "Kaufland"),
    KnownMerchant(listOf("BILLA"), "Billa"),
    KnownMerchant(listOf("SPAR"), "Spar"),
    KnownMerchant(listOf("DELHAIZE"), "Delhaize"),
    KnownMerchant(listOf("E.LECLERC", "E LECLERC", "LECLERC"), "E.Leclerc"),
    KnownMerchant(listOf("AUCHAN"), "Auchan"),
    KnownMerchant(listOf("MERCADONA"), "Mercadona"),
    KnownMerchant(listOf("PINGO DOCE"), "Pingo Doce"),
    KnownMerchant(listOf("OXXO"), "OXXO"),
    KnownMerchant(listOf("BIEDRONKA"), "Biedronka"),
    KnownMerchant(listOf("ŻABKA", "ZABKA"), "Żabka"),
    KnownMerchant(listOf("SAINSBURY'S", "SAINSBURYS"), "Sainsbury's"),
    KnownMerchant(listOf("WOOLWORTHS"), "Woolworths"),
    KnownMerchant(listOf("PAK'NSAVE", "PAKNSAVE", "PAK N SAVE"), "PAK'nSAVE"),
    KnownMerchant(listOf("FAIRPRICE"), "FairPrice"),
    KnownMerchant(listOf("DMART", "D-MART", "D MART"), "DMart"),
    KnownMerchant(listOf("PICK N PAY", "PICKNPAY"), "Pick n Pay"),
    KnownMerchant(listOf("SHOPRITE"), "Shoprite"),
    KnownMerchant(listOf("ICA SUPERMARKET", "ICA KVANTUM", "ICA MAXI", "ICA NÄRA"), "ICA"),
    KnownMerchant(listOf("REMA 1000"), "Rema 1000"),
    KnownMerchant(listOf("PRISMA"), "Prisma"),
    KnownMerchant(listOf("ΑΒ ΒΑΣΙΛΟΠΟΥΛΟΣ", "ΒΑΣΙΛΟΠΟΥΛΟΣ", "AB VASSILOPOULOS"), "AB Vassilopoulos"),
    KnownMerchant(listOf("ΣΚΛΑΒΕΝΙΤΗΣ", "SKLAVENITIS"), "Sklavenitis"),
    KnownMerchant(listOf("GS25"), "GS25"),
    KnownMerchant(listOf("WELLCOME", "惠康"), "Wellcome"),
    KnownMerchant(listOf("PARKNSHOP", "百佳"), "PARKnSHOP"),
    KnownMerchant(listOf("BRAVO SUPERMARKET"), "Bravo")
)

/** Ortak fiyat listesindeki Türkiye zincirleri: başka para birimli fişte (İsviçre Migros'u) kimlik verilmez. */
private val TURKISH_CHAIN_IDS = setOf(
    "sok", "bim", "a101", "macrocenter", "migros", "carrefoursa", "file", "tarim-kredi", "hakmar",
    "bizim-toptan", "metro", "onur", "mopas"
)

private val LEGAL_SUFFIX_REGEX = Regex(
    """(?iu)(?<![\p{L}\p{N}])(?:T\.A\.Ş\.?|A\.Ş\.?|LTD\.?|ŞTİ\.?|STİ\.?|TİC\.?|TIC\.?|A\.S\.?|STI\.?|MAGAZACILIK|MAĞAZACILIK|ANONİM|ANONIM|ŞİRKETİ|SİRKETİ|SIRKETI|LİMİTED|LIMITED|SAN\.?|VE|INC\.?|CORP\.?|LLC|GMBH|S\.P\.A\.?|S\.R\.L\.?|SRL|S\.A\.|""" +
        // de/ch/at, fr, nl/be, es, pt-BR, mx, pl, cs, hu, el, sv/nb/da, fi, en (in/za/au), az
        """AG|KG|OHG|E\.K\.|SARL|SAS|EURL|B\.V\.?|BV|N\.V\.?|NV|BVBA|S\.L\.U?\.?|SL|LTDA\.?|S\.A\. DE C\.V\.|SA DE CV|DE C\.V\.|""" +
        """SP\. Z O\.O\.?|SP\.Z O\.O\.?|S\.R\.O\.?|SPOL\.|V\.O\.S\.|KFT\.?|ZRT\.?|NYRT\.?|BT\.?|Α\.Ε\.?|A\.E\.|Ε\.Π\.Ε\.?|""" +
        """AB|ASA|AS|A/S|APS|OY|OYJ|PTY|PVT|PLC|MMC|ASC)(?![\p{L}\p{N}])"""
)

// Japonca, Korece ve Çince şirket türleri ada bitişik yazılır; kelime sınırı aranmaz.
private val CJK_LEGAL_SUFFIX_REGEX = Regex(
    """株式会社|有限会社|合同会社|\(株\)|（株）|㈱|\(有\)|（有）|\(주\)|（주）|㈜|주식회사|股份有限公司|有限责任公司|有限責任公司|有限公司"""
)

private val CJK_KEYWORD_SCRIPTS = setOf(
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
    Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL
)

private val FOLDABLE_SCRIPTS = setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.GREEK)

/**
 * Latin ve Yunan harflerindeki aksanları atar ("NET À PAYER" → "NET A PAYER", "YHTEENSÄ" →
 * "YHTEENSA", "ΣΎΝΟΛΟ" → "ΣΥΝΟΛΟ"): OCR aksanı sık düşürür ya da yanlış okur. Kana ve Hangul'a
 * dokunulmaz (ガ → カ olmasın). "Ł", "Ø", "Ə" gibi ayrışmayan harfler olduğu gibi kalır.
 */
private fun foldDiacritics(value: String): String {
    if (value.all { it.code < 0x80 }) return value
    val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
    val out = StringBuilder(decomposed.length)
    var foldable = false
    for (character in decomposed) {
        if (Character.getType(character) == Character.NON_SPACING_MARK.toInt()) {
            if (foldable) continue
        } else {
            foldable = Character.UnicodeScript.of(character.code) in FOLDABLE_SCRIPTS
        }
        out.append(character)
    }
    return Normalizer.normalize(out, Normalizer.Form.NFC)
}

/** Anahtar kelime karşılaştırması için: büyük harf + aksansız. */
private fun normalizeKeyword(value: String): String = foldDiacritics(normalizeForMatch(value))

private val normalizedKeywordCache = ConcurrentHashMap<String, String>()

private fun containsKeyword(text: String, keyword: String): Boolean =
    containsNormalizedKeyword(normalizeKeyword(text), keyword)

private fun containsNormalizedKeyword(haystack: String, keyword: String): Boolean {
    val needle = normalizedKeywordCache.getOrPut(keyword) { normalizeKeyword(keyword) }
    if (needle.isEmpty()) return false
    // CJK metinlerde kelime boşluğu yoktur ("合計金額"); sınır kontrolü yapılmaz.
    if (needle.any { Character.UnicodeScript.of(it.code) in CJK_KEYWORD_SCRIPTS }) return haystack.contains(needle)

    var index = haystack.indexOf(needle)
    while (index >= 0) {
        val beforeOk = index == 0 || !haystack[index - 1].isLetter()
        val afterIndex = index + needle.length
        val afterOk = afterIndex >= haystack.length || !haystack[afterIndex].isLetter()
        if (beforeOk && afterOk) return true
        index = haystack.indexOf(needle, index + 1)
    }
    return false
}

private fun containsAnyKeyword(text: String, keywords: List<String>): Boolean {
    val haystack = normalizeKeyword(text)
    return keywords.any { containsNormalizedKeyword(haystack, it) }
}

private fun isTaxRow(text: String): Boolean = containsAnyKeyword(text, TAX_KEYWORDS)
private fun isSubtotalRow(text: String): Boolean = containsAnyKeyword(text, SUBTOTAL_KEYWORDS)
private fun isDiscountRow(text: String): Boolean = containsAnyKeyword(text, DISCOUNT_KEYWORDS)
private fun isPaymentRow(text: String): Boolean = containsAnyKeyword(text, PAYMENT_KEYWORDS)
private fun isDepositRow(text: String): Boolean = containsAnyKeyword(text, DEPOSIT_KEYWORDS)
private fun isHeaderRow(text: String): Boolean =
    containsAnyKeyword(text, HEADER_KEYWORDS) || isTaxIdRow(text)
private fun isTaxIdRow(text: String): Boolean = containsAnyKeyword(text, TAX_ID_KEYWORDS)
private fun isRoundingRow(text: String): Boolean = containsAnyKeyword(text, ROUNDING_KEYWORDS)

// İndirim toplamı ("TOPLAM İNDİRİM", "Total savings") ve vergi numarası satırı toplam değildir.
// Türk fişlerindeki kısaltma "TOP *45,00" yalnızca satır başındaysa toplamdır; "Tip Top Bread" ürün adıdır.
private val TURKISH_TOP_PREFIX = Regex("""^[^\p{L}\d]*TOP(?!\p{L})""")

private fun isTotalRow(text: String): Boolean =
    (containsAnyKeyword(text, TOTAL_POSITIVE_KEYWORDS) || TURKISH_TOP_PREFIX.containsMatchIn(normalizeForMatch(text))) &&
            !containsAnyKeyword(text, TOTAL_HARD_MASK_KEYWORDS) &&
            !isDiscountRow(text) &&
            !isTaxIdRow(text)

private fun groupIntoRows(lines: List<OcrLine>): List<OcrRow> {
    if (lines.isEmpty()) return emptyList()

    val sorted = lines.sortedWith(compareBy<OcrLine> { it.centerY }.thenBy { it.left })
    val groups = mutableListOf<MutableList<OcrLine>>()

    for (line in sorted) {
        val target = groups.firstOrNull { group ->
            val reference = group.first()
            val tolerance = max(6f, max(reference.height, line.height) * 0.6f)
            abs(reference.centerY - line.centerY) <= tolerance
        }
        if (target != null) target.add(line) else groups.add(mutableListOf(line))
    }

    return groups
        .map { group -> OcrRow(group.sortedBy { it.left }) }
        .sortedBy { it.top }
}

private fun totalKeywordScore(text: String): Float = when {
    containsAnyKeyword(
        text,
        listOf(
            "GENEL TOPLAM", "GRAND TOTAL", "ZU ZAHLEN", "AMOUNT DUE",
            "BALANCE DUE", "TOTAL TTC", "NET A PAYER", "GESAMTBETRAG",
            "VALOR A PAGAR", "TOTAL A PAGAR", "DO ZAPŁATY", "DO ZAPLATY", "TOTALE COMPLESSIVO",
            "INVOICE TOTAL", "TOTAL PAYABLE", "AMOUNT PAYABLE", "NET PAYABLE", "RECHNUNGSBETRAG",
            "ZAHLBETRAG", "MONTANT TTC", "A PAYER", "TE BETALEN", "TOTALE FATTURA", "TOTALE DA PAGARE",
            "IMPORTE TOTAL", "K ÚHRADĚ", "FIZETENDŐ", "DE PLATĂ", "ΠΛΗΡΩΤΕΟ", "ΓΕΝΙΚΟ ΣΥΝΟΛΟ",
            "ATT BETALA", "Å BETALE", "AT BETALE", "MAKSETTAVA", "請求金額", "청구금액",
            "应付", "應付", "应收", "應收", "ÖDƏNİLƏCƏK"
        )
    ) -> 30f

    containsAnyKeyword(
        text,
        listOf(
            "TOPLAM", "TOP", "TOTAL", "SUMME", "GESAMT", "TOTALE", "IMPORTE", "ÖDENECEK", "ODENECEK", "SUMA", "RAZEM",
            "TOTAAL", "TOTALT", "SUMMA", "I ALT", "YHTEENSÄ", "CELKEM", "ÖSSZESEN", "ΣΥΝΟΛΟ", "SYNOLO",
            "合计", "总计", "總計", "合計", "합계", "CƏMİ", "YEKUN"
        )
    ) -> 20f

    else -> 10f
}

private fun findTotalCandidate(rows: List<OcrRow>, currency: CurrencyInfo): TotalCandidate? {
    if (rows.isEmpty()) return null

    val pageTop = rows.minOf { it.top }
    val pageBottom = rows.maxOf { it.bottom }
    val pageHeight = max(1, pageBottom - pageTop).toFloat()
    val maxHeight = max(1, rows.maxOf { it.height }).toFloat()

    var best: TotalCandidate? = null

    rows.forEachIndexed { index, row ->
        if (!isTotalRow(row.text)) return@forEachIndexed

        val token = extractMoneyTokens(row, currency, allowPlainIntegers = true)
            .maxByOrNull { it.rightX }
            ?: rows.getOrNull(index + 1)
                ?.takeIf { !isNonItemRow(it.text) }
                ?.let { next -> extractMoneyTokens(next, currency, allowPlainIntegers = true).maxByOrNull { it.rightX } }
            ?: return@forEachIndexed

        val positionScore = (((row.centerY - pageTop) / pageHeight).coerceIn(0f, 1f)) * 100f
        val heightScore = (row.height / maxHeight).coerceIn(0f, 1f) * 30f
        val keywordScore = totalKeywordScore(row.text)
        val amountScore = (min(abs(token.signedValue), 1_000_000.0) / 1_000_000.0 * 2.0).toFloat()
        val score = positionScore + heightScore + keywordScore + amountScore

        if (best == null || score > best!!.score) {
            best = TotalCandidate(abs(token.signedValue), row, score)
        }
    }

    return best
}

private fun isNonItemRow(text: String): Boolean =
    isTotalRow(text) ||
            isTaxRow(text) ||
            isSubtotalRow(text) ||
            isDiscountRow(text) ||
            isPaymentRow(text) ||
            isHeaderRow(text) ||
            isRoundingRow(text)

private fun extractTaxAmount(rows: List<OcrRow>, currency: CurrencyInfo): Double {
    val taxRows = rows.filter {
        isTaxRow(it.text) && !isSubtotalRow(it.text) && !isDiscountRow(it.text) && !isHeaderRow(it.text)
    }
    if (taxRows.isEmpty()) return 0.0

    val totalTaxRow = taxRows.lastOrNull { row ->
        containsAnyKeyword(row.text, listOf("TOPLAM", "TOTAL", "SUMME", "GESAMT", "SUMA", "TOTAAL", "CELKEM", "ÖSSZESEN", "I ALT", "YHTEENSÄ", "ΣΥΝΟΛΟ", "CƏMİ"))
    }
    if (totalTaxRow != null) {
        val token = extractMoneyTokens(totalTaxRow, currency, allowPlainIntegers = true)
            .maxByOrNull { it.rightX }
        if (token != null) return roundMoney(abs(token.signedValue), currency.fractionDigits)
    }

    val values = taxRows.mapNotNull { row ->
        extractMoneyTokens(row, currency, allowPlainIntegers = true)
            .maxByOrNull { it.rightX }
            ?.let { abs(it.signedValue) }
    }.filter { it > 0.0 }

    return roundMoney(values.sum(), currency.fractionDigits)
}

private fun extractDiscountAmount(rows: List<OcrRow>, currency: CurrencyInfo): Double {
    val values = rows.filter { isDiscountRow(it.text) }.mapNotNull { row ->
        extractMoneyTokens(row, currency, allowPlainIntegers = true)
            .maxByOrNull { it.rightX }
            ?.let { abs(it.signedValue) }
    }.filter { it > 0.0 }

    return roundMoney(values.sum(), currency.fractionDigits)
}

private fun extractQuantity(text: String): Double? {
    val match = QUANTITY_VALUE_REGEX.find(text) ?: return null
    return parseLooseDecimal(match.groupValues[1])
}

private fun extractUnitPrice(tokens: List<MoneyToken>, lineToken: MoneyToken): Double? {
    val candidate = tokens
        .filter { it !== lineToken && abs(it.value - lineToken.value) > 0.0001 && it.value > 0.0 }
        .maxByOrNull { it.rightX }
    return candidate?.value
}

private fun cleanItemName(text: String): String {
    var name = text
    name = PERCENT_REGEX.replace(name, " ")
    name = CURRENCY_NAME_REGEX.replace(name, " ")
    name = NUMBER_TOKEN.replace(name, " ")
    name = UNIT_TOKEN_REGEX.replace(name, " ")
    name = LONE_X_REGEX.replace(name, " ")
    name = Regex("""[*#:;()\[\]{}]+""").replace(name, " ")
    name = Regex("""\s+""").replace(name, " ").trim(' ', '-', '.', ',', '/')
    return name.take(48)
}

// "1,250 KG X 39,90" gibi miktar × birim fiyat parçası
private val QUANTITY_TIMES_PRICE_REGEX = Regex(
    """(?iu)(?<![\d])\d+(?:[.,]\d+)?\s*(?:KG|GR|ADET|AD|LT|L)?\s*[x×]\s*\d+(?:[.,]\d+)?"""
)

// Kuruşlu tutar ("*1.049,00", "45,00 TL")
private val PRICE_WITH_DECIMALS_REGEX = Regex(
    """(?<![\d])\d{1,3}(?:[.,'’]\d{3})*[.,]\d{2}(?![\d])"""
)

/**
 * Fiş satırından ortak fiyat listesine yazılacak ürün adı: KDV oranı, tutarlar, miktar × fiyat ve
 * işaretler çıkar; boy/miktar ("1 LT", "10LU", "500 GR") kalır, çünkü fiyatı onlar belirler.
 */
internal fun priceListName(text: String): String {
    var name = PERCENT_REGEX.replace(text, " ")
    name = QUANTITY_TIMES_PRICE_REGEX.replace(name, " ")
    name = PRICE_WITH_DECIMALS_REGEX.replace(name, " ")
    name = CURRENCY_NAME_REGEX.replace(name, " ")
    name = Regex("""[*#:;()\[\]{}]+""").replace(name, " ")
    name = Regex("""\s+""").replace(name, " ").trim(' ', '-', '.', ',', '/')
    return name.take(60)
}

private fun looksLikeProductName(name: String): Boolean {
    if (name.length < 2) return false
    if (name.count { it.isLetter() } < 2) return false
    return true
}

private fun extractItems(rows: List<OcrRow>, currency: CurrencyInfo): ItemExtraction {
    val items = mutableListOf<ReceiptItem>()
    var pendingName: String? = null
    var pendingLabel: String? = null
    var negativeDiscount = 0.0

    for (row in rows) {
        val text = row.text
        if (text.isBlank()) continue

        if (isNonItemRow(text)) {
            pendingName = null
            continue
        }

        val tokens = extractMoneyTokens(row, currency, allowPlainIntegers = false)
        val lineToken = tokens.maxByOrNull { it.rightX }
        val cleaned = cleanItemName(text)

        if (lineToken == null) {
            if (looksLikeProductName(cleaned)) {
                pendingName = cleaned
                pendingLabel = priceListName(text)
            }
            continue
        }

        val amount = roundMoney(lineToken.signedValue, currency.fractionDigits)

        if (amount < 0.0 && !isDepositRow(text)) {
            negativeDiscount += abs(amount)
            pendingName = null
            continue
        }

        val ownName = if (looksLikeProductName(cleaned)) cleaned else null
        val name = ownName ?: pendingName
        val label = if (ownName != null) priceListName(text) else pendingLabel

        if (name == null) {
            pendingName = null
            continue
        }

        items += ReceiptItem(
            name = name,
            amount = amount,
            quantity = extractQuantity(text),
            unitPrice = extractUnitPrice(tokens, lineToken),
            isDeposit = isDepositRow(text),
            priceLabel = label?.takeIf { looksLikeProductName(it) }
        )
        pendingName = null
    }

    return ItemExtraction(items, roundMoney(negativeDiscount, currency.fractionDigits))
}

private const val AMOUNT_TOLERANCE = 0.02

private fun amountsMatch(first: Double, second: Double): Boolean =
    abs(first - second) <= AMOUNT_TOLERANCE

private fun findSubset(items: List<ReceiptItem>, target: Double): List<ReceiptItem>? {
    if (items.isEmpty() || items.size > 32) return null

    val values = items.map { it.amount }
    val size = values.size
    val half = size / 2

    fun buildSubsets(start: Int, end: Int): List<Pair<Double, Long>> {
        val count = end - start
        val totalMasks = 1 shl count
        val result = ArrayList<Pair<Double, Long>>(totalMasks)
        for (mask in 0 until totalMasks) {
            var sum = 0.0
            for (bit in 0 until count) {
                if (mask and (1 shl bit) != 0) sum += values[start + bit]
            }
            result.add(sum to mask.toLong())
        }
        return result
    }

    fun lowerBound(list: List<Pair<Double, Long>>, key: Double): Int {
        var low = 0
        var high = list.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (list[middle].first < key) low = middle + 1 else high = middle
        }
        return low
    }

    val left = buildSubsets(0, half)
    val right = buildSubsets(half, size).sortedBy { it.first }

    for ((leftSum, leftMask) in left) {
        val needed = target - leftSum
        val startIndex = lowerBound(right, needed)
        for (offset in -4..4) {
            val rightIndex = startIndex + offset
            if (rightIndex !in right.indices) continue
            val rightPair = right[rightIndex]
            if (!amountsMatch(leftSum + rightPair.first, target)) continue

            val subset = mutableListOf<ReceiptItem>()
            for (bit in 0 until half) {
                if (leftMask and (1L shl bit) != 0L) subset.add(items[bit])
            }
            for (bit in 0 until (size - half)) {
                if (rightPair.second and (1L shl bit) != 0L) subset.add(items[half + bit])
            }
            if (subset.isNotEmpty()) return subset
        }
    }

    return null
}

private fun repairSingleItemAmount(
    items: List<ReceiptItem>,
    target: Double,
    fractionDigits: Int
): List<ReceiptItem>? {
    if (items.isEmpty()) return null

    val replacements = mapOf(
        '0' to listOf('8', '6'),
        '1' to listOf('7'),
        '5' to listOf('6'),
        '6' to listOf('5'),
        '7' to listOf('1'),
        '8' to listOf('0'),
        '9' to listOf('0')
    )
    val currentSum = items.sumOf { it.amount }

    for ((index, item) in items.withIndex()) {
        val formatted = String.format(Locale.US, "%.${fractionDigits.coerceIn(0, 4)}f", abs(item.amount))
        val variants = mutableSetOf<Double>()

        for (position in formatted.indices) {
            val alternatives = replacements[formatted[position]] ?: continue
            for (alternative in alternatives) {
                val candidate = formatted.substring(0, position) + alternative + formatted.substring(position + 1)
                candidate.toDoubleOrNull()?.let { if (it > 0.0) variants.add(it) }
            }
        }

        for (variant in variants) {
            val newAmount = if (item.amount < 0.0) -variant else variant
            if (!amountsMatch(currentSum - item.amount + newAmount, target)) continue

            val copy = items.toMutableList()
            copy[index] = item.copy(amount = newAmount)
            return copy
        }
    }

    return null
}

private fun resolveTotal(
    totalAmount: Double?,
    items: List<ReceiptItem>,
    taxAmount: Double,
    discountAmount: Double,
    currency: CurrencyInfo
): ReceiptResolution {
    val digits = currency.fractionDigits
    val normalizedItems = items.map { it.copy(amount = roundMoney(it.amount, digits)) }
    val itemsSum = roundMoney(normalizedItems.sumOf { it.amount }, digits)

    if (totalAmount == null) {
        return ReceiptResolution(
            totalAmount = if (normalizedItems.isEmpty()) null else itemsSum,
            calculatedItemsSum = itemsSum,
            validationStatus = ValidationStatus.NEEDS_REVIEW,
            items = normalizedItems
        )
    }

    val target = roundMoney(abs(totalAmount), digits)

    val directOk = amountsMatch(itemsSum, target)
    val taxOk = amountsMatch(itemsSum + taxAmount, target)
    val discountOk = amountsMatch(itemsSum - discountAmount, target)
    val combinedOk = amountsMatch(itemsSum - discountAmount + taxAmount, target)

    if (directOk || taxOk || discountOk || combinedOk) {
        return ReceiptResolution(
            totalAmount = target,
            calculatedItemsSum = itemsSum,
            validationStatus = ValidationStatus.EXACT_MATCH,
            items = normalizedItems
        )
    }

    val subsetTargets = listOf(
        target,
        target + discountAmount,
        target - taxAmount,
        target + discountAmount - taxAmount
    )

    for (subsetTarget in subsetTargets) {
        if (findSubset(normalizedItems, subsetTarget) != null) {
            return ReceiptResolution(
                totalAmount = target,
                calculatedItemsSum = itemsSum,
                validationStatus = ValidationStatus.TOTAL_FOUND_PARTIAL_ITEMS,
                items = normalizedItems
            )
        }
    }

    val repairedItems = repairSingleItemAmount(normalizedItems, target, digits)
    if (repairedItems != null) {
        return ReceiptResolution(
            totalAmount = target,
            calculatedItemsSum = roundMoney(repairedItems.sumOf { it.amount }, digits),
            validationStatus = ValidationStatus.EXACT_MATCH,
            items = repairedItems
        )
    }

    return ReceiptResolution(
        totalAmount = target,
        calculatedItemsSum = itemsSum,
        validationStatus = ValidationStatus.NEEDS_REVIEW,
        items = normalizedItems
    )
}

private fun repairNumericTokens(lines: List<OcrLine>): List<OcrLine> = lines.map { line ->
    val repaired = AMBIGUOUS_NUMERIC_TOKEN.replace(line.text) { match ->
        match.value.map { character -> AMBIGUOUS_DIGIT_REPAIR[character] ?: character }
            .joinToString(separator = "")
    }
    if (repaired == line.text) line else line.copy(text = repaired)
}

private fun rawTextToLines(rawText: String): List<OcrLine> =
    rawText.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .mapIndexed { index, text ->
            OcrLine(
                text = text,
                left = 0,
                top = index * 24,
                right = max(1, text.length) * 10,
                bottom = index * 24 + 24
            )
        }

private fun detectKnownMerchantEntry(text: String): KnownMerchant? {
    val normalized = normalizeForMatch(text)
    // "www.a101.com.tr" gibi adreslerde nokta/eğik çizgi kelime sınırı sayılır.
    val spaced = normalized.replace('.', ' ').replace('/', ' ')
    return KNOWN_MERCHANTS.firstOrNull { entry ->
        entry.tokens.any { containsToken(normalized, it) || containsToken(spaced, it) }
    }
}

private fun detectKnownMerchant(text: String): String? = detectKnownMerchantEntry(text)?.name

/** Fiş metninde bilinen bir market zinciri varsa kimliğini döndürür ("bim", "migros"…). */
fun detectMarketChainId(text: String): String? =
    text.lines().asSequence().mapNotNull { detectKnownMerchantEntry(it)?.chainId }.firstOrNull()

/** Bir market zincirinin fişte ve seste tanınan yazımları ("MİGROS", "MIGROS JET"…); bilinmiyorsa boş. */
fun marketChainTokens(chainId: String): List<String> =
    KNOWN_MERCHANTS.filter { it.chainId == chainId }.flatMap { it.tokens }

private val TURKISH_LETTERS = Regex("[ÇĞİÖŞÜçğıöşü]")
private val TURKISH_LOCALE: Locale = Locale.forLanguageTag("tr-TR")

private fun cleanMerchantName(rawName: String): String {
    val withoutSuffix = LEGAL_SUFFIX_REGEX.replace(CJK_LEGAL_SUFFIX_REGEX.replace(rawName, " "), " ")
    val cleaned = Regex("""\s+""").replace(withoutSuffix, " ")
        .split(" ")
        .filter { word -> word.any { it.isLetterOrDigit() } }
        .joinToString(" ")
        .trim(' ', '-', '.', ',', '/')
    if (cleaned.isEmpty()) return ""

    // Türkçe harf varsa Türkçe büyük/küçük harf kuralı: "GIDA" → "Gıda", "ŞTİ" → "Şti" (ROOT ile "i̇" bozuk çıkar).
    val caseLocale = if (TURKISH_LETTERS.containsMatchIn(cleaned)) TURKISH_LOCALE else Locale.ROOT
    return cleaned.split(" ")
        .joinToString(" ") { word ->
            word.lowercase(caseLocale).replaceFirstChar { character ->
                if (character.isLowerCase()) character.titlecase(caseLocale) else character.toString()
            }
        }
}

/** Fişin başındaki satırlardan mağaza adını okur; bulamazsa null döner. */
private fun extractMerchantOrNull(
    rows: List<OcrRow>,
    currency: CurrencyInfo
): String? {
    // Önce bilinen zincirler: başlıkta logo/karşılama satırı, adres ya da "A101" gibi rakamlı ad olabilir,
    // alt bilgide de web adresi ("www.a101.com.tr") yazar.
    val known = (rows.take(12) + rows.takeLast(8)).firstNotNullOfOrNull { detectKnownMerchant(it.text) }
    if (known != null) return known

    for (row in rows.take(8)) {
        val text = row.text.trim()
        if (text.length < 3) continue
        if (isNonItemRow(text)) continue
        if (extractMoneyTokens(row, currency, allowPlainIntegers = false).isNotEmpty()) continue
        if (text.count { it.isDigit() } > text.length / 2) continue
        if (text.count { it.isLetter() } < 2) continue

        val cleaned = cleanMerchantName(text)
        if (cleaned.isNotBlank()) return cleaned
    }
    return null
}

private fun detectCategory(text: String): TransactionCategory {
    val normalized = normalizeForMatch(text)

    val grocery = listOf(
        "GROCERY", "SUPERMARKET", "SÜPERMARKET", "MARKET", "WALMART", "TARGET",
        "TESCO", "ALDI", "LIDL", "COSTCO", "KROGER", "CARREFOUR", "SPAR",
        "MERCADONA", "MIGROS", "MİGROS", "BIM", "BİM", "A101", "SOK", "ŞOK",
        "GIDA", "FOOD", "SEKER", "ŞEKER",
        "SUPERMERCADO", "HIPERMERCADO", "ATACAD", "HORTIFRUTI", "BIEDRONKA", "ŻABKA", "ZABKA",
        "STOKROTKA", "LEWIATAN", "SPOŻYWCZ", "SPOZYWCZ",
        "ESSELUNGA", "CONAD", "EUROSPIN", "COOP", "SUPERMERCATO", "IPERMERCATO", "ALIMENTARI"
    )
    val fuel = listOf(
        "GAS", "FUEL", "PETROL", "SHELL", "BP", "EXXON", "MOBIL", "CHEVRON",
        "OPET", "AKARYAKIT", "BENZIN", "BENZİN", "DIESEL", "MOTORIN", "LPG",
        "STATION", "ISTASYON", "İSTASYON",
        "COMBUSTIVEL", "COMBUSTÍVEL", "ETANOL", "IPIRANGA", "PETROBRAS", "ORLEN", "PALIWO", "PALIWA",
        "CARBURANT", "GASOLIO", "TAMOIL", "DISTRIBUTORE"
    )
    val bills = listOf(
        "UTILITY", "ELECTRIC", "WATER", "POWER", "ENERGY", "BILL", "FATURA",
        "TELEKOM", "INTERNET", "PHONE", "MOBILE", "ELEKTRIK", "DOGALGAZ",
        "SU FATURASI", "BOLLETTA"
    )
    val dining = listOf(
        "RESTAURANT", "DINING", "CAFE", "COFFEE", "BISTRO", "STARBUCKS",
        "MCDONALD", "BURGER KING", "KFC", "SUBWAY", "DOMINO", "PIZZA", "PUB",
        "BAR", "BAKERY", "RESTORAN", "LOKANTA", "KAHVE", "YEMEK",
        "RISTORANTE", "TRATTORIA", "OSTERIA", "PASTICCERIA", "GELATERIA"
    )
    val rent = listOf("RENT", "DUES", "LEASE", "HOUSING", "APARTMENT", "PROPERTY", "KIRA", "AIDAT", "AFFITTO", "CONDOMINIO")

    return when {
        grocery.any { normalized.contains(normalizeForMatch(it)) } -> TransactionCategory.DINING
        fuel.any { normalized.contains(normalizeForMatch(it)) } -> TransactionCategory.TRANSPORT
        bills.any { normalized.contains(normalizeForMatch(it)) } -> TransactionCategory.HOUSING
        dining.any { normalized.contains(normalizeForMatch(it)) } -> TransactionCategory.DINING
        rent.any { normalized.contains(normalizeForMatch(it)) } -> TransactionCategory.HOUSING
        else -> TransactionCategory.GENERAL
    }
}

private fun detectPaymentMethod(text: String): PaymentMethod =
    detectPaymentMethodOrNull(text) ?: PaymentMethod.CREDIT_CARD

/** Fişte nakit ya da banka kartı açıkça yazıyorsa onu, yazmıyorsa null döner. */
private fun detectPaymentMethodOrNull(text: String): PaymentMethod? {
    val normalized = normalizeForMatch(text)
    val cash = listOf(
        "CASH", "NAKİT", "NAKIT", "EFEKTIV", "ESPECIES", "EFECTIVO", "CONTANT", "PEŞİN", "PESIN",
        "DINHEIRO", "GOTÓWKA", "GOTOWKA"
    )
    val debit = listOf(
        "DEBIT", "DÉBITO", "BANKA KARTI", "BANK CARD", "EC-KARTE", "CARTE BANCAIRE", "GIROCARD", "DEBETOWA", "BANCOMAT"
    )

    // Kısa ya da başka kelimenin içinde geçebilen işaretler ("PIN" ⊂ "SHOPPING") kelime olarak aranır.
    val cashWords = listOf(
        "KONTANT", "ESPÈCES", "ESPECES", "NUMERAR", "NUMERÁRIO", "HOTOVOST", "KÉSZPÉNZ", "KÄTEINEN",
        "ΜΕΤΡΗΤΑ", "NAĞD", "现金", "現金", "현금"
    )
    val debitWords = listOf(
        "PIN", "BANCONTACT", "DANKORT", "BANKKORT", "PANKKIKORTTI", "MULTIBANCO", "EFTPOS", "NETS",
        "MAESTRO", "BANKKÁRTYA", "KARTA DEBETOWA", "TARJETA DE DÉBITO"
    )

    return when {
        cash.any { normalized.contains(normalizeForMatch(it)) } -> PaymentMethod.CASH
        containsAnyKeyword(text, cashWords) -> PaymentMethod.CASH
        debit.any { normalized.contains(normalizeForMatch(it)) } -> PaymentMethod.DEBIT_CARD
        containsAnyKeyword(text, debitWords) -> PaymentMethod.DEBIT_CARD
        else -> null
    }
}

// -----------------------------------------------------------------------------
// SAF METİN AYRIŞTIRICI
// -----------------------------------------------------------------------------

class ReceiptTextAnalyzer(private val locale: Locale = Locale.getDefault()) {

    fun analyze(rawText: String): ReceiptScanResult = analyze(rawTextToLines(rawText))

    fun analyze(lines: List<OcrLine>): ReceiptScanResult {
        val cleanedLines = lines.filter { it.text.isNotBlank() }
        val primary = analyzeInternal(cleanedLines)

        if (primary.validationStatus == ValidationStatus.EXACT_MATCH) return primary

        val repairedLines = repairNumericTokens(cleanedLines)
        if (repairedLines == cleanedLines) return primary

        val secondary = analyzeInternal(repairedLines)
        return when {
            secondary.validationStatus == ValidationStatus.EXACT_MATCH -> secondary
            primary.totalAmount == null && secondary.totalAmount != null -> secondary
            primary.validationStatus == ValidationStatus.NEEDS_REVIEW &&
                    secondary.validationStatus == ValidationStatus.TOTAL_FOUND_PARTIAL_ITEMS -> secondary
            else -> primary
        }
    }

    private fun analyzeInternal(lines: List<OcrLine>): ReceiptScanResult {
        val rows = groupIntoRows(lines)
        val rawText = lines.joinToString(separator = "\n") { it.text.trim() }
        val fullText = rows.joinToString(separator = "\n") { it.text }
        val currency = CurrencyDetector.detect(fullText, locale)

        val totalCandidate = findTotalCandidate(rows, currency)
        val extraction = extractItems(rows, currency)
        val taxAmount = extractTaxAmount(rows, currency)
        val keywordDiscount = extractDiscountAmount(rows, currency)
        val discountAmount = roundMoney(
            keywordDiscount + extraction.negativeDiscount,
            currency.fractionDigits
        )

        val resolution = resolveTotal(
            totalAmount = totalCandidate?.amount,
            items = extraction.items,
            taxAmount = taxAmount,
            discountAmount = discountAmount,
            currency = currency
        )

        val category = detectCategory("$fullText\n$rawText")
        val detectedMerchant = extractMerchantOrNull(rows, currency)
        val merchant = detectedMerchant ?: category.label
        val paymentMethod = detectPaymentMethod(fullText)
        val paymentMethodDetected = detectPaymentMethodOrNull(fullText) != null

        return ReceiptScanResult(
            merchantName = merchant,
            currencyCode = currency.code,
            currencySymbol = currency.symbol,
            items = resolution.items,
            totalAmount = resolution.totalAmount,
            calculatedItemsSum = resolution.calculatedItemsSum,
            taxAmount = taxAmount,
            discountAmount = discountAmount,
            validationStatus = resolution.validationStatus,
            suggestedCategory = category,
            paymentMethod = paymentMethod,
            rawText = rawText,
            currencyDetected = currency.detected,
            merchantDetected = detectedMerchant != null,
            paymentMethodDetected = paymentMethodDetected,
            chainId = KNOWN_MERCHANTS.firstOrNull { it.name == detectedMerchant }?.chainId
                ?.takeUnless { it in TURKISH_CHAIN_IDS && currency.detected && currency.code != "TRY" }
        )
    }
}

/** ML Kit bağımlılığı olmadan ham metni ayrıştırır. */
fun parseReceiptText(rawText: String): ReceiptScanResult =
    ReceiptTextAnalyzer().analyze(rawText)

/**
 * Fişten okunan toplamı tutar alanına yazılacak metne çevirir.
 *
 * Alan, [parseMoneyInput] ile ülke tercihinin ayıracına göre okunur. Bu yüzden çağıranlar
 * `CurrencyPreference.locale` ve `grouping = false` verir: binlik ayıracı olmayan "1500" ya da
 * "1234,56" her ülkede tek anlamlıdır (eskiden JPY'de "1.500" tutar alanında 1,5 oluyordu).
 */
fun formatDetectedAmount(
    amount: Double?,
    fractionDigits: Int = 2,
    locale: Locale = Locale.forLanguageTag("tr-TR"),
    grouping: Boolean = true
): String? {
    val value = amount ?: return null
    val digits = fractionDigits.coerceIn(0, 4)
    val pattern = if (digits == 0) "#,##0" else "#,##0.${"0".repeat(digits)}"
    val symbols = DecimalFormatSymbols(locale)
    return DecimalFormat(pattern, symbols).apply {
        roundingMode = RoundingMode.HALF_UP
        isGroupingUsed = grouping
    }.format(value)
}

// -----------------------------------------------------------------------------
// GÖRÜNTÜ HAZIRLIĞI VE ML KIT
// -----------------------------------------------------------------------------

private const val OCR_LONG_SIDE = 1800
private const val OCR_MIN_SIDE = 3

private val receiptRecognizer: TextRecognizer by lazy {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
}

// CJK modelleri Play Services ile ilk kullanımda indirilir; hazır değilse Latin modele düşülür.
private val japaneseRecognizer: TextRecognizer by lazy {
    TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
}
private val koreanRecognizer: TextRecognizer by lazy {
    TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
}
private val chineseRecognizer: TextRecognizer by lazy {
    TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
}

private fun recognizerFor(script: ReceiptScript): TextRecognizer = when (script) {
    ReceiptScript.LATIN -> receiptRecognizer
    ReceiptScript.JAPANESE -> japaneseRecognizer
    ReceiptScript.KOREAN -> koreanRecognizer
    ReceiptScript.CHINESE -> chineseRecognizer
}

/** Uygulama dili, ülke tercihi ve ana para birimine göre fiş yazı sistemi. */
internal fun currentReceiptScript(): ReceiptScript = ReceiptScript.choose(
    language = Strings.locale.language,
    region = CurrencyPreference.locale.country,
    currencyCode = CurrencyPreference.main.code
)

private val warmedScripts: MutableSet<ReceiptScript> = ConcurrentHashMap.newKeySet()

// minSdk 26'dır; platform ExifInterface InputStream yapıcısını API 24'ten beri destekler.
@SuppressLint("ExifInterface")
internal suspend fun decodeOrientedBitmap(context: Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver

            val orientation = resolver.openInputStream(uri)?.use { stream ->
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            } ?: android.media.ExifInterface.ORIENTATION_UNDEFINED

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            val longestSide = max(bounds.outWidth, bounds.outHeight)
            while (longestSide / sampleSize > OCR_LONG_SIDE * 2) {
                sampleSize *= 2
            }

            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = sampleSize }
                )
            } ?: return@withContext null

            applyExifOrientation(decoded, orientation)
        } catch (exception: Exception) {
            null
        }
    }

// minSdk 26'dır; AndroidX ExifInterface bağımlılığı eklemeye gerek yoktur.
@SuppressLint("ExifInterface")
private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return source
    }

    return try {
        val transformed = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )
        if (transformed !== source) source.recycle()
        transformed
    } catch (exception: Exception) {
        source
    }
}

private fun scaleForOcr(source: Bitmap): Bitmap {
    val longestSide = max(source.width, source.height)
    if (longestSide <= OCR_LONG_SIDE) return source

    val ratio = OCR_LONG_SIDE.toFloat() / longestSide
    val targetWidth = max(1, (source.width * ratio).roundToInt())
    val targetHeight = max(1, (source.height * ratio).roundToInt())
    return source.scale(targetWidth, targetHeight, filter = true)
}

/** Soluk termal fişleri yüksek kontrastlı gri tonlamaya çevirir. */
fun enhanceForOcr(source: Bitmap): Bitmap {
    if (source.width < OCR_MIN_SIDE || source.height < OCR_MIN_SIDE) return source

    val grayscale = ColorMatrix().apply { setSaturation(0f) }
    val contrast = ColorMatrix(
        floatArrayOf(
            1.8f, 0f, 0f, 0f, -102f,
            0f, 1.8f, 0f, 0f, -102f,
            0f, 0f, 1.8f, 0f, -102f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    grayscale.postConcat(contrast)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(grayscale)
    }

    val output = createBitmap(source.width, source.height)
    output.applyCanvas { drawBitmap(source, 0f, 0f, paint) }
    return output
}

/**
 * Seçili yazı sisteminin istemcisini ısıtır. CJK modelinde bu çağrı aynı zamanda
 * Play Services model indirmesini başlatır; böylece ilk taramaya kadar hazır olur.
 */
private fun warmUpRecognizer(script: ReceiptScript = currentReceiptScript()) {
    if (!warmedScripts.add(script)) return

    val bitmap = createBitmap(32, 32)
    try {
        recognizerFor(script).process(InputImage.fromBitmap(bitmap, 0))
            .addOnCompleteListener { bitmap.recycle() }
    } catch (exception: Exception) {
        bitmap.recycle()
    }
}

/** Kamera açılmadan önce ML Kit istemcisini ısıtır. */
fun warmUpReceiptOcr() {
    warmUpRecognizer()
}

/**
 * Metni seçili yazı sistemiyle okur. CJK modeli henüz indirilmediyse veya hata verirse
 * Latin model ile tekrar dener; tarama hiçbir zaman bu yüzden başarısız olmaz.
 */
private suspend fun recognizeText(bitmap: Bitmap, script: ReceiptScript = currentReceiptScript()): Text {
    if (script == ReceiptScript.LATIN) return recognizeWith(receiptRecognizer, bitmap)
    return try {
        recognizeWith(recognizerFor(script), bitmap)
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Log.w("ReceiptOcr", "$script modeli kullanılamadı, Latin modele geçiliyor", exception)
        recognizeWith(receiptRecognizer, bitmap)
    }
}

private suspend fun recognizeWith(recognizer: TextRecognizer, bitmap: Bitmap): Text =
    suspendCancellableCoroutine { continuation ->
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                if (continuation.isActive) continuation.resume(text)
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWith(Result.failure(error))
            }
    }

/** ML Kit çıktısını koordinatlı satır modeline dönüştürür. */
fun Text.toOcrLines(): List<OcrLine> {
    val lines = mutableListOf<OcrLine>()
    for (block in textBlocks) {
        for (line in block.lines) {
            val box = line.boundingBox ?: continue
            val content = line.text.trim()
            if (content.isEmpty()) continue
            lines.add(OcrLine(content, box.left, box.top, box.right, box.bottom))
        }
    }
    return lines
}

private suspend fun prepareForOcr(context: Context, uri: Uri): Bitmap? {
    val decoded = decodeOrientedBitmap(context, uri) ?: return null

    return withContext(Dispatchers.Default) {
        val scaled = scaleForOcr(decoded)
        if (scaled !== decoded) decoded.recycle()

        val enhanced = enhanceForOcr(scaled)
        if (enhanced !== scaled) scaled.recycle()
        enhanced
    }
}

// -----------------------------------------------------------------------------
// OCR YÖNETİCİSİ
// -----------------------------------------------------------------------------

class ReceiptOcrManager(
    private val context: Context,
    locale: Locale = CurrencyPreference.locale
) {
    private val analyzer = ReceiptTextAnalyzer(locale)

    fun warmUp() {
        warmUpRecognizer()
    }

    suspend fun scan(uri: Uri): ReceiptAnalysisOutcome {
        val bitmap = try {
            prepareForOcr(context, uri)
        } catch (exception: Exception) {
            null
        } ?: return ReceiptAnalysisOutcome.Failure(
            txt(R.string.fotograf_cozulemedi_lutfen_yenid)
        )

        return try {
            val recognized = recognizeText(bitmap)
            val result = withContext(Dispatchers.Default) {
                analyzer.analyze(recognized.toOcrLines())
            }
            ReceiptAnalysisOutcome.Success(bitmap, result)
        } catch (exception: Exception) {
            ReceiptAnalysisOutcome.Failure(
                txt(R.string.fis_uzerindeki_metin_okunamadi)
            )
        }
    }

    suspend fun analyze(bitmap: Bitmap): ReceiptScanResult {
        val prepared = withContext(Dispatchers.Default) {
            val scaled = scaleForOcr(bitmap)
            val enhanced = enhanceForOcr(scaled)
            if (enhanced !== scaled && scaled !== bitmap) scaled.recycle()
            enhanced
        }

        return try {
            val recognized = recognizeText(prepared)
            withContext(Dispatchers.Default) {
                analyzer.analyze(recognized.toOcrLines())
            }
        } finally {
            if (prepared !== bitmap) prepared.recycle()
        }
    }

    suspend fun analyzeText(rawText: String): ReceiptScanResult =
        withContext(Dispatchers.Default) { analyzer.analyze(rawText) }
}

suspend fun analyzeReceipt(context: Context, uri: Uri): ReceiptAnalysisOutcome =
    ReceiptOcrManager(context).scan(uri)

suspend fun analyzeReceipt(context: Context, filePath: String): ReceiptAnalysisOutcome =
    analyzeReceipt(context, filePath.toUri())

suspend fun recognizeReceiptText(bitmap: Bitmap): String =
    recognizeText(bitmap).text

suspend fun analyzeReceiptFile(
    context: Context,
    file: File,
    locale: Locale = CurrencyPreference.locale
): ReceiptScanResult? {
    val manager = ReceiptOcrManager(context, locale)
    return when (val outcome = manager.scan(Uri.fromFile(file))) {
        is ReceiptAnalysisOutcome.Success -> {
            outcome.bitmap.recycle()
            outcome.result
        }
        is ReceiptAnalysisOutcome.Failure -> null
    }
}

/**
 * Fişten düzenleyiciye taşınan bilgiler. Yalnızca fişte gerçekten okunanlar doludur;
 * okunamayan alan null kalır ve düzenleyici kendi varsayılanını kullanır.
 */
data class ReceiptCapture(
    val file: File,
    val totalText: String?,
    val merchant: String? = null,
    val currencyCode: String? = null,
    val category: TransactionCategory? = null,
    val paymentMethod: PaymentMethod? = null,
    /** Ham tarama sonucu (ortak fiyat paylaşımı ve tarama hakkı için); OCR başarısızsa null. */
    val scan: ReceiptScanResult? = null
)

/** Tarama sonucunu düzenleyicinin güvenle kullanabileceği alanlara indirger. */
internal fun receiptCaptureOf(file: File, scan: ReceiptScanResult?, totalText: String?): ReceiptCapture {
    if (scan == null) return ReceiptCapture(file, totalText)
    return ReceiptCapture(
        file = file,
        totalText = totalText,
        merchant = scan.merchantName.trim().takeIf { scan.merchantDetected && it.isNotBlank() },
        // Uygulamanın desteklediği bir birimse ve fişte açıkça yazıyorsa taşınır.
        currencyCode = scan.currencyCode.takeIf {
            scan.currencyDetected && com.gokhan.goflows.data.currency.AppCurrency.fromCode(it) != null
        },
        category = scan.suggestedCategory.takeIf { it != TransactionCategory.GENERAL },
        paymentMethod = scan.paymentMethod.takeIf { scan.paymentMethodDetected },
        scan = scan
    )
}

suspend fun analyzeReceiptUri(
    context: Context,
    uri: Uri
): ReceiptCapture? {
    val file = createReceiptCacheFile(context, "gallery")
    val copied = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        file.exists() && file.length() > 0L
    }.getOrDefault(false)

    if (!copied) return null

    val scanResult = analyzeReceiptFile(context, file)
    val digits = scanResult?.let { result ->
        runCatching {
            Currency.getInstance(result.currencyCode).defaultFractionDigits
        }.getOrDefault(2).coerceIn(0, 4)
    } ?: 2

    val formattedTotal = formatDetectedAmount(
        amount = scanResult?.totalAmount,
        fractionDigits = digits,
        locale = CurrencyPreference.locale,
        grouping = false
    )

    return receiptCaptureOf(file, scanResult, formattedTotal)
}

// -----------------------------------------------------------------------------
// KAMERA VE TARAMA EKRANI
// -----------------------------------------------------------------------------

@Composable
fun ReceiptScanScreen(
    onClose: () -> Unit,
    onCaptured: (ReceiptCapture) -> Unit,
    onManualEntry: () -> Unit
) {
    ReceiptScanScreenContent(
        onClose = onClose,
        onCaptured = onCaptured,
        onManualEntry = onManualEntry
    )
}

/**
 * Raf etiketi fotoğrafı: fişle aynı kamera/belge tarayıcı altyapısı. Okunan satırlar
 * [onRead]'e verilir; metin hiç okunamazsa satır listesi boş gelir. Elle giriş yoktur.
 */
@Composable
fun LabelCaptureScreen(
    onClose: () -> Unit,
    onRead: (List<OcrLine>) -> Unit
) {
    val context = LocalContext.current
    ReceiptScanScreenContent(
        onClose = onClose,
        onCaptured = {},
        onManualEntry = onClose,
        processFile = { file ->
            val lines = recognizeLabelLines(context, file)
            // Etiket fotoğrafı saklanmaz; yalnızca okunan metin kullanılır.
            runCatching { file.delete() }
            onRead(lines)
        },
        analyzingText = txt(R.string.android_label_reading),
        hintText = txt(R.string.label_scan_hint),
        showManualEntry = false
    )
}

/**
 * Etiketteki satırları koordinatlarıyla okur. Önce fişteki iyileştirilmiş görüntüyle, rakam
 * çıkmazsa iyileştirmesiz görüntüyle dener (renkli etiketlerde kontrast ayarı yazıyı silebilir).
 */
suspend fun recognizeLabelLines(context: Context, file: File): List<OcrLine> {
    val decoded = runCatching { decodeOrientedBitmap(context, Uri.fromFile(file)) }.getOrNull()
        ?: return emptyList()
    val scaled = withContext(Dispatchers.Default) { scaleForOcr(decoded) }
    if (scaled !== decoded) decoded.recycle()
    return try {
        val enhanced = withContext(Dispatchers.Default) { enhanceForOcr(scaled) }
        val first = try {
            runCatching { recognizeText(enhanced).toOcrLines() }.getOrDefault(emptyList())
        } finally {
            if (enhanced !== scaled) enhanced.recycle()
        }
        if (first.any { line -> line.text.any { it.isDigit() } }) first
        else runCatching { recognizeText(scaled).toOcrLines() }.getOrDefault(emptyList()).ifEmpty { first }
    } finally {
        scaled.recycle()
    }
}

@Composable
private fun ReceiptScanScreenContent(
    onClose: () -> Unit,
    onCaptured: (ReceiptCapture) -> Unit,
    onManualEntry: () -> Unit,
    // Verilirse fiş analizi yerine çekilen dosya bununla işlenir (raf etiketi).
    processFile: (suspend (File) -> Unit)? = null,
    analyzingText: String? = null,
    hintText: String? = null,
    showManualEntry: Boolean = true
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var scannerLaunchedOnce by remember { mutableStateOf(false) }
    var useFallbackCamera by remember { mutableStateOf(false) }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    var retryToken by remember { mutableIntStateOf(0) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    // "Bir daha sorma" seçildiyse izin penceresi artık açılmaz; düğme uygulama ayarlarını açar.
    var cameraPermissionBlocked by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        cameraPermissionBlocked = !granted && activity != null &&
            !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }
    // Ayarlardan izin verilip geri dönülünce kamera kendiliğinden açılır.
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && !hasPermission &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            ) {
                hasPermission = true
                cameraPermissionBlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val processReceiptFile: (File) -> Unit = remember(context, onCaptured, coroutineScope, processFile) {
        { file ->
            if (!isAnalyzing && processFile != null) {
                isAnalyzing = true
                coroutineScope.launch {
                    try {
                        processFile(file)
                    } finally {
                        isAnalyzing = false
                    }
                }
            } else if (!isAnalyzing) {
                isAnalyzing = true
                coroutineScope.launch {
                    val scanResult = runCatching {
                        analyzeReceiptFile(context, file)
                    }.getOrNull()

                    val digits = scanResult?.let { result ->
                        runCatching {
                            Currency.getInstance(result.currencyCode).defaultFractionDigits
                        }.getOrDefault(2).coerceIn(0, 4)
                    } ?: 2

                    val formattedTotal = formatDetectedAmount(
                        amount = scanResult?.totalAmount,
                        fractionDigits = digits,
                        locale = CurrencyPreference.locale,
                        grouping = false
                    )

                    isAnalyzing = false
                    onCaptured(receiptCaptureOf(file, scanResult, formattedTotal))
                }
            }
        }
    }

    // Google ML Kit Document Scanner API
    val scannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }
    val documentScanner = remember(scannerOptions) {
        GmsDocumentScanning.getClient(scannerOptions)
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
            val pageUri = scanResult?.pages?.firstOrNull()?.imageUri
            if (pageUri != null) {
                // isAnalyzing burada true yapılmaz: processReceiptFile bayrak zaten true ise
                // analizi başlatmaz ve ekran "Fiş analiz ediliyor..." durumunda takılı kalır.
                val file = createReceiptCacheFile(context, "docscan")
                val copied = runCatching {
                    context.contentResolver.openInputStream(pageUri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    }
                    file.exists() && file.length() > 0L
                }.getOrDefault(false)

                if (copied) {
                    processReceiptFile(file)
                } else {
                    isAnalyzing = false
                    onManualEntry()
                }
            } else {
                onManualEntry()
            }
        } else {
            onManualEntry()
        }
    }

    val launchDocumentScanner: () -> Unit = {
        val hostActivity = activity
        if (hostActivity == null) {
            useFallbackCamera = true
            if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
        } else {
            documentScanner.getStartScanIntent(hostActivity)
                .addOnSuccessListener { intentSender ->
                    runCatching {
                        scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }.onFailure {
                        useFallbackCamera = true
                        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
                .addOnFailureListener {
                    useFallbackCamera = true
                    if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
                }
        }
    }

    LaunchedEffect(Unit) {
        warmUpReceiptOcr()
        if (!scannerLaunchedOnce) {
            scannerLaunchedOnce = true
            launchDocumentScanner()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            // isAnalyzing'i processReceiptFile kendisi true yapar (önceden true olursa analiz başlamaz).
            val file = createReceiptCacheFile(context, "gallery")
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                file.exists() && file.length() > 0L
            }.getOrDefault(false)

            if (copied) {
                processReceiptFile(file)
            } else {
                isAnalyzing = false
                cameraError = txt(R.string.secilen_fotograf_okunamadi)
            }
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    LaunchedEffect(useFallbackCamera, hasPermission, retryToken) {
        if (!useFallbackCamera || !hasPermission) return@LaunchedEffect
        cameraError = null
        try {
            val provider = awaitCameraProvider(context)
            cameraProvider = provider
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                capture
            )
            imageCapture = capture
        } catch (e: Exception) {
            cameraError = txt(R.string.kamera_acilamadi, e.localizedMessage ?: txt(R.string.bilinmeyen_hata))
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    val takePhoto: () -> Unit = {
        val capture = imageCapture
        if (capture != null && !isCapturing && !isAnalyzing) {
            isCapturing = true
            val file = createReceiptCacheFile(context, "scan")
            val output = ImageCapture.OutputFileOptions.Builder(file).build()

            capture.takePicture(
                output,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                        isCapturing = false
                        processReceiptFile(file)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        isCapturing = false
                        isAnalyzing = false
                        cameraError = txt(R.string.fotograf_kaydedilemedi, exception.message)
                    }
                }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (useFallbackCamera) {
            BackHandler(enabled = useFallbackCamera && !isAnalyzing) {
                onManualEntry()
            }

            val showCamera = hasPermission && cameraError == null

            if (showCamera) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                if (isAnalyzing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = GoFlowsColors.accent)
                            Text(
                                text = analyzingText ?: txt(R.string.fis_analiz_ediliyor),
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 40.dp)
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(4.dp, Color.White, CircleShape)
                        .clickable(enabled = !isCapturing && !isAnalyzing) { takePhoto() },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(if (isCapturing || isAnalyzing) GoFlowsColors.accent else Color.White)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (hasPermission) {
                            cameraError ?: txt(R.string.kamera_kullanilamiyor)
                        } else {
                            txt(R.string.fis_taramasi_icin_kamera)
                        },
                        color = Color.White,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    if (hasPermission) {
                        Button(
                            onClick = { retryToken++ },
                            colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                        ) {
                            Text(txt(R.string.tekrar_dene_2), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (cameraPermissionBlocked) {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                                .setData(Uri.fromParts("package", context.packageName, null))
                                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                } else {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                        ) {
                            Text(
                                txt(if (cameraPermissionBlocked) R.string.voice_open_settings else R.string.izin_ver_2),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (hintText != null && showCamera && !isAnalyzing) {
                Text(
                    text = hintText,
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = 56.dp, end = 56.dp, top = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            IconButton(
                onClick = onManualEntry,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = txt(R.string.gider_eklemeye_don),
                    tint = Color.White
                )
            }

            if (!isAnalyzing) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, bottom = 56.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val galleryBtn = @Composable {
                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = txt(R.string.galeriden_sec),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(txt(R.string.galeri), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }

                    val manualBtn = @Composable {
                        OutlinedButton(
                            onClick = onManualEntry,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text(txt(R.string.elle_gir), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }

                    galleryBtn()
                    if (showManualEntry) manualBtn()
                }
            }
        } else if (isAnalyzing) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = GoFlowsColors.accent)
                    Text(
                        text = analyzingText ?: txt(R.string.fis_analiz_ediliyor),
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
        }
    }
}

/**
 * Kaydedilen işlemin fiş fotoğrafını önbellekten kalıcı klasöre taşır. Önbellek Android tarafından
 * ya da yeni taramalarda (100 dosyadan sonrası) temizlenebildiği için kayıtlı fişler orada kalmamalı.
 * Taşınamazsa ya da dosya zaten kalıcı klasördeyse yolu değiştirmeden döner.
 */
internal fun persistReceiptPhoto(context: Context, path: String): String = runCatching {
    val source = File(path)
    val cacheDir = File(context.cacheDir, "receipts")
    if (!source.exists() || source.parentFile?.canonicalPath != cacheDir.canonicalPath) return path
    val target = File(File(context.filesDir, "receipts").apply { mkdirs() }, source.name)
    source.copyTo(target, overwrite = true)
    source.delete()
    target.absolutePath
}.getOrDefault(path)

private fun createReceiptCacheFile(context: Context, prefix: String): File {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(100)?.forEach { it.delete() }
    return File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    continuation.resume(future.get())
                } catch (e: Exception) {
                    continuation.resumeWithException(e)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }