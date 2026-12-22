package com.gokhan.goflows.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.R
import com.gokhan.goflows.data.auth.AuthUserManager
import com.gokhan.goflows.i18n.txt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Yeniden gönderme arasındaki bekleme (saniye). */
private const val RESEND_COOLDOWN_SECONDS = 60

/**
 * E-postası doğrulanmamış hesabın ekranı: uygulamanın geri kalanına bu ekrandan geçilmez.
 * Adres doğrulanınca [onVerified] çağrılır; başka hesapla girmek için [onSignOut].
 */
@Composable
internal fun VerifyEmailScreen(
    authManager: AuthUserManager,
    email: String,
    onVerified: () -> Unit,
    onSignOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }

    // Açılışta bir kez sessizce kontrol: bağlantıya başka bir cihazda tıklanmış olabilir.
    LaunchedEffect(Unit) {
        authManager.refreshEmailVerified().onSuccess { if (it) onVerified() }
    }
    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1_000)
            cooldown--
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoFlowsColors.background)
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.Email,
            contentDescription = null,
            tint = GoFlowsColors.accent,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            txt(R.string.verify_baslik),
            color = GoFlowsColors.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            txt(R.string.verify_aciklama, email),
            color = GoFlowsColors.textSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            txt(R.string.verify_spam),
            color = GoFlowsColors.textSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))

        message?.let {
            Text(
                it,
                color = GoFlowsColors.textPrimary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        Button(
            onClick = {
                busy = true
                message = null
                scope.launch {
                    val result = authManager.refreshEmailVerified()
                    busy = false
                    result
                        .onSuccess { verified ->
                            if (verified) onVerified() else message = txt(R.string.verify_henuz_degil)
                        }
                        .onFailure { message = AuthUserManager.errorMessage(it) }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent, contentColor = GoFlowsColors.onAccent)
        ) {
            if (busy) {
                CircularProgressIndicator(color = GoFlowsColors.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Text(txt(R.string.verify_devam), fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                busy = true
                message = null
                scope.launch {
                    val result = authManager.resendVerificationEmail()
                    busy = false
                    result
                        .onSuccess {
                            cooldown = RESEND_COOLDOWN_SECONDS
                            message = txt(R.string.verify_gonderildi)
                        }
                        .onFailure { message = AuthUserManager.errorMessage(it) }
                }
            },
            enabled = !busy && cooldown == 0,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                if (cooldown > 0) txt(R.string.verify_bekle, cooldown) else txt(R.string.verify_yeniden_gonder),
                color = GoFlowsColors.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(8.dp))

        TextButton(onClick = onSignOut, enabled = !busy) {
            Text(txt(R.string.verify_cikis), color = GoFlowsColors.textSecondary)
        }
    }
}
