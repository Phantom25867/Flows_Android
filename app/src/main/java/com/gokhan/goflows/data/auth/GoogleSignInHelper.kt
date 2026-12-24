package com.gokhan.goflows.data.auth

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.gokhan.goflows.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Google ile giriş (Firebase Authentication). Hesap seçici Credential Manager'ın "Sign in with
 * Google" akışıyla açılır (eski `GoogleSignIn` API'si play-services-auth 22'de kaldırıldı); dönen
 * kimlik belirteci [AuthUserManager.signInWithGoogle] ile Firebase'e verilir.
 *
 * Belirteç Firebase projesinin web OAuth istemcisi için alınır. Kimliği google-services eklentisi
 * `google-services.json` içindeki `oauth_client`tan `default_web_client_id` kaynağı olarak üretir;
 * Firebase Console'da uygulamaya SHA-1 parmak izleri eklenip dosya yeniden indirilmeden bu kaynak
 * oluşmaz. O durumda projenin web istemcisi `google_web_client_id` kaynağından alınır.
 */
object GoogleSignInHelper {

    /** Kullanıcı hesap seçiciyi kapattı; hata mesajı gösterilmez. */
    class Cancelled : Exception()

    fun webClientId(context: Context): String? {
        @Suppress("DiscouragedApi")
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        val generated = if (id == 0) null else context.getString(id).ifBlank { null }
        // google-services.json'da web istemcisi oauth_client altında yoksa eklenti kaynağı üretmez;
        // o zaman projenin web istemcisi elle tanımlanan kaynaktan alınır (res/values/google_signin.xml).
        return generated ?: context.getString(R.string.google_web_client_id).ifBlank { null }
    }

    /**
     * Hesap seçiciyi açar ve kimlik belirtecini döndürür. [activityContext] bir Activity olmalı
     * (Compose'da `LocalContext.current`).
     */
    suspend fun requestIdToken(activityContext: Context, webClientId: String): Result<String> = try {
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            Result.success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            Result.failure(IllegalStateException("Beklenmeyen kimlik türü: ${credential.type}"))
        }
    } catch (e: GetCredentialCancellationException) {
        // Uygulamanın imza anahtarı (SHA-1) Google/Firebase'de kayıtlı değilse Play Hizmetleri hesap
        // seçicide hesaba dokunulunca "[16] Account reauth failed" ile İPTAL döndürür. Bu kullanıcı
        // iptali sayılırsa ekranda hiçbir şey olmuyordu; artık hata olarak gösterilir ve loglanır.
        if (isUserCancel(e.message)) {
            Result.failure(Cancelled())
        } else {
            Log.w(TAG, "Google ile giriş iptal döndü (yapılandırma hatası olabilir): ${e.type} ${e.message}", e)
            Result.failure(e)
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Google ile giriş başarısız: ${e.javaClass.simpleName} ${e.message}", e)
        Result.failure(e)
    }

    private const val TAG = "GoogleSignIn"

    /**
     * İptal hatası gerçekten kullanıcıdan mı geldi? Play Hizmetleri yapılandırma hatalarını da iptal
     * olarak bildirir ("[16] Account reauth failed", "developer console is not set up"); bunlar değildir.
     */
    internal fun isUserCancel(message: String?): Boolean {
        val m = message?.lowercase() ?: return true
        return !(m.contains("[16]") || m.contains("reauth") || m.contains("developer console") || m.contains("[10]") || m.contains("28444"))
    }
}
