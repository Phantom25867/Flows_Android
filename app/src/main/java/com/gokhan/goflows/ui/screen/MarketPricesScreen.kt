package com.gokhan.goflows.ui.screen

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.LocationOn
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
/** Ürün aramasında ve paylaşılan fiyatlarda kullanılan şehrin kullanıcı tercihlerindeki anahtarı (yoksa tüm şehirler). */
internal const val PRICE_CITY_KEY = "price_city"
private const val PREF_LAST_CHAIN = "market_last_chain"
private const val PREF_LAST_STORE_NAME = "market_last_store_name"
private const val OTHER_CHAIN = "__other"

// -----------------------------------------------------------------------------
// ÜRÜNLER: ARAMA EKRANI
// -----------------------------------------------------------------------------

/**
 * "Ürünler" arama ekranı: ortak havuzda (son 30 gün) ve kullanıcının telefondaki kayıtlarında ürün arar.
 * Şehir ayarı varsa önce o şehirde, sonuç yoksa tüm şehirlerde aranır. Kendi kayıtları "Senin" rozetiyle
 * gösterilir. Açılınca arama kutusu odaklanır.
 */
@Composable
internal fun MarketPricesScreen(
    repository: MarketPriceRepository,
    city: String?,
    onCityChange: (String?) -> Unit,
    onBack: () -> Unit,
    onAddLabel: () -> Unit
) {
    BackHandler(onBack = onBack)
    var query by rememberSaveable { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<MarketPrices.SearchRow>?>(null) }
    var fellBackToAllCities by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retryToken by remember { mutableIntStateOf(0) }
    var showCityDialog by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    LaunchedEffect(query, city, retryToken) {
        failed = false
        val plan = MarketPrices.searchPlan(query, city, System.currentTimeMillis())
        if (plan == null) {
            rows = null
            loading = false
            fellBackToAllCities = false
            return@LaunchedEffect
        }
        delay(350)
        loading = true
        try {
            val now = System.currentTimeMillis()
            val local = withContext(Dispatchers.IO) { repository.local?.load(now).orEmpty() }
            var pool = emptyList<MarketPrices.PoolPrice>()
            var fellBack = false
            var poolFailed = false
            try {
                val cityTokens = plan.cityTokens
                if (cityTokens != null) {
                    pool = repository.searchPool(cityTokens)
                    // Şehirde son 30 günde eşleşen yoksa tüm şehirlerde aranır.
                    if (!MarketPrices.hasFreshMatch(plan.words, pool, now)) {
                        pool = repository.searchPool(plan.globalTokens)
                        fellBack = true
                    }
                } else {
                    pool = repository.searchPool(plan.globalTokens)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                poolFailed = true
            }
            rows = MarketPrices.searchRows(plan.words, pool, local, now)
            fellBackToAllCities = fellBack && !poolFailed
            failed = poolFailed
        } finally {
            loading = false
        }
    }

    val now = System.currentTimeMillis()
    val userCityKey = MarketPrices.cityKey(city)
    val shown = rows.orEmpty()
    val searching = MarketPrices.searchWords(query).isNotEmpty()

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
                txt(R.string.products_title),
                color = GoFlowsColors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onAddLabel) {
                Icon(Icons.Default.Add, contentDescription = txt(R.string.market_prices_add_label), tint = GoFlowsColors.accent)
            }
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { if (it.length <= MarketPrices.MAX_PRODUCT_NAME) query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = GoFlowsColors.textSecondary) },
                placeholder = { Text(txt(R.string.products_search_hint)) },
                colors = dialogFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CityChip(city = city, onClick = { showCityDialog = true })
                if (fellBackToAllCities && searching) {
                    Spacer(Modifier.size(8.dp))
                    Text(txt(R.string.products_all_cities), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(shown, key = { it.id }) { row ->
                ProductResultRow(row, now, showCity = row.city != null && MarketPrices.cityKey(row.city) != userCityKey)
            }
            if (failed && shown.isNotEmpty()) {
                item(key = "partial_failure") {
                    Text(
                        txt(R.string.android_market_prices_load_failed),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
            if (shown.isEmpty()) {
                item(key = "status") {
                    Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                        when {
                            !searching -> Text(
                                txt(R.string.products_start),
                                color = GoFlowsColors.textSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            loading || rows == null -> CircularProgressIndicator(color = GoFlowsColors.accent)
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
                            else -> Text(
                                txt(R.string.products_empty),
                                color = GoFlowsColors.textSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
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

    if (showCityDialog) {
        CityEditDialog(
            initial = city,
            onDismiss = { showCityDialog = false },
            onSave = { value ->
                showCityDialog = false
                onCityChange(value)
            }
        )
    }
}

/** Şehir çipi: ayar boşsa "Şehir seç", doluysa şehir adı. */
@Composable
private fun CityChip(city: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(GoFlowsColors.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.LocationOn, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(4.dp))
        Text(
            city ?: txt(R.string.products_city_select),
            color = GoFlowsColors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GoFlowsColors.textSecondary, modifier = Modifier.size(18.dp))
    }
}

/**
 * Şehir ayarı penceresi (Ürünler ekranı ve Ayarlar). Boş bırakılırsa null kaydedilir (tüm şehirler).
 */
@Composable
internal fun CityEditDialog(initial: String?, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial.orEmpty()) }
    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        title = { Text(txt(R.string.products_city), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(txt(R.string.products_city_hint), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                OutlinedTextField(
                    value = value,
                    onValueChange = { if (it.length <= MarketPrices.MAX_CITY) value = it },
                    singleLine = true,
                    placeholder = { Text(txt(R.string.products_city_select)) },
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(MarketPrices.cleanCity(value)) }) {
                Text(txt(R.string.kaydet), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(txt(R.string.iptal), color = GoFlowsColors.textSecondary) }
        }
    )
}

/** Sonuç satırı: ürün adı, market, (farklıysa) şehir, tarih; sağda fiyat ve "Senin" rozeti. */
@Composable
private fun ProductResultRow(row: MarketPrices.SearchRow, now: Long, showCity: Boolean) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.productName,
                    color = GoFlowsColors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val details = buildList {
                    add(row.chainLabel)
                    if (showCity && row.city != null) add(txt(R.string.products_in_city, row.city))
                    add(priceAgeText(row.observedAt, now))
                }
                Text(
                    details.joinToString(" · "),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.size(10.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    formatSharedPrice(row.price, row.currency),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (row.mine) {
                    Text(
                        txt(R.string.products_mine),
                        color = GoFlowsColors.onAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(GoFlowsColors.accent)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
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
    city: String?,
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
            city = city,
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
            // Çekim ekranında da geri tuşu akışı kapatır (yedek kameranın kendi işleyicisi sonra
            // eklendiği için açıkken öncelik ondadır). Eskiden alttaki ekran kapanıyor ya da uygulamadan çıkılıyordu.
            BackHandler(onBack = onClose)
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
        TextButton(onClick = onClose) {
            Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)
        }
    }
}

@Composable
private fun LabelFormScreen(
    repository: MarketPriceRepository,
    prefs: SharedPreferences,
    fallbackCurrency: String,
    city: String?,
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
                            storeName = if (isOther) otherName.trim() else null,
                            city = city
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
// ANA SAYFA KARTI: ÜRÜNLER
// -----------------------------------------------------------------------------

/** Ana sayfa "Ürünler" kartının verisi. [balance] tarama hakkı okunana kadar null. */
data class MarketCardSummary(
    val balance: MarketPrices.CreditBalance?
)

/** Kart resmi üstündeki karartma: soldan siyah %62 → %0 (genişliğin %65'ine kadar). */
private val PRODUCTS_CARD_SCRIM = Brush.horizontalGradient(
    0f to Color.Black.copy(alpha = 0.62f),
    0.65f to Color.Black.copy(alpha = 0f)
)

/**
 * "Ürünler" kartı (MARKET_PRICES tipi): arka planda sepet resmi, üstünde başlık, arama kutusu görünümü
 * ve kalan tarama hakkı. Yazılar resmin üstünde olduğundan açık ve koyu temada aynı (beyaz) kalır.
 * Özellik henüz etkin değil: kart soluk çizilir, ortasında "Yakında" yazar ve dokunma bir şey açmaz
 * (dokunma `DashboardScreen` içinde yok sayılır; düzenleme hareketleri çalışır).
 */
@Composable
internal fun MarketPricesCardContent(isExpanded: Boolean, summary: MarketCardSummary?) {
    val comingSoon = txt(R.string.products_coming_soon)
    val cardTitle = txt(R.string.products_title)
    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics { contentDescription = "$cardTitle, $comingSoon" },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.fillMaxSize().alpha(0.45f)) {
            MarketPricesCardBody(isExpanded, summary)
        }
        Text(
            comingSoon,
            color = GoFlowsColors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = if (isExpanded) 15.sp else 13.sp,
            maxLines = 1,
            modifier = Modifier
                .shadow(6.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(GoFlowsColors.card)
                .border(1.dp, GoFlowsColors.divider, RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

/** Ürünler kartının asıl içeriği (resim, başlık, arama kutusu görünümü, tarama hakkı). */
@Composable
private fun MarketPricesCardBody(isExpanded: Boolean, summary: MarketCardSummary?) {
    val balance = summary?.balance
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.card_urunler_sepet),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().background(PRODUCTS_CARD_SCRIM))
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                txt(R.string.products_title),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = if (isExpanded) 17.sp else 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                Modifier
                    .fillMaxWidth(if (isExpanded) 0.68f else 1f)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.20f))
                    .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(
                    txt(R.string.products_search_hint),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (balance != null && !balance.unlimited) {
                Text(
                    txt(R.string.scan_credits_detail, balance.freeLeft, balance.earnedLeft),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Spacer(Modifier.height(1.dp))
            }
        }
    }
}
