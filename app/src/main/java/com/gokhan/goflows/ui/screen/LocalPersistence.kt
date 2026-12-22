package com.gokhan.goflows.ui.screen

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.gokhan.goflows.data.local.CategoryWithSubCategories
import com.gokhan.goflows.data.model.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal fun encodeTransactions(items: List<TransactionItem>): String = JSONArray().apply {
    items.forEach { item ->
        put(JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("amount", item.amount)
            put("type", item.type.name)
            put("category", item.category.name)
            put("categoryId", item.categoryId)
            put("subCategoryId", item.subCategoryId ?: JSONObject.NULL)
            put("currencyCode", item.currencyCode)
            put("accountId", item.accountId)
            put("receiptUri", item.receiptUri ?: JSONObject.NULL)
            put("paymentMethod", item.paymentMethod.name)
            put("timestampMillis", item.timestampMillis)
            put("isAiScanned", item.isAiScanned)
            put("isRecurring", item.isRecurring)
            put("recurringFrequency", item.recurringFrequency.name)
            put("recurringDayOfWeek", item.recurringDayOfWeek)
            put("recurringDayOfMonth", item.recurringDayOfMonth)
            put("note", item.note)
            put("recurringId", item.recurringId ?: JSONObject.NULL)
            if (item.type == TransactionType.TRANSFER) {
                put("transferToAccountId", item.transferToAccountId ?: JSONObject.NULL)
                put("transferToAmount", item.transferToAmount ?: JSONObject.NULL)
            }
        })
    }
}.toString()

internal fun decodeTransactions(prefs: SharedPreferences): List<TransactionItem> {
    val raw = prefs.getString("transactions_json", null) ?: return emptyList()
    return decodeTransactionsJson(raw) ?: emptyList()
}

/** Ham JSON'dan işlemleri okur; metin geçerli bir JSON dizisi değilse null döner. */
internal fun decodeTransactionsJson(raw: String): List<TransactionItem>? {
    return runCatching {
        val json = JSONArray(raw)
        buildList {
            val seenIds = mutableSetOf<String>()
            for (index in 0 until json.length()) {
                val obj = json.optJSONObject(index) ?: continue
                val type = runCatching { TransactionType.valueOf(obj.optString("type")) }.getOrNull() ?: continue
                val amount = normalizeMoney(obj.optDouble("amount", Double.NaN)) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                if (!seenIds.add(id)) continue
                val storedCategoryName = obj.optString("category")
                val storedCategory = TransactionCategory.fromLegacyName(storedCategoryName)
                val category = storedCategory?.takeIf { it.defaultType == type }
                    ?: fallbackCategory(type)
                val isTransfer = type == TransactionType.TRANSFER
                val isRecurring = obj.optBoolean("isRecurring", false)
                val recurringId = if (isRecurring) {
                    obj.optString("recurringId").takeIf { it.isNotBlank() && it != "null" } ?: id
                } else null
                add(
                    TransactionItem(
                        id = id,
                        title = obj.optString("title").trim().ifBlank { category.label },
                        amount = amount,
                        type = type,
                        category = category,
                        // Özel kategori kimliği (custom_...) yedekten/eski JSON'dan okunurken kaybolmasın.
                        categoryId = obj.optString("categoryId").takeIf { it.startsWith("custom_") }
                            ?: TransactionCategory.fromId(obj.optString("categoryId"))?.id ?: category.id,
                        subCategoryId = obj.optString("subCategoryId").takeIf { it.isNotBlank() && it != "null" },
                        currencyCode = obj.optString("currencyCode", "TRY"),
                        accountId = obj.optString("accountId", "default"),
                        receiptUri = obj.optString("receiptUri").takeIf { it.isNotBlank() && it != "null" },
                        paymentMethod = runCatching { PaymentMethod.valueOf(obj.optString("paymentMethod")) }
                            .getOrDefault(PaymentMethod.CREDIT_CARD),
                        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                        isAiScanned = obj.optBoolean("isAiScanned", false),
                        isRecurring = isRecurring,
                        recurringFrequency = runCatching { RecurringFrequency.valueOf(obj.optString("recurringFrequency")) }
                            .getOrDefault(RecurringFrequency.MONTHLY),
                        recurringDayOfWeek = obj.optInt("recurringDayOfWeek", 1).coerceIn(1, 7),
                        recurringDayOfMonth = obj.optInt("recurringDayOfMonth", 1).coerceIn(1, 31),
                        note = obj.optString("note"),
                        recurringId = recurringId,
                        transferToAccountId = if (isTransfer) {
                            obj.optString("transferToAccountId").takeIf { it.isNotBlank() && it != "null" }
                        } else null,
                        transferToAmount = if (isTransfer) {
                            obj.optDouble("transferToAmount", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                        } else null
                    )
                )
            }
        }
    }.getOrNull()
}

internal fun encodeCustomCategories(groups: List<CategoryWithSubCategories>): String = JSONArray().apply {
    groups.forEach { group ->
        put(JSONObject().apply {
            put("id", group.category.id)
            put("type", group.category.type.name)
            put("name", group.category.nameKey)
            put("icon", group.category.iconName)
            put("color", group.category.colorHex)
            put("custom", group.category.isCustom)
            put("sort", group.category.sortOrder)
            put("subs", JSONArray().apply {
                group.subCategories.filter { it.isCustom }.forEach { sub ->
                    put(JSONObject().apply {
                        put("id", sub.id)
                        put("name", sub.nameKey)
                        put("icon", sub.iconName)
                        put("sort", sub.sortOrder)
                    })
                }
            })
        })
    }
}.toString()

internal fun decodeCustomCategories(raw: String): Pair<List<com.gokhan.goflows.data.local.entity.CategoryEntity>, List<com.gokhan.goflows.data.local.entity.SubCategoryEntity>> {
    val cats = mutableListOf<com.gokhan.goflows.data.local.entity.CategoryEntity>()
    val subs = mutableListOf<com.gokhan.goflows.data.local.entity.SubCategoryEntity>()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return cats to subs
    for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
        val type = runCatching { TransactionType.valueOf(obj.optString("type")) }.getOrNull() ?: continue
        if (obj.optBoolean("custom", false)) {
            cats += com.gokhan.goflows.data.local.entity.CategoryEntity(
                id = id,
                type = type,
                nameKey = obj.optString("name"),
                iconName = obj.optString("icon", "category"),
                colorHex = obj.optString("color", "#5FA8A0"),
                isCustom = true,
                sortOrder = obj.optInt("sort", 0)
            )
        }
        val subArray = obj.optJSONArray("subs") ?: continue
        for (j in 0 until subArray.length()) {
            val sub = subArray.optJSONObject(j) ?: continue
            val subId = sub.optString("id").takeIf { it.isNotBlank() } ?: continue
            subs += com.gokhan.goflows.data.local.entity.SubCategoryEntity(
                id = subId,
                parentCategoryId = id,
                nameKey = sub.optString("name"),
                iconName = sub.optString("icon", "category"),
                isCustom = true,
                sortOrder = sub.optInt("sort", 0)
            )
        }
    }
    return cats to subs
}

