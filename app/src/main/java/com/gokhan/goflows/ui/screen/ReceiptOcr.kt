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
import java.time.LocalDate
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
    /** Tahmin edilen yerleşik alt kategori ("exp_dining_groceries"); bilinmiyorsa null. */
    val suggestedSubCategoryId: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.CREDIT_CARD,
    val rawText: String = "",
    val currencyDetected: Boolean = true,
    /** false: mağaza adı okunamadı, [merchantName] kategori adıdır. */
    val merchantDetected: Boolean = true,
    /** false: ödeme yöntemi fişte yazmıyor, [paymentMethod] varsayılandır. */
    val paymentMethodDetected: Boolean = true,
    /** Bilinen market zincirinin kimliği ("bim", "a101"…); ortak fiyat listesinde kullanılır. Bilinmiyorsa null. */
    val chainId: String? = null,
    /** Fişteki alışveriş tarihi (son bir yıl içindeyse); okunamazsa null ve kayıt bugünün tarihiyle açılır. */
    val purchaseDate: LocalDate? = null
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

// -----------------------------------------------------------------------------
// KATEGORİ VE ALT KATEGORİ TAHMİNİ
// -----------------------------------------------------------------------------

/**
 * Fişten tahmin edilen kategori ve alt kategori. [subCategoryId] yerleşik alt kategorinin kimliğidir
 * (DefaultCategoriesSeeder: "<kategori>_<alt>"); dükkân türü belli ama alt kategori belli değilse null.
 */
data class ReceiptCategoryGuess(val category: TransactionCategory, val subCategoryId: String? = null)

private val G_GROCERY = ReceiptCategoryGuess(TransactionCategory.DINING, "exp_dining_groceries")
private val G_RESTAURANT = ReceiptCategoryGuess(TransactionCategory.DINING, "exp_dining_restaurants")
private val G_CAFE = ReceiptCategoryGuess(TransactionCategory.DINING, "exp_dining_cafes")
private val G_ONLINE_FOOD = ReceiptCategoryGuess(TransactionCategory.DINING, "exp_dining_online_food")
private val G_NIGHTLIFE = ReceiptCategoryGuess(TransactionCategory.DINING, "exp_dining_nightlife")
private val G_FOOD = ReceiptCategoryGuess(TransactionCategory.DINING)
private val G_FUEL = ReceiptCategoryGuess(TransactionCategory.TRANSPORT, "exp_transport_fuel_ev_charging")
private val G_TRANSIT = ReceiptCategoryGuess(TransactionCategory.TRANSPORT, "exp_transport_public_transit")
private val G_TAXI = ReceiptCategoryGuess(TransactionCategory.TRANSPORT, "exp_transport_taxi_rideshare")
private val G_PARKING = ReceiptCategoryGuess(TransactionCategory.TRANSPORT, "exp_transport_parking_tolls")
private val G_CAR_SERVICE = ReceiptCategoryGuess(TransactionCategory.TRANSPORT, "exp_transport_maintenance_repair")
private val G_ELECTRICITY = ReceiptCategoryGuess(TransactionCategory.HOUSING, "exp_housing_electricity")
private val G_GAS_HEATING = ReceiptCategoryGuess(TransactionCategory.HOUSING, "exp_housing_gas_heating")
private val G_WATER = ReceiptCategoryGuess(TransactionCategory.HOUSING, "exp_housing_water_waste")
private val G_INTERNET = ReceiptCategoryGuess(TransactionCategory.HOUSING, "exp_housing_internet_tv")
private val G_MOBILE = ReceiptCategoryGuess(TransactionCategory.HOUSING, "exp_housing_mobile_phone")
private val G_FURNITURE = ReceiptCategoryGuess(TransactionCategory.HOUSING, "exp_housing_renovation_furniture")
private val G_APPAREL = ReceiptCategoryGuess(TransactionCategory.SHOPPING, "exp_shopping_apparel_footwear")
private val G_ELECTRONICS = ReceiptCategoryGuess(TransactionCategory.SHOPPING, "exp_shopping_electronics_software")
private val G_COSMETICS = ReceiptCategoryGuess(TransactionCategory.SHOPPING, "exp_shopping_cosmetics_personal_care")
private val G_HAIR = ReceiptCategoryGuess(TransactionCategory.SHOPPING, "exp_shopping_hair_salon")
private val G_SHOPPING = ReceiptCategoryGuess(TransactionCategory.SHOPPING)
private val G_PHARMACY = ReceiptCategoryGuess(TransactionCategory.HEALTH, "exp_health_pharmacy_medicine")
private val G_DOCTOR = ReceiptCategoryGuess(TransactionCategory.HEALTH, "exp_health_doctor_dentist")
private val G_FITNESS = ReceiptCategoryGuess(TransactionCategory.HEALTH, "exp_health_sports_fitness")
private val G_EYEWEAR = ReceiptCategoryGuess(TransactionCategory.HEALTH, "exp_health_eyewear_medical_devices")
private val G_LODGING = ReceiptCategoryGuess(TransactionCategory.LIFESTYLE, "exp_lifestyle_flights_lodging")
private val G_EVENTS = ReceiptCategoryGuess(TransactionCategory.LIFESTYLE, "exp_lifestyle_cinema_concert_events")
private val G_BOOKS = ReceiptCategoryGuess(TransactionCategory.LIFESTYLE, "exp_lifestyle_books_publications")
private val G_PETS = ReceiptCategoryGuess(TransactionCategory.FAMILY, "exp_family_pets_vet")

/**
 * Bilinen mağaza: OCR'nin karıştırdığı yazımlar, görünen ad, (marketse) ortak fiyat listesindeki zincir
 * kimliği ve dükkân türü. [rowOnlyTokens] fişte yalnızca satırın tamamıysa (logo satırı) sayılır:
 * "SOK" Türk adreslerinde sokak kısaltmasıdır ("GÜL SOK. NO:5"), "4101" fiş/adres numarası olabilir.
 * Sesli girişte ([detectMarketChainId]) bunlar da normal yazım olarak aranır.
 */
private data class KnownMerchant(
    val tokens: List<String>,
    val name: String,
    val chainId: String? = null,
    val guess: ReceiptCategoryGuess? = null,
    val rowOnlyTokens: List<String> = emptyList()
)

