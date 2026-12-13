package com.gokhan.goflows.ui.screen

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// Alt çubuktaki merkez AI butonunun içindeki animasyonlu simge.
// Üç eylem sırayla belirir: gelir/gider (+), fiş tarama (OCR) ve sesle giriş (mikrofon).
// Üstte, AI'yı simgeleyen küçük bir parıltı (sparkle) sürekli yanıp söner.

/** Sistem animasyon ölçeği 0 ise (hareketi azalt / animasyonları kapat) true döner. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Döngüdeki simge sayısı: 0 = artı, 1 = fiş, 2 = mikrofon. */
const val AI_GLYPH_COUNT = 3

private val GlyphColor = Color(0xFFF4F7FF)

/** Yapay zeka butonunun renk geçişi (mavi, yeşil, sarı, kırmızı; halka için başa dönüyor). */
val AiGradientColors = listOf(
    Color(0xFF3B82F6),
    Color(0xFF22C55E),
    Color(0xFFFACC15),
    Color(0xFFEF4444),
    Color(0xFF8B5CF6),
    Color(0xFF3B82F6)
)

/** Tarama çizgisi, ses dalgaları ve parıltılar için açık yapay zeka mavisi. */
val AiAccentColor = Color(0xFF9CC3FF)

/**
 * @param unit küre yarıçapı (simge boyutu buna göre ölçeklenir)
 * @param phase 0..[AI_GLYPH_COUNT] arası döngü fazı; her simge bir birim süre görünür
 * @param pulse artı simgesinin nefes alma ölçeği
 */
fun DrawScope.drawAiGlyphs(
    center: Offset,
    unit: Float,
    phase: Float,
    pulse: Float,
    accent: Color,
    animated: Boolean = true,
    glyphScale: Float = 1f
) {
    for (i in 0 until AI_GLYPH_COUNT) {
        // x: simgenin yuva merkezine işaretli uzaklık (-1.5..1.5)
        var x = (phase - i + AI_GLYPH_COUNT * 1.5f) % AI_GLYPH_COUNT - AI_GLYPH_COUNT / 2f
        if (x < -1.5f) x += AI_GLYPH_COUNT
        val alpha = ((0.68f - abs(x)) / 0.18f).coerceIn(0f, 1f)
        if (alpha <= 0f) continue
        val progress = (x + 0.5f).coerceIn(0f, 1f)
        val s = (0.7f + 0.3f * alpha) * glyphScale
        translate(center.x, center.y) {
            scale(s, s, pivot = Offset.Zero) {
                when (i) {
                    0 -> drawPlusGlyph(unit, pulse, alpha)
                    1 -> drawReceiptGlyph(unit, progress, alpha, accent, animated)
                    else -> drawMicGlyph(unit, progress, alpha, accent, animated)
                }
            }
        }
    }
    // AI parıltısı: kürenin sağ üstünde yanıp söner
    val twinkle = if (animated) 0.65f + 0.35f * sin(phase * 2f * PI.toFloat()) else 0.85f
    translate(center.x + unit * 0.78f, center.y - unit * 0.78f) {
        drawSparkle(unit * 0.3f * twinkle, accent, 0.55f + 0.45f * twinkle)
    }
    translate(center.x - unit * 0.74f, center.y + unit * 0.72f) {
        val t2 = if (animated) 0.65f + 0.35f * sin(phase * 2f * PI.toFloat() + PI.toFloat()) else 0.7f
        drawSparkle(unit * 0.16f * t2, accent, 0.4f + 0.4f * t2)
    }
}

private fun DrawScope.drawPlusGlyph(unit: Float, pulse: Float, alpha: Float) {
    val half = unit * 0.46f * pulse
    val thick = (unit * 0.26f).coerceAtLeast(4f * density)
    val corner = CornerRadius(thick / 2f, thick / 2f)
    drawRoundRect(GlyphColor, Offset(-half, -thick / 2f), Size(half * 2f, thick), corner, alpha = alpha)
    drawRoundRect(GlyphColor, Offset(-thick / 2f, -half), Size(thick, half * 2f), corner, alpha = alpha)
}

