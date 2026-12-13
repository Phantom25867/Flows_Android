package com.gokhan.goflows.ui.screen

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Alt çubuktaki dört sekme ikonu (Genel Bakış, İşlemler, Bütçe, Raporlar).
// Hepsi 24 birimlik bir tuvalde çizilir; seçili olunca dolgu ile hafifçe büyür (yay animasyonu).

enum class NavGlyph { HOME, RECEIPT, WALLET, CHART }

@Composable
fun NavGlyphIcon(
    glyph: NavGlyph,
    tint: Color,
    selected: Boolean,
    size: Dp = 22.dp
) {
    val pop by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "nav_glyph_pop"
    )
    Canvas(modifier = Modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale24(k, pop) {
            when (glyph) {
                NavGlyph.HOME -> drawHome(tint, selected)
                NavGlyph.RECEIPT -> drawReceipt(tint, selected)
                NavGlyph.WALLET -> drawWallet(tint, selected)
                NavGlyph.CHART -> drawChart(tint, selected)
            }
        }
    }
}

private inline fun DrawScope.scale24(k: Float, pop: Float, block: DrawScope.() -> Unit) {
    // 24 birimlik koordinatı piksele çevirir; pop, merkez (12,12) etrafında büyütür.
    val c = 12f * k
    translate(c, c) {
        scale(k * pop, k * pop, pivot = Offset.Zero) {
            translate(-12f, -12f) { block() }
        }
    }
}

private val StrokeW = 2f
private fun strokeStyle() = Stroke(width = StrokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawHome(tint: Color, filled: Boolean) {
    val p = Path().apply {
        moveTo(3f, 10.5f); lineTo(12f, 3f); lineTo(21f, 10.5f)
        lineTo(21f, 20f); quadraticTo(21f, 21f, 20f, 21f)
        lineTo(15f, 21f); lineTo(15f, 14f); lineTo(9f, 14f); lineTo(9f, 21f)
        lineTo(4f, 21f); quadraticTo(3f, 21f, 3f, 20f); close()
    }
    if (filled) drawPath(p, tint)
    drawPath(p, tint, style = strokeStyle())
}

private fun DrawScope.drawReceipt(tint: Color, filled: Boolean) {
    val p = Path().apply {
        moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f)
        lineTo(16.5f, 19.5f); lineTo(14f, 21f); lineTo(12f, 19.5f)
        lineTo(10f, 21f); lineTo(7.5f, 19.5f); lineTo(5f, 21f); close()
    }
    if (filled) drawPath(p, tint.copy(alpha = 0.25f))
    drawPath(p, tint, style = strokeStyle())
    drawLine(tint, Offset(9f, 8f), Offset(15f, 8f), strokeWidth = StrokeW, cap = StrokeCap.Round)
    drawLine(tint, Offset(9f, 12f), Offset(15f, 12f), strokeWidth = StrokeW, cap = StrokeCap.Round)
    drawLine(tint, Offset(9f, 16f), Offset(12.5f, 16f), strokeWidth = StrokeW, cap = StrokeCap.Round)
}

private fun DrawScope.drawWallet(tint: Color, filled: Boolean) {
    val body = Path().apply {
        addRoundRect(RoundRect(3f, 6f, 21f, 20f, CornerRadius(3f, 3f)))
    }
    if (filled) drawPath(body, tint.copy(alpha = 0.25f))
    drawPath(body, tint, style = strokeStyle())
    drawLine(tint, Offset(3f, 10f), Offset(21f, 10f), strokeWidth = StrokeW, cap = StrokeCap.Round)
    drawCircle(tint, radius = if (filled) 1.8f else 1.4f, center = Offset(17f, 15f))
}

private fun DrawScope.drawChart(tint: Color, filled: Boolean) {
    val bars = listOf(Triple(4f, 12f, 8f), Triple(10.5f, 7f, 13f), Triple(17f, 4f, 16f))
    for ((x, top, bottom) in bars) {
        val rect = Size(3f, bottom - top + 1f)
        if (filled) {
            drawRoundRect(tint, Offset(x, top), rect, CornerRadius(1f, 1f))
        } else {
            drawRoundRect(tint, Offset(x, top), rect, CornerRadius(1f, 1f), style = strokeStyle())
        }
    }
}
