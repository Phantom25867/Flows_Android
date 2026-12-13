package com.gokhan.goflows.data.cloud

import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudModelsTest {

    private fun tx(id: String = "t1", amount: Double = 145.5, receiptUri: String? = null) = TransactionEntity(
        id = id,
        title = "Market",
        amount = amount,
        currencyCode = "TRY",
        type = TransactionType.EXPENSE,
        categoryId = "exp_dining",
        subCategoryId = null,
        accountId = "default",
        timestamp = 1_765_650_000_000L,
        note = "",
        isRecurring = false,
        recurringPeriod = null,
        receiptUri = receiptUri,
        paymentMethod = "CREDIT_CARD",
        isAiScanned = false,
        recurringDayOfWeek = 1,
        recurringDayOfMonth = 1,
        recurringId = null
    )

    @Test
    fun `işlem gidiş-dönüşte aynı kalır, fiş yolu buluta gitmez`() {
        val original = tx(receiptUri = "content://fis.jpg")
        val map = CloudModels.transactionToMap(original)
        assertFalse(map.containsKey("receiptUri"))
        assertEquals("android", map["updatedBy"])
        val back = CloudModels.transactionFromMap("t1", map, localReceiptUri = "content://fis.jpg")
        assertEquals(original, back)
    }

    @Test
    fun `bulut belgesi kuralların istediği alanların tamamını içerir`() {
        val expected = setOf(
            "id", "title", "amount", "currencyCode", "type", "categoryId", "subCategoryId",
            "accountId", "timestamp", "note", "paymentMethod", "isAiScanned", "isRecurring",
            "recurringPeriod", "recurringDayOfWeek", "recurringDayOfMonth", "recurringId", "updatedBy"
        )
        assertEquals(expected, CloudModels.transactionToMap(tx()).keys)
    }

    @Test
    fun `web'den gelen tamsayı tutar ve eksik alanlar okunur`() {
        val doc = mapOf<String, Any?>(
            "type" to "INCOME", "amount" to 48500L, "categoryId" to "inc_salary",
            "timestamp" to 1_765_650_000_000L, "title" to "Maaş"
        )
        val t = CloudModels.transactionFromMap("w1", doc)!!
        assertEquals(48500.0, t.amount, 0.0)
        assertEquals("CREDIT_CARD", t.paymentMethod)
        assertEquals("default", t.accountId)
        assertNull(t.recurringPeriod)
    }

    @Test
    fun `bozuk belge yok sayılır`() {
        assertNull(CloudModels.transactionFromMap("x", mapOf("type" to "GIFT", "amount" to 1.0, "categoryId" to "a", "timestamp" to 1L)))
        assertNull(CloudModels.transactionFromMap("x", mapOf("type" to "EXPENSE", "categoryId" to "a", "timestamp" to 1L)))
        assertNull(CloudModels.transactionFromMap("x", mapOf("type" to "EXPENSE", "amount" to 1.0, "categoryId" to "", "timestamp" to 1L)))
    }

    @Test
    fun `tekrarsız kayıtta dönem null olur, tekrarlıda geçersiz dönem aylık olur`() {
        val base = CloudModels.transactionToMap(tx())
        val nonRecurring = CloudModels.transactionFromMap("t1", base + ("recurringPeriod" to "WEEKLY"))!!
        assertNull(nonRecurring.recurringPeriod)
        val recurring = CloudModels.transactionFromMap("t1", base + mapOf("isRecurring" to true, "recurringPeriod" to "YEARLY"))!!
        assertEquals("MONTHLY", recurring.recurringPeriod)
    }

    @Test
    fun `fark yalnızca değişenleri ve silinenleri verir`() {
        val a = tx("a")
        val b = tx("b")
        val known = mapOf("a" to a, "b" to b)
        val (up1, del1) = CloudModels.diff(listOf(a, b), known)
        assertTrue(up1.isEmpty() && del1.isEmpty())

        val changedA = a.copy(amount = 10.0)
        val c = tx("c")
        val (up2, del2) = CloudModels.diff(listOf(changedA, c), known)
        assertEquals(listOf(changedA, c), up2)
        assertEquals(listOf("b"), del2)
    }

    @Test
    fun `yalnızca fiş yolu değişirse buluta yazılmaz`() {
        val known = mapOf("a" to tx("a"))
        val (up, del) = CloudModels.diff(listOf(tx("a", receiptUri = "content://x")), known)
        assertTrue(up.isEmpty() && del.isEmpty())
    }

    @Test
    fun `bütçe limitleri sıfır ve geçersiz değerleri atar`() {
        val map = CloudModels.budgetToMap(
            CloudModels.Budget(mapOf("exp_dining" to 5000.0, "exp_health" to 0.0), 100.0, Double.NaN)
        )
        assertEquals(mapOf("exp_dining" to 5000.0), map["categoryLimits"])
        assertEquals(0.0, map["savingsCurrent"])
        val back = CloudModels.budgetFromMap(map + ("categoryLimits" to mapOf("exp_dining" to 5000L, "bad" to "x")))
        assertEquals(mapOf("exp_dining" to 5000.0), back.categoryLimits)
        assertEquals(100.0, back.savingsTarget, 0.0)
    }

    @Test
    fun `ayarlar kısmen gelirse eksikler yerelden alınır ve sınırlar uygulanır`() {
        val local = CloudModels.SharedSettings("TRY", "tr-TR", 1, 7, true, true)
        val remote = CloudModels.settingsFromMap(mapOf("mainCurrency" to "EUR", "budgetStartDay" to 40L), local)
        assertEquals(local.copy(mainCurrency = "EUR", budgetStartDay = 28), remote)
        val written = CloudModels.settingsToMap(local.copy(storyHorizonDays = 99))
        assertEquals(30, written["storyHorizonDays"])
        assertFalse(written.containsKey("language"))
    }

    @Test
    fun `özel kategori gidiş-dönüş`() {
        val c = CategoryEntity("custom_expense_1", TransactionType.EXPENSE, "Kedi", "pets", "#FF10B981", isCustom = true, sortOrder = 12)
        assertEquals(c, CloudModels.categoryFromMap(c.id, CloudModels.categoryToMap(c)))
        val badColor = CloudModels.categoryToMap(c.copy(colorHex = "red"))
        assertEquals("#FF10B981", badColor["colorHex"])
    }
}
