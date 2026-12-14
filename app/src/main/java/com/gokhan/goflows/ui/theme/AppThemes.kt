package com.gokhan.goflows.ui.theme

import android.content.Context
import androidx.core.content.edit
import androidx.annotation.StringRes
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.gokhan.goflows.R

/** Görünüm modu: sistemi izle, her zaman açık ya da her zaman koyu. */
enum class ThemeMode(@StringRes val labelRes: Int) {
    SYSTEM(R.string.tema_modu_sistem),
    LIGHT(R.string.tema_modu_acik),
    DARK(R.string.tema_modu_koyu);

    companion object {
        fun fromName(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/**
 * Bir temanın tek moddaki (açık ya da koyu) bütün renkleri. Ekranlar bunlara doğrudan değil,
 * [com.gokhan.goflows.ui.screen.GoFlowsColors] üzerinden erişir.
 *
 * - background: ekran zemini; surface: kart içindeki alanlar (giriş kutuları, ikon zeminleri)
 * - card / cardActive: kartlar ve seçili kart; divider: çizgiler ve ince kenarlıklar
 * - accent / onAccent: marka (vurgu) rengi ve üstündeki yazı; butonlar, anahtarlar, seçimler
 * - income / expense / warning / info: anlamı olan renkler; temadan bağımsız olarak gelir hep
 *   yeşil, gider hep kırmızıdır (yalnızca açık modda okunurluk için koyulaşır).
 */
data class ThemePalette(
    val isLight: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardActive: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val income: Color,
    val expense: Color,
    val warning: Color,
    val info: Color
)

private val DarkIncome = Color(0xFF10B981)
private val DarkExpense = Color(0xFFEF4444)
private val DarkWarning = Color(0xFFF59E0B)
private val DarkInfo = Color(0xFF38BDF8)
private val LightIncome = Color(0xFF059669)
private val LightExpense = Color(0xFFDC2626)
private val LightWarning = Color(0xFFD97706)
private val LightInfo = Color(0xFF0284C7)

/** Temanın tonuna hafifçe boyanmış koyu nötrler (ton açısı ve doygunluk temaya göre). */
private fun darkPalette(hue: Float, sat: Float, accent: Color, onAccent: Color = Color.White) = ThemePalette(
    isLight = false,
    background = Color.hsl(hue, sat, 0.070f),
    surface = Color.hsl(hue, sat, 0.105f),
    card = Color.hsl(hue, sat, 0.125f),
    cardActive = Color.hsl(hue, (sat * 1.1f).coerceAtMost(1f), 0.200f),
    divider = Color.hsl(hue, sat, 0.185f),
    textPrimary = Color.hsl(hue, (sat * 0.6f).coerceAtMost(1f), 0.970f),
    textSecondary = Color.hsl(hue, (sat * 0.8f).coerceAtMost(1f), 0.650f),
    accent = accent,
    onAccent = onAccent,
    income = DarkIncome,
    expense = DarkExpense,
    warning = DarkWarning,
    info = DarkInfo
)

/** Açık mod: beyaz kartlar, temanın tonunda çok hafif gri zemin, koyu ve okunaklı yazı. */
private fun lightPalette(hue: Float, sat: Float, accent: Color, onAccent: Color = Color.White) = ThemePalette(
    isLight = true,
    background = Color.hsl(hue, sat, 0.965f),
    surface = Color.hsl(hue, sat, 0.940f),
    card = Color.White,
    cardActive = Color.hsl(hue, (sat * 1.4f).coerceAtMost(1f), 0.905f),
    divider = Color.hsl(hue, sat, 0.880f),
    textPrimary = Color.hsl(hue, (sat * 1.2f).coerceAtMost(1f), 0.110f),
    textSecondary = Color.hsl(hue, (sat * 0.7f).coerceAtMost(1f), 0.400f),
    accent = accent,
    onAccent = onAccent,
    income = LightIncome,
    expense = LightExpense,
    warning = LightWarning,
    info = LightInfo
)

/** Uygulamanın 10 renk teması; her birinin açık ve koyu sürümü vardır. */
enum class AppTheme(@StringRes val labelRes: Int, val dark: ThemePalette, val light: ThemePalette) {
    /** Varsayılan; koyu sürümü uygulamanın ilk tasarımıyla birebir aynıdır. */
    EMERALD(
        R.string.tema_zumrut,
        dark = ThemePalette(
            isLight = false,
            background = Color(0xFF0E1216),
            surface = Color(0xFF151B22),
            card = Color(0xFF182028),
            cardActive = Color(0xFF253341),
            divider = Color(0xFF24303C),
            textPrimary = Color.White,
            textSecondary = Color(0xFF94A3B8),
            accent = Color(0xFF10B981),
            onAccent = Color.White,
            income = DarkIncome,
            expense = DarkExpense,
            warning = DarkWarning,
            info = DarkInfo
        ),
        light = lightPalette(210f, 0.22f, Color(0xFF059669))
    ),
    OCEAN(
        R.string.tema_okyanus,
        dark = darkPalette(192f, 0.26f, Color(0xFF14B8A6)),
        light = lightPalette(192f, 0.24f, Color(0xFF0D9488))
    ),
    SAPPHIRE(
        R.string.tema_safir,
        dark = darkPalette(220f, 0.30f, Color(0xFF3B82F6)),
        light = lightPalette(220f, 0.28f, Color(0xFF2563EB))
    ),
    INDIGO(
        R.string.tema_civit,
        dark = darkPalette(235f, 0.26f, Color(0xFF818CF8)),
        light = lightPalette(235f, 0.26f, Color(0xFF4F46E5))
    ),
    AMETHYST(
        R.string.tema_ametist,
        dark = darkPalette(262f, 0.22f, Color(0xFFA78BFA)),
        light = lightPalette(262f, 0.22f, Color(0xFF7C3AED))
    ),
    ORCHID(
        R.string.tema_orkide,
        dark = darkPalette(322f, 0.18f, Color(0xFFEC4899)),
        light = lightPalette(322f, 0.20f, Color(0xFFDB2777))
    ),
    AMBER(
        R.string.tema_kehribar,
        // Parlak kehribar üstünde beyaz yazı okunmaz; koyu modda vurgu üstü yazı koyudur.
        dark = darkPalette(38f, 0.14f, Color(0xFFF5B014), onAccent = Color(0xFF1C1300)),
        light = lightPalette(38f, 0.18f, Color(0xFFB45309))
    ),
    COPPER(
        R.string.tema_bakir,
        dark = darkPalette(18f, 0.14f, Color(0xFFF97316)),
        light = lightPalette(18f, 0.18f, Color(0xFFC2410C))
    ),
    /** Renksiz, sade görünüm: vurgu koyu modda açık gri, açık modda antrasit. */
    GRAPHITE(
        R.string.tema_grafit,
        dark = darkPalette(220f, 0.07f, Color(0xFFE2E8F0), onAccent = Color(0xFF0F172A)),
        light = lightPalette(220f, 0.08f, Color(0xFF1E293B))
    ),
    /** OLED ekranlar için tam siyah; açık sürümü saf beyaz, yüksek kontrastlı. */
    MIDNIGHT(
        R.string.tema_gece,
        dark = ThemePalette(
            isLight = false,
            background = Color.Black,
            surface = Color(0xFF0B0B0C),
            card = Color(0xFF111113),
            cardActive = Color(0xFF222226),
            divider = Color(0xFF1E1E22),
            textPrimary = Color.White,
            textSecondary = Color(0xFF9CA3AF),
            accent = Color(0xFF38BDF8),
            onAccent = Color(0xFF00121C),
            income = DarkIncome,
            expense = DarkExpense,
            warning = DarkWarning,
            info = Color(0xFF7DD3FC)
        ),
        light = ThemePalette(
            isLight = true,
            background = Color.White,
            surface = Color(0xFFF3F4F6),
            card = Color.White,
            cardActive = Color(0xFFE5E7EB),
            divider = Color(0xFFE5E7EB),
            textPrimary = Color(0xFF030712),
            textSecondary = Color(0xFF4B5563),
            accent = Color(0xFF0284C7),
            onAccent = Color.White,
            income = LightIncome,
            expense = LightExpense,
            warning = LightWarning,
            info = Color(0xFF0369A1)
        )
    );

    fun palette(dark: Boolean): ThemePalette = if (dark) this.dark else light

    companion object {
        fun fromName(name: String?): AppTheme = entries.firstOrNull { it.name == name } ?: EMERALD
    }
}

/**
 * Seçili tema ve mod; Compose durumu olduğu için değişince bütün ekranlar yeniden çizilir.
 * Cihaz genelinde "goflows_device" tercihlerinde tutulur: açılışta eşzamanlı okunur, böylece
 * ilk karede yanlış tema görünmez.
 */
object ThemeState {
    private const val PREFS = "goflows_device"
    private const val KEY_MODE = "theme_mode"
    private const val KEY_THEME = "app_theme"

    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set
    var theme by mutableStateOf(AppTheme.EMERALD)
        private set

    /** Sistemin koyu modda olup olmadığı; GoFlowsTheme her kompozisyonda günceller. */
    var systemDark by mutableStateOf(true)

    /** Seçili moda göre şu an koyu renklerin kullanılıp kullanılmadığı. */
    val isDark: Boolean
        get() = when (mode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

    private val paletteState = derivedStateOf { theme.palette(isDark) }

    /** Etkin renkler. */
    val palette: ThemePalette get() = paletteState.value

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = ThemeMode.fromName(prefs.getString(KEY_MODE, null))
        theme = AppTheme.fromName(prefs.getString(KEY_THEME, null))
    }

    fun setMode(context: Context, value: ThemeMode) {
        mode = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_MODE, value.name) }
    }

    fun setTheme(context: Context, value: AppTheme) {
        theme = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_THEME, value.name) }
    }
}
