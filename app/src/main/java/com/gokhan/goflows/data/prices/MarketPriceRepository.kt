package com.gokhan.goflows.data.prices

import android.util.Log
import com.gokhan.goflows.data.cloud.CloudModels
import com.gokhan.goflows.data.prices.MarketPrices.CreditState
import com.gokhan.goflows.data.prices.MarketPrices.IndexEntry
import com.gokhan.goflows.data.prices.MarketPrices.LabelOutcome
import com.gokhan.goflows.data.prices.MarketPrices.PriceReport
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Ortak market fiyatlarının Firestore katmanı (`prices`, `priceIndex`, kullanıcının `priceClaims`,
 * `labelKeys`, `scanCredits/state`).
 *
 * Yazım sırası Flows_Web `docs/veri-modeli.md` → "Ortak market fiyatları" ve `firestore.rules` ile
 * birebir aynıdır: her rapor, sahiplik kaydıyla aynı toplu yazımda oluşturulur; indeks yalnızca
 * aralıktaki fiyatla güncellenir; hak yalnızca etiket + indeks + labelKey aynı yazımdayken kazanılır.
 * Herkese açık `prices` belgesinde kullanıcı kimliği ve fişin kişisel bilgileri yoktur.
 */
class MarketPriceRepository(
    private val uid: String,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    data class State(
        /** `scanCredits/state` en az bir kez okundu mu (önbellekten de olabilir). */
        val creditsLoaded: Boolean = false,
        /** Belge yoksa null (sıfırlarla başlanır). */
        val credits: CreditState? = null,
        /** Kullanıcının son paylaştığı ürünlerin anahtarları, en yeniden eskiye. */
        val recentKeys: List<String> = emptyList(),
        /** Bu ürünlerin zincir fiyatları (`priceIndex`). */
        val recentEntries: List<IndexEntry> = emptyList(),
        val recentLoaded: Boolean = false
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val userDoc: DocumentReference get() = firestore.collection("users").document(uid)
    private val claims: CollectionReference get() = userDoc.collection(PRICE_CLAIMS)
    private val labelKeys: CollectionReference get() = userDoc.collection(LABEL_KEYS)
    private val creditsDoc: DocumentReference get() = userDoc.collection(SCAN_CREDITS).document("state")
    private val prices: CollectionReference get() = firestore.collection(PRICES)
    private val priceIndex: CollectionReference get() = firestore.collection(PRICE_INDEX)

    private var listeners: List<ListenerRegistration> = emptyList()
    private var refreshJob: Job? = null

    /** Rapor kimliği → ürün anahtarı (prices belgeleri değişmez; bir kez okunması yeter). */
    private val reportKeys = ConcurrentHashMap<String, String>()

    // ---------- Dinleme ----------

    fun start() {
        if (listeners.isNotEmpty()) return
        listeners = listOf(
            creditsDoc.addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Tarama hakkı dinleyicisi hatası", error)
                    _state.update { it.copy(creditsLoaded = true) }
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                _state.update {
                    it.copy(creditsLoaded = true, credits = MarketPrices.creditStateFromMap(snap.takeIf { s -> s.exists() }?.data))
                }
            },
            claims.orderBy("createdAt", Query.Direction.DESCENDING).limit(CLAIMS_LIMIT)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        Log.w(TAG, "Fiyat paylaşımları dinleyicisi hatası", error)
                        _state.update { it.copy(recentLoaded = true) }
                        return@addSnapshotListener
                    }
                    snap ?: return@addSnapshotListener
                    scheduleRecentRefresh(snap.documents.map { it.id })
                }
        )
    }

    fun stop() {
        listeners.forEach { it.remove() }
        listeners = emptyList()
        scope.coroutineContext.cancelChildren()
        refreshJob = null
    }

    /** Fiyat listesi açılınca son ürünlerin fiyatlarını yeniden okur. */
    fun refreshRecent() {
        if (listeners.isEmpty()) return
        scope.launch {
            val ids = runCatching { claims.orderBy("createdAt", Query.Direction.DESCENDING).limit(CLAIMS_LIMIT).get().await() }
                .getOrNull()?.documents?.map { it.id } ?: return@launch
            loadRecent(ids)
        }
    }

    private fun scheduleRecentRefresh(reportIds: List<String>) {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            // Bekleyen yazım + sunucu onayı art arda gelir; tek okuma yeter.
            delay(400)
            loadRecent(reportIds)
        }
    }

    private suspend fun loadRecent(reportIds: List<String>) {
        try {
            val missing = reportIds.filterNot { reportKeys.containsKey(it) }
            if (missing.isNotEmpty()) {
                coroutineScope {
                    missing.map { id -> async { runCatching { prices.document(id).get().await() }.getOrNull() } }.awaitAll()
                }.filterNotNull().forEach { doc ->
                    (doc.getString("productKey"))?.let { reportKeys[doc.id] = it }
                }
            }
            val keys = reportIds.mapNotNull { reportKeys[it] }.distinct().take(RECENT_PRODUCTS)
            val entries = if (keys.isEmpty()) emptyList() else {
                priceIndex.whereIn("productKey", keys).get().await().documents.mapNotNull { it.toIndexEntry() }
            }
            _state.update { it.copy(recentKeys = keys, recentEntries = entries, recentLoaded = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Son fiyatlar okunamadı", e)
            _state.update { it.copy(recentLoaded = true) }
        }
    }

    // ---------- Fiş tarama hakkı ----------

    fun balance(nowMillis: Long = System.currentTimeMillis()): MarketPrices.CreditBalance =
        MarketPrices.balance(_state.value.credits, nowMillis)

    /** Taramadan önce: hak var mı. Durum henüz okunmadıysa tarama engellenmez. */
    fun canScan(): Boolean = !_state.value.creditsLoaded || balance().canScan

    /**
     * OCR sonuç verdikten sonra bir hak harcar. Yazım beklenmez; çevrimdışıysa Firestore sıraya alır,
     * başarısız olursa tarama yine de engellenmez.
     */
    fun spendScanCredit() {
        val next = MarketPrices.afterSpend(_state.value.credits, System.currentTimeMillis()) ?: return
        // Dinleyici bekleyen yazımı da görür; art arda iki taramada eski değer yeniden yazılmasın.
        _state.update { it.copy(credits = next) }
        creditsDoc.set(withMeta(MarketPrices.creditStateToMap(next)))
            .addOnFailureListener { Log.w(TAG, "Tarama hakkı yazılamadı", it) }
    }

    // ---------- Etiket paylaşımı ----------

    /**
     * Raf etiketinden okunan fiyatı paylaşır ve uygunsa 1 tarama hakkı kazandırır.
     * Okumalar sunucudan yapılır (çevrimdışıysa paylaşım yapılmaz ve [LabelOutcome.FAILED] döner).
     */
    suspend fun shareLabel(
        productName: String,
        price: Double,
        currency: String,
        chain: String,
        storeName: String?
    ): LabelOutcome {
        val now = System.currentTimeMillis()
        val report = MarketPrices.buildReport(
            MarketPrices.newReportId(), productName, price, currency, chain, storeName, MarketPrices.SOURCE_LABEL, now
        ) ?: return LabelOutcome.FAILED
        val key = report.indexKey

        val decision: MarketPrices.EarnDecision
        val existing: IndexEntry?
        val credits: CreditState?
        try {
            val (indexSnap, labelSnap, creditsSnap) = timed(READ_TIMEOUT_MS) {
                coroutineScope {
                    listOf(
                        async { priceIndex.document(key).get(Source.SERVER).await() },
                        async { labelKeys.document(key).get(Source.SERVER).await() },
                        async { creditsDoc.get(Source.SERVER).await() }
                    ).awaitAll()
                }
            }
            existing = indexSnap.takeIf { it.exists() }?.toIndexEntry()
            val labelClaimedAt = if (labelSnap.exists()) millisOf(labelSnap.get("claimedAt")) ?: Long.MAX_VALUE else null
            credits = MarketPrices.creditStateFromMap(creditsSnap.takeIf { it.exists() }?.data)
            decision = MarketPrices.decideEarn(existing, labelClaimedAt, credits, report.price, report.currency, now)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Etiket paylaşımı için okuma yapılamadı", e)
            return LabelOutcome.FAILED
        }

        val earnedState = if (decision.earn) MarketPrices.afterEarn(credits, now, key) else null
        return try {
            commitReport(report, existing, decision.inBand, earnedState)
            MarketPrices.outcomeOf(decision)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val denied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (decision.earn && denied) {
                // Saat farkı ya da yarış: bir kez hak kaydı olmadan dene; sonuç "hak verilmedi".
                Log.w(TAG, "Hak yazımı reddedildi, hak olmadan yeniden deneniyor", e)
                try {
                    commitReport(report, existing, decision.inBand, null)
                    LabelOutcome.NOT_GRANTED
                } catch (retry: CancellationException) {
                    throw retry
                } catch (retry: Exception) {
                    Log.w(TAG, "Etiket paylaşılamadı", retry)
                    LabelOutcome.FAILED
                }
            } else {
                Log.w(TAG, "Etiket paylaşılamadı", e)
                LabelOutcome.FAILED
            }
        }
    }

    // ---------- Fişten paylaşım ----------

    /**
     * Fişteki ürünleri arka planda paylaşır: her ürün ayrı toplu yazım (prices + priceClaims +
     * aralıktaysa priceIndex). Hak kaydı yazılmaz. Hatalar yutulur; kullanıcı akışı etkilenmez.
     */
    fun shareReceipt(reports: List<PriceReport>) {
        if (reports.isEmpty()) return
        scope.launch {
            for (report in reports) {
                try {
                    val snap = timed(READ_TIMEOUT_MS) { priceIndex.document(report.indexKey).get(Source.SERVER).await() }
                    val existing = snap.takeIf { it.exists() }?.toIndexEntry()
                    val inBand = MarketPrices.inBand(existing, report.price, report.currency, System.currentTimeMillis())
                    commitReport(report, existing, inBand, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Fiş fiyatı paylaşılamadı (${report.productKey})", e)
                }
            }
        }
    }

    /**
     * Tek rapor yazımı: prices + priceClaims + (inBand ise) priceIndex + ([earnedState] varsa)
     * labelKeys + scanCredits/state. Sunucu onayı beklenir.
     */
    private suspend fun commitReport(report: PriceReport, existing: IndexEntry?, inBand: Boolean, earnedState: CreditState?) {
        val batch = firestore.batch()
        batch.set(prices.document(report.id), MarketPrices.reportToMap(report) + ("createdAt" to FieldValue.serverTimestamp()))
        batch.set(
            claims.document(report.id),
            mapOf("reportId" to report.id, "source" to report.source, "createdAt" to FieldValue.serverTimestamp())
        )
        if (inBand) {
            val count = (existing?.count ?: 0L) + 1
            batch.set(
                priceIndex.document(report.indexKey),
                MarketPrices.indexToMap(report, count) + ("lastAt" to FieldValue.serverTimestamp())
            )
        }
        if (earnedState != null) {
            batch.set(labelKeys.document(report.indexKey), mapOf("reportId" to report.id, "claimedAt" to FieldValue.serverTimestamp()))
            batch.set(creditsDoc, withMeta(MarketPrices.creditStateToMap(earnedState)))
        }
        // commit() Task<Void> döner ve await() null verir; Unit ile süre aşımından ayrılır.
        timed(WRITE_TIMEOUT_MS) { batch.commit().await(); Unit }
    }

    // ---------- Okumalar ----------

    /** Ürün araması: `productKey` ön ekiyle (tek alanlı aralık sorgusu). */
    suspend fun search(prefix: String): List<IndexEntry> =
        priceIndex.whereGreaterThanOrEqualTo("productKey", prefix)
            .whereLessThan("productKey", prefix + "\uf8ff")
            .limit(SEARCH_LIMIT)
            .get().await()
            .documents.mapNotNull { it.toIndexEntry() }

    // ---------- Yardımcılar ----------

    /** Sunucu cevap vermedi (bağlantı yok). */
    private class NoResponseException : Exception()

    /** Süre aşımında iptal yerine normal hata fırlatır; çağıran "paylaşılamadı" der. */
    private suspend fun <T : Any> timed(millis: Long, block: suspend () -> T): T =
        withTimeoutOrNull(millis) { block() } ?: throw NoResponseException()

    private fun withMeta(data: Map<String, Any?>): Map<String, Any?> =
        data + mapOf("updatedAt" to FieldValue.serverTimestamp(), "updatedBy" to CloudModels.SOURCE)

    private fun DocumentSnapshot.toIndexEntry(): IndexEntry? {
        val fields = data ?: return null
        return MarketPrices.indexEntryFromMap(id, fields, millisOf(get("lastAt")))
    }

    private fun millisOf(value: Any?): Long? = (value as? Timestamp)?.toDate()?.time

    companion object {
        private const val TAG = "MarketPrices"
        private const val CLAIMS_LIMIT = 30L
        private const val RECENT_PRODUCTS = 10
        private const val SEARCH_LIMIT = 200L
        private const val READ_TIMEOUT_MS = 15_000L
        private const val WRITE_TIMEOUT_MS = 20_000L

        const val PRICES = "prices"
        const val PRICE_INDEX = "priceIndex"
        const val PRICE_CLAIMS = "priceClaims"
        const val LABEL_KEYS = "labelKeys"
        const val SCAN_CREDITS = "scanCredits"
    }
}
