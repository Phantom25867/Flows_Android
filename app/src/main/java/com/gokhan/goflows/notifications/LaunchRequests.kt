package com.gokhan.goflows.notifications

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Bildirimden gelen açılış istekleri. MainActivity intent'i okuyup burayı işaretler,
 * ana ekran (GoFlowsMainScreen) hazır olunca isteği tüketir. Compose durumu olduğu için
 * uygulama zaten açıkken gelen istek de ekrana hemen yansır.
 */
object LaunchRequests {

    /** Günlük hatırlatıcıya dokunuldu: yeni gider düzenleyicisi açılmalı. */
    var addExpense by mutableStateOf(false)

    /** Intent bir bildirim eylemi taşıyorsa işaretler; aynı intent ikinci kez işlenmesin diye eylemi temizler. */
    fun handle(intent: Intent?) {
        if (intent?.action == GoFlowsNotifications.ACTION_ADD_EXPENSE) {
            addExpense = true
            intent.action = null
        }
    }
}
