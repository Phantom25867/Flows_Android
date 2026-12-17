package com.gokhan.goflows.data.family

import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.family.FamilyModels.FamilyTransaction
import com.gokhan.goflows.data.family.FamilyModels.Household
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.ui.screen.TransactionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Random

class FamilyModelsTest {

    private val household = Household(
        id = "h1",
        name = "Evimiz",
        ownerUid = "anne",
        memberUids = listOf("anne", "baba", "cocuk"),
        memberNames = mapOf("anne" to "Ayşe", "baba" to "Mehmet", "cocuk" to ""),
        mainCurrency = "TRY",
        joinCode = null,
        createdAt = 1_000L
    )

    private fun tx(
        id: String,
        amount: Double,
        by: String,
        type: TransactionType = TransactionType.EXPENSE,
        category: String = "exp_dining",
        currency: String = "TRY",
        timestamp: Long = millis(2026, Calendar.DECEMBER, 10)
    ) = FamilyTransaction(
        TransactionEntity(
            id = id,
            title = "Kayıt $id",
            amount = amount,
            currencyCode = currency,
            type = type,
            categoryId = category,
            subCategoryId = null,
            accountId = "family",
            timestamp = timestamp,
            note = "",
            isRecurring = false,
            recurringPeriod = null,
            receiptUri = null,
            paymentMethod = "CASH",
            isAiScanned = false,
            recurringDayOfWeek = 1,
            recurringDayOfMonth = 1,
            recurringId = null
        ),
        by
    )

