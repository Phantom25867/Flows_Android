package com.gokhan.goflows.data.auth

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException

/**
 * Google ile giriş (Firebase Authentication). Hesap seçici Play Hizmetleri'nden açılır, dönen
 * kimlik belirteci [AuthUserManager.signInWithGoogle] ile Firebase'e verilir.
 *
 * Belirteç Firebase projesinin web OAuth istemcisi için alınır. Kimliği google-services eklentisi
 * `google-services.json` içindeki `oauth_client`tan `default_web_client_id` kaynağı olarak üretir;
 * Firebase Console'da uygulamaya SHA-1 parmak izleri eklenip dosya yeniden indirilmeden bu kaynak
 * oluşmaz. O durumda [webClientId] null döner ve arayüz Google girişini kapalı gösterir.
 */
object GoogleSignInHelper {

    /** Kullanıcı hesap seçiciyi kapattı; hata mesajı gösterilmez. */
    class Cancelled : Exception()

    fun webClientId(context: Context): String? {
        @Suppress("DiscouragedApi")
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id).ifBlank { null }
    }

    @Suppress("DEPRECATION")
    fun signInIntent(context: Context, webClientId: String): Intent {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .build()
        val client = GoogleSignIn.getClient(context, options)
        // Her seferinde hesap seçici açılsın (önceki seçim hatırlanmasın).
        client.signOut()
        return client.signInIntent
    }

    /** Hesap seçiciden dönen sonuçtan kimlik belirtecini çıkarır. */
    @Suppress("DEPRECATION")
    fun idTokenFrom(data: Intent?): Result<String> = try {
        val account = GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
        account.idToken?.let { Result.success(it) } ?: Result.failure(IllegalStateException("idToken yok"))
    } catch (e: ApiException) {
        if (e.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED) Result.failure(Cancelled()) else Result.failure(e)
    }
}
