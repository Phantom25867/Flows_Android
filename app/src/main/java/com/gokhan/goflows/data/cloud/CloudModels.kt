package com.gokhan.goflows.data.cloud

import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType

/**
 * Firestore belgeleri ile yerel modeller arasındaki saf dönüşümler.
 *
 * Android bağımlılığı yoktur; JVM birim testleriyle doğrudan test edilir. Alan adları ve
 * sınırları web deposundaki `docs/veri-modeli.md` ve `firestore.rules` ile birebir aynıdır.
 * `updatedAt` (sunucu zaman damgası) burada değil, yazım sırasında [CloudSyncRepository] ekler.
 */
object CloudModels {

    const val SOURCE = "android"

    private val PAYMENT_METHODS = setOf("CREDIT_CARD", "DEBIT_CARD", "CASH")
    private val RECURRING_PERIODS = setOf("DAILY", "WEEKLY", "MONTHLY")
    private val CURRENCY_CODE = Regex("^[A-Z]{3}$")
    private val COLOR_HEX = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    // ---------- İşlemler ----------

    /** İşlemi Firestore alanlarına çevirir. `receiptUri` cihaza özel olduğu için yazılmaz. */
    fun transactionToMap(t: TransactionEntity): Map<String, Any?> = mapOf(
        "id" to t.id,
        "title" to t.title.take(200),
        "amount" to sanitizeMoney(t.amount),
        "currencyCode" to t.currencyCode.uppercase().takeIf { CURRENCY_CODE.matches(it) }.orEmpty().ifEmpty { "TRY" },
        "type" to t.type.name,
        "categoryId" to t.categoryId,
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
        "updatedBy" to SOURCE
    )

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
            recurringId = d["recurringId"] as? String
        )
    }

    /** Buluta giden içerik açısından iki işlem aynı mı? (`receiptUri` karşılaştırılmaz.) */
    fun sameInCloud(a: TransactionEntity, b: TransactionEntity): Boolean =
        a.copy(receiptUri = null) == b.copy(receiptUri = null)

    /**
     * Yerel liste ile bulutta bilinen son durum arasındaki fark: yazılacaklar ve silinecek kimlikler.
     * Buluttan yeni gelen bir anlık görüntü yerel listeye uygulandıktan sonra fark boş çıkar;
     * böylece gelen değişiklik geri yazılmaz (yankı oluşmaz).
     */
    fun diff(
        local: List<TransactionEntity>,
        cloudKnown: Map<String, TransactionEntity>
    ): Pair<List<TransactionEntity>, List<String>> {
        val localById = local.associateBy { it.id }
        val upserts = local.filter { item -> cloudKnown[item.id]?.let { !sameInCloud(it, item) } ?: true }
        val deletes = cloudKnown.keys.filter { it !in localById }
        return upserts to deletes
    }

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
            nameKey = name,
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
            nameKey = name,
            iconName = d["iconName"] as? String ?: "category",
            isCustom = true,
            sortOrder = (d["sortOrder"] as? Number)?.toInt() ?: 999
        )
    }

    // ---------- Bütçe ve birikim ----------

    /** Bütçe belgesi: limitler kategori kimliğiyle (`exp_dining`), tutarlar ana para biriminde. */
    data class Budget(
        val categoryLimits: Map<String, Double>,
        val savingsTarget: Double,
        val savingsCurrent: Double
    )

    fun budgetToMap(b: Budget): Map<String, Any?> = mapOf(
        "categoryLimits" to b.categoryLimits
            .filterValues { it.isFinite() && it > 0.0 }
            .mapValues { sanitizeMoney(it.value) },
        "savingsTarget" to sanitizeMoney(b.savingsTarget),
        "savingsCurrent" to sanitizeMoney(b.savingsCurrent),
        "updatedBy" to SOURCE
    )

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
            savingsCurrent = (d["savingsCurrent"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0
        )
    }

    data class Contribution(val id: String, val amount: Double, val timestampMillis: Long)

    fun contributionToMap(c: Contribution): Map<String, Any?> = mapOf(
        "id" to c.id,
        "amount" to sanitizeMoney(c.amount),
        "timestamp" to c.timestampMillis.coerceAtLeast(0L),
        "updatedBy" to SOURCE
    )

    fun contributionFromMap(docId: String, d: Map<String, Any?>): Contribution? {
        val amount = (d["amount"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 } ?: return null
        val ts = (d["timestamp"] as? Number)?.toLong() ?: return null
        return Contribution(docId, amount, ts)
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
        val paymentRemindersEnabled: Boolean
    )

    fun settingsToMap(s: SharedSettings): Map<String, Any?> = mapOf(
        "mainCurrency" to s.mainCurrency.uppercase().takeIf { CURRENCY_CODE.matches(it) }.orEmpty().ifEmpty { "TRY" },
        "country" to s.country.take(8),
        "budgetStartDay" to s.budgetStartDay.coerceIn(1, 28),
        "storyHorizonDays" to s.storyHorizonDays.coerceIn(3, 30),
        "budgetAlertsEnabled" to s.budgetAlertsEnabled,
        "paymentRemindersEnabled" to s.paymentRemindersEnabled,
        "updatedBy" to SOURCE
    )

    /** Eksik alanlar [fallback] değerlerinden alınır (web ayarları kısmen yazabilir). */
    fun settingsFromMap(d: Map<String, Any?>, fallback: SharedSettings): SharedSettings = SharedSettings(
        mainCurrency = (d["mainCurrency"] as? String)?.takeIf { CURRENCY_CODE.matches(it) } ?: fallback.mainCurrency,
        country = (d["country"] as? String)?.takeIf { it.isNotBlank() } ?: fallback.country,
        budgetStartDay = (d["budgetStartDay"] as? Number)?.toInt()?.coerceIn(1, 28) ?: fallback.budgetStartDay,
        storyHorizonDays = (d["storyHorizonDays"] as? Number)?.toInt()?.coerceIn(3, 30) ?: fallback.storyHorizonDays,
        budgetAlertsEnabled = d["budgetAlertsEnabled"] as? Boolean ?: fallback.budgetAlertsEnabled,
        paymentRemindersEnabled = d["paymentRemindersEnabled"] as? Boolean ?: fallback.paymentRemindersEnabled
    )

    private fun sanitizeMoney(value: Double): Double =
        if (value.isFinite()) value.coerceIn(0.0, 999_999_999_999.0) else 0.0
}
