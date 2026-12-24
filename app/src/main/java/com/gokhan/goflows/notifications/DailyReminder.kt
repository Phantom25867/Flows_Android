package com.gokhan.goflows.notifications

import android.content.Context
import androidx.core.content.edit
import com.gokhan.goflows.data.auth.GuestSession
import com.google.firebase.messaging.FirebaseMessaging
import com.gokhan.goflows.R
import com.gokhan.goflows.data.local.GoFlowsDatabase
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.data.reminders.DailyReminderSchedule
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.settings.SettingsPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import java.util.TimeZone

/**
 * Günlük hatırlatıcının cihaz tarafı.
 *
 * Gönderim zamanını cihazdaki yerel iş ([DailyReminderWorker]) belirler. Eski FCM yolu
 * (`type = daily_reminder` veri mesajı) zararsız olduğu için duruyor; aynı gün iki kez gösterilmez.
 * Cihaz şunları kendisi kontrol eder:
 * hatırlatıcı açık mı, bildirim izni var mı, bugün zaten gösterildi mi ve bugün kayıt var mı.
 * Metin, uygulamanın kendi çeviri kaynaklarından (13 dil) alınır.
 */
object DailyReminder {

    /** FCM veri mesajının `type` değeri. */
    const val MESSAGE_TYPE = "daily_reminder"

    private const val NOTIFICATION_ID = 4101
    private const val KEY_LAST_DAY = "daily_reminder_last_day"

    /** Cihazın saat dilimini ve FCM belirtecini yerelde saklar (uygulama açılışında çağrılır). */
    fun registerDevice(context: Context, scope: CoroutineScope) {
        val appContext = context.applicationContext
        val settings = SettingsPreferences(appContext)
        scope.launch(Dispatchers.IO) { settings.setDeviceTimeZone(TimeZone.getDefault().id) }
        // Play Services yoksa ya da Firebase hazır değilse sessizce geç.
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                scope.launch(Dispatchers.IO) { settings.setFcmToken(token) }
            }
        }
    }

    /**
     * Hatırlatıcıyı gösterir. [force] = true ise (geliştirici testi) ayar, gün ve kayıt kontrolleri atlanır;
     * bildirim izni yine gerekir.
     */
    /** Alarm ve WorkManager işi aynı anda çalışırsa bildirim iki kez gösterilmesin. */
    private val handleLock = Mutex()

    suspend fun handle(context: Context, force: Boolean = false) = handleLock.withLock { handleLocked(context, force) }

    private suspend fun handleLocked(context: Context, force: Boolean) {
        Strings.ensure(context)
        if (!GoFlowsNotifications.canPost(context)) return
        val uid = GuestSession.activeUserId(context) ?: return
        val zone = ZoneId.systemDefault()
        val today = DailyReminderSchedule.localDay(System.currentTimeMillis(), zone)
        val prefs = UserDataStore.userPrefs(context, uid)

        if (!force) {
            val enabled = SettingsPreferences(context).currentSettings().dailyReminderEnabled
            // Yalnızca kullanıcının kendi girdiği kayıtlar sayılır; otomatik işlenen tekrarlayan kayıtlar ("auto_…") sayılmaz.
            val hasRecordToday = DailyReminderSchedule.hasUserRecordOnDay(
                GoFlowsDatabase.getInstance(context, uid).transactionDao().getAllTransactions().map { it.id to it.timestamp },
                today,
                zone
            )
            if (!DailyReminderSchedule.shouldSend(enabled, prefs.getString(KEY_LAST_DAY, null), today, hasRecordToday)) {
                // Kayıt varsa ya da bugün zaten gönderildiyse, aynı gün tekrar denenmesin diye günü işaretle.
                if (enabled && prefs.getString(KEY_LAST_DAY, null) != today) {
                    prefs.edit { putString(KEY_LAST_DAY, today) }
                }
                return
            }
        }

        prefs.edit { putString(KEY_LAST_DAY, today) }
        GoFlowsNotifications.post(
            context,
            GoFlowsNotifications.CHANNEL_DAILY,
            NOTIFICATION_ID,
            txt(R.string.app_name),
            txt(R.string.gunluk_hatirlatici_metin),
            openAddExpense = true
        )
    }
}
