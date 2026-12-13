package com.gokhan.goflows.data.investments

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Fiyatı istenen varlık. [currency] yalnızca gold-api ve CoinGecko için anlamlıdır; diğerleri kendi biriminde verir. */
data class PriceRequest(val source: PriceSource, val symbol: String, val currency: String)

/**
 * Yatırım fiyatlarını ücretsiz, anahtarsız kaynaklardan indirir ve cihazda saklar:
 * - altinkaynak.com (Türkiye kuyumcu fiyatları), gold-api.com (ons), CoinGecko (kripto),
 *   Yahoo Finance (hisse, fon, ETF).
 * İsteklerde kullanıcıya ait bilgi gönderilmez; yalnızca sembol ve para birimi gider.
 * Fiyatlar [quotes] içinde "KAYNAK:SEMBOL" anahtarıyla tutulur; altın/kripto için sembol,
 * istenen para birimiyle birlikte saklanır ("GOLD_API:XAU/TRY").
 */
object PriceRepository {
    const val SOURCES = "Altınkaynak · gold-api.com · CoinGecko · Yahoo Finance"
    private const val TAG = "PriceRepository"
    private const val PREFS = "goflows_prices"
    private const val KEY_CACHE = "quotes_json"
    private const val MAX_AGE_MILLIS = 15L * 60 * 1000
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    val quotes = mutableStateMapOf<String, Quote>()

    var isRefreshing by mutableStateOf(false)
        private set

    /** Son yenilemede en az bir kaynak başarısız olduysa true (eski fiyatlar kullanılır). */
    var lastRefreshFailed by mutableStateOf(false)
        private set

    var lastRefreshMillis by mutableStateOf(0L)
        private set

    private val mutex = Mutex()
    private var cacheLoaded = false

    fun key(source: PriceSource, symbol: String, currency: String? = null): String =
        if (currency != null && (source == PriceSource.GOLD_API || source == PriceSource.COINGECKO)) {
            "${source.name}:$symbol/${currency.uppercase()}"
        } else {
            "${source.name}:$symbol"
        }

