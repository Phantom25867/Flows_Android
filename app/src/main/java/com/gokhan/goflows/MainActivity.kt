package com.gokhan.goflows

import android.content.Context
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.gokhan.goflows.data.auth.AuthUserManager
import com.gokhan.goflows.data.auth.GuestSession
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.notifications.DailyReminderWorker
import com.gokhan.goflows.notifications.LaunchRequests
import com.gokhan.goflows.settings.SettingsPreferences
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.gokhan.goflows.security.AppLock
import com.gokhan.goflows.ui.screen.AppLockScreen
import com.gokhan.goflows.ui.screen.GoFlowsMainScreen
import com.gokhan.goflows.ui.screen.LoginScreen
import com.gokhan.goflows.ui.screen.NotificationPermissionOnce
import com.gokhan.goflows.ui.screen.SplashScreen
import com.gokhan.goflows.ui.screen.VerifyEmailScreen
import com.gokhan.goflows.ui.theme.GoFlowsTheme
import com.gokhan.goflows.ui.theme.ThemePalette
import com.gokhan.goflows.ui.theme.ThemeState

/** BiometricPrompt (uygulama kilidi) FragmentActivity ister; Compose için ComponentActivity ile aynıdır. */
class MainActivity : FragmentActivity() {
    override fun attachBaseContext(newBase: Context) {
        // Android 12 ve altında seçili uygulama dili burada uygulanır.
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Sistem açılış ekranı (Theme.GoFlows.Starting) super.onCreate'ten önce kurulmalı.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        Strings.bind(this)
        // Bildirimden açıldıysa (ör. günlük hatırlatıcı → yeni gider). Yeniden oluşturmada tekrar işlenmez.
        if (savedInstanceState == null) LaunchRequests.handle(intent)
        com.gokhan.goflows.notifications.DailyReminder.registerDevice(this, lifecycleScope)
        // Günlük hatırlatıcı cihazda yerel iş olarak çalışır; açılışta ve saat/açık ayarı değişince yeniden kurulur.
        lifecycleScope.launch {
            SettingsPreferences(applicationContext).settings
                .map { it.dailyReminderEnabled to it.dailyReminderMinutes }
                .distinctUntilChanged()
                .collect { (enabled, minutes) -> DailyReminderWorker.sync(applicationContext, enabled, minutes) }
        }
        // Tema ilk kareden önce okunur; böylece açılışta yanlış temanın renkleri görünmez.
        ThemeState.load(this)
        ThemeState.systemDark =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        applySystemBars(ThemeState.palette)
        AppLock.load(this)
        setContent {
            GoFlowsTheme {
                val palette = ThemeState.palette
                // Durum/gezinme çubuğu simgeleri ve pencere zemini temayla birlikte değişir.
                LaunchedEffect(palette) { applySystemBars(palette) }
                // Kilit açıkken son uygulamalar ekranında içerik önizlemesi gösterilmez.
                val lockEnabled = AppLock.enabled
                LaunchedEffect(lockEnabled) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setRecentsScreenshotEnabled(!lockEnabled)
                    } else if (lockEnabled) {
                        // Android 12 ve öncesinde önizlemeyi gizlemenin tek yolu FLAG_SECURE'dur
                        // (bu sürümlerde kilit açıkken ekran görüntüsü de alınamaz).
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
                GoFlowsApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Uygulama açıkken bildirime dokunulursa (SINGLE_TOP) aynı etkinliğe gelir.
        LaunchRequests.handle(intent)
    }

    override fun onStart() {
        super.onStart()
        AppLock.onForeground(this)
    }

    override fun onStop() {
        super.onStop()
        // Yapılandırma değişikliği (dil, döndürme) arka plana geçiş sayılmaz.
        if (!isChangingConfigurations) AppLock.onBackground()
    }

    private fun applySystemBars(palette: ThemePalette) {
        val transparent = android.graphics.Color.TRANSPARENT
        val style = if (palette.isLight) {
            SystemBarStyle.light(transparent, transparent)
        } else {
            SystemBarStyle.dark(transparent)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        window.setBackgroundDrawable(palette.background.toArgb().toDrawable())
    }
}

private enum class AppStage { Splash, Login, VerifyEmail, Main }

@Composable
private fun GoFlowsApp() {
    val context = LocalContext.current
    val authManager = remember { AuthUserManager() }
    var stage by rememberSaveable { mutableStateOf(AppStage.Splash) }
    // Doğrulama bekleyen hesabın bilgileri: doğrulanınca profil bu bilgilerle kaydedilir.
    var pendingEmail by rememberSaveable { mutableStateOf("") }
    var pendingName by rememberSaveable { mutableStateOf("") }

    when (stage) {
        AppStage.Splash -> SplashScreen(
            onTimeout = {
                val userId = authManager.currentUserId
                val user = authManager.currentUser
                stage = when {
                    // E-postası doğrulanmamış hesap uygulamaya girmez; eski veriler de bu hesaba taşınmaz.
                    userId != null && authManager.isVerificationPending(user) -> {
                        pendingEmail = user?.email.orEmpty()
                        pendingName = user?.displayName.orEmpty().ifBlank { user?.email.orEmpty().substringBefore("@") }
                        AppStage.VerifyEmail
                    }
                    userId != null -> {
                        UserDataStore.claimLegacyDataIfNeeded(context, userId)
                        AppStage.Main
                    }
                    // Misafir oturumu açıksa (hesap yok, çevrimdışı) girişi atla.
                    GuestSession.isActive(context) -> AppStage.Main
                    else -> AppStage.Login
                }
            }
        )

        AppStage.Login -> LoginScreen(
            authManager = authManager,
            onLoginSuccess = { email, name ->
                val userId = authManager.currentUserId
                if (userId != null) {
                    GuestSession.end(context)
                    pendingEmail = email
                    pendingName = name
                    if (authManager.isVerificationPending(authManager.currentUser)) {
                        stage = AppStage.VerifyEmail
                    } else {
                        UserDataStore.claimLegacyDataIfNeeded(context, userId)
                        saveProfile(context, userId, email, name)
                        // Şifreyle yeni giriş yapıldı; ayrıca kilit istemeye gerek yok.
                        AppLock.unlock()
                        stage = AppStage.Main
                    }
                }
            },
            onGuestLogin = { name ->
                GuestSession.start(context, name)
                AppLock.unlock()
                stage = AppStage.Main
            }
        )

        AppStage.VerifyEmail -> VerifyEmailScreen(
            authManager = authManager,
            email = pendingEmail,
            onVerified = {
                val userId = authManager.currentUserId
                if (userId != null) {
                    UserDataStore.claimLegacyDataIfNeeded(context, userId)
                    saveProfile(context, userId, pendingEmail, pendingName)
                    AppLock.unlock()
                    stage = AppStage.Main
                }
            },
            onSignOut = {
                authManager.signOut()
                stage = AppStage.Login
            }
        )

        AppStage.Main -> {
            val userId = authManager.currentUserId
                ?: GuestSession.USER_ID.takeIf { GuestSession.isActive(context) }
            if (userId == null) {
                // Oturum dışarıdan kapandıysa (ör. token iptali) girişe dön.
                LaunchedEffect(Unit) { stage = AppStage.Login }
            } else {
                val locked = AppLock.locked
                // Android 13+: bildirim izni (günlük hatırlatıcı varsayılan açık) ana ekrana ilk girişte bir kez sorulur.
                NotificationPermissionOnce()
                Box(Modifier.fillMaxSize()) {
                    // Kilitliyken alttaki ekran erişilebilirlik ağacından da gizlenir; durumu (ör. açık taslak) korunur.
                    Box(if (locked) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
                        // Hesap değişince ana ekranın tüm durumu sıfırdan kurulur.
                        key(userId) {
                            GoFlowsMainScreen(
                                userId = userId,
                                onLogout = {
                                    authManager.signOut()
                                    GuestSession.end(context)
                                    stage = AppStage.Login
                                }
                            )
                        }
                    }
                    // Kilit ekranı kendi penceresinde açılır; böylece kilitlenmeden önce açık kalan
                    // iletişim kutularının (işlem düzenleyici, ayar pencereleri) da üstünü örter.
                    if (locked) {
                        Dialog(
                            onDismissRequest = {},
                            properties = DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false,
                                usePlatformDefaultWidth = false,
                                decorFitsSystemWindows = false
                            )
                        ) {
                            AppLockScreen()
                        }
                    }
                }
            }
        }
    }
}

/** Ana ekran profil bilgisini kullanıcının kendi tercihlerinden okuduğu için giriş bilgisi oraya yazılır. */
private fun saveProfile(context: Context, userId: String, email: String, name: String) {
    val prefs = UserDataStore.userPrefs(context, userId)
    prefs.edit {
        putString("profile_email", email)
        if (name.isNotBlank()) putString("profile_name", name)
    }
}
