package com.gokhan.goflows.data.prices

import com.gokhan.goflows.data.prices.MarketPrices.CreditState
import com.gokhan.goflows.data.prices.MarketPrices.IndexEntry
import com.gokhan.goflows.data.prices.MarketPrices.LabelOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MarketPricesTest {

    private fun utc(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, hour, 0, 0)
        }.timeInMillis

    private val now = utc(2026, 12, 17)
    private val day = MarketPrices.DAY_MS

    // ---------- Ürün anahtarı (spec deneme vektörleri) ----------

    @Test
    fun `productKey spec vectors`() {
        assertEquals("sut-1-l", MarketPrices.productKey("SÜT 1 LT"))
        assertEquals("sut-1-l", MarketPrices.productKey("Süt 1L"))
        assertEquals("yumurta-10-li", MarketPrices.productKey("YUMURTA 10LU"))
        assertEquals("yumurta-10-li", MarketPrices.productKey("Yumurta 10'lu"))
        assertEquals("zeytinyagi-2-l", MarketPrices.productKey("ZEYTİNYAĞI 2L"))
        assertEquals("cay-1000-g", MarketPrices.productKey("Çay 1000 gr"))
        assertEquals("irmik", MarketPrices.productKey("IRMIK"))
        assertEquals("pinar-sut-1-5-l", MarketPrices.productKey("Pınar Süt 1,5 Lt"))
        assertNull(MarketPrices.productKey("  "))
    }

    @Test
    fun `productKey maps units, drops x and folds accents`() {
        assertEquals("un-5-kg", MarketPrices.productKey("UN 5 KİLO"))
        assertEquals("deterjan-3-adet", MarketPrices.productKey("Deterjan 3 adt"))
        assertEquals("kola-6-1-l", MarketPrices.productKey("Kola 6 x 1 litre"))
        assertEquals("cafe-creme", MarketPrices.productKey("Café Crème"))
        assertEquals("peynir-500-g", MarketPrices.productKey("PEYNİR 500GRM"))
        assertNull(MarketPrices.productKey("***"))
        assertNull(MarketPrices.productKey(null))
    }

    @Test
    fun `productKey cuts at the last whole token within 80 chars`() {
        val name = (1..30).joinToString(" ") { "urun$it" }
        val key = MarketPrices.productKey(name)!!
        assertTrue(key.length <= 80)
        assertFalse(key.endsWith("-"))
        // "urun1" rakam geçişinde bölünür: urun-1-urun-2-…; son parça yarım kalmaz.
        assertTrue(key.startsWith("urun-1-urun-2-urun-3"))
        assertTrue(key.endsWith("-urun") || key.last().isDigit())
        assertTrue(key.length > 80 - "-urun-30".length)
        assertTrue(MarketPrices.isValidSlug(key, 80))
    }

    @Test
    fun `chainKey uses known id or x- prefix within 40 chars`() {
        assertEquals("bim", MarketPrices.chainKey("bim", "BİM Birleşik Mağazalar"))
        assertEquals("x-kardesler-market", MarketPrices.chainKey(null, "Kardeşler Market"))
        val long = MarketPrices.chainKey(null, "Çok Uzun Adlı Mahalle Bakkalı ve Şarküteri Gıda Ticaret")!!
        assertTrue(long.length <= 40)
        assertTrue(long.startsWith("x-"))
        assertTrue(MarketPrices.isValidSlug(long, 40))
        assertNull(MarketPrices.chainKey(null, "  "))
        assertNull(MarketPrices.chainKey(null, null))
        assertEquals("bim__sut-1-l", MarketPrices.indexKey("bim", "sut-1-l"))
    }

    @Test
    fun `chain display names`() {
        assertEquals("ŞOK", MarketPrices.chainDisplayName("sok"))
        assertEquals("Tarım Kredi", MarketPrices.chainDisplayName("tarim-kredi"))
        assertEquals("Lidl", MarketPrices.chainDisplayName("lidl"))
        assertEquals("Kardeşler", MarketPrices.chainDisplayName("x-kardesler", "Kardeşler"))
        assertEquals("Kardesler Market", MarketPrices.chainDisplayName("x-kardesler-market"))
        assertEquals(13, MarketPrices.TR_CHAINS.size)
    }

    @Test
    fun `report id is 20 alphanumeric characters`() {
        val id = MarketPrices.newReportId()
        assertEquals(20, id.length)
        assertTrue(Regex("^[A-Za-z0-9]{20}$").matches(id))
    }

    // ---------- Gün / ay anahtarları ----------

    @Test
    fun `utc day and month keys`() {
        assertEquals(now / day, MarketPrices.dayIndex(now))
        assertEquals(202612L, MarketPrices.monthKey(now))
        assertEquals(202701L, MarketPrices.monthKey(utc(2027, 1, 1, 0)))
        // 31 Aralık 23:30 UTC hâlâ Aralık (yerel saat dilimi etkilemez).
        assertEquals(202612L, MarketPrices.monthKey(utc(2026, 12, 31, 23) + 30 * 60_000))
    }

    // ---------- Kalan hak ve harcama ----------

    @Test
    fun `balance counts this month's free scans plus earned`() {
        val state = CreditState(earned = 5, spent = 2, monthKey = 202612, monthUsed = 3)
        val b = MarketPrices.balance(state, now, free = 10)
        assertEquals(7L, b.freeLeft)
        assertEquals(3L, b.earnedLeft)
        assertEquals(10L, b.total)
        assertTrue(b.canScan)
        // Yeni ayda ücretsiz haklar yenilenir.
        assertEquals(10L, MarketPrices.balance(state, utc(2027, 1, 2), free = 10).freeLeft)
        // Belge yoksa sıfırlarla başlanır.
        assertEquals(10L, MarketPrices.balance(null, now, free = 10).total)
        // Sınırsız.
        assertTrue(MarketPrices.balance(state, now, free = null).unlimited)
    }

    @Test
    fun `spend uses free scans first, then earned, then nothing`() {
        val start = CreditState(earned = 1, spent = 0, monthKey = 202611, monthUsed = 10, dayIndex = 5, dayLabels = 2, lastLabelKey = "bim__sut-1-l")
        val first = MarketPrices.afterSpend(start, now, free = 2)!!
        assertEquals(202612L, first.monthKey)
        assertEquals(1L, first.monthUsed)
        assertEquals(0L, first.spent)
        // Diğer alanlar aynen kalır.
        assertEquals(5L, first.dayIndex)
        assertEquals(2L, first.dayLabels)
        assertEquals("bim__sut-1-l", first.lastLabelKey)

        val second = MarketPrices.afterSpend(first, now, free = 2)!!
        assertEquals(2L, second.monthUsed)
        val third = MarketPrices.afterSpend(second, now, free = 2)!!
        assertEquals(2L, third.monthUsed)
        assertEquals(1L, third.spent)
        assertNull(MarketPrices.afterSpend(third, now, free = 2))
        assertFalse(MarketPrices.balance(third, now, free = 2).canScan)
        // Sınırsızda sayaç yazılmaz.
        assertNull(MarketPrices.afterSpend(start, now, free = null))
    }

    @Test
    fun `spend never moves month key backwards`() {
        val future = CreditState(earned = 1, monthKey = 202701, monthUsed = 10)
        val spent = MarketPrices.afterSpend(future, now, free = 10)!!
        assertEquals(202701L, spent.monthKey)
        assertEquals(1L, spent.spent)
    }

    // ---------- Hak kazanma kararı ----------

    private fun index(price: Double, lastAt: Long? = now - day, currency: String = "TRY") = IndexEntry(
        key = "bim__sut-1-l", chain = "bim", productKey = "sut-1-l", productName = "Süt 1 L", storeName = null,
        price = price, currency = currency, observedAt = now - day, lastAt = lastAt, count = 3
    )

    @Test
    fun `in band rules`() {
        assertTrue(MarketPrices.inBand(null, 30.0, "TRY", now))
        assertTrue(MarketPrices.inBand(index(30.0), 15.0, "TRY", now))
        assertTrue(MarketPrices.inBand(index(30.0), 60.0, "TRY", now))
        assertFalse(MarketPrices.inBand(index(30.0), 60.01, "TRY", now))
        assertFalse(MarketPrices.inBand(index(30.0), 14.99, "TRY", now))
        assertFalse(MarketPrices.inBand(index(30.0), 30.0, "EUR", now))
        // 30 günden eski kayıt her fiyatla güncellenir.
        assertTrue(MarketPrices.inBand(index(30.0, lastAt = now - 31 * day), 90.0, "TRY", now))
    }

    @Test
    fun `earn decision and outcome priority`() {
        val today = now / day
        val fresh = MarketPrices.decideEarn(null, null, null, 30.0, "TRY", now)
        assertTrue(fresh.earn)
        assertEquals(LabelOutcome.EARNED, MarketPrices.outcomeOf(fresh))

        val dup = MarketPrices.decideEarn(index(30.0), now - 3 * day, null, 31.0, "TRY", now)
        assertTrue(dup.duplicate)
        assertEquals(LabelOutcome.DUPLICATE, MarketPrices.outcomeOf(dup))
        assertFalse(MarketPrices.decideEarn(index(30.0), now - 8 * day, null, 31.0, "TRY", now).duplicate)

        val full = CreditState(dayIndex = today, dayLabels = 10)
        val daily = MarketPrices.decideEarn(null, null, full, 30.0, "TRY", now)
        assertTrue(daily.dailyFull)
        assertEquals(LabelOutcome.DAILY_FULL, MarketPrices.outcomeOf(daily))
        // Dünün sayacı bugün sınır sayılmaz.
        assertFalse(MarketPrices.decideEarn(null, null, full.copy(dayIndex = today - 1), 30.0, "TRY", now).dailyFull)

        val outlier = MarketPrices.decideEarn(index(30.0), null, null, 90.0, "TRY", now)
        assertFalse(outlier.inBand)
        assertEquals(LabelOutcome.OUTLIER, MarketPrices.outcomeOf(outlier))
        // Hem tekrar hem aralık dışı: tekrar mesajı önce gelir.
        assertEquals(LabelOutcome.DUPLICATE, MarketPrices.outcomeOf(MarketPrices.decideEarn(index(30.0), now, null, 90.0, "TRY", now)))
    }

    @Test
    fun `earn state increments day labels on the same utc day`() {
        val today = now / day
        val earned = MarketPrices.afterEarn(CreditState(earned = 2, spent = 1, dayIndex = today, dayLabels = 4, monthKey = 202612, monthUsed = 3), now, "a101__un-5-kg")
        assertEquals(3L, earned.earned)
        assertEquals(1L, earned.spent)
        assertEquals(5L, earned.dayLabels)
        assertEquals(today, earned.dayIndex)
        assertEquals(202612L, earned.monthKey)
        assertEquals(3L, earned.monthUsed)
        assertEquals("a101__un-5-kg", earned.lastLabelKey)
        val nextDay = MarketPrices.afterEarn(earned, now + day, "bim__un-5-kg")
        assertEquals(1L, nextDay.dayLabels)
        assertEquals(today + 1, nextDay.dayIndex)
    }

    // ---------- Raporlar ----------

    @Test
    fun `build report validates fields and keeps store name only for other chains`() {
        val r = MarketPrices.buildReport("id1", " Süt  1 LT ", 32.499, "TRY", "bim", "BİM", "label", now)!!
        assertEquals("Süt 1 LT", r.productName)
        assertEquals("sut-1-l", r.productKey)
        assertEquals(32.5, r.price, 0.0)
        assertNull(r.storeName)
        assertEquals("bim__sut-1-l", r.indexKey)
        assertEquals("Köşe Bakkal", MarketPrices.buildReport("id2", "Süt", 10.0, "TRY", "x-kose-bakkal", "Köşe Bakkal", "label", now)!!.storeName)
        assertNull(MarketPrices.buildReport("id3", "Süt", 0.0, "TRY", "bim", null, "label", now))
        assertNull(MarketPrices.buildReport("id4", "Süt", 1_000_000.0, "TRY", "bim", null, "label", now))
        assertNull(MarketPrices.buildReport("id5", "!!!", 10.0, "TRY", "bim", null, "label", now))
        assertNull(MarketPrices.buildReport("id6", "Süt", 10.0, "tl", "bim", null, "label", now))
        assertNull(MarketPrices.buildReport("id7", "Süt", 10.0, "TRY", "Bim Market", null, "label", now))
    }

    @Test
    fun `receipt reports use price label, unit price and skip deposits`() {
        var n = 0
        val reports = MarketPrices.receiptReports(
            lines = listOf(
                MarketPrices.ReceiptLine("SUT", "SÜT 1 LT", 32.5, null, null, false),
                MarketPrices.ReceiptLine("DOMATES", null, 49.88, 1.25, 39.9, false),
                MarketPrices.ReceiptLine("SU", "SU 0,5 LT", 30.0, 3.0, null, false),
                MarketPrices.ReceiptLine("DEPOZITO", null, 1.0, null, null, true),
                MarketPrices.ReceiptLine("INDIRIM", null, -5.0, null, null, false),
                MarketPrices.ReceiptLine("SUT", "SÜT 1LT", 32.5, null, null, false)
            ),
            chain = "migros", currency = "TRY", observedAt = now, newId = { "r${n++}" }
        )
        assertEquals(listOf("sut-1-l", "domates", "su-0-5-l"), reports.map { it.productKey })
        assertEquals(listOf(32.5, 39.9, 10.0), reports.map { it.price })
        assertTrue(reports.all { it.source == "receipt" && it.chain == "migros" && it.storeName == null && it.observedAt == now })
    }

    @Test
    fun `receipt reports are capped at 30`() {
        val lines = (1..40).map { MarketPrices.ReceiptLine("URUN $it", null, 10.0 + it, null, null, false) }
        assertEquals(30, MarketPrices.receiptReports(lines, "bim", "TRY", now).size)
    }

    // ---------- Firestore alanları ----------

    @Test
    fun `firestore maps follow the rules' field lists and types`() {
        val r = MarketPrices.buildReport("abc123DEF456ghi789JK", "Süt 1 LT", 32.5, "TRY", "bim", null, "label", now)!!
        val report = MarketPrices.reportToMap(r)
        assertEquals(
            setOf("id", "productKey", "productName", "price", "currency", "chain", "storeName", "city", "source", "observedAt", "tokens"),
            report.keys
        )
        assertNull(report["city"])
        assertEquals(listOf("202612:sut"), report["tokens"])
        assertTrue(report["observedAt"] is Long)
        assertTrue(report["price"] is Double)

        val index = MarketPrices.indexToMap(r, 4)
        assertEquals(
            setOf("key", "chain", "productKey", "productName", "storeName", "price", "currency", "lastReportId", "observedAt", "count"),
            index.keys
        )
        assertEquals("bim__sut-1-l", index["key"])
        assertEquals(r.id, index["lastReportId"])
        assertEquals(4L, index["count"])
        // İndeks alanları rapora birebir eşit olmalı (kurallar karşılaştırır).
        for (field in listOf("chain", "productKey", "productName", "storeName", "price", "currency", "observedAt")) {
            assertEquals(field, report[field], index[field])
        }

        val state = MarketPrices.CreditState(1, 0, 20439, 1, 202612, 2, "bim__sut-1-l")
        val map = MarketPrices.creditStateToMap(state)
        assertEquals(setOf("earned", "spent", "dayIndex", "dayLabels", "monthKey", "monthUsed", "lastLabelKey"), map.keys)
        assertTrue(map.values.filterNot { it is String }.all { it is Long })
        assertEquals(state, MarketPrices.creditStateFromMap(map))
        assertNull(MarketPrices.creditStateFromMap(null))
    }

    @Test
    fun `index entry parsing`() {
        val e = MarketPrices.indexEntryFromMap(
            "bim__sut-1-l",
            mapOf("chain" to "bim", "productKey" to "sut-1-l", "productName" to "Süt 1 L", "storeName" to null,
                "price" to 30L, "currency" to "TRY", "observedAt" to now, "count" to 3L),
            lastAtMillis = now
        )!!
        assertEquals(30.0, e.price, 0.0)
        assertEquals(3L, e.count)
        assertEquals(now, e.lastAt)
        assertNull(MarketPrices.indexEntryFromMap("x", mapOf("chain" to "bim"), null))
    }

    // ---------- Gösterim ----------

    private fun entry(chain: String, price: Double, ageDays: Long = 1, currency: String = "TRY", key: String = "sut-1-l") = IndexEntry(
        key = "${chain}__$key", chain = chain, productKey = key, productName = "Süt 1 L", storeName = null,
        price = price, currency = currency, observedAt = now - ageDays * day, lastAt = now - ageDays * day, count = 1
    )

    @Test
    fun `visible entries drop old, other currency and median outliers`() {
        val entries = listOf(
            entry("bim", 30.0), entry("a101", 32.0), entry("sok", 29.0),
            entry("migros", 120.0), entry("file", 5.0),
            entry("metro", 10.0, ageDays = 91), entry("lidl", 1.5, currency = "EUR")
        )
        val visible = MarketPrices.visibleEntries(entries, now, "TRY")
        assertEquals(listOf("sok", "bim", "a101"), visible.map { it.chain })
        // İki zincirde medyan elemesi yapılmaz.
        assertEquals(listOf("file", "migros"), MarketPrices.visibleEntries(listOf(entry("migros", 120.0), entry("file", 5.0)), now, "TRY").map { it.chain })
        // Tercih edilen birimde kayıt yoksa en çok geçen birim seçilir.
        assertEquals(listOf("lidl"), MarketPrices.visibleEntries(listOf(entry("lidl", 1.5, currency = "EUR")), now, "TRY").map { it.chain })
        assertTrue(MarketPrices.visibleEntries(listOf(entry("bim", 30.0, ageDays = 100)), now, "TRY").isEmpty())
    }

    @Test
    fun `group by product keeps requested order`() {
        val entries = listOf(entry("bim", 30.0), entry("a101", 28.0), entry("bim", 12.0, key = "un-1-kg"))
        val groups = MarketPrices.groupByProduct(entries, now, "TRY", order = listOf("un-1-kg", "sut-1-l", "yok"))
        assertEquals(listOf("un-1-kg", "sut-1-l"), groups.map { it.productKey })
        assertEquals("a101", groups[1].cheapest!!.chain)
    }

    @Test
    fun `days ago and search prefix`() {
        assertEquals(0L, MarketPrices.daysAgo(now - 3_600_000, now))
        assertEquals(3L, MarketPrices.daysAgo(now - 3 * day - 1, now))
        assertEquals(0L, MarketPrices.daysAgo(now + day, now))
        assertEquals("sut", MarketPrices.searchPrefix("Süt"))
        assertNull(MarketPrices.searchPrefix(" - "))
        assertEquals(20.0, MarketPrices.median(listOf(10.0, 30.0)), 0.0)
    }

    // ---------- EK 2: arama kelimeleri, şehir, havuz anahtarları ----------

    @Test
    fun `search words spec examples`() {
        assertEquals(listOf("pinar", "sut", "yagli"), MarketPrices.searchWords("PINAR SUT 1L YAGLI"))
        assertEquals(listOf("sut"), MarketPrices.searchWords("Süt"))
        assertEquals(listOf("yumurta"), MarketPrices.searchWords("Yumurta 10'lu"))
        assertEquals(listOf("ekmek"), MarketPrices.searchWords("Ekmek 350 gr"))
        assertEquals(listOf("su"), MarketPrices.searchWords("Su 5 L"))
        // Tekrarlar atılır, en çok 8 kelime; tek harfler ve birimler atılır.
        assertEquals(listOf("cay"), MarketPrices.searchWords("ÇAY çay 1 KG x"))
        assertEquals(8, MarketPrices.searchWords("aa bb cc dd ee ff gg hh ii jj").size)
        assertTrue(MarketPrices.searchWords("  1 L ").isEmpty())
        assertTrue(MarketPrices.searchWords(null).isEmpty())
    }

    @Test
    fun `city key and month key`() {
        assertEquals("istanbul", MarketPrices.cityKey("İstanbul"))
        assertEquals("izmir", MarketPrices.cityKey("İZMİR"))
        assertNull(MarketPrices.cityKey(""))
        assertNull(MarketPrices.cityKey("   "))
        assertNull(MarketPrices.cityKey(null))
        assertEquals(202612L, MarketPrices.monthKey(utc(2026, 12, 17)))
        assertEquals(202601L, MarketPrices.monthKey(utc(2026, 1, 1, 0)))
        assertEquals(202512L, MarketPrices.previousMonthKey(202601))
        assertEquals(202611L, MarketPrices.previousMonthKey(202612))
    }

    @Test
    fun `price tokens spec example`() {
        assertEquals(
            listOf("202612:pin", "202612:istanbul:pin", "202612:sut", "202612:istanbul:sut", "202612:yag", "202612:istanbul:yag"),
            MarketPrices.priceTokens("PINAR SUT 1L YAGLI", "İstanbul", utc(2026, 12, 5))
        )
        assertEquals(listOf("202612:su"), MarketPrices.priceTokens("Su 5 L", null, now))
        assertEquals(listOf("202612:sut"), MarketPrices.priceTokens("Süt", "  ", now))
        // Gözlem ayı kullanılır.
        assertEquals(listOf("202611:ekm"), MarketPrices.priceTokens("Ekmek 350 gr", null, utc(2026, 11, 30)))
        // Aynı kök bir kez.
        assertEquals(listOf("202612:yog"), MarketPrices.priceTokens("Yoğurt yoğurtlu", null, now))
    }

    @Test
    fun `match word spec examples`() {
        assertTrue(MarketPrices.matchWord("sut", "sut"))
        assertTrue(MarketPrices.matchWord("yogurt", "yogrt"))
        assertTrue(MarketPrices.matchWord("yog", "yogurt"))
        assertFalse(MarketPrices.matchWord("sut", "sucuk"))
        assertTrue(MarketPrices.matchWord("peynir", "pynr"))
        assertTrue(MarketPrices.matchWord("su", "sut"))
        // İlk harf farklıysa kısaltma sayılmaz; kısa belge kelimesi ön ek olamaz.
        assertFalse(MarketPrices.matchWord("ayran", "yran"))
        assertFalse(MarketPrices.matchWord("sut", "su"))
        assertTrue(MarketPrices.matchesQuery(listOf("pinar", "sut"), "PINAR SUT 1L YAGLI"))
        assertFalse(MarketPrices.matchesQuery(listOf("pinar", "ayran"), "PINAR SUT 1L YAGLI"))
        assertFalse(MarketPrices.matchesQuery(emptyList(), "Süt"))
    }

    @Test
    fun `report carries city and tokens, no search word means no report`() {
        val r = MarketPrices.buildReport("id1", "Pınar Süt 1 L", 40.0, "TRY", "migros", null, "voice", now, city = " İstanbul ")!!
        assertEquals("İstanbul", r.city)
        assertEquals(
            listOf("202612:pin", "202612:istanbul:pin", "202612:sut", "202612:istanbul:sut"),
            r.tokens
        )
        val map = MarketPrices.reportToMap(r)
        assertEquals("İstanbul", map["city"])
        assertEquals("voice", map["source"])
        assertEquals(r.tokens, map["tokens"])
        assertNull(MarketPrices.buildReport("id2", "X 5", 10.0, "TRY", "bim", null, "receipt", now))
        assertEquals("a".repeat(40), MarketPrices.cleanCity("a".repeat(50)))
        assertNull(MarketPrices.cleanCity("  "))
    }

    @Test
    fun `search plan uses longest word stem, this and last month, city first`() {
        val plan = MarketPrices.searchPlan("pınar süt", "İstanbul", utc(2026, 1, 10))!!
        assertEquals(listOf("pinar", "sut"), plan.words)
        assertEquals(listOf("202601:istanbul:pin", "202512:istanbul:pin"), plan.cityTokens)
        assertEquals(listOf("202601:pin", "202512:pin"), plan.globalTokens)
        assertNull(MarketPrices.searchPlan("süt", null, now)!!.cityTokens)
        assertNull(MarketPrices.searchPlan(" 1 L ", null, now))
    }

    private fun pool(id: String, name: String, chain: String, price: Double, ageDays: Long, city: String? = null) =
        MarketPrices.PoolPrice(id, MarketPrices.productKey(name)!!, name, price, "TRY", chain, null, city, "receipt", now - ageDays * day)

    @Test
    fun `search rows filter, dedupe, keep newest per chain and sort by price`() {
        val poolPrices = listOf(
            pool("p1", "PINAR SUT 1L YAGLI", "bim", 40.0, 2),
            pool("p2", "PINAR SUT 1L YAGLI", "bim", 38.0, 5),       // aynı zincir+ürün, daha eski → atılır
            pool("p3", "Pınar Süt 1 L Yağlı", "migros", 45.0, 1),
            pool("p4", "Sucuk", "a101", 10.0, 1),                    // eşleşmez
            pool("p5", "Süt 1 L", "sok", 30.0, 31),                  // 30 günden eski
            pool("own", "Süt 1 L", "a101", 35.0, 3)
        )
        val local = listOf(
            MarketPrices.LocalPriceItem("own", "A101", "a101", "Süt 1 L", 35.0, "TRY", now - 3 * day, "receipt"),
            MarketPrices.LocalPriceItem("l2", "Köşe Bakkal", null, "Süt", 33.0, "TRY", now - day, "voice"),
            MarketPrices.LocalPriceItem("l3", "Migros", "migros", "Süt", 20.0, "TRY", now - 40 * day, "voice")
        )
        val rows = MarketPrices.searchRows(listOf("sut"), poolPrices, local, now)
        assertEquals(listOf("l2", "own", "p1", "p3"), rows.map { it.id })
        assertEquals(listOf(true, true, false, false), rows.map { it.mine })
        assertEquals("x-kose-bakkal", rows[0].chain)
        assertEquals("Köşe Bakkal", rows[0].chainLabel)
        assertEquals("BİM", rows[2].chainLabel)
        assertTrue(MarketPrices.searchRows(emptyList(), poolPrices, local, now).isEmpty())
        assertTrue(MarketPrices.hasFreshMatch(listOf("sut"), poolPrices, now))
        assertFalse(MarketPrices.hasFreshMatch(listOf("sut"), listOf(pool("p5", "Süt 1 L", "sok", 30.0, 31)), now))
    }

    @Test
    fun `search rows are capped at 50`() {
        val poolPrices = (1..60).map { pool("p$it", "Süt $it", "x-market-$it", it.toDouble(), 1) }
        assertEquals(50, MarketPrices.searchRows(listOf("sut"), poolPrices, emptyList(), now).size)
    }

    @Test
    fun `pool price parsing`() {
        val p = MarketPrices.poolPriceFromMap("r1", mapOf(
            "productKey" to "sut-1-l", "productName" to "Süt 1 L", "price" to 30L, "currency" to "TRY",
            "chain" to "bim", "storeName" to null, "city" to "Ankara", "source" to "voice", "observedAt" to now
        ))!!
        assertEquals(30.0, p.price, 0.0)
        assertEquals("Ankara", p.city)
        assertNull(MarketPrices.poolPriceFromMap("r2", mapOf("productName" to "Süt", "price" to 1.0)))
    }

    // ---------- EK 2: telefondaki 1 aylık kayıt ----------

    @Test
    fun `local items older than 30 days are pruned, newest first, ids unique`() {
        val items = listOf(
            MarketPrices.LocalPriceItem("a", "BİM", "bim", "Süt", 30.0, "TRY", now - 31 * day, "receipt"),
            MarketPrices.LocalPriceItem("b", "BİM", "bim", "Un", 30.0, "TRY", now - 2 * day, "receipt"),
            MarketPrices.LocalPriceItem("c", "BİM", "bim", "Yağ", 30.0, "TRY", now - day, "voice"),
            MarketPrices.LocalPriceItem("c", "BİM", "bim", "Yağ eski", 30.0, "TRY", now - 3 * day, "voice")
        )
        val pruned = MarketPrices.pruneLocal(items, now)
        assertEquals(listOf("c", "b"), pruned.map { it.id })
        assertEquals("Yağ", pruned[0].productName)
    }

    @Test
    fun `receipt local items keep unknown chains and share the report ids`() {
        var n = 0
        val lines = listOf(
            MarketPrices.ReceiptLine("SUT", "SÜT 1 LT", 32.5, null, null, false),
            MarketPrices.ReceiptLine("DEPOZITO", null, 1.0, null, null, true),
            MarketPrices.ReceiptLine("SU", "SU 0,5 LT", 30.0, 3.0, null, false)
        )
        val local = MarketPrices.receiptLocalItems(lines, "Köşe Bakkal", null, "TRY", now, newId = { "id${n++}" })
        assertEquals(listOf("id0", "id1"), local.map { it.id })
        assertEquals(listOf(32.5, 10.0), local.map { it.price })
        assertTrue(local.all { it.chain == null && it.source == "receipt" })
        // Zincir yoksa havuza gitmez; zincir varsa aynı kimlikle rapor olur.
        assertNull(MarketPrices.reportFromLocal(local[0], null))
        val withChain = local[0].copy(chain = "migros")
        val report = MarketPrices.reportFromLocal(withChain, "Ankara")!!
        assertEquals("id0", report.id)
        assertEquals("Ankara", report.city)
        assertEquals("receipt", report.source)
        assertEquals(withChain, MarketPrices.localFromReport(report, "Köşe Bakkal"))
    }
}
