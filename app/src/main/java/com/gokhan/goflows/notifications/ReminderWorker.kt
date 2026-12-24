package com.gokhan.goflows.notifications

import android.content.Context
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gokhan.goflows.ui.screen.TransactionCategory
import com.gokhan.goflows.ui.screen.shownTitle
import com.gokhan.goflows.data.local.GoFlowsDatabase
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.data.reminders.RecurringRecord
import com.gokhan.goflows.data.reminders.UpcomingPayments
import com.gokhan.goflows.settings.SettingsPreferences
import com.gokhan.goflows.data.auth.GuestSession
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural
import com.gokhan.goflows.i18n.Strings

/**
 * Uygulama kapalıyken de çalışan ödeme hatırlatıcısı kontrolü.
 * Ayarlar → Bildirimler → Ödeme Hatırlatıcıları açıksa, "Yaklaşan Ödemeler" ayarında
 * seçilen gün sayısı içinde vadesi gelen ve ödenmemiş sabit giderler için bir kez bildirim gönderir.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        Strings.ensure(context)
        val uid = GuestSession.activeUserId(context) ?: return Result.success()
        val settings = SettingsPreferences(context).settings.first()
        if (!settings.paymentRemindersEnabled || !GoFlowsNotifications.canPost(context)) return Result.success()

        val prefs = UserDataStore.userPrefs(context, uid)
        val country = prefs.getString("profile_country", null)
        val records = GoFlowsDatabase.getInstance(context, uid).transactionDao().getAllTransactions()
            .filter { it.type == TransactionType.EXPENSE && it.isRecurring }
            .map {
                RecurringRecord(
                    key = it.recurringId?.takeIf { id -> id.isNotBlank() } ?: it.id,
                    title = it.title,
                    categoryId = it.categoryId,
                    amount = it.amount,
                    currencyCode = it.currencyCode,
                    frequency = it.recurringPeriod ?: "MONTHLY",
                    dayOfWeek = it.recurringDayOfWeek,
                    dayOfMonth = it.recurringDayOfMonth,
                    timestampMillis = it.timestamp
                )
            }

        val upcoming = UpcomingPayments.compute(records, settings.storyHorizonDays, budgetStartDay = settings.budgetStartDay)
        val alreadyNotified = prefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty()
        val newlyNotified = mutableSetOf<String>()

        upcoming.forEach { payment ->
            val marker = "${payment.key}|${payment.dueMillis}"
            if (marker in alreadyNotified) return@forEach
            val whenText = when (payment.daysLeft) {
                0 -> txt(R.string.bugun_2)
                1 -> txt(R.string.yarin)
                else -> txtPlural(R.plurals.gun_sonra, payment.daysLeft)
            }
            GoFlowsNotifications.post(
                context,
                GoFlowsNotifications.CHANNEL_PAYMENTS,
                marker.hashCode(),
                txt(R.string.yaklasan_odeme, shownTitle(payment.title, TransactionCategory.fromId(payment.categoryId)?.label.orEmpty())),
                txt(R.string.tutarindaki_odemen, GoFlowsNotifications.formatMoney(payment.amount, payment.currencyCode, country), whenText)
            )
            newlyNotified += marker
        }

        if (newlyNotified.isNotEmpty()) {
            // Eski (geçmiş vadeli) işaretleri tutmaya gerek yok; set küçük kalır.
            val today = UpcomingPayments.startOfDay(System.currentTimeMillis())
            val kept = alreadyNotified.filter { it.substringAfterLast('|').toLongOrNull()?.let { due -> due >= today } == true }
            prefs.edit { putStringSet(KEY_NOTIFIED, (kept + newlyNotified).toSet()) }
        }
        return Result.success()
    }

    companion object {
        private const val KEY_NOTIFIED = "notified_payment_reminders"
        private const val PERIODIC_NAME = "payment_reminders_periodic"
        private const val NOW_NAME = "payment_reminders_now"

        /** Günde birkaç kez kontrol eden periyodik işi kurar (zaten varsa dokunmaz). */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Ayar veya veri değiştiğinde hemen bir kontrol çalıştırır. */
        fun runNow(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReminderWorker>().build())
        }
    }
}
