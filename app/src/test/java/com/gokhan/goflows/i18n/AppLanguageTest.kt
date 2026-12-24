package com.gokhan.goflows.i18n

import org.junit.Assert.assertEquals
import org.junit.Test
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
}
