package com.gokhan.goflows.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gokhan.goflows.MainActivity
import com.gokhan.goflows.R
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import java.text.DecimalFormat
import java.text.NumberFormat
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.Strings

/**
 * Uygulamanın bildirim kanalları ve gönderim yardımcıları.
 * - Bütçe uyarıları: kategori limitinin %80'ine ve %100'üne ulaşıldığında (uygulama içinden).
 * - Ödeme hatırlatıcıları: yaklaşan sabit ödemeler (arka planda [ReminderWorker]).
 */
object GoFlowsNotifications {

    const val CHANNEL_BUDGET = "budget_alerts"
    const val CHANNEL_PAYMENTS = "payment_reminders"
    const val CHANNEL_DAILY = "daily_reminder"

    /** Günlük hatırlatıcıya dokununca MainActivity'nin açacağı "yeni gider" eylemi. */
    const val ACTION_ADD_EXPENSE = "app.flowsbudget.action.ADD_EXPENSE"
    private const val REQUEST_ADD_EXPENSE = 4101

    fun ensureChannels(context: Context) {
        Strings.ensure(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_BUDGET, txt(R.string.butce_siniri_uyarilari), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = txt(R.string.kategori_limitine_yaklasildigind)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PAYMENTS, txt(R.string.odeme_hatirlaticilari), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = txt(R.string.yaklasan_sabit_odemeler)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DAILY, txt(R.string.gunluk_hatirlatici), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = txt(R.string.gunluk_hatirlatici_aciklama)
            }
        )
    }

    /** Bildirim izni var mı (Android 13 öncesinde her zaman var) ve kullanıcı uygulama bildirimlerini kapatmamış mı? */
    fun canPost(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Sistem ayarlarında bu uygulamanın bildirim sayfasını açar (izin kalıcı olarak reddedildiyse). */
    fun openSystemSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Bildirime dokununca uygulama açılır; [openAddExpense] ise doğrudan yeni gider ekranı açılır (günlük hatırlatıcı). */
    fun post(context: Context, channel: String, id: Int, title: String, text: String, openAddExpense: Boolean = false) {
        if (!canPost(context)) return
        ensureChannels(context)
        val launch = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (openAddExpense) launch.action = ACTION_ADD_EXPENSE
        val openApp = PendingIntent.getActivity(
            context,
            if (openAddExpense) REQUEST_ADD_EXPENSE else 0,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // İzin tam bu anda geri alındıysa sessizce geç.
        }
    }

    /** Bildirim metinleri için tutar biçimi (uygulamadaki ülke/para birimi ayarına göre). */
    fun formatMoney(amount: Double, currencyCode: String, countryName: String?): String {
        val currency = AppCurrency.fromCode(currencyCode) ?: AppCurrency.TRY
        // Ülke ayarı boşsa Türkiye'ye düşmesin; cihaz bölgesini kullan.
        val country = AppCountry.fromStorageOrNull(countryName) ?: AppCountry.deviceDefault()
        val locale = country.locale
        val format = (NumberFormat.getCurrencyInstance(locale) as? DecimalFormat)?.apply {
            decimalFormatSymbols = decimalFormatSymbols.apply { currencySymbol = currency.symbol }
            minimumFractionDigits = currency.fractionDigits
            maximumFractionDigits = currency.fractionDigits
            // Uygulamadaki formatCurrency ile aynı yuvarlama.
            roundingMode = java.math.RoundingMode.HALF_UP
        }
        return format?.format(amount)
            ?: "${currency.symbol}${java.math.BigDecimal(amount).setScale(currency.fractionDigits, java.math.RoundingMode.HALF_UP).toPlainString()}"
    }
}