private fun DrawScope.drawReceiptGlyph(unit: Float, progress: Float, alpha: Float, accent: Color, animated: Boolean) {
    val w = unit * 0.34f
    val h = unit * 0.5f
    val teeth = 4
    val path = Path().apply {
        moveTo(-w, -h)
        lineTo(w, -h)
        lineTo(w, h)
        val step = 2f * w / teeth
        for (k in 0 until teeth) {
            val xr = w - step * k
            lineTo(xr - step / 2f, h - unit * 0.1f)
            lineTo(xr - step, h)
        }
        close()
    }
    drawPath(path, GlyphColor, alpha = alpha)
    // metin satırları
    val line = Color(0xFF0F1B3D)
    for (k in 0..2) {
        val y = -h + unit * 0.2f + k * unit * 0.17f
        val len = if (k == 2) w * 0.9f else w * 1.35f
        drawLine(line, Offset(-w * 0.62f, y), Offset(-w * 0.62f + len, y), strokeWidth = unit * 0.06f, cap = StrokeCap.Round, alpha = alpha * 0.8f)
    }
    // tarama çizgisi: fişin üstünden altına iner
    val scanY = if (animated) -h + 2f * h * progress else 0f
    clipRect(-w - unit * 0.2f, -h - unit * 0.1f, w + unit * 0.2f, h + unit * 0.1f) {
        drawLine(accent, Offset(-w - unit * 0.14f, scanY), Offset(w + unit * 0.14f, scanY), strokeWidth = unit * 0.075f, cap = StrokeCap.Round, alpha = alpha)
        drawLine(accent, Offset(-w - unit * 0.14f, scanY), Offset(w + unit * 0.14f, scanY), strokeWidth = unit * 0.2f, cap = StrokeCap.Round, alpha = alpha * 0.25f)
    }
}

private fun DrawScope.drawMicGlyph(unit: Float, progress: Float, alpha: Float, accent: Color, animated: Boolean) {
    val capW = unit * 0.2f
    val capTop = -unit * 0.5f
    val capH = unit * 0.62f
    drawRoundRect(GlyphColor, Offset(-capW, capTop), Size(capW * 2f, capH), CornerRadius(capW, capW), alpha = alpha)
    val arcR = unit * 0.36f
    val stroke = Stroke(width = unit * 0.075f, cap = StrokeCap.Round)
    drawArc(GlyphColor, 0f, 180f, false, Offset(-arcR, capTop + capH - arcR - unit * 0.02f), Size(arcR * 2f, arcR * 2f), alpha = alpha, style = stroke)
    val stemTop = capTop + capH + arcR - unit * 0.02f
    drawLine(GlyphColor, Offset(0f, stemTop), Offset(0f, stemTop + unit * 0.1f), strokeWidth = unit * 0.075f, cap = StrokeCap.Round, alpha = alpha)
    drawLine(GlyphColor, Offset(-unit * 0.18f, stemTop + unit * 0.1f), Offset(unit * 0.18f, stemTop + unit * 0.1f), strokeWidth = unit * 0.075f, cap = StrokeCap.Round, alpha = alpha)
    // ses dalgaları: iki yanda dışa doğru yayılıp sönen yaylar
    if (animated) {
        for (k in 0..1) {
            val t = (progress * 2.2f + k * 0.5f) % 1f
            val r = unit * (0.5f + 0.3f * t)
            val a = alpha * (1f - t) * 0.9f
            val waveStroke = Stroke(width = unit * 0.06f, cap = StrokeCap.Round)
            drawArc(accent, -35f, 70f, false, Offset(-r, -r + capTop + capH / 2f), Size(r * 2f, r * 2f), alpha = a, style = waveStroke)
            drawArc(accent, 145f, 70f, false, Offset(-r, -r + capTop + capH / 2f), Size(r * 2f, r * 2f), alpha = a, style = waveStroke)
        }
    }
}

private fun DrawScope.drawSparkle(r: Float, color: Color, alpha: Float) {
    if (r <= 0f) return
    val c = r * 0.14f
    val path = Path().apply {
        moveTo(0f, -r)
        quadraticTo(c, -c, r, 0f)
        quadraticTo(c, c, 0f, r)
        quadraticTo(-c, c, -r, 0f)
        quadraticTo(-c, -c, 0f, -r)
        close()
    }
    drawPath(path, color, alpha = alpha.coerceIn(0f, 1f))
}
