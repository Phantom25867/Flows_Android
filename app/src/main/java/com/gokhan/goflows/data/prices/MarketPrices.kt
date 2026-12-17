package com.gokhan.goflows.data.prices

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

/**
 * Ortak market fiyatları ve fiş tarama hakkının saf mantığı (Android bağımlılığı yok, JVM testli).
 *
 * Ürün anahtarı, zincir anahtarı, hak hesapları ve indeks kuralları web ve iOS ile birebir aynıdır;
 * ayrıntılar Flows_Web `docs/veri-modeli.md` → "Ortak market fiyatları" ve `firestore.rules`.
 */
object MarketPrices {

    /**
     * Ayda ücretsiz fiş tarama sayısı. `null` = sınırsız (sayaç yazılmaz).
     * Değer değişebilir; tek yerde durur.
     */
    val FREE_MONTHLY_SCANS: Int? = 10

    /** Günde en çok bu kadar etiketten hak kazanılır (kurallarla aynı). */
    const val MAX_DAILY_LABELS = 10

    /** Fişten paylaşılacak en çok ürün sayısı. */
    const val MAX_RECEIPT_ITEMS = 30

    const val DAY_MS = 86_400_000L
    const val LABEL_REPEAT_DAYS = 7
    const val INDEX_STALE_DAYS = 30
    const val DISPLAY_MAX_AGE_DAYS = 90

    const val MAX_PRODUCT_KEY = 80
    const val MAX_CHAIN_KEY = 40
    const val MAX_PRODUCT_NAME = 80
    const val MAX_STORE_NAME = 60
    const val MAX_PRICE = 1_000_000.0

    const val SOURCE_LABEL = "label"
    const val SOURCE_RECEIPT = "receipt"

    // ---------------------------------------------------------------------
    // Ürün ve zincir anahtarı
    // ---------------------------------------------------------------------

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val DIGIT_LETTER = Regex("(?<=\\d)(?=\\p{L})|(?<=\\p{L})(?=\\d)")
    private val NON_SLUG = Regex("[^a-z0-9]+")
    private val UNIT_ALIASES = mapOf(
        "lt" to "l", "litre" to "l", "liter" to "l",
        "gr" to "g", "gram" to "g", "grm" to "g",
        "kilo" to "kg", "kgm" to "kg",
        "ad" to "adet", "adt" to "adet",
        "lu" to "li", "li" to "li"
    )
    private val TURKISH_FOLD = mapOf(
        'ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u',
        'â' to 'a', 'î' to 'i', 'û' to 'u'
    )

    /**
     * Ürün adından ortak anahtar: "SÜT 1 LT" → `sut-1-l`, "Yumurta 10'lu" → `yumurta-10-li`.
     * Anahtar çıkmazsa null (geçersiz).
     */
    fun productKey(name: String?): String? {
        if (name == null) return null
        // 1. Türkçe katlama (yerel ayarsız), sonra aksan temizliği.
        val lowered = name.replace('İ', 'i').replace('I', 'ı').lowercase(Locale.ROOT)
        val folded = buildString(lowered.length) { lowered.forEach { append(TURKISH_FOLD[it] ?: it) } }
        val ascii = COMBINING_MARKS.replace(Normalizer.normalize(folded, Normalizer.Form.NFD), "")
        // 2. Rakam ↔ harf geçişine boşluk.
        val spaced = DIGIT_LETTER.replace(ascii, " ")
        // 3–4. Parçalara böl, birimleri eşle, "x" parçasını at.
        val tokens = NON_SLUG.replace(spaced, " ").split(' ')
            .filter { it.isNotEmpty() }
            .map { UNIT_ALIASES[it] ?: it }
            .filter { it != "x" }
        return joinWithin(tokens, MAX_PRODUCT_KEY)
    }

