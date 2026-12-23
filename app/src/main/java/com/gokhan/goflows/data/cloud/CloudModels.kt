package com.gokhan.goflows.data.cloud

import com.gokhan.goflows.data.local.entity.AccountEntity
import com.gokhan.goflows.data.local.entity.AssetEntity
import com.gokhan.goflows.data.local.entity.AssetTradeEntity
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType

/**
 * Firestore belgeleri ile yerel modeller arasındaki saf dönüşümler.
 *
 * Android bağımlılığı yoktur; JVM birim testleriyle doğrudan test edilir. Alan adları ve
 * sınırları Flows_Web deposundaki `docs/veri-modeli.md` ve `firestore.rules` ile birebir aynıdır.
 * `updatedAt` (sunucu zaman damgası) burada değil, yazım sırasında [CloudSyncRepository] ekler.
 */
object CloudModels {

    const val SOURCE = "android"

    /** Uzak işlemi bekleyen ama henüz gelmemiş özel kategori için geçici ad; buluta yazılmaz. */
    const val PLACEHOLDER_NAME = "…"

    /**
     * Kullanıcının (bu cihazda, web'de ya da yedekte) koyduğu kategori adı geçici adla aynıysa
     * (klavyeler "..." yazınca "…" yapabilir) "..." olarak tutulur. Yoksa gerçek kategori geçici
     * sanılır: buluta hiç yazılmaz, buluttaki kopyası silinir ve kullanılmıyorsa yerelden de silinir.
     */
    fun safeCustomName(name: String): String = if (name.trim() == PLACEHOLDER_NAME) "..." else name

    private val PAYMENT_METHODS = setOf("CREDIT_CARD", "DEBIT_CARD", "CASH")
    private val RECURRING_PERIODS = setOf("DAILY", "WEEKLY", "MONTHLY")
    private val ACCOUNT_TYPES = setOf("CASH", "BANK", "CREDIT_CARD", "SAVINGS")
    private val ASSET_KINDS = setOf("GOLD", "SILVER", "STOCK", "CRYPTO")
    private val PRICE_SOURCES = setOf("ALTINKAYNAK", "GOLD_API", "YAHOO", "COINGECKO")
    private val TRADE_SIDES = setOf("BUY", "SELL")
    private val CURRENCY_CODE = Regex("^[A-Z]{3}$")
    private val COLOR_HEX = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    private const val MAX_MONEY = 999_999_999_999.0

    // ---------- İşlemler ----------

    /** Kategori kimliği boş kalmış kayıt için türünün genel kategorisi (bkz. ui TransactionCategory). */
    internal fun fallbackCategoryId(type: TransactionType): String = when (type) {
        TransactionType.EXPENSE -> "exp_general"
        TransactionType.INCOME -> "inc_other"
        TransactionType.TRANSFER -> "transfer"
    }

    /** İşlemi Firestore alanlarına çevirir. `receiptUri` cihaza özel olduğu için yazılmaz. */
    fun transactionToMap(t: TransactionEntity): Map<String, Any?> {
        val isTransfer = t.type == TransactionType.TRANSFER
        return mapOf(
            "id" to t.id,
            "title" to t.title.take(200),
            "amount" to sanitizeMoney(t.amount),
            "currencyCode" to currencyOr(t.currencyCode, "TRY"),
            "type" to t.type.name,
            // Boş kimliği kurallar reddeder ve aynı paketteki diğer kayıtlar da eşitlenemez; eski
            // sürümde boş kimlikle kaydedilmiş kayıtlar türünün genel kategorisine yazılır.
            "categoryId" to t.categoryId.ifBlank { fallbackCategoryId(t.type) },
            "subCategoryId" to t.subCategoryId,
            "accountId" to t.accountId.ifBlank { "default" },
            "timestamp" to t.timestamp.coerceAtLeast(0L),
            "note" to t.note.take(2000),
            "paymentMethod" to (t.paymentMethod.takeIf { it in PAYMENT_METHODS } ?: "CREDIT_CARD"),
            "isAiScanned" to t.isAiScanned,
            "isRecurring" to t.isRecurring,
            "recurringPeriod" to (if (t.isRecurring) t.recurringPeriod?.takeIf { it in RECURRING_PERIODS } ?: "MONTHLY" else null),
            "recurringDayOfWeek" to t.recurringDayOfWeek.coerceIn(1, 7),
            "recurringDayOfMonth" to t.recurringDayOfMonth.coerceIn(1, 31),
            "recurringId" to t.recurringId,
            // Transferde alan hesap ve giren tutar zorunludur; gelir/giderde null.
            "transferToAccountId" to (if (isTransfer) t.transferToAccountId?.ifBlank { null } ?: "default" else null),
            "transferToAmount" to (if (isTransfer) sanitizeMoney(t.transferToAmount ?: t.amount) else null),
            "updatedBy" to SOURCE
        )
    }

