package com.gokhan.goflows.ui.screen

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.R
import com.gokhan.goflows.data.auth.AuthUserManager
import com.gokhan.goflows.data.auth.GoogleSignInHelper
import kotlinx.coroutines.launch
import com.gokhan.goflows.i18n.txt

@Composable
fun LoginScreen(
    authManager: AuthUserManager,
    onLoginSuccess: (email: String, name: String) -> Unit,
    /** Hesapsız, çevrimdışı misafir girişi; yalnızca isim/kullanıcı adı ile. */
    onGuestLogin: (name: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var isSignUpMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var guestName by remember { mutableStateOf("") }

    // Google ile giriş: hesap seçiciden dönen kimlik belirteci Firebase'e verilir. Web'de Google ile
    // açılmış hesapla aynı Firebase kullanıcısına girilir, böylece veriler ortak olur.
    fun signInWithGoogle(webClientId: String) {
        scope.launch {
            GoogleSignInHelper.requestIdToken(context, webClientId)
                .onSuccess { token ->
                    isLoading = true
                    val signIn = authManager.signInWithGoogle(token)
                    isLoading = false
                    signIn
                        .onSuccess { profile ->
                            val name = profile.displayName.ifBlank { profile.email.substringBefore("@") }
                            Toast.makeText(context, txt(R.string.basariyla_giris_yapildi), Toast.LENGTH_SHORT).show()
                            onLoginSuccess(profile.email, name)
                        }
                        .onFailure { Toast.makeText(context, AuthUserManager.errorMessage(it), Toast.LENGTH_LONG).show() }
                }
                .onFailure {
                    if (it !is GoogleSignInHelper.Cancelled) {
                        Log.w("LoginScreen", "Google ile giriş başarısız", it)
                        Toast.makeText(context, txt(R.string.google_giris_basarisiz), Toast.LENGTH_LONG).show()
                    }
                }
        }
    }

    // Apple ile giriş: Apple'ın web akışı tarayıcı sekmesinde açılır. Kullanıcı sekmeyi kapatırsa sessiz kalınır,
    // gerçek hatada mesaj ve günlük kaydı (Google ile aynı).
    fun signInWithApple() {
        val activity = context.findActivity() ?: return
        scope.launch {
            isLoading = true
            val signIn = authManager.signInWithApple(activity)
            isLoading = false
            signIn
                .onSuccess { profile ->
                    val name = profile.displayName.ifBlank { profile.email.substringBefore("@") }
                    Toast.makeText(context, txt(R.string.basariyla_giris_yapildi), Toast.LENGTH_SHORT).show()
                    onLoginSuccess(profile.email, name)
                }
                .onFailure {
                    if (!AuthUserManager.isWebSignInCancelled(it)) {
                        Log.w("LoginScreen", "Apple ile giriş başarısız", it)
                        val message = if (it is com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                            AuthUserManager.errorMessage(it)
                        } else {
                            txt(R.string.apple_giris_basarisiz)
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                }
        }
    }

    // Kart ekrandan uzun olabilir (misafir girişi eklendi); kaydırılabilir olsun ki alt kısım kesilmesin.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GoFlowsColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
            border = BorderStroke(1.dp, GoFlowsColors.divider)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Logo
                AppLogoLarge()
                Spacer(Modifier.height(10.dp))

                Text(
                    text = if (isSignUpMode) txt(R.string.yeni_hesap_olustur) else txt(R.string.hesabiniza_giris_yapin),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = txt(R.string.bulut_finans_panelinize_erismek),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))

                // Tab Selector (Giriş Yap / Yeni Hesap Oluştur)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(GoFlowsColors.surface)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (!isSignUpMode) GoFlowsColors.cardActive else Color.Transparent)
                            .clickable { isSignUpMode = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = txt(R.string.giris_yap),
                            color = if (!isSignUpMode) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isSignUpMode) GoFlowsColors.cardActive else Color.Transparent)
                            .clickable { isSignUpMode = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = txt(R.string.yeni_hesap_olustur),
                            color = if (isSignUpMode) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (isSignUpMode) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text(txt(R.string.ad_soyad), color = GoFlowsColors.textSecondary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoFlowsColors.accent,
                            unfocusedBorderColor = GoFlowsColors.divider,
                            focusedTextColor = GoFlowsColors.textPrimary,
                            unfocusedTextColor = GoFlowsColors.textPrimary,
                            cursorColor = GoFlowsColors.accent
                        ),
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = GoFlowsColors.textSecondary)
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                }

                // Email Field
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(txt(R.string.e_posta_adresi), color = GoFlowsColors.textSecondary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoFlowsColors.accent,
                        unfocusedBorderColor = GoFlowsColors.divider,
                        focusedTextColor = GoFlowsColors.textPrimary,
                        unfocusedTextColor = GoFlowsColors.textPrimary,
                        cursorColor = GoFlowsColors.accent
                    ),
                    leadingIcon = {
                        Icon(Icons.Default.Email, contentDescription = null, tint = GoFlowsColors.textSecondary)
                    }
                )

                Spacer(Modifier.height(10.dp))

                // Password Field
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(txt(R.string.sifre), color = GoFlowsColors.textSecondary) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoFlowsColors.accent,
                        unfocusedBorderColor = GoFlowsColors.divider,
                        focusedTextColor = GoFlowsColors.textPrimary,
                        unfocusedTextColor = GoFlowsColors.textPrimary,
                        cursorColor = GoFlowsColors.accent
                    ),
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = GoFlowsColors.textSecondary)
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (passwordVisible) txt(R.string.sifreyi_gizle) else txt(R.string.sifreyi_goster),
                                tint = GoFlowsColors.textSecondary
                            )
                        }
                    }
                )

                if (!isSignUpMode) {
                    Spacer(Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        Text(
                            text = txt(R.string.sifremi_unuttum),
                            color = GoFlowsColors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                if (email.isBlank()) {
                                    Toast.makeText(context, txt(R.string.lutfen_once_e_posta), Toast.LENGTH_SHORT).show()
                                } else if (!isLoading) {
                                    isLoading = true
                                    scope.launch {
                                        val result = authManager.sendPasswordReset(email)
                                        isLoading = false
                                        val message = result.fold(
                                            onSuccess = { txt(R.string.sifre_sifirlama_baglantisi_adres, email.trim()) },
                                            onFailure = { AuthUserManager.errorMessage(it) }
                                        )
                                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Primary Button
                Button(
                    onClick = {
                        if (email.isBlank() || password.isBlank()) {
                            Toast.makeText(context, txt(R.string.lutfen_e_posta_ve), Toast.LENGTH_SHORT).show()
                        } else if (password.length < 6) {
                            Toast.makeText(context, txt(R.string.sifre_en_az_6), Toast.LENGTH_SHORT).show()
                        } else {
                            isLoading = true
                            scope.launch {
                                val result = if (isSignUpMode) {
                                    authManager.registerWithEmail(email, password, fullName)
                                } else {
                                    authManager.signInWithEmail(email, password)
                                }
                                isLoading = false
                                result
                                    .onSuccess { profile ->
                                        val name = profile.displayName.ifBlank { profile.email.substringBefore("@") }
                                        Toast.makeText(
                                            context,
                                            if (isSignUpMode) txt(R.string.hesabiniz_olusturuldu) else txt(R.string.basariyla_giris_yapildi),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        onLoginSuccess(profile.email, name)
                                    }
                                    .onFailure {
                                        val message = if (isSignUpMode) AuthUserManager.errorMessage(it) else AuthUserManager.signInErrorMessage(it)
                                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                    }
                            }
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = GoFlowsColors.onAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = if (isSignUpMode) txt(R.string.hesap_olustur) else txt(R.string.giris_yap_2),
                            color = GoFlowsColors.onAccent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Divider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = GoFlowsColors.divider)
                    Text(
                        text = txt(R.string.veya_alternatif_giris),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = GoFlowsColors.divider)
                }

                Spacer(Modifier.height(10.dp))

                // Google Login Button
                OutlinedButton(
                    onClick = {
                        val webClientId = GoogleSignInHelper.webClientId(context)
                        if (webClientId == null) {
                            // google-services.json'da web OAuth istemcisi yok (SHA-1 eklenmemiş).
                            Toast.makeText(context, txt(R.string.google_giris_yapilandirilmadi), Toast.LENGTH_LONG).show()
                        } else {
                            signInWithGoogle(webClientId)
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GoFlowsColors.divider),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = GoFlowsColors.surface)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("G", color = Color(0xFFEA4335), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = txt(R.string.google_ile_giris),
                            color = GoFlowsColors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Apple ile giriş (Apple'ın kurallarına uygun: siyah zemin, beyaz logo ve metin).
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { signInWithApple() },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_apple_logo),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = txt(R.string.apple_ile_giris),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Misafir girişi: hesap ve internet gerekmez; veriler yalnızca bu cihazda tutulur.
                Spacer(Modifier.height(12.dp))
                Text(
                    text = txt(R.string.misafir_aciklama),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = guestName,
                    onValueChange = { guestName = it },
                    label = { Text(txt(R.string.misafir_ad_alani), color = GoFlowsColors.textSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoFlowsColors.accent,
                        unfocusedBorderColor = GoFlowsColors.divider,
                        focusedTextColor = GoFlowsColors.textPrimary,
                        unfocusedTextColor = GoFlowsColors.textPrimary,
                        cursorColor = GoFlowsColors.accent
                    ),
                    leadingIcon = {
                        Icon(Icons.Default.Person, contentDescription = null, tint = GoFlowsColors.textSecondary)
                    }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onGuestLogin(guestName.trim()) },
                    enabled = !isLoading && guestName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GoFlowsColors.divider),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = GoFlowsColors.surface)
                ) {
                    Text(
                        text = txt(R.string.misafir_devam_et),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun AppLogoLarge() {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_logo),
            contentDescription = txt(R.string.app_logo_large),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
    }
}
private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
