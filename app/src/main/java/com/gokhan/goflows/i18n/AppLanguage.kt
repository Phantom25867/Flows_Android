package com.gokhan.goflows.i18n

import android.annotation.SuppressLint
import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.core.content.edit
import java.util.Locale

/**
 * Uygulamanın desteklediği arayüz dilleri. [tag] boşsa cihaz dili kullanılır;
 * cihaz dili desteklenmiyorsa Android varsayılan (İngilizce) kaynaklara düşer.
 *
 * Dil yalnızca metinleri belirler; para birimi ve sayı biçimi Ülke ayarından gelir.
 */
enum class AppLanguage(val tag: String, val nativeName: String) {
    SYSTEM("", ""),
    ENGLISH("en", "English"),
    TURKISH("tr", "Türkçe"),
    GERMAN("de", "Deutsch"),
    FRENCH("fr", "Français"),
    SPANISH("es", "Español"),
    PORTUGUESE("pt-BR", "Português (Brasil)"),
    ITALIAN("it", "Italiano"),
    POLISH("pl", "Polski"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
    CHINESE_SIMPLIFIED("zh-Hans", "简体中文"),
    CHINESE_TRADITIONAL("zh-Hant", "繁體中文"),
    DUTCH("nl", "Nederlands");

    companion object {
        private const val PREFS = "goflows_device"
        private const val KEY_TAG = "app_language_tag"

        fun fromTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return SYSTEM
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) }?.let { return it }
            val locale = Locale.forLanguageTag(tag)
            // Çince yazı sistemine göre ayrılır: zh-TW/zh-HK/zh-MO ve zh-Hant geleneksel, diğerleri basitleştirilmiş.
            if (locale.language == "zh") return if (isTraditionalChinese(locale)) CHINESE_TRADITIONAL else CHINESE_SIMPLIFIED
            val language = locale.language
            return entries.firstOrNull { it != SYSTEM && Locale.forLanguageTag(it.tag).language == language } ?: SYSTEM
        }

        private val TRADITIONAL_CHINESE_REGIONS = setOf("TW", "HK", "MO")

        /** Çince yerel ayar geleneksel karakterli mi (açık yazı sistemi, yoksa bölge)? */
        fun isTraditionalChinese(locale: Locale): Boolean = when (locale.script) {
            "Hant" -> true
            "Hans" -> false
            else -> locale.country.uppercase(Locale.ROOT) in TRADITIONAL_CHINESE_REGIONS
        }

        /**
         * Ses tanıma için dil etiketi. Tanıyıcılar "zh-Hans" gibi yalnızca yazı sistemli etiketleri
         * çoğu zaman tanımaz; Çince için bölgeli etiket verilir (zh-CN, zh-TW, Hong Kong'da zh-HK).
         */
        fun speechTag(locale: Locale): String {
            if (locale.language != "zh") return locale.toLanguageTag()
            val region = locale.country.uppercase(Locale.ROOT)
            return when {
                region in setOf("CN", "TW", "HK", "SG") -> "zh-$region"
                region == "MO" -> "zh-HK"
                isTraditionalChinese(locale) -> "zh-TW"
                else -> "zh-CN"
            }
        }

        /**
         * Firebase Authentication e-postalarının (adres doğrulama, şifre sıfırlama) dil kodu. Firebase Çince
         * için yazı sistemli etiketi değil bölgeliyi (zh-CN, zh-TW) bekler.
         */
        fun authEmailTag(locale: Locale): String = when (locale.language) {
            "zh" -> if (isTraditionalChinese(locale)) "zh-TW" else "zh-CN"
            "pt" -> "pt-BR"
            else -> locale.language
        }

        /** Kullanıcının seçtiği dil (Android 13+ sistem ayarlarından yapılan seçim dahil). */
        fun selected(context: Context): AppLanguage {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
                if (locales != null) {
                    return if (locales.isEmpty) SYSTEM else fromTag(locales[0].toLanguageTag())
                }
            }
            return fromTag(prefs(context).getString(KEY_TAG, "") ?: "")
        }

        /** Arayüzün fiilen gösterildiği dil (cihaz dili desteklenmiyorsa İngilizce). */
        fun effective(context: Context): AppLanguage {
            val chosen = selected(context)
            if (chosen != SYSTEM) return chosen
            val deviceTag = systemLocale().toLanguageTag()
            return fromTag(deviceTag).takeIf { it != SYSTEM } ?: ENGLISH
        }

        /** Dili değiştirir; etkinlik yeni dille yeniden oluşturulur. */
        fun apply(activity: Activity, language: AppLanguage) {
            prefs(activity).edit { putString(KEY_TAG, language.tag) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Sistem yapılandırmayı günceller ve etkinliği kendisi yeniden oluşturur.
                activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                    if (language == SYSTEM) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language.tag)
            } else {
                activity.recreate()
            }
        }

        /**
         * Android 12 ve altında uygulamaya özel dil sistemce desteklenmez; bağlam burada sarılır.
         * Android 13+ için sistemin kendi yapılandırması kullanılır.
         */
        fun wrap(base: Context): Context {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
            val language = fromTag(prefs(base).getString(KEY_TAG, "") ?: "")
            if (language == SYSTEM) return base
            return base.createConfigurationContext(configurationFor(base, Locale.forLanguageTag(language.tag)))
        }

        /** Etkinlik olmadan (ör. arka plan bildirimleri) seçili dilde kaynak okuyabilen bağlam. */
        fun localizedContext(context: Context): Context {
            val app = context.applicationContext ?: context
            val language = selected(app)
            if (language == SYSTEM) return app
            return app.createConfigurationContext(configurationFor(app, Locale.forLanguageTag(language.tag)))
        }

        private fun configurationFor(context: Context, locale: Locale): Configuration =
            Configuration(context.resources.configuration).apply { setLocales(LocaleList(locale)) }

        private fun systemLocale(): Locale =
            android.content.res.Resources.getSystem().configuration.locales[0] ?: Locale.ENGLISH

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
}

