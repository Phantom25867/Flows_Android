package com.gokhan.goflows.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color

/**
 * Seçili temadan Material 3 renk şeması üretir. Ekranlar GoFlowsColors'ı kullanır; MaterialTheme
 * da aynı renklerden beslenir, böylece varsayılan M3 bileşenleri (buton, diyalog, anahtar vb.)
 * sistem temasından veya mor varsayılanlardan etkilenmez.
 */
private fun ThemePalette.toColorScheme(): ColorScheme {
    val onInfo = if (isLight) Color.White else Color.Black
    return if (isLight) {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = cardActive,
            onPrimaryContainer = textPrimary,
            secondary = info,
            onSecondary = onInfo,
            tertiary = warning,
            onTertiary = Color.White,
            error = expense,
            onError = Color.White,
            background = background,
            onBackground = textPrimary,
            surface = card,
            onSurface = textPrimary,
            surfaceVariant = surface,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = card,
            surfaceContainerLow = card,
            surfaceContainer = card,
            surfaceContainerHigh = card,
            surfaceContainerHighest = cardActive,
            inverseSurface = textPrimary,
            inverseOnSurface = background,
            outline = textSecondary,
            outlineVariant = divider
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = cardActive,
            onPrimaryContainer = textPrimary,
            secondary = info,
            onSecondary = onInfo,
            tertiary = warning,
            onTertiary = Color.Black,
            error = expense,
            onError = Color.White,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = card,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = background,
            surfaceContainerLow = surface,
            surfaceContainer = card,
            surfaceContainerHigh = cardActive,
            surfaceContainerHighest = cardActive,
            inverseSurface = textPrimary,
            inverseOnSurface = background,
            outline = textSecondary,
            outlineVariant = divider
        )
    }
}

@Composable
fun GoFlowsTheme(
    content: @Composable () -> Unit
) {
    // "Sistem" modunun izlediği değer; sistem teması değişince ThemeState.palette de değişir.
    // İlk değer MainActivity'de çizimden önce verilir, burada yalnızca sonraki değişiklikler izlenir.
    val systemDark = isSystemInDarkTheme()
    SideEffect { ThemeState.systemDark = systemDark }
    MaterialTheme(
        colorScheme = ThemeState.palette.toColorScheme(),
        typography = Typography,
        content = content
    )
}
