package com.gokhan.goflows.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gokhan.goflows.data.reminders.DailyReminderSchedule
import com.gokhan.goflows.settings.SettingsPreferences
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Günlük hatırlatıcıyı cihazda zamanlar (iOS'taki yerel bildirim gibi); sunucu ya da FCM gerekmez.
 *
 * Her çalışmada bir sonraki günün işi yeniden kurulur. Seçilen saat ya da aç/kapa değişince
 * [schedule] eski işi değiştirir. Bildirimin gösterilip gösterilmeyeceğine ([DailyReminder.handle])
 * hatırlatıcı açık mı, bugün kayıt var mı ve bugün zaten gösterildi mi kontrolleriyle karar verilir.
 */
class DailyReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val settings = SettingsPreferences(context).currentSettings()
        if (!settings.dailyReminderEnabled) return Result.success()
        // İş Doze yüzünden çok geç çalıştıysa (ör. gece yarısından sonra) bildirim gösterilmez.
        if (DailyReminderSchedule.isWithinWindow(System.currentTimeMillis(), settings.dailyReminderMinutes, ZoneId.systemDefault())) {
            runCatching { DailyReminder.handle(context) }
        }
        schedule(context, enabled = true, minutes = settings.dailyReminderMinutes)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "daily_reminder"

        /** Hatırlatıcı açıksa bir sonraki seçilen saate tek seferlik iş kurar, kapalıysa işi iptal eder. */
        fun schedule(context: Context, enabled: Boolean, minutes: Int) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                workManager.cancelUniqueWork(UNIQUE_NAME)
                return
            }
            val delay = DailyReminderSchedule.delayUntilNext(System.currentTimeMillis(), minutes, ZoneId.systemDefault())
            val request = OneTimeWorkRequestBuilder<DailyReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            workManager.enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
