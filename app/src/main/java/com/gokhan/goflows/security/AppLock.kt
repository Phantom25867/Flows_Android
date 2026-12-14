package com.gokhan.goflows.security

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity

/**
 * Uygulama kilidi: açılışta ve uzun süre arka planda kaldıktan sonra parmak izi / yüz
 * ya da cihazın ekran kilidi (PIN, desen, şifre) ister.
 *
 * Ayar cihaza özeldir ("goflows_device"); Firebase hesabına veya yedeğe yazılmaz.
 * Durum Compose snapshot state'tir, böylece kilit ekranı anında görünür/kaybolur.
 */
object AppLock {
    private const val PREFS = "goflows_device"
    private const val KEY_ENABLED = "app_lock_enabled"

    /** Galeri, kamera veya paylaşım gibi kısa çıkışlarda yeniden kilitlenmemek için tanınan süre. */
    private const val GRACE_MS = 60_000L

    /** BIOMETRIC_WEAK | DEVICE_CREDENTIAL, API 26'dan itibaren desteklenen tek birleşimdir. */
    private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    var enabled by mutableStateOf(false)
        private set

    var locked by mutableStateOf(false)
        private set

    private var loaded = false
    private var backgroundAt = 0L

    /** Doğrulama penceresi (ör. ayrı PIN ekranı) aktiviteyi durdurursa bunu arka plan sayma. */
    private var authenticating = false

    /** Süreç başına bir kez okunur; aktivite yeniden kurulduğunda (dil değişimi) kilitlemez. */
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        enabled = prefs(context).getBoolean(KEY_ENABLED, false)
        locked = enabled && isAvailable(context)
    }

    /** Cihazda parmak izi/yüz ya da ekran kilidi tanımlı mı? Değilse kilit açılamaz. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        if (!value) locked = false
        prefs(context).edit { putBoolean(KEY_ENABLED, value) }
    }

    fun onBackground() {
        if (!authenticating) backgroundAt = SystemClock.elapsedRealtime()
    }

    fun onForeground(context: Context) {
        val away = backgroundAt
        backgroundAt = 0L
        if (!enabled || authenticating || away == 0L) return
        if (SystemClock.elapsedRealtime() - away >= GRACE_MS && isAvailable(context)) locked = true
    }

    /** Yeni oturum açıldığında (giriş ekranından gelince) kilit gereksizdir. */
    fun unlock() {
        locked = false
    }

    /**
     * Sistem doğrulama penceresini açar. Başarıda [onResult] true alır; kullanıcı vazgeçer
     * ya da hata olursa false alır. Tek bir başarısız deneme pencereyi kapatmaz.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String?,
        onResult: (Boolean) -> Unit
    ) {
        authenticating = true
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authenticating = false
                    onResult(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authenticating = false
                    onResult(false)
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