    /** Parçaları `-` ile birleştirir; [max] aşılırsa son tam parçada keser. Boşsa null. */
    private fun joinWithin(tokens: List<String>, max: Int): String? {
        val out = StringBuilder()
        for (token in tokens) {
            val needed = if (out.isEmpty()) token.length else out.length + 1 + token.length
            if (needed > max) {
                // Tek parça bile sığmıyorsa kesilir (anahtar yine geçerli bir slug olur).
                if (out.isEmpty()) out.append(token.take(max))
                break
            }
            if (out.isNotEmpty()) out.append('-')
            out.append(token)
        }
        return out.toString().takeIf { it.isNotEmpty() }
    }

    /**
     * Zincir anahtarı: bilinen zincir kimliği ya da "Diğer" için `x-` + productKey(mağaza adı)
     * (en çok 40 karakter). Geçersizse null.
     */
    fun chainKey(chainId: String?, storeName: String? = null): String? {
        val known = chainId?.trim()?.takeIf { it.isNotEmpty() }
        if (known != null) return known.takeIf { SLUG.matches(it) && it.length <= MAX_CHAIN_KEY }
        val storeKey = productKey(storeName) ?: return null
        return joinWithin(listOf("x") + storeKey.split('-'), MAX_CHAIN_KEY)
    }

    /** `priceIndex` ve `labelKeys` belge kimliği. */
    fun indexKey(chain: String, productKey: String): String = "${chain}__$productKey"

    private val SLUG = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")

    fun isValidSlug(value: String, max: Int): Boolean = value.length in 1..max && SLUG.matches(value)

    // ---------------------------------------------------------------------
    // Zincirler
    // ---------------------------------------------------------------------

    /** Seçicide gösterilen Türkiye zincirleri (kimlik → görünen ad), sırasıyla. */
    val TR_CHAINS: List<Pair<String, String>> = listOf(
        "bim" to "BİM",
        "a101" to "A101",
        "sok" to "ŞOK",
        "migros" to "Migros",
        "carrefoursa" to "CarrefourSA",
        "macrocenter" to "Macrocenter",
        "file" to "File",
        "hakmar" to "Hakmar",
        "tarim-kredi" to "Tarım Kredi",
        "bizim-toptan" to "Bizim Toptan",
        "metro" to "Metro",
        "onur" to "Onur Market",
        "mopas" to "Mopaş"
    )

    /** Fiş ayrıştırıcının tanıdığı, seçicide olmayan diğer zincirlerin görünen adları. */
    private val OTHER_CHAIN_NAMES = mapOf(
        "carrefour" to "Carrefour",
        "lidl" to "Lidl",
        "aldi" to "Aldi"
    )

    /**
     * Zincirin görünen adı. "Diğer" zincirlerde ([chain] `x-` ile başlar) kayıttaki mağaza adı,
     * yoksa anahtarın kendisi gösterilir.
     */
    fun chainDisplayName(chain: String, storeName: String? = null): String {
        TR_CHAINS.firstOrNull { it.first == chain }?.let { return it.second }
        OTHER_CHAIN_NAMES[chain]?.let { return it }
        storeName?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val bare = if (chain.startsWith("x-")) chain.removePrefix("x-") else chain
        return bare.split('-').joinToString(" ") { part -> part.replaceFirstChar { it.uppercaseChar() } }
    }

    // ---------------------------------------------------------------------
    // Rapor kimliği, fiyat
    // ---------------------------------------------------------------------

    private const val ID_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"

    /** 20 karakter `[A-Za-z0-9]` (Firestore auto-id gibi). */
    fun newReportId(random: Random = Random.Default): String =
        buildString(20) { repeat(20) { append(ID_ALPHABET[random.nextInt(ID_ALPHABET.length)]) } }

    /** Fiyatı 2 ondalığa yuvarlar; kurallardaki aralığın (0, 1e6) dışındaysa null. */
    fun normalizePrice(value: Double?): Double? {
        if (value == null || !value.isFinite() || value <= 0.0) return null
        val rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()
        return rounded.takeIf { it > 0.0 && it < MAX_PRICE }
    }

    fun cleanProductName(name: String): String =
        name.replace(Regex("\\s+"), " ").trim().take(MAX_PRODUCT_NAME).trim()

