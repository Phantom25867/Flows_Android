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
 * başka bir GoFlows hesabı bu Drive bağlantısını görmez.
 *
 * Erişim jetonu saklanmaz: her işlemden önce [authorize] yeniden çağrılır; izin zaten
 * verilmişse Google Play Hizmetleri yeni jetonu kullanıcıya bir şey göstermeden döndürür.
 */
object DriveBackup {
    private const val KEY_EMAIL = "drive_account_email"
    private const val KEY_LAST_BACKUP = "drive_last_backup_at"

    sealed interface Auth {
        data class Granted(val token: String) : Auth
        /** Kullanıcının hesap seçmesi / izin vermesi gerekiyor; [intent] başlatılmalı. */
        data class NeedsConsent(val intent: PendingIntent) : Auth
    }

    fun connectedEmail(prefs: SharedPreferences): String? = prefs.getString(KEY_EMAIL, null)

    fun lastBackupAt(prefs: SharedPreferences): Long = prefs.getLong(KEY_LAST_BACKUP, 0L)

    private fun request(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveApi.SCOPE)))
            .build()

    suspend fun authorize(activity: Activity): Auth {
        val result = Identity.getAuthorizationClient(activity).authorize(request()).await()
        val pending = result.pendingIntent
        return when {
            result.hasResolution() && pending != null -> Auth.NeedsConsent(pending)
            result.accessToken != null -> Auth.Granted(result.accessToken!!)
            else -> throw DriveApiException(-1, "no access token")
        }
    }

    /** İzin ekranından dönen sonuçtaki jeton; kullanıcı vazgeçtiyse null. */
    fun tokenFromConsent(context: Context, data: Intent?): String? = runCatching {
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
    }.getOrNull()

    /** Bağlantıyı kaydeder ve bağlanan Google hesabının e-postasını döndürür. */
    suspend fun connect(prefs: SharedPreferences, token: String): String {
        val email = withContext(Dispatchers.IO) { DriveApi.userEmail(token) }.orEmpty()
        prefs.edit { putString(KEY_EMAIL, email) }
        return email
    }

    suspend fun backup(prefs: SharedPreferences, token: String, json: String): DriveBackupFile {
        val file = withContext(Dispatchers.IO) {
            val folder = DriveApi.ensureFolder(token)
            DriveApi.upload(token, folder, backupFileName(), json)
        }
        prefs.edit { putLong(KEY_LAST_BACKUP, System.currentTimeMillis()) }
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
        }
    }

    /** Dil bağımsız, sıralanabilir dosya adı: GoFlows-2026-12-14_11-20.json */
    fun backupFileName(nowMillis: Long = System.currentTimeMillis()): String =
        "GoFlows-" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.ROOT).format(Date(nowMillis)) + ".json"

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { continuation.resume(it) }
        addOnFailureListener { continuation.resumeWithException(it) }
        addOnCanceledListener { continuation.cancel() }
    }
}
