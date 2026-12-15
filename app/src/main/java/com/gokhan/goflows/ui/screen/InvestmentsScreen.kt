package com.gokhan.goflows.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gokhan.goflows.R
import com.gokhan.goflows.data.accounts.AccountMovement
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.investments.AssetKind
import com.gokhan.goflows.data.investments.AssetSearchResult
import com.gokhan.goflows.data.investments.AssetUnit
import com.gokhan.goflows.data.investments.InvestmentValuation
import com.gokhan.goflows.data.investments.MetalCatalog
import com.gokhan.goflows.data.investments.MetalProduct
import com.gokhan.goflows.data.investments.Position
import com.gokhan.goflows.data.investments.PriceRepository
import com.gokhan.goflows.data.investments.PriceRequest
import com.gokhan.goflows.data.investments.PriceSource
import com.gokhan.goflows.data.investments.Quote
import com.gokhan.goflows.data.investments.StockMarkets
import com.gokhan.goflows.data.investments.TradeInfo
import com.gokhan.goflows.data.investments.TradeSide
import com.gokhan.goflows.data.local.entity.AccountEntity
import com.gokhan.goflows.data.local.entity.AssetEntity
import com.gokhan.goflows.data.local.entity.AssetTradeEntity
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural
import com.gokhan.goflows.settings.BalancePrivacy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.UUID
import kotlin.math.abs

// -----------------------------------------------------------------------------
// YATIRIMLAR: model yardımcıları
// -----------------------------------------------------------------------------

private val GoldColor = Color(0xFFF5C542)
private val SilverColor = Color(0xFFC0C7D1)
private val StockColor = Color(0xFF38BDF8)
private val CryptoColor = Color(0xFFF7931A)

/** Ekranda gösterilen varlık: pozisyon, güncel birim fiyat (varlık biriminde) ve ana birimdeki değer. */
internal data class HoldingUi(
    val asset: AssetEntity,
    val trades: List<AssetTradeEntity>,
    val position: Position,
    val unitPrice: Double?,
    val changePercent: Double?,
    val updatedAt: Long?,
    val valueMain: Double?,
    val profitMain: Double?
) {
    val kind: AssetKind get() = runCatching { AssetKind.valueOf(asset.kind) }.getOrDefault(AssetKind.STOCK)
    val value: Double? get() = unitPrice?.let { position.marketValue(it) }
    val profit: Double? get() = unitPrice?.let { position.unrealizedProfit(it) }
    val profitPercent: Double? get() = unitPrice?.let { position.unrealizedPercent(it) }
}

/** Portföy özeti (ana birimde). [approximate]: bazı varlıkların fiyatı veya kuru yok. */
data class PortfolioSummary(
    val total: Double,
    val profit: Double,
    val cost: Double,
    val count: Int,
    val approximate: Boolean
) {
    val profitPercent: Double? get() = if (cost > 0.0) profit / cost * 100.0 else null
}

private fun converter(rates: ExchangeRates?): (Double, String, String) -> Double? = { amount, from, to ->
    if (from.equals(to, ignoreCase = true)) amount else rates?.convert(amount, from, to)
}

internal fun AssetEntity.priceRequest(fallbackCurrency: String): PriceRequest {
    val key = InvestmentValuation.priceKey(sourceOf(this), symbol)
    return PriceRequest(key.source, key.symbol, currencyCode.ifBlank { fallbackCurrency })
}

private fun sourceOf(asset: AssetEntity): PriceSource = PriceSource.fromStorage(asset.source) ?: PriceSource.YAHOO

/** Varlığın güncel fiyatı; PriceRepository.quotes durumundan okunduğu için fiyat gelince ekran yenilenir. */
private fun quoteOf(asset: AssetEntity, currency: String): Quote? {
    val key = InvestmentValuation.priceKey(sourceOf(asset), asset.symbol)
    return PriceRepository.quoteFor(key.source, key.symbol, currency)
}

private fun unitPriceOf(asset: AssetEntity, currency: String, rates: ExchangeRates?, useAsk: Boolean = false): Double? {
    if (currency.isBlank()) return null
    val key = InvestmentValuation.priceKey(sourceOf(asset), asset.symbol)
    return InvestmentValuation.unitPrice(quoteOf(asset, currency), key.factor, currency, useAsk, converter(rates))
}

internal fun computeHoldings(
    assets: List<AssetEntity>,
    trades: List<AssetTradeEntity>,
    rates: ExchangeRates?,
    mainCode: String
): List<HoldingUi> {
    val byAsset = trades.groupBy { it.assetId }
    val convert = converter(rates)
    return assets.map { asset ->
        val assetTrades = byAsset[asset.id].orEmpty().sortedBy { it.timestamp }
        val position = Position.of(
            assetTrades.map {
                TradeInfo(if (it.side == TradeSide.SELL.name) TradeSide.SELL else TradeSide.BUY, it.quantity, it.unitPrice, it.timestamp)
            }
        )
        val quote = quoteOf(asset, asset.currencyCode)
        val unitPrice = unitPriceOf(asset, asset.currencyCode, rates)
        val valueMain = unitPrice?.let { convert(position.marketValue(it), asset.currencyCode, mainCode) }
        val profitMain = unitPrice?.let { convert(position.unrealizedProfit(it), asset.currencyCode, mainCode) }
        HoldingUi(asset, assetTrades, position, unitPrice, quote?.changePercent, quote?.updatedAtMillis, valueMain, profitMain)
    }
}

