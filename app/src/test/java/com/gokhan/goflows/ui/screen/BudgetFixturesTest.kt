package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.data.reminders.UpcomingPayments
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.Locale

/**
 * Üç platformun ortak bütçe test verisi (`testdata/budget-fixtures.json`, Flows_Web, Flows_iOS ve
 * Flows_Android'de aynı içerik). Android referanstır: buradaki saf hesaplar (computeMonthBudgetSnapshot,
 * UpcomingPayments.compute, pendingRecurringOccurrences) verinin beklenen değerlerini vermelidir.
 * Zamanlar yerel saat dizesidir ("yyyy-MM-dd HH:mm") ve testin çalıştığı saat diliminde yorumlanır.
 */
class BudgetFixturesTest {

    @After
    fun resetPeriod() {
        BudgetPeriod.startDay = 1
    }

    private fun loadFixtureText(): String {
        val url = javaClass.classLoader?.getResource(RESOURCE)
            ?: error("$RESOURCE test kaynaklarında bulunamadı")
        return url.readText(Charsets.UTF_8)
    }

    @Test
    fun `ortak bütçe test verisi Android hesaplarıyla aynı sonucu verir`() {
        val root = Json.parseToJsonElement(loadFixtureText()).jsonObject
        val cases = root.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue("Test verisinde vaka yok", cases.isNotEmpty())

        val failures = mutableListOf<String>()
        cases.forEach { case -> failures += runCase(case) }
        if (failures.isNotEmpty()) fail("Ortak bütçe test verisiyle farklar:\n" + failures.joinToString("\n"))
    }

    @Test
    fun `testdata kopyası test kaynağıyla aynıdır`() {
        // Gradle birim testleri modül klasöründe (app/) çalışır; bulunamazsa (başka çalıştırıcı) atlanır.
        val copy = listOf(File("../testdata/$RESOURCE"), File("testdata/$RESOURCE")).firstOrNull { it.isFile } ?: return
        assertEquals("testdata/$RESOURCE ile app/src/test/resources/$RESOURCE aynı olmalı", copy.readText(Charsets.UTF_8), loadFixtureText())
    }

    private fun runCase(case: JsonObject): List<String> {
        val name = case.str("name") ?: "?"
        val out = mutableListOf<String>()
        BudgetPeriod.startDay = case.int("budgetStartDay") ?: 1
        val now = parseLocal(case.str("now") ?: error("$name: now yok"))
        val transactions = case.getValue("transactions").jsonArray.map { toTransaction(it.jsonObject) }
        val contributions = case["contributions"]?.jsonArray.orEmpty().map { toContribution(it.jsonObject) }
        val expected = case.getValue("expected").jsonObject

        // Bütçe özeti: now anının ait olduğu dönem.
        val (year, month) = yearMonthOf(now)
        val snapshot = computeMonthBudgetSnapshot(transactions, contributions, year, month, nowMillis = now)
        val actual = mapOf(
            "income" to snapshot.income,
            "expense" to snapshot.fixedExpense + snapshot.variableExpense,
            "unpaidCount" to snapshot.unpaidRecurringCount.toDouble(),
            "unpaidReserve" to snapshot.unpaidRecurringReserve,
            "savingsFromBudget" to snapshot.savingsAllocated,
            "safeToSpend" to snapshot.safeToSpend
        )
        expected["snapshot"]?.jsonObject?.forEach { (field, value) ->
            val want = value.jsonPrimitive.doubleOrNull ?: return@forEach
            val got = actual[field]
            if (got == null) {
                out += "$name: snapshot.$field Android'de karşılığı yok"
            } else if (kotlin.math.abs(got - want) > TOLERANCE) {
                out += "$name: snapshot.$field Android=$got veri=$want"
            }
        }

        // Yaklaşan ödemeler (gösterge paneli ile aynı girdi).
        val horizon = case.int("horizonDays") ?: 7
        val upcoming = UpcomingPayments.compute(transactions.toRecurringRecords(), horizon, now, BudgetPeriod.startDay)
            .map { it.key to dayString(it.dueMillis) }
        val wantUpcoming = expected["upcoming"]?.jsonArray.orEmpty().map {
            val o = it.jsonObject
            (o.str("key") ?: "") to (o.str("due") ?: "")
        }
        if (upcoming != wantUpcoming) out += "$name: upcoming Android=$upcoming veri=$wantUpcoming"

        // Otomatik işlenecek tekrar kayıtları (silinmiş liste boş).
        val auto = pendingRecurringOccurrences(transactions, now).map { it.id }.sorted()
        val wantAuto = expected["autoRecordIds"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }.sorted()
        if (auto != wantAuto) out += "$name: autoRecordIds Android=$auto veri=$wantAuto"
        return out
    }

    private fun toTransaction(o: JsonObject): TransactionItem {
        val type = when (o.str("type")) {
            "INCOME" -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }
        val category = TransactionCategory.fromId(o.str("categoryId"))
            ?: if (type == TransactionType.INCOME) TransactionCategory.SALARY else TransactionCategory.HOUSING
        val frequency = when (o.str("recurringPeriod")) {
            "DAILY" -> RecurringFrequency.DAILY
            "WEEKLY" -> RecurringFrequency.WEEKLY
            else -> RecurringFrequency.MONTHLY
        }
        return TransactionItem(
            id = o.str("id") ?: error("işlem kimliği yok"),
            title = o.str("id").orEmpty(),
            amount = o.double("amount") ?: 0.0,
            type = type,
            category = category,
            timestampMillis = parseLocal(o.str("timestamp") ?: error("işlem zamanı yok")),
            isRecurring = o.bool("isRecurring") ?: false,
            recurringFrequency = frequency,
            recurringDayOfWeek = o.int("recurringDayOfWeek") ?: 1,
            recurringDayOfMonth = o.int("recurringDayOfMonth") ?: 1,
            recurringId = o.str("recurringId"),
            currencyCode = "TRY"
        )
    }

    private fun toContribution(o: JsonObject) = SavingsContribution(
        id = o.str("id") ?: "c",
        amount = o.double("amount") ?: 0.0,
        timestampMillis = parseLocal(o.str("timestamp") ?: error("katkı zamanı yok")),
        // Bulutta alan yoksa true sayılır.
        fromBudget = o.bool("fromBudget") ?: true
    )

    private fun JsonObject.prim(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
    private fun JsonObject.str(key: String): String? = prim(key)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = prim(key)?.intOrNull
    private fun JsonObject.double(key: String): Double? = prim(key)?.doubleOrNull
    private fun JsonObject.bool(key: String): Boolean? = prim(key)?.booleanOrNull

    /** "yyyy-MM-dd HH:mm" → testin saat dilimindeki yerel an. */
    private fun parseLocal(text: String): Long {
        val match = LOCAL_TIME.matchEntire(text.trim()) ?: error("Geçersiz zaman: $text")
        val (y, mo, d, h, mi) = match.destructured
        return Calendar.getInstance().apply {
            clear()
            set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt())
        }.timeInMillis
    }

    private fun dayString(millis: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    private companion object {
        const val RESOURCE = "budget-fixtures.json"
        const val TOLERANCE = 0.005
        val LOCAL_TIME = Regex("""(\d{4})-(\d{2})-(\d{2}) (\d{2}):(\d{2})""")
    }
}
