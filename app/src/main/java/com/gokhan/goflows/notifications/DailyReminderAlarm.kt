package com.gokhan.goflows.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.gokhan.goflows.data.reminders.DailyReminderSchedule
import com.gokhan.goflows.settings.SettingsPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Günlük hatırlatıcının dakikasında gelmesi için sistem alarmı. WorkManager işi telefon uzun süre
 * boştayken (Doze) bakım penceresine kadar gecikebilir; `setAndAllowWhileIdle` alarmı Doze'da da
 * çalışır. Kesin alarm izni (SCHEDULE_EXACT_ALARM) istenmez; sistem birkaç dakika kaydırabilir.
 * WorkManager işi yedek olarak kalır: ikisi aynı gün çalışsa da bildirim bir kez gösterilir
 * ([DailyReminder.handle] günü işaretler). Alarmlar yeniden başlatmada silinir; açılışta,
 * yeniden başlatmada ([ReminderTimeChangeReceiver]) ve her çalışmada yeniden kurulur.
 */
object DailyReminderAlarm {

    private const val REQUEST_CODE = 4102

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, DailyReminderAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Bir sonraki seçilen saate (yerel) alarm kurar; öncekini değiştirir. */
    fun schedule(context: Context, minutes: Int, fromMillis: Long = System.currentTimeMillis()) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val trigger = DailyReminderSchedule.nextTriggerMillis(fromMillis, minutes, ZoneId.systemDefault())
        try {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent(appContext))
        } catch (e: SecurityException) {
            // Bazı üretici ROM'ları alarm sınırına takılırsa WorkManager işi yine çalışır.
            Log.w("DailyReminderAlarm", "Alarm kurulamadı", e)
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        appContext.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(appContext))
    }
}

/** Alarm çaldı: vakti geldiyse hatırlatıcıyı gösterir ve yarının alarmını kurar. */
class DailyReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = SettingsPreferences(appContext).currentSettings()
                if (!settings.dailyReminderEnabled) return@launch
                val now = System.currentTimeMillis()
                val minutes = settings.dailyReminderMinutes
                if (DailyReminderSchedule.isDue(now, minutes, ZoneId.systemDefault())) {
                    DailyReminder.handle(appContext)
                    DailyReminderAlarm.schedule(appContext, minutes, now + (DailyReminderSchedule.DUE_TOLERANCE_MINUTES + 1) * 60_000L)
                } else {
                    DailyReminderAlarm.schedule(appContext, minutes, now)
                }
            } catch (e: Exception) {
                Log.w("DailyReminderAlarm", "Günlük hatırlatıcı gösterilemedi", e)
            } finally {
                pending.finish()
            }
        }
    }
}
