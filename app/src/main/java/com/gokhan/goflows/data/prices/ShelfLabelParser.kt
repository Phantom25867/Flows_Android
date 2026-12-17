package com.gokhan.goflows.data.prices

import java.util.Locale

/** ML Kit'in bir metin satırı: metin ve kutusu (piksel). Android tipinden bağımsız saf veri. */
data class LabelLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val height: Int get() = bottom - top
    val centerY: Float get() = (top + bottom) / 2f
}

/** Raf etiketinden okunan ürün adı (boş olabilir) ve fiyat. */
data class ShelfLabel(
    val productName: String,
    val price: Double
)

/**
 * Raf etiketi fotoğrafından ad ve fiyat çıkaran saf ayrıştırıcı.
 *
 * - Fiyat: kuruşlu tutarlar ("32,50", "32.50 TL", "₺1.049,90") içinden yazısı en büyük olan; yoksa
 *   büyük tam sayı + hemen sağında/üstünde küçük 2 haneli sayı ("32" + "50"). Birim fiyat satırları
 *   ("1 KG:", "KG FİYATI", "/KG", "BİRİM FİYAT", "LT FİYATI"), barkod (8+ rakam) ve tarih satırları elenir.
 * - Ürün adı: fiyat/birim/barkod/tarih olmayan, harf ağırlıklı satırlardan en üstteki 1–2 satır (≤80).
 * - Fiyat bulunamazsa null.
 */
object ShelfLabelParser {

    private val DECIMAL_PRICE = Regex("""(?<![\d.,])(\d{1,3}(?:[.\s'’]\d{3})+|\d{1,6})\s?[.,]\s?(\d{2})(?![\d])""")
    private val INTEGER_ONLY = Regex("""^\D{0,3}?(\d{1,5})\D{0,3}$""")
    private val TWO_DIGITS = Regex("""^[.,]?\s*(\d{2})\s*$""")
    private val BARCODE = Regex("""\d{8,}""")
    private val DATE = Regex("""\b\d{1,2}\s?[./-]\s?\d{1,2}\s?[./-]\s?\d{2,4}\b""")
    private val TIME = Regex("""\b\d{1,2}:\d{2}\b""")
    private val CURRENCY_ONLY = Regex("""^(tl|try|₺|t|tl\.)$""")

    // Eşleştirme sadeleştirilmiş (Türkçe katlanmış, küçük harf) metinde yapılır.
    // Birim fiyat satırı işaretleri: bu satırlar ne fiyat ne ad sayılır.
    private val UNIT_PRICE_MARKERS = listOf(
        "kg fiyati", "lt fiyati", "l fiyati", "litre fiyati", "birim fiyat",
        "/kg", "/ kg", "/lt", "/ lt", "/100", "/ad", "kg:", "lt:", "tl/l"
    )
    // Yalnızca fiyat aramasında elenen miktar işaretleri ("1 KG 65,00"); ürün adında boy bilgisi olarak kalır.
    private val UNIT_AMOUNT_MARKERS = listOf("1 kg", "1kg", "1 lt", "1lt", "1 l ", "100 g", "100g", "100 ml", "100ml")
    private val NAME_STOP_WORDS = listOf(
        "fiyat", "tarih", "kdv", "barkod", "birim", "mense", "uretim", "uretici", "ithalatci", "tedarikci",
        "etiket", "degisiklik", "guncelleme", "stok", "kod", "www", "http"
    )
    private val CHAIN_WORDS: Set<String> = MarketPrices.TR_CHAINS
        .flatMap { (id, name) -> listOf(id, normalize(name)) }
        .toSet()

    fun parse(lines: List<LabelLine>): ShelfLabel? {
        val clean = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        if (clean.isEmpty()) return null

        val priceLine = findDecimalPrice(clean) ?: findSplitPrice(clean) ?: return null
        val name = findName(clean, priceLine.usedLines)
        return ShelfLabel(name, priceLine.price)
    }

    private class PriceHit(val price: Double, val height: Int, val top: Int, val usedLines: Set<LabelLine>)

    private fun findDecimalPrice(lines: List<LabelLine>): PriceHit? {
        val hits = mutableListOf<PriceHit>()
        for (line in lines) {
            if (isExcludedForPrice(line.text)) continue
            val masked = DATE.replace(line.text, " ")
            for (match in DECIMAL_PRICE.findAll(masked)) {
                val value = parseAmount(match.groupValues[1], match.groupValues[2]) ?: continue
                hits += PriceHit(value, line.height, line.top, setOf(line))
            }
        }
        // En büyük yazı; eşitse üstteki, aynı satırda ilk eşleşme.
        return hits.maxWithOrNull(compareBy<PriceHit> { it.height }.thenByDescending { it.top })
    }

