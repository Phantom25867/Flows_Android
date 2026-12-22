package com.gokhan.goflows.data.family

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.gokhan.goflows.data.auth.GuestSession
import com.gokhan.goflows.data.cloud.CloudModels
import com.gokhan.goflows.data.family.FamilyModels.FamilyTransaction
import com.gokhan.goflows.data.family.FamilyModels.Household
import com.gokhan.goflows.data.family.FamilyModels.Invite
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.UUID

/**
 * Aile bütçesinin Firestore katmanı (`households`, `invites`).
 *
 * - Kullanıcının ailesi `where('memberUids', 'array-contains', uid)` ile canlı dinlenir; aile
 *   değişince işlem ve limit dinleyicileri yeni aileye bağlanır.
 * - İşlem ve limit yazımları beklenmez (Firestore çevrimdışıyken önbelleğe yazar).
 * - Üyelik işlemleri (kurma, katılma, ayrılma, çıkarma, silme) sunucu onayını bekler; bağlantı yoksa
 *   [withTimeout] ile hata verir ve arayüz kullanıcıya söyler.
 * - Katılma, ayrılma ve üye çıkarma `updateDoc` biçiminde alan güncellemesidir (arrayUnion / arrayRemove,
 *   `memberNames.<uid>`, deleteField); iki üyenin aynı anda yaptığı değişiklik birbirini ezmez.
 *
 * Ayrıntılar: Flows_Web `docs/veri-modeli.md` → "Aile bütçesi".
 */
