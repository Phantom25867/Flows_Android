package com.gokhan.goflows.data.prices

import android.util.Log
import com.gokhan.goflows.data.auth.GuestSession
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
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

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
    /** Telefonda 1 ay tutulan fiyatlar (etiketler burada da kaydedilir); verilmezse yerel kayıt yok. */
    val local: LocalPriceStore? = null,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    /** Misafirde (uid = misafir kimliği) hiçbir uzak çağrı yapılmaz. */
    private val remote: Boolean = !GuestSession.isGuestUser(uid)

    data class State(
        /** `scanCredits/state` en az bir kez okundu mu (önbellekten de olabilir). */
        val creditsLoaded: Boolean = false,
        /** Belge yoksa null (sıfırlarla başlanır). */
        val credits: CreditState? = null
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

    /** Tarama hakkı belgesinin gerçek hâli okundu mu. Okunmadan harcama yazılırsa (set, birleştirmesiz)
     * sunucudaki kazanılmış haklar sıfırlanırdı. */
    @Volatile
    private var creditsKnown = false

    // ---------- Dinleme ----------

    fun start() {
        if (listeners.isNotEmpty()) return
        // Misafir hesapsızdır ve verisi bulutla paylaşılmaz: ortak fiyatlara uzak erişim açılmaz.
        if (!remote) {
            _state.update { it.copy(creditsLoaded = true) }
            return
        }
        listeners = listOf(
            creditsDoc.addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Tarama hakkı dinleyicisi hatası", error)
                    _state.update { it.copy(creditsLoaded = true) }
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                // Belge varsa ya da sunucu "belge yok" dediyse durum gerçektir; önbellekteki boş görüntü değildir.
                if (snap.exists() || !snap.metadata.isFromCache) creditsKnown = true
                _state.update {
                    it.copy(creditsLoaded = true, credits = MarketPrices.creditStateFromMap(snap.takeIf { s -> s.exists() }?.data))
                }
            }
        )
    }

    fun stop() {
        listeners.forEach { it.remove() }
        listeners = emptyList()
        scope.coroutineContext.cancelChildren()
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
        // Durum bilinmiyorsa (çevrimdışı ilk açılış, dinleyici hatası) yazılmaz; tarama yine engellenmez.
        if (!creditsKnown) return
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
        storeName: String?,
        city: String? = null
    ): LabelOutcome {
        if (!remote) return LabelOutcome.FAILED
        val now = System.currentTimeMillis()
        val report = MarketPrices.buildReport(
            MarketPrices.newReportId(), productName, price, currency, chain, storeName, MarketPrices.SOURCE_LABEL, now, city
        ) ?: return LabelOutcome.FAILED
        val key = report.indexKey
        // Etiket, paylaşım sonucu ne olursa olsun telefondaki 1 aylık kayda girer (aynı rapor kimliğiyle).
        local?.add(listOf(MarketPrices.localFromReport(report, MarketPrices.chainDisplayName(chain, report.storeName))))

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
        if (!remote || reports.isEmpty()) return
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

    // ---------- Sesle fiyat ----------

    /**
     * Sesle girilen fiyatı arka planda paylaşır: prices(source='voice') + priceClaims. Hak kazandırmaz,
     * indeksi ve hak kayıtlarını değiştirmez. Hatalar yutulur.
     */
    fun shareVoice(report: PriceReport) {
        if (!remote || report.source != MarketPrices.SOURCE_VOICE) return
        scope.launch {
            try {
                commitReport(report, existing = null, inBand = false, earnedState = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Sesli fiyat paylaşılamadı (${report.productKey})", e)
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

    /**
     * Ürün havuzu araması: `tokens array-contains-any` (en çok 300 belge). Süzme (30 gün, kelime eşleşmesi)
     * istemcide [MarketPrices.searchRows] ile yapılır.
     */
    suspend fun searchPool(tokens: List<String>): List<MarketPrices.PoolPrice> {
        if (tokens.isEmpty()) return emptyList()
        return prices.whereArrayContainsAny("tokens", tokens.take(MAX_ARRAY_CONTAINS_ANY))
            .limit(POOL_SEARCH_LIMIT)
            .get().await()
            .documents.mapNotNull { doc -> doc.data?.let { MarketPrices.poolPriceFromMap(doc.id, it) } }
    }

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
        private const val POOL_SEARCH_LIMIT = 300L
        private const val MAX_ARRAY_CONTAINS_ANY = 30
        private const val READ_TIMEOUT_MS = 15_000L
        private const val WRITE_TIMEOUT_MS = 20_000L

        const val PRICES = "prices"
        const val PRICE_INDEX = "priceIndex"
        const val PRICE_CLAIMS = "priceClaims"
        const val LABEL_KEYS = "labelKeys"
        const val SCAN_CREDITS = "scanCredits"
    }
}
