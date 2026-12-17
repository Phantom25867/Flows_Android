package com.gokhan.goflows.ui.screen

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gokhan.goflows.R
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.prices.LabelLine
import com.gokhan.goflows.data.prices.MarketPriceRepository
import com.gokhan.goflows.data.prices.MarketPrices
import com.gokhan.goflows.data.prices.MarketPrices.LabelOutcome
import com.gokhan.goflows.data.prices.parseShelfLabel
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// -----------------------------------------------------------------------------
// ORTAK YARDIMCILAR
// -----------------------------------------------------------------------------

/** Ortak fiyat: herkese açık bir bilgi olduğu için "bakiyeleri gizle" ile maskelenmez. */
internal fun formatSharedPrice(price: Double, currencyCode: String): String {
    val currency = AppCurrency.fromCode(currencyCode)
    return if (currency != null) {
        formatCurrency(price, showDecimals = true, currency = currency, masked = false)
    } else {
        "${formatAmount(price, stripZeros = false, groupDigits = true)} $currencyCode"
    }
}

/** "Bugün" ya da "3 gün önce". */
internal fun priceAgeText(observedAt: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val days = MarketPrices.daysAgo(observedAt, nowMillis).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    return if (days == 0) txt(R.string.market_prices_today)
    else txtPlural(R.plurals.market_prices_days_ago, days, days)
}

/** Kalan tarama hakkı satırı ("Bu ay 7 ücretsiz + 3 kazanılmış" ya da "Sınırsız fiş tarama"). */
internal fun scanCreditsText(balance: MarketPrices.CreditBalance): String =
    if (balance.unlimited) txt(R.string.scan_credits_unlimited)
    else txt(R.string.scan_credits_detail, balance.freeLeft, balance.earnedLeft)

/** Etiket paylaşımı sonucunun kullanıcı mesajı. */
internal fun labelOutcomeMessage(outcome: LabelOutcome): String = when (outcome) {
    LabelOutcome.EARNED -> txt(R.string.label_credit_earned)
    LabelOutcome.DUPLICATE -> txt(R.string.label_credit_none_duplicate)
    LabelOutcome.DAILY_FULL -> txt(R.string.label_credit_none_daily)
    LabelOutcome.OUTLIER -> txt(R.string.label_credit_none_outlier)
    LabelOutcome.NOT_GRANTED -> txt(R.string.android_label_credit_none)
    LabelOutcome.FAILED -> txt(R.string.label_share_failed)
}

/** Fişten fiyat paylaşımı onayının kullanıcı tercihlerindeki anahtarı (yoksa henüz sorulmadı). */
internal const val SHARE_PRICES_KEY = "share_prices"
private const val PREF_LAST_CHAIN = "market_last_chain"
private const val PREF_LAST_STORE_NAME = "market_last_store_name"
private const val OTHER_CHAIN = "__other"

// -----------------------------------------------------------------------------
// FİYAT LİSTESİ
// -----------------------------------------------------------------------------

/**
 * Ortak fiyat listesi: arama boşken kullanıcının son paylaştığı ürünler, aramada `productKey`
 * ön ekiyle eşleşen ürünler. Her ürünün zincir fiyatları ucuzdan pahalıya sıralanır.
 */
