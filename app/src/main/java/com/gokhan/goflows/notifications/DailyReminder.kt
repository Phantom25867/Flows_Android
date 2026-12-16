package com.gokhan.goflows.notifications

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.auth.FirebaseAuth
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
import java.time.ZoneId
import java.util.TimeZone

/**
 * Günlük hatırlatıcının cihaz tarafı.
 *
 * Gönderim zamanını sunucu (Cloudflare Worker, FCM) belirler; sunucu cihaza yalnızca
 * `type = daily_reminder` içeren bir veri mesajı yollar. Cihaz şunları kendisi kontrol eder:
 * hatırlatıcı açık mı, bildirim izni var mı, bugün zaten gösterildi mi ve bugün kayıt var mı.
 * Metin, uygulamanın kendi çeviri kaynaklarından (10 dil) alınır.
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
    suspend fun handle(context: Context, force: Boolean = false) {
        Strings.ensure(context)
        if (!GoFlowsNotifications.canPost(context)) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val zone = ZoneId.systemDefault()
        val today = DailyReminderSchedule.localDay(System.currentTimeMillis(), zone)
        val prefs = UserDataStore.userPrefs(context, uid)

        if (!force) {
            val enabled = SettingsPreferences(context).currentSettings().dailyReminderEnabled
            val hasRecordToday = GoFlowsDatabase.getInstance(context, uid).transactionDao().getAllTransactions()
                .any { DailyReminderSchedule.localDay(it.timestamp, zone) == today }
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
            txt(R.string.gunluk_hatirlatici_metin)
        )
    }
}
