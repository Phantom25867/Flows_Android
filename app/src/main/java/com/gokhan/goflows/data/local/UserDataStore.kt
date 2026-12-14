package com.gokhan.goflows.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File

/**
 * Kullanıcıya ait yerel verinin (SharedPreferences + Room) adlarını Firebase uid'ine göre ayırır.
 * Böylece aynı cihazda farklı hesaplarla girildiğinde bir hesabın işlemleri, limitleri,
 * birikimi ve profili diğerine görünmez.
 */
object UserDataStore {
    private const val LEGACY_PREFS = "goflows_prefs"
    private const val LEGACY_DB = "goflows.db"
    private const val DEVICE_PREFS = "goflows_device"
    private const val KEY_LEGACY_OWNER = "legacy_data_owner_uid"

    fun prefsName(userId: String): String = "goflows_prefs_$userId"

    fun databaseName(userId: String): String = "goflows_$userId.db"

    fun userPrefs(context: Context, userId: String): SharedPreferences =
        context.getSharedPreferences(prefsName(userId), Context.MODE_PRIVATE)

    /**
     * Hesap silindikten sonra bu cihazdaki kullanıcı verisini (Room dosyası ve kullanıcı tercihleri)
     * siler. Fiş görselleri gibi diğer dosyalar uygulama kaldırılınca gider.
     */
    fun deleteLocalData(context: Context, userId: String) {
        GoFlowsDatabase.forgetInstance(userId)
        context.deleteDatabase(databaseName(userId))
        context.deleteSharedPreferences(prefsName(userId))
    }

    /**
     * Kullanıcı ayrımından önceki sürümlerde tutulan ortak veriyi, bu sürümde giriş yapan
     * ilk kullanıcıya bir kez devreder. Sonraki kullanıcılar boş bir alanla başlar.
     * Veritabanı açılmadan önce (ana ekrana geçmeden) çağrılmalıdır.
     */
    @Synchronized
    fun claimLegacyDataIfNeeded(context: Context, userId: String) {
        val device = context.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE)
        if (device.contains(KEY_LEGACY_OWNER)) return

        val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        val target = userPrefs(context, userId)
        val legacyValues = legacyPrefs.all
        if (legacyValues.isNotEmpty() && target.all.isEmpty()) {
            target.edit(commit = true) {
                legacyValues.forEach { (key, value) ->
                    when (value) {
                        is String -> putString(key, value)
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Float -> putFloat(key, value)
                        is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    }
                }
            }
        }
        legacyPrefs.edit(commit = true) { clear() }

        val legacyDb = context.getDatabasePath(LEGACY_DB)
        val userDb = context.getDatabasePath(databaseName(userId))
        if (legacyDb.exists() && !userDb.exists()) {
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                val from = File(legacyDb.path + suffix)
                if (from.exists()) from.renameTo(File(userDb.path + suffix))
            }
        }

        device.edit(commit = true) { putString(KEY_LEGACY_OWNER, userId) }
    }
}
