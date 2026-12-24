package com.gokhan.goflows.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.gokhan.goflows.settings.SettingsPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Saat dilimi ya da cihaz saati değişince günlük hatırlatıcıyı yeni yerel saate göre yeniden kurar;
 * yeniden başlatma ve uygulama güncellemesinden sonra silinen alarmı geri kurar.
 * Böylece yolculukta ya da elle saat değişince bildirim uygulama açılmayı beklemeden yeni
 * bölgenin 21:00'inde gelir. Bu iki yayın Android 8+ örtük yayın kısıtlamasından muaftır.
 */
class ReminderTimeChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_TIMEZONE_CHANGED && action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = SettingsPreferences(appContext).currentSettings()
                // Elle saat değişiminde saat/bölge işareti aynı kalır; iş yine de yeniden hesaplanmalı.
                // Yeniden başlatma ve güncellemede bekleyen WorkManager işi korunur, yalnız alarm yeniden kurulur.
                DailyReminderWorker.sync(
                    appContext,
                    settings.dailyReminderEnabled,
                    settings.dailyReminderMinutes,
                    force = action == Intent.ACTION_TIMEZONE_CHANGED || action == Intent.ACTION_TIME_CHANGED
                )
            } catch (_: Exception) {
                // Ayar okunamazsa bir sonraki açılışta MainActivity yine kurar.
            } finally {
                pending.finish()
            }
        }
    }
}