    /**
     * Firestore belgesini işleme çevirir; eksik ya da bozuk belgede null döner.
     * [localReceiptUri], aynı kaydın bu cihazdaki fiş görseli yolunu korumak içindir.
     */
    fun transactionFromMap(docId: String, d: Map<String, Any?>, localReceiptUri: String? = null): TransactionEntity? {
        val type = (d["type"] as? String)?.let { runCatching { TransactionType.valueOf(it) }.getOrNull() } ?: return null
        val amount = (d["amount"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: return null
        val categoryId = (d["categoryId"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val timestamp = (d["timestamp"] as? Number)?.toLong() ?: return null
        val isRecurring = d["isRecurring"] as? Boolean ?: false
        val isTransfer = type == TransactionType.TRANSFER
        return TransactionEntity(
            id = docId,
            title = d["title"] as? String ?: "",
            amount = amount,
            currencyCode = (d["currencyCode"] as? String)?.uppercase() ?: "TRY",
            type = type,
            categoryId = categoryId,
            subCategoryId = d["subCategoryId"] as? String,
            accountId = (d["accountId"] as? String)?.ifBlank { null } ?: "default",
            timestamp = timestamp,
            note = d["note"] as? String ?: "",
            isRecurring = isRecurring,
            // Uygulama tekrarsız kayıtta dönemi null tutar; aynı biçime getirilir.
            recurringPeriod = if (isRecurring) {
                (d["recurringPeriod"] as? String)?.takeIf { it in RECURRING_PERIODS } ?: "MONTHLY"
            } else null,
            receiptUri = localReceiptUri,
            paymentMethod = (d["paymentMethod"] as? String)?.takeIf { it in PAYMENT_METHODS } ?: "CREDIT_CARD",
            isAiScanned = d["isAiScanned"] as? Boolean ?: false,
            recurringDayOfWeek = ((d["recurringDayOfWeek"] as? Number)?.toInt() ?: 1).coerceIn(1, 7),
            recurringDayOfMonth = ((d["recurringDayOfMonth"] as? Number)?.toInt() ?: 1).coerceIn(1, 31),
            recurringId = d["recurringId"] as? String,
            transferToAccountId = if (isTransfer) (d["transferToAccountId"] as? String)?.ifBlank { null } else null,
            transferToAmount = if (isTransfer) (d["transferToAmount"] as? Number)?.toDouble()?.takeIf { it.isFinite() } else null
        )
    }

    /**
     * Buluta giden içerik açısından iki işlem aynı mı? `receiptUri` karşılaştırılmaz;
     * kayıt önce buluta uygun biçime getirilir ki yuvarlanan alanlar sonsuz yazım döngüsü yaratmasın.
     */
    fun sameInCloud(a: TransactionEntity, b: TransactionEntity): Boolean =
        transactionToMap(a) == transactionToMap(b)

    // ---------- Özel kategoriler ----------

    fun categoryToMap(c: CategoryEntity): Map<String, Any?> = mapOf(
        "id" to c.id,
        "type" to c.type.name,
        "name" to c.nameKey.trim().take(60).ifEmpty { "?" },
        "iconName" to c.iconName.take(64).ifEmpty { "category" },
        "colorHex" to (c.colorHex.takeIf { COLOR_HEX.matches(it) } ?: "#FF10B981"),
        "sortOrder" to c.sortOrder,
        "updatedBy" to SOURCE
    )

    fun categoryFromMap(docId: String, d: Map<String, Any?>): CategoryEntity? {
        val type = (d["type"] as? String)?.let { runCatching { TransactionType.valueOf(it) }.getOrNull() } ?: return null
        val name = (d["name"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        return CategoryEntity(
            id = docId,
            type = type,
            nameKey = safeCustomName(name),
            iconName = d["iconName"] as? String ?: "category",
            colorHex = d["colorHex"] as? String ?: "#FF10B981",
            isCustom = true,
            sortOrder = (d["sortOrder"] as? Number)?.toInt() ?: 999
        )
    }

    fun subCategoryToMap(s: SubCategoryEntity): Map<String, Any?> = mapOf(
        "id" to s.id,
        "parentCategoryId" to s.parentCategoryId,
        "name" to s.nameKey.trim().take(60).ifEmpty { "?" },
        "iconName" to s.iconName.take(64).ifEmpty { "category" },
        "sortOrder" to s.sortOrder,
        "updatedBy" to SOURCE
    )

    fun subCategoryFromMap(docId: String, d: Map<String, Any?>): SubCategoryEntity? {
        val parent = (d["parentCategoryId"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val name = (d["name"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        return SubCategoryEntity(
            id = docId,
            parentCategoryId = parent,
            nameKey = safeCustomName(name),
            iconName = d["iconName"] as? String ?: "category",
            isCustom = true,
            sortOrder = (d["sortOrder"] as? Number)?.toInt() ?: 999
        )
    }

    // ---------- Hesaplar ----------

    fun accountToMap(a: AccountEntity): Map<String, Any?> = mapOf(
        "id" to a.id,
        "name" to a.name.take(60),
        "type" to (a.type.takeIf { it in ACCOUNT_TYPES } ?: "BANK"),
        "currencyCode" to currencyOr(a.currencyCode, "TRY"),
        "openingBalance" to (if (a.openingBalance.isFinite()) a.openingBalance.coerceIn(-MAX_MONEY, MAX_MONEY) else 0.0),
        "colorHex" to (a.colorHex.takeIf { COLOR_HEX.matches(it) } ?: "#10B981"),
        "sortOrder" to a.sortOrder,
        // Varsayılan hesap arşivlenemez (kurallar da reddeder).
        "isArchived" to (a.isArchived && a.id != "default"),
        "createdAt" to a.createdAt.coerceAtLeast(0L),
        "updatedBy" to SOURCE
    )

    fun accountFromMap(docId: String, d: Map<String, Any?>): AccountEntity? {
        val currency = (d["currencyCode"] as? String)?.takeIf { CURRENCY_CODE.matches(it) } ?: return null
        return AccountEntity(
            id = docId,
            name = d["name"] as? String ?: "",
            type = (d["type"] as? String)?.takeIf { it in ACCOUNT_TYPES } ?: "BANK",
            currencyCode = currency,
            openingBalance = (d["openingBalance"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 0.0,
            colorHex = d["colorHex"] as? String ?: "#10B981",
            sortOrder = (d["sortOrder"] as? Number)?.toInt() ?: 0,
            isArchived = d["isArchived"] as? Boolean ?: false,
            createdAt = (d["createdAt"] as? Number)?.toLong() ?: 0L
        )
    }

    // ---------- Yatırımlar ----------

    fun assetToMap(a: AssetEntity): Map<String, Any?> = mapOf(
        "id" to a.id,
        "kind" to (a.kind.takeIf { it in ASSET_KINDS } ?: "STOCK"),
        "source" to (a.source.takeIf { it in PRICE_SOURCES } ?: "YAHOO"),
        "symbol" to a.symbol.take(64),
        "name" to a.name.take(200),
        "unit" to a.unit.take(16).ifEmpty { "PIECE" },
        "currencyCode" to currencyOr(a.currencyCode, "TRY"),
        "sortOrder" to a.sortOrder,
        "createdAt" to a.createdAt.coerceAtLeast(0L),
        "updatedBy" to SOURCE
    )

    fun assetFromMap(docId: String, d: Map<String, Any?>): AssetEntity? {
        val kind = (d["kind"] as? String)?.takeIf { it in ASSET_KINDS } ?: return null
        val source = (d["source"] as? String)?.takeIf { it in PRICE_SOURCES } ?: return null
        val symbol = (d["symbol"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val currency = (d["currencyCode"] as? String)?.takeIf { CURRENCY_CODE.matches(it) } ?: return null
        return AssetEntity(
            id = docId,
            kind = kind,
            source = source,
            symbol = symbol,
            name = d["name"] as? String ?: "",
            unit = (d["unit"] as? String)?.ifBlank { null } ?: "PIECE",
            currencyCode = currency,
            sortOrder = (d["sortOrder"] as? Number)?.toInt() ?: 0,
            createdAt = (d["createdAt"] as? Number)?.toLong() ?: 0L
        )
    }

    fun tradeToMap(t: AssetTradeEntity): Map<String, Any?> = mapOf(
        "id" to t.id,
        "assetId" to t.assetId,
        "side" to (t.side.takeIf { it in TRADE_SIDES } ?: "BUY"),
        "quantity" to sanitizeMoney(t.quantity),
        "unitPrice" to sanitizeMoney(t.unitPrice),
        "timestamp" to t.timestamp.coerceAtLeast(0L),
        "accountId" to t.accountId?.ifBlank { null },
        "cashAmount" to t.cashAmount?.let { sanitizeMoney(it) },
        "note" to t.note.take(2000),
        "updatedBy" to SOURCE
    )

    fun tradeFromMap(docId: String, d: Map<String, Any?>): AssetTradeEntity? {
        val assetId = (d["assetId"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val side = (d["side"] as? String)?.takeIf { it in TRADE_SIDES } ?: return null
        val quantity = (d["quantity"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0 } ?: return null
        val unitPrice = (d["unitPrice"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: return null
        val timestamp = (d["timestamp"] as? Number)?.toLong() ?: return null
        return AssetTradeEntity(
            id = docId,
            assetId = assetId,
            side = side,
            quantity = quantity,
            unitPrice = unitPrice,
            timestamp = timestamp,
            accountId = (d["accountId"] as? String)?.ifBlank { null },
            cashAmount = (d["cashAmount"] as? Number)?.toDouble()?.takeIf { it.isFinite() },
            note = d["note"] as? String ?: ""
        )
    }

    // ---------- Bütçe ve birikim ----------

    /** Bütçe belgesi: limitler kategori kimliğiyle (`exp_dining`), tutarlar ana para biriminde. */
    data class Budget(
        val categoryLimits: Map<String, Double>,
        val savingsTarget: Double,
        val savingsCurrent: Double,
        /** Dönem için toplam harcama sınırı; 0 ise yok. */
        val monthlyLimit: Double = 0.0
    ) {
        val isEmpty: Boolean get() = categoryLimits.isEmpty() && savingsTarget == 0.0 &&
            savingsCurrent == 0.0 && monthlyLimit == 0.0
    }

    fun budgetToMap(b: Budget): Map<String, Any?> = buildMap {
        put("categoryLimits", b.categoryLimits
            .filterValues { it.isFinite() && it > 0.0 }
            .mapValues { sanitizeMoney(it.value) })
        put("savingsTarget", sanitizeMoney(b.savingsTarget))
        put("savingsCurrent", sanitizeMoney(b.savingsCurrent))
        // Yalnızca konduysa yazılır: alanı tanımayan eski kurallar sınırı olmayan bütçeyi reddetmez.
        if (b.monthlyLimit.isFinite() && b.monthlyLimit > 0.0) put("monthlyLimit", sanitizeMoney(b.monthlyLimit))
        put("updatedBy", SOURCE)
    }

    fun budgetFromMap(d: Map<String, Any?>): Budget {
        val limits = (d["categoryLimits"] as? Map<*, *>)
            ?.mapNotNull { (k, v) ->
                val key = k as? String ?: return@mapNotNull null
                val value = (v as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
                key to value
            }?.toMap().orEmpty()
        return Budget(
            categoryLimits = limits,
            savingsTarget = (d["savingsTarget"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0,
            savingsCurrent = (d["savingsCurrent"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0,
            monthlyLimit = (d["monthlyLimit"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0 } ?: 0.0
        )
    }

    /** Yamada alanın silineceğini belirtir; [CloudSyncRepository] bunu `FieldValue.delete()` yapar. */
    object DeleteField

    /** Belge alan yolunda güvenle kullanılabilen limit anahtarı (yerleşik kimlik ya da UUID). */
    private val FIELD_KEY = Regex("^[A-Za-z0-9_-]{1,128}$")

    /**
     * Bütçenin [previous] (bilinen bulut değeri) → [next] arasında değişen alanları, Firestore
     * `update` için alan yolu → değer biçiminde. Limitler tek tek yazılır (`categoryLimits.exp_dining`),
     * kaldırılan limit ve sıfırlanan aylık sınır [DeleteField] olur. Böylece bir cihazın (örneğin
     * çevrimdışıyken yaptığı) değişikliği, başka cihazda değişen alanları ezmez.
     * Değişen alan yoksa boş harita; güvenli yazılamayan bir anahtar varsa null (tam belge yazılmalı).
     */
    fun budgetPatch(previous: Budget, next: Budget): Map<String, Any?>? {
        val before = budgetToMap(previous)
        val after = budgetToMap(next)
        @Suppress("UNCHECKED_CAST")
        val oldLimits = before["categoryLimits"] as Map<String, Double>
        @Suppress("UNCHECKED_CAST")
        val newLimits = after["categoryLimits"] as Map<String, Double>
        val patch = linkedMapOf<String, Any?>()
        for (key in oldLimits.keys + newLimits.keys) {
            val value = newLimits[key]
            if (value == oldLimits[key]) continue
            if (!FIELD_KEY.matches(key)) return null
            patch["categoryLimits.$key"] = value ?: DeleteField
        }
        for (field in listOf("savingsTarget", "savingsCurrent", "monthlyLimit")) {
            if (before[field] != after[field]) patch[field] = after[field] ?: DeleteField
        }
        if (patch.isNotEmpty()) patch["updatedBy"] = SOURCE
        return patch
    }

    /**
     * Üç yönlü bütçe birleştirmesi: [local] henüz yazılmamış bir düzenleme taşıyorsa, yalnızca yerelde
     * değişen alanlar (limit başına) korunur, gerisi buluttan ([remote]) alınır.
     */
    fun mergeBudget(previous: Budget, remote: Budget, local: Budget): Budget {
        fun <V> pick(p: V, r: V, l: V): V = if (l != p) l else r
        val keys = previous.categoryLimits.keys + remote.categoryLimits.keys + local.categoryLimits.keys
        val limits = keys.mapNotNull { key ->
            pick(previous.categoryLimits[key], remote.categoryLimits[key], local.categoryLimits[key])?.let { key to it }
        }.toMap()
        return Budget(
            categoryLimits = limits,
            savingsTarget = pick(previous.savingsTarget, remote.savingsTarget, local.savingsTarget),
            savingsCurrent = pick(previous.savingsCurrent, remote.savingsCurrent, local.savingsCurrent),
            monthlyLimit = pick(previous.monthlyLimit, remote.monthlyLimit, local.monthlyLimit)
        )
    }

    /**
     * Birikim katkısı. [fromBudget]: tutar harcanabilir bütçeden düşer mi. Bulutta isteğe bağlıdır;
     * `null` alanın bulutta olmadığını gösterir (eski veri / eski sürüm) ve true sayılır ([budgetFlag]).
     */
    data class Contribution(
        val id: String,
        val amount: Double,
        val timestampMillis: Long,
        val fromBudget: Boolean? = null
    ) {
        val budgetFlag: Boolean get() = fromBudget ?: true
    }

    fun contributionToMap(c: Contribution): Map<String, Any?> = mapOf(
        "id" to c.id,
        "amount" to sanitizeMoney(c.amount),
        "timestamp" to c.timestampMillis.coerceAtLeast(0L),
        "fromBudget" to c.budgetFlag,
        "updatedBy" to SOURCE
    )

    fun contributionFromMap(docId: String, d: Map<String, Any?>): Contribution? {
        val amount = (d["amount"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 } ?: return null
        val ts = (d["timestamp"] as? Number)?.toLong() ?: return null
        return Contribution(docId, amount, ts, d["fromBudget"] as? Boolean)
    }

    // ---------- Ortak ayarlar ----------

    /**
     * Cihazlar arasında ortak ayarlar. [country] ülkenin dil etiketidir (`tr-TR`), web sayı
     * biçimi için doğrudan kullanır. Dil, tema, tek el modu, biyometrik kilit ve bakiyeyi gizle
     * cihaza özeldir ve eşitlenmez.
     */
    data class SharedSettings(
        val mainCurrency: String,
        val country: String,
        val budgetStartDay: Int,
        val storyHorizonDays: Int,
        val budgetAlertsEnabled: Boolean,
        val paymentRemindersEnabled: Boolean,
        /**
         * Fişten fiyatları isimsiz paylaşma onayı. null: hiç sorulmadı (varsayılan false gibi davranır).
         * Bulutta alan yoksa yazılmaz; kurallar alan varsa bool ister.
         */
        val sharePrices: Boolean? = null,
        /** Ürün aramasında ve paylaşılan fiyatlarda kullanılan şehir (görünen ad, ≤40); null = tüm şehirler. */
        val city: String? = null
    )

    fun settingsToMap(s: SharedSettings): Map<String, Any?> = buildMap {
        put("mainCurrency", currencyOr(s.mainCurrency, "TRY"))
        put("country", s.country.take(8))
        put("budgetStartDay", s.budgetStartDay.coerceIn(1, 28))
        put("storyHorizonDays", s.storyHorizonDays.coerceIn(3, 30))
        put("budgetAlertsEnabled", s.budgetAlertsEnabled)
        put("paymentRemindersEnabled", s.paymentRemindersEnabled)
        s.sharePrices?.let { put("sharePrices", it) }
        // Şehir silinebilmeli: her zaman yazılır (boşsa null).
        put("city", cleanCity(s.city))
        put("updatedBy", SOURCE)
    }

    /** Eksik alanlar [fallback] değerlerinden alınır (web ayarları kısmen yazabilir). */
    fun settingsFromMap(d: Map<String, Any?>, fallback: SharedSettings): SharedSettings = SharedSettings(
        mainCurrency = (d["mainCurrency"] as? String)?.takeIf { CURRENCY_CODE.matches(it) } ?: fallback.mainCurrency,
        country = (d["country"] as? String)?.takeIf { it.isNotBlank() } ?: fallback.country,
        budgetStartDay = (d["budgetStartDay"] as? Number)?.toInt()?.coerceIn(1, 28) ?: fallback.budgetStartDay,
        storyHorizonDays = (d["storyHorizonDays"] as? Number)?.toInt()?.coerceIn(3, 30) ?: fallback.storyHorizonDays,
        budgetAlertsEnabled = d["budgetAlertsEnabled"] as? Boolean ?: fallback.budgetAlertsEnabled,
        paymentRemindersEnabled = d["paymentRemindersEnabled"] as? Boolean ?: fallback.paymentRemindersEnabled,
        sharePrices = d["sharePrices"] as? Boolean ?: fallback.sharePrices,
        // Alan varsa (null dahil) bulut kazanır; yoksa (eski sürüm) yerel değer korunur.
        city = if (d.containsKey("city")) cleanCity(d["city"] as? String) else fallback.city
    )

    /**
     * Ortak ayarlarda [previous] → [next] arasında değişen alanlar (merge ile yazılır). Değişen alan
     * yoksa boş harita. Bir cihazın ayar değişikliği, başka cihazda değişen ayarları ezmez.
     */
    fun settingsPatch(previous: SharedSettings, next: SharedSettings): Map<String, Any?> {
        val before = settingsToMap(previous)
        val after = settingsToMap(next)
        val patch = after.filter { (key, value) -> key != "updatedBy" && (key !in before || before[key] != value) }
        return if (patch.isEmpty()) emptyMap() else patch + ("updatedBy" to SOURCE)
    }

    /** Üç yönlü ayar birleştirmesi: yalnızca yerelde değişen ayarlar korunur. */
    fun mergeSettings(previous: SharedSettings, remote: SharedSettings, local: SharedSettings): SharedSettings {
        fun <V> pick(p: V, r: V, l: V): V = if (l != p) l else r
        return SharedSettings(
            mainCurrency = pick(previous.mainCurrency, remote.mainCurrency, local.mainCurrency),
            country = pick(previous.country, remote.country, local.country),
            budgetStartDay = pick(previous.budgetStartDay, remote.budgetStartDay, local.budgetStartDay),
            storyHorizonDays = pick(previous.storyHorizonDays, remote.storyHorizonDays, local.storyHorizonDays),
            budgetAlertsEnabled = pick(previous.budgetAlertsEnabled, remote.budgetAlertsEnabled, local.budgetAlertsEnabled),
            paymentRemindersEnabled = pick(previous.paymentRemindersEnabled, remote.paymentRemindersEnabled, local.paymentRemindersEnabled),
            sharePrices = pick(previous.sharePrices, remote.sharePrices, local.sharePrices),
            city = pick(previous.city, remote.city, local.city)
        )
    }

    // ---------- Silinen otomatik tekrar kayıtları ----------

    /**
     * `autoRecordDismissals/{id}`: kullanıcının sildiği kendiliğinden işlenmiş tekrar kaydının kimliği
     * (`auto_<plan>_<yyyyMMdd>`). Bütün cihazlar okur; böylece bir cihazda silinen kayıt başka cihazda
     * yeniden üretilip geri gelmez.
     */
    fun dismissalToMap(id: String): Map<String, Any?> = mapOf("id" to id, "updatedBy" to SOURCE)

    /** Kimlik `auto_` ile başlamalı ve en çok 300 karakter olmalı (kurallarla aynı). */
    fun isDismissalId(id: String): Boolean = id.startsWith("auto_") && id.length <= 300 && '/' !in id

    /**
     * Saklama süresi dolmuş kayıtlar: kimliğin sonundaki gün damgası (`yyyyMMdd`) [keepDays] günden
     * eskiyse. Otomatik kayıtlar yalnızca içinde bulunulan bütçe döneminde üretildiği için eski
     * kayıtlara gerek kalmaz.
     */
    fun staleDismissals(ids: Collection<String>, todayStamp: Int, keepDays: Int = 70): List<String> {
        val limit = stampMinusDays(todayStamp, keepDays)
        return ids.filter { id -> id.substringAfterLast('_').toIntOrNull()?.let { it < limit } ?: false }
    }

    private fun stampMinusDays(stamp: Int, days: Int): Int {
        val date = java.time.LocalDate.of(stamp / 10000, (stamp / 100) % 100, stamp % 100).minusDays(days.toLong())
        return date.year * 10000 + date.monthValue * 100 + date.dayOfMonth
    }

    private fun cleanCity(city: String?): String? =
        city?.replace(Regex("\\s+"), " ")?.trim()?.take(40)?.trim()?.takeIf { it.isNotEmpty() }

    private fun currencyOr(code: String, fallback: String): String =
        code.uppercase().takeIf { CURRENCY_CODE.matches(it) } ?: fallback

    private fun sanitizeMoney(value: Double): Double =
        if (value.isFinite()) value.coerceIn(0.0, MAX_MONEY) else 0.0
}
