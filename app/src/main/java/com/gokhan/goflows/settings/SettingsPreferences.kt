package com.gokhan.goflows.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// -----------------------------------------------------------------------------
// AYARLAR - ENUM'LAR
// -----------------------------------------------------------------------------

/** Tek el modu: hangi elle kullanım kolaylığı sağlanacağı. */
enum class OneHandedMode(val label: String) {
    RIGHT("Sağlak"),
    LEFT("Solak")
}

// -----------------------------------------------------------------------------
// AYARLAR - UI DURUMU
// -----------------------------------------------------------------------------

/**
 * Ayarlar ekranının durumu. Varsayılanlar [SettingsPreferences] ile birlikte
 * tek kaynaktan yönetilir; böylece ekran her açıldığında tutarlı görünür.
 */
data class SettingsUiState(
    val storyHorizonDays: Int = 7,
    val isDarkTheme: Boolean = true,
    val currencySymbol: String = "₺",
    val oneHandedMode: OneHandedMode = OneHandedMode.RIGHT,
    val biometricLockEnabled: Boolean = false,
    val hideBalances: Boolean = false,
    val budgetStartDay: Int = 1,
    val lastBackupAtMillis: Long = 0L,
    val budgetAlertsEnabled: Boolean = true,
    val paymentRemindersEnabled: Boolean = true
)

// -----------------------------------------------------------------------------
// BAKİYE GİZLİLĞİ (tüm ekranda formatCurrency üzerinden uygulanır)
// -----------------------------------------------------------------------------

/**
 * Bakiyeleri gizle anahtarı. [com.gokhan.goflows.ui.screen] içindeki
 * formatCurrency bu bayrağı okuyarak tutarları "•••••" olarak gösterir;
 * Compose snapshot state olduğu için değişiminde ilgili ekranlar yeniden çizilir.
 */
object BalancePrivacy {
    var hidden by mutableStateOf(false)
}

// -----------------------------------------------------------------------------
// DATASTORE
// -----------------------------------------------------------------------------

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "goflows_settings")

/**
 * Kullanıcı ayarlarını Preferences DataStore'da saklayan tek kaynak.
 * Alanlar ve varsayılanları [SettingsUiState] ile birebir aynıdır.
 */
class SettingsPreferences(private val context: Context) {

    private object Keys {
        val STORY_HORIZON_DAYS = intPreferencesKey("story_horizon_days")
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val ONE_HANDED_MODE = stringPreferencesKey("one_handed_mode")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val BUDGET_START_DAY = intPreferencesKey("budget_start_day")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val BUDGET_ALERTS = booleanPreferencesKey("budget_alerts_enabled")
        val PAYMENT_REMINDERS = booleanPreferencesKey("payment_reminders_enabled")
    }

    /** Ayarlar akışı; herhangi bir alan değiştiğinde yeni durum yayılır. */
    val settings: Flow<SettingsUiState> = context.settingsDataStore.data.map { prefs ->
        SettingsUiState(
            storyHorizonDays = prefs[Keys.STORY_HORIZON_DAYS] ?: 7,
            isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: true,
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "₺",
            oneHandedMode = prefs[Keys.ONE_HANDED_MODE]
                ?.let { name -> OneHandedMode.entries.firstOrNull { it.name == name } }
                ?: OneHandedMode.RIGHT,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            budgetStartDay = (prefs[Keys.BUDGET_START_DAY] ?: 1).coerceIn(1, 28),
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
            budgetAlertsEnabled = prefs[Keys.BUDGET_ALERTS] ?: true,
            paymentRemindersEnabled = prefs[Keys.PAYMENT_REMINDERS] ?: true
        )
    }

    suspend fun setStoryHorizonDays(value: Int) =
        context.settingsDataStore.edit { it[Keys.STORY_HORIZON_DAYS] = value.coerceIn(3, 30) }

    suspend fun setDarkTheme(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.IS_DARK_THEME] = value }

    suspend fun setCurrencySymbol(value: String) =
        context.settingsDataStore.edit { it[Keys.CURRENCY_SYMBOL] = value }

    suspend fun setOneHandedMode(value: OneHandedMode) =
        context.settingsDataStore.edit { it[Keys.ONE_HANDED_MODE] = value.name }

    suspend fun setBiometricLockEnabled(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.BIOMETRIC_LOCK] = value }

    suspend fun setHideBalances(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.HIDE_BALANCES] = value }

    suspend fun setBudgetStartDay(value: Int) =
        context.settingsDataStore.edit { it[Keys.BUDGET_START_DAY] = value.coerceIn(1, 28) }


    suspend fun setLastBackupAt(millis: Long) =
        context.settingsDataStore.edit { it[Keys.LAST_BACKUP_AT] = millis }

    suspend fun setBudgetAlertsEnabled(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.BUDGET_ALERTS] = value }

    suspend fun setPaymentRemindersEnabled(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.PAYMENT_REMINDERS] = value }
}