    fun loadCached(context: Context) {
        if (cacheLoaded) return
        cacheLoaded = true
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CACHE, null) ?: return
        quotes.putAll(PriceParsers.decodeCache(raw))
    }

    /** Altın/kripto fiyatlarını [currency] cinsinden (yoksa USD) bulur; hisse kendi birimindedir. */
    fun quoteFor(source: PriceSource, symbol: String, currency: String): Quote? =
        quotes[key(source, symbol, currency)]
            ?: quotes[key(source, symbol, "USD")]
            ?: quotes[key(source, symbol)]

    /**
     * Fiyatları yeniler. [force] değilse son 15 dakikada alınmış fiyatlar tekrar indirilmez.
     * Kaynaklar paralel sorgulanır; biri başarısız olsa da diğerleri güncellenir.
     */
    suspend fun refresh(
        context: Context,
        requests: Collection<PriceRequest>,
        force: Boolean = false
    ): Boolean = mutex.withLock {
        loadCached(context)
        if (requests.isEmpty()) return@withLock true
        val now = System.currentTimeMillis()
        val pending = requests.distinct().filter { request ->
            // Birimi desteklenmeyen kaynakta USD fiyatı da geçerli sayılır (kurla çevrilir).
            force || quoteFor(request.source, request.symbol, request.currency)
                ?.let { now - it.updatedAtMillis > MAX_AGE_MILLIS || it.updatedAtMillis > now } ?: true
        }
        if (pending.isEmpty()) return@withLock true
        isRefreshing = true
        var allOk = true
        try {
            val fresh = withContext(Dispatchers.IO) {
                coroutineScope {
                    // altinkaynak ve Yahoo birimden bağımsızdır; gold-api ve CoinGecko birim başına sorgulanır.
                    pending.groupBy { request ->
                        val byCurrency = request.source == PriceSource.GOLD_API || request.source == PriceSource.COINGECKO
                        request.source to (if (byCurrency) request.currency.uppercase() else "USD")
                    }.map { (group, items) ->
                        val (source, currency) = group
                        async {
                            runCatching { fetch(source, items.map { it.symbol }.distinct(), currency, now) }
                                .onFailure { Log.w(TAG, "Fiyat alınamadı: $source", it) }
                                .getOrNull()
                        }
                    }.awaitAll()
                }
            }
            fresh.forEach { result ->
                if (result == null) allOk = false else quotes.putAll(result)
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putString(KEY_CACHE, PriceParsers.encodeCache(quotes.toMap()))
            }
            lastRefreshMillis = now
            lastRefreshFailed = !allOk
            allOk
        } finally {
            isRefreshing = false
        }
    }

    private fun fetch(source: PriceSource, symbols: List<String>, currency: String, now: Long): Map<String, Quote> =
        when (source) {
            PriceSource.ALTINKAYNAK -> {
                val all = PriceParsers.altinkaynak(download("https://static.altinkaynak.com/public/Gold"), now)
                if (all.isEmpty()) error("altinkaynak boş yanıt")
                // Tüm kodlar saklanır: ürün kataloğu yeni bir ürün seçtiğinde fiyat hazır olur.
                all.mapKeys { (code, _) -> key(PriceSource.ALTINKAYNAK, code) }
            }
            PriceSource.GOLD_API -> buildMap {
                symbols.forEach { metal ->
                    // gold-api her birimi desteklemez (ör. TRY → 404); o zaman USD fiyatı alınır ve kurla çevrilir.
                    val quote = runCatching {
                        PriceParsers.goldApi(download("https://api.gold-api.com/price/${enc(metal)}/${enc(currency.uppercase())}"), now)
                    }.getOrNull() ?: PriceParsers.goldApi(download("https://api.gold-api.com/price/${enc(metal)}"), now)
                    quote?.let { put(key(PriceSource.GOLD_API, metal, it.currency), it) }
                }
                if (isEmpty()) error("gold-api boş yanıt")
            }
            PriceSource.COINGECKO -> {
                val vs = listOf(currency.lowercase(), "usd").distinct()
                val url = "https://api.coingecko.com/api/v3/simple/price?ids=${enc(symbols.joinToString(","))}" +
                    "&vs_currencies=${enc(vs.joinToString(","))}&include_24hr_change=true"
                PriceParsers.coinGeckoPrices(download(url), vs, now)
                    .mapKeys { (id, quote) -> key(PriceSource.COINGECKO, id, quote.currency) }
            }
            PriceSource.YAHOO -> buildMap {
                symbols.forEach { symbol ->
                    runCatching {
                        PriceParsers.yahooChart(
                            download("https://query1.finance.yahoo.com/v8/finance/chart/${enc(symbol)}?range=1d&interval=1d"),
                            now
                        )
                    }.getOrNull()?.let { put(key(PriceSource.YAHOO, symbol), it.copy(updatedAtMillis = now)) }
                }
                if (isEmpty() && symbols.isNotEmpty()) error("Yahoo boş yanıt")
            }
        }

    /** Hisse/fon arama (Yahoo). */
    suspend fun searchStocks(query: String): List<AssetSearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            PriceParsers.yahooSearch(
                download("https://query1.finance.yahoo.com/v1/finance/search?q=${enc(query.trim())}&quotesCount=15&newsCount=0")
            )
        }.getOrElse {
            Log.w(TAG, "Hisse araması başarısız", it)
            throw it
        }
    }

    /** Kripto arama (CoinGecko). */
    suspend fun searchCrypto(query: String): List<AssetSearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        PriceParsers.coinGeckoSearch(download("https://api.coingecko.com/api/v3/search?query=${enc(query.trim())}")).take(15)
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun download(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
