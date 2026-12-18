package com.gokhan.goflows.ui.screen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.security.AppLock

/**
 * Uygulama kilitliyken ana ekranın üstünü tamamen örten ekran. Surface dokunuşları yutar,
 * BackHandler geri tuşunu alttaki ekrana iletmez; açıldığında doğrulama kendiliğinden başlar.
 */
@Composable
internal fun AppLockScreen() {
    val context = LocalContext.current
    // Kilit ekranı bir Dialog penceresinde çizilir; oradaki bağlam Activity'nin kendisi değil, onu saran
    // bir ContextThemeWrapper'dır. Doğrudan "as? FragmentActivity" null verir, bu yüzden sarmalayıcılar açılır.
    val activity = remember(context) { context.findHostActivity() as? FragmentActivity }

    fun prompt() {
        // Activity bulunamazsa kilit açılmaz; kullanıcı düğmeyle yeniden dener.
        if (activity == null) return
        AppLock.authenticate(
            activity = activity,
            title = txt(R.string.kilit_baslik),
            subtitle = txt(R.string.kilit_aciklama)
        ) { ok -> if (ok) AppLock.unlock() }
    }

    // Kilitliyken geri tuşu uygulamayı arka plana alır; alttaki ekranda işlem yapılmaz.
    BackHandler { activity?.moveTaskToBack(true) }
    LaunchedEffect(Unit) { prompt() }

    Surface(modifier = Modifier.fillMaxSize(), color = GoFlowsColors.background) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            lerp(GoFlowsColors.background, GoFlowsColors.accent, 0.12f),
                            GoFlowsColors.background,
                            GoFlowsColors.background
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    AppLogoIcon(iconSize = 76.dp)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(GoFlowsColors.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = GoFlowsColors.onAccent, modifier = Modifier.size(15.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    txt(R.string.kilit_baslik),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    txt(R.string.kilit_aciklama),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = { prompt() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 32.dp, end = 32.dp, bottom = 40.dp)
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoFlowsColors.accent,
                    contentColor = GoFlowsColors.onAccent
                )
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(txt(R.string.kilidi_ac), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
