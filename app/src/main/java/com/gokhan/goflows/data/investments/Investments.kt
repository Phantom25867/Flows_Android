package com.gokhan.goflows.data.investments

import com.gokhan.goflows.data.currency.AppCountry

/**
 * Yatırım (altın, gümüş, hisse, kripto) modeli ve portföy hesapları.
 * Saf Kotlin tutulur (Android bağımlılığı yok) ki JVM testleriyle doğrulanabilsin.
 */
enum class AssetKind { GOLD, SILVER, STOCK, CRYPTO }

/** Fiyatın alındığı kaynak; saklama adı enum adıdır. */
enum class PriceSource {
    /** altinkaynak.com açık JSON akışı (Türkiye: gram, çeyrek, yarım, tam ...; TRY). */
    ALTINKAYNAK,

    /** gold-api.com: ons altın/gümüş, istenen para biriminde. */
    GOLD_API,

    /** Yahoo Finance grafik uç noktası: hisse, fon, ETF (hissenin kendi biriminde). */
    YAHOO,

    /** CoinGecko: kripto paralar, istenen para biriminde. */
    COINGECKO;

    companion object {
        fun fromStorage(value: String?): PriceSource? = entries.firstOrNull { it.name == value }
    }
}

/** Birim: gram, ons, adet (sikke/hisse) veya kripto birimi. */
enum class AssetUnit { GRAM, OUNCE, PIECE, SHARE, COIN }

/**
 * Bir kaynaktan gelen güncel fiyat. [price] değerleme fiyatıdır (kuyumcuda alış/"bid";
 * elde tutulan varlığın satılırsa getireceği tutar). [ask] alım fiyatıdır (varsa).
 */
data class Quote(
    val price: Double,
    val currency: String,
    val updatedAtMillis: Long,
    val changePercent: Double? = null,
    val ask: Double? = null
)

enum class TradeSide { BUY, SELL }

data class TradeInfo(
    val side: TradeSide,
    val quantity: Double,
    val unitPrice: Double,
    val timestamp: Long
)

/**
 * Pozisyon: eldeki miktar, ortalama maliyet (birim başına) ve gerçekleşen kâr/zarar.
 * Ortalama maliyet yöntemi: satış eldeki ortalama maliyeti değiştirmez, kâr/zararı gerçekleştirir.
 */
data class Position(
    val quantity: Double,
    val averageCost: Double,
    val realizedProfit: Double
) {
    val costBasis: Double get() = quantity * averageCost

    fun marketValue(price: Double): Double = quantity * price

    fun unrealizedProfit(price: Double): Double = marketValue(price) - costBasis

    /** Maliyete göre kâr/zarar yüzdesi; maliyet yoksa null. */
    fun unrealizedPercent(price: Double): Double? =
        if (costBasis > 0.0) unrealizedProfit(price) / costBasis * 100.0 else null

    companion object {
        /** Çok küçük artıklar (ör. 0,1 + 0,2 − 0,3) sıfır sayılır. */
        const val EPSILON = 1e-9

        fun of(trades: List<TradeInfo>): Position {
            var quantity = 0.0
            var cost = 0.0
            var realized = 0.0
            trades.sortedBy { it.timestamp }.forEach { trade ->
                if (!trade.quantity.isFinite() || trade.quantity <= 0.0 || !trade.unitPrice.isFinite()) return@forEach
                when (trade.side) {
                    TradeSide.BUY -> {
                        quantity += trade.quantity
                        cost += trade.quantity * trade.unitPrice
                    }
                    TradeSide.SELL -> {
                        val sold = minOf(trade.quantity, quantity)
                        if (sold <= 0.0) return@forEach
                        val average = if (quantity > 0.0) cost / quantity else 0.0
                        realized += sold * (trade.unitPrice - average)
                        quantity -= sold
                        cost -= sold * average
                        if (quantity < EPSILON) {
                            quantity = 0.0
                            cost = 0.0
                        }
                    }
                }
            }
            val average = if (quantity > 0.0) cost / quantity else 0.0
            return Position(quantity, average, realized)
        }
    }
}

