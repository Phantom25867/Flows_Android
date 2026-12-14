package com.gokhan.goflows.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.gokhan.goflows.ui.screen.GoFlowsColors

// Uygulama bilinçli olarak yalnızca koyu temayla tasarlandı: ekranlar GoFlowsColors'ı kullanır.
// MaterialTheme da aynı renklerden beslenir; böylece varsayılan M3 bileşenleri
// (buton, diyalog, anahtar vb.) sistem temasından veya mor varsayılanlardan etkilenmez.
private val GoFlowsColorScheme = darkColorScheme(
    primary = GoFlowsColors.green,
    onPrimary = Color.White,
    secondary = GoFlowsColors.blue,
    onSecondary = Color.Black,
    tertiary = GoFlowsColors.orange,
    onTertiary = Color.Black,
    error = GoFlowsColors.red,
    onError = Color.White,
    background = GoFlowsColors.background,
    onBackground = Color.White,
    surface = GoFlowsColors.surface,
    onSurface = Color.White,
    surfaceVariant = GoFlowsColors.card,
    onSurfaceVariant = GoFlowsColors.textSecondary,
    surfaceContainer = GoFlowsColors.card,
    surfaceContainerHigh = GoFlowsColors.cardActive,
    outline = GoFlowsColors.textSecondary,
    outlineVariant = GoFlowsColors.divider
)

@Composable
fun GoFlowsTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = GoFlowsColorScheme,
        typography = Typography,
        content = content
    )
}
