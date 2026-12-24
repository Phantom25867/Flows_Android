package com.gokhan.goflows.ui.screen

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.gokhan.goflows.notifications.ReminderWorker

/** Ayarlar ekranıyla aynı anahtar: izin bir kez sorulduysa burada bir daha sorulmaz. */
internal const val NOTIFICATION_PERMISSION_ASKED_KEY = "notification_permission_requested"

/**
 * Android 13+ bildirim iznini ana ekrana ilk girişte bir kez ister. Günlük hatırlatıcı
 * (21:00) ve bütçe uyarıları varsayılan açık olduğu için izin hiç sorulmazsa hiçbir bildirim
 * görünmezdi. Kullanıcı reddederse tekrar sorulmaz; Ayarlar → Bildirimler'den açabilir.
 */
@Composable
fun NotificationPermissionOnce() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) ReminderWorker.runNow(context)
    }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("goflows_device", Context.MODE_PRIVATE)
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean(NOTIFICATION_PERMISSION_ASKED_KEY, false)) {
            prefs.edit { putBoolean(NOTIFICATION_PERMISSION_ASKED_KEY, true) }
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
