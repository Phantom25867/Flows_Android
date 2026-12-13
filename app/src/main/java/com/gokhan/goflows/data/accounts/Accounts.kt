package com.gokhan.goflows.data.accounts

import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.model.TransactionType

/**
 * Hesap türleri. Saklama adı enum adıdır; etiketler arayüz katmanında çözülür.
 * Saf Kotlin tutulur (Android bağımlılığı yok) ki JVM testleriyle doğrulanabilsin.
 */
enum class AccountType {
    CASH, BANK, CREDIT_CARD, SAVINGS;

    companion object {
        fun fromStorage(value: String?): AccountType =
            entries.firstOrNull { it.name == value } ?: BANK
    }
}

/** Bakiye hesabı için gereken hesap bilgisi. */
data class AccountInfo(
    val id: String,
    val currencyCode: String,
    val openingBalance: Double
)

/**
 * Bir işlemin hesaplara etkisi. Gelir/giderde [amount] kaydın kendi biriminde ([currencyCode]);
 * transferde [amount] kaynak hesaptan çıkan, [toAmount] hedef hesaba giren tutardır (hedef biriminde).
 */
data class AccountMovement(
    val accountId: String,
    val type: TransactionType,
    val amount: Double,
    val currencyCode: String,
    val toAccountId: String? = null,
    val toAmount: Double? = null
)

/** Hesabın kendi para birimindeki bakiyesi; [approximate] kur eksikliğinden tahmini olduğunu söyler. */
data class AccountBalance(val balance: Double, val approximate: Boolean = false)

object AccountBalances {
    /** Uygulamanın ilk (ve silinemeyen) hesabı; eski kayıtların tümü buna bağlıdır. */
    const val DEFAULT_ACCOUNT_ID = "default"

    /**
     * Her hesabın bakiyesi: açılış bakiyesi + gelirler − giderler ± transferler.
     * Hesabın biriminden farklı birimdeki kayıtlar kurla çevrilir; kur yoksa tutar olduğu gibi
     * eklenir ve bakiye "tahmini" işaretlenir. Bilinmeyen hesaba ait kayıtlar yok sayılır.
     */
    fun compute(
        accounts: List<AccountInfo>,
        movements: List<AccountMovement>,
        rates: ExchangeRates?
    ): Map<String, AccountBalance> {
        val byId = accounts.associateBy { it.id }
        val totals = accounts.associate { it.id to it.openingBalance }.toMutableMap()
        val approximate = mutableSetOf<String>()

        fun add(accountId: String, amount: Double, currencyCode: String) {
            val account = byId[accountId] ?: return
            val converted = convert(amount, currencyCode, account.currencyCode, rates)
            if (converted == null) approximate += accountId
            totals[accountId] = (totals[accountId] ?: 0.0) + (converted ?: amount)
        }

        movements.forEach { move ->
            if (!move.amount.isFinite()) return@forEach
            when (move.type) {
                TransactionType.INCOME -> add(move.accountId, move.amount, move.currencyCode)
                TransactionType.EXPENSE -> add(move.accountId, -move.amount, move.currencyCode)
                TransactionType.TRANSFER -> {
                    add(move.accountId, -move.amount, move.currencyCode)
                    val target = move.toAccountId?.let { byId[it] } ?: return@forEach
                    val received = move.toAmount?.takeIf { it.isFinite() }
                    if (received != null) {
                        totals[target.id] = (totals[target.id] ?: 0.0) + received
                    } else {
                        add(target.id, move.amount, move.currencyCode)
                    }
                }
            }
        }
        return totals.mapValues { (id, value) -> AccountBalance(value, id in approximate) }
    }

    /** Hesap bakiyelerinin [mainCurrency] cinsinden toplamı; çevrilemeyen hesap varsa ikinci değer true. */
    fun total(
        accounts: List<AccountInfo>,
        balances: Map<String, AccountBalance>,
        mainCurrency: String,
        rates: ExchangeRates?
    ): Pair<Double, Boolean> {
        var sum = 0.0
        var approximate = false
        accounts.forEach { account ->
            val balance = balances[account.id] ?: return@forEach
            if (balance.approximate) approximate = true
            val converted = convert(balance.balance, account.currencyCode, mainCurrency, rates)
            if (converted == null) approximate = true
            sum += converted ?: balance.balance
        }
        return sum to approximate
    }

    /**
     * Transferde karşı tarafa geçen tutarın önerisi: aynı birimde aynı tutar, farklı birimde
     * güncel kurla çevrilmiş ve hedef birimin ondalık sayısına yuvarlanmış tutar.
     */
    fun suggestTransferAmount(
        amount: Double,
        fromCurrency: String,
        toCurrency: String,
        rates: ExchangeRates?,
        fractionDigits: Int = 2
    ): Double? {
        val converted = convert(amount, fromCurrency, toCurrency, rates) ?: return null
        return java.math.BigDecimal.valueOf(converted)
            .setScale(fractionDigits, java.math.RoundingMode.HALF_UP)
            .toDouble()
    }

    private fun convert(amount: Double, from: String, to: String, rates: ExchangeRates?): Double? =
        if (from.equals(to, ignoreCase = true)) amount else rates?.convert(amount, from, to)
}