internal fun summarize(holdings: List<HoldingUi>): PortfolioSummary {
    val open = holdings.filter { it.position.quantity > 0.0 }
    var total = 0.0
    var profit = 0.0
    var approximate = false
    open.forEach { holding ->
        val value = holding.valueMain
        val gain = holding.profitMain
        if (value == null || gain == null) approximate = true
        total += value ?: 0.0
        profit += gain ?: 0.0
    }
    return PortfolioSummary(total, profit, total - profit, open.size, approximate)
}

/**
 * Alım/satımların hesap bakiyelerine etkisi: alım hesaptan çıkar (gider gibi), satış hesaba girer.
 * Bunlar yalnızca bakiye hesabında kullanılır; bütçe ve raporlarda gelir/gider sayılmaz.
 */
internal fun tradeMovements(trades: List<AssetTradeEntity>, accounts: List<AccountEntity>): List<AccountMovement> {
    val currencyOf = accounts.associate { it.id to it.currencyCode }
    return trades.mapNotNull { trade ->
        val accountId = trade.accountId ?: return@mapNotNull null
        val cash = trade.cashAmount ?: return@mapNotNull null
        val currency = currencyOf[accountId] ?: return@mapNotNull null
        AccountMovement(
            accountId = accountId,
            type = if (trade.side == TradeSide.SELL.name) TransactionType.INCOME else TransactionType.EXPENSE,
            amount = cash,
            currencyCode = currency
        )
    }
}

internal fun metalName(product: MetalProduct): String = txt(
    when (product.nameKey) {
        "metal_gold_gram" -> R.string.metal_gold_gram
        "metal_gold_quarter" -> R.string.metal_gold_quarter
        "metal_gold_half" -> R.string.metal_gold_half
        "metal_gold_full" -> R.string.metal_gold_full
        "metal_gold_ata" -> R.string.metal_gold_ata
        "metal_gold_ata5" -> R.string.metal_gold_ata5
        "metal_gold_gremse" -> R.string.metal_gold_gremse
        "metal_gold_22k" -> R.string.metal_gold_22k
        "metal_gold_18k" -> R.string.metal_gold_18k
        "metal_gold_14k" -> R.string.metal_gold_14k
        "metal_silver_gram" -> R.string.metal_silver_gram
        "metal_gold_ounce" -> R.string.metal_gold_ounce
        else -> R.string.metal_silver_ounce
    }
)

/** Altın ürünlerinin adı arayüz dilinde çözülür; hisse ve kriptoda kaynaktan gelen ad saklanır. */
internal val AssetEntity.displayName: String
    get() = MetalCatalog.byId(symbol)?.let { metalName(it) } ?: name.ifBlank { symbol }

private val AssetEntity.subtitle: String
    get() = when (PriceSource.fromStorage(source)) {
        PriceSource.YAHOO -> symbol
        PriceSource.COINGECKO -> txt(R.string.inv_kind_crypto)
        else -> txt(if (kind == AssetKind.SILVER.name) R.string.inv_kind_silver else R.string.inv_kind_gold)
    }

private fun kindIcon(kind: AssetKind): ImageVector = when (kind) {
    AssetKind.GOLD, AssetKind.SILVER -> Icons.Default.Toll
    AssetKind.STOCK -> Icons.Default.Insights
    AssetKind.CRYPTO -> Icons.Default.CurrencyBitcoin
}

private fun kindColor(kind: AssetKind): Color = when (kind) {
    AssetKind.GOLD -> GoldColor
    AssetKind.SILVER -> SilverColor
    AssetKind.STOCK -> StockColor
    AssetKind.CRYPTO -> CryptoColor
}

private fun unitOf(asset: AssetEntity): AssetUnit = runCatching { AssetUnit.valueOf(asset.unit) }.getOrDefault(AssetUnit.PIECE)

/** Miktar: en fazla 8 ondalık, binlik ayraçlı ("1.250", "0,0035"). */
internal fun formatQuantity(value: Double): String =
    NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        maximumFractionDigits = 8
        minimumFractionDigits = 0
        roundingMode = RoundingMode.HALF_UP
    }.format(if (value.isFinite()) value else 0.0)

/** Miktar ve birimi ("2 adet", "10,5 gram"); kripto biriminde yalnızca sayı yazılır. */
private fun quantityWithUnit(value: Double, unit: AssetUnit): String = when (unit) {
    AssetUnit.GRAM -> "${formatQuantity(value)} ${txt(R.string.inv_unit_gram)}"
    AssetUnit.OUNCE -> "${formatQuantity(value)} ${txt(R.string.inv_unit_ounce)}"
    AssetUnit.PIECE, AssetUnit.SHARE -> "${formatQuantity(value)} ${txt(R.string.inv_unit_piece)}"
    AssetUnit.COIN -> formatQuantity(value)
}

/**
 * Herhangi bir ISO birimde tutar. Uygulamanın para birimi listesinde olmayan birimler
 * (ör. bir hissenin işlem gördüğü birim) kodla yazılır. Küçük birim fiyatlarında
 * (kripto) daha fazla ondalık gösterilir.
 */
internal fun formatMoneyCode(amount: Double, code: String, precise: Boolean = false): String {
    if (BalancePrivacy.hidden) return "•••••"
    val currency = AppCurrency.fromCode(code)
    val absolute = abs(amount)
    if (currency != null && (!precise || absolute >= 1.0)) return formatCurrency(absolute, currency = currency)
    val digits = when {
        !precise -> currency?.fractionDigits ?: 2
        absolute >= 1.0 -> 2
        absolute >= 0.01 -> 4
        else -> 8
    }
    val number = NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        minimumFractionDigits = minOf(digits, 2)
        maximumFractionDigits = digits
        roundingMode = RoundingMode.HALF_UP
    }.format(absolute)
    return if (currency != null) "${currency.symbol}$number" else "$number $code"
}

