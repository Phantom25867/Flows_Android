package com.gokhan.goflows.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class AppLanguageTest {

    @Test
    fun `cince yazi sistemine ve bolgeye gore ayrilir`() {
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromTag("zh-Hans"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromTag("zh-SG"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromTag("zh-Hant"))
        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromTag("zh-TW"))
        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromTag("zh-HK"))
        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromTag("zh-Hant-MO"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromTag("zh-Hans-HK"))
    }

    @Test
    fun `diger diller dil koduna gore bulunur`() {
        assertEquals(AppLanguage.DUTCH, AppLanguage.fromTag("nl-BE"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt-PT"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("sv-SE"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
    }

    @Test
    fun `ses tanima icin cince bolgeli etiket verilir`() {
        assertEquals("zh-CN", AppLanguage.speechTag(Locale.forLanguageTag("zh-Hans")))
        assertEquals("zh-TW", AppLanguage.speechTag(Locale.forLanguageTag("zh-Hant")))
        assertEquals("zh-HK", AppLanguage.speechTag(Locale.forLanguageTag("zh-Hant-HK")))
        assertEquals("zh-HK", AppLanguage.speechTag(Locale.forLanguageTag("zh-MO")))
        assertEquals("nl", AppLanguage.speechTag(Locale.forLanguageTag("nl")))
        assertEquals("tr-TR", AppLanguage.speechTag(Locale.forLanguageTag("tr-TR")))
    }

    @Test
    fun `firebase e-postalari icin dil kodu`() {
        assertEquals("tr", AppLanguage.authEmailTag(Locale.forLanguageTag("tr-TR")))
        assertEquals("pt-BR", AppLanguage.authEmailTag(Locale.forLanguageTag("pt-BR")))
        assertEquals("zh-CN", AppLanguage.authEmailTag(Locale.forLanguageTag("zh-Hans")))
        assertEquals("zh-TW", AppLanguage.authEmailTag(Locale.forLanguageTag("zh-Hant")))
    }
    @Test
    fun `portekizce brezilya olarak secilir ve konusma etiketi bolgelidir`() {
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt-BR"))
        assertEquals("pt-BR", AppLanguage.speechTag(Locale.forLanguageTag(AppLanguage.PORTUGUESE.tag)))
        AppLanguage.entries.filter { it != AppLanguage.SYSTEM }.forEach {
            assertEquals(it, AppLanguage.fromTag(it.tag))
        }
    }

    /** Modül dosyası: test app/ klasöründen (Gradle varsayılanı) ya da proje kökünden çalışabilir. */
    private fun file(path: String): File =
        listOf(File("app/$path"), File(path)).first { it.exists() }

    /** Depo kökündeki dosya (fastlane). */
    private fun repoFile(path: String): File =
        listOf(File("../$path"), File(path)).first { it.exists() }

    @Test
    fun `dil listeleri her yerde ayni on uc dil`() {
        val tags = AppLanguage.entries.filter { it != AppLanguage.SYSTEM }.map { it.tag }
        assertEquals(13, tags.size)
        // Android 13+ "Uygulama dili" listesi
        val localeConfig = Regex("""android:name="([^"]+)"""")
            .findAll(file("src/main/res/xml/locales_config.xml").readText()).map { it.groupValues[1] }.toList()
        assertEquals(tags, localeConfig)
        // Kütüphane çevirilerinin süzgeci dil koduyla çalışır (zh iki Çince yazıyı da kapsar).
        val filters = Regex("""localeFilters \+= listOf\(([^)]*)\)""")
            .find(file("build.gradle.kts").readText())!!.groupValues[1]
            .split(',').map { it.trim().trim('"') }.toSet()
        assertEquals(tags.map { Locale.forLanguageTag(it).language }.toSet(), filters)
        // Her dilin kaynak klasöründe üretilmiş metinler var.
        val folders = mapOf(
            "en" to "values", "tr" to "values-tr", "de" to "values-de", "fr" to "values-fr", "es" to "values-es",
            "pt-BR" to "values-pt", "it" to "values-it", "pl" to "values-pl", "ja" to "values-ja",
            "ko" to "values-ko", "zh-Hans" to "values-b+zh+Hans", "zh-Hant" to "values-b+zh+Hant", "nl" to "values-nl"
        )
        assertEquals(tags.toSet(), folders.keys)
        folders.values.forEach { assertTrue(it, file("src/main/res/$it/strings_app.xml").isFile) }
        // Play mağaza metinleri: her dil için bir klasör, Play sınırları içinde.
        val stores = repoFile("fastlane/metadata/android").listFiles()!!.filter { it.isDirectory }.map { it.name }.toSet()
        assertEquals(
            setOf("en-US", "tr-TR", "de-DE", "fr-FR", "es-ES", "pt-BR", "it-IT", "pl-PL", "ja-JP", "ko-KR", "zh-CN", "zh-TW", "nl-NL"),
            stores
        )
        val limits = mapOf("title.txt" to 30, "short_description.txt" to 80, "full_description.txt" to 4000)
        stores.forEach { store ->
            limits.forEach { (name, limit) ->
                val text = File(repoFile("fastlane/metadata/android"), "$store/$name").readText().trimEnd('\n')
                assertTrue("$store/$name ${text.length} > $limit", text.length <= limit)
                assertTrue("$store/$name boş", text.isNotBlank())
            }
        }
    }
}
