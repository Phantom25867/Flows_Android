package com.gokhan.goflows.data.investments

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Arama sonucu (hisse veya kripto). [currency] biliniyorsa fiyat birimidir. */
data class AssetSearchResult(
    val symbol: String,
    val name: String,
    val exchange: String = "",
    val type: String = ""
)

/**
 * Fiyat kaynaklarının yanıtlarını çözer. Saf Kotlin; ağ ve Android bağımlılığı yoktur.
 * Bozuk veya beklenmeyen yanıtlarda istisna atmak yerine boş sonuç döner.
 */
object PriceParsers {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun parse(raw: String): JsonElement? = runCatching { json.parseToJsonElement(raw) }.getOrNull()

    private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.num(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }

    /**
     * Türkçe biçimli sayı: binlik ayırıcı nokta, ondalık virgül ("6.152" = 6152,
     * "17.228,71" = 17228,71, "67,49" = 67,49).
     */
    fun parseTurkishNumber(raw: String?): Double? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = text.replace(".", "").replace(',', '.')
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    /**
     * altinkaynak.com /public/Gold: [{"Alis":"6.152","Satis":"6.234","Kod":"GA",...}]
     * Değerleme alış (Alis) fiyatıyla, alım önerisi satış (Satis) fiyatıyla yapılır.
     * "XAUUSD" (ons) USD, diğerleri TRY'dir.
     */
    fun altinkaynak(raw: String, now: Long): Map<String, Quote> {
        val array = parse(raw) as? JsonArray ?: return emptyMap()
        return buildMap {
            array.forEach { item ->
                val obj = item.obj() ?: return@forEach
                val code = obj.str("Kod")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
                val bid = parseTurkishNumber(obj.str("Alis")) ?: return@forEach
                val ask = parseTurkishNumber(obj.str("Satis"))
                val currency = if (code == "XAUUSD") "USD" else "TRY"
                put(code, Quote(price = bid, currency = currency, updatedAtMillis = now, ask = ask))
            }
        }
    }

    /** gold-api.com /price/XAU/EUR: {"currency":"EUR","price":3457.16,"symbol":"XAU",...} */
    fun goldApi(raw: String, now: Long): Quote? {
        val obj = parse(raw).obj() ?: return null
        val price = obj.num("price")?.takeIf { it > 0.0 } ?: return null
        val currency = obj.str("currency")?.uppercase() ?: return null
        return Quote(price = price, currency = currency, updatedAtMillis = now)
    }

    /**
     * CoinGecko /simple/price?ids=bitcoin&vs_currencies=try,usd&include_24hr_change=true:
     * {"bitcoin":{"try":2453049,"try_24h_change":0.34,"usd":47938,...}}
     * İlk bulunan tercih edilen birim kullanılır ([currencies] sırasıyla).
     */
    fun coinGeckoPrices(raw: String, currencies: List<String>, now: Long): Map<String, Quote> {
        val root = parse(raw).obj() ?: return emptyMap()
        return buildMap {
            root.forEach { (id, value) ->
                val obj = value.obj() ?: return@forEach
                for (currency in currencies) {
                    val key = currency.lowercase()
                    val price = obj.num(key)?.takeIf { it > 0.0 } ?: continue
                    put(id, Quote(price, currency.uppercase(), now, changePercent = obj.num("${key}_24h_change")))
                    break
                }
            }
        }
    }

    /** CoinGecko /search?query=: {"coins":[{"id":"solana","name":"Solana","symbol":"SOL",...}]} */
    fun coinGeckoSearch(raw: String): List<AssetSearchResult> {
        val coins = parse(raw).obj()?.get("coins") as? JsonArray ?: return emptyList()
        return coins.mapNotNull { item ->
            val obj = item.obj() ?: return@mapNotNull null
            val id = obj.str("id") ?: return@mapNotNull null
            AssetSearchResult(
                symbol = id,
                name = obj.str("name") ?: id,
                exchange = obj.str("symbol")?.uppercase().orEmpty(),
                type = "CRYPTO"
            )
        }
    }

