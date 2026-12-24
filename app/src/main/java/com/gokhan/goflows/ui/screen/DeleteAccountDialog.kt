package com.gokhan.goflows.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.txt

/**
 * Hesabı ve buluttaki bütün veriyi kalıcı olarak silme onayı (uygulama mağazalarının istediği
 * uygulama içi silme). Şifreli hesapta şifre istenir; Google hesabında onaydan sonra Google
 * hesap seçici, Apple hesabında Apple'ın giriş sayfası açılır. [onConfirm] sonucu hata mesajıyla (başarıda null) geri bildirir.
 */
@Composable
internal fun DeleteAccountDialog(
    usesPassword: Boolean,
    usesApple: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (password: String, onResult: (error: String?) -> Unit) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    KeyboardAwareDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(txt(R.string.hesabi_sil), color = GoFlowsColors.red, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(txt(R.string.hesabi_sil_uyari), color = GoFlowsColors.textSecondary, fontSize = 14.sp)
                if (usesPassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; error = null },
                        label = { Text(txt(R.string.hesap_silme_sifre)) },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoFlowsColors.accent,
                            unfocusedBorderColor = GoFlowsColors.divider,
                            focusedTextColor = GoFlowsColors.textPrimary,
                            unfocusedTextColor = GoFlowsColors.textPrimary,
                            cursorColor = GoFlowsColors.accent,
                            focusedLabelColor = GoFlowsColors.accent,
                            unfocusedLabelColor = GoFlowsColors.textSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(txt(if (usesApple) R.string.hesap_silme_apple else R.string.hesap_silme_google), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                }
                error?.let { Text(it, color = GoFlowsColors.red, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    error = null
                    onConfirm(password) { result ->
                        busy = false
                        error = result
                    }
                },
                enabled = !busy && (!usesPassword || password.isNotEmpty()),
                colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.red, contentColor = Color.White)
            ) {
                if (busy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(txt(R.string.kalici_olarak_sil), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
            }
        }
    )
}
