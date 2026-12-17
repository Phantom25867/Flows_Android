package com.gokhan.goflows.data.prices

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.gokhan.goflows.data.prices.MarketPrices.LocalPriceItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Kullanıcının telefonda 1 ay tutulan fiyatları (fiş kalemleri, sesli fiyatlar, etiketler).
 * Kullanıcıya özel tercih dosyasında (`goflows_prefs_<uid>`) JSON olarak durur; hesap silinince dosyayla
 * birlikte gider, "tüm verileri sıfırla" [clear] ile temizler. Okumada ve yazmada 30 günden eskiler silinir.
 * Yedeğe ve buluta girmez.
 */
class LocalPriceStore(private val prefs: SharedPreferences) {

    private val lock = Any()

    /** Geçerli kayıtlar (en yeniden eskiye). Eski kayıt varsa dosya da temizlenir. */
    fun load(nowMillis: Long = System.currentTimeMillis()): List<LocalPriceItem> = synchronized(lock) {
        val raw = readRaw()
        val pruned = MarketPrices.pruneLocal(raw, nowMillis)
        if (pruned.size != raw.size) writeRaw(pruned)
        pruned
    }

    /** Kayıt ekler (aynı kimlik varsa yenisi kalır). */
    fun add(items: List<LocalPriceItem>, nowMillis: Long = System.currentTimeMillis()) {
        if (items.isEmpty()) return
        synchronized(lock) {
            val ids = items.map { it.id }.toSet()
            writeRaw(MarketPrices.pruneLocal(items + readRaw().filter { it.id !in ids }, nowMillis))
        }
    }

    fun clear() = synchronized(lock) { prefs.edit { remove(KEY) } }

    private fun readRaw(): List<LocalPriceItem> {
        val json = prefs.getString(KEY, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::fromJson) }
        } catch (e: Exception) {
            Log.w(TAG, "Yerel fiyatlar okunamadı", e)
            emptyList()
        }
    }

    private fun writeRaw(items: List<LocalPriceItem>) {
        val array = JSONArray()
        items.forEach { array.put(toJson(it)) }
        prefs.edit { putString(KEY, array.toString()) }
    }

    private fun toJson(item: LocalPriceItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("store", item.store)
        put("chain", item.chain ?: JSONObject.NULL)
        put("productName", item.productName)
        put("price", item.price)
        put("currency", item.currency)
        put("observedAt", item.observedAt)
        put("source", item.source)
    }

    private fun fromJson(o: JSONObject): LocalPriceItem? {
        val id = o.optString("id").takeIf { it.isNotEmpty() } ?: return null
        val name = o.optString("productName").takeIf { it.isNotEmpty() } ?: return null
        val price = o.optDouble("price", Double.NaN).takeIf { it.isFinite() && it > 0.0 } ?: return null
        val observedAt = o.optLong("observedAt", 0L).takeIf { it > 0L } ?: return null
        return LocalPriceItem(
            id = id,
            store = o.optString("store"),
            chain = if (o.isNull("chain")) null else o.optString("chain").takeIf { it.isNotEmpty() },
            productName = name,
            price = price,
            currency = o.optString("currency").takeIf { it.isNotEmpty() } ?: return null,
            observedAt = observedAt,
            source = o.optString("source").takeIf { it.isNotEmpty() } ?: MarketPrices.SOURCE_RECEIPT
        )
    }

    companion object {
        private const val TAG = "LocalPrices"
        const val KEY = "local_prices_json"
    }
}
