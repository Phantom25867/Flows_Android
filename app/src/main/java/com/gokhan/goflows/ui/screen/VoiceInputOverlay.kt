package com.gokhan.goflows.ui.screen

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.voice.VoiceLevel
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** Sesle giriş ekranının durumu. */
private sealed interface VoiceUiState {
    data object Starting : VoiceUiState
    data object Listening : VoiceUiState
    data object Processing : VoiceUiState
    data class Failed(@StringRes val messageRes: Int, val action: FailAction) : VoiceUiState
}

/** Hata ekranındaki ana butonun yapacağı iş. */
private enum class FailAction { RETRY, REQUEST_PERMISSION, OPEN_SETTINGS }

/**
 * Bu cihazda uygulama içinden (Google penceresi açmadan) ses tanıma kullanılabilir mi. Android 11+ için
 * manifestteki `<queries>` (RecognitionService) gerekir; Android 12+ cihaz içi tanıyıcı da kabul edilir.
 */
internal fun isInAppSpeechAvailable(context: Context): Boolean =
    runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false) || isOnDeviceSpeechAvailable(context)

private fun isOnDeviceSpeechAvailable(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

/** Tanıyıcı ana iş parçacığında oluşturulur (Compose); servis yoksa cihaz içi tanıyıcı, o da yoksa null. */
private fun createRecognizer(context: Context): SpeechRecognizer? = runCatching {
    if (SpeechRecognizer.isRecognitionAvailable(context)) {
        SpeechRecognizer.createSpeechRecognizer(context)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else null
    } else {
        null
    }
}.getOrNull()

// Dil hata kodları yalnızca Android 13+ SDK'da sabit olarak var; değerleri sabittir.
private const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
private const val ERROR_LANGUAGE_UNAVAILABLE = 13

/** Hata kodunun kullanıcıya gösterilecek metni. */
@StringRes
private fun voiceErrorMessage(error: Int): Int = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH,
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
    // Konuşmadan "Bitir"e basınca tanıyıcı ERROR_CLIENT verir: "duyamadım" doğru mesajdır.
    SpeechRecognizer.ERROR_CLIENT -> R.string.voice_error_no_match
    SpeechRecognizer.ERROR_NETWORK,
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
    SpeechRecognizer.ERROR_SERVER -> R.string.voice_error_network
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission_needed
    SpeechRecognizer.ERROR_AUDIO -> R.string.voice_error_microphone
    ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> R.string.voice_error_language
    // ERROR_RECOGNIZER_BUSY (bir kez kendiliğinden yeniden denenir), ERROR_SERVER_DISCONNECTED (11),
    // ERROR_TOO_MANY_REQUESTS (10) ve diğerleri.
    else -> R.string.voice_error_generic
}

/** Tanıyıcı hazır olmazsa ya da konuşma bittikten sonra sonuç gelmezse ekran takılı kalmaz. */
private const val START_TIMEOUT_MS = 8_000L
private const val RESULT_TIMEOUT_MS = 10_000L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Google'ın ses tanımasını sistem penceresi göstermeden kullanan tam ekran sesle giriş.
 * Konuşurken söylenenler canlı yazılır, dalga efekti ses şiddetine (onRmsChanged) göre hareket eder.
 * Tanınan metin [onResult] ile döner; ayrıştırma çağıran tarafta (VoiceExpenseParser) yapılır.
 */
