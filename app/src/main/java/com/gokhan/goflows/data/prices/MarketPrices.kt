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
     *
     * Kapalı test süresince 100 (normalde 10). Üretim sürümünden önce 10'a geri alınacak.
     * Firestore kuralları aylık sayıyı sınırlamadığı için yalnız bu değer yeterli.
     */
    val FREE_MONTHLY_SCANS: Int? = 100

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
    /** Sesle girilen fiyat: havuza gider ama hak kazandırmaz, indeksi güncellemez. */
    const val SOURCE_VOICE = "voice"

    /** Havuzdaki ve telefondaki fiyatlar bu kadar gün aranır/tutulur. */
    const val POOL_MAX_AGE_DAYS = 30
    const val MAX_CITY = 40
    const val MAX_SEARCH_WORDS = 8
    const val MAX_TOKENS = 40
    /** Arama ekranında en çok satır. */
    const val MAX_SEARCH_ROWS = 50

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
        // 4. Birimleri eşle, "x" parçasını at.
        val tokens = foldParts(name)
            .map { UNIT_ALIASES[it] ?: it }
            .filter { it != "x" }
        return joinWithin(tokens, MAX_PRODUCT_KEY)
    }

    /**
     * Ürün anahtarının 1–3. adımları: Türkçe katlama (yerel ayarsız), NFD ile aksan temizliği,
     * rakam ↔ harf geçişine boşluk, `[a-z0-9]` dışı her karakter boşluk; boşluklara göre parçalar.
     */
    fun foldParts(text: String): List<String> {
        val lowered = text.replace('İ', 'i').replace('I', 'ı').lowercase(Locale.ROOT)
        val folded = buildString(lowered.length) { lowered.forEach { append(TURKISH_FOLD[it] ?: it) } }
        val ascii = COMBINING_MARKS.replace(Normalizer.normalize(folded, Normalizer.Form.NFD), "")
        val spaced = DIGIT_LETTER.replace(ascii, " ")
        return NON_SLUG.replace(spaced, " ").split(' ').filter { it.isNotEmpty() }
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
        val observedAt: Long,
        /** Kullanıcının şehir ayarı (görünen ad, ≤40) ya da null. */
        val city: String? = null,
        /** Arama anahtarları ([priceTokens]); kurallar 1..40 öğe ister. */
        val tokens: List<String> = emptyList()
    ) {
        val indexKey: String get() = indexKey(chain, productKey)
    }

    /** Şehir ayarını temizler: boşluklar sadeleşir, en çok 40 karakter; boşsa null. */
    fun cleanCity(city: String?): String? =
        city?.replace(Regex("\\s+"), " ")?.trim()?.take(MAX_CITY)?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Ad, fiyat ve zincirden rapor kurar; alanlardan biri kurallara uymuyorsa ya da addan arama
     * kelimesi çıkmıyorsa null. `storeName` yalnızca "Diğer" zincirde (`x-…`) yazılır.
     */
    fun buildReport(
        id: String,
        productName: String,
        price: Double?,
        currency: String,
        chain: String,
        storeName: String?,
        source: String,
        observedAt: Long,
        city: String? = null
    ): PriceReport? {
        val name = cleanProductName(productName).takeIf { it.isNotEmpty() } ?: return null
        val key = productKey(name) ?: return null
        val normalized = normalizePrice(price) ?: return null
        if (!isValidSlug(chain, MAX_CHAIN_KEY)) return null
        if (!Regex("^[A-Z]{3}$").matches(currency)) return null
        val store = if (chain.startsWith("x-")) storeName?.trim()?.take(MAX_STORE_NAME)?.takeIf { it.isNotEmpty() } else null
        val cleanCity = cleanCity(city)
        val tokens = priceTokens(name, cleanCity, observedAt).takeIf { it.isNotEmpty() } ?: return null
        return PriceReport(id, key, name, normalized, currency, chain, store, source, observedAt, cleanCity, tokens)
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
     * Fişten alınacak ürünler (ad, fiyat): ad `priceLabel ?: name`, fiyat `unitPrice ?: amount` (miktar >1
     * ise birim fiyat); indirim/depozito satırları ve geçersiz adlar atlanır, aynı ürün bir kez, en çok 30.
     */
    fun receiptPriceLines(lines: List<ReceiptLine>): List<Pair<String, Double>> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Pair<String, Double>>()
        for (line in lines) {
            if (out.size >= MAX_RECEIPT_ITEMS) break
            if (line.isDeposit || !line.amount.isFinite() || line.amount <= 0.0) continue
            val quantity = line.quantity
            val raw = line.unitPrice?.takeIf { it > 0.0 }
                ?: if (quantity != null && quantity > 1.0) line.amount / quantity else line.amount
            val price = normalizePrice(raw) ?: continue
            val name = cleanProductName(line.priceLabel?.takeIf { it.isNotBlank() } ?: line.name)
            val key = productKey(name) ?: continue
            if (seen.add(key)) out += name to price
        }
        return out
    }

    /** Fişten paylaşılacak raporlar ([receiptPriceLines] kuralıyla). */
    fun receiptReports(
        lines: List<ReceiptLine>,
        chain: String,
        currency: String,
        observedAt: Long,
        newId: () -> String = { newReportId() },
        city: String? = null
    ): List<PriceReport> = receiptPriceLines(lines).mapNotNull { (name, price) ->
        buildReport(newId(), name, price, currency, chain, null, SOURCE_RECEIPT, observedAt, city)
    }

    // ---------------------------------------------------------------------
    // Firestore alanları (sunucu zaman damgaları ve updatedAt/updatedBy yazımda eklenir)
    // ---------------------------------------------------------------------

    /** `prices/{id}` alanları; `createdAt` (serverTimestamp) hariç. */
    fun reportToMap(r: PriceReport): Map<String, Any?> = mapOf(
        "id" to r.id,
        "productKey" to r.productKey,
        "productName" to r.productName,
        "price" to r.price,
        "currency" to r.currency,
        "chain" to r.chain,
        "storeName" to r.storeName,
        "city" to r.city,
        "source" to r.source,
        "observedAt" to r.observedAt,
        "tokens" to r.tokens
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

    // ---------------------------------------------------------------------
    // Arama kelimeleri ve havuz anahtarları (web ve iOS ile birebir aynı)
    // ---------------------------------------------------------------------

    /** Arama kelimelerinden atılan birim parçaları. */
    private val SEARCH_UNIT_WORDS = setOf("l", "ml", "cl", "g", "gr", "kg", "lt", "adet", "ad", "li", "lu", "x", "pk", "pkt")

    /**
     * Ürün adından arama kelimeleri: katlanmış parçalardan rakam içerenler, birimler ve 2 harften
     * kısalar atılır; tekrarlar atılır, sıra korunur, en çok 8 kelime.
     * "PINAR SUT 1L YAGLI" → [pinar, sut, yagli]; "Yumurta 10'lu" → [yumurta].
     */
    fun searchWords(name: String?): List<String> {
        if (name == null) return emptyList()
        return foldParts(name)
            .filter { part -> part.length >= 2 && part.none { it.isDigit() } && part !in SEARCH_UNIT_WORDS }
            .distinct()
            .take(MAX_SEARCH_WORDS)
    }

    /** Şehir anahtarı: productKey(şehir); boşsa null. */
    fun cityKey(city: String?): String? = productKey(city?.takeIf { it.isNotBlank() })

    /** Kelimenin arama kökü: 3 harf ve üstünde ilk 3 harf, değilse kendisi ("su"). */
    fun wordStem(word: String): String = if (word.length >= 3) word.substring(0, 3) else word

    /** Bir önceki ayın anahtarı (202601 → 202512). */
    fun previousMonthKey(month: Long): Long = if (month % 100 == 1L) (month / 100 - 1) * 100 + 12 else month - 1

    /**
     * `prices.tokens`: her kelimenin kökü için "ay:kök" ve şehir varsa "ay:şehir:kök" (gözlem ayı);
     * tekrarlar atılır, en çok 40.
     */
    fun priceTokens(name: String, city: String?, observedAt: Long): List<String> {
        val month = monthKey(observedAt)
        val cityKey = cityKey(city)
        val out = LinkedHashSet<String>()
        for (word in searchWords(name)) {
            val stem = wordStem(word)
            out += "$month:$stem"
            if (cityKey != null) out += "$month:$cityKey:$stem"
        }
        return out.take(MAX_TOKENS)
    }

    /**
     * Sorgu kelimesi [qw], belgedeki kelime [dw] ile eşleşir mi: ön ek, kısaltma ("yogrt" ⊂ "yogurt")
     * ya da yazım eksikliği ("pynr" ↔ "peynir"). İlk harf aynı olmalı.
     */
    fun matchWord(qw: String, dw: String): Boolean {
        if (qw.isEmpty() || dw.isEmpty()) return false
        if (dw.startsWith(qw)) return true
        if (qw.startsWith(dw) && dw.length >= 3) return true
        if (qw[0] != dw[0]) return false
        if (dw.length >= 3 && isSubsequence(dw, qw)) return true
        return qw.length >= 3 && isSubsequence(qw, dw)
    }

    /** [small] harfleri [big] içinde aynı sırayla geçiyor mu. */
    private fun isSubsequence(small: String, big: String): Boolean {
        var i = 0
        for (c in big) {
            if (i < small.length && small[i] == c) i++
        }
        return i == small.length
    }

    /** Sorgunun her kelimesi ürün adındaki bir kelimeyle eşleşiyor mu. */
    fun matchesQuery(queryWords: List<String>, productName: String): Boolean {
        if (queryWords.isEmpty()) return false
        val words = searchWords(productName)
        return queryWords.all { qw -> words.any { dw -> matchWord(qw, dw) } }
    }

    /** Havuz sorgusunun anahtarları: şehirli (şehir varsa) ve şehirsiz; ana kelime sorgunun en uzunu. */
    data class SearchPlan(
        val words: List<String>,
        val cityTokens: List<String>?,
        val globalTokens: List<String>
    )

    /** Sorgudan arama planı; aranacak kelime yoksa null. Bu ay ve geçen ay aranır. */
    fun searchPlan(query: String, city: String?, nowMillis: Long): SearchPlan? {
        val words = searchWords(query)
        if (words.isEmpty()) return null
        val stem = wordStem(words.maxByOrNull { it.length }!!)
        val m0 = monthKey(nowMillis)
        val m1 = previousMonthKey(m0)
        val cityKey = cityKey(city)
        return SearchPlan(
            words = words,
            cityTokens = cityKey?.let { listOf("$m0:$it:$stem", "$m1:$it:$stem") },
            globalTokens = listOf("$m0:$stem", "$m1:$stem")
        )
    }

    /** Havuzdaki bir fiyat raporu (arama için okunan alanlar). */
    data class PoolPrice(
        val id: String,
        val productKey: String,
        val productName: String,
        val price: Double,
        val currency: String,
        val chain: String,
        val storeName: String?,
        val city: String?,
        val source: String,
        val observedAt: Long
    )

    fun poolPriceFromMap(id: String, d: Map<String, Any?>): PoolPrice? {
        val name = (d["productName"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val price = (d["price"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val chain = d["chain"] as? String ?: return null
        return PoolPrice(
            id = id,
            productKey = d["productKey"] as? String ?: productKey(name) ?: return null,
            productName = name,
            price = price,
            currency = d["currency"] as? String ?: return null,
            chain = chain,
            storeName = d["storeName"] as? String,
            city = d["city"] as? String,
            source = d["source"] as? String ?: "",
            observedAt = (d["observedAt"] as? Number)?.toLong() ?: return null
        )
    }

    // ---------------------------------------------------------------------
    // Telefonda 1 aylık kayıt
    // ---------------------------------------------------------------------

    /**
     * Kullanıcının telefonda tutulan fiyatı (fiş kalemi, sesli fiyat ya da etiket). Paylaşılsın ya da
     * paylaşılmasın kaydedilir; [id] havuza giden raporun kimliğidir (paylaşıldıysa).
     */
    data class LocalPriceItem(
        val id: String,
        val store: String,
        val chain: String?,
        val productName: String,
        val price: Double,
        val currency: String,
        val observedAt: Long,
        val source: String
    )

    /** En çok bu kadar yerel kayıt tutulur (en yeniler). */
    const val MAX_LOCAL_ITEMS = 2000

    /** 30 günden eskileri ve kimliği yinelenenleri atar, en yeniden eskiye sıralar. */
    fun pruneLocal(items: List<LocalPriceItem>, nowMillis: Long): List<LocalPriceItem> {
        val cutoff = nowMillis - POOL_MAX_AGE_DAYS * DAY_MS
        return items.filter { it.observedAt >= cutoff }
            .sortedByDescending { it.observedAt }
            .distinctBy { it.id }
            .take(MAX_LOCAL_ITEMS)
    }

    /** Yerel kaydı havuz raporundan kurar. */
    fun localFromReport(r: PriceReport, store: String): LocalPriceItem =
        LocalPriceItem(r.id, store, r.chain, r.productName, r.price, r.currency, r.observedAt, r.source)

    /** Fiş kalemlerinden yerel kayıtlar (zincir bilinmese de); [ids] aynı sırada rapor kimlikleri verir. */
    fun receiptLocalItems(
        lines: List<ReceiptLine>,
        store: String,
        chain: String?,
        currency: String,
        observedAt: Long,
        newId: () -> String = { newReportId() }
    ): List<LocalPriceItem> = receiptPriceLines(lines).map { (name, price) ->
        LocalPriceItem(newId(), store, chain, name, price, currency, observedAt, SOURCE_RECEIPT)
    }

    /** Yerel kayıttan havuz raporu (aynı kimlikle); zincir yoksa ya da alanlar kurallara uymuyorsa null. */
    fun reportFromLocal(item: LocalPriceItem, city: String?): PriceReport? {
        val chain = item.chain ?: return null
        return buildReport(item.id, item.productName, item.price, item.currency, chain, item.store, item.source, item.observedAt, city)
    }

    // ---------------------------------------------------------------------
    // Arama sonuçları
    // ---------------------------------------------------------------------

    /** Arama ekranındaki satır. [mine]: kullanıcının kendi yerel kaydı ("Senin"). */
    data class SearchRow(
        val id: String,
        val productName: String,
        val chain: String,
        val storeName: String?,
        val price: Double,
        val currency: String,
        val observedAt: Long,
        val city: String?,
        val mine: Boolean
    ) {
        val chainLabel: String get() = chainDisplayName(chain, storeName)
    }

    /**
     * Havuz ve yerel kayıtlardan satırlar: son 30 gün, sorgunun her kelimesi eşleşmeli; aynı kimlik bir kez
     * (yerelse "Senin"); aynı zincir + ürün için yalnız en yeni; ucuzdan pahalıya, en çok 50.
     */
    fun searchRows(
        queryWords: List<String>,
        pool: List<PoolPrice>,
        local: List<LocalPriceItem>,
        nowMillis: Long
    ): List<SearchRow> {
        if (queryWords.isEmpty()) return emptyList()
        val cutoff = nowMillis - POOL_MAX_AGE_DAYS * DAY_MS
        val rows = LinkedHashMap<String, SearchRow>()
        for (item in local) {
            if (item.observedAt < cutoff || !matchesQuery(queryWords, item.productName)) continue
            val chain = chainKey(item.chain, item.store) ?: continue
            rows[item.id] = SearchRow(item.id, item.productName, chain, item.store.takeIf { chain.startsWith("x-") }, item.price, item.currency, item.observedAt, null, mine = true)
        }
        for (p in pool) {
            if (p.observedAt < cutoff || !matchesQuery(queryWords, p.productName)) continue
            val existing = rows[p.id]
            rows[p.id] = SearchRow(p.id, p.productName, p.chain, p.storeName, p.price, p.currency, p.observedAt, p.city, mine = existing != null)
        }
        return rows.values
            .groupBy { it.chain + "__" + (productKey(it.productName) ?: it.productName) }
            .map { (_, list) -> list.maxByOrNull { it.observedAt }!! }
            .sortedWith(compareBy<SearchRow> { it.price }.thenByDescending { it.observedAt })
            .take(MAX_SEARCH_ROWS)
    }

    /** Havuz sonuçlarından son 30 günde ve sorguyla eşleşenler var mı (şehirli sorgudan sonra global'e düşmek için). */
    fun hasFreshMatch(queryWords: List<String>, pool: List<PoolPrice>, nowMillis: Long): Boolean {
        val cutoff = nowMillis - POOL_MAX_AGE_DAYS * DAY_MS
        return pool.any { it.observedAt >= cutoff && matchesQuery(queryWords, it.productName) }
    }
}
