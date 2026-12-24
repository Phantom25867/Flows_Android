package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Başlık gösterimi: açıklama boşsa ya da eski bir kayıtta yerleşik kategori adının herhangi bir dildeki
 * karşılığıyla birebir aynıysa güncel dildeki kategori adı gösterilir; kullanıcının yazdığı metin korunur.
 */
class TransactionTitleTest {

    private val builtIn = setOf("Salary", "Maaş", "Food & Dining", "Beslenme")

    @Test
    fun `bos_baslik_kategori_adini_gosterir`() {
        assertEquals("Maaş", shownTitle("", "Maaş", builtIn))
        assertEquals("Maaş", shownTitle("   ", "Maaş", builtIn))
    }

    @Test
    fun `eski_ingilizce_kategori_adi_guncel_dilde_gosterilir`() {
        assertEquals("Beslenme", shownTitle("Food & Dining", "Beslenme", builtIn))
        assertEquals("Maaş", shownTitle("Salary", "Maaş", builtIn))
    }

    @Test
    fun `kullanicinin_metni_oldugu_gibi_kalir`() {
        assertEquals("Market alışverişi", shownTitle(" Market alışverişi ", "Beslenme", builtIn))
        assertEquals("Salary bonusu", shownTitle("Salary bonusu", "Maaş", builtIn))
    }

    @Test
    fun `duzenleyici_yerlesik_adi_bos_gosterir`() {
        assertEquals("", editableTitle("Food & Dining", builtIn))
        assertEquals("", editableTitle("  ", builtIn))
        assertEquals("Market", editableTitle("Market", builtIn))
    }
}