@Composable
internal fun VoiceInputOverlay(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)

    var uiState by remember { mutableStateOf<VoiceUiState>(VoiceUiState.Starting) }
    var partialText by remember { mutableStateOf("") }
    var targetLevel by remember { mutableFloatStateOf(0f) }
    // Sonuç bir kez teslim edildikten sonra gelen geç hata/sonuç çağrıları yok sayılır.
    var delivered by remember { mutableStateOf(false) }
    // Her dinleme oturumunun numarası: yeniden denemeden önceki oturumun geç çağrıları yok sayılır.
    var session by remember { mutableIntStateOf(0) }
    var busyRetried by remember { mutableStateOf(false) }

    val recognizer = remember { createRecognizer(context) }
    DisposableEffect(recognizer) {
        onDispose {
            recognizer?.let {
                runCatching { it.cancel() }
                runCatching { it.destroy() }
            }
        }
    }

    fun hasMicPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    /** Sonucu bir kez teslim eder (kısmi metin dahil); boşsa "duyamadım" gösterilir. */
    fun deliver(text: String?) {
        if (delivered) return
        val spoken = text?.trim().orEmpty()
        if (spoken.isEmpty()) {
            uiState = VoiceUiState.Failed(R.string.voice_error_no_match, FailAction.RETRY)
            return
        }
        delivered = true
        currentOnResult(spoken)
    }

    fun startListening() {
        val activeRecognizer = recognizer
        if (activeRecognizer == null) {
            uiState = VoiceUiState.Failed(R.string.voice_error_generic, FailAction.RETRY)
            return
        }
        // Önceki oturum hâlâ açıksa kapatılır; yoksa tanıyıcı ERROR_RECOGNIZER_BUSY verir.
        runCatching { activeRecognizer.cancel() }
        val mySession = ++session
        partialText = ""
        targetLevel = 0f
        uiState = VoiceUiState.Starting
        activeRecognizer.setRecognitionListener(object : RecognitionListener {
            private val stale get() = delivered || mySession != session

            override fun onReadyForSpeech(params: Bundle?) {
                if (!stale) uiState = VoiceUiState.Listening
            }

            override fun onBeginningOfSpeech() {
                if (!stale) uiState = VoiceUiState.Listening
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (!stale) targetLevel = VoiceLevel.normalize(rmsdB)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (stale) return
                targetLevel = 0f
                uiState = VoiceUiState.Processing
            }

            override fun onError(error: Int) {
                if (stale) return
                targetLevel = 0f
                // Konuşma sürerken kısmi metin geldiyse onu sonuç olarak kullan.
                if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) && partialText.isNotBlank()
                ) {
                    deliver(partialText)
                    return
                }
                // Tanıyıcı meşgulse (başka uygulama ya da kapanmamış önceki oturum) bir kez kendiliğinden yeniden denenir.
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && !busyRetried) {
                    busyRetried = true
                    startListening()
                    return
                }
                uiState = VoiceUiState.Failed(
                    messageRes = voiceErrorMessage(error),
                    // İzin hatası uygulamanın kendi izni yoksa ayarlara yönlendirir; izin varsa sorun tanıma
                    // servisindedir ve uygulama ayarları işe yaramaz.
                    action = if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && !hasMicPermission()) {
                        FailAction.OPEN_SETTINGS
                    } else {
                        FailAction.RETRY
                    }
                )
            }

            override fun onResults(results: Bundle?) {
                if (stale) return
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: partialText.takeIf { it.isNotBlank() }
                deliver(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (stale) return
                partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { partialText = it }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        // Tanıma dili arayüz dilidir (Çincede bölgeli etiket: zh-CN / zh-TW / zh-HK).
        val languageTag = AppLanguage.speechTag(Strings.locale)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        runCatching { activeRecognizer.startListening(intent) }.onFailure {
            uiState = VoiceUiState.Failed(R.string.voice_error_generic, FailAction.RETRY)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            // "Bir daha sorma" seçildiyse izin penceresi artık açılmaz; ayarlara yönlendirilir.
            val activity = context.findActivity()
            val canAskAgain = activity != null &&
                androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
            uiState = VoiceUiState.Failed(
                R.string.voice_permission_needed,
                if (canAskAgain) FailAction.REQUEST_PERMISSION else FailAction.OPEN_SETTINGS
            )
        }
    }

    LaunchedEffect(Unit) {
        if (hasMicPermission()) startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Bekçi: tanıyıcı hiç hazır olmaz ya da konuşma bittikten sonra sonuç vermezse ekran dönüp durmaz.
    LaunchedEffect(uiState, session) {
        val waitingState = uiState
        if (waitingState != VoiceUiState.Starting && waitingState != VoiceUiState.Processing) return@LaunchedEffect
        // İzin penceresi açıkken (henüz oturum yok) bekçi çalışmaz.
        if (session == 0) return@LaunchedEffect
        delay(if (waitingState == VoiceUiState.Starting) START_TIMEOUT_MS else RESULT_TIMEOUT_MS)
        if (delivered || uiState != waitingState) return@LaunchedEffect
        recognizer?.let { runCatching { it.cancel() } }
        session++
        if (waitingState == VoiceUiState.Processing && partialText.isNotBlank()) {
            deliver(partialText)
        } else {
            uiState = VoiceUiState.Failed(
                if (waitingState == VoiceUiState.Processing) R.string.voice_error_no_match else R.string.voice_error_generic,
                FailAction.RETRY
            )
        }
    }

    fun close() {
        delivered = true
        recognizer?.let { runCatching { it.cancel() } }
        onDismiss()
    }

    /** Hata ekranındaki ana eylem; ortadaki mikrofon da aynısını yapar (izin/ayar durumunda ölü buton kalmaz). */
    fun runFailAction(action: FailAction) {
        when (action) {
            FailAction.RETRY -> {
                busyRetried = false
                if (hasMicPermission()) startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            FailAction.REQUEST_PERMISSION -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            FailAction.OPEN_SETTINGS -> {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                close()
            }
        }
    }

    // Uygulama arka plana geçerse dinleme durdurulur (mikrofon açık kalmaz, ekran "dinliyor"da takılmaz).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val active = uiState == VoiceUiState.Starting || uiState == VoiceUiState.Listening || uiState == VoiceUiState.Processing
            if (event == Lifecycle.Event.ON_STOP && !delivered && session > 0 && active) {
                recognizer?.let { runCatching { it.cancel() } }
                session++
                if (partialText.isNotBlank()) {
                    deliver(partialText)
                } else {
                    uiState = VoiceUiState.Failed(R.string.voice_error_no_match, FailAction.RETRY)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler { close() }

    val level by animateFloatAsState(
        targetValue = if (uiState == VoiceUiState.Listening) targetLevel else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "voiceLevel"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1000f)
            .background(
                Brush.verticalGradient(
                    listOf(lerp(GoFlowsColors.background, GoFlowsColors.accent, 0.10f), GoFlowsColors.background, GoFlowsColors.background)
                )
            )
            // Alttaki ekrana dokunulmasın.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { close() }) {
                    Icon(Icons.Default.Close, contentDescription = txt(R.string.kapat), tint = GoFlowsColors.textSecondary)
                }
            }

            Spacer(Modifier.height(12.dp))
            AnimatedContent(
                targetState = uiState,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
                contentKey = { it::class },
                label = "voiceTitle"
            ) { state ->
                Text(
                    text = when (state) {
                        VoiceUiState.Starting, VoiceUiState.Listening -> txt(R.string.voice_listening)
                        VoiceUiState.Processing -> txt(R.string.voice_processing)
                        is VoiceUiState.Failed -> txt(state.messageRes)
                    },
                    color = GoFlowsColors.textPrimary,
                    fontSize = if (state is VoiceUiState.Failed) 18.sp else 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
            if (uiState !is VoiceUiState.Failed) {
                Text(
                    text = txt(R.string.voice_prompt),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }

            // Canlı yazı: konuşurken tanınan metin.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = partialText,
                    color = GoFlowsColors.textPrimary,
                    fontSize = 26.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 4
                )
            }

            VoiceWaveform(
                level = level,
                active = uiState == VoiceUiState.Listening || uiState == VoiceUiState.Starting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            )

            Spacer(Modifier.height(16.dp))
            VoiceMicButton(
                state = uiState,
                level = level,
                onClick = {
                    when (val state = uiState) {
                        VoiceUiState.Listening, VoiceUiState.Starting -> {
                            uiState = VoiceUiState.Processing
                            recognizer?.let { runCatching { it.stopListening() } }
                        }
                        is VoiceUiState.Failed -> runFailAction(state.action)
                        VoiceUiState.Processing -> Unit
                    }
                }
            )
            Spacer(Modifier.height(24.dp))

            Box(modifier = Modifier.heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                when (val state = uiState) {
                    VoiceUiState.Listening, VoiceUiState.Starting -> OutlinedButton(
                        onClick = {
                            uiState = VoiceUiState.Processing
                            recognizer?.let { runCatching { it.stopListening() } }
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoFlowsColors.accent)
                    ) {
                        Text(txt(R.string.voice_finish), fontWeight = FontWeight.SemiBold)
                    }
                    VoiceUiState.Processing -> Unit
                    is VoiceUiState.Failed -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = { close() },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoFlowsColors.textSecondary)
                        ) {
                            Text(txt(R.string.iptal))
                        }
                        Button(
                            onClick = { runFailAction(state.action) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoFlowsColors.accent,
                                contentColor = GoFlowsColors.onAccent
                            )
                        ) {
                            Text(
                                txt(
                                    when (state.action) {
                                        FailAction.RETRY -> R.string.tekrar_dene
                                        FailAction.REQUEST_PERMISSION -> R.string.izin_ver
                                        FailAction.OPEN_SETTINGS -> R.string.voice_open_settings
                                    }
                                ),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Ortadaki mikrofon: ses şiddetiyle büyüyen halkalar; işlenirken dönen gösterge, hatada kapalı mikrofon. */
@Composable
private fun VoiceMicButton(state: VoiceUiState, level: Float, onClick: () -> Unit) {
    val listening = state == VoiceUiState.Listening || state == VoiceUiState.Starting
    val failed = state is VoiceUiState.Failed
    val breathe by rememberInfiniteTransition(label = "micBreath").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "micBreathValue"
    )
    Box(modifier = Modifier.size(168.dp), contentAlignment = Alignment.Center) {
        if (listening) {
            // Dış halkalar: sessizken hafifçe nefes alır, konuşunca sesle büyür.
            val outer = 1f + 0.08f * breathe + 0.55f * level
            val inner = 1f + 0.04f * breathe + 0.30f * level
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .scale(outer)
                    .clip(CircleShape)
                    .background(GoFlowsColors.accent.copy(alpha = 0.12f))
            )
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .scale(inner)
                    .clip(CircleShape)
                    .background(GoFlowsColors.accent.copy(alpha = 0.22f))
            )
        }
        if (state == VoiceUiState.Processing) {
            CircularProgressIndicator(
                modifier = Modifier.size(104.dp),
                color = GoFlowsColors.accent,
                strokeWidth = 3.dp
            )
        }
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(
                    if (failed) {
                        Brush.linearGradient(listOf(GoFlowsColors.cardActive, GoFlowsColors.card))
                    } else {
                        Brush.linearGradient(listOf(GoFlowsColors.accent, lerp(GoFlowsColors.accent, GoFlowsColors.blue, 0.45f)))
                    }
                )
                .clickable(enabled = state != VoiceUiState.Processing, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (failed) Icons.Default.MicOff else Icons.Default.Mic,
                contentDescription = when {
                    listening -> txt(R.string.voice_finish)
                    // Hata ekranında mikrofon ana butonla aynı işi yapar; ekran okuyucu da onu söyler.
                    state is VoiceUiState.Failed -> txt(
                        when (state.action) {
                            FailAction.RETRY -> R.string.tekrar_dene
                            FailAction.REQUEST_PERMISSION -> R.string.izin_ver
                            FailAction.OPEN_SETTINGS -> R.string.voice_open_settings
                        }
                    )
                    else -> null
                },
                tint = if (failed) GoFlowsColors.textPrimary else GoFlowsColors.onAccent,
                modifier = Modifier.size(38.dp)
            )
        }
    }
}

/**
 * Üç katmanlı sinüs dalgası. Genlik ses şiddetiyle (0..1) büyür; uçlar sönümlenir.
 * Sessizken ince, yavaş bir dalga kalır; böylece ekran "dinliyor" görünür.
 */
@Composable
private fun VoiceWaveform(level: Float, active: Boolean, modifier: Modifier = Modifier) {
    val phase by rememberInfiniteTransition(label = "wavePhase").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "wavePhaseValue"
    )
    val layers = remember {
        // (frekans, faz hızı, genlik oranı, saydamlık, kalınlık dp)
        listOf(
            floatArrayOf(1.6f, 1.0f, 1.0f, 1.0f, 3f),
            floatArrayOf(2.3f, -1.4f, 0.7f, 0.55f, 2f),
            floatArrayOf(3.2f, 1.9f, 0.45f, 0.35f, 1.5f)
        )
    }
    // Tema değişebileceği için fırça önbelleğe alınmaz.
    val brush = Brush.horizontalGradient(listOf(GoFlowsColors.accent, GoFlowsColors.blue, GoFlowsColors.accent))
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        val baseAmp = size.height / 2f * 0.9f
        val idle = if (active) 0.06f else 0.02f
        val step = 4.dp.toPx()
        layers.forEach { layer ->
            val freq = layer[0]
            val speed = layer[1]
            val ampRatio = layer[2]
            val alpha = layer[3]
            val widthDp = layer[4]
            val amp = baseAmp * ampRatio * (idle + (1f - idle) * level)
            val path = Path()
            var x = 0f
            while (x <= size.width + step) {
                val t = (x / size.width) * 2f - 1f // -1..1
                // Uçlarda sönen zarf: ortada 1, kenarlarda 0.
                val envelope = (1f - t.pow(2)).pow(2)
                val y = midY + amp * envelope * sin(freq * PI.toFloat() * t * 2f + phase * speed)
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += step
            }
            drawPath(
                path = path,
                brush = brush,
                alpha = alpha,
                style = Stroke(width = widthDp.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        // Ortadaki ince taban çizgisi.
        drawLine(
            color = GoFlowsColors.textPrimary.copy(alpha = 0.06f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
    }
}
