package com.gokhan.goflows.ui.screen

import androidx.compose.ui.res.stringResource

import com.gokhan.goflows.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import com.gokhan.goflows.i18n.txt

// -----------------------------------------------------------------------------
// ÜST BAR
// -----------------------------------------------------------------------------
@Composable
internal fun AppLogoIcon(modifier: Modifier = Modifier, iconSize: androidx.compose.ui.unit.Dp = 36.dp) {
    Box(
        modifier = modifier
            .size(iconSize)
            .clip(RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_logo),
            contentDescription = txt(R.string.app_logo),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun GoFlowsTopBar(
    barColor: Color,
    showCardEditIcon: Boolean,
    onEditCardsClick: () -> Unit,
    profileName: String,
    profilePhotoPath: String? = null,
    onProfileClick: () -> Unit
) {
    Surface(color = barColor, shadowElevation = 4.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppLogoIcon(iconSize = 36.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.app_name), color = GoFlowsColors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showCardEditIcon) {
                    IconButton(onClick = onEditCardsClick) {
                        Icon(
                            Icons.Outlined.DashboardCustomize,
                            contentDescription = txt(R.string.kartlari_duzenle),
                            tint = GoFlowsColors.textSecondary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onProfileClick,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        // Profil resmi ayarları açar; ekran okuyucu bunu söyleyebilsin.
                        .semantics { contentDescription = txt(R.string.ayarlar) }
                ) {
                    ProfileAvatarImage(
                        photoPath = profilePhotoPath,
                        profileName = profileName,
                        size = 38.dp,
                        backgroundColor = GoFlowsColors.cardActive,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// ALT BAR VE ANİMASYONLU MERKEZ AI (+) BUTONU
// -----------------------------------------------------------------------------

@Composable
fun GoFlowsBottomBar(
    barColor: Color,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    onAiTap: () -> Unit,
    onAiLongPress: () -> Unit
) {
    Surface(color = barColor, shadowElevation = 8.dp) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(68.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BottomNavItem(txt(R.string.genel_bakis), NavGlyph.HOME, selectedIndex == 0) { onTabSelected(0) }
                Box(modifier = Modifier.offset(x = (-14).dp)) {
                    BottomNavItem(txt(R.string.islemler), NavGlyph.RECEIPT, selectedIndex == 1) { onTabSelected(1) }
                }
                Spacer(modifier = Modifier.width(72.dp))
                BottomNavItem(txt(R.string.butce), NavGlyph.WALLET, selectedIndex == 2) { onTabSelected(2) }
                BottomNavItem(txt(R.string.raporlar), NavGlyph.CHART, selectedIndex == 3) { onTabSelected(3) }
            }

            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .offset(y = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                // Gelir kısayolu yanlışlıkla tetiklenmesin diye uzun basma süresi iki katı.
                val baseViewConfig = LocalViewConfiguration.current
                val slowLongPress = remember(baseViewConfig) { SlowLongPressViewConfiguration(baseViewConfig) }
                CompositionLocalProvider(LocalViewConfiguration provides slowLongPress) {
                    CenterAiWavePlusButton(onTap = onAiTap, onLongPress = onAiLongPress)
                }
            }
        }
    }
}

/** Yapay zeka düğmesinde basılı tutma halkasının dolmaya başlamadan önce beklediği süre (iOS ile aynı). */
internal const val AI_HOLD_FILL_DELAY_MS = 300

/** Uzun basma süresini iki katına çıkaran ViewConfiguration sarmalayıcısı. */
internal class SlowLongPressViewConfiguration(
    private val base: ViewConfiguration
) : ViewConfiguration by base {
    override val longPressTimeoutMillis: Long
        get() = base.longPressTimeoutMillis * 2
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CenterAiWavePlusButton(
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "ai_wave_plus_transition")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_wave_phase"
    )
    val outerBreath by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_outer_breath"
    )
    val plusPulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_plus_pulse"
    )

    // Merkez simge döngüsü: artı (gelir/gider) -> fiş (OCR) -> mikrofon (ses)
    val reducedMotion = rememberReducedMotion()
    val glyphPhaseAnim by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = AI_GLYPH_COUNT.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_glyph_phase"
    )
    val glyphPhase = if (reducedMotion || isPressed) 0f else glyphPhaseAnim
    val ringSpinAnim by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_ring_spin"
    )
    val ringSpin = if (reducedMotion) 0f else ringSpinAnim

    // Basılı tutma halkası: kısa dokunuşta görünmesin diye 0,3 sn bekler, sonra uzun basma süresinin
    // kalanında dolar; dolduğu an gelir kısayolu tetiklenir (bitiş anı değişmez).
    val longPressMs = LocalViewConfiguration.current.longPressTimeoutMillis.toInt()
    val holdDelayMs = AI_HOLD_FILL_DELAY_MS.coerceAtMost(longPressMs / 2)
    val holdFillMs = (longPressMs - holdDelayMs).coerceAtLeast(1)
    val holdProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = if (isPressed) {
            tween(durationMillis = holdFillMs, delayMillis = holdDelayMs, easing = LinearEasing)
        } else {
            snap()
        },
        label = "ai_hold_progress"
    )
    val holdDone = isPressed && holdProgress >= 0.999f
    // Gelir büyümesi: basılıyken doğrudan bar ilerlemesini (holdProgress) kullanır, böylece
    // bar ile birebir senkron olur; bırakınca bu değer yumuşakça eski boyuta döner.
    val incomeGrow by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = if (isPressed) {
            tween(durationMillis = holdFillMs, delayMillis = holdDelayMs, easing = LinearEasing)
        } else {
            tween(durationMillis = 320, easing = FastOutSlowInEasing)
        },
        label = "ai_income_grow"
    )

    // Durum renkleri: dokununca (gider) yumuşakça kırmızıya, halka dolunca (gelir) yeşile döner.
    val scope = rememberCoroutineScope()
    val redAmount = remember { Animatable(0f) }
    val greenAmount by animateFloatAsState(
        targetValue = if (holdDone) 1f else 0f,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "ai_income_green"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else outerBreath,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ai_plus_press_scale"
    )

    val midEmerald = GoFlowsColors.green
    // Yapay zeka renkleri: mavi -> yeşil -> sarı -> kırmızı geçişi, dinlenme halinde halkada döner.
    val tintTarget = if (greenAmount >= redAmount.value) GoFlowsColors.green else GoFlowsColors.red
    val tintAmount = maxOf(greenAmount, redAmount.value)
    val palette = AiGradientColors.map { lerp(it, tintTarget, tintAmount) }
    val accent = lerp(AiAccentColor, tintTarget, tintAmount)
    val deepSphere = Color(0xFF0F1B3D)

    Box(
        modifier = Modifier
            .size(90.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                clip = false
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = txt(R.string.hizli_islem_ekle),
                onLongClickLabel = txt(R.string.gelir_ekle),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        // Önce kırmızıya yumuşak geçiş, sonra menü; ardından yapay zeka renklerine dönüş.
                        redAmount.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
                        onTap()
                        delay(450)
                        redAmount.animateTo(0f, tween(durationMillis = 500, easing = FastOutSlowInEasing))
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension * 0.41f
            val innerSphereRadius = size.minDimension * 0.255f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette[0].copy(alpha = 0.28f),
                        palette[2].copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius * 1.26f
                ),
                radius = outerRadius * 1.26f,
                center = center
            )

            drawCircle(
                color = accent.copy(alpha = 0.34f),
                radius = outerRadius + 2.5.dp.toPx(),
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            rotate(degrees = ringSpin, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(palette, center),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = 2.6.dp.toPx())
                )
            }

            if (holdProgress > 0f) {
                val r = outerRadius + 5.dp.toPx()
                drawArc(
                    color = lerp(Color.White, GoFlowsColors.green, greenAmount),
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            val waveReach = outerRadius * 0.96f
            val waveStart = innerSphereRadius * 0.72f
            val waveAmpBase = 4.6.dp.toPx()
            val waveBrush = Brush.horizontalGradient(
                palette,
                startX = center.x - outerRadius,
                endX = center.x + outerRadius
            )

            for (side in listOf(-1f, 1f)) {
                val steps = 30
                for (i in 0 until steps) {
                    val t0 = i.toFloat() / steps
                    val t1 = (i + 1).toFloat() / steps
                    val r0 = waveStart + (waveReach - waveStart) * t0
                    val r1 = waveStart + (waveReach - waveStart) * t1

                    val envelope0 = sin(t0 * PI).toFloat().coerceAtLeast(0.15f)
                    val envelope1 = sin(t1 * PI).toFloat().coerceAtLeast(0.15f)

                    val y0 = center.y + sin(t0 * 11f + wavePhase * side) * waveAmpBase * envelope0
                    val y1 = center.y + sin(t1 * 11f + wavePhase * side) * waveAmpBase * envelope1

                    val x0 = center.x + side * r0
                    val x1 = center.x + side * r1

                    drawLine(
                        brush = waveBrush,
                        start = Offset(x0, y0),
                        end = Offset(x1, y1),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        alpha = (0.35f + 0.55f * envelope0).coerceIn(0f, 1f)
                    )
                }
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette[0].copy(alpha = 0.55f),
                        deepSphere.copy(alpha = 0.92f),
                        Color(0xFF0A1128).copy(alpha = 0.96f)
                    ),
                    center = Offset(
                        center.x - innerSphereRadius * 0.25f,
                        center.y - innerSphereRadius * 0.25f
                    ),
                    radius = innerSphereRadius * 1.15f
                ),
                radius = innerSphereRadius,
                center = center
            )

            for (ringIdx in 1..3) {
                val frac = ringIdx / 3.5f
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f * frac),
                    radius = innerSphereRadius * frac,
                    center = center,
                    style = Stroke(width = 0.9.dp.toPx())
                )
            }

            rotate(degrees = -ringSpin, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(palette, center),
                    radius = innerSphereRadius,
                    center = center,
                    alpha = 0.8f,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }

            drawAiGlyphs(
                center = center,
                unit = innerSphereRadius,
                phase = glyphPhase,
                pulse = plusPulse,
                accent = accent,
                animated = !reducedMotion,
                // Basılı tutarken simge kademeli büyür (gelir), dokununca küçülür (gider).
                glyphScale = 1f + 0.15f * (if (isPressed) holdProgress else incomeGrow) - 0.25f * redAmount.value
            )
        }

        // Halka dolunca beliren "Gelir" çipi: bırakınca gelir ekranının açılacağını söyler.
        val chipAlpha by animateFloatAsState(
            targetValue = if (holdDone) 1f else 0f,
            animationSpec = tween(durationMillis = 150),
            label = "ai_income_chip_alpha"
        )
        if (chipAlpha > 0f) {
            Text(
                text = txt(R.string.gelir),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        alpha = chipAlpha
                        val s = 0.8f + 0.2f * chipAlpha
                        scaleX = s
                        scaleY = s
                    }
                    .clip(RoundedCornerShape(50))
                    .background(midEmerald)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
internal fun BottomNavItem(label: String, glyph: NavGlyph, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) GoFlowsColors.accent else GoFlowsColors.textSecondary
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            // Sekme rolü ve seçili durumu ekran okuyucuya da bildirilir.
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NavGlyphIcon(glyph = glyph, tint = tint, selected = selected)
        Spacer(Modifier.height(2.dp))
        // Uzun çeviriler (ör. Almanca) ve büyük yazı tipinde etiket tek satırda kalır.
        Text(
            label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// =============================================================================
// SEKME 3: RAPORLAR & ANALİZ EKRANI
// =============================================================================

@Composable
internal fun AiInputHubOverlay(
    isProcessingGallery: Boolean,
    onDismiss: () -> Unit,
    onReceiptScan: () -> Unit,
    onGallerySelect: () -> Unit,
    onVoiceInput: () -> Unit,
    onManualEntry: () -> Unit,
    onIncomeEntry: () -> Unit
) {
    // Fotoğraf okunurken geri tuşu yutulur: işleyici kapalı kalınca ana ekranınki de kapalı olduğu için
    // sistem uygulamadan çıkıyordu (Android 11 ve altında okuma yarıda kalıyordu).
    BackHandler {
        if (!isProcessingGallery) onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(950f)
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(enabled = !isProcessingGallery) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = GoFlowsColors.card,
            contentColor = GoFlowsColors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(GoFlowsColors.textSecondary.copy(alpha = 0.4f))
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = txt(R.string.hizli_islem_ekle),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(Modifier.height(20.dp))

                if (isProcessingGallery) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = GoFlowsColors.accent)
                        Text(
                            text = txt(R.string.fis_analiz_ediliyor),
                            color = GoFlowsColors.textPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Akıllı giriş yolları: fiş, galeri, ses
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AiHubOptionCard(
                                title = txt(R.string.fis_tara),
                                icon = Icons.Default.DocumentScanner,
                                modifier = Modifier.weight(1f),
                                onClick = onReceiptScan
                            )
                            AiHubOptionCard(
                                title = txt(R.string.galeriden_sec),
                                icon = Icons.Default.PhotoLibrary,
                                modifier = Modifier.weight(1f),
                                onClick = onGallerySelect
                            )
                            AiHubOptionCard(
                                title = txt(R.string.sesle_yaz),
                                icon = Icons.Default.Mic,
                                modifier = Modifier.weight(1f),
                                onClick = onVoiceInput
                            )
                        }
                        // Elle giriş: gider ve gelir yan yana, ikisi de görünür
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AiHubOptionCard(
                                title = txt(R.string.gider_ekle),
                                icon = Icons.AutoMirrored.Filled.TrendingDown,
                                tint = GoFlowsColors.red,
                                modifier = Modifier.weight(1f),
                                onClick = onManualEntry
                            )
                            AiHubOptionCard(
                                title = txt(R.string.gelir_ekle),
                                icon = Icons.AutoMirrored.Filled.TrendingUp,
                                tint = GoFlowsColors.green,
                                modifier = Modifier.weight(1f),
                                onClick = onIncomeEntry
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
internal fun AiHubOptionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = GoFlowsColors.accent,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(90.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = GoFlowsColors.cardActive,
        contentColor = GoFlowsColors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}
