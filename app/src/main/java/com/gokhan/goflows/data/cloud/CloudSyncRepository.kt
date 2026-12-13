package com.gokhan.goflows.data.cloud

import android.util.Log
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

/**
 * Kullanıcı verisinin Firestore ile anlık eşitlenmesi (telefon ↔ web).
 *
 * Firestore asıl kaynaktır; Room ve SharedPreferences yerel önbellek olarak kalır.
 * - Yazımlar beklenmez: Firestore çevrimdışıyken yerel önbelleğe yazar ve bağlantı gelince
 *   gönderir. Dinleyiciler bu bekleyen yazımları da anında görür.
 * - Bir toplu yazım en fazla 500 işlem alır; güvenli olsun diye 400'lük parçalar kullanılır.
 *
 * Yapının ayrıntıları web deposundaki `docs/veri-modeli.md` belgesindedir.
 */
class CloudSyncRepository(
    private val uid: String,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private val userDoc: DocumentReference get() = firestore.collection("users").document(uid)
    private val transactions get() = userDoc.collection("transactions")
    private val categories get() = userDoc.collection("categories")
    private val subcategories get() = userDoc.collection("subcategories")
    private val contributions get() = userDoc.collection("savingsContributions")
    private val budgetDoc get() = userDoc.collection("budget").document("current")
    private val settingsDoc get() = userDoc.collection("settings").document("preferences")

    private fun withMeta(data: Map<String, Any?>): Map<String, Any?> =
        data + ("updatedAt" to FieldValue.serverTimestamp())

    // ---------- Dinleyiciler ----------

    /** İşlemleri canlı dinler. Parametre: belge kimliği → ham alanlar. */
    fun listenTransactions(onUpdate: (Map<String, Map<String, Any?>>) -> Unit): ListenerRegistration =
        transactions.addSnapshotListener { snap, error ->
            if (error != null) { Log.w(TAG, "İşlem dinleyicisi hatası", error); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            onUpdate(snap.documents.associate { it.id to (it.data ?: emptyMap()) })
        }

    fun listenCategories(onUpdate: (List<CategoryEntity>, List<SubCategoryEntity>) -> Unit): List<ListenerRegistration> {
        var latestCategories: List<CategoryEntity>? = null
        var latestSubs: List<SubCategoryEntity>? = null
        fun emit() {
            val c = latestCategories ?: return
            val s = latestSubs ?: return
            onUpdate(c, s)
        }
        return listOf(
            categories.addSnapshotListener { snap, error ->
                if (error != null) { Log.w(TAG, "Kategori dinleyicisi hatası", error); return@addSnapshotListener }
                latestCategories = snap?.documents?.mapNotNull { CloudModels.categoryFromMap(it.id, it.data ?: emptyMap()) }
                emit()
            },
            subcategories.addSnapshotListener { snap, error ->
                if (error != null) { Log.w(TAG, "Alt kategori dinleyicisi hatası", error); return@addSnapshotListener }
                latestSubs = snap?.documents?.mapNotNull { CloudModels.subCategoryFromMap(it.id, it.data ?: emptyMap()) }
                emit()
            }
        )
    }

    /** Bütçe belgesi; belge henüz hiç yazılmadıysa null verilir. */
    fun listenBudget(onUpdate: (CloudModels.Budget?) -> Unit): ListenerRegistration =
        budgetDoc.addSnapshotListener { snap, error ->
            if (error != null) { Log.w(TAG, "Bütçe dinleyicisi hatası", error); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            onUpdate(snap.takeIf { it.exists() }?.data?.let { CloudModels.budgetFromMap(it) })
        }

    fun listenContributions(onUpdate: (List<CloudModels.Contribution>) -> Unit): ListenerRegistration =
        contributions.addSnapshotListener { snap, error ->
            if (error != null) { Log.w(TAG, "Katkı dinleyicisi hatası", error); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            onUpdate(snap.documents.mapNotNull { CloudModels.contributionFromMap(it.id, it.data ?: emptyMap()) })
        }

    /** Ortak ayarların ham alanları; belge yoksa null. Eksik alanları çağıran kendi değeriyle doldurur. */
    fun listenSettings(onUpdate: (Map<String, Any?>?) -> Unit): ListenerRegistration =
        settingsDoc.addSnapshotListener { snap, error ->
            if (error != null) { Log.w(TAG, "Ayar dinleyicisi hatası", error); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            onUpdate(snap.takeIf { it.exists() }?.data)
        }

    // ---------- Yazımlar ----------

    fun pushTransactionChanges(upserts: List<TransactionEntity>, deletedIds: List<String>) {
        val ops = upserts.map { t -> WriteOp(transactions.document(t.id), CloudModels.transactionToMap(t)) } +
            deletedIds.map { id -> WriteOp(transactions.document(id), null) }
        commitInChunks(ops, "işlem")
    }

    fun pushCategories(categoriesToWrite: List<CategoryEntity>, subsToWrite: List<SubCategoryEntity>) {
        val ops = categoriesToWrite.filter { it.isCustom }
            .map { c -> WriteOp(categories.document(c.id), CloudModels.categoryToMap(c)) } +
            subsToWrite.filter { it.isCustom }
                .map { s -> WriteOp(subcategories.document(s.id), CloudModels.subCategoryToMap(s)) }
        commitInChunks(ops, "kategori")
    }

    fun pushBudget(budget: CloudModels.Budget) {
        budgetDoc.set(withMeta(CloudModels.budgetToMap(budget)))
            .addOnFailureListener { Log.w(TAG, "Bütçe yazılamadı", it) }
    }

    fun pushContributionChanges(upserts: List<CloudModels.Contribution>, deletedIds: List<String>) {
        val ops = upserts.map { c -> WriteOp(contributions.document(c.id), CloudModels.contributionToMap(c)) } +
            deletedIds.map { id -> WriteOp(contributions.document(id), null) }
        commitInChunks(ops, "birikim katkısı")
    }

    fun pushSettings(settings: CloudModels.SharedSettings) {
        settingsDoc.set(withMeta(CloudModels.settingsToMap(settings)), SetOptions.merge())
            .addOnFailureListener { Log.w(TAG, "Ayarlar yazılamadı", it) }
    }

    /** Bu cihazın yerel verisi buluta ilk kez yüklendiğinde profilde işaretlenir (bilgi amaçlı). */
    fun markMigrated() {
        userDoc.set(mapOf("uid" to uid, "cloudMigratedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .addOnFailureListener { Log.w(TAG, "Yükleme işareti yazılamadı", it) }
    }

    /** Toplu yazımın bir adımı: [data] null ise belge silinir. */
    private class WriteOp(val ref: DocumentReference, val data: Map<String, Any?>?)

    private fun commitInChunks(ops: List<WriteOp>, label: String) {
        ops.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { op ->
                if (op.data == null) batch.delete(op.ref) else batch.set(op.ref, withMeta(op.data))
            }
            batch.commit().addOnFailureListener { Log.w(TAG, "Bulut yazımı başarısız ($label)", it) }
        }
    }

    companion object {
        private const val TAG = "CloudSync"
        private const val BATCH_LIMIT = 400
    }
}
