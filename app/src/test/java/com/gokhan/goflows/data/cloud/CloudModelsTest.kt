package com.gokhan.goflows.data.cloud

import com.gokhan.goflows.data.local.entity.AccountEntity
import com.gokhan.goflows.data.local.entity.AssetEntity
import com.gokhan.goflows.data.local.entity.AssetTradeEntity
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudModelsTest {

    private fun tx(
        id: String = "t1",
        amount: Double = 145.5,
        receiptUri: String? = null,
        type: TransactionType = TransactionType.EXPENSE,
        transferTo: String? = null,
        transferAmount: Double? = null
    ) = TransactionEntity(
        id = id,
        title = "Market",
        amount = amount,
        currencyCode = "TRY",
        type = type,
        categoryId = if (type == TransactionType.TRANSFER) "transfer" else "exp_dining",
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
        recurringId = null,
        transferToAccountId = transferTo,
        transferToAmount = transferAmount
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
    fun `bulut belgesi kuralların izin verdiği alanları içerir`() {
        val expected = setOf(
            "id", "title", "amount", "currencyCode", "type", "categoryId", "subCategoryId",
            "accountId", "timestamp", "note", "paymentMethod", "isAiScanned", "isRecurring",
            "recurringPeriod", "recurringDayOfWeek", "recurringDayOfMonth", "recurringId",
            "transferToAccountId", "transferToAmount", "updatedBy"
        )
        assertEquals(expected, CloudModels.transactionToMap(tx()).keys)
    }

    @Test
    fun `transfer alan hesabı ve tutarıyla gidip gelir, gelir-giderde bu alanlar null`() {
        val transfer = tx(type = TransactionType.TRANSFER, transferTo = "acc_usd", transferAmount = 3.25)
        val map = CloudModels.transactionToMap(transfer)
        assertEquals("acc_usd", map["transferToAccountId"])
        assertEquals(3.25, map["transferToAmount"])
        assertEquals(transfer, CloudModels.transactionFromMap("t1", map))

        val expense = CloudModels.transactionToMap(tx(transferTo = "x", transferAmount = 9.0))
        assertNull(expense["transferToAccountId"])
        assertNull(expense["transferToAmount"])
    }

    @Test
    fun `web'den gelen tamsayı tutar ve eksik alanlar okunur`() {
        val doc = mapOf<String, Any?>(
            "type" to "INCOME", "amount" to 48500L, "categoryId" to "inc_salary",
            "timestamp" to 1_765_650_000_000L, "title" to "Maaş"
        )
        val t = CloudModels.transactionFromMap("w1", doc)!!
        assertEquals(48500.0, t.amount, 0.0)
        assertEquals("default", t.accountId)
        assertEquals("CREDIT_CARD", t.paymentMethod)
        assertNull(t.recurringPeriod)
    }

    @Test
    fun `boş kategori kimliği buluta türünün genel kategorisi olarak gider`() {
        val expense = CloudModels.transactionToMap(tx().copy(categoryId = ""))
        assertEquals("exp_general", expense["categoryId"])
        val income = CloudModels.transactionToMap(tx(type = TransactionType.INCOME).copy(categoryId = " "))
        assertEquals("inc_other", income["categoryId"])
    }

    @Test
    fun `bozuk belge atlanır`() {
        assertNull(CloudModels.transactionFromMap("x", mapOf("type" to "GIFT", "amount" to 1, "categoryId" to "a", "timestamp" to 1)))
        assertNull(CloudModels.transactionFromMap("x", mapOf("type" to "EXPENSE", "categoryId" to "a", "timestamp" to 1)))
    }

    @Test
    fun `fiş yolu farklı olsa da bulutta aynı sayılır`() {
        assertTrue(CloudModels.sameInCloud(tx(receiptUri = "a"), tx(receiptUri = null)))
        assertFalse(CloudModels.sameInCloud(tx(amount = 1.0), tx(amount = 2.0)))
    }

    @Test
    fun `özel kategori gidip gelir`() {
        val c = CategoryEntity("custom_x", TransactionType.EXPENSE, "Kedi", "pets", "#5FA8A0", isCustom = true, sortOrder = 12)
        assertEquals(c, CloudModels.categoryFromMap("custom_x", CloudModels.categoryToMap(c)))
    }

    @Test
    fun `geçici adla aynı adlı gerçek kategori geçici sanılmaz`() {
        val fromWeb = mapOf<String, Any?>("type" to "EXPENSE", "name" to CloudModels.PLACEHOLDER_NAME, "iconName" to "pets")
        assertEquals("...", CloudModels.categoryFromMap("custom_x", fromWeb)!!.nameKey)
        val sub = mapOf<String, Any?>("parentCategoryId" to "custom_x", "name" to " … ")
        assertEquals("...", CloudModels.subCategoryFromMap("custom_sub_y", sub)!!.nameKey)
        assertEquals("Kedi", CloudModels.safeCustomName("Kedi"))
    }

    @Test
    fun `hesap gidip gelir, eksi açılış bakiyesi korunur, varsayılan hesap arşivlenmez`() {
        val a = AccountEntity("acc1", "Kart", "CREDIT_CARD", "USD", -250.5, "#5B8DEF", 2, false, 1_765_000_000_000L)
        assertEquals(a, CloudModels.accountFromMap("acc1", CloudModels.accountToMap(a)))
        val def = a.copy(id = "default", isArchived = true)
        assertEquals(false, CloudModels.accountToMap(def)["isArchived"])
    }

    @Test
    fun `yatırım varlığı ve alım-satım gidip gelir`() {
        val asset = AssetEntity("a1", "GOLD", "ALTINKAYNAK", "tr_quarter", "", "PIECE", "TRY", 0, 1_765_000_000_000L)
        assertEquals(asset, CloudModels.assetFromMap("a1", CloudModels.assetToMap(asset)))
        val trade = AssetTradeEntity("t1", "a1", "BUY", 2.0, 5400.0, 1_765_000_000_000L, "default", 10800.0, "")
        assertEquals(trade, CloudModels.tradeFromMap("t1", CloudModels.tradeToMap(trade)))
        val noCash = trade.copy(accountId = null, cashAmount = null)
        assertEquals(noCash, CloudModels.tradeFromMap("t1", CloudModels.tradeToMap(noCash)))
        assertNull(CloudModels.tradeFromMap("t1", CloudModels.tradeToMap(trade) + ("quantity" to 0.0)))
    }

    @Test
    fun `bütçe ve ayarlar kuralların sınırlarına çekilir`() {
        val b = CloudModels.budgetToMap(CloudModels.Budget(mapOf("exp_dining" to 5000.0, "exp_x" to -3.0), 100.0, 5.0))
        assertEquals(mapOf("exp_dining" to 5000.0), b["categoryLimits"])
        val s = CloudModels.settingsToMap(CloudModels.SharedSettings("try", "tr-TR", 31, 1, true, false))
        assertEquals("TRY", s["mainCurrency"])
        assertEquals(28, s["budgetStartDay"])
        assertEquals(3, s["storyHorizonDays"])
    }

    @Test
    fun `fiyat paylaşımı onayı yalnızca seçildiyse yazılır`() {
        val base = CloudModels.SharedSettings("TRY", "tr-TR", 1, 7, true, true)
        assertFalse(CloudModels.settingsToMap(base).containsKey("sharePrices"))
        assertEquals(true, CloudModels.settingsToMap(base.copy(sharePrices = true))["sharePrices"])
        assertEquals(false, CloudModels.settingsToMap(base.copy(sharePrices = false))["sharePrices"])
        // Bulutta alan yoksa yerel değer korunur; varsa bulut kazanır.
        val local = base.copy(sharePrices = true)
        assertEquals(true, CloudModels.settingsFromMap(CloudModels.settingsToMap(base), local).sharePrices)
        assertEquals(false, CloudModels.settingsFromMap(mapOf("sharePrices" to false), local).sharePrices)
        assertNull(CloudModels.settingsFromMap(mapOf("sharePrices" to "evet"), base).sharePrices)
    }

    @Test
    fun `şehir her zaman yazılır, bulutta alan varsa bulut kazanır`() {
        val base = CloudModels.SharedSettings("TRY", "tr-TR", 1, 7, true, true)
        assertTrue(CloudModels.settingsToMap(base).containsKey("city"))
        assertNull(CloudModels.settingsToMap(base)["city"])
        assertEquals("İstanbul", CloudModels.settingsToMap(base.copy(city = "  İstanbul "))["city"])
        assertNull(CloudModels.settingsToMap(base.copy(city = "   "))["city"])
        assertEquals(40, (CloudModels.settingsToMap(base.copy(city = "a".repeat(60)))["city"] as String).length)
        val local = base.copy(city = "Ankara")
        assertEquals("Ankara", CloudModels.settingsFromMap(mapOf("mainCurrency" to "TRY"), local).city)
        assertNull(CloudModels.settingsFromMap(mapOf("city" to null), local).city)
        assertEquals("İzmir", CloudModels.settingsFromMap(mapOf("city" to "İzmir"), local).city)
    }

    @Test
    fun `birikim katkısı bütçe bayrağını yazar ve okur`() {
        val outside = CloudModels.Contribution("c1", 250.0, 1_700_000_000_000L, fromBudget = false)
        val map = CloudModels.contributionToMap(outside)
        assertEquals(false, map["fromBudget"])
        val back = CloudModels.contributionFromMap("c1", map)!!
        assertEquals(false, back.fromBudget)
        assertFalse(back.budgetFlag)
        assertEquals(true, CloudModels.contributionToMap(outside.copy(fromBudget = true))["fromBudget"])
    }

    @Test
    fun `bayrağı olmayan eski katkı bütçeden düşer sayılır`() {
        val old = CloudModels.contributionFromMap("c2", mapOf("id" to "c2", "amount" to 100.0, "timestamp" to 1L))!!
        assertNull(old.fromBudget)
        assertTrue(old.budgetFlag)
        // Bayraksız bulut kaydı ile bayrağı true olan yerel kayıt aynı sayılır; gereksiz yazım olmaz.
        assertEquals(
            CloudModels.contributionToMap(old),
            CloudModels.contributionToMap(old.copy(fromBudget = true))
        )
    }
}
