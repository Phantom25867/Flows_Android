package com.gokhan.goflows.data.cloud

import android.util.Log
import com.gokhan.goflows.data.prices.MarketPriceRepository
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * Kullanıcı verisinin Firestore ile anlık eşitlenmesi (telefon ↔ web ↔ iOS).
 *
 * Firestore asıl kaynaktır; Room ve SharedPreferences yerel kopya olarak kalır.
 * - Yazımlar beklenmez: Firestore çevrimdışıyken yerel önbelleğe yazar ve bağlantı gelince
 *   gönderir. Dinleyiciler bu bekleyen yazımları da anında görür.
 * - Bir toplu yazım en fazla 500 işlem alır; güvenli olsun diye 400'lük parçalar kullanılır.
 *
 * Yapının ayrıntıları Flows_Web deposundaki `docs/veri-modeli.md` belgesindedir.
 */
class CloudSyncRepository(
    private val uid: String,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private val userDoc: DocumentReference get() = firestore.collection("users").document(uid)
    private fun col(name: String): CollectionReference = userDoc.collection(name)
    private val budgetDoc get() = col(BUDGET).document("current")
    private val settingsDoc get() = col(SETTINGS).document("preferences")

    private val _syncError = MutableStateFlow(false)

    /**
     * Bir dinleyici ya da yazım hata verdiyse true olur (ör. güvenlik kuralı reddi). Firestore hata veren
     * dinleyiciyi kapatır; kullanıcı eşitlemenin durduğunu bilsin diye arayüz bunu gösterir.
     */
    val syncError: StateFlow<Boolean> = _syncError.asStateFlow()

    /** Eşitleme yeniden başlarken önceki hatayı siler. */
    fun clearSyncError() {
        _syncError.value = false
    }

    private fun reportError(message: String, error: Exception) {
        Log.w(TAG, message, error)
        _syncError.value = true
    }

    private fun withMeta(data: Map<String, Any?>): Map<String, Any?> =
        data + ("updatedAt" to FieldValue.serverTimestamp())

    // ---------- Dinleyiciler ----------

    /**
     * Koleksiyonu canlı dinler. [parse] bozuk belgede null döndürür (atlanır).
     * Önbellekten sunucuya geçiş de bildirilir ki ilk eşitleme sunucu görüntüsünü bekleyebilsin.
     */
    fun <T> listen(
        collection: String,
        parse: (id: String, data: Map<String, Any?>) -> T?,
        onUpdate: (docs: Map<String, T>, fromCache: Boolean) -> Unit
    ): ListenerRegistration =
        col(collection).addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) { reportError("$collection dinleyicisi hatası", error); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            val docs = snap.documents.mapNotNull { d -> parse(d.id, d.data ?: emptyMap())?.let { d.id to it } }.toMap()
            onUpdate(docs, snap.metadata.isFromCache)
        }

    /** Tek belge dinler; belge yoksa null verilir. */
    private fun listenDoc(
        ref: DocumentReference,
        label: String,
        onUpdate: (data: Map<String, Any?>?, fromCache: Boolean) -> Unit
    ): ListenerRegistration =
        ref.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) { reportError("$label dinleyicisi hatası", error); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            onUpdate(snap.takeIf { it.exists() }?.data, snap.metadata.isFromCache)
        }

    fun listenBudget(onUpdate: (CloudModels.Budget?, Boolean) -> Unit): ListenerRegistration =
        listenDoc(budgetDoc, "Bütçe") { data, fromCache -> onUpdate(data?.let { CloudModels.budgetFromMap(it) }, fromCache) }

    /** Ortak ayarların ham alanları; eksik alanları çağıran kendi değeriyle doldurur. */
    fun listenSettings(onUpdate: (Map<String, Any?>?, Boolean) -> Unit): ListenerRegistration =
        listenDoc(settingsDoc, "Ayar", onUpdate)

    // ---------- Yazımlar ----------

    /** Koleksiyona toplu yazım: [upserts] belge kimliği → alanlar, [deletes] silinecek kimlikler. */
    fun pushChanges(collection: String, upserts: Map<String, Map<String, Any?>>, deletes: List<String>) {
        val ref = col(collection)
        val ops = upserts.map { (id, data) -> WriteOp(ref.document(id), data) } +
            deletes.map { id -> WriteOp(ref.document(id), null) }
        commitInChunks(ops, collection)
    }

    /**
     * Bütçeyi yazar. [previous] (bilinen bulut değeri) varsa yalnızca değişen alanlar `update` ile
     * yazılır; böylece çevrimdışıyken yapılan bir değişiklik başka cihazda değişen limitleri ezmez.
     * İlk yazımda ya da belge bulutta yoksa tam belge yazılır.
     */
    fun pushBudget(previous: CloudModels.Budget?, budget: CloudModels.Budget) {
        val patch = previous?.let { CloudModels.budgetPatch(it, budget) }
        if (patch == null) {
            setFullBudget(budget)
            return
        }
        if (patch.isEmpty()) return
        budgetDoc.update(withMeta(patch.mapValues { (_, v) -> if (v === CloudModels.DeleteField) FieldValue.delete() else v }))
            .addOnFailureListener { error ->
                // Belge silinmişse (yeni kurulum, yarım kalan hesap silme) tam belge yazılır.
                if ((error as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    setFullBudget(budget)
                } else {
                    reportError("Bütçe yazılamadı", error)
                }
            }
    }

    private fun setFullBudget(budget: CloudModels.Budget) {
        budgetDoc.set(withMeta(CloudModels.budgetToMap(budget)))
            .addOnFailureListener { reportError("Bütçe yazılamadı", it) }
    }

    /** Ortak ayarlar merge ile yazılır; [previous] varsa yalnızca değişen ayarlar gönderilir. */
    fun pushSettings(previous: CloudModels.SharedSettings?, settings: CloudModels.SharedSettings) {
        val data = previous?.let { CloudModels.settingsPatch(it, settings) } ?: CloudModels.settingsToMap(settings)
        if (data.isEmpty()) return
        settingsDoc.set(withMeta(data), SetOptions.merge())
            .addOnFailureListener { reportError("Ayarlar yazılamadı", it) }
    }

    // ---------- Silinen otomatik tekrar kayıtları ----------

    /**
     * `autoRecordDismissals` koleksiyonunu dinler: bütün cihazlarda silinen otomatik kayıtların kimlikleri.
     * Bu koleksiyon yeni olduğu için güvenlik kuralları henüz yayınlanmamış olabilir: hata eşitleme
     * hatası sayılmaz, boş liste ve sunucu yanıtı gibi bildirilir (otomatik kayıt yerel listeyle çalışır).
     */
    fun listenAutoRecordDismissals(onUpdate: (ids: Set<String>, fromCache: Boolean) -> Unit): ListenerRegistration =
        col(AUTO_DISMISSALS).addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) {
                Log.w(TAG, "Silinen otomatik kayıtlar okunamadı", error)
                onUpdate(emptySet(), false)
                return@addSnapshotListener
            }
            snap ?: return@addSnapshotListener
            onUpdate(snap.documents.map { it.id }.filter(CloudModels::isDismissalId).toSet(), snap.metadata.isFromCache)
        }

    /** Silinen otomatik kayıtları buluta yazar. Hata yalnızca günlüğe yazılır (bkz. [listenAutoRecordDismissals]). */
    fun pushAutoRecordDismissals(ids: Collection<String>) {
        val valid = ids.filter(CloudModels::isDismissalId).distinct()
        valid.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { id -> batch.set(col(AUTO_DISMISSALS).document(id), withMeta(CloudModels.dismissalToMap(id))) }
            batch.commit().addOnFailureListener { Log.w(TAG, "Silinen otomatik kayıt yazılamadı", it) }
        }
    }

    /** Süresi dolmuş silme kayıtlarını temizler (en iyi çaba). */
    fun deleteAutoRecordDismissals(ids: Collection<String>) {
        ids.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.delete(col(AUTO_DISMISSALS).document(it)) }
            batch.commit().addOnFailureListener { Log.w(TAG, "Eski silme kayıtları temizlenemedi", it) }
        }
    }

    /** Bu cihazın yerel verisi buluta ilk kez yüklendiğinde profilde işaretlenir (bilgi amaçlı). */
    fun markMigrated() {
        userDoc.set(mapOf("uid" to uid, "cloudMigratedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .addOnFailureListener { Log.w(TAG, "Yükleme işareti yazılamadı", it) }
    }

    /**
     * Hesap silme: kullanıcının Firestore'daki bütün verisini siler. Sıra `docs/veri-modeli.md`
     * → "Hesap silme" ile aynıdır: önce deletingAt, sonra alt koleksiyonlar, en son profil.
     * Yazımlar beklenir; sunucuya ulaşılamazsa hata fırlatır ve kullanıcı tekrar deneyebilir.
     */
    suspend fun deleteAllUserData() {
        userDoc.set(mapOf("uid" to uid, "deletingAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        deleteSharedPrices()
        for (name in ALL_COLLECTIONS + MARKET_COLLECTIONS) {
            deleteCollection(name)
        }
        // Kuralları henüz yayınlanmamış olabilecek yeni koleksiyon: hata hesap silmeyi durdurmaz.
        runCatching { deleteCollection(AUTO_DISMISSALS) }
            .onFailure { Log.w(TAG, "Silinen otomatik kayıtlar silinemedi", it) }
        userDoc.delete().await()
    }

    private suspend fun deleteCollection(name: String) {
        val docs = col(name).get(Source.SERVER).await().documents
        docs.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }

    /**
     * Ortak market fiyatları: kullanıcının paylaştığı her `prices/{id}` raporu silinir. Kurallar silmeyi
     * sahiplik kaydı (priceClaims) dururken izin verdiği için bu adım priceClaims'ten önce gelir.
     * Tek tek raporların silme hataları yutulur (rapor zaten silinmiş olabilir).
     */
    private suspend fun deleteSharedPrices() {
        val prices = firestore.collection(MarketPriceRepository.PRICES)
        val ids = col(MarketPriceRepository.PRICE_CLAIMS).get(Source.SERVER).await().documents.map { it.id }
        ids.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.delete(prices.document(it)) }
            val committed = runCatching { batch.commit().await() }.isSuccess
            if (!committed) {
                chunk.forEach { id ->
                    runCatching { prices.document(id).delete().await() }
                        .onFailure { Log.w(TAG, "Fiyat raporu silinemedi", it) }
                }
            }
        }
    }

    /** Silme yarıda kaldıysa profildeki `deletingAt` işareti kaldırılır (en iyi çaba). */
    fun clearDeletionMark() {
        userDoc.set(mapOf("uid" to uid, "deletingAt" to FieldValue.delete()), SetOptions.merge())
            .addOnFailureListener { Log.w(TAG, "Silme işareti kaldırılamadı", it) }
    }

    /** Toplu yazımın bir adımı: [data] null ise belge silinir. */
    private class WriteOp(val ref: DocumentReference, val data: Map<String, Any?>?)

    private fun commitInChunks(ops: List<WriteOp>, label: String) {
        ops.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { op ->
                if (op.data == null) batch.delete(op.ref) else batch.set(op.ref, withMeta(op.data))
            }
            batch.commit().addOnFailureListener { reportError("Bulut yazımı başarısız ($label)", it) }
        }
    }

    companion object {
        private const val TAG = "CloudSync"
        private const val BATCH_LIMIT = 400

        const val TRANSACTIONS = "transactions"
        const val CATEGORIES = "categories"
        const val SUBCATEGORIES = "subcategories"
        const val CONTRIBUTIONS = "savingsContributions"
        const val ACCOUNTS = "accounts"
        const val ASSETS = "assets"
        const val TRADES = "assetTrades"
        const val BUDGET = "budget"
        const val SETTINGS = "settings"
        const val AUTO_DISMISSALS = "autoRecordDismissals"

        /** Ortak market fiyatlarının kişiye ait kayıtları; hesap silinirken raporlardan sonra silinir. */
        val MARKET_COLLECTIONS = listOf(
            MarketPriceRepository.PRICE_CLAIMS, MarketPriceRepository.LABEL_KEYS, MarketPriceRepository.SCAN_CREDITS
        )

        /** Hesap silinirken temizlenen bütün alt koleksiyonlar. */
        val ALL_COLLECTIONS = listOf(
            TRANSACTIONS, CATEGORIES, SUBCATEGORIES, BUDGET, CONTRIBUTIONS, SETTINGS, ACCOUNTS, ASSETS, TRADES
        )
    }
}