    /**
     * Yahoo /v8/finance/chart/{sembol}: {"chart":{"result":[{"meta":{"currency":"TRY",
     * "regularMarketPrice":334.0,"chartPreviousClose":...,"regularMarketTime":...}}]}}
     * Değişim yüzdesi meta'da yoksa önceki kapanıştan hesaplanır.
     */
    fun yahooChart(raw: String, now: Long): Quote? {
        val meta = parse(raw).obj()?.get("chart").obj()?.get("result")
            ?.let { it as? JsonArray }?.firstOrNull().obj()?.get("meta").obj() ?: return null
        val price = meta.num("regularMarketPrice")?.takeIf { it > 0.0 } ?: return null
        val rawCurrency = meta.str("currency") ?: return null
        // Alt birimle listelenen borsalar: Londra peni (GBp/GBX), Johannesburg sent (ZAc).
        val (currency, divisor) = when (rawCurrency) {
            "GBp", "GBX" -> "GBP" to 100.0
            "ZAc", "ZAC" -> "ZAR" to 100.0
            else -> rawCurrency.uppercase() to 1.0
        }
        val value = price / divisor
        val previous = meta.num("chartPreviousClose") ?: meta.num("previousClose")
        val change = meta.num("regularMarketChangePercent")
            ?: previous?.takeIf { it > 0.0 }?.let { (price - it) / it * 100.0 }
        val time = (meta["regularMarketTime"] as? JsonPrimitive)?.longOrNull?.times(1000) ?: now
        return Quote(price = value, currency = currency, updatedAtMillis = minOf(time, now), changePercent = change)
    }

    /** Yahoo /v1/finance/search: {"quotes":[{"symbol":"THYAO.IS","shortname":"...","exchange":"IST","quoteType":"EQUITY"}]} */
    fun yahooSearch(raw: String): List<AssetSearchResult> {
        val quotes = parse(raw).obj()?.get("quotes") as? JsonArray ?: return emptyList()
        val allowed = setOf("EQUITY", "ETF", "MUTUALFUND", "INDEX")
        return quotes.mapNotNull { item ->
            val obj = item.obj() ?: return@mapNotNull null
            val symbol = obj.str("symbol") ?: return@mapNotNull null
            val type = obj.str("quoteType").orEmpty()
            if (type !in allowed) return@mapNotNull null
            AssetSearchResult(
                symbol = symbol,
                name = (obj.str("longname") ?: obj.str("shortname") ?: symbol).trim(),
                exchange = obj.str("exchDisp") ?: obj.str("exchange").orEmpty(),
                type = type
            )
        }
    }

    // Önbellek biçimi: {"KAYNAK:SEMBOL":{"p":..,"c":"TRY","t":..,"ch":..,"a":..}}
    fun encodeCache(quotes: Map<String, Quote>): String = JsonObject(
        quotes.mapValues { (_, q) ->
            JsonObject(
                buildMap {
                    put("p", JsonPrimitive(q.price))
                    put("c", JsonPrimitive(q.currency))
                    put("t", JsonPrimitive(q.updatedAtMillis))
                    q.changePercent?.let { put("ch", JsonPrimitive(it)) }
                    q.ask?.let { put("a", JsonPrimitive(it)) }
                }
            )
        }
    ).toString()

    fun decodeCache(raw: String): Map<String, Quote> {
        val root = parse(raw).obj() ?: return emptyMap()
        return buildMap {
            root.forEach { (key, value) ->
                val obj = value.obj() ?: return@forEach
                val price = obj.num("p")?.takeIf { it > 0.0 } ?: return@forEach
                val currency = obj.str("c") ?: return@forEach
                val time = (obj["t"] as? JsonPrimitive)?.longOrNull ?: 0L
                put(key, Quote(price, currency, time, obj.num("ch"), obj.num("a")))
            }
        }
    }

}