    private fun millis(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply { clear(); set(year, month, day, 12, 0) }.timeInMillis

    private val calendarMonth: (Long) -> Pair<Int, Int> = { ms ->
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    private val december = 2026 to Calendar.DECEMBER

    // ---------- Davet kodu ----------

    @Test
    fun `invite codes use the rule alphabet and length`() {
        val random = Random(42)
        repeat(500) {
            val code = FamilyModels.generateInviteCode(random)
            assertEquals(6, code.length)
            assertTrue(code, FamilyModels.isValidInviteCode(code))
            assertTrue(code.none { it in "01OIL" })
        }
    }

    @Test
    fun `invite alphabet matches the security rule exactly`() {
        val rule = Regex("^[A-HJKMNP-Z2-9]$")
        val allowed = (('A'..'Z') + ('0'..'9')).filter { rule.matches(it.toString()) }.joinToString("")
        assertEquals(allowed, FamilyModels.INVITE_ALPHABET)
    }

    @Test
    fun `typed codes are normalized and validated`() {
        assertEquals("ABC234", FamilyModels.normalizeInviteCode(" abc-234 "))
        assertTrue(FamilyModels.isValidInviteCode(FamilyModels.normalizeInviteCode("abc 234")))
        assertFalse(FamilyModels.isValidInviteCode("ABC10O"))
        assertFalse(FamilyModels.isValidInviteCode("ABC23"))
    }

    @Test
    fun `invite expires within seven days and maps both ways`() {
        val now = 1_700_000_000_000L
        val invite = FamilyModels.newInvite("ABC234", "h1", "anne", now)
        assertTrue(invite.expiresAt - now <= 7L * 24 * 60 * 60 * 1000)
        assertTrue(invite.isValid(now))
        assertFalse(invite.isValid(invite.expiresAt))
        val map = FamilyModels.inviteToMap(invite)
        assertEquals(setOf("code", "householdId", "createdBy", "createdAt", "expiresAt"), map.keys)
        assertEquals(invite, FamilyModels.inviteFromMap("ABC234", map))
        assertNull(FamilyModels.inviteFromMap("ABC234", mapOf("householdId" to "h1")))
    }

    // ---------- Aile belgesi ----------

    @Test
    fun `new household has the creator as only member and owner`() {
        val map = FamilyModels.newHouseholdMap("h1", "  Evimiz  ", "anne", "Ayşe", "eur", 5L)
        assertEquals("Evimiz", map["name"])
        assertEquals(listOf("anne"), map["memberUids"])
        assertEquals(mapOf("anne" to "Ayşe"), map["memberNames"])
        assertEquals("EUR", map["mainCurrency"])
        assertFalse("joinCode" in map)
        val parsed = FamilyModels.householdFromMap("h1", map)!!
        assertTrue(parsed.isOwner("anne"))
        assertEquals("EUR", parsed.mainCurrency)
        assertEquals(5L, parsed.createdAt)
    }

    @Test
    fun `broken household documents are skipped`() {
        assertNull(FamilyModels.householdFromMap("h1", mapOf("name" to "Ev", "ownerUid" to "a")))
        assertNull(FamilyModels.householdFromMap("h1", mapOf("ownerUid" to "a", "memberUids" to listOf("a"))))
    }

    @Test
    fun `successor is the oldest other member and names hide former members`() {
        assertEquals("baba", household.successorFor("anne"))
        assertEquals("anne", household.successorFor("baba"))
        assertNull(household.copy(memberUids = listOf("anne")).successorFor("anne"))
        assertEquals("Ayşe", household.nameOf("anne"))
        assertNull(household.nameOf("cocuk"))
        assertNull(household.nameOf("eski"))
        assertFalse(household.isFull)
        assertTrue(household.copy(memberUids = (1..6).map { "u$it" }).isFull)
    }

    // ---------- İşlemler ----------

    @Test
    fun `family transaction carries createdBy and the family account`() {
        val map = FamilyModels.transactionToMap(tx("t1", 100.0, "baba"))
        assertEquals("baba", map["createdBy"])
        assertEquals("family", map["accountId"])
        assertNull(map["transferToAccountId"])
        val back = FamilyModels.transactionFromMap("t1", map)!!
        assertEquals("baba", back.createdBy)
        assertEquals(100.0, back.entity.amount, 0.0)
    }

    @Test
    fun `transfers and custom categories are brought into family rules`() {
        val custom = tx("t2", 50.0, "anne", category = "my_custom")
        assertEquals("exp_general", FamilyModels.transactionToMap(custom)["categoryId"])
        val income = tx("t3", 50.0, "anne", type = TransactionType.INCOME, category = "exp_dining")
        assertEquals("inc_other", FamilyModels.transactionToMap(income)["categoryId"])
        val transfer = tx("t4", 50.0, "anne", type = TransactionType.TRANSFER, category = "transfer")
        val map = FamilyModels.transactionToMap(transfer)
        assertEquals("EXPENSE", map["type"])
        assertEquals("exp_general", map["categoryId"])
        assertNull(map["transferToAmount"])
    }

    @Test
    fun `transfer documents are ignored when reading`() {
        val map = FamilyModels.transactionToMap(tx("t5", 10.0, "anne")) + ("type" to "TRANSFER")
        assertNull(FamilyModels.transactionFromMap("t5", map))
    }

    @Test
    fun `built in category lists match the app categories`() {
        assertEquals(
            TransactionCategory.entries.filter { it.defaultType == TransactionType.EXPENSE }.map { it.id },
            FamilyModels.EXPENSE_CATEGORY_IDS
        )
        assertEquals(
            TransactionCategory.entries.filter { it.defaultType == TransactionType.INCOME }.map { it.id },
            FamilyModels.INCOME_CATEGORY_IDS
        )
    }

    @Test
    fun `only the creator or the admin can edit a family record`() {
        val byBaba = tx("t6", 10.0, "baba")
        assertTrue(household.canEdit(byBaba, "baba"))
        assertTrue(household.canEdit(byBaba, "anne"))
        assertFalse(household.canEdit(byBaba, "cocuk"))
        val legacy = tx("t7", 10.0, "")
        assertFalse(household.canEdit(legacy, "baba"))
        assertTrue(household.canEdit(legacy, "anne"))
        assertFalse(household.canEdit(legacy, ""))
    }

    @Test
    fun `built in subcategories are kept only under their own category`() {
        val withSub = tx("t8", 10.0, "anne").let { it.copy(entity = it.entity.copy(subCategoryId = "exp_dining_cafes")) }
        assertEquals("exp_dining_cafes", FamilyModels.transactionToMap(withSub)["subCategoryId"])
        val custom = withSub.copy(entity = withSub.entity.copy(subCategoryId = "custom_sub_abc123"))
        assertNull(FamilyModels.transactionToMap(custom)["subCategoryId"])
        val otherParent = withSub.copy(entity = withSub.entity.copy(subCategoryId = "exp_health_other"))
        assertNull(FamilyModels.transactionToMap(otherParent)["subCategoryId"])
        assertFalse(FamilyModels.isBuiltInSubCategory("my_cat_x", "my_cat"))
        assertFalse(FamilyModels.isBuiltInSubCategory(null, "exp_dining"))
    }

    // ---------- Aileye de ekle ----------

    private fun personal(
        type: TransactionType = TransactionType.EXPENSE,
        category: String = "exp_dining",
        sub: String? = "exp_dining_groceries"
    ) = TransactionEntity(
        id = "p1",
        title = "Market",
        amount = 250.0,
        currencyCode = "EUR",
        type = type,
        categoryId = category,
        subCategoryId = sub,
        accountId = "acc_bank",
        timestamp = 1_700_000_000_000L,
        note = "not",
        isRecurring = true,
        recurringPeriod = "MONTHLY",
        receiptUri = "/data/receipt.jpg",
        paymentMethod = "CREDIT_CARD",
        isAiScanned = true,
        recurringDayOfWeek = 3,
        recurringDayOfMonth = 15,
        recurringId = "r1"
    )

    @Test
    fun `family copy keeps the entry but not account recurrence or receipt`() {
        val copy = FamilyModels.familyCopyOf(personal(), "new-id", "baba")!!
        assertEquals("baba", copy.createdBy)
        val e = copy.entity
        assertEquals("new-id", e.id)
        assertEquals("Market", e.title)
        assertEquals(250.0, e.amount, 0.0)
        assertEquals("EUR", e.currencyCode)
        assertEquals(TransactionType.EXPENSE, e.type)
        assertEquals(1_700_000_000_000L, e.timestamp)
        assertEquals("not", e.note)
        assertEquals("CREDIT_CARD", e.paymentMethod)
        assertEquals("exp_dining", e.categoryId)
        assertEquals("exp_dining_groceries", e.subCategoryId)
        assertEquals(FamilyModels.FAMILY_ACCOUNT_ID, e.accountId)
        assertFalse(e.isRecurring)
        assertNull(e.recurringPeriod)
        assertNull(e.recurringId)
        assertFalse(e.isAiScanned)
        assertNull(e.receiptUri)
        assertNull(e.transferToAccountId)
        assertNull(e.transferToAmount)
        val map = FamilyModels.transactionToMap(copy)
        assertEquals("exp_dining_groceries", map["subCategoryId"])
        assertEquals("baba", map["createdBy"])
    }

    @Test
    fun `family copy falls back for custom categories and skips transfers`() {
        val expense = FamilyModels.familyCopyOf(personal(category = "custom_cat_1", sub = "custom_sub_1"), "a", "anne")!!
        assertEquals("exp_general", expense.entity.categoryId)
        assertNull(expense.entity.subCategoryId)
        val income = FamilyModels.familyCopyOf(personal(type = TransactionType.INCOME, category = "custom_cat_2", sub = null), "b", "anne")!!
        assertEquals("inc_other", income.entity.categoryId)
        val builtInIncome = FamilyModels.familyCopyOf(personal(type = TransactionType.INCOME, category = "inc_salary", sub = "inc_salary_bonus_commission"), "c", "anne")!!
        assertEquals("inc_salary", builtInIncome.entity.categoryId)
        assertEquals("inc_salary_bonus_commission", builtInIncome.entity.subCategoryId)
        val customSubUnderBuiltIn = FamilyModels.familyCopyOf(personal(sub = "custom_sub_9"), "d", "anne")!!
        assertEquals("exp_dining", customSubUnderBuiltIn.entity.categoryId)
        assertNull(customSubUnderBuiltIn.entity.subCategoryId)
        assertNull(FamilyModels.familyCopyOf(personal(type = TransactionType.TRANSFER, category = "transfer", sub = null), "e", "anne"))
    }

    // ---------- Dönem başlangıcı ----------

    @Test
    fun `period start day is read only when it is a whole day between 1 and 28`() {
        assertEquals(15, FamilyModels.parsePeriodStartDay(15L))
        assertEquals(1, FamilyModels.parsePeriodStartDay(1))
        assertEquals(28, FamilyModels.parsePeriodStartDay(28.0))
        assertNull(FamilyModels.parsePeriodStartDay(null))
        assertNull(FamilyModels.parsePeriodStartDay(0L))
        assertNull(FamilyModels.parsePeriodStartDay(29L))
        assertNull(FamilyModels.parsePeriodStartDay(2.5))
        assertNull(FamilyModels.parsePeriodStartDay("5"))
        assertNull(FamilyModels.parsePeriodStartDay(Double.NaN))
    }

    @Test
    fun `household period start falls back to the personal day`() {
        val base = FamilyModels.newHouseholdMap("h1", "Ev", "anne", "Ayşe", "TRY", 5L)
        assertEquals(1, base["periodStartDay"])
        assertEquals(10, FamilyModels.householdFromMap("h1", base + ("periodStartDay" to 10L))!!.periodStartDay)
        val legacy = FamilyModels.householdFromMap("h1", base - "periodStartDay")!!
        assertNull(legacy.periodStartDay)
        assertEquals(20, legacy.periodStartDayOr(20))
        assertEquals(28, legacy.periodStartDayOr(31))
        assertNull(FamilyModels.householdFromMap("h1", base + ("periodStartDay" to 40L))!!.periodStartDay)
        assertEquals(10, household.copy(periodStartDay = 10).periodStartDayOr(20))
    }

    @Test
    fun `new household takes the creator's start day clamped to 1 to 28`() {
        assertEquals(15, FamilyModels.newHouseholdMap("h1", "Ev", "anne", "Ayşe", "TRY", 5L, 15)["periodStartDay"])
        assertEquals(28, FamilyModels.newHouseholdMap("h1", "Ev", "anne", "Ayşe", "TRY", 5L, 31)["periodStartDay"])
        assertEquals(1, FamilyModels.newHouseholdMap("h1", "Ev", "anne", "Ayşe", "TRY", 5L, 0)["periodStartDay"])
        assertEquals(15, FamilyModels.householdFromMap("h1", FamilyModels.newHouseholdMap("h1", "Ev", "anne", "Ayşe", "TRY", 5L, 15))!!.periodStartDay)
    }

    // ---------- Limitler ----------

    @Test
    fun `family budget keeps only expense limits and zero savings`() {
        val map = FamilyModels.budgetToMap(mapOf("exp_dining" to 3000.0, "inc_salary" to 5.0, "x" to 1.0, "exp_health" to 0.0))
        assertEquals(mapOf("exp_dining" to 3000.0), map["categoryLimits"])
        assertEquals(0.0, map["savingsTarget"])
        assertEquals(0.0, map["savingsCurrent"])
        assertEquals(mapOf("exp_dining" to 3000.0), FamilyModels.limitsFromMap(map))
        assertTrue(FamilyModels.limitsFromMap(null).isEmpty())
    }

    // ---------- Özet ----------

    @Test
    fun `summary totals this period by member and category in the family currency`() {
        val rates = ExchangeRates(base = "USD", rates = mapOf("TRY" to 40.0, "EUR" to 0.5), updatedAtMillis = 0L)
        val transactions = listOf(
            tx("a", 400.0, "anne"),
            tx("b", 10.0, "baba", currency = "USD", category = "exp_transport"),
            tx("c", 1000.0, "anne", type = TransactionType.INCOME, category = "inc_salary"),
            tx("d", 99.0, "anne", timestamp = millis(2026, Calendar.NOVEMBER, 10)),
            tx("e", 50.0, "eski", category = "exp_transport"),
            tx("f", 5.0, "baba", currency = "XXX")
        )
        val s = FamilyModels.summarize(
            transactions, household, mapOf("exp_dining" to 500.0, "exp_health" to 200.0), rates, december, calendarMonth
        )
        assertEquals("TRY", s.currency)
        assertEquals(400.0 + 400.0 + 50.0, s.expense, 1e-9)
        assertEquals(1000.0, s.income, 1e-9)
        assertEquals(1, s.unconvertedCount)

        assertEquals(listOf("anne", "baba", "cocuk", "eski"), s.members.map { it.uid })
        assertEquals(400.0, s.members[0].expense, 1e-9)
        assertEquals(1000.0, s.members[0].income, 1e-9)
        assertEquals(400.0, s.members[1].expense, 1e-9)
        assertEquals(0.0, s.members[2].expense, 1e-9)
        assertFalse(s.members[3].isCurrentMember)
        assertNull(s.members[3].name)

        val byId = s.categories.associateBy { it.categoryId }
        assertEquals(450.0, byId.getValue("exp_transport").spent, 1e-9)
        assertNull(byId.getValue("exp_transport").limit)
        assertEquals(400.0, byId.getValue("exp_dining").spent, 1e-9)
        assertEquals(0.8, byId.getValue("exp_dining").ratio!!, 1e-9)
        assertEquals(0.0, byId.getValue("exp_health").spent, 1e-9)
        assertEquals("exp_transport", s.categories.first().categoryId)
        assertEquals("exp_health", s.categories.last().categoryId)
        assertEquals(700.0, s.totalLimit, 1e-9)
    }

    @Test
    fun `summary without rates counts foreign records as unconverted`() {
        val s = FamilyModels.summarize(
            listOf(tx("a", 10.0, "anne", currency = "EUR"), tx("b", 20.0, "anne")),
            household, emptyMap(), null, december, calendarMonth
        )
        assertEquals(20.0, s.expense, 1e-9)
        assertEquals(1, s.unconvertedCount)
        assertTrue(s.categories.all { it.limit == null })
    }
    // ---------- Aile v3: eski üye adları, limit yetkisi, CSV ----------

    private val names = FamilyModels.NameLabels(
        unnamedMember = "Üye",
        formerMember = "Eski üye",
        formerNamed = { "$it (eski üye)" }
    )

    @Test
    fun `former members keep their stored name and broken entries are skipped`() {
        val h = FamilyModels.householdFromMap(
            "h",
            mapOf(
                "name" to "Ev", "ownerUid" to "a", "memberUids" to listOf("a", "b"),
                "memberNames" to mapOf("a" to "Ali", "b" to ""),
                "formerNames" to mapOf("c" to "Cem", "bad" to 5, 7 to "x", "blank" to "  ")
            )
        )!!
        assertEquals(mapOf("c" to "Cem", "blank" to "  "), h.formerNames)
        assertEquals("Ali", h.displayNameOf("a", names))
        assertEquals("Üye", h.displayNameOf("b", names))
        assertEquals("Cem (eski üye)", h.displayNameOf("c", names))
        assertEquals("Eski üye", h.displayNameOf("blank", names))
        assertEquals("Eski üye", h.displayNameOf("z", names))
        // Alanı olmayan (eski) aile belgesi: eski üye adı yok.
        assertEquals(emptyMap<String, String>(), household.formerNames)
        // Geri dönen üye güncel adıyla görünür.
        val back = h.copy(memberUids = h.memberUids + "c", memberNames = h.memberNames + ("c" to "Cem K"))
        assertEquals("Cem K", back.displayNameOf("c", names))
    }

    @Test
    fun `former name to keep is trimmed and respects the 50 entry limit`() {
        val h = household.copy(memberNames = household.memberNames + ("baba" to "  Mehmet  "))
        assertEquals("Mehmet", FamilyModels.formerNameToKeep(h, "baba"))
        assertNull(FamilyModels.formerNameToKeep(h, "cocuk"))
        assertNull(FamilyModels.formerNameToKeep(h, "yok"))
        assertEquals(100, FamilyModels.formerNameToKeep(h.copy(memberNames = mapOf("baba" to "x".repeat(150))), "baba")!!.length)

        val full = h.copy(formerNames = (0 until FamilyModels.MAX_FORMER_NAMES).associate { "u$it" to "X" })
        assertNull(FamilyModels.formerNameToKeep(full, "baba"))
        val alreadyThere = full.copy(formerNames = full.formerNames - "u0" + ("baba" to "eski"))
        assertEquals(FamilyModels.MAX_FORMER_NAMES, alreadyThere.formerNames.size)
        assertEquals("Mehmet", FamilyModels.formerNameToKeep(alreadyThere, "baba"))
        assertEquals("formerNames.baba", FamilyModels.formerNameField("baba"))
    }

    @Test
    fun `only the admin can edit family limits`() {
        assertTrue(household.canEditLimits("anne"))
        assertFalse(household.canEditLimits("baba"))
        assertFalse(household.canEditLimits("eski"))
        assertFalse(household.copy(ownerUid = "").canEditLimits(""))
    }

    private val csvLabels = FamilyModels.CsvLabels(
        header = listOf("Tarih", "Tür", "Başlık", "Kategori", "Alt kategori", "Tutar", "Para birimi", "Not", "Ekleyen"),
        income = "Gelir",
        expense = "Gider",
        names = names,
        categoryName = { mapOf("exp_dining" to "Yeme & İçme", "inc_salary" to "Maaş")[it] ?: it },
        subCategoryName = { if (it == "exp_dining_cafes") "Kafe" else it }
    )

    @Test
    fun `family csv has header, date order, escaping, amounts and creator names`() {
        val h = household.copy(formerNames = mapOf("eski" to "Cem"))
        val market = tx("2", 12.5, "baba", timestamp = millis(2026, Calendar.DECEMBER, 5)).let {
            it.copy(entity = it.entity.copy(title = "Market \"büyük\"", subCategoryId = "exp_dining_cafes", note = "a;b"))
        }
        val salary = tx("1", 1000.0, "eski", type = TransactionType.INCOME, category = "inc_salary", timestamp = millis(2026, Calendar.DECEMBER, 1))
        val csv = FamilyModels.familyCsv(h, listOf(market, salary), csvLabels)
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals("\"Tarih\";\"Tür\";\"Başlık\";\"Kategori\";\"Alt kategori\";\"Tutar\";\"Para birimi\";\"Not\";\"Ekleyen\"", lines[0])
        assertEquals("\"2026-12-01\";\"Gelir\";\"Kayıt 1\";\"Maaş\";\"\";\"1000\";\"TRY\";\"\";\"Cem (eski üye)\"", lines[1])
        assertEquals(
            "\"2026-12-05\";\"Gider\";\"Market \"\"büyük\"\"\";\"Yeme & İçme\";\"Kafe\";\"12,5\";\"TRY\";\"a;b\";\"Mehmet\"",
            lines[2]
        )
        // Kayıt yoksa yalnızca başlık satırı.
        assertEquals(lines[0], FamilyModels.familyCsv(h, emptyList(), csvLabels))
    }

    @Test
    fun `csv amounts use a decimal comma without grouping or exponent`() {
        assertEquals("12,5", FamilyModels.csvAmount(12.5))
        assertEquals("1000", FamilyModels.csvAmount(1000.0))
        assertEquals("10000000", FamilyModels.csvAmount(1.0E7))
        assertEquals("0,01", FamilyModels.csvAmount(0.01))
        assertEquals("0", FamilyModels.csvAmount(0.0))
        assertEquals("0", FamilyModels.csvAmount(Double.NaN))
    }
}