private val KNOWN_MERCHANTS: List<KnownMerchant> = listOf(
    KnownMerchant(
        listOf("ŞOK MARKET", "SOK MARKET", "S0K MARKET", "ŞOK MARKETLER", "SOK MARKETLER", "SOKMARKET"),
        "Şok Market", "sok", G_GROCERY, rowOnlyTokens = listOf("ŞOK", "SOK", "S0K")
    ),
    KnownMerchant(listOf("BİM", "BIM", "B1M", "BİRLEŞİK MAĞAZALAR", "BIRLESIK MAGAZALAR"), "BİM Market", "bim", G_GROCERY),
    KnownMerchant(
        listOf("A1O1", "A101", "A 101", "YENİ MAĞAZACILIK", "YENI MAGAZACILIK"), "A101", "a101", G_GROCERY,
        rowOnlyTokens = listOf("4101")
    ),
    // Macrocenter Migros'a ait ama fiyatları ayrıdır.
    KnownMerchant(listOf("MACROCENTER", "MACRO CENTER"), "Macrocenter", "macrocenter", G_GROCERY),
    KnownMerchant(listOf("MİGROS", "MIGROS", "M1GROS", "41R0S", "MİGROS JET", "MIGROS JET"), "Migros", "migros", G_GROCERY),
    // CarrefourSA yalnızca Türkiye'deki ortaklıktır; diğer ülkelerin fişlerinde "CARREFOUR" yazar.
    KnownMerchant(listOf("CARREFOURSA", "CARREFOUR SA", "CARREFOUR SABANCI"), "CarrefourSA", "carrefoursa", G_GROCERY),
    KnownMerchant(listOf("CARREFOUR"), "Carrefour", "carrefour", G_GROCERY),
    KnownMerchant(listOf("ESSELUNGA"), "Esselunga", "esselunga", G_GROCERY),
    KnownMerchant(listOf("CONAD"), "Conad", "conad", G_GROCERY),
    KnownMerchant(listOf("EUROSPIN"), "Eurospin", "eurospin", G_GROCERY),
    KnownMerchant(listOf("IPERCOOP", "COOP"), "Coop", "coop", G_GROCERY),
    // "FİLE" Türkçede file torbadır (ürün adı); tek başına yalnızca logo satırıysa sayılır.
    KnownMerchant(listOf("FİLE MARKET", "FILE MARKET"), "File Market", "file", G_GROCERY, rowOnlyTokens = listOf("FİLE", "FILE")),
    KnownMerchant(listOf("TARIM KREDİ", "TARIM KREDI"), "Tarım Kredi", "tarim-kredi", G_GROCERY),
    KnownMerchant(listOf("HAKMAR"), "Hakmar", "hakmar", G_GROCERY),
    KnownMerchant(listOf("BİZİM TOPTAN", "BIZIM TOPTAN"), "Bizim Toptan", "bizim-toptan", G_GROCERY),
    KnownMerchant(listOf("METRO GROSMARKET", "METRO GROSMARKET"), "Metro", "metro", G_GROCERY),
    KnownMerchant(listOf("ONUR MARKET"), "Onur Market", "onur", G_GROCERY),
    KnownMerchant(listOf("MOPAŞ", "MOPAS"), "Mopaş", "mopas", G_GROCERY),
    KnownMerchant(listOf("OPET"), "Opet", guess = G_FUEL),
    KnownMerchant(listOf("SHELL"), "Shell", guess = G_FUEL),
    KnownMerchant(listOf("PETROL OFİSİ", "PETROL OFISI"), "Petrol Ofisi", guess = G_FUEL),
    KnownMerchant(listOf("WALMART"), "Walmart", "walmart", G_GROCERY),
    KnownMerchant(listOf("TARGET"), "Target", "target", G_GROCERY),
    KnownMerchant(listOf("TESCO"), "Tesco", "tesco", G_GROCERY),
    KnownMerchant(listOf("ALDI"), "Aldi", "aldi", G_GROCERY),
    KnownMerchant(listOf("LIDL"), "Lidl", "lidl", G_GROCERY),
    KnownMerchant(listOf("COSTCO"), "Costco", "costco", G_GROCERY),
    KnownMerchant(listOf("STARBUCKS"), "Starbucks", guess = G_CAFE),
    KnownMerchant(listOf("BURGER KING"), "Burger King", guess = G_RESTAURANT),
    KnownMerchant(listOf("MCDONALD"), "McDonald's", guess = G_RESTAURANT),
    KnownMerchant(listOf("KFC"), "KFC", guess = G_RESTAURANT),
    KnownMerchant(listOf("DOMINO"), "Domino's", guess = G_RESTAURANT),
    KnownMerchant(listOf("DECATHLON"), "Decathlon", guess = G_SHOPPING),
    KnownMerchant(listOf("TRENDYOL YEMEK", "TRENDYOLYEMEK"), "Trendyol Yemek", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("TRENDYOL"), "Trendyol", guess = G_SHOPPING),
    KnownMerchant(listOf("HEPSİBURADA", "HEPSIBURADA"), "Hepsiburada", guess = G_SHOPPING),
    KnownMerchant(listOf("GETİR YEMEK", "GETIR YEMEK", "GETİRYEMEK", "GETIRYEMEK"), "Getir Yemek", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("GETİR", "GETIR"), "Getir", guess = G_GROCERY),
    KnownMerchant(listOf("YEMEKSEPETİ", "YEMEKSEPETI"), "Yemeksepeti", guess = G_ONLINE_FOOD),
    // Diğer ülkelerin büyük zincirleri: ilk satır tüzel unvan, büyük harfli logo ya da şube adı
    // olduğunda ad buradan gelir. Ortak fiyat listesi yalnızca Türkiye zincirleri için kurulu
    // olduğundan bunlara zincir kimliği verilmez.
    KnownMerchant(listOf("ALBERT HEIJN"), "Albert Heijn", guess = G_GROCERY),
    KnownMerchant(listOf("ALBERT ČESKÁ REPUBLIKA", "ALBERT CESKA REPUBLIKA", "ALBERT HYPERMARKET", "ALBERT SUPERMARKET"), "Albert", guess = G_GROCERY),
    KnownMerchant(listOf("REWE"), "REWE", guess = G_GROCERY),
    KnownMerchant(listOf("EDEKA"), "EDEKA", guess = G_GROCERY),
    KnownMerchant(listOf("KAUFLAND"), "Kaufland", guess = G_GROCERY),
    KnownMerchant(listOf("BILLA"), "Billa", guess = G_GROCERY),
    KnownMerchant(listOf("SPAR"), "Spar", guess = G_GROCERY),
    KnownMerchant(listOf("DELHAIZE"), "Delhaize", guess = G_GROCERY),
    KnownMerchant(listOf("E.LECLERC", "E LECLERC", "LECLERC"), "E.Leclerc", guess = G_GROCERY),
    KnownMerchant(listOf("AUCHAN"), "Auchan", guess = G_GROCERY),
    KnownMerchant(listOf("MERCADONA"), "Mercadona", guess = G_GROCERY),
    KnownMerchant(listOf("PINGO DOCE"), "Pingo Doce", guess = G_GROCERY),
    KnownMerchant(listOf("OXXO"), "OXXO", guess = G_GROCERY),
    KnownMerchant(listOf("BIEDRONKA"), "Biedronka", guess = G_GROCERY),
    KnownMerchant(listOf("ŻABKA", "ZABKA"), "Żabka", guess = G_GROCERY),
    KnownMerchant(listOf("SAINSBURY'S", "SAINSBURYS"), "Sainsbury's", guess = G_GROCERY),
    KnownMerchant(listOf("WOOLWORTHS"), "Woolworths", guess = G_GROCERY),
    KnownMerchant(listOf("PAK'NSAVE", "PAKNSAVE", "PAK N SAVE"), "PAK'nSAVE", guess = G_GROCERY),
    KnownMerchant(listOf("FAIRPRICE"), "FairPrice", guess = G_GROCERY),
    KnownMerchant(listOf("DMART", "D-MART", "D MART"), "DMart", guess = G_GROCERY),
    KnownMerchant(listOf("PICK N PAY", "PICKNPAY"), "Pick n Pay", guess = G_GROCERY),
    KnownMerchant(listOf("SHOPRITE"), "Shoprite", guess = G_GROCERY),
    KnownMerchant(listOf("ICA SUPERMARKET", "ICA KVANTUM", "ICA MAXI", "ICA NÄRA"), "ICA", guess = G_GROCERY),
    KnownMerchant(listOf("REMA 1000"), "Rema 1000", guess = G_GROCERY),
    KnownMerchant(listOf("PRISMA"), "Prisma", guess = G_GROCERY),
    KnownMerchant(listOf("ΑΒ ΒΑΣΙΛΟΠΟΥΛΟΣ", "ΒΑΣΙΛΟΠΟΥΛΟΣ", "AB VASSILOPOULOS"), "AB Vassilopoulos", guess = G_GROCERY),
    KnownMerchant(listOf("ΣΚΛΑΒΕΝΙΤΗΣ", "SKLAVENITIS"), "Sklavenitis", guess = G_GROCERY),
    KnownMerchant(listOf("GS25"), "GS25", guess = G_GROCERY),
    KnownMerchant(listOf("WELLCOME", "惠康"), "Wellcome", guess = G_GROCERY),
    KnownMerchant(listOf("PARKNSHOP", "百佳"), "PARKnSHOP", guess = G_GROCERY),
    KnownMerchant(listOf("BRAVO SUPERMARKET"), "Bravo", guess = G_GROCERY),
    // Uygulamanın dillerindeki ülkelerin diğer yaygın zincirleri (kategori ve alt kategori için).
    KnownMerchant(listOf("JUMBO SUPERMARKTEN", "JUMBO SUPERMARKT"), "Jumbo", guess = G_GROCERY, rowOnlyTokens = listOf("JUMBO")),
    KnownMerchant(listOf("PLUS SUPERMARKT"), "PLUS", guess = G_GROCERY),
    KnownMerchant(listOf("NETTO MARKEN-DISCOUNT", "NETTO MARKEN DISCOUNT"), "Netto", guess = G_GROCERY),
    KnownMerchant(listOf("PENNY"), "Penny", guess = G_GROCERY),
    KnownMerchant(listOf("INTERMARCHÉ", "INTERMARCHE"), "Intermarché", guess = G_GROCERY),
    KnownMerchant(listOf("MONOPRIX"), "Monoprix", guess = G_GROCERY),
    KnownMerchant(listOf("FRANPRIX"), "Franprix", guess = G_GROCERY),
    KnownMerchant(listOf("DIA %", "SUPERMERCADOS DIA"), "Dia", guess = G_GROCERY),
    KnownMerchant(listOf("EROSKI"), "Eroski", guess = G_GROCERY),
    KnownMerchant(listOf("CONTINENTE"), "Continente", guess = G_GROCERY),
    KnownMerchant(listOf("PÃO DE AÇÚCAR", "PAO DE ACUCAR"), "Pão de Açúcar", guess = G_GROCERY),
    KnownMerchant(listOf("ASSAÍ ATACADISTA", "ASSAI ATACADISTA"), "Assaí", guess = G_GROCERY),
    KnownMerchant(listOf("ATACADÃO", "ATACADAO"), "Atacadão", guess = G_GROCERY),
    KnownMerchant(listOf("PAM PANORAMA"), "Pam", guess = G_GROCERY),
    KnownMerchant(listOf("DINO POLSKA", "MARKET DINO"), "Dino", guess = G_GROCERY),
    KnownMerchant(listOf("KROGER"), "Kroger", guess = G_GROCERY),
    KnownMerchant(listOf("WHOLE FOODS"), "Whole Foods Market", guess = G_GROCERY),
    KnownMerchant(listOf("TRADER JOE"), "Trader Joe's", guess = G_GROCERY),
    KnownMerchant(listOf("SAFEWAY"), "Safeway", guess = G_GROCERY),
    KnownMerchant(listOf("ASDA"), "Asda", guess = G_GROCERY),
    KnownMerchant(listOf("MORRISONS"), "Morrisons", guess = G_GROCERY),
    KnownMerchant(listOf("7-ELEVEN", "7 ELEVEN", "7-11", "セブン-イレブン", "セブンイレブン", "세븐일레븐", "统一超商", "統一超商"), "7-Eleven", guess = G_GROCERY),
    KnownMerchant(listOf("FAMILYMART", "FAMILY MART", "ファミリーマート", "全家便利", "全家"), "FamilyMart", guess = G_GROCERY),
    KnownMerchant(listOf("LAWSON", "ローソン", "罗森"), "Lawson", guess = G_GROCERY),
    KnownMerchant(listOf("イオン", "AEON"), "AEON", guess = G_GROCERY),
    KnownMerchant(listOf("イトーヨーカドー", "ITO-YOKADO", "ITO YOKADO"), "Ito-Yokado", guess = G_GROCERY),
    KnownMerchant(listOf("CU 편의점", "씨유"), "CU", guess = G_GROCERY),
    KnownMerchant(listOf("이마트", "EMART", "E-MART"), "E-Mart", guess = G_GROCERY),
    KnownMerchant(listOf("홈플러스", "HOMEPLUS"), "Homeplus", guess = G_GROCERY),
    KnownMerchant(listOf("롯데마트", "LOTTE MART"), "Lotte Mart", guess = G_GROCERY),
    KnownMerchant(listOf("盒马", "盒馬"), "Hema", guess = G_GROCERY),
    KnownMerchant(listOf("永辉", "永輝"), "Yonghui", guess = G_GROCERY),
    KnownMerchant(listOf("沃尔玛", "沃爾瑪"), "Walmart", guess = G_GROCERY),
    KnownMerchant(listOf("家乐福", "家樂福"), "Carrefour", guess = G_GROCERY),
    KnownMerchant(listOf("全联", "全聯"), "PX Mart", guess = G_GROCERY),
    KnownMerchant(listOf("AYTEMİZ", "AYTEMIZ"), "Aytemiz", guess = G_FUEL),
    KnownMerchant(listOf("TOTALENERGIES", "TOTAL ENERGIES"), "TotalEnergies", guess = G_FUEL),
    KnownMerchant(listOf("LUKOIL"), "Lukoil", guess = G_FUEL),
    KnownMerchant(listOf("ARAL"), "Aral", guess = G_FUEL),
    KnownMerchant(listOf("ESSO"), "Esso", guess = G_FUEL),
    KnownMerchant(listOf("REPSOL"), "Repsol", guess = G_FUEL),
    KnownMerchant(listOf("CEPSA", "MOEVE"), "Cepsa", guess = G_FUEL),
    KnownMerchant(listOf("ORLEN"), "Orlen", guess = G_FUEL),
    KnownMerchant(listOf("CIRCLE K"), "Circle K", guess = G_FUEL),
    KnownMerchant(listOf("IPIRANGA"), "Ipiranga", guess = G_FUEL),
    KnownMerchant(listOf("PETROBRAS"), "Petrobras", guess = G_FUEL),
    KnownMerchant(listOf("ENEOS"), "ENEOS", guess = G_FUEL),
    KnownMerchant(listOf("SINOPEC", "中国石化", "中國石化"), "Sinopec", guess = G_FUEL),
    KnownMerchant(listOf("PETROCHINA", "中国石油", "中國石油"), "PetroChina", guess = G_FUEL),
    KnownMerchant(listOf("UBER EATS", "UBEREATS"), "Uber Eats", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("UBER"), "Uber", guess = G_TAXI),
    KnownMerchant(listOf("BİTAKSİ", "BITAKSI"), "BiTaksi", guess = G_TAXI),
    KnownMerchant(listOf("DELIVEROO"), "Deliveroo", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("LIEFERANDO"), "Lieferando", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("THUISBEZORGD"), "Thuisbezorgd", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("JUST EAT"), "Just Eat", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("GLOVO"), "Glovo", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("WOLT"), "Wolt", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("DOORDASH"), "DoorDash", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("IFOOD"), "iFood", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("PYSZNE.PL", "PYSZNE PL"), "Pyszne.pl", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("出前館"), "Demae-can", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("배달의민족", "요기요"), "Baemin", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("美团外卖", "饿了么", "餓了麼"), "Meituan", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("FOODPANDA"), "foodpanda", guess = G_ONLINE_FOOD),
    KnownMerchant(listOf("SUBWAY"), "Subway", guess = G_RESTAURANT),
    KnownMerchant(listOf("POPEYES"), "Popeyes", guess = G_RESTAURANT),
    KnownMerchant(listOf("PIZZA HUT"), "Pizza Hut", guess = G_RESTAURANT),
    KnownMerchant(listOf("LITTLE CAESARS"), "Little Caesars", guess = G_RESTAURANT),
    KnownMerchant(listOf("SIMIT SARAYI", "SİMİT SARAYI"), "Simit Sarayı", guess = G_CAFE),
    KnownMerchant(listOf("KAHVE DÜNYASI", "KAHVE DUNYASI"), "Kahve Dünyası", guess = G_CAFE),
    KnownMerchant(listOf("CAFFÈ NERO", "CAFFE NERO"), "Caffè Nero", guess = G_CAFE),
    KnownMerchant(listOf("COSTA COFFEE"), "Costa Coffee", guess = G_CAFE),
    KnownMerchant(listOf("TIM HORTONS"), "Tim Hortons", guess = G_CAFE),
    KnownMerchant(listOf("DUNKIN"), "Dunkin'", guess = G_CAFE),
    KnownMerchant(listOf("ドトール", "DOUTOR"), "Doutor", guess = G_CAFE),
    KnownMerchant(listOf("스타벅스", "星巴克"), "Starbucks", guess = G_CAFE),
    KnownMerchant(listOf("이디야", "EDIYA"), "Ediya Coffee", guess = G_CAFE),
    KnownMerchant(listOf("瑞幸", "LUCKIN"), "Luckin Coffee", guess = G_CAFE),
    KnownMerchant(listOf("すき家", "吉野家", "松屋"), "Gyudon", guess = G_RESTAURANT),
    KnownMerchant(listOf("麦当劳", "麥當勞", "マクドナルド", "맥도날드"), "McDonald's", guess = G_RESTAURANT),
    KnownMerchant(listOf("肯德基"), "KFC", guess = G_RESTAURANT),
    KnownMerchant(listOf("海底捞", "海底撈"), "Haidilao", guess = G_RESTAURANT),
    KnownMerchant(listOf("GRATIS"), "Gratis", guess = G_COSMETICS),
    KnownMerchant(listOf("WATSONS", "屈臣氏", "왓슨스"), "Watsons", guess = G_COSMETICS),
    KnownMerchant(listOf("ROSSMANN"), "Rossmann", guess = G_COSMETICS),
    KnownMerchant(listOf("DM-DROGERIE", "DM DROGERIE"), "dm", guess = G_COSMETICS),
    KnownMerchant(listOf("SEPHORA"), "Sephora", guess = G_COSMETICS),
    KnownMerchant(listOf("DOUGLAS"), "Douglas", guess = G_COSMETICS),
    KnownMerchant(listOf("KRUIDVAT"), "Kruidvat", guess = G_COSMETICS),
    KnownMerchant(listOf("HEBE"), "Hebe", guess = G_COSMETICS),
    KnownMerchant(listOf("올리브영", "OLIVE YOUNG"), "Olive Young", guess = G_COSMETICS),
    KnownMerchant(listOf("BOOTS UK", "BOOTS PHARMACY", "BOOTS THE CHEMIST"), "Boots", guess = G_PHARMACY, rowOnlyTokens = listOf("BOOTS")),
    KnownMerchant(listOf("CVS PHARMACY", "CVS/PHARMACY"), "CVS Pharmacy", guess = G_PHARMACY),
    KnownMerchant(listOf("WALGREENS"), "Walgreens", guess = G_PHARMACY),
    KnownMerchant(listOf("DROGASIL", "DROGA RAIA"), "Drogasil", guess = G_PHARMACY),
    KnownMerchant(listOf("マツモトキヨシ", "MATSUMOTOKIYOSHI"), "Matsumoto Kiyoshi", guess = G_PHARMACY),
    KnownMerchant(listOf("MEDIAMARKT", "MEDIA MARKT"), "MediaMarkt", guess = G_ELECTRONICS),
    KnownMerchant(listOf("SATURN"), "Saturn", guess = G_ELECTRONICS),
    KnownMerchant(listOf("TEKNOSA"), "Teknosa", guess = G_ELECTRONICS),
    KnownMerchant(listOf("VATAN BİLGİSAYAR", "VATAN BILGISAYAR"), "Vatan Bilgisayar", guess = G_ELECTRONICS),
    KnownMerchant(listOf("BEST BUY"), "Best Buy", guess = G_ELECTRONICS),
    KnownMerchant(listOf("CURRYS"), "Currys", guess = G_ELECTRONICS),
    KnownMerchant(listOf("APPLE STORE"), "Apple Store", guess = G_ELECTRONICS),
    KnownMerchant(listOf("DARTY"), "Darty", guess = G_ELECTRONICS),
    KnownMerchant(listOf("FNAC"), "Fnac", guess = G_ELECTRONICS),
    KnownMerchant(listOf("EURONICS"), "Euronics", guess = G_ELECTRONICS),
    KnownMerchant(listOf("UNIEURO"), "Unieuro", guess = G_ELECTRONICS),
    KnownMerchant(listOf("WORTEN"), "Worten", guess = G_ELECTRONICS),
    KnownMerchant(listOf("COOLBLUE"), "Coolblue", guess = G_ELECTRONICS),
    KnownMerchant(listOf("ビックカメラ", "BIC CAMERA"), "Bic Camera", guess = G_ELECTRONICS),
    KnownMerchant(listOf("ヨドバシ", "YODOBASHI"), "Yodobashi Camera", guess = G_ELECTRONICS),
    KnownMerchant(listOf("하이마트"), "Himart", guess = G_ELECTRONICS),
    KnownMerchant(listOf("IKEA", "이케아", "宜家"), "IKEA", guess = G_FURNITURE),
    KnownMerchant(listOf("KOÇTAŞ", "KOCTAS"), "Koçtaş", guess = G_FURNITURE),
    KnownMerchant(listOf("BAUHAUS"), "Bauhaus", guess = G_FURNITURE),
    KnownMerchant(listOf("TEKZEN"), "Tekzen", guess = G_FURNITURE),
    KnownMerchant(listOf("HORNBACH"), "Hornbach", guess = G_FURNITURE),
    KnownMerchant(listOf("LEROY MERLIN"), "Leroy Merlin", guess = G_FURNITURE),
    KnownMerchant(listOf("CASTORAMA"), "Castorama", guess = G_FURNITURE),
    KnownMerchant(listOf("HOME DEPOT"), "The Home Depot", guess = G_FURNITURE),
    KnownMerchant(listOf("LOWE'S", "LOWES"), "Lowe's", guess = G_FURNITURE),
    KnownMerchant(listOf("ニトリ", "NITORI"), "Nitori", guess = G_FURNITURE),
    KnownMerchant(listOf("ZARA"), "Zara", guess = G_APPAREL),
    KnownMerchant(listOf("H&M"), "H&M", guess = G_APPAREL),
    KnownMerchant(listOf("LC WAİKİKİ", "LC WAIKIKI", "LCWAIKIKI"), "LC Waikiki", guess = G_APPAREL),
    KnownMerchant(listOf("KOTON"), "Koton", guess = G_APPAREL),
    KnownMerchant(listOf("DEFACTO"), "DeFacto", guess = G_APPAREL),
    KnownMerchant(listOf("MAVİ GİYİM", "MAVI GIYIM"), "Mavi", guess = G_APPAREL),
    KnownMerchant(listOf("BERSHKA"), "Bershka", guess = G_APPAREL),
    KnownMerchant(listOf("PULL&BEAR", "PULL & BEAR"), "Pull&Bear", guess = G_APPAREL),
    KnownMerchant(listOf("STRADIVARIUS"), "Stradivarius", guess = G_APPAREL),
    KnownMerchant(listOf("MANGO MODA", "MANGO FASHION"), "Mango", guess = G_APPAREL, rowOnlyTokens = listOf("MANGO")),
    KnownMerchant(listOf("UNIQLO", "ユニクロ", "优衣库", "優衣庫", "유니클로"), "Uniqlo", guess = G_APPAREL),
    KnownMerchant(listOf("PRIMARK"), "Primark", guess = G_APPAREL),
    KnownMerchant(listOf("C&A"), "C&A", guess = G_APPAREL),
    KnownMerchant(listOf("BOYNER"), "Boyner", guess = G_APPAREL),
    KnownMerchant(listOf("FLO MAĞAZACILIK", "FLO MAGAZACILIK"), "FLO", guess = G_APPAREL),
    KnownMerchant(listOf("D&R"), "D&R", guess = G_BOOKS),
    KnownMerchant(listOf("THALIA"), "Thalia", guess = G_BOOKS),
    KnownMerchant(listOf("BARNES & NOBLE"), "Barnes & Noble", guess = G_BOOKS),
    KnownMerchant(listOf("WATERSTONES"), "Waterstones", guess = G_BOOKS),
    KnownMerchant(listOf("紀伊國屋", "KINOKUNIYA"), "Kinokuniya", guess = G_BOOKS),
    KnownMerchant(listOf("교보문고"), "Kyobo", guess = G_BOOKS),
    KnownMerchant(listOf("CINEMAXIMUM", "CINEMAXX"), "Cinemaximum", guess = G_EVENTS),
    KnownMerchant(listOf("BİLETİX", "BILETIX"), "Biletix", guess = G_EVENTS),
    KnownMerchant(listOf("MACFIT"), "MACFit", guess = G_FITNESS),
    KnownMerchant(listOf("BASIC-FIT", "BASIC FIT"), "Basic-Fit", guess = G_FITNESS),
    KnownMerchant(listOf("MCFIT"), "McFit", guess = G_FITNESS),
    KnownMerchant(listOf("FRESSNAPF", "MAXI ZOO"), "Fressnapf", guess = G_PETS),
    KnownMerchant(listOf("PETCO"), "Petco", guess = G_PETS),
    KnownMerchant(listOf("PETSMART"), "PetSmart", guess = G_PETS),
    KnownMerchant(listOf("TÜRK TELEKOM", "TURK TELEKOM", "TÜRKTELEKOM", "TTNET", "SUPERONLINE"), "Türk Telekom", guess = G_INTERNET),
    KnownMerchant(listOf("TURKCELL"), "Turkcell", guess = G_MOBILE),
    KnownMerchant(listOf("VODAFONE"), "Vodafone", guess = G_MOBILE),
    KnownMerchant(listOf("ENERJİSA", "ENERJISA", "CK ENERJİ", "CK ENERJI"), "Enerjisa", guess = G_ELECTRICITY),
    KnownMerchant(listOf("İGDAŞ", "IGDAS", "BAŞKENTGAZ", "BASKENTGAZ"), "İGDAŞ", guess = G_GAS_HEATING),
    KnownMerchant(listOf("İSKİ", "ISKI", "İZSU", "IZSU"), "İSKİ", guess = G_WATER),
    KnownMerchant(listOf("TÜRK HAVA YOLLARI", "TURK HAVA YOLLARI", "TURKISH AIRLINES"), "Türk Hava Yolları", guess = G_LODGING),
    KnownMerchant(listOf("PEGASUS"), "Pegasus", guess = G_LODGING)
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
        // Türk fişlerinin "TOPKDV" / "TOP KDV" satırı KDV toplamıdır; oran satırlarıyla (KDV %1, %20) toplanmamalı.
        containsAnyKeyword(row.text, listOf("TOPLAM", "TOPKDV", "TOP KDV", "TOTAL", "SUMME", "GESAMT", "SUMA", "TOTAAL", "CELKEM", "ÖSSZESEN", "I ALT", "YHTEENSÄ", "ΣΥΝΟΛΟ", "CƏMİ", "合計", "合计", "總計", "합계"))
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

/**
 * Satırda bilinen bir mağaza var mı? [receipt] = true (fiş satırı) ise [KnownMerchant.rowOnlyTokens]
 * yalnızca satırın tamamıysa sayılır; sesli girişte ("Şok, süt, 30 lira") her yerde aranır.
 */
private fun detectKnownMerchantEntry(text: String, receipt: Boolean = false): KnownMerchant? {
    val normalized = normalizeForMatch(text)
    // "www.a101.com.tr" gibi adreslerde nokta/eğik çizgi kelime sınırı sayılır.
    val spaced = normalized.replace('.', ' ').replace('/', ' ')
    val bare = normalized.filter { it.isLetterOrDigit() || it.isWhitespace() }.trim().replace(Regex("""\s+"""), " ")
    return KNOWN_MERCHANTS.firstOrNull { entry ->
        entry.tokens.any { containsToken(normalized, it) || containsToken(spaced, it) } ||
            entry.rowOnlyTokens.any { token ->
                if (receipt) bare == normalizeForMatch(token) else containsToken(normalized, token) || containsToken(spaced, token)
            }
    }
}

/** Fiş metninde bilinen bir market zinciri varsa kimliğini döndürür ("bim", "migros"…). */
fun detectMarketChainId(text: String): String? =
    text.lines().asSequence().mapNotNull { detectKnownMerchantEntry(it)?.chainId }.firstOrNull()

/** Bir market zincirinin fişte ve seste tanınan yazımları ("MİGROS", "MIGROS JET"…); bilinmiyorsa boş. */
fun marketChainTokens(chainId: String): List<String> =
    KNOWN_MERCHANTS.filter { it.chainId == chainId }.flatMap { it.tokens + it.rowOnlyTokens }

// Yalnızca Türkçeye özgü harfler: Ç/Ö/Ü Fransızca, Almanca, Portekizcede de geçer ("MÜLLER BIO" → "Bıo" olmasın).
private val TURKISH_LETTERS = Regex("[ĞİŞğış]")
private val TURKISH_LOCALE: Locale = Locale.forLanguageTag("tr-TR")

/** [turkishHint]: fiş Türk lirasıyla; "YILDIZ" → "Yıldız" (Türkçe harf geçmese de Türkçe büyük/küçük harf kuralı). */
private fun cleanMerchantName(rawName: String, turkishHint: Boolean = false): String {
    val withoutSuffix = LEGAL_SUFFIX_REGEX.replace(CJK_LEGAL_SUFFIX_REGEX.replace(rawName, " "), " ")
    val cleaned = Regex("""\s+""").replace(withoutSuffix, " ")
        .split(" ")
        .filter { word -> word.any { it.isLetterOrDigit() } }
        .joinToString(" ")
        .trim(' ', '-', '.', ',', '/')
    if (cleaned.isEmpty()) return ""

    // Türkçe harf varsa Türkçe büyük/küçük harf kuralı: "GIDA" → "Gıda", "ŞTİ" → "Şti" (ROOT ile "i̇" bozuk çıkar).
    val caseLocale = if (turkishHint || TURKISH_LETTERS.containsMatchIn(rawName)) TURKISH_LOCALE else Locale.ROOT
    fun capitalize(part: String): String =
        part.lowercase(caseLocale).replaceFirstChar { character ->
            if (character.isLowerCase()) character.titlecase(caseLocale) else character.toString()
        }
    return cleaned.split(" ")
        .joinToString(" ") { word ->
            val letters = word.filter { it.isLetter() }
            when {
                // Ünlüsüz kısa büyük harfli kısaltmalar olduğu gibi kalır ("PKN", "BP", "KFC").
                letters.length in 2..4 && letters.all { it.isUpperCase() } &&
                    letters.none { it in "AEIOUYÄÖÜÉÈÊÁÀÂÍÓÚÇİIŞ" } -> word
                // Tireyle birleşik adlarda her parça büyük harfle başlar ("Adler-Apotheke", "7-Eleven").
                '-' in word -> word.split('-').joinToString("-") { capitalize(it) }
                else -> capitalize(word)
            }
        }
}

/** Fişten okunan mağaza: görünen ad ve (bilinen zincirse) zincir kaydı. */
private data class MerchantMatch(val name: String, val known: KnownMerchant?)

/**
 * Adres satırı mı? Türk fişlerinde "ATATÜRK CAD. NO:5", "KADIKÖY / İSTANBUL"; diğer ülkelerde sokak
 * kısaltmaları ve posta kodu. Mağaza adı yerine adres yazılmasın diye atlanır.
 */
private val ADDRESS_MARKERS = Regex(
    """(?iu)(?<![\p{L}])(?:CAD\.|CD\.|CADDESİ|CADDESI|SOK\.|SK\.|SOKAK|SOKAĞI|SOKAGI|MAH\.|MAHALLESİ|MAHALLESI|BULVARI|BLV\.|""" +
        """NO\s*:|KAT\s*:|STREET|AVENUE|ROAD|BLVD|STRASSE|STRAßE|STR\.|PLATZ|RUE|AVENIDA|AV\.|CALLE|C/|""" +
        """VIA|VIALE|PIAZZA|RUA|PRAÇA|UL\.|ULICA|AL\.|STRAAT|LAAN|PLEIN|WEG|CEP|CNPJ)(?![\p{L}])"""
)
private val CITY_SLASH = Regex("""^\s*[\p{L} .'-]+\s*/\s*[\p{L} .'-]+\s*$""")
private val CJK_ADDRESS = Regex("""\d.*[都道府県区市町村路街号丁目番地]|[都道府県区市町村路街号丁目番地].*\d|〒|\d.*(?:로|길|동|구)\s|(?:시|구)\s.*\d""")

private fun looksLikeAddress(text: String): Boolean =
    ADDRESS_MARKERS.containsMatchIn(text) || CITY_SLASH.matches(text) || CJK_ADDRESS.containsMatchIn(text) ||
        Regex("""(?<!\d)\d{5}(?!\d)\s+\p{L}{3,}""").containsMatchIn(text) && text.count { it.isDigit() } <= 6 ||
        // ABD/İngiltere tarzı: kapı numarasıyla başlayan sokak satırı ("123 Market St").
        Regex("""^\d{1,5}[A-Za-z]?\s+\p{L}{2,}""").containsMatchIn(text.trim())

/** Fişin başındaki satırlardan mağaza adını okur; bulamazsa null döner. */
private fun extractMerchantOrNull(
    rows: List<OcrRow>,
    currency: CurrencyInfo
): MerchantMatch? {
    // Önce bilinen zincirler: başlıkta logo/karşılama satırı, adres ya da "A101" gibi rakamlı ad olabilir,
    // alt bilgide de web adresi ("www.a101.com.tr") yazar. Tutar taşıyan satırlar (ürün, toplam) atlanır:
    // kısa fişte "FİLE TORBA 2,50" ya da "MANGO 49,90" ürünü mağaza adı sanılmasın.
    val knownRow = (rows.take(12) + rows.takeLast(8)).asSequence()
        .filter { extractMoneyTokens(it, currency, allowPlainIntegers = false).isEmpty() }
        .firstNotNullOfOrNull { row -> detectKnownMerchantEntry(row.text, receipt = true)?.let { row to it } }
    if (knownRow != null) {
        val (row, known) = knownRow
        // Japonca/Korece/Çince fişte ad fişte yazdığı gibi kalır ("セブン-イレブン"); Latin adlar düzgün yazılır.
        fun isCjk(text: String) = text.any { Character.UnicodeScript.of(it.code) in CJK_KEYWORD_SCRIPTS }
        val latinHit = (known.tokens + known.rowOnlyTokens).any { !isCjk(it) && containsToken(row.text, it) }
        val cjkName = row.text.takeIf { !latinHit && isCjk(it) }?.let { cleanMerchantName(it) }?.takeIf { it.isNotBlank() }
        return MerchantMatch(cjkName ?: known.name, known)
    }

    for (row in rows.take(8)) {
        val text = row.text.trim()
        if (text.length < 3) continue
        if (isNonItemRow(text)) continue
        if (extractMoneyTokens(row, currency, allowPlainIntegers = false).isNotEmpty()) continue
        if (text.count { it.isDigit() } > text.length / 2) continue
        if (text.count { it.isLetter() } < 2) continue
        if (looksLikeAddress(text)) continue

        val cleaned = cleanMerchantName(text, turkishHint = currency.code == "TRY")
        if (cleaned.isNotBlank()) return MerchantMatch(cleaned, null)
    }
    return null
}

/** Testlerin yerleşik alt kategorilerle karşılaştırdığı, tahminde kullanılabilecek tüm alt kategori kimlikleri. */
internal val RECEIPT_GUESS_SUBCATEGORY_IDS: Set<String> = listOf(
    G_GROCERY, G_RESTAURANT, G_CAFE, G_ONLINE_FOOD, G_NIGHTLIFE, G_FUEL, G_TRANSIT, G_TAXI, G_PARKING,
    G_CAR_SERVICE, G_ELECTRICITY, G_GAS_HEATING, G_WATER, G_INTERNET, G_MOBILE, G_FURNITURE, G_APPAREL,
    G_ELECTRONICS, G_COSMETICS, G_HAIR, G_PHARMACY, G_DOCTOR, G_FITNESS, G_EYEWEAR, G_LODGING, G_EVENTS,
    G_BOOKS, G_PETS
).mapNotNull { it.subCategoryId }.toSet()

/**
 * Dükkân türü kuralı. [nameOnly] = true ise kelime yalnızca mağaza adında aranır: "MARKET" adres
 * satırında ("123 Market St"), "BAR" ödeme satırında ("BAR EUR", Almanca nakit) başka anlama gelir.
 */
private class CategoryRule(val guess: ReceiptCategoryGuess, val keywords: List<String>, val nameOnly: Boolean = false)

/**
 * Mağaza adı ve fiş başlığı (ilk satırlar + alt bilgi) için kurallar. Sıra önemlidir: daha belirgin
 * dükkân türleri (eczane, akaryakıt…) genel yiyecek kurallarından önce gelir. Ürün satırlarına
 * bakılmaz; markette satılan "KAHVE" ya da "PİZZA" fişi kafe/restoran yapmasın.
 * Diller: tr, en, de, fr, es, pt, it, pl, nl, ja, ko, zh (basit + geleneksel).
 */
private val CATEGORY_RULES: List<CategoryRule> = listOf(
    CategoryRule(G_PHARMACY, listOf(
        "ECZANE", "ECZANESİ", "ECZANESI", "PHARMACY", "CHEMIST", "APOTHEKE", "PHARMACIE", "FARMACIA", "FARMÁCIA",
        "DROGARIA", "APTEKA", "APOTHEEK", "DRUGSTORE", "薬局", "調剤", "ドラッグ", "약국", "药房", "藥局", "藥房", "药店", "藥妝"
    )),
    CategoryRule(G_EYEWEAR, listOf(
        "OPTİK", "OPTIK", "OPTICIAN", "OPTICIANS", "OPTIKER", "OPTICIEN", "ÓPTICA", "OPTICA", "OTTICA", "OPTYK", "OPTIEK",
        "眼鏡", "メガネ", "안경", "眼镜"
    )),
    CategoryRule(G_PETS, listOf(
        "VETERİNER", "VETERINER", "VETERINARY", "TIERARZT", "TIERKLINIK", "VÉTÉRINAIRE", "VETERINARIO", "VETERINÁRIO",
        "WETERYNARZ", "WETERYNARYJNA", "DIERENARTS", "DIERENKLINIEK", "PET SHOP", "PETSHOP", "ZOOHANDLUNG", "ANIMALERIE",
        "動物病院", "ペット", "동물병원", "애견", "宠物", "寵物"
    )),
    CategoryRule(G_DOCTOR, listOf(
        "HASTANE", "HASTANESİ", "HASTANESI", "POLİKLİNİK", "POLIKLINIK", "KLİNİK", "KLINIK", "TIP MERKEZİ", "TIP MERKEZI",
        "DİŞ HEKİMİ", "DIS HEKIMI", "AĞIZ VE DİŞ", "HOSPITAL", "CLINIC", "MEDICAL CENTER", "DENTAL", "DENTIST",
        "ZAHNARZT", "ARZTPRAXIS", "CLINIQUE", "DENTISTE", "CLÍNICA", "DENTISTA", "OSPEDALE", "STUDIO DENTISTICO",
        "PRZYCHODNIA", "DENTYSTA", "STOMATOLOG", "ZIEKENHUIS", "TANDARTS", "HUISARTS",
        "病院", "クリニック", "歯科", "医院", "병원", "의원", "치과", "診所", "诊所", "醫院", "牙科"
    )),
    CategoryRule(G_FUEL, listOf(
        "AKARYAKIT", "BENZİNLİK", "BENZINLIK", "PETROL ÜRÜNLERİ", "PETROL URUNLERI", "FUEL", "GAS STATION",
        "PETROL STATION", "SERVICE STATION", "FILLING STATION", "TANKSTELLE", "TANKSTATION", "STATION-SERVICE",
        "STATION SERVICE", "CARBURANT", "CARBURANTS", "GASOLINERA", "ESTACIÓN DE SERVICIO", "ESTACION DE SERVICIO",
        "DISTRIBUTORE", "POSTO DE COMBUSTÍVEL", "POSTO DE COMBUSTIVEL", "AUTO POSTO", "STACJA PALIW",
        "ガソリンスタンド", "給油所", "주유소", "加油站"
    )),
    CategoryRule(G_PARKING, listOf(
        "OTOPARK", "OTOPARKI", "OTOPARKİ", "PARKING", "CAR PARK", "PARKHAUS", "PARKGARAGE", "TIEFGARAGE",
        "ESTACIONAMIENTO", "APARCAMIENTO", "PARCHEGGIO", "ESTACIONAMENTO", "PARKEERGARAGE", "PARKEREN", "PARKING STREFOWY",
        "OTOYOL", "PÉAGE", "PEAGE", "PEDAGGIO", "PEAJE", "MAUT", "駐車場", "주차장", "停车场", "停車場"
    )),
    CategoryRule(G_TAXI, listOf("TAXI", "TAKSİ", "TAKSI", "タクシー", "택시", "出租车", "計程車")),
    CategoryRule(G_TRANSIT, listOf(
        "TCDD", "İSTANBULKART", "ISTANBULKART", "DEUTSCHE BAHN", "FAHRKARTE", "FAHRSCHEIN", "SNCF", "RATP", "RENFE",
        "TRENITALIA", "COMBOIOS", "BILHETE", "PKP INTERCITY", "BILET MPK", "NS REIZIGERS", "OV-CHIPKAART",
        "乗車券", "切符", "승차권", "교통카드", "车票", "車票", "地铁", "捷運"
    )),
    CategoryRule(G_CAR_SERVICE, listOf(
        "OTO SERVİS", "OTO SERVIS", "OTO YIKAMA", "LASTİK", "LASTIK", "CAR WASH", "AUTO REPAIR", "AUTOWERKSTATT",
        "WASCHSTRASSE", "GARAGE AUTOMOBILE", "TALLER MECÁNICO", "TALLER MECANICO", "AUTOFFICINA", "OFICINA MECÂNICA",
        "WARSZTAT SAMOCHODOWY", "MYJNIA", "AUTOGARAGE", "洗車", "카센터", "세차", "汽车维修", "洗车"
    )),
    CategoryRule(G_LODGING, listOf(
        "HOTEL", "OTEL", "OTELİ", "OTELI", "HÔTEL", "HOSTEL", "PANSİYON", "PANSIYON", "POUSADA", "ALBERGO", "HOSTAL",
        "AIRLINES", "HAVA YOLLARI", "HAVAYOLLARI", "ホテル", "旅館", "호텔", "宾馆", "賓館", "旅馆", "旅館", "飯店"
    )),
    CategoryRule(G_EVENTS, listOf(
        "SİNEMA", "SINEMA", "SİNEMALARI", "CINEMA", "CINÉMA", "CINEMAS", "KINO", "BIOSCOOP", "KINOPLEX", "MULTIKINO",
        "TİYATRO", "TIYATRO", "THEATER", "THEATRE", "THÉÂTRE", "TEATRO", "TEATR", "MÜZE", "MUZE", "MUSEUM", "MUSÉE",
        "MUSEO", "MUZEUM", "KONSER", "CONCERT", "KONZERT", "映画", "劇場", "영화", "극장", "电影", "電影", "影城", "影院"
    )),
    CategoryRule(G_BOOKS, listOf(
        "KİTAP", "KITAP", "KİTABEVİ", "KITABEVI", "KIRTASİYE", "KIRTASIYE", "BOOKSTORE", "BOOKSHOP", "BOOKS",
        "BUCHHANDLUNG", "LIBRAIRIE", "LIBRERÍA", "LIBRERIA", "LIVRARIA", "PAPELARIA", "KSIĘGARNIA", "KSIEGARNIA",
        "BOEKHANDEL", "書店", "本屋", "서점", "문고", "书店", "書局"
    )),
    CategoryRule(G_ELECTRONICS, listOf(
        "ELEKTRONİK", "ELEKTRONIK", "BİLGİSAYAR", "BILGISAYAR", "ELECTRONICS", "ÉLECTRONIQUE", "ELECTRÓNICA",
        "ELETTRONICA", "ELETRÔNICOS", "ELETRONICOS", "ELEKTRONICA", "家電", "전자랜드", "电器", "電器", "数码", "數碼"
    )),
    CategoryRule(G_FURNITURE, listOf(
        "MOBİLYA", "MOBILYA", "YAPI MARKET", "HIRDAVAT", "NALBUR", "FURNITURE", "HARDWARE STORE", "HOME IMPROVEMENT",
        "MÖBEL", "BAUMARKT", "MEUBLES", "BRICOLAGE", "MUEBLES", "FERRETERÍA", "FERRETERIA", "MOBILI", "FERRAMENTA",
        "MÓVEIS", "MOVEIS", "MATERIAL DE CONSTRUÇÃO", "MEBLE", "MEUBELS", "BOUWMARKT", "家具", "ホームセンター", "가구", "建材"
    )),
    CategoryRule(G_COSMETICS, listOf(
        "KOZMETİK", "KOZMETIK", "PARFÜMERİ", "PARFUMERI", "COSMETICS", "PERFUMERY", "KOSMETIK", "PARFÜMERIE",
        "DROGERIE", "PARFUMERIE", "COSMÉTIQUES", "PERFUMERÍA", "PERFUMERIA", "COSMÉTICOS", "COSMETICOS", "PROFUMERIA",
        "COSMETICI", "PERFUMARIA", "KOSMETYKI", "DROGERIA", "DROGISTERIJ", "化粧品", "화장품", "化妆品", "化妝品"
    )),
    CategoryRule(G_HAIR, listOf(
        "KUAFÖR", "KUAFOR", "BERBER", "BARBER", "BARBERSHOP", "HAIR SALON", "HAIRDRESSER", "FRISEUR", "FRISÖR",
        "COIFFEUR", "COIFFURE", "PELUQUERÍA", "PELUQUERIA", "BARBERÍA", "PARRUCCHIERE", "BARBIERE", "CABELEIREIRO",
        "BARBEARIA", "FRYZJER", "KAPPER", "KAPSALON", "美容室", "理容", "미용실", "헤어", "이발", "美发", "美髮", "理发", "理髮"
    )),
    CategoryRule(G_APPAREL, listOf(
        "GİYİM", "GIYIM", "TEKSTİL", "TEKSTIL", "AYAKKABI", "CLOTHING", "APPAREL", "FASHION", "SHOES", "FOOTWEAR",
        "BEKLEIDUNG", "SCHUHE", "VÊTEMENTS", "VETEMENTS", "CHAUSSURES", "ROPA", "CALZADO", "ZAPATERÍA", "ZAPATERIA",
        "ABBIGLIAMENTO", "CALZATURE", "VESTUÁRIO", "VESTUARIO", "ROUPAS", "CALÇADOS", "CALCADOS", "ODZIEŻ", "ODZIEZ",
        "OBUWIE", "KLEDING", "SCHOENEN", "衣料", "洋服", "靴", "의류", "옷", "신발", "服装", "服裝", "服饰", "服飾", "鞋"
    )),
    CategoryRule(G_FITNESS, listOf(
        "SPOR SALONU", "FITNESS", "GYM", "FITNESSSTUDIO", "SALLE DE SPORT", "GIMNASIO", "PALESTRA", "SIŁOWNIA",
        "SILOWNIA", "SPORTSCHOOL", "ジム", "헬스", "피트니스", "健身"
    )),
    CategoryRule(G_ELECTRICITY, listOf("ELEKTRİK FATURASI", "ELEKTRIK FATURASI", "ELECTRICITY", "STROMRECHNUNG", "ÉLECTRICITÉ", "電気料金", "전기요금", "电费", "電費")),
    CategoryRule(G_GAS_HEATING, listOf("DOĞALGAZ", "DOGALGAZ", "NATURAL GAS", "ERDGAS", "GAZ NATUREL", "GAS NATURAL", "GAS NATURALE", "GÁS NATURAL", "GAZ ZIEMNY", "AARDGAS", "ガス料金", "도시가스", "燃气", "燃氣")),
    CategoryRule(G_WATER, listOf("SU FATURASI", "SU İDARESİ", "SU IDARESI", "WATER BILL", "WATER UTILITY", "WASSERWERK", "水道料金", "수도요금", "水费", "水費")),
    CategoryRule(G_INTERNET, listOf("FİBER İNTERNET", "FIBER INTERNET", "İNTERNET HİZMET", "INTERNET HIZMET", "BROADBAND", "インターネット", "인터넷", "宽带", "寬頻")),
    CategoryRule(G_SHOPPING, listOf("DEPARTMENT STORE", "KAUFHAUS", "GRANDS MAGASINS", "GRANDES ALMACENES", "百貨店", "백화점", "百货", "百貨")),
    CategoryRule(G_NIGHTLIFE, listOf(
        "PUB", "MEYHANE", "BİRAHANE", "BIRAHANE", "BIERGARTEN", "BIERKNEIPE", "KNEIPE", "COCKTAIL", "NIGHTCLUB",
        "BIRRERIA", "CERVECERÍA", "CERVECERIA", "CERVEJARIA", "BROWAR", "KROEG", "居酒屋", "술집", "호프", "酒吧"
    )),
    CategoryRule(G_CAFE, listOf(
        "CAFE", "CAFÉ", "KAFE", "KAHVE", "KAHVECİ", "KAHVECI", "KAHVEEVİ", "COFFEE", "KAFFEE", "CAFFÈ", "CAFFE",
        "CAFETERIA", "CAFETERÍA", "KOFFIE", "KOFFIEBAR", "KAWIARNIA", "KAWA", "BAKERY", "BOULANGERIE", "BÄCKEREI",
        "BACKSTUBE", "PANADERÍA", "PANADERIA", "PANETTERIA", "PANIFICIO", "PADARIA", "PIEKARNIA", "BAKKERIJ", "FIRIN",
        "FIRINI", "PASTANE", "PASTANESİ", "PASTANESI", "PATISSERIE", "PÂTISSERIE", "PASTICCERIA", "KONDITOREI",
        "CONFEITARIA", "PASTELERÍA", "PASTELERIA", "GELATERIA", "CUKIERNIA", "LODZIARNIA", "TEA HOUSE", "ÇAY EVİ",
        "カフェ", "喫茶", "珈琲", "コーヒー", "ベーカリー", "커피", "카페", "베이커리", "제과", "咖啡", "面包", "麵包", "烘焙", "茶饮", "茶飲"
    )),
    CategoryRule(G_RESTAURANT, listOf(
        "RESTAURANT", "RESTORAN", "RESTORANI", "RESTORANT", "RESTAURANTE", "RISTORANTE", "TRATTORIA", "OSTERIA",
        "PIZZERIA", "PİZZA", "PIZZA", "LOKANTA", "LOKANTASI", "LOKANTASİ", "KEBAP", "KEBAB", "KEBAPÇI", "KEBAPCI",
        "DÖNER", "DONER", "KÖFTE", "KOFTE", "KÖFTECİ", "KOFTECI", "PİDE", "PIDE", "LAHMACUN", "ÇORBA", "BURGER",
        "GRILL", "STEAKHOUSE", "SUSHI", "BISTRO", "BISTROT", "BRASSERIE", "TAVERNA", "TABERNA", "CHURRASCARIA",
        "LANCHONETE", "RESTAURACJA", "BAR MLECZNY", "GASTHAUS", "GASTSTÄTTE", "WIRTSHAUS", "IMBISS", "EETCAFÉ",
        "EETCAFE", "DINER", "EATERY", "TAQUERIA", "NOODLE",
        "食堂", "レストラン", "ラーメン", "寿司", "焼肉", "定食", "식당", "음식점", "레스토랑", "치킨", "분식", "국밥",
        "餐厅", "餐廳", "饭店", "火锅", "火鍋", "酒家", "面馆", "麵館", "小吃", "快餐"
    )),
    // İtalyan "bar"ı kafedir, Türkçede gece mekânıdır; yalnızca dükkânın yemek-içecek olduğu kesindir.
    CategoryRule(G_FOOD, listOf("BAR"), nameOnly = true),
    CategoryRule(G_GROCERY, listOf(
        "SÜPERMARKET", "SUPERMARKET", "SUPERMARKETS", "HİPERMARKET", "HIPERMARKET", "HYPERMARKET", "GROCERY", "GROCER",
        "GROCERIES", "BAKKAL", "MANAV", "ŞARKÜTERİ", "SARKUTERI", "KASAP", "KURUYEMİŞ", "KURUYEMIS",
        "SUPERMARKT", "LEBENSMITTEL", "SUPERMARCHÉ", "SUPERMARCHE", "HYPERMARCHÉ", "ÉPICERIE", "EPICERIE", "PRIMEUR",
        "SUPERMERCADO", "HIPERMERCADO", "ALIMENTACIÓN", "ALIMENTACION", "FRUTERÍA", "ULTRAMARINOS", "MERCEARIA",
        "HORTIFRUTI", "ATACADÃO", "ATACADAO", "AÇOUGUE", "SUPERMERCATO", "IPERMERCATO", "ALIMENTARI", "MACELLERIA",
        "SPOŻYWCZY", "SPOZYWCZY", "SPOŻYWCZE", "SPOZYWCZE", "DELIKATESY", "KRUIDENIER", "SLAGERIJ", "GROENTEBOER",
        "スーパー", "コンビニ", "マート", "食品", "마트", "슈퍼", "편의점", "식자재", "超市", "超级市场", "超級市場",
        "便利店", "便利商店", "超商", "生鲜", "生鮮"
    )),
    CategoryRule(G_GROCERY, listOf("MARKET", "MARKETİ", "MARKETI", "MARKETLERİ", "MARKETLERI"), nameOnly = true),
    // Türkiye'de lokanta da market de "… GIDA" unvanını taşır: dükkânın yemek-içecek olduğu kesindir.
    CategoryRule(G_FOOD, listOf("GIDA", "GİDA", "FOOD", "FOODS", "LEBENSMITTEL", "BÜFE", "BUFE", "KIOSK", "SNACK BAR"))
)

/**
 * Fiş başlığına bakmadan ürün/ödeme satırlarından anlaşılan kesin işaretler: akaryakıt türleri ve
 * eczane yazısı tüm fişte aranır. Masa numarası ve servis ücreti restoran fişidir.
 */
private val FULL_TEXT_RULES: List<CategoryRule> = listOf(
    CategoryRule(G_FUEL, listOf(
        "MOTORİN", "MOTORIN", "BENZİN", "BENZIN", "KURŞUNSUZ", "KURSUNSUZ", "AKARYAKIT", "EURODIESEL", "KRAFTSTOFF",
        "SUPER E10", "SUPER E5", "SUPER 95", "SUPER PLUS", "GAZOLE", "SP95", "SP98", "SANS PLOMB", "GASÓLEO", "GASOLEO",
        "GASOLINA", "SIN PLOMO", "GASOLIO", "BENZINA", "VERDE 95", "ETANOL", "DIESEL S10", "PALIWO", "BENZYNA",
        "ON EFECTA", "PB95", "PB 95", "EUROSUPER", "UNLEADED",
        "レギュラー", "ハイオク", "軽油", "ガソリン", "휘발유", "경유", "汽油", "柴油", "无铅", "無鉛"
    )),
    CategoryRule(G_PHARMACY, listOf("ECZANE", "ECZANESİ", "ECZANESI", "APOTHEKE", "PHARMACIE", "APTEKA", "APOTHEEK", "薬局", "약국", "药房", "藥局")),
    CategoryRule(G_RESTAURANT, listOf(
        "MASA NO", "MASA:", "GARSON", "SERVİS ÜCRETİ", "SERVIS UCRETI", "TABLE NO", "TABLE #", "SERVER:", "GUESTS",
        "COVERS", "GRATUITY", "TISCH NR", "TISCHNR", "TRINKGELD", "BEDIENUNG", "COUVERT", "POURBOIRE", "MESA NRO", "MESA Nº", "PROPINA",
        "COPERTO", "COPERTI", "TAVOLO", "GORJETA", "TAXA DE SERVIÇO", "STOLIK", "NAPIWEK", "TAFEL NR", "FOOI",
        "テーブル", "卓番", "お通し", "테이블", "봉사료", "桌号", "桌號", "台号", "服务费", "服務費"
    ))
)

private fun firstRuleMatch(text: String, rules: List<CategoryRule>, includeNameOnly: Boolean): ReceiptCategoryGuess? {
    if (text.isBlank()) return null
    val haystack = normalizeKeyword(text)
    return rules.firstOrNull { rule ->
        (includeNameOnly || !rule.nameOnly) && rule.keywords.any { containsNormalizedKeyword(haystack, it) }
    }?.guess
}

/**
 * Kategori ve alt kategori tahmini: önce bilinen zincir, sonra mağaza adı, sonra fişin başı ve sonu
 * (ad, unvan, web adresi), en son tüm metindeki kesin işaretler. Bulunamazsa GENERAL (kullanıcı seçer).
 */
private fun detectReceiptCategory(
    rows: List<OcrRow>,
    currency: CurrencyInfo,
    merchantName: String?,
    known: KnownMerchant?
): ReceiptCategoryGuess {
    known?.guess?.let { return it }
    merchantName?.let { name -> firstRuleMatch(name, CATEGORY_RULES, includeNameOnly = true)?.let { return it } }
    // Başlık: fişin ilk ve son satırlarından tutar taşımayanlar (unvan, adres, web adresi); kısa fişte
    // ilk satırlar ürün de olabilir ve "KAHVE 45,00" kafe sayılmamalı.
    val header = (rows.take(10) + rows.takeLast(8)).distinct()
        .filter { extractMoneyTokens(it, currency, allowPlainIntegers = false).isEmpty() }
        .joinToString("\n") { it.text }
    firstRuleMatch(header, CATEGORY_RULES, includeNameOnly = false)?.let { return it }
    val full = rows.joinToString("\n") { it.text }
    firstRuleMatch(full, FULL_TEXT_RULES, includeNameOnly = false)?.let { return it }
    return ReceiptCategoryGuess(TransactionCategory.GENERAL)
}

private fun detectPaymentMethod(text: String): PaymentMethod =
    detectPaymentMethodOrNull(text) ?: PaymentMethod.CREDIT_CARD

/** Fişte nakit ya da banka kartı açıkça yazıyorsa onu, yazmıyorsa null döner. */
/**
 * Fişte nakit, banka kartı ya da kredi kartı açıkça yazıyorsa onu, yazmıyorsa null döner.
 * Hepsi kelime olarak aranır: "CASHIER" (kasiyer) ve "CASHBACK" nakit, "SHOPPING" içindeki "PIN" banka kartı sayılmaz.
 */
private fun detectPaymentMethodOrNull(text: String): PaymentMethod? {
    val cash = listOf(
        "CASH", "NAKİT", "NAKIT", "EFEKTIV", "ESPECIES", "EFECTIVO", "CONTANT", "CONTANTE", "CONTANTI", "PEŞİN", "PESIN",
        "DINHEIRO", "GOTÓWKA", "GOTOWKA", "BAR", "BARGELD", "BAR EUR", "KONTANT", "ESPÈCES", "ESPECES", "NUMERAR",
        "NUMERÁRIO", "HOTOVOST", "KÉSZPÉNZ", "KÄTEINEN", "ΜΕΤΡΗΤΑ", "NAĞD", "現金", "现金", "현금", "お預り", "お預かり"
    )
    val debit = listOf(
        "DEBIT", "DÉBITO", "DEBITO", "BANKA KARTI", "BANK CARD", "EC-KARTE", "EC KARTE", "CARTE BANCAIRE", "GIROCARD",
        "KARTA DEBETOWA", "DEBETOWA", "BANCOMAT", "PIN", "BANCONTACT", "DANKORT", "BANKKORT", "PANKKIKORTTI", "MULTIBANCO",
        "EFTPOS", "NETS", "MAESTRO", "BANKKÁRTYA", "TARJETA DE DÉBITO", "CARTÃO DE DÉBITO", "CARTAO DE DEBITO", "PINPAS",
        "PINNEN", "GEPIND", "CB", "CARTE BLEUE",
        "체크카드", "借记卡", "簽帳"
    )
    val credit = listOf(
        "KREDİ KARTI", "KREDI KARTI", "CREDIT CARD", "CREDIT", "VISA", "MASTERCARD", "MASTER CARD", "AMEX", "AMERICAN EXPRESS",
        "KREDITKARTE", "CARTE DE CRÉDIT", "CARTE DE CREDIT", "TARJETA DE CRÉDITO", "TARJETA DE CREDITO", "CARTÃO DE CRÉDITO",
        "CARTAO DE CREDITO", "CARTA DI CREDITO", "KARTA KREDYTOWA", "CREDITCARD", "クレジット", "신용카드", "신용", "信用卡"
    )
    // "BAR" Almanca nakittir ama Türkçe/İtalyanca mekân adıdır: yalnızca tutar ya da para birimiyle birlikte sayılır.
    val withoutVenueBar = Regex("""(?i)(?<!\p{L})BAR(?!\s*(?:EUR|CHF|€|[0-9]|GEGEBEN))(?!\p{L})""").replace(text, " ")
    return when {
        containsAnyKeyword(withoutVenueBar, cash) -> PaymentMethod.CASH
        containsAnyKeyword(text, debit) -> PaymentMethod.DEBIT_CARD
        containsAnyKeyword(text, credit) -> PaymentMethod.CREDIT_CARD
        else -> null
    }
}

// -----------------------------------------------------------------------------
// ALIŞVERİŞ TARİHİ
// -----------------------------------------------------------------------------

// Yıl başta: 2026-12-24, 2026/12/24, 2026.12.24 (ja, zh, ko, ISO) ve 2026年12月24日 / 2026년 12월 24일.
private val YEAR_FIRST_DATE = Regex("""(?<!\d)(20\d{2})[ ]*[-/.年년][ ]*(\d{1,2})[ ]*[-/.月월][ ]*(\d{1,2})(?!\d)""")
// Gün/ay başta: 24.12.2026, 24/12/26, 12/24/2026 (ABD), 24-12-2026.
private val DAY_FIRST_DATE = Regex("""(?<![\d.,/])(\d{1,2})[ ]?([./-])[ ]?(\d{1,2})[ ]?\2[ ]?(20\d{2}|\d{2})(?![\d.,/])""")

/** Ay/gün sırası ay başta olan ülkeler (ABD ve birkaç ülke); diğerlerinde gün başta yazılır. */
private val MONTH_FIRST_COUNTRIES = setOf("US", "PH", "PR", "GU", "AS", "UM", "VI", "FM", "MH", "PW", "BZ")

private fun safeDate(year: Int, month: Int, day: Int): LocalDate? =
    if (month in 1..12 && day in 1..31) runCatching { LocalDate.of(year, month, day) }.getOrNull() else null

/**
 * Fişteki alışveriş tarihini bulur. Geçerli sayılması için [today]'den en çok bir gün sonra ve en çok
 * 370 gün önce olmalıdır (son kullanma tarihi, kanun numarası gibi tarihler elenir). Gün ile ay
 * belirsizse (24/12 değil 05/06 gibi) önce ülkenin yazım sırası, o tarih geçersizse diğeri denenir.
 */
internal fun extractReceiptDate(text: String, locale: Locale, today: LocalDate): LocalDate? {
    val earliest = today.minusDays(370)
    val latest = today.plusDays(1)
    fun plausible(date: LocalDate?) = date != null && !date.isBefore(earliest) && !date.isAfter(latest)
    val monthFirst = locale.country.uppercase(Locale.ROOT) in MONTH_FIRST_COUNTRIES
    val candidates = mutableListOf<Pair<Int, LocalDate>>()

    for (match in YEAR_FIRST_DATE.findAll(text)) {
        val (y, m, d) = match.destructured
        safeDate(y.toInt(), m.toInt(), d.toInt())?.takeIf { plausible(it) }?.let { candidates += match.range.first to it }
    }
    for (match in DAY_FIRST_DATE.findAll(text)) {
        val first = match.groupValues[1].toInt()
        val second = match.groupValues[3].toInt()
        val rawYear = match.groupValues[4]
        val year = if (rawYear.length == 2) 2000 + rawYear.toInt() else rawYear.toInt()
        val dayFirst = safeDate(year, second, first)
        val monthFirstDate = safeDate(year, first, second)
        val ordered = if (monthFirst) listOf(monthFirstDate, dayFirst) else listOf(dayFirst, monthFirstDate)
        ordered.firstOrNull { plausible(it) }?.let { candidates += match.range.first to it }
    }
    // Fişin başındaki (ilk geçen) tarih alışveriş tarihidir; alt bilgideki iade son tarihi değil.
    return candidates.minByOrNull { it.first }?.second
}

// -----------------------------------------------------------------------------
// SAF METİN AYRIŞTIRICI
// -----------------------------------------------------------------------------

class ReceiptTextAnalyzer(
    private val locale: Locale = Locale.getDefault(),
    private val today: () -> LocalDate = { LocalDate.now() }
) {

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

        val merchantMatch = extractMerchantOrNull(rows, currency)
        val detectedMerchant = merchantMatch?.name
        val categoryGuess = detectReceiptCategory(rows, currency, detectedMerchant, merchantMatch?.known)
        val category = categoryGuess.category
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
            suggestedSubCategoryId = categoryGuess.subCategoryId,
            paymentMethod = paymentMethod,
            rawText = rawText,
            currencyDetected = currency.detected,
            merchantDetected = detectedMerchant != null,
            paymentMethodDetected = paymentMethodDetected,
            purchaseDate = extractReceiptDate(rawText, locale, today()),
            chainId = merchantMatch?.known?.chainId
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

/** Uygulama açılışında: kullanıcının fiş yazı sistemi CJK ise o modelin indirilmesini başlatır (Latin model uygulamada gömülüdür). */
fun prefetchReceiptOcrModel() {
    val script = currentReceiptScript()
    if (script != ReceiptScript.LATIN) warmUpRecognizer(script)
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
    /** Fişten tahmin edilen yerleşik alt kategori; [category] ile birlikte gelir, yoksa null. */
    val subCategoryId: String? = null,
    /** Fişteki alışveriş tarihi; okunamazsa null (kayıt bugünle açılır). */
    val purchaseDate: LocalDate? = null,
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
        // Alt kategori yalnızca kendi kategorisine aitse taşınır ("exp_dining_groceries" → exp_dining).
        subCategoryId = scan.suggestedSubCategoryId?.takeIf {
            scan.suggestedCategory != TransactionCategory.GENERAL && it.startsWith(scan.suggestedCategory.id + "_")
        },
        paymentMethod = scan.paymentMethod.takeIf { scan.paymentMethodDetected },
        purchaseDate = scan.purchaseDate,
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