internal fun encodeCategoryLimits(limits: Map<TransactionCategory, Double>): String = JSONObject().apply {
    limits.forEach { (category, amount) ->
        if (category.canHaveLimit && amount.isFinite() && amount > 0.0) put(category.name, amount)
    }
}.toString()

internal fun decodeCategoryLimits(prefs: SharedPreferences): Map<TransactionCategory, Double> {
    // Yeni kullanıcı hazır limitlerle değil, boş bir limit listesiyle başlar.
    if (!prefs.contains("category_limits_json")) return emptyMap()
    return runCatching {
        val json = JSONObject(prefs.getString("category_limits_json", "{}") ?: "{}")
        buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val storedName = keys.next()
                val category = TransactionCategory.fromLegacyName(storedName) ?: continue
                val amount = json.optDouble(storedName, Double.NaN)
                if (category.canHaveLimit && amount.isFinite() && amount > 0.0) {
                    put(category, maxOf(get(category) ?: 0.0, amount))
                }
            }
        }
    }.getOrDefault(emptyMap())
}

internal fun readSavedMoney(prefs: SharedPreferences, key: String, defaultValue: Double): Double =
    prefs.getString(key, null)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: defaultValue

/**
 * Birikim eklemesi. [fromBudget] true ise tutar ana bütçeden (harcanabilir tutardan) düşer;
 * false ise yalnızca birikime eklenir. Eski kayıtlar bütçeden düşülmüş sayılır.
 * Bu alan şimdilik buluta gönderilmez (Firestore kuralları yalnızca bilinen alanlara izin veriyor).
 */
data class SavingsContribution(
    val id: String = UUID.randomUUID().toString(),
    val amount: Double,
    val timestampMillis: Long = System.currentTimeMillis(),
    val fromBudget: Boolean = true
)

internal fun encodeSavingsContributions(items: List<SavingsContribution>): String = JSONArray().apply {
    items.forEach { item ->
        put(JSONObject().apply {
            put("id", item.id)
            put("amount", item.amount)
            put("timestampMillis", item.timestampMillis)
            put("fromBudget", item.fromBudget)
        })
    }
}.toString()

internal fun decodeSavingsContributions(prefs: SharedPreferences): List<SavingsContribution> {
    val raw = prefs.getString("savings_contributions_json", null) ?: return emptyList()
    return runCatching {
        val json = JSONArray(raw)
        buildList {
            val seen = mutableSetOf<String>()
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val amount = normalizeMoney(item.optDouble("amount", Double.NaN)) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                if (!seen.add(id)) continue
                add(
                    SavingsContribution(
                        id = id,
                        amount = amount,
                        timestampMillis = item.optLong("timestampMillis", System.currentTimeMillis()),
                        fromBudget = item.optBoolean("fromBudget", true)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