@Composable
internal fun MarketPricesScreen(
    repository: MarketPriceRepository,
    preferredCurrency: String,
    onBack: () -> Unit,
    onAddLabel: () -> Unit
) {
    BackHandler(onBack = onBack)
    val state by repository.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MarketPrices.ProductPrices>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retryToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { repository.refreshRecent() }

    val prefix = MarketPrices.searchPrefix(query)
    LaunchedEffect(prefix, retryToken) {
        failed = false
        if (prefix == null) {
            results = null
            loading = false
            return@LaunchedEffect
        }
        delay(350)
        loading = true
        try {
            val found = repository.search(prefix)
            results = MarketPrices.groupByProduct(found, System.currentTimeMillis(), preferredCurrency)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            results = emptyList()
            failed = true
        } finally {
            loading = false
        }
    }

    val now = System.currentTimeMillis()
    val recent = remember(state.recentEntries, state.recentKeys, preferredCurrency) {
        MarketPrices.groupByProduct(state.recentEntries, now, preferredCurrency, order = state.recentKeys)
    }
    val shown = if (prefix == null) recent else results.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1001f)
            .background(GoFlowsColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = txt(R.string.geri), tint = GoFlowsColors.textPrimary)
            }
            Text(
                txt(R.string.market_prices_open_list),
                color = GoFlowsColors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onAddLabel) {
                Icon(Icons.Default.Add, contentDescription = txt(R.string.market_prices_add_label), tint = GoFlowsColors.accent)
            }
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.creditsLoaded) {
                val balance = repository.balance(now)
                if (!balance.unlimited) {
                    Text(
                        txt(R.string.scan_credits_left, balance.total),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(scanCreditsText(balance), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { if (it.length <= 80) query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = GoFlowsColors.textSecondary) },
                placeholder = { Text(txt(R.string.market_prices_search)) },
                colors = dialogFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (prefix == null && shown.isNotEmpty()) {
                item(key = "recent_header") {
                    Text(
                        txt(R.string.android_market_prices_recent),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            items(shown, key = { it.productKey }) { product ->
                MarketProductCard(product, now)
            }
            val busy = loading || (prefix != null && results == null) || (prefix == null && !state.recentLoaded)
            if (shown.isEmpty()) {
                item(key = "status") {
                    Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                        when {
                            busy -> CircularProgressIndicator(color = GoFlowsColors.accent)
                            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    txt(R.string.android_market_prices_load_failed),
                                    color = GoFlowsColors.textSecondary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = { retryToken++ },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.cardActive)
                                ) { Text(txt(R.string.tekrar_dene), color = GoFlowsColors.textPrimary) }
                            }
                            prefix != null -> Text(
                                txt(R.string.android_market_prices_no_results),
                                color = GoFlowsColors.textSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    txt(R.string.market_prices_empty),
                                    color = GoFlowsColors.textSecondary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = onAddLabel,
                                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                                ) {
                                    Text(txt(R.string.market_prices_add_label), color = GoFlowsColors.onAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else if (loading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = GoFlowsColors.accent, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketProductCard(product: MarketPrices.ProductPrices, now: Long) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                product.productName,
                color = GoFlowsColors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            product.entries.forEachIndexed { index, entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        MarketPrices.chainDisplayName(entry.chain, entry.storeName),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            formatSharedPrice(entry.price, entry.currency),
                            color = if (index == 0) GoFlowsColors.green else GoFlowsColors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(priceAgeText(entry.observedAt, now), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// RAF ETİKETİ EKLEME
// -----------------------------------------------------------------------------

/**
 * Raf etiketi akışı: fotoğraf → [parseShelfLabel] → form (ürün, fiyat, market) → Paylaş.
 * Fiyat okunamazsa "Etiket okunamadı" gösterilir; form açılmaz (hak yok, ekleme yok).
 * Başarılı paylaşımda [onFinished] sonuç mesajıyla çağrılır; hata olursa form açık kalır.
 */
@Composable
internal fun MarketLabelFlow(
    repository: MarketPriceRepository,
    prefs: SharedPreferences,
    fallbackCurrency: String,
    onClose: () -> Unit,
    onFinished: (String) -> Unit
) {
    var captureToken by remember { mutableIntStateOf(0) }
    var unreadable by remember { mutableStateOf(false) }
    var read by remember { mutableStateOf<com.gokhan.goflows.data.prices.ShelfLabel?>(null) }

    val current = read
    when {
        current != null -> LabelFormScreen(
            repository = repository,
            prefs = prefs,
            fallbackCurrency = fallbackCurrency,
            initialName = current.productName,
            initialPrice = current.price,
            onBack = { read = null; captureToken++ },
            onFinished = onFinished
        )
        unreadable -> LabelUnreadableScreen(
            onRetake = { unreadable = false; captureToken++ },
            onClose = onClose
        )
        else -> androidx.compose.runtime.key(captureToken) {
            LabelCaptureScreen(
                onClose = onClose,
                onRead = { lines ->
                    val label = parseShelfLabel(lines.map { LabelLine(it.text, it.left, it.top, it.right, it.bottom) })
                    if (label == null) unreadable = true else read = label
                }
            )
        }
    }
}

@Composable
private fun LabelUnreadableScreen(onRetake: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoFlowsColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            txt(R.string.label_unreadable),
            color = GoFlowsColors.textPrimary,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onRetake,
            colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
        ) { Text(txt(R.string.android_label_retake), color = GoFlowsColors.onAccent, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.TextButton(onClick = onClose) {
            Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)
        }
    }
}

@Composable
private fun LabelFormScreen(
    repository: MarketPriceRepository,
    prefs: SharedPreferences,
    fallbackCurrency: String,
    initialName: String,
    initialPrice: Double,
    onBack: () -> Unit,
    onFinished: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(initialName) }
    var priceText by rememberSaveable { mutableStateOf(formatAmount(initialPrice, stripZeros = false)) }
    // Son seçilen market hatırlanır (kullanıcıya özel tercih dosyası).
    var chain by rememberSaveable {
        mutableStateOf(prefs.getString(PREF_LAST_CHAIN, null) ?: MarketPrices.TR_CHAINS.first().first)
    }
    var otherName by rememberSaveable { mutableStateOf(prefs.getString(PREF_LAST_STORE_NAME, null).orEmpty()) }
    var menuOpen by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val isOther = chain == OTHER_CHAIN
    val price = MarketPrices.normalizePrice(parseMoneyInput(priceText))
    val chainKey = if (isOther) MarketPrices.chainKey(null, otherName.trim()) else chain
    val cleanName = MarketPrices.cleanProductName(name)
    val canShare = !sharing && price != null && chainKey != null && MarketPrices.productKey(cleanName) != null
    // Listedeki zincirler Türkiye'de; onlarda fiyat TL'dir. "Diğer" markette ana para birimi kullanılır.
    val currency = if (isOther) fallbackCurrency else "TRY"
    val chainLabel = if (isOther) txt(R.string.label_store_other)
    else MarketPrices.TR_CHAINS.firstOrNull { it.first == chain }?.second ?: MarketPrices.chainDisplayName(chain)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoFlowsColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = txt(R.string.geri), tint = GoFlowsColors.textPrimary)
            }
            Text(
                txt(R.string.label_scan_title),
                color = GoFlowsColors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= MarketPrices.MAX_PRODUCT_NAME) name = it },
                singleLine = true,
                label = { Text(txt(R.string.label_product)) },
                colors = dialogFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = priceText,
                onValueChange = { if (it.length <= 12) priceText = it },
                singleLine = true,
                label = { Text(txt(R.string.label_price)) },
                suffix = { Text(AppCurrency.fromCode(currency)?.symbol ?: currency, color = GoFlowsColors.textSecondary) },
                isError = price == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = dialogFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Box(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = chainLabel,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(txt(R.string.label_store)) },
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GoFlowsColors.textSecondary) },
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                // Salt okunur alan dokunmayı yutmasın diye üstüne şeffaf bir tıklama katmanı.
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(enabled = !sharing) { menuOpen = true }
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    MarketPrices.TR_CHAINS.forEach { (id, display) ->
                        DropdownMenuItem(
                            text = { Text(display) },
                            onClick = { chain = id; menuOpen = false }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(txt(R.string.label_store_other)) },
                        onClick = { chain = OTHER_CHAIN; menuOpen = false }
                    )
                }
            }
            if (isOther) {
                OutlinedTextField(
                    value = otherName,
                    onValueChange = { if (it.length <= MarketPrices.MAX_STORE_NAME) otherName = it },
                    singleLine = true,
                    label = { Text(txt(R.string.label_store_other_name)) },
                    isError = chainKey == null,
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            error?.let {
                Text(it, color = GoFlowsColors.red, fontSize = 13.sp)
            }
            Button(
                onClick = {
                    val p = price ?: return@Button
                    val c = chainKey ?: return@Button
                    sharing = true
                    error = null
                    prefs.edit()
                        .putString(PREF_LAST_CHAIN, chain)
                        .putString(PREF_LAST_STORE_NAME, otherName.trim())
                        .apply()
                    scope.launch {
                        val outcome = repository.shareLabel(
                            productName = cleanName,
                            price = p,
                            currency = currency,
                            chain = c,
                            storeName = if (isOther) otherName.trim() else null
                        )
                        sharing = false
                        if (outcome == LabelOutcome.FAILED) error = labelOutcomeMessage(outcome)
                        else onFinished(labelOutcomeMessage(outcome))
                    }
                },
                enabled = canShare,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoFlowsColors.accent,
                    disabledContainerColor = GoFlowsColors.surface
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (sharing) {
                    CircularProgressIndicator(color = GoFlowsColors.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Text(txt(R.string.label_share), color = GoFlowsColors.onAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// ANA SAYFA KARTI
// -----------------------------------------------------------------------------

/** Ana sayfa "Market fiyatları" kartının verisi. [balance] tarama hakkı okunana kadar null. */
data class MarketCardSummary(
    val balance: MarketPrices.CreditBalance?,
    val products: List<MarketPrices.ProductPrices>
)

/**
 * Geniş kartta kalan tarama hakkı ve kullanıcının son paylaştığı en çok 3 ürünün en ucuz fiyatı;
 * boşken davet metni ve "Etiket ekle" (karta dokunmak etiket eklemeyi açar).
 */
@Composable
internal fun MarketPricesCardContent(isExpanded: Boolean, summary: MarketCardSummary?) {
    val products = summary?.products.orEmpty()
    val balance = summary?.balance
    val now = System.currentTimeMillis()
    if (!isExpanded) {
        val first = products.firstOrNull()
        val cheapest = first?.cheapest
        CompactCardContent(
            txt(R.string.market_prices_title),
            when {
                cheapest != null -> formatSharedPrice(cheapest.price, cheapest.currency)
                balance == null -> "—"
                balance.unlimited -> "∞"
                else -> balance.total.toString()
            },
            if (first != null && cheapest != null) {
                "${first.productName} · " +
                    txt(R.string.market_prices_cheapest, MarketPrices.chainDisplayName(cheapest.chain, cheapest.storeName))
            } else {
                txt(R.string.android_market_card_desc)
            },
            GoFlowsColors.green
        )
        return
    }
    Column(
        Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            txt(R.string.market_prices_title),
            color = GoFlowsColors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (balance != null) {
            Text(
                scanCreditsText(balance),
                color = GoFlowsColors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(2.dp))
        if (products.isEmpty()) {
            Text(
                txt(R.string.market_prices_empty),
                color = GoFlowsColors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(GoFlowsColors.accent)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = GoFlowsColors.onAccent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(4.dp))
                Text(txt(R.string.market_prices_add_label), color = GoFlowsColors.onAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            products.take(3).forEach { product ->
                val cheapest = product.cheapest ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        product.productName,
                        color = GoFlowsColors.textPrimary,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        "${MarketPrices.chainDisplayName(cheapest.chain, cheapest.storeName)} · ${priceAgeText(cheapest.observedAt, now)}",
                        color = GoFlowsColors.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        formatSharedPrice(cheapest.price, cheapest.currency),
                        color = GoFlowsColors.green,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