/**
 * Seçilebilir hazır altın/gümüş ürünü. [code] kaynağın kodudur (altinkaynak "C" = çeyrek,
 * gold-api "XAU"). [perUnitFactor] kaynak fiyatını ürün birimine çevirir (ons → gram için 1/31,1035).
 * [nameKey] arayüzde çevrilen metin anahtarıdır.
 */
data class MetalProduct(
    val id: String,
    val kind: AssetKind,
    val source: PriceSource,
    val code: String,
    val unit: AssetUnit,
    val nameKey: String,
    val perUnitFactor: Double = 1.0
)

object MetalCatalog {
    const val GRAMS_PER_TROY_OUNCE = 31.1034768

    /** Türkiye: kuyumcu fiyatları (altinkaynak.com), TRY. */
    private val turkey = listOf(
        MetalProduct("tr_gram", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "GA", AssetUnit.GRAM, "metal_gold_gram"),
        MetalProduct("tr_quarter", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "C", AssetUnit.PIECE, "metal_gold_quarter"),
        MetalProduct("tr_half", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "Y", AssetUnit.PIECE, "metal_gold_half"),
        MetalProduct("tr_full", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "T", AssetUnit.PIECE, "metal_gold_full"),
        MetalProduct("tr_ata", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "PA", AssetUnit.PIECE, "metal_gold_ata"),
        MetalProduct("tr_ata5", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "A5", AssetUnit.PIECE, "metal_gold_ata5"),
        MetalProduct("tr_gremse", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "G", AssetUnit.PIECE, "metal_gold_gremse"),
        MetalProduct("tr_22k", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "PB", AssetUnit.GRAM, "metal_gold_22k"),
        MetalProduct("tr_18k", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "18", AssetUnit.GRAM, "metal_gold_18k"),
        MetalProduct("tr_14k", AssetKind.GOLD, PriceSource.ALTINKAYNAK, "14", AssetUnit.GRAM, "metal_gold_14k"),
        MetalProduct("tr_silver_gram", AssetKind.SILVER, PriceSource.ALTINKAYNAK, "AG_T", AssetUnit.GRAM, "metal_silver_gram")
    )

    /** Dünya geneli: ons fiyatı (gold-api.com) kullanıcının para biriminde; gram = ons / 31,1035. */
    private val global = listOf(
        MetalProduct("xau_gram", AssetKind.GOLD, PriceSource.GOLD_API, "XAU", AssetUnit.GRAM, "metal_gold_gram", 1.0 / GRAMS_PER_TROY_OUNCE),
        MetalProduct("xau_ounce", AssetKind.GOLD, PriceSource.GOLD_API, "XAU", AssetUnit.OUNCE, "metal_gold_ounce"),
        MetalProduct("xag_gram", AssetKind.SILVER, PriceSource.GOLD_API, "XAG", AssetUnit.GRAM, "metal_silver_gram", 1.0 / GRAMS_PER_TROY_OUNCE),
        MetalProduct("xag_ounce", AssetKind.SILVER, PriceSource.GOLD_API, "XAG", AssetUnit.OUNCE, "metal_silver_ounce")
    )

    /** Ülkeye göre ürün listesi: Türkiye'de kuyumcu ürünleri önce, ardından ons fiyatları. */
    fun forCountry(country: AppCountry): List<MetalProduct> =
        if (country == AppCountry.TURKEY) turkey + global.filter { it.unit == AssetUnit.OUNCE } else global

    fun byId(id: String): MetalProduct? = (turkey + global).firstOrNull { it.id == id }
}

/**
 * Hisse aramasında ülkenin borsasına öncelik vermek için Yahoo sembol sonekleri.
 * Boş sonek ABD borsalarıdır (AAPL, MSFT).
 */
