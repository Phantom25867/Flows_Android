package com.gokhan.goflows.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first
import com.gokhan.goflows.data.reminders.DailyReminderSchedule
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// -----------------------------------------------------------------------------
// AYARLAR - UI DURUMU
// -----------------------------------------------------------------------------

/**
 * Ayarlar ekranının durumu. Varsayılanlar [SettingsPreferences] ile birlikte
 * tek kaynaktan yönetilir; böylece ekran her açıldığında tutarlı görünür.
 */
data class SettingsUiState(
    val storyHorizonDays: Int = 7,
    val currencySymbol: String = "₺",
    val hideBalances: Boolean = false,
    val budgetStartDay: Int = 1,
    val lastBackupAtMillis: Long = 0L,
    val budgetAlertsEnabled: Boolean = true,
    val paymentRemindersEnabled: Boolean = true,
    val crashReportsEnabled: Boolean = true,
    val autoRecordRecurring: Boolean = true,
    val dailyReminderEnabled: Boolean = true,
    val dailyReminderMinutes: Int = DailyReminderSchedule.DEFAULT_MINUTES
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

// Dosya bozulursa (yarım yazım, disk hatası) okuma her açılışta CorruptionException fırlatıp uygulamayı
// çökertirdi; bozuk dosya varsayılan ayarlarla değiştirilir (ayarlar buluttan da yeniden gelir).
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "goflows_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * Kullanıcı ayarlarını Preferences DataStore'da saklayan tek kaynak.
 * Alanlar ve varsayılanları [SettingsUiState] ile birebir aynıdır.
 */
class SettingsPreferences(private val context: Context) {

    private object Keys {
        val STORY_HORIZON_DAYS = intPreferencesKey("story_horizon_days")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val BUDGET_START_DAY = intPreferencesKey("budget_start_day")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val BUDGET_ALERTS = booleanPreferencesKey("budget_alerts_enabled")
        val PAYMENT_REMINDERS = booleanPreferencesKey("payment_reminders_enabled")
        val CRASH_REPORTS = booleanPreferencesKey("crash_reports_enabled")
        val AUTO_RECORD_RECURRING = booleanPreferencesKey("auto_record_recurring")
        val DISMISSED_AUTO_RECORDS = stringSetPreferencesKey("dismissed_auto_records")
        val DAILY_REMINDER = booleanPreferencesKey("daily_reminder_enabled")
        val DAILY_REMINDER_MINUTES = intPreferencesKey("daily_reminder_minutes")
        val DEVICE_TIME_ZONE = stringPreferencesKey("device_time_zone")
        val FCM_TOKEN = stringPreferencesKey("fcm_token")
    }

    /** Ayarlar akışı; herhangi bir alan değiştiğinde yeni durum yayılır. */
    val settings: Flow<SettingsUiState> = context.settingsDataStore.data.map { prefs ->
        SettingsUiState(
            storyHorizonDays = prefs[Keys.STORY_HORIZON_DAYS] ?: 7,
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "₺",
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            budgetStartDay = (prefs[Keys.BUDGET_START_DAY] ?: 1).coerceIn(1, 28),
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
            budgetAlertsEnabled = prefs[Keys.BUDGET_ALERTS] ?: true,
            paymentRemindersEnabled = prefs[Keys.PAYMENT_REMINDERS] ?: true,
            crashReportsEnabled = prefs[Keys.CRASH_REPORTS] ?: true,
            autoRecordRecurring = prefs[Keys.AUTO_RECORD_RECURRING] ?: true,
            dailyReminderEnabled = prefs[Keys.DAILY_REMINDER] ?: true,
            dailyReminderMinutes = DailyReminderSchedule.normalize(
                prefs[Keys.DAILY_REMINDER_MINUTES] ?: DailyReminderSchedule.DEFAULT_MINUTES
            )
        )
    }

    suspend fun setStoryHorizonDays(value: Int) =
        context.settingsDataStore.edit { it[Keys.STORY_HORIZON_DAYS] = value.coerceIn(3, 30) }

    suspend fun setCurrencySymbol(value: String) =
        context.settingsDataStore.edit { it[Keys.CURRENCY_SYMBOL] = value }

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

    suspend fun setCrashReportsEnabled(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.CRASH_REPORTS] = value }

    suspend fun setAutoRecordRecurring(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.AUTO_RECORD_RECURRING] = value }

    suspend fun setDailyReminderEnabled(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.DAILY_REMINDER] = value }

    suspend fun setDailyReminderMinutes(value: Int) =
        context.settingsDataStore.edit { it[Keys.DAILY_REMINDER_MINUTES] = DailyReminderSchedule.normalize(value) }

    /** Cihazın saat dilimi (ör. Europe/Istanbul); her açılışta güncellenir. */
    suspend fun setDeviceTimeZone(value: String) =
        context.settingsDataStore.edit { it[Keys.DEVICE_TIME_ZONE] = value }

    /** FCM kayıt belirteci; Firebase yenilediğinde güncellenir. */
    suspend fun setFcmToken(value: String) =
        context.settingsDataStore.edit { it[Keys.FCM_TOKEN] = value }

    /** Kaydedilmiş (varsayılanları değil) güncel ayarlar; açılışta tek seferlik okumak için. */
    suspend fun currentSettings(): SettingsUiState = settings.first()

    /** Kullanıcının sildiği kendiliğinden işlenmiş tekrarlayan kayıtlar; yeniden eklenmez. */
    suspend fun dismissedAutoRecords(): Set<String> =
        context.settingsDataStore.data.first()[Keys.DISMISSED_AUTO_RECORDS] ?: emptySet()

    suspend fun addDismissedAutoRecords(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            // Liste sınırsız büyümesin: yalnızca son 400 kayıt tutulur (gün damgasına göre sıralı).
            val merged = ((prefs[Keys.DISMISSED_AUTO_RECORDS] ?: emptySet()) + ids)
                .sortedBy { it.substringAfterLast('_') }
                .takeLast(400)
                .toSet()
            prefs[Keys.DISMISSED_AUTO_RECORDS] = merged
        }
    }
}
