package com.gokhan.goflows.ui.screen

import android.content.Context
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.local.CategoryWithSubCategories
import com.gokhan.goflows.data.local.GoFlowsDatabase
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.data.local.entity.AccountEntity
import com.gokhan.goflows.data.local.entity.AssetEntity
import com.gokhan.goflows.data.local.entity.AssetTradeEntity
import com.gokhan.goflows.data.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * JSON yedeğinin tek tanımı. Ayarlar'daki elle yedek (ekrandaki durumdan) ve arka plandaki
 * otomatik Drive yedeği (cihazda kayıtlı veriden, [buildBackupJsonFromStorage]) aynı biçimi
 * üretir. Web ve iOS da bu biçimi okuduğu için alanlar yalnızca eklenebilir, değiştirilemez.
 */
internal fun buildBackupJson(
    transactions: List<TransactionItem>,
    categoryLimits: Map<TransactionCategory, Double>,
    savingsContributions: List<SavingsContribution>,
    savingsTarget: Double,
    savingsCurrent: Double,
    mainCurrencyCode: String,
    accounts: List<AccountEntity>,
    assets: List<AssetEntity>,
    trades: List<AssetTradeEntity>,
    categoryGroups: List<CategoryWithSubCategories>,
    monthlyLimit: Double = 0.0
): String = JSONObject().apply {
    put("transactions_json", encodeTransactions(transactions))
    put("category_limits_json", encodeCategoryLimits(categoryLimits))
    put("savings_contributions_json", encodeSavingsContributions(savingsContributions))
    put("savings_target", savingsTarget)
    put("savings_current", savingsCurrent)
    // 0 de yazılır: alan yoksa geri yüklemede mevcut limit olduğu gibi kalır ve silinmiş limit geri gelirdi.
    put("monthly_limit", if (monthlyLimit.isFinite()) monthlyLimit.coerceAtLeast(0.0) else 0.0)
    // Limitler ve birikim ana para biriminde tutulduğu için birimi de yedeklenir.
    put("main_currency", mainCurrencyCode)
    put("accounts_json", encodeAccounts(accounts))
    put("investments_json", encodeInvestments(assets, trades))
    // Özel kategoriler de yedeklenir; yoksa yedekteki işlemler kategorisini kaybeder.
    put("custom_categories_json", encodeCustomCategories(
        categoryGroups.filter { it.category.isCustom || it.subCategories.any { sub -> sub.isCustom } }
    ))
}.toString()

/**
 * Uygulama açık değilken aynı yedeği cihazdaki kayıtlı veriden üretir. İşlemler, ekranın her
 * değişiklikte yazdığı `transactions_json` kopyasından; hesaplar, yatırımlar ve kategoriler
 * kullanıcının Room veritabanından okunur (ekrandakiyle aynı sorgular ve sıralama).
 */
internal suspend fun buildBackupJsonFromStorage(context: Context, uid: String): String = withContext(Dispatchers.IO) {
    val prefs = UserDataStore.userPrefs(context, uid)
    val database = GoFlowsDatabase.getInstance(context, uid)
    val categoryDao = database.categoryDao()
    val investmentDao = database.investmentDao()
    buildBackupJson(
        transactions = decodeTransactions(prefs),
        categoryLimits = decodeCategoryLimits(prefs).filterKeys { it.canHaveLimit },
        savingsContributions = decodeSavingsContributions(prefs),
        savingsTarget = readSavedMoney(prefs, "savings_target", 0.0),
        savingsCurrent = readSavedMoney(prefs, "savings_current", 0.0),
        mainCurrencyCode = AppCurrency.fromSetting(prefs.getString("currency", null)).code,
        accounts = database.accountDao().observeAccounts().first(),
        assets = investmentDao.observeAssets().first(),
        trades = investmentDao.observeTrades().first(),
        categoryGroups = categoryDao.observeCategoriesWithSubCategories(TransactionType.EXPENSE).first() +
            categoryDao.observeCategoriesWithSubCategories(TransactionType.INCOME).first(),
        monthlyLimit = readSavedMoney(prefs, "monthly_limit", 0.0)
    )
}
