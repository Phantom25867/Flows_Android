package com.gokhan.goflows.ui.screen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Google ile açılmış hesabın Google profil fotoğrafını (Firebase `photoUrl`) uygulamanın profil
 * fotoğrafı olarak bir kez indirir. Kullanıcı kendi fotoğrafını seçmişse ona dokunulmaz; bir kez
 * denendikten sonra tekrar indirilmez, böylece sonradan kaldırılan fotoğraf geri gelmez.
 */
internal object GoogleProfilePhoto {

    /** Kullanıcının prefs'inde "bu hesabın Google fotoğrafı işlendi" bayrağı. */
    const val IMPORTED_KEY = "google_photo_imported"

    private const val TIMEOUT_MS = 10_000
    private const val SIZE_SUFFIX = "=s256-c"

    /**
     * Fotoğrafı indirip `avatars` klasörüne JPEG olarak kaydeder. Başarıda dosya yolunu döndürür;
     * ağ hatasında null döner (bir sonraki açılışta yeniden denenir).
     */
    suspend fun download(context: Context, photoUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = if (photoUrl.contains("googleusercontent.com") && !photoUrl.contains("=s")) {
                photoUrl + SIZE_SUFFIX
            } else {
                photoUrl
            }
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
            }
            val bitmap = try {
                if (connection.responseCode !in 200..299) return@runCatching null
                connection.inputStream.use { BitmapFactory.decodeStream(it) }
            } finally {
                connection.disconnect()
            } ?: return@runCatching null

            val target = File(profileAvatarDir(context, guest = false), "profile_avatar_${System.currentTimeMillis()}.jpg")
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
            if (target.length() > 0L) target.absolutePath else null
        }.getOrNull()
    }
}