object StockMarkets {
    fun suffixesFor(country: AppCountry): List<String> = when (country) {
        AppCountry.TURKEY -> listOf(".IS")
        AppCountry.USA -> listOf("")
        AppCountry.UK -> listOf(".L")
        AppCountry.IRELAND -> listOf(".IR", ".L")
        AppCountry.CANADA -> listOf(".TO", ".V")
        AppCountry.AUSTRALIA -> listOf(".AX")
        AppCountry.NEW_ZEALAND -> listOf(".NZ")
        AppCountry.GERMANY -> listOf(".DE", ".F")
        AppCountry.AUSTRIA -> listOf(".VI")
        AppCountry.SWITZERLAND -> listOf(".SW")
        AppCountry.FRANCE -> listOf(".PA")
        AppCountry.BELGIUM -> listOf(".BR")
        AppCountry.NETHERLANDS -> listOf(".AS")
        AppCountry.ITALY -> listOf(".MI")
        AppCountry.SPAIN -> listOf(".MC")
        AppCountry.PORTUGAL -> listOf(".LS")
        AppCountry.BRAZIL -> listOf(".SA")
        AppCountry.MEXICO -> listOf(".MX")
        AppCountry.POLAND -> listOf(".WA")
        AppCountry.CZECHIA -> listOf(".PR")
        AppCountry.HUNGARY -> listOf(".BD")
        AppCountry.ROMANIA -> listOf(".RO")
        AppCountry.GREECE -> listOf(".AT")
        AppCountry.SWEDEN -> listOf(".ST")
        AppCountry.NORWAY -> listOf(".OL")
        AppCountry.DENMARK -> listOf(".CO")
        AppCountry.FINLAND -> listOf(".HE")
        AppCountry.JAPAN -> listOf(".T")
        AppCountry.SOUTH_KOREA -> listOf(".KS", ".KQ")
        AppCountry.CHINA -> listOf(".SS", ".SZ")
        AppCountry.HONG_KONG -> listOf(".HK")
        AppCountry.TAIWAN -> listOf(".TW", ".TWO")
        AppCountry.SINGAPORE -> listOf(".SI")
        AppCountry.INDIA -> listOf(".NS", ".BO")
        AppCountry.SOUTH_AFRICA -> listOf(".JO")
        AppCountry.ARGENTINA -> listOf(".BA")
        AppCountry.CHILE -> listOf(".SN")
        AppCountry.SAUDI_ARABIA -> listOf(".SR")
        AppCountry.ISRAEL -> listOf(".TA")
        AppCountry.THAILAND -> listOf(".BK")
        AppCountry.MALAYSIA -> listOf(".KL")
        AppCountry.INDONESIA -> listOf(".JK")
        AppCountry.ESTONIA -> listOf(".TL")
        AppCountry.LATVIA -> listOf(".RG")
        AppCountry.LITHUANIA -> listOf(".VS")
        else -> emptyList()
    }

    /** Sembol ülkenin borsasında mı? ("" soneki noktasız ABD sembolü demektir.) */
    fun isLocal(symbol: String, country: AppCountry): Boolean =
        suffixesFor(country).any { suffix ->
            if (suffix.isEmpty()) !symbol.contains('.') else symbol.endsWith(suffix, ignoreCase = true)
        }

    /** Arama sonuçlarını sıralar: önce ülkenin borsası, sonra kaynağın sırası korunur. */
    fun <T> rankForCountry(results: List<T>, country: AppCountry, symbolOf: (T) -> String): List<T> =
        results.withIndex()
            .sortedWith(compareBy({ if (isLocal(symbolOf(it.value), country)) 0 else 1 }, { it.index }))
            .map { it.value }
}

/** Varlığın fiyat kaynağındaki sembolü ve kaynak fiyatını varlık birimine çeviren çarpan. */
data class PriceKey(val source: PriceSource, val symbol: String, val factor: Double)

object InvestmentValuation {
    /** Katalog ürünlerinde (altın/gümüş) kaynak kodu ürün kimliğinden gelir; diğerlerinde sembolün kendisidir. */
    fun priceKey(source: PriceSource, symbol: String): PriceKey {
        val product = MetalCatalog.byId(symbol)
        return if (product != null) PriceKey(product.source, product.code, product.perUnitFactor)
        else PriceKey(source, symbol, 1.0)
    }

    /**
     * Varlığın bir biriminin [currency] cinsinden değeri. [useAsk] alım ekranında kuyumcunun
     * satış fiyatını önermek içindir. Kur yoksa null döner.
     */
    fun unitPrice(
        quote: Quote?,
        factor: Double,
        currency: String,
        useAsk: Boolean = false,
        convert: (Double, String, String) -> Double?
    ): Double? {
        quote ?: return null
        val raw = (if (useAsk) quote.ask ?: quote.price else quote.price) * factor
        return convert(raw, quote.currency, currency)
    }
}