private fun signedMoney(amount: Double, code: String): String {
    val text = formatMoneyCode(amount, code)
    if (BalancePrivacy.hidden || abs(amount) < 0.005) return text
    return (if (amount > 0) "+" else "−") + text
}

private fun formatSignedPercent(value: Double): String {
    // Yüzde işaretinin yeri dile göre değişir: tr "%1,25", en "1.25%", fr "1,25 %".
    val number = NumberFormat.getPercentInstance(Strings.locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(abs(value) / 100.0)
    val sign = when {
        value > 0.004 -> "+"
        value < -0.004 -> "−"
        else -> ""
    }
    return sign + number
}

private fun profitColor(value: Double?): Color = when {
    value == null -> GoFlowsColors.textSecondary
    value > 0.004 -> GoFlowsColors.green
    value < -0.004 -> GoFlowsColors.red
    else -> GoFlowsColors.textSecondary
}

/** Miktar/fiyat girişi: virgül veya nokta ondalık; 8 ondalığa kadar (kripto için). */
internal fun parseDecimalInput(raw: String): Double? {
    val cleaned = raw.trim().replace(" ", "").replace(" ", "")
    if (cleaned.isEmpty()) return null
    val normalized = when {
        cleaned.contains(',') && cleaned.contains('.') ->
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) cleaned.replace(".", "").replace(',', '.')
            else cleaned.replace(",", "")
        cleaned.contains(',') -> cleaned.replace(',', '.')
        else -> cleaned
    }
    val value = normalized.toBigDecimalOrNull() ?: return null
    if (value <= BigDecimal.ZERO) return null
    return value.setScale(8, RoundingMode.HALF_UP).toDouble().takeIf { it.isFinite() && it > 0.0 }
}

/** Tutarı düzenleme alanına yazar: en fazla 2 ondalık, binlik ayırıcısız (görsel biçim alanda uygulanır). */
private fun formatAmountInput(value: Double): String =
    NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        isGroupingUsed = false
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }.format(value)

/** Fiyatı düzenleme alanına yazar: 1'in altındaki fiyatlarda 8 ondalığa kadar. */
private fun formatDecimalInput(value: Double): String =
    NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        isGroupingUsed = false
        minimumFractionDigits = 0
        maximumFractionDigits = if (abs(value) < 1.0) 8 else 2
        roundingMode = RoundingMode.HALF_UP
    }.format(value)

// -----------------------------------------------------------------------------
// YEDEKLEME (JSON)
// -----------------------------------------------------------------------------

internal fun encodeInvestments(assets: List<AssetEntity>, trades: List<AssetTradeEntity>): String = JSONObject().apply {
    put("assets", JSONArray().apply {
        assets.forEach { a ->
            put(JSONObject().apply {
                put("id", a.id); put("kind", a.kind); put("source", a.source); put("symbol", a.symbol)
                put("name", a.name); put("unit", a.unit); put("currencyCode", a.currencyCode)
                put("sortOrder", a.sortOrder); put("createdAt", a.createdAt)
            })
        }
    })
    put("trades", JSONArray().apply {
        trades.forEach { t ->
            put(JSONObject().apply {
                put("id", t.id); put("assetId", t.assetId); put("side", t.side); put("quantity", t.quantity)
                put("unitPrice", t.unitPrice); put("timestamp", t.timestamp); put("note", t.note)
                t.accountId?.let { put("accountId", it) }
                t.cashAmount?.let { put("cashAmount", it) }
            })
        }
    })
}.toString()

internal fun decodeInvestments(raw: String): Pair<List<AssetEntity>, List<AssetTradeEntity>>? = runCatching {
    val root = JSONObject(raw)
    val assets = root.optJSONArray("assets")?.let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            AssetEntity(
                id = o.getString("id"), kind = o.getString("kind"), source = o.getString("source"),
                symbol = o.getString("symbol"), name = o.optString("name"), unit = o.optString("unit", AssetUnit.PIECE.name),
                currencyCode = o.getString("currencyCode"), sortOrder = o.optInt("sortOrder"), createdAt = o.optLong("createdAt")
            )
        }
    }.orEmpty()
    val trades = root.optJSONArray("trades")?.let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            AssetTradeEntity(
                id = o.getString("id"), assetId = o.getString("assetId"), side = o.getString("side"),
                quantity = o.getDouble("quantity"), unitPrice = o.getDouble("unitPrice"), timestamp = o.optLong("timestamp"),
                accountId = o.optString("accountId").takeIf { o.has("accountId") && it.isNotBlank() },
                cashAmount = if (o.has("cashAmount")) o.getDouble("cashAmount") else null,
                note = o.optString("note")
            )
        }
    }.orEmpty()
    assets to trades
}.getOrNull()

// -----------------------------------------------------------------------------
// YATIRIMLAR EKRANI
// -----------------------------------------------------------------------------

private sealed interface InvestmentDialog {
    data object Add : InvestmentDialog
    data class Detail(val assetId: String) : InvestmentDialog
    // existing doluysa var olan alım/satım düzenlenir; kapanınca varlık ayrıntısına dönülür.
    data class Trade(val asset: AssetEntity, val side: TradeSide, val existing: AssetTradeEntity? = null) : InvestmentDialog
}

