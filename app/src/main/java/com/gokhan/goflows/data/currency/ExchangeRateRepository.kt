package com.gokhan.goflows.data.currency

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Günlük döviz kurlarını indirir, cihazda saklar ve Compose durumu olarak sunar.
 * Kaynak: ExchangeRate-API'nin anahtarsız açık uç noktası (günde bir güncellenir).
 * İstekte kullanıcıya ait hiçbir bilgi gönderilmez.
 */
object ExchangeRateRepository {
    const val SOURCE_NAME = "ExchangeRate-API"
    private const val ENDPOINT = "https://open.er-api.com/v6/latest/USD"
    private const val PREFS = "goflows_rates"
    private const val KEY_JSON = "rates_json"
    private const val MAX_AGE_MILLIS = 24L * 60 * 60 * 1000

    /** Uygulama açıkken kurların kontrol aralığı: kaynak günde bir güncellendiği için günlük. */
    const val AUTO_REFRESH_MILLIS = 24L * 60 * 60 * 1000

    /** Son bilinen kurlar; hiç indirilemediyse null. */
    var rates by mutableStateOf<ExchangeRates?>(null)
        private set

    var isRefreshing by mutableStateOf(false)
        private set

    /** Son yenileme denemesi başarısız olduysa true (eski kurlar kullanılmaya devam eder). */
    var lastRefreshFailed by mutableStateOf(false)
        private set

    private val mutex = Mutex()

    fun loadCached(context: Context) {
        if (rates != null) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_JSON, null) ?: return
        rates = runCatching { parse(raw) }.getOrNull()
    }

    fun isStale(now: Long = System.currentTimeMillis()): Boolean =
        rates?.let { now - it.updatedAtMillis > MAX_AGE_MILLIS } ?: true

    /** Kurlar eskiyse (veya [force] ise) indirir. Başarılıysa true döner. */
    suspend fun refresh(context: Context, force: Boolean = false): Boolean = mutex.withLock {
        loadCached(context)
        if (!force && !isStale()) return@withLock true
        isRefreshing = true
        try {
            val body = withContext(Dispatchers.IO) { download() }
            val parsed = parse(body, fetchedAt = System.currentTimeMillis())
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putString(KEY_JSON, serialize(parsed))
            }
            rates = parsed
            lastRefreshFailed = false
            true
        } catch (e: Exception) {
            lastRefreshFailed = true
            false
        } finally {
            isRefreshing = false
        }
    }

    private fun download(): String {
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Hem sunucu yanıtını hem de cihazdaki önbellek biçimini çözer.
     * Sunucu: {"result":"success","base_code":"USD","rates":{...}}
     */
    private fun parse(raw: String, fetchedAt: Long? = null): ExchangeRates {
        val json = JSONObject(raw)
        if (json.has("result") && json.optString("result") != "success") error("Kur yanıtı başarısız")
        val base = json.optString("base_code").ifBlank { json.getString("base") }
        val ratesJson = json.getJSONObject("rates")
        val map = buildMap {
            ratesJson.keys().forEach { key ->
                val value = ratesJson.optDouble(key)
                if (value.isFinite() && value > 0.0) put(key.uppercase(), value)
            }
        }
        val updatedAt = fetchedAt ?: json.optLong("updatedAtMillis", 0L)
        return ExchangeRates(base = base.uppercase(), rates = map, updatedAtMillis = updatedAt)
    }

    private fun serialize(rates: ExchangeRates): String = JSONObject().apply {
        put("base", rates.base)
        put("updatedAtMillis", rates.updatedAtMillis)
        put("rates", JSONObject().apply { rates.rates.forEach { (k, v) -> put(k, v) } })
    }.toString()
}
