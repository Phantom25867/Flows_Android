package com.gokhan.goflows.data.auth

import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.txt

data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val isEmailVerified: Boolean = false
)

class AuthUserManager(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val currentUserId: String?
        get() = auth.currentUser?.uid

    /**
     * Oturum durumunu anlık olarak dinler.
     */
    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * E-posta ve şifre ile giriş yapar ve Firestore profilini günceller.
     */
    suspend fun signInWithEmail(email: String, password: String): Result<UserProfile> = runAuthCatching {
        val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        syncUserProfileToFirestore(user, isNewUser = false)
    }

    /**
     * Yeni e-posta ve şifre ile hesap açar ve Firestore'da kullanıcı belgesi oluşturur.
     */
    suspend fun registerWithEmail(
        email: String,
        password: String,
        displayName: String = ""
    ): Result<UserProfile> = runAuthCatching {
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: throw IllegalStateException(txt(R.string.kayit_tamamlanamadi))
        val name = displayName.trim()
        if (name.isNotEmpty()) {
            // Ad, sonraki girişlerde de okunabilsin diye Firebase Auth profiline de yazılır.
            runCatching {
                user.updateProfile(userProfileChangeRequest { this.displayName = name }).await()
            }.onFailure { if (it is CancellationException) throw it }
        }
        syncUserProfileToFirestore(user = user, isNewUser = true, customDisplayName = name)
    }

    /**
     * Sunucudan token'ı zorla yenileyerek kullanıcının silinip silinmediğini veya
     * oturumunun iptal edilip edilmediğini kontrol eder.
     */
    suspend fun verifyUserSessionOnServer(): Boolean {
        val user = auth.currentUser ?: return false
        return try {
            user.getIdToken(true).await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Kullanıcı Firebase Auth'tan silinmiş veya oturumu geçersiz kılınmış olabilir
            signOut()
            false
        }
    }

    /**
     * Firestore'daki users/{uid} dokümanını oluşturur veya son giriş zamanını günceller.
     *
     * Yazma işlemi beklenmez: Firestore çevrimdışıyken sunucu onayı gelene kadar bekleyeceği için
     * giriş akışı takılmasın. Firestore yerel önbelleğe yazar ve bağlantı gelince eşitler.
     * "role" gibi yetki alanları istemciden yazılmaz; bunlar sunucu tarafında (Admin SDK) atanmalıdır.
     */
    fun syncUserProfileToFirestore(
        user: FirebaseUser,
        isNewUser: Boolean = false,
        customDisplayName: String = ""
    ): UserProfile {
        val resolvedName = customDisplayName.ifBlank { user.displayName.orEmpty() }
        val userDocRef = firestore.collection("users").document(user.uid)

        val baseData = hashMapOf<String, Any>(
            "uid" to user.uid,
            "email" to user.email.orEmpty(),
            "displayName" to resolvedName,
            "lastLoginAt" to FieldValue.serverTimestamp()
        )

        if (isNewUser) {
            baseData["createdAt"] = FieldValue.serverTimestamp()
        }

        userDocRef.set(baseData, SetOptions.merge())
            .addOnFailureListener { Log.w(TAG, "Firestore profil eşitlemesi başarısız", it) }

        return UserProfile(
            uid = user.uid,
            email = user.email.orEmpty(),
            displayName = resolvedName,
            isEmailVerified = user.isEmailVerified
        )
    }

    /**
     * Parola sıfırlama e-postası gönderir.
     */
    suspend fun sendPasswordReset(email: String): Result<Unit> = runAuthCatching {
        auth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    /**
     * Oturumu kapatır.
     */
    fun signOut() {
        auth.signOut()
    }

    /**
     * Hesabı kalıcı olarak siler (Play'in hesap silme zorunluluğu).
     *
     * Sıra önemlidir: önce şifre ile yeniden doğrulama (Firebase, hassas işlemler için yakın zamanda
     * giriş ister); sonra users/{uid} belgesine deletingAt yazılır, alt koleksiyonlar silinir, profil
     * belgesi silinir ve en son Firebase Auth kullanıcısı silinir. Auth silindikten sonra Firestore'a
     * yetkili erişim kalmayacağı için Firestore işi önce bitirilir. Yarıda kalan adımlar tekrar denenebilir.
     * Yerel veri temizliği çağıran tarafta yapılır (bkz. UserDataStore.deleteLocalData).
     */
    suspend fun deleteCurrentAccount(password: String): Result<Unit> = runAuthCatching {
        val user = auth.currentUser ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        val email = user.email ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()

        val userDoc = firestore.collection("users").document(user.uid)
        // 1) deletingAt: kurallar, çocuk belgelerin (varsayılan hesap, budget, settings) silinmesine
        //    ancak bu alan profilde varken izin verir. Olmadan PERMISSION_DENIED alınır.
        firestoreStep {
            userDoc.set(
                mapOf("uid" to user.uid, "deletingAt" to FieldValue.serverTimestamp()),
                SetOptions.merge()
            ).await()
        }
        // 2) Alt koleksiyonlar: istemci koleksiyonları listeleyemediği için bilinen adlar silinir.
        //    Sunucudan okunur (önbellek eksik kalabilir), 400'lük toplu silmelerle.
        for (name in USER_COLLECTIONS) {
            deleteCollection(userDoc.collection(name))
        }
        // 3) Profil belgesi, 4) Firebase Auth kullanıcısı. Yarıda kesilirse işlem baştan çalıştırılabilir.
        firestoreStep { userDoc.delete().await() }
        user.delete().await()
        Unit
    }

    /** Bir alt koleksiyondaki bütün belgeleri, sunucudan okuyarak 400'lük parçalarla siler. */
    private suspend fun deleteCollection(ref: CollectionReference) {
        while (true) {
            val snapshot = firestoreStep { ref.limit(BATCH_SIZE.toLong()).get(Source.SERVER).await() }
            if (snapshot.isEmpty) return
            firestoreStep {
                val batch = firestore.batch()
                snapshot.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
    }

    /**
     * Firestore çevrimdışıyken sunucu onayı gelmez; sonsuza kadar beklememek için adım zaman aşımına uğrar
     * ve ağ hatası olarak bildirilir. Kullanıcı bağlantı gelince tekrar deneyebilir.
     */
    private suspend fun <T> firestoreStep(block: suspend () -> T): T =
        withTimeoutOrNull(DELETE_TIMEOUT_MS) { block() }
            ?: throw FirebaseNetworkException(NETWORK_TIMEOUT_MESSAGE)

    /** Coroutine iptalini yutmadan diğer hataları Result.failure'a çevirir. */
    private inline fun <T> runAuthCatching(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        private const val TAG = "AuthUserManager"
        private const val DELETE_TIMEOUT_MS = 20_000L
        private const val BATCH_SIZE = 400

        /** users/{uid} altındaki bütün alt koleksiyonlar; web'deki USER_COLLECTIONS ile aynı olmalı. */
        private val USER_COLLECTIONS = listOf(
            "transactions", "categories", "subcategories", "budget", "savingsContributions",
            "settings", "accounts", "assets", "assetTrades"
        )
        private const val NETWORK_TIMEOUT_MESSAGE = "Firestore silme işlemi zaman aşımına uğradı."

        /** Firebase hatalarını kullanıcıya gösterilecek Türkçe mesaja çevirir. */
        fun errorMessage(error: Throwable): String = when (error) {
            is FirebaseAuthWeakPasswordException -> txt(R.string.sifre_cok_zayif_en)
            is FirebaseAuthUserCollisionException -> txt(R.string.bu_e_posta_adresiyle)
            is FirebaseAuthInvalidUserException -> txt(R.string.bu_e_posta_adresine)
            is FirebaseAuthInvalidCredentialsException -> txt(R.string.e_posta_veya_sifre)
            is FirebaseNetworkException -> txt(R.string.internet_baglantisi_yok_lutfen)
            is FirebaseTooManyRequestsException -> txt(R.string.cok_fazla_deneme_yapildi)
            else -> error.localizedMessage ?: txt(R.string.beklenmeyen_bir_hata_olustu)
        }
    }
}