/**
 * Compose dışından da (biçimlendiriciler, bildirimler, enum etiketleri) seçili dilde metin okumayı sağlar.
 * Dil değişince etkinlik yeniden oluşturulduğu için [bind] her seferinde yeni dille çağrılır.
 */
// Tutulan bağlam uygulama bağlamından türetilmiş yapılandırma bağlamıdır; etkinliği tutmaz, sızıntı yoktur.
@SuppressLint("StaticFieldLeak")
object Strings {
    @Volatile
    private var context: Context? = null

    /** Etkinliğin (dil uygulanmış) yapılandırmasıyla bağlanır; etkinliğin kendisi tutulmaz. */
    fun bind(activityContext: Context) {
        val app = activityContext.applicationContext ?: activityContext
        context = app.createConfigurationContext(activityContext.resources.configuration)
    }

    /** Etkinlik yokken (ör. WorkManager) seçili dili yükler. */
    fun ensure(appContext: Context) {
        if (context == null) context = AppLanguage.localizedContext(appContext)
    }

    internal fun requireContext(): Context =
        context ?: error("Strings.bind/ensure çağrılmadan metin istendi")

    /** Arayüz dilinin yerel ayarı (ay adları, büyük/küçük harf dönüşümleri için). */
    val locale: Locale
        get() = context?.resources?.configuration?.locales?.get(0) ?: Locale.getDefault()
}

/** Seçili dilde metin; argüman varsa `%1$s` biçiminde yerleştirilir. */
fun txt(@StringRes id: Int, vararg args: Any?): String {
    val resources = Strings.requireContext().resources
    return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}

/** Seçili dilde sayıya göre tekil/çoğul metin; [count] aynı zamanda ilk argümandır (`%1$s`/`%1$d`). */
fun txtPlural(@PluralsRes id: Int, count: Int, vararg args: Any?): String {
    val resources = Strings.requireContext().resources
    return if (args.isEmpty()) resources.getQuantityString(id, count, count)
    else resources.getQuantityString(id, count, *args)
}
