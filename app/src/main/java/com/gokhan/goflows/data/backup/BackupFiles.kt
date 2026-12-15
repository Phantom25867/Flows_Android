package com.gokhan.goflows.data.backup

import android.content.Context
import java.io.File

/**
 * Paylaşım için önbelleğe yazılan düz metin dosyaları (CSV / JSON yedek).
 * Veri hassas olduğu için işi bitince silinir: uygulama açılışında ve paylaşımdan dönüşte.
 */
object ExportCache {
    private const val DIR_NAME = "exports"

    /** Bir paylaşım başlatıldı; uygulama tekrar öne gelince dosyalar temizlenir. */
    @Volatile
    var sharePending: Boolean = false

    fun dir(context: Context): File = File(context.cacheDir, DIR_NAME)

    fun clear(context: Context) {
        dir(context).deleteRecursively()
    }
}

/**
 * Geri yüklemeden hemen önce mevcut verinin JSON yedeği, kullanıcıya özel klasörde tutulur
 * (filesDir/backups/<uid>). Son [KEEP] yedek saklanır; eskisi silinir.
 */
object AutoBackup {
    private const val KEEP = 3
    private const val PREFIX = "otomatik_yedek_"
    private const val SUFFIX = ".json"

    private fun dir(context: Context, userId: String): File =
        File(context.filesDir, "backups/$userId")

    /**
     * JSON'u diske yazar ve dosyayı döndürür. Yazılamazsa null: çağıran geri yüklemeyi iptal etmelidir.
     * Önce geçici dosyaya yazılıp yeniden adlandırılır; yarım kalmış bir yedek "tamam" sayılmaz.
     */
    fun save(context: Context, userId: String, json: String): File? = runCatching {
        val folder = dir(context, userId).apply { mkdirs() }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS", java.util.Locale.US)
            .format(java.util.Date())
        val target = File(folder, "$PREFIX$stamp$SUFFIX")
        val temp = File(folder, "$target.tmp")
        temp.writeText(json, Charsets.UTF_8)
        if (temp.length() == 0L || !temp.renameTo(target)) {
            temp.delete()
            return@runCatching null
        }
        folder.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(SUFFIX) }
            ?.sortedByDescending { it.name }
            ?.drop(KEEP)
            ?.forEach { it.delete() }
        target
    }.getOrNull()

    /** Hesap silindiğinde kullanıcının tüm otomatik yedekleri de silinir. */
    fun deleteAll(context: Context, userId: String) {
        dir(context, userId).deleteRecursively()
    }
}
