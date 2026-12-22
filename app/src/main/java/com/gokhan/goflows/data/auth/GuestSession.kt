package com.gokhan.goflows.data.auth

import android.content.Context
import androidx.core.content.edit
import com.gokhan.goflows.data.local.UserDataStore
import com.google.firebase.auth.FirebaseAuth

/**
 * Misafir (hesapsız, çevrimdışı) oturum. Cihaz başına tek bir misafir vardır; verileri
 * [USER_ID] kimliğiyle yerelde tutulur (kendi SharedPreferences ve Room dosyası), bulut yoktur.
 * Firebase kimliği çakışmasın diye bu değer bir Firebase uid'i olamaz.
 */
object GuestSession {
    const val USER_ID = "guest"

    private const val DEVICE_PREFS = "goflows_device"
    private const val KEY_ACTIVE = "guest_session_active"

    fun isGuestUser(userId: String?): Boolean = userId == USER_ID

    /**
     * Arka plan işlerinin (hatırlatıcılar, yedek) kullandığı etkin kullanıcı kimliği: Firebase
     * oturumu varsa onun uid'i, yoksa açık bir misafir oturumunun kimliği, o da yoksa null.
     * Misafirde Firebase kullanıcısı olmadığı için bu olmadan misafir hiç hatırlatıcı almazdı.
     */
    fun activeUserId(context: Context): String? =
        FirebaseAuth.getInstance().currentUser?.uid ?: USER_ID.takeIf { isActive(context) }

    /** Misafir oturumu açık mı (uygulama yeniden açıldığında girişi atlamak için). */
    fun isActive(context: Context): Boolean =
        context.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ACTIVE, false)

    fun start(context: Context, name: String) {
        UserDataStore.userPrefs(context, USER_ID).edit { putString("profile_name", name.trim()) }
        context.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_ACTIVE, true) }
    }

    /** Oturumu kapatır; misafirin verileri cihazda kalır. */
    fun end(context: Context) {
        context.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_ACTIVE, false) }
    }
}