class FamilyRepository(
    private val uid: String,
    /** Kullanıcının açtığı davet kodları burada hatırlanır; aile silinirken bunlar da silinir (kodlar listelenemez). */
    private val prefs: SharedPreferences?,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    data class State(
        /** İlk sunucu cevabı (ya da önbellekte bulunan aile) gelene kadar true. */
        val loading: Boolean = true,
        val household: Household? = null,
        val transactions: List<FamilyTransaction> = emptyList(),
        val limits: Map<String, Double> = emptyMap(),
        /** Bir dinleyici ya da arka plan yazımı hata verdiyse true. */
        val syncError: Boolean = false
    )

    enum class JoinResult { JOINED, INVALID_CODE, NOT_FOUND, EXPIRED, ALREADY_IN_FAMILY, FULL_OR_DENIED }

    /** Bağlantı yok ya da sunucu cevap vermedi. */
    class OfflineException(cause: Throwable? = null) : Exception(cause)

    /** Kullanıcı zaten bir aileye üye (bir kullanıcı en çok bir aileye üye olur). */
    class AlreadyInFamilyException : Exception()

    /** Misafirde (uid = misafir kimliği) aile ile ilgili hiçbir uzak çağrı yapılmaz. */
    private val remote: Boolean = !GuestSession.isGuestUser(uid)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val households: CollectionReference get() = firestore.collection(HOUSEHOLDS)
    private val invites: CollectionReference get() = firestore.collection(INVITES)
    private fun householdRef(hid: String): DocumentReference = households.document(hid)
    private fun transactionsOf(hid: String): CollectionReference = householdRef(hid).collection(TRANSACTIONS)
    private fun budgetOf(hid: String): DocumentReference = householdRef(hid).collection(BUDGET).document("current")

    private var householdListener: ListenerRegistration? = null
    private var childListeners: List<ListenerRegistration> = emptyList()
    private var attachedHouseholdId: String? = null

    private val current: Household? get() = _state.value.household

    // ---------- Dinleme ----------

    fun start() {
        if (householdListener != null) return
        // Misafir hesapsızdır; aile (ortak bütçe) bulut özelliğidir, dinleyici açılmaz.
        if (!remote) return
        householdListener = households.whereArrayContains("memberUids", uid)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Aile dinleyicisi hatası", error)
                    _state.update { it.copy(loading = false, syncError = true) }
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                val found = snap.documents
                    .mapNotNull { FamilyModels.householdFromMap(it.id, it.data ?: emptyMap()) }
                    .filter { it.isMember(uid) }
                    // Bir kullanıcı tek aileye üye olur; yine de birden çok gelirse en eskisi seçilir.
                    .minByOrNull { it.createdAt }
                // Önbellek boşsa sunucu cevabı beklenir (yoksa aile varken bir an "aile yok" görünür).
                val stillLoading = snap.metadata.isFromCache && found == null
                onHousehold(found, stillLoading)
            }
    }

    fun stop() {
        householdListener?.remove()
        householdListener = null
        detachChildren()
    }

    private fun onHousehold(household: Household?, loading: Boolean) {
        if (household?.id != attachedHouseholdId) {
            detachChildren()
            _state.update { it.copy(transactions = emptyList(), limits = emptyMap()) }
            if (household != null) attachChildren(household.id)
        }
        _state.update { it.copy(household = household, loading = loading) }
    }

    private fun attachChildren(hid: String) {
        attachedHouseholdId = hid
        childListeners = listOf(
            transactionsOf(hid).addSnapshotListener { snap, error ->
                if (error != null) {
                    // Aileden çıkarılınca okuma izni kalkar; liste boşaltılır.
                    Log.w(TAG, "Aile işlemleri dinleyicisi hatası", error)
                    if (attachedHouseholdId == hid) _state.update { it.copy(transactions = emptyList()) }
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                if (attachedHouseholdId != hid) return@addSnapshotListener
                val list = snap.documents
                    .mapNotNull { FamilyModels.transactionFromMap(it.id, it.data ?: emptyMap()) }
                    .sortedByDescending { it.entity.timestamp }
                _state.update { it.copy(transactions = list) }
            },
            budgetOf(hid).addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Aile limitleri dinleyicisi hatası", error)
                    return@addSnapshotListener
                }
                if (attachedHouseholdId != hid) return@addSnapshotListener
                val limits = FamilyModels.limitsFromMap(snap?.takeIf { it.exists() }?.data)
                _state.update { it.copy(limits = limits) }
            }
        )
    }

    private fun detachChildren() {
        childListeners.forEach { it.remove() }
        childListeners = emptyList()
        attachedHouseholdId = null
    }

    // ---------- Aile kurma ve davet ----------

    /**
     * Yeni aile kurar; kullanıcı zaten bir aileye üyeyse [AlreadyInFamilyException] fırlatır.
     * [periodStartDay]: kurucunun kişisel bütçe başlangıç günü; ailenin ortak dönem başlangıcı olur.
     */
    suspend fun createHousehold(name: String, myName: String, mainCurrency: String, periodStartDay: Int): Household {
        if (!remote) throw OfflineException()
        if (current != null || findMyHouseholdsOnServer().isNotEmpty()) throw AlreadyInFamilyException()
        val id = UUID.randomUUID().toString()
        val data = FamilyModels.newHouseholdMap(id, name, uid, myName, mainCurrency, System.currentTimeMillis(), periodStartDay)
        awaitServer { householdRef(id).set(withMeta(data)).await() }
        return FamilyModels.householdFromMap(id, data)!!
    }

    /** Yeni davet kodu üretir (çakışırsa başka kod dener) ve 7 gün geçerli olarak yazar. */
    suspend fun createInvite(): Invite {
        val household = current ?: throw IllegalStateException("no family")
        repeat(INVITE_ATTEMPTS) {
            val code = FamilyModels.generateInviteCode()
            val ref = invites.document(code)
            val exists = awaitServer { ref.get(Source.SERVER).await().exists() }
            if (exists) return@repeat
            val invite = FamilyModels.newInvite(code, household.id, uid, System.currentTimeMillis())
            awaitServer { ref.set(FamilyModels.inviteToMap(invite)).await() }
            rememberInvite(household.id, code)
            return invite
        }
        throw IllegalStateException("no free invite code")
    }

    /** Davet koduyla aileye katılır. Ağ hatasında [OfflineException] fırlatır. */
    suspend fun join(rawCode: String, myName: String): JoinResult {
        if (!remote) throw OfflineException()
        val code = FamilyModels.normalizeInviteCode(rawCode)
        if (!FamilyModels.isValidInviteCode(code)) return JoinResult.INVALID_CODE
        if (current != null || findMyHouseholdsOnServer().isNotEmpty()) return JoinResult.ALREADY_IN_FAMILY
        val snap = awaitServer { invites.document(code).get(Source.SERVER).await() }
        if (!snap.exists()) return JoinResult.NOT_FOUND
        val invite = FamilyModels.inviteFromMap(snap.id, snap.data ?: emptyMap()) ?: return JoinResult.NOT_FOUND
        if (!invite.isValid(System.currentTimeMillis())) return JoinResult.EXPIRED
        // Katılan kişi aileyi henüz okuyamaz; yalnızca kendini ekleyen alan güncellemesi yapılır.
        // Aile doluysa (6 üye) ya da kod geçersizse kurallar reddeder.
        val updates = mapOf(
            "memberUids" to FieldValue.arrayUnion(uid),
            FamilyModels.memberNameField(uid) to FamilyModels.cleanMemberName(myName),
            "joinCode" to code
        )
        return try {
            awaitServer { householdRef(invite.householdId).update(withMeta(updates)).await() }
            JoinResult.JOINED
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.NOT_FOUND -> JoinResult.NOT_FOUND
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> JoinResult.FULL_OR_DENIED
                else -> throw e
            }
        }
    }

    // ---------- Üyelik ----------

    /** Aileden ayrılır. Yönetici yöneticiliği en eski üyeye devreder; son üye ayrılırken aile silinir. */
    suspend fun leave() {
        val household = current ?: return
        leaveHousehold(household)
    }

    /**
     * [keepName]: adı eski üye adı (`formerNames.<uid>`) olarak saklanır, eklediği kayıtlarda görünmeye
     * devam eder. Hesap silinirken saklanmaz.
     */
    private suspend fun leaveHousehold(household: Household, keepName: Boolean = true) {
        val successor = household.successorFor(uid)
        if (successor == null) {
            deleteHouseholdData(household)
            return
        }
        val updates = mutableMapOf<String, Any>(
            "memberUids" to FieldValue.arrayRemove(uid),
            FamilyModels.memberNameField(uid) to FieldValue.delete()
        )
        if (keepName) FamilyModels.formerNameToKeep(household, uid)?.let { updates[FamilyModels.formerNameField(uid)] = it }
        if (household.isOwner(uid)) updates["ownerUid"] = successor
        awaitServer { householdRef(household.id).update(withMeta(updates)).await() }
    }

    /** Yönetici başka bir üyeyi aileden çıkarır; adı eski üye adı olarak saklanır. */
    suspend fun removeMember(memberUid: String) {
        val household = current ?: return
        if (!household.isOwner(uid) || memberUid == uid) return
        val updates = mutableMapOf<String, Any>(
            "memberUids" to FieldValue.arrayRemove(memberUid),
            FamilyModels.memberNameField(memberUid) to FieldValue.delete()
        )
        FamilyModels.formerNameToKeep(household, memberUid)?.let { updates[FamilyModels.formerNameField(memberUid)] = it }
        awaitServer { householdRef(household.id).update(withMeta(updates)).await() }
    }

    /** Yöneticiliği başka bir üyeye devreder. */
    suspend fun transferAdmin(memberUid: String) {
        val household = current ?: return
        if (!household.isOwner(uid) || !household.isMember(memberUid) || memberUid == uid) return
        awaitServer { householdRef(household.id).update(withMeta(mapOf("ownerUid" to memberUid))).await() }
    }

    /** Ailenin adını değiştirir (her üye yapabilir). */
    suspend fun rename(name: String) {
        val household = current ?: return
        val clean = FamilyModels.cleanFamilyName(name)
        if (clean.isEmpty()) return
        awaitServer { householdRef(household.id).update(withMeta(mapOf("name" to clean))).await() }
    }

    /** Ailenin ortak dönem başlangıç gününü değiştirir (yalnızca yönetici; 1–28). */
    suspend fun setPeriodStartDay(day: Int) {
        val household = current ?: return
        if (!household.isOwner(uid)) return
        val clean = FamilyModels.clampPeriodStartDay(day)
        if (household.periodStartDay == clean) return
        awaitServer { householdRef(household.id).update(withMeta(mapOf("periodStartDay" to clean))).await() }
    }

    /** Yönetici aileyi siler: işlemler, limitler, bilinen davet kodları, en son aile belgesi. */
    suspend fun deleteHousehold() {
        val household = current ?: return
        if (!household.isOwner(uid)) return
        deleteHouseholdData(household)
    }

    private suspend fun deleteHouseholdData(household: Household) {
        val hid = household.id
        awaitServer {
            val docs = transactionsOf(hid).get(Source.SERVER).await().documents
            docs.chunked(BATCH_LIMIT).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            budgetOf(hid).delete().await()
        }
        // Davet kodları listelenemez: bu cihazda açılanlar ve son katılımda kullanılan kod silinir.
        // Silinemeyen (başkasının açtığı) kodlar en geç 7 günde geçersiz olur.
        val codes = (knownInvites(hid) + listOfNotNull(household.joinCode)).filter(FamilyModels::isValidInviteCode).toSet()
        for (code in codes) {
            runCatching { awaitServer { invites.document(code).delete().await() } }
                .onFailure { Log.w(TAG, "Davet kodu silinemedi", it) }
        }
        awaitServer { householdRef(hid).delete().await() }
        forgetInvites(hid)
    }

    /**
     * Hesap silinmeden önce: tek üyeyse aile silinir, yöneticiyse yöneticilik en eski diğer üyeye
     * devredilip ayrılınır, değilse yalnızca ayrılınır. Kullanıcının eklediği aile işlemleri ailede kalır;
     * adı eski üye adı olarak saklanmaz (kayıtlarda "Eski üye" görünür).
     */
    suspend fun leaveAllForAccountDeletion() {
        stop()
        for (household in findMyHouseholdsOnServer()) leaveHousehold(household, keepName = false)
    }

    private suspend fun findMyHouseholdsOnServer(): List<Household> = awaitServer {
        households.whereArrayContains("memberUids", uid).get(Source.SERVER).await().documents
            .mapNotNull { FamilyModels.householdFromMap(it.id, it.data ?: emptyMap()) }
            .filter { it.isMember(uid) }
    }

    // ---------- İşlemler ve limitler (beklenmeyen yazımlar) ----------

    /**
     * İşlemi kaydeder; yeni kayıtta ekleyen bu kullanıcıdır, düzenlemede ekleyen değişmez.
     * Var olan kaydı yalnızca ekleyen ya da yönetici değiştirebilir (kurallar da reddeder).
     */
    fun saveTransaction(tx: FamilyTransaction) {
        val household = current ?: return
        val stored = _state.value.transactions.firstOrNull { it.id == tx.id }
        if (stored != null && !household.canEdit(stored, uid)) return
        val createdBy = tx.createdBy.ifBlank { uid }
        transactionsOf(household.id).document(tx.id)
            .set(withMeta(FamilyModels.transactionToMap(tx.copy(createdBy = createdBy))))
            .addOnFailureListener { reportError("Aile işlemi yazılamadı", it) }
    }

    /** Kaydı yalnızca ekleyen ya da yönetici silebilir (kurallar da reddeder). */
    fun deleteTransaction(id: String) {
        val household = current ?: return
        val stored = _state.value.transactions.firstOrNull { it.id == id }
        if (stored != null && !household.canEdit(stored, uid)) return
        transactionsOf(household.id).document(id).delete()
            .addOnFailureListener { reportError("Aile işlemi silinemedi", it) }
    }

    /** Aile limitlerini yalnızca yönetici yazar (kurallar da reddeder). */
    fun saveLimits(limits: Map<String, Double>) {
        val household = current ?: return
        if (!household.canEditLimits(uid)) return
        budgetOf(household.id).set(withMeta(FamilyModels.budgetToMap(limits)))
            .addOnFailureListener { reportError("Aile limitleri yazılamadı", it) }
    }

    fun clearSyncError() {
        _state.update { it.copy(syncError = false) }
    }

    // ---------- Yardımcılar ----------

    private fun reportError(message: String, error: Exception) {
        Log.w(TAG, message, error)
        _state.update { it.copy(syncError = true) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun withMeta(data: Map<String, Any?>): Map<String, Any> =
        (data + mapOf("updatedAt" to FieldValue.serverTimestamp(), "updatedBy" to CloudModels.SOURCE)) as Map<String, Any>

    /** Sunucu onayı gereken adımlar: bağlantı yoksa sonsuza kadar beklemek yerine hata verilir. */
    private suspend fun <T> awaitServer(block: suspend () -> T): T = try {
        withTimeout(SERVER_TIMEOUT_MS) { block() }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        throw OfflineException(e)
    } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) throw OfflineException(e) else throw e
    }

    private fun knownInvites(hid: String): Set<String> =
        prefs?.getStringSet(KEY_INVITES, emptySet()).orEmpty()
            .filter { it.startsWith("$hid:") }
            .map { it.substringAfter(':') }
            .toSet()

    private fun rememberInvite(hid: String, code: String) {
        val prefs = prefs ?: return
        val all = prefs.getStringSet(KEY_INVITES, emptySet()).orEmpty() + "$hid:$code"
        prefs.edit { putStringSet(KEY_INVITES, all) }
    }

    private fun forgetInvites(hid: String) {
        val prefs = prefs ?: return
        val rest = prefs.getStringSet(KEY_INVITES, emptySet()).orEmpty().filterNot { it.startsWith("$hid:") }.toSet()
        prefs.edit { putStringSet(KEY_INVITES, rest) }
    }

    companion object {
        private const val TAG = "FamilySync"
        private const val BATCH_LIMIT = 400
        private const val INVITE_ATTEMPTS = 5
        private const val SERVER_TIMEOUT_MS = 20_000L
        private const val KEY_INVITES = "family_invite_codes"

        const val HOUSEHOLDS = "households"
        const val INVITES = "invites"
        const val TRANSACTIONS = "transactions"
        const val BUDGET = "budget"
    }
}