    private fun findSplitPrice(lines: List<LabelLine>): PriceHit? {
        val candidates = lines.filter { !isExcludedForPrice(it.text) }
        val bigs = candidates.mapNotNull { line ->
            val m = INTEGER_ONLY.find(line.text) ?: return@mapNotNull null
            line to m.groupValues[1]
        }.sortedByDescending { it.first.height }
        for ((big, whole) in bigs) {
            if (whole.length > 1 && whole.startsWith("0")) continue
            val small = candidates.firstOrNull { other ->
                if (other === big || other.height >= big.height * 0.85) return@firstOrNull false
                if (!TWO_DIGITS.matches(other.text)) return@firstOrNull false
                val gap = other.left - big.right
                // Hemen sağında (küçük bir boşlukla) ve büyük sayının üst yarısında başlıyor.
                gap >= -big.height / 3 && gap <= big.height &&
                    other.top >= big.top - big.height / 3 && other.centerY <= big.centerY + big.height / 6f
            }
            if (small != null) {
                val cents = TWO_DIGITS.find(small.text)!!.groupValues[1]
                val value = parseAmount(whole, cents) ?: continue
                return PriceHit(value, big.height, big.top, setOf(big, small))
            }
        }
        // Aynı satırda "32 50" gibi okunmuş üstsimge kuruş.
        for (line in candidates.sortedByDescending { it.height }) {
            val m = Regex("""^\D{0,3}?(\d{1,5})\s+(\d{2})\D{0,3}$""").find(line.text) ?: continue
            val value = parseAmount(m.groupValues[1], m.groupValues[2]) ?: continue
            return PriceHit(value, line.height, line.top, setOf(line))
        }
        return null
    }

    /** "1.049" + "90" → 1049.90. Binlik ayraçları (nokta, boşluk, kesme) atılır. */
    private fun parseAmount(whole: String, cents: String): Double? {
        val digits = whole.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        val value = "$digits.$cents".toDoubleOrNull() ?: return null
        return MarketPrices.normalizePrice(value)
    }

    private fun isExcludedForPrice(text: String): Boolean {
        val n = normalize(text)
        if (BARCODE.containsMatchIn(text.replace(" ", ""))) return true
        if (UNIT_PRICE_MARKERS.any { n.contains(it) }) return true
        if (UNIT_AMOUNT_MARKERS.any { "$n ".contains(it) } && !n.contains("tl") && !text.contains('₺')) return true
        if (DATE.containsMatchIn(text) && !DECIMAL_PRICE.containsMatchIn(DATE.replace(text, " "))) return true
        return false
    }

    private fun findName(lines: List<LabelLine>, priceLines: Set<LabelLine>): String {
        val nameLines = lines
            .filter { it !in priceLines && isNameLike(it.text) }
            .sortedBy { it.top }
        val first = nameLines.firstOrNull() ?: return ""
        val parts = mutableListOf(first)
        val second = nameLines.getOrNull(1)
        // İkinci satır ancak hemen altındaysa ve yazısı benzer boydaysa adın devamıdır.
        if (second != null && second.top - first.bottom <= first.height &&
            second.height >= first.height * 0.6 && second.height <= first.height * 1.6
        ) {
            parts += second
        }
        return MarketPrices.cleanProductName(parts.joinToString(" ") { it.text })
    }

    private fun isNameLike(text: String): Boolean {
        val n = normalize(text)
        if (CURRENCY_ONLY.matches(n) || n in CHAIN_WORDS) return false
        if (BARCODE.containsMatchIn(text.replace(" ", ""))) return false
        if (DATE.containsMatchIn(text) || TIME.containsMatchIn(text)) return false
        if (DECIMAL_PRICE.containsMatchIn(text)) return false
        if (UNIT_PRICE_MARKERS.any { n.contains(it) }) return false
        if (NAME_STOP_WORDS.any { word -> n.split(' ', ':', '/', '.').any { it.startsWith(word) } }) return false
        val letters = text.count { it.isLetter() }
        val digits = text.count { it.isDigit() }
        return letters >= 3 && letters >= digits * 2
    }

    /** Türkçe katlanmış, küçük harfli, tek boşluklu metin. */
    private fun normalize(text: String): String {
        val lowered = text.replace('İ', 'i').replace('I', 'ı').lowercase(Locale.ROOT)
        return lowered
            .replace('ı', 'i').replace('ş', 's').replace('ğ', 'g')
            .replace('ü', 'u').replace('ö', 'o').replace('ç', 'c')
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

/** Kısa yol: `parseShelfLabel(lines)`. */
fun parseShelfLabel(lines: List<LabelLine>): ShelfLabel? = ShelfLabelParser.parse(lines)
