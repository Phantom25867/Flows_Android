package com.gokhan.goflows.data.auth

import android.app.Activity
import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthCredential
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.Strings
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
        useAppLanguageForEmails()
        // Doğrulama e-postası: adresin gerçekten kullanıcıya ait olduğunu gösterir. Gönderilemezse kayıt bozulmaz.
        runCatching { user.sendEmailVerification().await() }
            .onFailure { if (it is CancellationException) throw it; Log.w(TAG, "Doğrulama e-postası gönderilemedi", it) }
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
     * Google hesabının kimlik belirteciyle (ID token) Firebase'e giriş yapar. Aynı e-postayla web'de
     * Google ile açılmış hesap varsa ona girilir; böylece telefon ve web aynı veriyi görür.
     */
    suspend fun signInWithGoogle(idToken: String): Result<UserProfile> = runAuthCatching {
        val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        val user = result.user ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        syncUserProfileToFirestore(user, isNewUser = result.additionalUserInfo?.isNewUser == true)
    }

    /**
     * Apple ile giriş (Firebase "apple.com" sağlayıcısı). Android'de Apple'ın web akışı tarayıcı sekmesinde açılır;
     * Firebase konsolunda Apple sağlayıcısı ve Apple Developer'da Services ID tanımlı olmalıdır.
     * Uygulama akış sırasında kapanıp açılırsa bekleyen sonuç (pendingAuthResult) kullanılır.
     */
    suspend fun signInWithApple(activity: Activity): Result<UserProfile> = runAuthCatching {
        val task = auth.pendingAuthResult ?: auth.startActivityForSignInWithProvider(activity, appleProvider())
        val result = task.await()
        val user = result.user ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        syncUserProfileToFirestore(user, isNewUser = result.additionalUserInfo?.isNewUser == true)
    }

    /** Apple ile yeniden doğrulamadan alınan erişim jetonu: hesap silinmeden hemen önce Apple'da geri alınır. */
    private var appleAccessTokenToRevoke: String? = null

    /** Hesap silme gibi hassas işlemlerden önce Apple ile yeniden doğrular. */
    suspend fun reauthenticateWithApple(activity: Activity): Result<Unit> = runAuthCatching {
        val user = auth.currentUser ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        val result = user.startActivityForReauthenticateWithProvider(activity, appleProvider()).await()
        appleAccessTokenToRevoke = (result.credential as? OAuthCredential)?.accessToken
        Unit
    }

    private fun appleProvider(): OAuthProvider =
        OAuthProvider.newBuilder("apple.com")
            .setScopes(listOf("email", "name"))
            .addCustomParameter("locale", Strings.locale.language)
            .build()

    /** Oturumdaki kullanıcının giriş yöntemleri ("password", "google.com", "apple.com"). */
    fun currentProviders(): Set<String> =
        auth.currentUser?.providerData?.map { it.providerId }?.toSet().orEmpty()

    /** Hesap silme gibi hassas işlemlerden önce şifreyle yeniden doğrular. */
    suspend fun reauthenticateWithPassword(password: String): Result<Unit> = runAuthCatching {
        val user = auth.currentUser ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        user.reauthenticate(EmailAuthProvider.getCredential(user.email.orEmpty(), password)).await()
        Unit
    }

    /** Hesap silme gibi hassas işlemlerden önce Google ile yeniden doğrular. */
    suspend fun reauthenticateWithGoogle(idToken: String): Result<Unit> = runAuthCatching {
        val user = auth.currentUser ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        user.reauthenticate(GoogleAuthProvider.getCredential(idToken, null)).await()
        Unit
    }

    /** Firebase Auth kullanıcısını kalıcı olarak siler (önce Firestore verisi silinmiş olmalı). */
    suspend fun deleteCurrentUser(): Result<Unit> = runAuthCatching {
        val user = auth.currentUser ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        // Apple ile açılmış hesapta Apple'daki erişim geri alınır (App Store kuralı); olmazsa silme yine sürer.
        appleAccessTokenToRevoke?.let { token ->
            appleAccessTokenToRevoke = null
            runCatching { auth.revokeAccessToken(token).await() }
                .onFailure { if (it is CancellationException) throw it; Log.w(TAG, "Apple erişimi geri alınamadı", it) }
        }
        user.delete().await()
        Unit
    }

    /**
     * Sunucudan token'ı zorla yenileyerek kullanıcının hâlâ var olup olmadığını denetler.
     * Yalnızca hesap silinmiş ya da oturum geçersizse çıkış yapılır; internet yokken (ağ hatası)
     * kullanıcı oturumdan atılmaz, oturum yerelde açık kalır.
     */
    suspend fun verifyUserSessionOnServer(): Boolean {
        val user = auth.currentUser ?: return false
        return try {
            user.getIdToken(true).await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            signOut()
            false
        } catch (_: Exception) {
            true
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
     * E-posta ile açılmış ama adresi henüz doğrulanmamış hesap: uygulamaya girilmez, doğrulama ekranı
     * gösterilir. Google hesapları Google tarafından doğrulanmış sayılır, bu kontrole girmez.
     */
    fun isVerificationPending(user: FirebaseUser?): Boolean =
        user != null &&
            user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID } &&
            !user.isEmailVerified

    /** Hesabı sunucudan yeniden okur; adres doğrulandıysa true. Ağ yoksa hata döner. */
    suspend fun refreshEmailVerified(): Result<Boolean> = runAuthCatching {
        val user = auth.currentUser ?: return@runAuthCatching false
        user.reload().await()
        auth.currentUser?.isEmailVerified == true
    }

    /** Doğrulama bağlantısını yeniden gönderir (Firebase kendi hız sınırını uygular). */
    suspend fun resendVerificationEmail(): Result<Unit> = runAuthCatching {
        val user = auth.currentUser ?: throw IllegalStateException(txt(R.string.kullanici_bilgisi_alinamadi))
        useAppLanguageForEmails()
        user.sendEmailVerification().await()
        Unit
    }

    /**
     * Parola sıfırlama e-postası gönderir.
     */
    suspend fun sendPasswordReset(email: String): Result<Unit> = try {
        useAppLanguageForEmails()
        auth.sendPasswordResetEmail(email.trim()).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        // Kayıtlı olmayan adrese de aynı "bağlantı gönderildi" yanıtı verilir: ekran hesap varlığını ele vermesin.
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Oturumu kapatır.
     */
    fun signOut() {
        auth.signOut()
    }

    /** Firebase'in gönderdiği e-postalar uygulamanın dilinde gitsin (ayarlanmazsa İngilizce şablon kullanılır). */
    private fun useAppLanguageForEmails() {
        auth.setLanguageCode(AppLanguage.authEmailTag(Strings.locale))
    }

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

        /** Kullanıcı Apple'ın tarayıcı sekmesini kendisi kapattı (hata gösterilmez; Google ile aynı). */
        fun isWebSignInCancelled(error: Throwable): Boolean =
            (error as? FirebaseAuthException)?.errorCode == "ERROR_WEB_CONTEXT_CANCELED"

        /**
         * Giriş hatası mesajı. Hesap yokken ve şifre yanlışken aynı mesajı verir ki ekran
         * bir e-postanın kayıtlı olup olmadığını ele vermesin (hesap numaralandırma).
         */
        fun signInErrorMessage(error: Throwable): String = when (error) {
            is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException ->
                txt(R.string.e_posta_veya_sifre)
            else -> errorMessage(error)
        }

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
