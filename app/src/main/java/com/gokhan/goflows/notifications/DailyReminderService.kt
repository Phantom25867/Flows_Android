package com.gokhan.goflows.notifications

import com.gokhan.goflows.settings.SettingsPreferences
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * FCM olayları: yeni belirteç ve günlük hatırlatıcı veri mesajı.
 *
 * Sunucu bildirimi yalnızca veri mesajı olarak göndermelidir (notification alanı olmadan);
 * böylece uygulama kapalıyken de bu servis çalışır ve metin uygulamanın dilinde üretilir.
 */
class DailyReminderService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        runBlocking(Dispatchers.IO) { SettingsPreferences(applicationContext).setFcmToken(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] != DailyReminder.MESSAGE_TYPE) return
        runBlocking(Dispatchers.IO) { DailyReminder.handle(applicationContext) }
    }
}
