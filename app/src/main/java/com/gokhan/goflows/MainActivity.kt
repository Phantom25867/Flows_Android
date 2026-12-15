package com.gokhan.goflows

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.gokhan.goflows.data.auth.AuthUserManager
import com.gokhan.goflows.data.backup.ExportCache
import com.gokhan.goflows.data.local.UserDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.ui.screen.GoFlowsMainScreen
import com.gokhan.goflows.ui.screen.LoginScreen
import com.gokhan.goflows.ui.screen.SplashScreen
import com.gokhan.goflows.ui.theme.GoFlowsTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        // Android 12 ve altında seçili uygulama dili burada uygulanır.
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Sistem açılış ekranı (Theme.GoFlows.Starting) super.onCreate'ten önce kurulmalı.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Önceki oturumdan kalan düz metin dışa aktarımları (CSV / JSON) açılışta silinir.
        ExportCache.clear(this)
        Strings.bind(this)
        enableEdgeToEdge()
        setContent {
            // Uygulama tasarımı koyu tema üzerine kurulu; dinamik renkler GoFlowsColors ile çakışmasın.
            GoFlowsTheme(darkTheme = true, dynamicColor = false) {
                GoFlowsApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Paylaşım sayfasından dönüldüğünde paylaşılan dosya artık gerekli değildir.
        if (ExportCache.sharePending) {
            ExportCache.sharePending = false
            ExportCache.clear(this)
        }
    }
}

private enum class AppStage { Splash, Login, Main }

@Composable
private fun GoFlowsApp() {
    val context = LocalContext.current
    val authManager = remember { AuthUserManager() }
    var stage by rememberSaveable { mutableStateOf(AppStage.Splash) }

    when (stage) {
        AppStage.Splash -> SplashScreen(
            onTimeout = {
                val userId = authManager.currentUserId
                stage = if (userId != null) {
                    UserDataStore.claimLegacyDataIfNeeded(context, userId)
                    AppStage.Main
                } else {
                    AppStage.Login
                }
            }
        )

        AppStage.Login -> LoginScreen(
            authManager = authManager,
            onLoginSuccess = { email, name ->
                val userId = authManager.currentUserId
                if (userId != null) {
                    UserDataStore.claimLegacyDataIfNeeded(context, userId)
                    saveProfile(context, userId, email, name)
                    stage = AppStage.Main
                }
            }
        )

        AppStage.Main -> {
            val userId = authManager.currentUserId
            if (userId == null) {
                // Oturum dışarıdan kapandıysa (ör. token iptali) girişe dön.
                LaunchedEffect(Unit) { stage = AppStage.Login }
            } else {
                // Hesap değişince ana ekranın tüm durumu sıfırdan kurulur.
                key(userId) {
                    GoFlowsMainScreen(
                        userId = userId,
                        onLogout = {
                            authManager.signOut()
                            stage = AppStage.Login
                        },
                        onDeleteAccount = { password ->
                            val result = authManager.deleteCurrentAccount(password)
                            if (result.isSuccess) {
                                // Hesap Firebase'de silindi; bu kullanıcının yerel verisi de temizlenir.
                                withContext(Dispatchers.IO) { UserDataStore.deleteLocalData(context, userId) }
                                stage = AppStage.Login
                            }
                            result
                        }
                    )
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
