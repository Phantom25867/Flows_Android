package com.gokhan.goflows.data.backup

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.ui.screen.buildBackupJsonFromStorage
import com.gokhan.goflows.ui.screen.decodeTransactions
import com.google.firebase.auth.FirebaseAuth
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Otomatik Google Drive yedeği: günde bir kez, cihaz şarjdayken ve ölçümsüz ağda (Wi-Fi).
 *
 * Oturumdaki Firebase kullanıcısının verisini yedekler; ayar ve Drive bağlantısı o kullanıcının
 * kendi tercihlerindedir. Google izni geri alındıysa ekran gösteremediği için yedek atlanır ve
 * Ayarlar'da "yeniden bağlan" uyarısı çıkar. Ağ hatalarında WorkManager birkaç kez yeniden dener.
 */
class DriveBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        // Soğuk süreçte metin kaynakları bağlı değildir; çözümleme hatası işlemleri boş okutur
        // ve sağlam yedeklerin yerine boş yedek yüklenirdi.
        Strings.ensure(context)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
        val prefs = UserDataStore.userPrefs(context, uid)
        val email = DriveBackup.connectedEmail(prefs)
        if (!DriveBackup.isAutoEnabled(prefs) || email == null) return Result.success()

        // Son yedek (elle alınan dahil) yeterince yeniyse bu tur atlanır.
        val sinceLast = System.currentTimeMillis() - DriveBackup.lastBackupAt(prefs)
        if (sinceLast in 0 until MIN_GAP_MS) return Result.success()

        return try {
            val token = DriveBackup.authorizeSilently(context, email)
            if (token == null) {
                DriveBackup.markAutoNeedsConsent(prefs)
                return Result.success()
            }
            // Kayıtlı işlem varken hiçbiri okunamadıysa boş yedek yüklenmez (eski yedekler budanmasın).
            val rawCount = prefs.getString("transactions_json", null)
                ?.let { runCatching { org.json.JSONArray(it).length() }.getOrNull() } ?: 0
            if (rawCount > 0 && decodeTransactions(prefs).isEmpty()) {
                Log.w(TAG, "İşlemler okunamadı; otomatik yedek atlandı")
                return Result.success()
            }
            val json = buildBackupJsonFromStorage(context, uid)
            DriveBackup.backup(prefs, token, json, automatic = true)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Otomatik Drive yedeği alınamadı", e)
            // 4xx (izin, kota) yeniden denemekle düzelmez; ağ ve sunucu hataları yeniden denenir.
            val transient = (e is DriveApiException && (e.code >= 500 || e.code == 429)) ||
                (e is IOException && e !is DriveApiException)
            if (transient && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "DriveBackup"
        private const val WORK_NAME = "drive_auto_backup"
        private const val MAX_ATTEMPTS = 3
        private val MIN_GAP_MS = TimeUnit.HOURS.toMillis(20)

        /**
         * Otomatik yedeğin açık olup olmamasına göre periyodik işi kurar ya da iptal eder.
         * Zaten kuruluysa dokunmaz (KEEP), böylece her uygulama açılışında çağrılabilir.
         */
        fun sync(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresCharging(true)
                .build()
            val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
