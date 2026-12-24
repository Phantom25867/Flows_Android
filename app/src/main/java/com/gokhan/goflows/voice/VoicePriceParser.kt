package com.gokhan.goflows.voice

import com.gokhan.goflows.data.prices.MarketPrices
import com.gokhan.goflows.ui.screen.detectMarketChainId
import com.gokhan.goflows.ui.screen.marketChainTokens
import java.util.Locale

/**
 * Sesle söylenen ürün fiyatı ("Migros, süt, 70 TL"): market, ürün ve fiyat.
 * [chainId] bilinen zincir kimliğidir; bilinmeyen markette null ve [storeName] söylenen addır.
 * [currencyCode] söylenmediyse null (çağıran kaydın para birimini kullanır).
 */
data class VoicePriceItem(
    val storeName: String,
    val chainId: String?,
    val productName: String,
    val price: Double,
    val currencyCode: String?
)

/** Ürün adından atılan dolgu kelimeleri (katlanmış biçimde). */
private val VOICE_PRICE_FILLERS = setOf(
    "aldim", "bought", "tl", "lira",
    // "Şok Market'ten", "Migros marketten": zincir adının yanındaki "market" ürün adı değildir.
    "market", "marketten", "markette"
)

private val VOICE_WORD = Regex("""[\p{L}\p{N}]+(?:['’][\p{L}]+)?""")

private class SpokenWord(val text: String, val start: Int, val key: String)

/**
 * Söylenen cümleden ürün fiyatı çıkarır; metinde bir tutar (sesli harcamadaki tutar çözümü), bir market
 * ve bir ürün kelimesi yoksa null. Market: bilinen zincir ([detectMarketChainId]) ya da virgülle ayrılmış
 * ilk parça. Ürün: tutar, para birimi, market ve dolgu kelimeleri çıkınca kalan kelimeler (≤80).
 * Saf Kotlin: JVM testleriyle doğrulanır.
 */
fun parseVoicePriceItem(text: String, languageCode: String, mainCurrencyCode: String? = null): VoicePriceItem? {
    if (text.isBlank()) return null
    val amount = VoiceExpenseParser.spokenAmount(text, languageCode, mainCurrencyCode) ?: return null
    val price = MarketPrices.normalizePrice(amount.amountText.toDoubleOrNull()) ?: return null
    val locale = Locale.forLanguageTag(languageCode)

    // Tutar ve para birimi kelimeleri boşlukla silinir (konumlar korunur). Aralıklar hazırlanmış metne göredir
    // (tam genişlikli rakamlar, "1万円" gibi yazımlar çevrilmiş), bu yüzden o metin kullanılır.
    val chars = amount.text.toCharArray()
    amount.consumed.forEach { range -> for (i in range) if (i in chars.indices) chars[i] = ' ' }
    val blanked = String(chars)

    val words = VOICE_WORD.findAll(blanked).map { match ->
        val base = match.value.split('\'', '’').first()
        SpokenWord(match.value, match.range.first, MarketPrices.foldParts(base).joinToString(" "))
    }.filter { it.key.isNotEmpty() }.toList()
    val removed = BooleanArray(words.size)

    val chainId = detectMarketChainId(text)
    val storeName: String
    if (chainId != null) {
        // Zincirin söylenen kelimeleri (ör. "Migros'tan", "Şok") ürün adından çıkarılır.
        val patterns = (marketChainTokens(chainId) + chainId + MarketPrices.chainDisplayName(chainId))
            .map { MarketPrices.foldParts(it) }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.size }
        var i = 0
        while (i < words.size) {
            val hit = patterns.firstOrNull { pattern ->
                i + pattern.size <= words.size && pattern.indices.all { k -> words[i + k].key == pattern[k] }
            }
            if (hit != null) {
                for (k in hit.indices) removed[i + k] = true
                i += hit.size
            } else {
                i++
            }
        }
        storeName = MarketPrices.chainDisplayName(chainId)
    } else {
        // Bilinmeyen market: virgülle ayrılmış (dolu) parçalardan ilki; tek parçaysa market yok sayılır.
        val parts = mutableListOf<IntRange>()
        var from = 0
        for (index in 0..blanked.length) {
            if (index == blanked.length || blanked[index] == ',' || blanked[index] == ';') {
                if (blanked.substring(from, index).any { it.isLetter() }) parts += from until index
                from = index + 1
            }
        }
        if (parts.size < 2) return null
        val first = parts.first()
        val marketWords = words.indices.filter { words[it].start in first && words[it].key !in VOICE_PRICE_FILLERS }
        if (marketWords.isEmpty()) return null
        words.indices.filter { words[it].start in first }.forEach { removed[it] = true }
        storeName = titleCase(marketWords.joinToString(" ") { words[it].text }, locale).take(MarketPrices.MAX_STORE_NAME).trim()
    }

    val productWords = words.indices
        .filter { !removed[it] && words[it].key !in VOICE_PRICE_FILLERS }
        .map { words[it].text.split('\'', '’').first() }
    if (productWords.none { word -> word.any { it.isLetter() } }) return null
    val productName = MarketPrices.cleanProductName(titleCase(productWords.joinToString(" "), locale))
    if (MarketPrices.productKey(productName) == null) return null

    return VoicePriceItem(
        storeName = storeName,
        chainId = chainId,
        productName = productName,
        price = price,
        currencyCode = amount.currencyCode
    )
}

private fun titleCase(text: String, locale: Locale): String =
    text.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
