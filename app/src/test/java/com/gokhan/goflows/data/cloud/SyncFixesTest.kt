package com.gokhan.goflows.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cihazlar arası eşitleme düzeltmeleri: bütçe yaması, üç yönlü birleştirme, kopya varlıklar, silme kayıtları. */
class SyncFixesTest {

    private val base = CloudModels.Budget(
        categoryLimits = mapOf("exp_dining" to 500.0, "exp_transport" to 300.0),
        savingsTarget = 1000.0,
        savingsCurrent = 100.0,
        monthlyLimit = 5000.0
    )

    @Test
    fun `bütçe yaması yalnızca değişen limiti yazar`() {
        val next = base.copy(categoryLimits = base.categoryLimits + ("exp_dining" to 650.0))
        assertEquals(
            mapOf("categoryLimits.exp_dining" to 650.0, "updatedBy" to "android"),
            CloudModels.budgetPatch(base, next)
        )
    }

    @Test
    fun `kaldırılan limit ve sıfırlanan aylık sınır silinir, yeni limit eklenir`() {
        val next = base.copy(
            categoryLimits = mapOf("exp_dining" to 500.0, "exp_health" to 200.0),
            monthlyLimit = 0.0
        )
        val patch = CloudModels.budgetPatch(base, next)!!
        assertSame(CloudModels.DeleteField, patch["categoryLimits.exp_transport"])
        assertEquals(200.0, patch["categoryLimits.exp_health"])
        assertSame(CloudModels.DeleteField, patch["monthlyLimit"])
        assertTrue("savingsTarget" !in patch && "categoryLimits.exp_dining" !in patch)
    }

    @Test
    fun `değişiklik yoksa yama boş, güvensiz anahtarda null`() {
        assertTrue(CloudModels.budgetPatch(base, base)!!.isEmpty())
        val odd = base.copy(categoryLimits = base.categoryLimits + ("a.b" to 10.0))
        assertNull(CloudModels.budgetPatch(base, odd))
    }

    @Test
    fun `çevrimdışı bütçe değişikliği başka cihazın değişikliğini ezmez`() {
        // Bu cihaz yemek limitini değiştirdi; bu arada başka cihaz ulaşım limitini ve hedefi değiştirdi.
        val local = base.copy(categoryLimits = base.categoryLimits + ("exp_dining" to 700.0))
        val remote = base.copy(categoryLimits = base.categoryLimits + ("exp_transport" to 450.0), savingsTarget = 2000.0)
        val merged = CloudModels.mergeBudget(base, remote, local)
        assertEquals(mapOf("exp_dining" to 700.0, "exp_transport" to 450.0), merged.categoryLimits)
        assertEquals(2000.0, merged.savingsTarget, 0.0)
        // Buluta yalnızca bu cihazın değişikliği gider.
        assertEquals(
            mapOf("categoryLimits.exp_dining" to 700.0, "updatedBy" to "android"),
            CloudModels.budgetPatch(remote, merged)
        )
    }

    @Test
    fun `yerelde kaldırılan limit birleştirmede geri gelmez`() {
        val local = base.copy(categoryLimits = mapOf("exp_dining" to 500.0))
        val merged = CloudModels.mergeBudget(base, base.copy(savingsCurrent = 150.0), local)
        assertEquals(mapOf("exp_dining" to 500.0), merged.categoryLimits)
        assertEquals(150.0, merged.savingsCurrent, 0.0)
    }

    private val settings = CloudModels.SharedSettings("TRY", "tr-TR", 1, 7, true, true, null, null)

    @Test
    fun `ayar yaması yalnızca değişen ayarları yazar`() {
        assertTrue(CloudModels.settingsPatch(settings, settings).isEmpty())
        assertEquals(
            mapOf("budgetStartDay" to 15, "updatedBy" to "android"),
            CloudModels.settingsPatch(settings, settings.copy(budgetStartDay = 15))
        )
        assertEquals(
            mapOf("sharePrices" to true, "updatedBy" to "android"),
            CloudModels.settingsPatch(settings, settings.copy(sharePrices = true))
        )
    }

    @Test
    fun `ayar birleştirmesi yalnızca yerelde değişeni korur`() {
        val merged = CloudModels.mergeSettings(
            settings,
            settings.copy(storyHorizonDays = 14),
            settings.copy(budgetAlertsEnabled = false)
        )
        assertEquals(settings.copy(storyHorizonDays = 14, budgetAlertsEnabled = false), merged)
    }

    private data class A(val id: String, val symbol: String, val createdAt: Long, val currency: String = "TRY")

    private fun aliases(vararg list: A) = AssetDedup.aliases(
        list.toList(), { it.id }, { AssetDedup.Key("COINGECKO", it.symbol, it.currency) }, { it.createdAt }
    )

    @Test
    fun `kopya varlıklarda en eski asıl olur, eşitse en küçük kimlik`() {
        assertEquals(mapOf("b" to "a"), aliases(A("b", "btc", 200), A("a", "btc", 100)))
        assertEquals(mapOf("z" to "m"), aliases(A("z", "btc", 100), A("m", "btc", 100)))
        assertEquals(mapOf("c" to "a", "b" to "a"), aliases(A("a", "btc", 1), A("b", "btc", 2), A("c", "btc", 3)))
    }

    @Test
    fun `farklı sembol ya da birim kopya sayılmaz`() {
        assertTrue(aliases(A("a", "btc", 1), A("b", "eth", 2), A("c", "btc", 3, "USD")).isEmpty())
    }

    @Test
    fun `kopya seçimi sıradan bağımsızdır`() {
        val x = A("x1", "btc", 50)
        val y = A("y1", "btc", 50)
        assertEquals(aliases(x, y), aliases(y, x))
    }

    @Test
    fun `silme kaydı kimliği doğrulanır ve eski kayıtlar ayıklanır`() {
        assertTrue(CloudModels.isDismissalId("auto_rent_20261201"))
        assertTrue(!CloudModels.isDismissalId("rent_20261201"))
        assertTrue(!CloudModels.isDismissalId("auto_a/b"))
        val stale = CloudModels.staleDismissals(
            listOf("auto_x_20260901", "auto_x_20261015", "auto_x_20261219", "auto_bozuk"),
            todayStamp = 20261219
        )
        assertEquals(listOf("auto_x_20260901"), stale)
    }
}
