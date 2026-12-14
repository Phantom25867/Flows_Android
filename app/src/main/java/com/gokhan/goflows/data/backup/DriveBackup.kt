package com.gokhan.goflows.data.backup

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google Drive bağlantısının Android tarafı: yetki (AuthorizationClient, drive.file) ve
 * bağlantı durumu. Durum Firebase kullanıcısının kendi tercihlerinde tutulur; aynı cihazdaki
 * başka bir Flows hesabı bu Drive bağlantısını görmez.
 *
 * Erişim jetonu saklanmaz: her işlemden önce [authorize] yeniden çağrılır; izin zaten
 * verilmişse Google Play Hizmetleri yeni jetonu kullanıcıya bir şey göstermeden döndürür.
 */
object DriveBackup {
    private const val KEY_EMAIL = "drive_account_email"
    private const val KEY_LAST_BACKUP = "drive_last_backup_at"
    private const val KEY_AUTO = "drive_auto_backup"
    private const val KEY_AUTO_NEEDS_CONSENT = "drive_auto_needs_consent"

    /** Otomatik yedeklemede Drive'da tutulan en fazla otomatik yedek sayısı. */
    const val AUTO_KEEP = 7

    sealed interface Auth {
        data class Granted(val token: String) : Auth
        /** Kullanıcının hesap seçmesi / izin vermesi gerekiyor; [intent] başlatılmalı. */
        data class NeedsConsent(val intent: PendingIntent) : Auth
    }

    fun connectedEmail(prefs: SharedPreferences): String? = prefs.getString(KEY_EMAIL, null)

    fun lastBackupAt(prefs: SharedPreferences): Long = prefs.getLong(KEY_LAST_BACKUP, 0L)

    fun isAutoEnabled(prefs: SharedPreferences): Boolean = prefs.getBoolean(KEY_AUTO, false)

    fun setAutoEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_AUTO, enabled)
            remove(KEY_AUTO_NEEDS_CONSENT)
        }
    }

    /** Arka plandaki yedek, kullanıcının yeniden izin vermesini beklediği için alınamadı. */
    fun autoNeedsConsent(prefs: SharedPreferences): Boolean = prefs.getBoolean(KEY_AUTO_NEEDS_CONSENT, false)

    fun markAutoNeedsConsent(prefs: SharedPreferences) {
        prefs.edit { putBoolean(KEY_AUTO_NEEDS_CONSENT, true) }
    }

    /**
     * Bağlı hesap biliniyorsa istek o hesaba sabitlenir: cihazda birden fazla Google hesabı
     * olsa da hesap seçici çıkmaz ve yedek hep aynı Drive'a gider.
     */
    private fun request(email: String? = null): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveApi.SCOPE)))
            .apply { if (!email.isNullOrBlank()) setAccount(Account(email, "com.google")) }
            .build()

    suspend fun authorize(activity: Activity, email: String? = null): Auth {
        val result = Identity.getAuthorizationClient(activity).authorize(request(email)).await()
        val pending = result.pendingIntent
        return when {
            result.hasResolution() && pending != null -> Auth.NeedsConsent(pending)
            result.accessToken != null -> Auth.Granted(result.accessToken!!)
            else -> throw DriveApiException(-1, "no access token")
        }
    }

    /**
     * Arka plan için: izin daha önce verilmişse jetonu ekran göstermeden döndürür, kullanıcının
     * bir şey onaylaması gerekiyorsa null.
     */
    suspend fun authorizeSilently(context: Context, email: String): String? {
        val result = Identity.getAuthorizationClient(context).authorize(request(email)).await()
        return if (result.hasResolution()) null else result.accessToken
    }

    /** İzin ekranından dönen sonuçtaki jeton; kullanıcı vazgeçtiyse null. */
    fun tokenFromConsent(context: Context, data: Intent?): String? = runCatching {
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
    }.getOrNull()

    /** Bağlantıyı kaydeder ve bağlanan Google hesabının e-postasını döndürür. */
    suspend fun connect(prefs: SharedPreferences, token: String): String {
        val email = withContext(Dispatchers.IO) { DriveApi.userEmail(token) }.orEmpty()
        prefs.edit {
            putString(KEY_EMAIL, email)
            remove(KEY_AUTO_NEEDS_CONSENT)
        }
        return email
    }

    /**
     * Yedeği yükler. Otomatik yedekte ardından en yeni [AUTO_KEEP] otomatik yedek dışındakiler
     * silinir; budama başarısız olsa da yedek alınmış sayılır (bir sonraki çalışmada yeniden denenir).
     */
    suspend fun backup(prefs: SharedPreferences, token: String, json: String, automatic: Boolean = false): DriveBackupFile {
        val file = withContext(Dispatchers.IO) {
            val folder = DriveApi.ensureFolder(token)
            val uploaded = DriveApi.upload(token, folder, backupFileName(automatic = automatic), json)
            if (automatic) {
                runCatching {
                    DriveApi.autoBackupsToPrune(DriveApi.listBackups(token, folder), AUTO_KEEP)
                        .forEach { DriveApi.delete(token, it.id) }
                }
            }
            uploaded
        }
        prefs.edit {
            putLong(KEY_LAST_BACKUP, System.currentTimeMillis())
            remove(KEY_AUTO_NEEDS_CONSENT)
        }
        return file
    }

    suspend fun listBackups(token: String): List<DriveBackupFile> = withContext(Dispatchers.IO) {
        DriveApi.listBackups(token, DriveApi.ensureFolder(token))
    }

    suspend fun download(token: String, fileId: String): String = withContext(Dispatchers.IO) {
        DriveApi.download(token, fileId)
    }

    /** Google'daki izni geri alır (başarısız olsa da) ve yerel bağlantı bilgisini siler. */
    suspend fun disconnect(context: Context, prefs: SharedPreferences) {
        val email = connectedEmail(prefs)
        if (!email.isNullOrBlank()) {
            runCatching {
                Identity.getAuthorizationClient(context).revokeAccess(
                    RevokeAccessRequest.builder()
                        .setAccount(Account(email, "com.google"))
                        .setScopes(listOf(Scope(DriveApi.SCOPE)))
                        .build()
                ).await()
            }
        }
        prefs.edit {
            remove(KEY_EMAIL)
            remove(KEY_LAST_BACKUP)
            remove(KEY_AUTO)
            remove(KEY_AUTO_NEEDS_CONSENT)
        }
    }

    /**
     * Dil bağımsız, sıralanabilir dosya adı: Flows-2026-12-14_11-20.json; otomatik yedekte
     * Flows-auto-2026-12-14_03-10.json (yalnızca bu önekli dosyalar budanır).
     */
    fun backupFileName(nowMillis: Long = System.currentTimeMillis(), automatic: Boolean = false): String =
        (if (automatic) DriveApi.AUTO_PREFIX else DriveApi.MANUAL_PREFIX) + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.ROOT).format(Date(nowMillis)) + ".json"

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { continuation.resume(it) }
        addOnFailureListener { continuation.resumeWithException(it) }
        addOnCanceledListener { continuation.cancel() }
    }
}