    // ---------------------------------------------------------------------
    // UTC gün / ay anahtarları
    // ---------------------------------------------------------------------

    /** floor(utcMillis / 86400000). */
    fun dayIndex(nowMillis: Long): Long = Math.floorDiv(nowMillis, DAY_MS)

    /** yıl*100 + ay (UTC), ör. 202612. */
    fun monthKey(nowMillis: Long): Long {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.ROOT)
        calendar.timeInMillis = nowMillis
        return calendar.get(Calendar.YEAR) * 100L + (calendar.get(Calendar.MONTH) + 1)
    }

    // ---------------------------------------------------------------------
    // Tarama hakları
    // ---------------------------------------------------------------------

    /** `users/{uid}/scanCredits/state` belgesi. Belge yoksa sıfırlarla başlanır. */
    data class CreditState(
        val earned: Long = 0,
        val spent: Long = 0,
        val dayIndex: Long = 0,
        val dayLabels: Long = 0,
        val monthKey: Long = 0,
        val monthUsed: Long = 0,
        val lastLabelKey: String = ""
    ) {
        /** Bu ay kullanılan ücretsiz tarama (kayıt başka aydansa 0). */
        fun usedInMonth(month: Long): Long = if (monthKey == month) monthUsed else 0

        val earnedLeft: Long get() = (earned - spent).coerceAtLeast(0)
    }

    /** Kalan hak dökümü; [unlimited] ise sınır yoktur. */
    data class CreditBalance(
        val freeLeft: Long,
        val earnedLeft: Long,
        val unlimited: Boolean
    ) {
        val total: Long get() = freeLeft + earnedLeft
        val canScan: Boolean get() = unlimited || total > 0
    }

    /** Kalan = max(0, FREE − monthUsed(bu ay)) + (earned − spent). */
    fun balance(state: CreditState?, nowMillis: Long, free: Int? = FREE_MONTHLY_SCANS): CreditBalance {
        val s = state ?: CreditState()
        if (free == null) return CreditBalance(0, s.earnedLeft, unlimited = true)
        val freeLeft = (free - s.usedInMonth(monthKey(nowMillis))).coerceAtLeast(0)
        return CreditBalance(freeLeft, s.earnedLeft, unlimited = false)
    }

    /**
     * Başarılı fiş taramasından sonraki durum: önce aylık ücretsiz (yeni ayda monthUsed=1),
     * bitince kazanılmış hak (spent+1). Sınırsızsa ya da harcanacak hak yoksa null (yazım yok).
     * Diğer alanlar aynen kalır.
     */
    fun afterSpend(state: CreditState?, nowMillis: Long, free: Int? = FREE_MONTHLY_SCANS): CreditState? {
        if (free == null) return null
        val s = state ?: CreditState()
        val month = monthKey(nowMillis)
        // Saat geri alınmış olsa bile ay anahtarı geri gitmez (kurallar monthKey >= eski ister).
        if (month >= s.monthKey && s.usedInMonth(month) < free) {
            return s.copy(monthKey = month, monthUsed = if (s.monthKey == month) s.monthUsed + 1 else 1)
        }
        if (s.earned > s.spent) return s.copy(spent = s.spent + 1)
        return null
    }

    /** Hak kazanılınca: earned+1, gün bugün, dayLabels aynı günse +1 değilse 1, lastLabelKey = anahtar. */
    fun afterEarn(state: CreditState?, nowMillis: Long, labelKey: String): CreditState {
        val s = state ?: CreditState()
        val today = dayIndex(nowMillis)
        return s.copy(
            earned = s.earned + 1,
            dayIndex = today,
            dayLabels = if (s.dayIndex == today) s.dayLabels + 1 else 1,
            lastLabelKey = labelKey
        )
    }

    // ---------------------------------------------------------------------
    // Etiket paylaşımı: indeks aralığı ve hak kararı
    // ---------------------------------------------------------------------

    /** `priceIndex/{chain__productKey}` belgesinin karar için gereken alanları. */
    data class IndexEntry(
        val key: String,
        val chain: String,
        val productKey: String,
        val productName: String,
        val storeName: String?,
        val price: Double,
        val currency: String,
        val observedAt: Long,
        /** Sunucu zamanı (ms); bilinmiyorsa null. */
        val lastAt: Long?,
        val count: Long
    )

    /**
     * Yeni fiyat indeksi güncelleyebilir mi: indeks yok, eski kayıt 30 günden eski ya da
     * aynı para biriminde eskinin 0,5–2 katı aralığında.
     */
    fun inBand(existing: IndexEntry?, price: Double, currency: String, nowMillis: Long): Boolean {
        if (existing == null) return true
        val lastAt = existing.lastAt
        if (lastAt != null && lastAt < nowMillis - INDEX_STALE_DAYS * DAY_MS) return true
        return existing.currency == currency && price >= existing.price * 0.5 && price <= existing.price * 2
    }

    data class EarnDecision(
        val inBand: Boolean,
        val duplicate: Boolean,
        val dailyFull: Boolean
    ) {
        val earn: Boolean get() = inBand && !duplicate && !dailyFull
    }

    /**
     * Etiket paylaşımı kararı (spec "İstemci yazım sırası" 2–3).
     * [labelClaimedAt]: `labelKeys/{key}` var ve claimedAt bilinmiyorsa `Long.MAX_VALUE` verilir (tekrar sayılır).
     */
    fun decideEarn(
        existing: IndexEntry?,
        labelClaimedAt: Long?,
        state: CreditState?,
        price: Double,
        currency: String,
        nowMillis: Long
    ): EarnDecision {
        val s = state ?: CreditState()
        return EarnDecision(
            inBand = inBand(existing, price, currency, nowMillis),
            duplicate = labelClaimedAt != null && labelClaimedAt >= nowMillis - LABEL_REPEAT_DAYS * DAY_MS,
            dailyFull = s.dayIndex == dayIndex(nowMillis) && s.dayLabels >= MAX_DAILY_LABELS
        )
    }

    /** Etiket paylaşımının kullanıcıya gösterilen sonucu. */
    enum class LabelOutcome { EARNED, DUPLICATE, DAILY_FULL, OUTLIER, NOT_GRANTED, FAILED }

    /** Mesaj önceliği: earn → hak; dup → tekrar; dailyFull → günlük sınır; aralık dışı → farklı fiyat. */
    fun outcomeOf(decision: EarnDecision): LabelOutcome = when {
        decision.earn -> LabelOutcome.EARNED
        decision.duplicate -> LabelOutcome.DUPLICATE
        decision.dailyFull -> LabelOutcome.DAILY_FULL
        !decision.inBand -> LabelOutcome.OUTLIER
        else -> LabelOutcome.NOT_GRANTED
    }

    // ---------------------------------------------------------------------
    // Fiyat raporu
    // ---------------------------------------------------------------------

    /** `prices/{id}` belgesine yazılacak değerler (kişisel veri yok). */
    data class PriceReport(
        val id: String,
        val productKey: String,
        val productName: String,
        val price: Double,
        val currency: String,
        val chain: String,
        val storeName: String?,
        val source: String,
        val observedAt: Long
    ) {
        val indexKey: String get() = indexKey(chain, productKey)
    }

    /**
     * Ad, fiyat ve zincirden rapor kurar; alanlardan biri kurallara uymuyorsa null.
     * `storeName` yalnızca "Diğer" zincirde (`x-…`) yazılır.
     */
    fun buildReport(
        id: String,
        productName: String,
        price: Double?,
        currency: String,
        chain: String,
        storeName: String?,
        source: String,
        observedAt: Long
    ): PriceReport? {
        val name = cleanProductName(productName).takeIf { it.isNotEmpty() } ?: return null
        val key = productKey(name) ?: return null
        val normalized = normalizePrice(price) ?: return null
        if (!isValidSlug(chain, MAX_CHAIN_KEY)) return null
        if (!Regex("^[A-Z]{3}$").matches(currency)) return null
        val store = if (chain.startsWith("x-")) storeName?.trim()?.take(MAX_STORE_NAME)?.takeIf { it.isNotEmpty() } else null
        return PriceReport(id, key, name, normalized, currency, chain, store, source, observedAt)
    }

    /** Fiş kalemi, ortak listeye girecek kadarıyla. */
    data class ReceiptLine(
        val name: String,
        val priceLabel: String?,
        val amount: Double,
        val quantity: Double?,
        val unitPrice: Double?,
        val isDeposit: Boolean
    )

    /**
     * Fişten paylaşılacak ürünler: ad `priceLabel ?: name`, fiyat `unitPrice ?: amount` (miktar >1 ise
     * birim fiyat); indirim/depozito satırları ve geçersiz adlar atlanır, aynı ürün bir kez, en çok 30.
     */
    fun receiptReports(
        lines: List<ReceiptLine>,
        chain: String,
        currency: String,
        observedAt: Long,
        newId: () -> String = { newReportId() }
    ): List<PriceReport> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<PriceReport>()
        for (line in lines) {
            if (out.size >= MAX_RECEIPT_ITEMS) break
            if (line.isDeposit || !line.amount.isFinite() || line.amount <= 0.0) continue
            val quantity = line.quantity
            val price = line.unitPrice?.takeIf { it > 0.0 }
                ?: if (quantity != null && quantity > 1.0) line.amount / quantity else line.amount
            val name = line.priceLabel?.takeIf { it.isNotBlank() } ?: line.name
            val report = buildReport(newId(), name, price, currency, chain, null, SOURCE_RECEIPT, observedAt) ?: continue
            if (seen.add(report.productKey)) out += report
        }
        return out
    }

    // ---------------------------------------------------------------------
    // Firestore alanları (sunucu zaman damgaları ve updatedAt/updatedBy yazımda eklenir)
    // ---------------------------------------------------------------------

    /** `prices/{id}` alanları; `createdAt` (serverTimestamp) hariç. `city` şimdilik hep null. */
    fun reportToMap(r: PriceReport): Map<String, Any?> = mapOf(
        "id" to r.id,
        "productKey" to r.productKey,
        "productName" to r.productName,
        "price" to r.price,
        "currency" to r.currency,
        "chain" to r.chain,
        "storeName" to r.storeName,
        "city" to null,
        "source" to r.source,
        "observedAt" to r.observedAt
    )

    /** `priceIndex/{key}` alanları; `lastAt` (serverTimestamp) hariç. Alanlar rapora birebir eşittir. */
    fun indexToMap(r: PriceReport, count: Long): Map<String, Any?> = mapOf(
        "key" to r.indexKey,
        "chain" to r.chain,
        "productKey" to r.productKey,
        "productName" to r.productName,
        "storeName" to r.storeName,
        "price" to r.price,
        "currency" to r.currency,
        "lastReportId" to r.id,
        "observedAt" to r.observedAt,
        "count" to count
    )

    /** `scanCredits/state` sayaçları; `updatedAt`/`updatedBy` hariç. Hepsi tam sayı (Long). */
    fun creditStateToMap(s: CreditState): Map<String, Any?> = mapOf(
        "earned" to s.earned,
        "spent" to s.spent,
        "dayIndex" to s.dayIndex,
        "dayLabels" to s.dayLabels,
        "monthKey" to s.monthKey,
        "monthUsed" to s.monthUsed,
        "lastLabelKey" to s.lastLabelKey
    )

    private fun Map<String, Any?>.long(name: String): Long = (this[name] as? Number)?.toLong()?.coerceAtLeast(0) ?: 0

    fun creditStateFromMap(d: Map<String, Any?>?): CreditState? {
        if (d == null) return null
        return CreditState(
            earned = d.long("earned"),
            spent = d.long("spent"),
            dayIndex = d.long("dayIndex"),
            dayLabels = d.long("dayLabels"),
            monthKey = d.long("monthKey"),
            monthUsed = d.long("monthUsed"),
            lastLabelKey = d["lastLabelKey"] as? String ?: ""
        )
    }

    /** İndeks belgesini okur; bozuksa null. [lastAtMillis] sunucu zaman damgasından çevrilmiş değerdir. */
    fun indexEntryFromMap(id: String, d: Map<String, Any?>, lastAtMillis: Long?): IndexEntry? {
        val chain = d["chain"] as? String ?: return null
        val productKey = d["productKey"] as? String ?: return null
        val price = (d["price"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val currency = d["currency"] as? String ?: return null
        return IndexEntry(
            key = id,
            chain = chain,
            productKey = productKey,
            productName = (d["productName"] as? String)?.takeIf { it.isNotBlank() } ?: productKey,
            storeName = d["storeName"] as? String,
            price = price,
            currency = currency,
            observedAt = (d["observedAt"] as? Number)?.toLong() ?: 0L,
            lastAt = lastAtMillis,
            count = (d["count"] as? Number)?.toLong() ?: 0L
        )
    }

    // ---------------------------------------------------------------------
    // Gösterim: ürün başına en ucuz zincir
    // ---------------------------------------------------------------------

    /** Bir ürünün zincir fiyatları (ucuzdan pahalıya). */
    data class ProductPrices(
        val productKey: String,
        val productName: String,
        val entries: List<IndexEntry>
    ) {
        val cheapest: IndexEntry? get() = entries.firstOrNull()
    }

    /**
     * Gösterilecek kayıtlar: 90 günden eskiler atılır, tek para birimi seçilir ([preferredCurrency]
     * varsa o, yoksa en çok geçen), 3+ zincir varsa medyanın 0,5–2 katı dışındakiler elenir
     * ([dropOutliers]); ucuzdan pahalıya sıralanır.
     */
    fun visibleEntries(
        entries: List<IndexEntry>,
        nowMillis: Long,
        preferredCurrency: String? = null,
        dropOutliers: Boolean = true
    ): List<IndexEntry> {
        val fresh = entries.filter { it.observedAt >= nowMillis - DISPLAY_MAX_AGE_DAYS * DAY_MS && it.price > 0.0 }
        if (fresh.isEmpty()) return emptyList()
        val currency = preferredCurrency?.takeIf { code -> fresh.any { it.currency == code } }
            ?: fresh.groupingBy { it.currency }.eachCount().maxByOrNull { it.value }!!.key
        var sameCurrency = fresh.filter { it.currency == currency }
        if (dropOutliers && sameCurrency.size >= 3) {
            val median = median(sameCurrency.map { it.price })
            sameCurrency = sameCurrency.filter { it.price >= median * 0.5 && it.price <= median * 2 }
        }
        return sameCurrency.sortedWith(compareBy<IndexEntry> { it.price }.thenByDescending { it.observedAt })
    }

    fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    /** İndeks kayıtlarını ürüne göre gruplar; [order] verilirse o sırayla, yoksa ada göre. */
    fun groupByProduct(
        entries: List<IndexEntry>,
        nowMillis: Long,
        preferredCurrency: String?,
        order: List<String>? = null,
        dropOutliers: Boolean = true
    ): List<ProductPrices> {
        val groups = entries.groupBy { it.productKey }
            .mapNotNull { (key, list) ->
                val visible = visibleEntries(list, nowMillis, preferredCurrency, dropOutliers)
                if (visible.isEmpty()) null
                else ProductPrices(key, list.maxByOrNull { it.observedAt }!!.productName, visible)
            }
        if (order == null) return groups.sortedBy { it.productName.lowercase(Locale.ROOT) }
        val rank = order.withIndex().associate { it.value to it.index }
        return groups.filter { it.productKey in rank }.sortedBy { rank[it.productKey] }
    }

    /** Arama metninden `productKey` ön eki; aranacak bir şey yoksa null. */
    fun searchPrefix(query: String): String? = productKey(query)

    /** Gün farkı (0 = bugün); gelecekteki zaman 0 sayılır. */
    fun daysAgo(observedAt: Long, nowMillis: Long): Long =
        ((nowMillis - observedAt).coerceAtLeast(0)) / DAY_MS
}