@Composable
internal fun InvestmentsScreen(
    assets: List<AssetEntity>,
    trades: List<AssetTradeEntity>,
    accounts: List<AccountUi>,
    rates: ExchangeRates?,
    country: AppCountry,
    onBack: () -> Unit,
    onSaveTrade: (AssetEntity, AssetTradeEntity) -> Unit,
    onDeleteTrade: (AssetTradeEntity) -> Unit,
    onDeleteAsset: (AssetEntity) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainCode = CurrencyPreference.main.code
    var dialog by remember { mutableStateOf<InvestmentDialog?>(null) }

    val holdings = computeHoldings(assets, trades, rates, mainCode)
    val summary = summarize(holdings)
    val visible = holdings.filter { it.position.quantity > 0.0 || it.trades.isEmpty() }
    val closed = holdings.filter { it.position.quantity <= 0.0 && it.trades.isNotEmpty() }

    fun refresh(force: Boolean) {
        scope.launch { PriceRepository.refresh(context, assets.map { it.priceRequest(mainCode) }, force) }
    }
    LaunchedEffect(assets.map { it.id }) { refresh(force = false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1001f)
            .background(GoFlowsColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = txt(R.string.geri), tint = Color.White)
            }
            Text(
                txt(R.string.inv_title),
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (PriceRepository.isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(12.dp).size(22.dp),
                    color = GoFlowsColors.green,
                    strokeWidth = 2.dp
                )
            } else {
                IconButton(onClick = { refresh(force = true) }, enabled = assets.isNotEmpty()) {
                    Icon(Icons.Default.Refresh, contentDescription = txt(R.string.inv_refresh), tint = GoFlowsColors.textSecondary)
                }
            }
            IconButton(onClick = { dialog = InvestmentDialog.Add }) {
                Icon(Icons.Default.Add, contentDescription = txt(R.string.inv_add), tint = GoFlowsColors.green)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "total") { PortfolioCard(summary) }

            if (holdings.isEmpty()) {
                item(key = "empty") {
                    Text(
                        txt(R.string.inv_empty),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            }

            items(visible, key = { it.asset.id }) { holding ->
                HoldingRow(holding) { dialog = InvestmentDialog.Detail(holding.asset.id) }
            }

            item(key = "add") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { dialog = InvestmentDialog.Add },
                    shape = RoundedCornerShape(16.dp),
                    color = GoFlowsColors.surface,
                    border = BorderStroke(1.dp, GoFlowsColors.divider)
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = GoFlowsColors.green)
                        Spacer(Modifier.width(8.dp))
                        Text(txt(R.string.inv_add), color = GoFlowsColors.green, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (closed.isNotEmpty()) {
                item(key = "closed_header") {
                    Text(
                        txt(R.string.inv_closed_section),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                }
                items(closed, key = { it.asset.id }) { holding ->
                    HoldingRow(holding, dimmed = true) { dialog = InvestmentDialog.Detail(holding.asset.id) }
                }
            }

            item(key = "sources") {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (PriceRepository.lastRefreshFailed) {
                        Text(txt(R.string.inv_refresh_failed), color = GoFlowsColors.orange, fontSize = 12.sp)
                    }
                    if (PriceRepository.lastRefreshMillis > 0L) {
                        Text(
                            txt(R.string.inv_updated, formatLocalized("Hm", PriceRepository.lastRefreshMillis)),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Text(txt(R.string.inv_sources, PriceRepository.SOURCES), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                }
            }
        }
    }

    when (val current = dialog) {
        null -> Unit
        InvestmentDialog.Add -> AddInvestmentDialog(
            country = country,
            mainCode = mainCode,
            rates = rates,
            onPick = { draft -> dialog = InvestmentDialog.Trade(draft, TradeSide.BUY) },
            onDismiss = { dialog = null }
        )
        is InvestmentDialog.Detail -> {
            val holding = holdings.firstOrNull { it.asset.id == current.assetId }
            if (holding == null) {
                dialog = null
            } else {
                AssetDetailDialog(
                    holding = holding,
                    accounts = accounts,
                    onBuy = { dialog = InvestmentDialog.Trade(holding.asset, TradeSide.BUY) },
                    onSell = { dialog = InvestmentDialog.Trade(holding.asset, TradeSide.SELL) },
                    onEditTrade = { trade ->
                        val side = runCatching { TradeSide.valueOf(trade.side) }.getOrDefault(TradeSide.BUY)
                        dialog = InvestmentDialog.Trade(holding.asset, side, trade)
                    },
                    onDeleteTrade = onDeleteTrade,
                    onDeleteAsset = {
                        onDeleteAsset(holding.asset)
                        dialog = null
                    },
                    onDismiss = { dialog = null }
                )
            }
        }
        is InvestmentDialog.Trade -> {
            val held = holdings.firstOrNull { it.asset.id == current.asset.id }?.position?.quantity ?: 0.0
            val existing = current.existing
            // Düzenlemeden çıkınca kullanıcı geldiği varlık ayrıntısına döner.
            val afterClose: () -> Unit = {
                dialog = if (existing != null) InvestmentDialog.Detail(current.asset.id) else null
            }
            TradeEditorDialog(
                asset = current.asset,
                side = current.side,
                // Satış düzenlenirken kaydın kendi miktarı da satılabilir sayılır.
                available = if (existing != null && current.side == TradeSide.SELL) held + existing.quantity else held,
                // Alım düzenlenirken sonraki satışlar nedeniyle eldeki miktar eksiye düşmemelidir.
                minQuantity = if (existing != null && current.side == TradeSide.BUY) {
                    (existing.quantity - held).coerceAtLeast(0.0)
                } else 0.0,
                existing = existing,
                accounts = accounts.filter { !it.isArchived || it.id == existing?.accountId },
                rates = rates,
                onSave = { asset, trade ->
                    onSaveTrade(asset, trade)
                    afterClose()
                },
                onDismiss = afterClose
            )
        }
    }
}

@Composable
private fun PortfolioCard(summary: PortfolioSummary) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(txt(R.string.inv_total), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
            Text(
                (if (summary.approximate) "≈ " else "") + formatCurrency(summary.total),
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            if (summary.count > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(txt(R.string.inv_profit) + ": ", color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                    Text(
                        signedMoney(summary.profit, CurrencyPreference.main.code) +
                            (summary.profitPercent?.let { "  (${formatSignedPercent(it)})" } ?: ""),
                        color = profitColor(summary.profit),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    txtPlural(R.plurals.inv_count, summary.count) +
                        if (summary.approximate) " · " + txt(R.string.inv_approx) else "",
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun AssetIcon(kind: AssetKind, dimmed: Boolean = false) {
    val color = kindColor(kind)
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (dimmed) 0.08f else 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(kindIcon(kind), contentDescription = null, tint = color.copy(alpha = if (dimmed) 0.5f else 1f))
    }
}

@Composable
private fun HoldingRow(holding: HoldingUi, dimmed: Boolean = false, onClick: () -> Unit) {
    val asset = holding.asset
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            AssetIcon(holding.kind, dimmed)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    asset.displayName,
                    color = if (dimmed) GoFlowsColors.textSecondary else Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val priceText = holding.unitPrice?.let { formatMoneyCode(it, asset.currencyCode, precise = true) } ?: "—"
                Text(
                    "${quantityWithUnit(holding.position.quantity, unitOf(asset))} · $priceText",
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    holding.value?.let { formatMoneyCode(it, asset.currencyCode) } ?: "—",
                    color = if (dimmed) GoFlowsColors.textSecondary else Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                val percent = holding.profitPercent
                val change = holding.changePercent
                when {
                    percent != null && holding.position.quantity > 0.0 -> Text(
                        formatSignedPercent(percent),
                        color = profitColor(percent),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    change != null -> Text(
                        txt(R.string.inv_today, formatSignedPercent(change)),
                        color = profitColor(change),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// VARLIK EKLEME (altın / hisse / kripto seçimi)
// -----------------------------------------------------------------------------

private enum class AddTab { METALS, STOCKS, CRYPTO }

/** Arama kutusu boşken gösterilen yaygın kripto paralar. */
private val PopularCrypto = listOf(
    AssetSearchResult("bitcoin", "Bitcoin", "BTC"),
    AssetSearchResult("ethereum", "Ethereum", "ETH"),
    AssetSearchResult("tether", "Tether", "USDT"),
    AssetSearchResult("binancecoin", "BNB", "BNB"),
    AssetSearchResult("solana", "Solana", "SOL"),
    AssetSearchResult("ripple", "XRP", "XRP"),
    AssetSearchResult("cardano", "Cardano", "ADA"),
    AssetSearchResult("dogecoin", "Dogecoin", "DOGE")
)

private fun newAssetId(): String = "ast_" + UUID.randomUUID().toString().replace("-", "")

@Composable
private fun AddInvestmentDialog(
    country: AppCountry,
    mainCode: String,
    rates: ExchangeRates?,
    onPick: (AssetEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(AddTab.METALS) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<AssetSearchResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val products = remember(country) { MetalCatalog.forCountry(country) }

    fun draft(product: MetalProduct) = AssetEntity(
        id = newAssetId(),
        kind = product.kind.name,
        source = product.source.name,
        symbol = product.id,
        name = "",
        unit = product.unit.name,
        // Kuyumcu fiyatları TRY'dir; ons fiyatları kullanıcının ana biriminde istenir.
        currencyCode = if (product.source == PriceSource.ALTINKAYNAK) "TRY" else mainCode,
        sortOrder = 0,
        createdAt = System.currentTimeMillis()
    )

    LaunchedEffect(products) {
        PriceRepository.refresh(context, products.map { draft(it).priceRequest(mainCode) })
    }
    LaunchedEffect(tab, query) {
        failed = false
        if (tab == AddTab.METALS || query.isBlank()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(400)
        searching = true
        results = runCatching {
            if (tab == AddTab.STOCKS) {
                StockMarkets.rankForCountry(PriceRepository.searchStocks(query), country) { it.symbol }
            } else {
                PriceRepository.searchCrypto(query)
            }
        }.getOrElse {
            failed = true
            emptyList()
        }
        searching = false
    }

    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        title = { Text(txt(R.string.inv_add), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AddTab.entries.forEach { option ->
                        val selected = option == tab
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    tab = option
                                    query = ""
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) GoFlowsColors.cardActive else GoFlowsColors.surface,
                            border = BorderStroke(1.dp, if (selected) GoFlowsColors.green else GoFlowsColors.divider)
                        ) {
                            Text(
                                txt(
                                    when (option) {
                                        AddTab.METALS -> R.string.inv_tab_metals
                                        AddTab.STOCKS -> R.string.inv_tab_stocks
                                        AddTab.CRYPTO -> R.string.inv_tab_crypto
                                    }
                                ),
                                color = if (selected) Color.White else GoFlowsColors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp).fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                if (tab != AddTab.METALS) {
                    // Hisse/kripto sekmesine geçince arama alanı odaklanır; doğrudan yazılabilir.
                    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    LaunchedEffect(tab) { runCatching { searchFocus.requestFocus() } }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(40) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = GoFlowsColors.textSecondary) },
                        placeholder = {
                            Text(txt(if (tab == AddTab.STOCKS) R.string.inv_search_stock_hint else R.string.inv_search_crypto_hint))
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        colors = dialogFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocus)
                    )
                }

                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (tab) {
                        AddTab.METALS -> products.forEach { product ->
                            val asset = draft(product)
                            val price = unitPriceOf(asset, asset.currencyCode, rates)
                            PickRow(
                                kind = product.kind,
                                title = metalName(product),
                                subtitle = when (product.unit) {
                                    AssetUnit.GRAM -> txt(R.string.inv_unit_gram)
                                    AssetUnit.OUNCE -> txt(R.string.inv_unit_ounce)
                                    else -> txt(R.string.inv_unit_piece)
                                },
                                trailing = price?.let { formatMoneyCode(it, asset.currencyCode) } ?: "",
                                onClick = { onPick(asset) }
                            )
                        }
                        AddTab.STOCKS, AddTab.CRYPTO -> {
                            val list = if (tab == AddTab.CRYPTO && query.isBlank()) PopularCrypto else results
                            when {
                                searching -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = GoFlowsColors.green, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                                }
                                failed -> Text(txt(R.string.inv_search_failed), color = GoFlowsColors.orange, fontSize = 13.sp)
                                list.isEmpty() && query.isNotBlank() ->
                                    Text(txt(R.string.inv_no_results), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                                else -> {
                                    if (tab == AddTab.CRYPTO && query.isBlank()) {
                                        Text(txt(R.string.inv_popular), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    list.forEach { result ->
                                        val isStock = tab == AddTab.STOCKS
                                        PickRow(
                                            kind = if (isStock) AssetKind.STOCK else AssetKind.CRYPTO,
                                            title = result.name,
                                            subtitle = if (isStock) "${result.symbol} · ${result.exchange}" else result.exchange,
                                            trailing = "",
                                            onClick = {
                                                onPick(
                                                    AssetEntity(
                                                        id = newAssetId(),
                                                        kind = if (isStock) AssetKind.STOCK.name else AssetKind.CRYPTO.name,
                                                        source = if (isStock) PriceSource.YAHOO.name else PriceSource.COINGECKO.name,
                                                        symbol = result.symbol,
                                                        name = result.name,
                                                        unit = if (isStock) AssetUnit.SHARE.name else AssetUnit.COIN.name,
                                                        // Hissenin birimi ilk fiyatla öğrenilir (THYAO.IS → TRY, AAPL → USD).
                                                        currencyCode = if (isStock) "" else mainCode,
                                                        sortOrder = 0,
                                                        createdAt = System.currentTimeMillis()
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun PickRow(kind: AssetKind, title: String, subtitle: String, trailing: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GoFlowsColors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(kindIcon(kind), contentDescription = null, tint = kindColor(kind), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = GoFlowsColors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(trailing, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

// -----------------------------------------------------------------------------
// ALIM / SATIM
// -----------------------------------------------------------------------------

@Composable
private fun TradeEditorDialog(
    asset: AssetEntity,
    side: TradeSide,
    available: Double,
    accounts: List<AccountUi>,
    rates: ExchangeRates?,
    onSave: (AssetEntity, AssetTradeEntity) -> Unit,
    onDismiss: () -> Unit,
    existing: AssetTradeEntity? = null,
    minQuantity: Double = 0.0
) {
    val context = LocalContext.current
    val mainCode = CurrencyPreference.main.code
    var loading by remember { mutableStateOf(true) }
    // Var olan kayıt düzenleniyorsa alanlar onun değerleriyle dolar; fiyat önerisi üzerine yazmaz.
    var quantityText by remember { mutableStateOf(existing?.let { formatDecimalInput(it.quantity) } ?: "") }
    var priceText by remember { mutableStateOf(existing?.let { formatDecimalInput(it.unitPrice) } ?: "") }
    var priceEdited by remember { mutableStateOf(existing != null) }
    var amountText by remember { mutableStateOf(existing?.let { formatAmountInput(it.quantity * it.unitPrice) } ?: "") }
    // Son düzenlenen alan tutarsa miktar, miktarsa tutar hesaplanır.
    var amountDriven by remember { mutableStateOf(false) }
    var linkAccount by remember { mutableStateOf(existing?.accountId != null) }
    var accountId by remember { mutableStateOf(existing?.accountId ?: accounts.firstOrNull()?.id) }

    LaunchedEffect(asset.id) {
        loading = true
        PriceRepository.refresh(context, listOf(asset.priceRequest(mainCode)))
        loading = false
    }

    // Hissenin birimi kayıtlı değilse (yeni hisse) fiyatın geldiği birim kullanılır.
    val currency = asset.currencyCode.ifBlank { quoteOf(asset, mainCode)?.currency.orEmpty() }
    // Alımda kuyumcunun satış fiyatı, satışta alış fiyatı önerilir.
    val suggested = unitPriceOf(asset, currency, rates, useAsk = side == TradeSide.BUY)
    LaunchedEffect(suggested) {
        if (!priceEdited && suggested != null) priceText = formatDecimalInput(suggested)
    }

    fun onQuantityChange(v: String) {
        quantityText = v.take(20)
        amountDriven = false
        val q = parseDecimalInput(v)
        val p = parseDecimalInput(priceText)
        amountText = if (q != null && p != null) formatAmountInput(q * p) else ""
    }
    fun onAmountChange(v: String) {
        amountText = MoneyInput.sanitize(v, 2, CurrencyPreference.locale)
        amountDriven = true
        val a = parseDecimalInput(amountText)
        val p = parseDecimalInput(priceText)
        quantityText = if (a != null && p != null) formatDecimalInput(a / p) else ""
    }
    // Fiyat her değiştiğinde (elle ya da öneriyle) diğer alan yeniden hesaplanır.
    LaunchedEffect(priceText) {
        val p = parseDecimalInput(priceText) ?: return@LaunchedEffect
        if (amountDriven) {
            parseDecimalInput(amountText)?.let { quantityText = formatDecimalInput(it / p) }
        } else {
            parseDecimalInput(quantityText)?.let { amountText = formatAmountInput(it * p) }
        }
    }

    val quantity = parseDecimalInput(quantityText)
    val price = parseDecimalInput(priceText)
    val total = if (quantity != null && price != null) quantity * price else null
    val tooMuch = side == TradeSide.SELL && quantity != null && quantity > available + Position.EPSILON
    val tooLittle = quantity != null && quantity < minQuantity - Position.EPSILON
    val account = accounts.firstOrNull { it.id == accountId }
    val cash = if (linkAccount && total != null && account != null && currency.isNotBlank()) {
        converter(rates)(total, currency, account.currency.code)?.let { normalizeMoney(it) }
    } else null
    val canSave = quantity != null && price != null && currency.isNotBlank() && !tooMuch && !tooLittle &&
        (!linkAccount || cash != null)

    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                txt(if (side == TradeSide.BUY) R.string.inv_buy_title else R.string.inv_sell_title, asset.displayName),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssetIcon(runCatching { AssetKind.valueOf(asset.kind) }.getOrDefault(AssetKind.STOCK))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            suggested != null -> txt(R.string.inv_current_price, formatMoneyCode(suggested, currency, precise = true))
                            loading -> txt(R.string.inv_price_loading)
                            else -> txt(R.string.inv_price_unavailable)
                        },
                        color = if (suggested == null && !loading) GoFlowsColors.orange else GoFlowsColors.textSecondary,
                        fontSize = 13.sp
                    )
                }
                if (side == TradeSide.SELL) {
                    Text(
                        txt(R.string.inv_available, quantityWithUnit(available, unitOf(asset))),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { onQuantityChange(it) },
                    singleLine = true,
                    label = {
                        Text(
                            txt(R.string.inv_quantity) + when (unitOf(asset)) {
                                AssetUnit.GRAM -> " (${txt(R.string.inv_unit_gram)})"
                                AssetUnit.OUNCE -> " (${txt(R.string.inv_unit_ounce)})"
                                AssetUnit.PIECE, AssetUnit.SHARE -> " (${txt(R.string.inv_unit_piece)})"
                                AssetUnit.COIN -> ""
                            }
                        )
                    },
                    isError = tooMuch || tooLittle,
                    supportingText = when {
                        tooMuch -> {
                            { Text(txt(R.string.inv_sell_too_much)) }
                        }
                        tooLittle -> {
                            { Text(txt(R.string.inv_edit_below_sold, quantityWithUnit(minQuantity, unitOf(asset)))) }
                        }
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = {
                        priceText = MoneyInput.sanitize(it, 8, CurrencyPreference.locale)
                        priceEdited = true
                    },
                    // Binlikler otomatik; kripto gibi küçük fiyatlar için 8 ondalığa kadar izin verilir.
                    visualTransformation = MoneyVisualTransformation(CurrencyPreference.locale, 0),
                    singleLine = true,
                    label = { Text(txt(R.string.inv_unit_price)) },
                    suffix = { Text(currency, color = GoFlowsColors.textSecondary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { onAmountChange(it) },
                    visualTransformation = MoneyVisualTransformation(CurrencyPreference.locale, 0),
                    singleLine = true,
                    label = { Text(txt(R.string.inv_amount)) },
                    suffix = { Text(currency, color = GoFlowsColors.textSecondary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (total != null && currency.isNotBlank()) {
                    Text(
                        txt(R.string.inv_total_amount, formatMoneyCode(total, currency)),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (accounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { linkAccount = !linkAccount },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = linkAccount,
                            onCheckedChange = { linkAccount = it },
                            colors = CheckboxDefaults.colors(checkedColor = GoFlowsColors.green, uncheckedColor = GoFlowsColors.textSecondary)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(txt(R.string.inv_link_account), color = Color.White, fontSize = 14.sp)
                            Text(txt(R.string.inv_link_account_hint), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                        }
                    }
                    if (linkAccount) {
                        AccountPickerField(
                            label = txt(R.string.acc_field),
                            accounts = accounts,
                            selectedId = accountId,
                            onSelect = { accountId = it.id }
                        )
                        when {
                            cash != null && account != null -> Text(
                                txt(
                                    if (side == TradeSide.BUY) R.string.inv_cash_out else R.string.inv_cash_in,
                                    formatCurrency(cash, currency = account.currency)
                                ),
                                color = GoFlowsColors.textSecondary,
                                fontSize = 12.sp
                            )
                            total != null -> Text(txt(R.string.inv_no_rate), color = GoFlowsColors.orange, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val q = quantity ?: return@TextButton
                    val p = price ?: return@TextButton
                    onSave(
                        asset.copy(currencyCode = currency),
                        // Düzenlemede kimlik ve tarih korunur; aynı kimlikle yazmak kaydı günceller.
                        AssetTradeEntity(
                            id = existing?.id ?: ("trd_" + UUID.randomUUID().toString().replace("-", "")),
                            assetId = asset.id,
                            side = side.name,
                            quantity = if (side == TradeSide.SELL) minOf(q, available) else q,
                            unitPrice = p,
                            timestamp = existing?.timestamp ?: System.currentTimeMillis(),
                            accountId = if (linkAccount) accountId else null,
                            cashAmount = if (linkAccount) cash else null,
                            note = existing?.note ?: ""
                        )
                    )
                }
            ) {
                Text(
                    txt(R.string.kaydet),
                    color = if (canSave) GoFlowsColors.green else GoFlowsColors.textSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

// -----------------------------------------------------------------------------
// VARLIK AYRINTISI
// -----------------------------------------------------------------------------

@Composable
private fun AssetDetailDialog(
    holding: HoldingUi,
    accounts: List<AccountUi>,
    onBuy: () -> Unit,
    onSell: () -> Unit,
    onEditTrade: (AssetTradeEntity) -> Unit,
    onDeleteTrade: (AssetTradeEntity) -> Unit,
    onDeleteAsset: () -> Unit,
    onDismiss: () -> Unit
) {
    val asset = holding.asset
    val code = asset.currencyCode
    val position = holding.position
    var confirmDelete by remember { mutableStateOf(false) }
    var tradePendingDelete by remember { mutableStateOf<AssetTradeEntity?>(null) }
    val accountsById = accounts.associateBy { it.id }

    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssetIcon(holding.kind)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(asset.displayName, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(asset.subtitle, color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailLine(txt(R.string.inv_quantity), quantityWithUnit(position.quantity, unitOf(asset)))
                if (position.quantity > 0.0) {
                    DetailLine(txt(R.string.inv_avg_cost), formatMoneyCode(position.averageCost, code, precise = true))
                }
                DetailLine(
                    txt(R.string.inv_unit_price),
                    holding.unitPrice?.let { formatMoneyCode(it, code, precise = true) } ?: "—",
                    holding.changePercent?.let { txt(R.string.inv_today, formatSignedPercent(it)) },
                    profitColor(holding.changePercent)
                )
                if (position.quantity > 0.0) {
                    DetailLine(txt(R.string.inv_value), holding.value?.let { formatMoneyCode(it, code) } ?: "—")
                    val profit = holding.profit
                    DetailLine(
                        txt(R.string.inv_profit),
                        profit?.let { signedMoney(it, code) } ?: "—",
                        holding.profitPercent?.let { formatSignedPercent(it) },
                        profitColor(profit),
                        valueColor = profitColor(profit)
                    )
                }
                if (abs(position.realizedProfit) >= 0.005) {
                    DetailLine(
                        txt(R.string.inv_realized),
                        signedMoney(position.realizedProfit, code),
                        valueColor = profitColor(position.realizedProfit)
                    )
                }

                if (holding.trades.isNotEmpty()) {
                    Text(
                        txt(R.string.inv_trades),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    holding.trades.sortedByDescending { it.timestamp }.forEach { trade ->
                        val isSell = trade.side == TradeSide.SELL.name
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GoFlowsColors.surface)
                                // Satıra dokununca kayıt düzenleyicide açılır.
                                .clickable { onEditTrade(trade) }
                                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    txt(if (isSell) R.string.inv_trade_sell else R.string.inv_trade_buy) +
                                        " · " + formatLocalized("dMMMy", trade.timestamp),
                                    color = if (isSell) GoFlowsColors.orange else GoFlowsColors.green,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "${quantityWithUnit(trade.quantity, unitOf(asset))} × ${formatMoneyCode(trade.unitPrice, code, precise = true)}",
                                    color = Color.White,
                                    fontSize = 13.sp
                                )
                                val account = trade.accountId?.let { accountsById[it] }
                                if (account != null && trade.cashAmount != null) {
                                    Text(
                                        "${account.displayName}: ${formatCurrency(trade.cashAmount, currency = account.currency)}",
                                        color = GoFlowsColors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = { onEditTrade(trade) }) {
                                Icon(Icons.Default.Edit, contentDescription = txt(R.string.duzenle), tint = GoFlowsColors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                            // Silme geri alınamadığı için varlık silmede olduğu gibi önce onay istenir.
                            IconButton(onClick = { tradePendingDelete = trade }) {
                                Icon(Icons.Default.Delete, contentDescription = txt(R.string.sil), tint = GoFlowsColors.textSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = GoFlowsColors.red, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(txt(R.string.inv_delete_asset), color = GoFlowsColors.red, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (position.quantity > 0.0) {
                    TextButton(onClick = onSell) {
                        Text(txt(R.string.inv_sell), color = GoFlowsColors.orange, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onBuy) {
                    Text(txt(R.string.inv_buy), color = GoFlowsColors.green, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )

    tradePendingDelete?.let { trade ->
        val label = txt(if (trade.side == TradeSide.SELL.name) R.string.inv_trade_sell else R.string.inv_trade_buy) +
            " · " + formatLocalized("dMMMy", trade.timestamp)
        AlertDialog(
            onDismissRequest = { tradePendingDelete = null },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.islemi_sil), color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text(txt(R.string.inv_delete_trade_confirm, label), color = GoFlowsColors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    tradePendingDelete = null
                    onDeleteTrade(trade)
                }) {
                    Text(txt(R.string.sil), color = GoFlowsColors.red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { tradePendingDelete = null }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.inv_delete_asset), color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text(txt(R.string.inv_delete_asset_confirm, asset.displayName), color = GoFlowsColors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeleteAsset()
                }) {
                    Text(txt(R.string.sil), color = GoFlowsColors.red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DetailLine(
    label: String,
    value: String,
    extra: String? = null,
    extraColor: Color = GoFlowsColors.textSecondary,
    valueColor: Color = Color.White
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = GoFlowsColors.textSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (extra != null) Text(extra, color = extraColor, fontSize = 11.sp)
        }
    }
}
