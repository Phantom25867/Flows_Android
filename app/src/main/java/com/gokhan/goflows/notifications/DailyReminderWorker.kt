package com.gokhan.goflows.notifications

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gokhan.goflows.data.reminders.DailyReminderSchedule
import com.gokhan.goflows.settings.SettingsPreferences
import kotlinx.coroutines.CancellationException
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Günlük hatırlatıcıyı cihazda, kullanıcının seçtiği saatte çalıştıran yerel iş.
 *
 * Her çalışma tek seferlik bir iştir ve bir sonrakini kendisi kurar (aynı benzersiz adla, mevcut
 * çalışan işin ardına eklenir). Gösterim kararları [DailyReminder.handle] içindedir (açık mı, izin,
 * bugün gösterildi mi, bugün kayıt var mı). WorkManager işleri cihaz yeniden başlayınca da korur.
 * Kesin alarm kullanılmaz; birkaç dakikalık sapma olabilir. Saat dilimi değişip iş erken ya da gece
 * yarısından sonra çalışırsa bildirim gösterilmez, iş doğru yerel saate yeniden kurulur.
 */
class DailyReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val settings = SettingsPreferences(context).currentSettings()
        // Kapalıysa yeniden kurma; açılınca sync yeniden kurar.
        if (!settings.dailyReminderEnabled) return Result.success()

        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val minutes = settings.dailyReminderMinutes
        val nextFrom = if (DailyReminderSchedule.isDue(now, minutes, zone)) {
            try {
                DailyReminder.handle(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Günlük hatırlatıcı gösterilemedi", e)
            }
            // Bugünün çalışması yapıldı: bir sonraki yarın.
            now + (DailyReminderSchedule.DUE_TOLERANCE_MINUTES + 1) * 60_000L
        } else {
            now
        }
        val next = DailyReminderSchedule.nextTriggerMillis(nextFrom, minutes, zone)
        enqueue(context, next - now, ExistingWorkPolicy.APPEND_OR_REPLACE)
        DailyReminderAlarm.schedule(context, minutes, nextFrom)
        return Result.success()
    }

    companion object {
        private const val TAG = "DailyReminderWorker"
        private const val WORK_NAME = "daily_reminder_local"
        private const val DEVICE_PREFS = "goflows_device"

        /** Son kurulan saat ve saat dilimi ("dakika@bölge"); değişmediyse mevcut iş korunur. */
        private const val KEY_SCHEDULED = "daily_reminder_scheduled"

        /**
         * Ayarlara göre işi kurar ya da iptal eder. Açılışta ve ayar değişince çağrılır.
         * Saat veya saat dilimi değiştiyse iş yeniden hesaplanır, değişmediyse bekleyen iş korunur.
         * [force] = true ise (cihaz saati elle değişti) iş her durumda yeniden hesaplanır.
         */
        fun sync(context: Context, enabled: Boolean, minutes: Int, force: Boolean = false) {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE)
            if (!enabled) {
                WorkManager.getInstance(appContext).cancelUniqueWork(WORK_NAME)
                DailyReminderAlarm.cancel(appContext)
                prefs.edit { remove(KEY_SCHEDULED) }
                return
            }
            val zone = ZoneId.systemDefault()
            val normalized = DailyReminderSchedule.normalize(minutes)
            val marker = "$normalized@${zone.id}"
            val policy = if (!force && prefs.getString(KEY_SCHEDULED, null) == marker) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
            val now = System.currentTimeMillis()
            enqueue(appContext, DailyReminderSchedule.nextTriggerMillis(now, normalized, zone) - now, policy)
            // Dakikasında gelmesi için alarm da kurulur (her çağrıda; alarmlar yeniden başlatmada silinir).
            DailyReminderAlarm.schedule(appContext, normalized, now)
            prefs.edit { putString(KEY_SCHEDULED, marker) }
        }

        private fun enqueue(context: Context, delayMillis: Long, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<DailyReminderWorker>()
                .setInitialDelay(delayMillis.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
        }
    }
}
