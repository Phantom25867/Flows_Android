package com.gokhan.goflows.data.backup

import com.gokhan.goflows.data.model.TransactionType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull

/**
 * Geri yüklemeden önce yedek JSON'unun yapısını denetler.
 *
 * Amaç, bozuk ya da başka bir uygulamaya ait bir dosyanın mevcut verinin üzerine yazılmasını
 * önlemektir: eski kod bozuk `transactions_json`'u sessizce boş liste olarak okuyup bütün
 * işlemleri siliyordu. Android bağımlılığı yoktur (org.json değil kotlinx.serialization);
 * JVM birim testleriyle doğrudan test edilir.
 */
object BackupValidation {

    /** Geri yüklemeyi engelleyen sorun. Kullanıcıya değil, günlüğe yazılır. */
    enum class Problem {
        NOT_JSON_OBJECT,
        NOT_FLOWS_BACKUP,
        MALFORMED_SECTION,
        NO_VALID_TRANSACTIONS
    }

    /** `buildBackupJson`'un yazdığı alanlar; en az biri olmayan dosya Flows yedeği değildir. */
    private val KNOWN_KEYS = setOf(
        "transactions_json", "category_limits_json", "savings_contributions_json",
        "savings_target", "savings_current", "main_currency",
        "accounts_json", "investments_json", "custom_categories_json"
    )

    /** İçinde JSON metni taşıyan alanlar ve beklenen kök türü (true: dizi, false: nesne). */
    private val NESTED_SECTIONS = mapOf(
        "transactions_json" to true,
        "category_limits_json" to false,
        "savings_contributions_json" to true,
        "accounts_json" to true,
        "investments_json" to false,
        "custom_categories_json" to true
    )

    private val TRANSACTION_TYPES = TransactionType.entries.map { it.name }.toSet()

    /** Yedek geri yüklenebilir durumdaysa null, değilse sorunu döndürür. */
    fun problemOf(json: String): Problem? {
        val root = parse(json) as? JsonObject ?: return Problem.NOT_JSON_OBJECT
        if (root.keys.none { it in KNOWN_KEYS }) return Problem.NOT_FLOWS_BACKUP

        for ((key, expectsArray) in NESTED_SECTIONS) {
            val element = root[key] ?: continue
            val text = (element as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: return Problem.MALFORMED_SECTION
            // Boş bölüm "bu yedekte yok" demektir; geri yükleme o kısmı olduğu gibi bırakır.
            if (text.isBlank()) continue
            val nested = parse(text) ?: return Problem.MALFORMED_SECTION
            if (expectsArray && nested !is JsonArray) return Problem.MALFORMED_SECTION
            if (!expectsArray && nested !is JsonObject) return Problem.MALFORMED_SECTION
        }

        for (key in listOf("savings_target", "savings_current")) {
            val element = root[key] ?: continue
            val number = (element as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }
            if (number == null || !number.isFinite()) return Problem.MALFORMED_SECTION
        }

        val transactions = root["transactions_json"]
            ?.let { (it as JsonPrimitive).content }
            ?.takeIf { it.isNotBlank() }
            ?.let { parse(it) as JsonArray }
        if (transactions != null && transactions.isNotEmpty() && transactions.none(::isReadableTransaction)) {
            return Problem.NO_VALID_TRANSACTIONS
        }
        return null
    }

    /** Uygulamanın okuyabileceği bir işlem kaydı mı (tür ve pozitif tutar)? */
    private fun isReadableTransaction(element: JsonElement): Boolean {
        val obj = element as? JsonObject ?: return false
        val type = (obj["type"] as? JsonPrimitive)?.content ?: return false
        val amount = (obj["amount"] as? JsonPrimitive)?.doubleOrNull ?: return false
        return type in TRANSACTION_TYPES && amount.isFinite() && amount > 0.0
    }

    private fun parse(text: String): JsonElement? =
        runCatching { Json.parseToJsonElement(text) }.getOrNull()
}
